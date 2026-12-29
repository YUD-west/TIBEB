package com.tibeb.service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.tibeb.domain.AuthorizationException;
import com.tibeb.domain.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Desktop;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Installed-app Google OAuth 2.0 / OIDC Authentication Client using Authorization Code Flow + PKCE (S256)
 * with a temporary 127.0.0.1 loopback redirect listener and system browser launch.
 * Zero credentials or tokens are logged or embedded in source.
 */
public class GoogleAuthService {

    private static final Logger LOG = LoggerFactory.getLogger(GoogleAuthService.class);
    private static final String AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token";
    private static final Duration FLOW_TIMEOUT = Duration.ofMinutes(3);

    @FunctionalInterface
    public interface BrowserLauncher {
        void open(URI authorizationUri) throws Exception;
    }

    @FunctionalInterface
    public interface TokenExchanger {
        String exchangeCodeForIdToken(GoogleOAuthConfig config,
                                      String code,
                                      String redirectUri,
                                      String codeVerifier) throws Exception;
    }

    /**
     * Thread-safe handle allowing UI dialogs to cancel an in-flight browser authorization cleanly.
     */
    public static final class CancelHandle {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private volatile Runnable cancelAction;

        void onCancel(Runnable action) {
            this.cancelAction = action;
            if (cancelled.get() && action != null) {
                action.run();
            }
        }

        public void cancel() {
            if (cancelled.compareAndSet(false, true)) {
                Runnable action = this.cancelAction;
                if (action != null) {
                    action.run();
                }
            }
        }

        public boolean isCancelled() {
            return cancelled.get();
        }
    }

    private final GoogleOAuthConfig config;
    private final GoogleIdTokenVerifier idTokenVerifier;
    private final BrowserLauncher browserLauncher;
    private final TokenExchanger tokenExchanger;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Duration flowTimeout;

    public GoogleAuthService(GoogleOAuthConfig config) {
        this(config,
                new GoogleIdTokenVerifier(),
                GoogleAuthService::launchSystemBrowser,
                defaultTokenExchanger(),
                FLOW_TIMEOUT);
    }

    public GoogleAuthService(GoogleOAuthConfig config,
                             GoogleIdTokenVerifier idTokenVerifier,
                             BrowserLauncher browserLauncher,
                             TokenExchanger tokenExchanger,
                             Duration flowTimeout) {
        this.config = Objects.requireNonNull(config, "config");
        this.idTokenVerifier = Objects.requireNonNull(idTokenVerifier, "idTokenVerifier");
        this.browserLauncher = Objects.requireNonNull(browserLauncher, "browserLauncher");
        this.tokenExchanger = Objects.requireNonNull(tokenExchanger, "tokenExchanger");
        this.flowTimeout = flowTimeout != null ? flowTimeout : FLOW_TIMEOUT;
    }

    public boolean isConfigured() {
        return config.isConfigured();
    }

    public String getConfigurationSummary() {
        return config.setupInstructions();
    }

    /**
     * Executes the interactive Google Authorization Code + PKCE flow in the system browser
     * and returns verified OIDC identity claims.
     */
    public GoogleVerifiedIdentity authenticate(CancelHandle cancelHandle) {
        if (!config.isConfigured()) {
            throw new ValidationException(config.setupInstructions());
        }
        CancelHandle cancel = cancelHandle != null ? cancelHandle : new CancelHandle();
        if (cancel.isCancelled()) {
            throw new AuthorizationException("Google sign-in was cancelled.");
        }

        String codeVerifier = randomBase64Url(32);
        String codeChallenge = sha256Base64Url(codeVerifier);
        String expectedState = randomBase64Url(24);
        String expectedNonce = randomBase64Url(24);

        CompletableFuture<Map<String, String>> callbackFuture = new CompletableFuture<>();
        HttpServer server = startLoopbackServer(callbackFuture);
        cancel.onCancel(() -> callbackFuture.cancel(true));

        try {
            int port = server.getAddress().getPort();
            String redirectUri = "http://127.0.0.1:" + port + "/callback";
            URI authUri = buildAuthorizationUri(config.clientId(), redirectUri, expectedState, expectedNonce, codeChallenge);

            try {
                browserLauncher.open(authUri);
            } catch (Exception ex) {
                throw new AuthorizationException("Could not open your web browser for Google Sign-In: " + ex.getMessage());
            }

            Map<String, String> params = awaitCallback(callbackFuture, cancel);
            String oauthError = params.get("error");
            if (oauthError != null && !oauthError.isBlank()) {
                if ("access_denied".equalsIgnoreCase(oauthError)) {
                    throw new AuthorizationException("Google authorization was cancelled or denied in the browser.");
                }
                throw new AuthorizationException("Google authorization returned error: " + oauthError);
            }

            String returnedState = params.get("state");
            if (returnedState == null || !constantTimeEquals(expectedState, returnedState)) {
                throw new AuthorizationException("Google authorization state check failed. Please retry.");
            }

            String code = params.get("code");
            if (code == null || code.isBlank()) {
                throw new AuthorizationException("Google authorization did not return an authorization code.");
            }

            String idToken;
            try {
                idToken = tokenExchanger.exchangeCodeForIdToken(config, code, redirectUri, codeVerifier);
            } catch (AuthorizationException ex) {
                throw ex;
            } catch (Exception ex) {
                LOG.warn("Google OAuth token exchange failed: {}", ex.getMessage());
                throw new AuthorizationException("Unable to complete Google sign-in token exchange: " + ex.getMessage());
            }
            return idTokenVerifier.verify(idToken, config.clientId(), expectedNonce);
        } finally {
            server.stop(0);
        }
    }

