package com.tibeb.service;

import com.tibeb.domain.AuthorizationException;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Cryptographically verifies Google OIDC RS256 ID tokens against Google's JWK public keys
 * and validates issuer, audience, azp, expiration, nonce, subject, and verified email claims.
 */
public final class GoogleIdTokenVerifier {

    public static final URI DEFAULT_JWKS_URI = URI.create("https://www.googleapis.com/oauth2/v3/certs");
    private static final long MAX_CLOCK_SKEW_SECONDS = 60L;

    @FunctionalInterface
    public interface JwksSupplier {
        String fetchJwksJson() throws Exception;
    }

    private final JwksSupplier jwksSupplier;
    private final Clock clock;

    public GoogleIdTokenVerifier() {
        this(defaultJwksSupplier(), Clock.systemUTC());
    }

    public GoogleIdTokenVerifier(JwksSupplier jwksSupplier, Clock clock) {
        this.jwksSupplier = Objects.requireNonNull(jwksSupplier, "jwksSupplier");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    private static JwksSupplier defaultJwksSupplier() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        return () -> {
            HttpRequest req = HttpRequest.newBuilder(DEFAULT_JWKS_URI)
                    .timeout(Duration.ofSeconds(12))
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                throw new IllegalStateException("Google JWKS endpoint returned HTTP " + resp.statusCode());
            }
            return resp.body();
        };
    }

    public GoogleVerifiedIdentity verify(String idToken, String expectedClientId, String expectedNonce) {
        if (idToken == null || idToken.isBlank()) {
            throw new AuthorizationException("Missing Google ID token.");
        }
        String clientId = ValidationSupport.requireNonBlank(expectedClientId, "OAuth Client ID");
        String nonce = ValidationSupport.requireNonBlank(expectedNonce, "OAuth Nonce");

        String[] parts = idToken.split("\\.", -1);
        if (parts.length != 3) {
            throw new AuthorizationException("Malformed Google ID token structure.");
        }

        Map<String, Object> header;
        Map<String, Object> claims;
        byte[] signatureBytes;
        try {
            header = MinimalJson.parseObject(new String(decodeB64Url(parts[0]), StandardCharsets.UTF_8));
            claims = MinimalJson.parseObject(new String(decodeB64Url(parts[1]), StandardCharsets.UTF_8));
            signatureBytes = decodeB64Url(parts[2]);
        } catch (RuntimeException ex) {
            throw new AuthorizationException("Failed to decode Google ID token.");
        }

        if (!"RS256".equals(asString(header.get("alg")))) {
            throw new AuthorizationException("Unsupported Google ID token signing algorithm.");
        }
        String kid = asString(header.get("kid"));
        if (kid == null || kid.isBlank()) {
            throw new AuthorizationException("Missing key identifier in Google ID token header.");
        }

        verifySignature((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII), signatureBytes, kid);
        validateClaims(claims, clientId, nonce);

        String sub = asString(claims.get("sub"));
        String email = asString(claims.get("email"));
        String name = asString(claims.get("name"));
        boolean emailVerified = Boolean.TRUE.equals(claims.get("email_verified"));
        return new GoogleVerifiedIdentity(sub, email, emailVerified, name);
    }

    private void verifySignature(byte[] signingInput, byte[] signatureBytes, String kid) {
        String jwksJson;
        try {
            jwksJson = jwksSupplier.fetchJwksJson();
        } catch (Exception ex) {
            throw new AuthorizationException("Unable to retrieve Google verification keys: " + ex.getMessage());
        }
        PublicKey key = findRsaKeyByKid(jwksJson, kid);
        try {
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(key);
            sig.update(signingInput);
            if (!sig.verify(signatureBytes)) {
                throw new AuthorizationException("Google ID token cryptographic signature verification failed.");
            }
        } catch (AuthorizationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AuthorizationException("Failed verifying Google ID token signature.");
        }
    }

    @SuppressWarnings("unchecked")
    private PublicKey findRsaKeyByKid(String jwksJson, String targetKid) {
        Map<String, Object> root = MinimalJson.parseObject(jwksJson);
        Object keysObj = root.get("keys");
        if (!(keysObj instanceof List<?> list)) {
            throw new AuthorizationException("Malformed Google JWKS response.");
        }
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> rawMap)) {
                continue;
            }
            Map<String, Object> jwk = (Map<String, Object>) rawMap;
            if (!targetKid.equals(asString(jwk.get("kid"))) || !"RSA".equals(asString(jwk.get("kty")))) {
                continue;
            }
            String nStr = asString(jwk.get("n"));
            String eStr = asString(jwk.get("e"));
            if (nStr == null || eStr == null) {
                continue;
            }
            try {
                BigInteger modulus = new BigInteger(1, decodeB64Url(nStr));
                BigInteger exponent = new BigInteger(1, decodeB64Url(eStr));
                return KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
            } catch (Exception ex) {
                throw new AuthorizationException("Invalid Google JWK key parameters.");
            }
        }
        throw new AuthorizationException("No matching Google verification key found for token.");
    }

    private void validateClaims(Map<String, Object> claims, String expectedClientId, String expectedNonce) {
        String iss = asString(claims.get("iss"));
        if (!"https://accounts.google.com".equals(iss) && !"accounts.google.com".equals(iss)) {
            throw new AuthorizationException("Untrusted Google ID token issuer.");
        }

        Object audObj = claims.get("aud");
        boolean audMatches = expectedClientId.equals(asString(audObj));
        if (!audMatches && audObj instanceof List<?> audList) {
            audMatches = audList.stream().anyMatch(a -> expectedClientId.equals(asString(a)));
        }
        if (!audMatches) {
            throw new AuthorizationException("Google ID token audience mismatch.");
        }

        String azp = asString(claims.get("azp"));
        if (azp != null && !azp.isBlank() && !expectedClientId.equals(azp)) {
            throw new AuthorizationException("Google ID token authorized party mismatch.");
        }

        Instant now = clock.instant();
        Long expEpoch = asLong(claims.get("exp"));
        if (expEpoch == null || !now.isBefore(Instant.ofEpochSecond(expEpoch).plusSeconds(MAX_CLOCK_SKEW_SECONDS))) {
            throw new AuthorizationException("Google ID token has expired.");
        }
        Long iatEpoch = asLong(claims.get("iat"));
        if (iatEpoch != null && Instant.ofEpochSecond(iatEpoch).isAfter(now.plusSeconds(MAX_CLOCK_SKEW_SECONDS))) {
            throw new AuthorizationException("Google ID token issued-at timestamp is invalid.");
        }

        String tokenNonce = asString(claims.get("nonce"));
        if (!expectedNonce.equals(tokenNonce)) {
            throw new AuthorizationException("Google ID token nonce mismatch.");
        }

        String sub = asString(claims.get("sub"));
        if (sub == null || sub.isBlank()) {
            throw new AuthorizationException("Google ID token missing subject identifier.");
        }
        if (!Boolean.TRUE.equals(claims.get("email_verified"))) {
            throw new AuthorizationException("Google account email must be verified before signing in or linking.");
        }
    }

    private static byte[] decodeB64Url(String b64) {
        return Base64.getUrlDecoder().decode(b64);
    }

    private static String asString(Object v) {
        return v instanceof String s ? s : null;
    }

    private static Long asLong(Object v) {
        if (v instanceof Long l) {
            return l;
        }
        if (v instanceof Number n) {
            return n.longValue();
        }
        return null;
    }
}
