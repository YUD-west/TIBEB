package com.tibeb.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Runtime Google OAuth 2.0 Desktop Client configuration loaded externally from JVM properties,
 * environment variables, or an untracked local properties file (never embedded in source code).
 */
public final class GoogleOAuthConfig {

    public static final String PROP_CLIENT_ID = "tibeb.google.clientId";
    public static final String PROP_CLIENT_SECRET = "tibeb.google.clientSecret";
    public static final String ENV_CLIENT_ID = "TIBEB_GOOGLE_CLIENT_ID";
    public static final String ENV_CLIENT_SECRET = "TIBEB_GOOGLE_CLIENT_SECRET";
    public static final String CONFIG_FILE_NAME = "google-oauth.properties";

    private final String clientId;
    private final String clientSecret;
    private final Path configFilePath;

    public GoogleOAuthConfig(String clientId, String clientSecret, Path configFilePath) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
        this.configFilePath = configFilePath;
    }

    public static GoogleOAuthConfig load(Path dataDirectory) {
        String id = firstNonBlank(
                System.getProperty(PROP_CLIENT_ID),
                System.getenv(ENV_CLIENT_ID));
        String secret = firstNonBlank(
                System.getProperty(PROP_CLIENT_SECRET),
                System.getenv(ENV_CLIENT_SECRET));

        Path file = dataDirectory != null ? dataDirectory.resolve(CONFIG_FILE_NAME) : null;
        if (id.isEmpty() && file != null && Files.isRegularFile(file)) {
            Properties props = new Properties();
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
                id = firstNonBlank(props.getProperty("clientId"), props.getProperty("client_id"));
                if (secret.isEmpty()) {
                    secret = firstNonBlank(props.getProperty("clientSecret"), props.getProperty("client_secret"));
                }
            } catch (IOException ignored) {
                // Treated cleanly as unconfigured if unreadable.
            }
        }
        return new GoogleOAuthConfig(id, secret, file);
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }

    public boolean isConfigured() {
        return !clientId.isEmpty();
    }

    public String clientId() {
        return clientId;
    }

    public String clientSecret() {
        return clientSecret;
    }

    public Path configFilePath() {
        return configFilePath;
    }

    public String setupInstructions() {
        String pathNote = configFilePath != null
                ? configFilePath.toAbsolutePath().toString()
                : "%LOCALAPPDATA%\\TIBEB\\google-oauth.properties";
        return "Google Sign-In requires a Google Cloud Desktop OAuth Client ID (no credentials are embedded in source). "
                + "Configure " + ENV_CLIENT_ID + " (and optional " + ENV_CLIENT_SECRET + ") in your environment or place "
                + "clientId=<your-desktop-client-id> inside:\n" + pathNote;
    }

    @Override
    public String toString() {
        return "GoogleOAuthConfig[configured=" + isConfigured() + "]";
    }
}