    private Map<String, String> awaitCallback(CompletableFuture<Map<String, String>> future, CancelHandle cancel) {
        try {
            return future.get(flowTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            throw new AuthorizationException("Google sign-in timed out before authorization completed.");
        } catch (java.util.concurrent.CancellationException ex) {
            throw new AuthorizationException("Google sign-in was cancelled.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AuthorizationException("Google sign-in was interrupted.");
        } catch (CompletionException | java.util.concurrent.ExecutionException ex) {
            if (cancel.isCancelled()) {
                throw new AuthorizationException("Google sign-in was cancelled.");
            }
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            throw new AuthorizationException("Google sign-in failed: " + cause.getMessage());
        }
    }

    private static HttpServer startLoopbackServer(CompletableFuture<Map<String, String>> callbackFuture) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/callback", exchange -> handleCallbackExchange(exchange, callbackFuture));
            server.setExecutor(null);
            server.start();
            return server;
        } catch (IOException ex) {
            throw new AuthorizationException("Unable to start local OAuth callback listener on 127.0.0.1.");
        }
    }

    private static void handleCallbackExchange(HttpExchange exchange,
                                             CompletableFuture<Map<String, String>> callbackFuture) throws IOException {
        Map<String, String> query = parseQueryString(exchange.getRequestURI().getRawQuery());
        boolean hasError = query.containsKey("error");
        String html = buildCallbackHtml(!hasError);
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(hasError ? 400 : 200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
        callbackFuture.complete(query);
    }

    private static String buildCallbackHtml(boolean ok) {
        String title = ok ? "Sign-in received" : "Authorization cancelled";
        String body = ok
                ? "Google verification is complete. You can close this browser tab and return to TIBEB."
                : "Google authorization did not complete. Return to TIBEB to retry or cancel.";
        return "<!doctype html><html><head><meta charset='utf-8'><title>TIBEB — " + title + "</title>"
                + "<style>body{font-family:system-ui,sans-serif;background:#FBF4E8;color:#3B2218;padding:48px;text-align:center}"
                + ".card{max-width:460px;margin:0 auto;background:#FFFDF9;border:1px solid #E2D4BE;padding:28px;border-radius:4px}"
                + "h1{color:#1F120C;font-size:22px;margin:0 0 10px}p{font-size:14px;line-height:1.5}</style></head>"
                + "<body><div class='card'><h1>" + title + "</h1><p>" + body + "</p></div></body></html>";
    }

    static URI buildAuthorizationUri(String clientId,
                                     String redirectUri,
                                     String state,
                                     String nonce,
                                     String codeChallenge) {
        String q = "client_id=" + urlEncode(clientId)
                + "&redirect_uri=" + urlEncode(redirectUri)
                + "&response_type=code"
                + "&scope=" + urlEncode("openid email profile")
                + "&state=" + urlEncode(state)
                + "&nonce=" + urlEncode(nonce)
                + "&code_challenge=" + urlEncode(codeChallenge)
                + "&code_challenge_method=S256"
                + "&prompt=" + urlEncode("select_account");
        return URI.create(AUTH_ENDPOINT + "?" + q);
    }

    private static TokenExchanger defaultTokenExchanger() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(12))
                .build();
        return (cfg, code, redirectUri, codeVerifier) -> {
            StringBuilder form = new StringBuilder();
            form.append("grant_type=authorization_code")
                    .append("&code=").append(urlEncode(code))
                    .append("&redirect_uri=").append(urlEncode(redirectUri))
                    .append("&client_id=").append(urlEncode(cfg.clientId()))
                    .append("&code_verifier=").append(urlEncode(codeVerifier));
            if (cfg.clientSecret() != null && !cfg.clientSecret().isBlank()) {
                form.append("&client_secret=").append(urlEncode(cfg.clientSecret()));
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(TOKEN_ENDPOINT))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(form.toString(), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, Object> body = MinimalJson.parseObject(response.body());
            if (response.statusCode() != 200) {
                Object err = body.get("error");
                throw new AuthorizationException("Google token endpoint rejected authorization ("
                        + (err != null ? err : ("HTTP " + response.statusCode())) + ").");
            }
            Object idToken = body.get("id_token");
            if (!(idToken instanceof String tok) || tok.isBlank()) {
                throw new AuthorizationException("Google token response did not contain an ID token.");
            }
            return tok;
        };
    }

    private static void launchSystemBrowser(URI uri) throws Exception {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(uri);
            return;
        }
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", uri.toString()).start();
        } else if (os.contains("mac")) {
            new ProcessBuilder("open", uri.toString()).start();
        } else {
            new ProcessBuilder("xdg-open", uri.toString()).start();
        }
    }

    static Map<String, String> parseQueryString(String rawQuery) {
        Map<String, String> map = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return map;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                map.putIfAbsent(k, v);
            }
        }
        return map;
    }

    static String sha256Base64Url(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String randomBase64Url(int numBytes) {
        byte[] bytes = new byte[numBytes];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static String urlEncode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
