package com.cyoriasmp.cyoriaauth;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

/** Small fail-closed HTTP client for the Cyoria account server game API. */
public final class CentralAccountClient {
    public record VerifyResult(boolean success, boolean verified, String username, String uuid, String error) {}
    public record RegisterResult(boolean success, boolean registered, String username, String uuid, String error) {}
    public record StatusResult(boolean success, boolean enrolled, String accountUuid, String username, boolean premiumLinked, String error) {}
    public record DeviceStart(boolean success, String deviceCode, String userCode, String verificationUri, int expiresInSeconds, int intervalSeconds, String error) {}
    public record DevicePoll(boolean success, String status, String username, String accountUuid, String error) {}
    public record LinkResult(boolean success, String discordId, String error) {}

    private final Plugin plugin;
    private volatile String baseUrl;
    private volatile String serverId;
    private volatile String serverKey;
    private volatile Duration requestTimeout;
    private final HttpClient http;

    public CentralAccountClient(Plugin plugin) {
        this.plugin = plugin;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        reload();
    }

    public void reload() {
        FileConfiguration config = plugin.getConfig();
        String url = config.getString("account.base-url", "https://account.cyoriasmp.com");
        String envUrl = System.getenv("CYORIA_ACCOUNT_URL");
        if (envUrl != null && !envUrl.isBlank()) url = envUrl;
        this.baseUrl = normalizeBaseUrl(url);
        String id = config.getString("account.server-id", "");
        if (id == null || id.isBlank()) id = System.getenv("CYORIA_GAME_SERVER_ID");
        this.serverId = id == null ? "" : id.trim();
        String key = config.getString("account.server-key", "");
        if (key == null || key.isBlank()) key = System.getenv("CYORIA_GAME_SERVER_KEY");
        this.serverKey = key == null ? "" : key.trim();
        this.requestTimeout = Duration.ofSeconds(Math.max(1, config.getInt("security.request-timeout-seconds", 5)));
    }

    public boolean configured() {
        return !baseUrl.isBlank() && !serverId.isBlank() && !serverKey.isBlank();
    }

    public String baseUrl() { return baseUrl; }
    public String serverId() { return serverId; }

    private static String normalizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String value = raw.trim();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            boolean loopback = "127.0.0.1".equals(host) || "localhost".equals(host) || "::1".equals(host);
            if (!"https".equalsIgnoreCase(scheme) && !("http".equalsIgnoreCase(scheme) && loopback)) return "";
            if (host == null || host.isBlank() || uri.getUserInfo() != null || uri.getFragment() != null) return "";
            return value;
        } catch (IllegalArgumentException invalid) {
            return "";
        }
    }

    public VerifyResult verifyPassword(String username, String password) {
        String body = "{\"username\":\"" + escape(username) + "\",\"password\":\"" + escape(password) + "\"}";
        try {
            HttpResult result = post("/api/game/auth/verify", body);
            if (result.status == 200 && bool(result.body, "verified")) {
                return new VerifyResult(true, true, text(result.body, "username", username), text(result.body, "uuid", null), null);
            }
            return new VerifyResult(false, false, null, null, text(result.body, "error", "INVALID_CREDENTIALS"));
        } catch (Exception ex) {
            return new VerifyResult(false, false, null, null, "AUTH_SERVICE_UNAVAILABLE");
        }
    }

    public RegisterResult register(String username, String password) {
        String body = "{\"username\":\"" + escape(username) + "\",\"password\":\"" + escape(password) + "\"}";
        try {
            HttpResult result = post("/api/game/auth/register", body);
            if (result.status == 200 && bool(result.body, "registered")) {
                return new RegisterResult(true, true, text(result.body, "username", username), text(result.body, "uuid", null), null);
            }
            return new RegisterResult(false, false, null, null, text(result.body, "error", "REGISTRATION_FAILED"));
        } catch (Exception ex) {
            return new RegisterResult(false, false, null, null, "AUTH_SERVICE_UNAVAILABLE");
        }
    }

    public StatusResult accountStatus(String username, String playerUuid) {
        String body = "{\"username\":\"" + escape(username) + "\""
            + (playerUuid == null || playerUuid.isBlank() ? "" : ",\"playerUuid\":\"" + escape(playerUuid) + "\"") + "}";
        try {
            HttpResult result = post("/api/game/account/status", body);
            if (result.status == 200) {
                return new StatusResult(true, bool(result.body, "enrolled"), text(result.body, "accountUuid", null),
                    text(result.body, "username", username), bool(result.body, "premiumLinked"), null);
            }
            return new StatusResult(false, false, null, null, false, "STATUS_FAILED");
        } catch (Exception ex) {
            // Central outage must fail closed: never treat the player as enrolled/linked.
            return new StatusResult(false, false, null, null, false, "IDENTITY_SERVICE_UNAVAILABLE");
        }
    }

    public DeviceStart deviceStart(String playerUuid, String playerName) {
        String body = "{\"playerUuid\":\"" + escape(playerUuid) + "\",\"playerName\":\"" + escape(playerName) + "\"}";
        try {
            HttpResult result = post("/api/game/device/start", body);
            if (result.status == 200 && bool(result.body, "success")) {
                return new DeviceStart(true, text(result.body, "deviceCode", ""), text(result.body, "userCode", ""),
                    text(result.body, "verificationUri", ""), integer(result.body, "expiresInSeconds", 600),
                    integer(result.body, "intervalSeconds", 5), null);
            }
            return new DeviceStart(false, null, null, null, 0, 0, text(result.body, "error", "DEVICE_START_FAILED"));
        } catch (Exception ex) {
            return new DeviceStart(false, null, null, null, 0, 0, "AUTH_SERVICE_UNAVAILABLE");
        }
    }

    public DevicePoll devicePoll(String playerUuid, String deviceCode) {
        String body = "{\"playerUuid\":\"" + escape(playerUuid) + "\",\"deviceCode\":\"" + escape(deviceCode) + "\"}";
        try {
            HttpResult result = post("/api/game/device/poll", body);
            if (result.status == 200) {
                return new DevicePoll(true, text(result.body, "status", "INVALID_GRANT"),
                    text(result.body, "username", null), text(result.body, "accountUuid", null),
                    text(result.body, "error", null));
            }
            return new DevicePoll(false, "ERROR", null, null, "DEVICE_POLL_FAILED");
        } catch (Exception ex) {
            return new DevicePoll(false, "ERROR", null, null, "AUTH_SERVICE_UNAVAILABLE");
        }
    }

    public LinkResult claimDiscord(String code, String playerName, String playerUuid) {
        String body = "{\"code\":\"" + escape(code) + "\",\"playerName\":\"" + escape(playerName)
            + "\",\"playerUuid\":\"" + escape(playerUuid) + "\"}";
        try {
            HttpResult result = post("/api/game/discord/claim", body);
            if (result.status == 200 && bool(result.body, "linked")) {
                return new LinkResult(true, text(result.body, "discordId", null), null);
            }
            return new LinkResult(false, null, text(result.body, "error", "LINK_FAILED"));
        } catch (Exception ex) {
            return new LinkResult(false, null, "AUTH_SERVICE_UNAVAILABLE");
        }
    }

    private HttpResult post(String path, String json) throws IOException, InterruptedException {
        if (!configured()) return new HttpResult(503, "{\"error\":\"CENTRAL_ACCOUNT_NOT_CONFIGURED\"}");
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
            .timeout(requestTimeout)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("User-Agent", "CyoriaAuth/1.0.0")
            .header("X-Cyoria-Game-Server", serverId)
            .header("X-Cyoria-Game-Key", serverKey)
            .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
            .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return new HttpResult(response.statusCode(), response.body() == null ? "" : response.body());
    }

    private record HttpResult(int status, String body) {}

    private static final Pattern STRING_FIELD = Pattern.compile("\"([A-Za-z0-9_]+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern BOOL_FIELD = Pattern.compile("\"([A-Za-z0-9_]+)\"\\s*:\\s*(true|false)");
    private static final Pattern INT_FIELD = Pattern.compile("\"([A-Za-z0-9_]+)\"\\s*:\\s*(-?\\d+)");

    private static String text(String json, String key, String fallback) {
        Matcher matcher = STRING_FIELD.matcher(json == null ? "" : json);
        while (matcher.find()) {
            if (matcher.group(1).equals(key)) return unescape(matcher.group(2));
        }
        return fallback;
    }

    private static boolean bool(String json, String key) {
        Matcher matcher = BOOL_FIELD.matcher(json == null ? "" : json);
        while (matcher.find()) {
            if (matcher.group(1).equals(key)) return Boolean.parseBoolean(matcher.group(2));
        }
        return false;
    }

    private static int integer(String json, String key, int fallback) {
        Matcher matcher = INT_FIELD.matcher(json == null ? "" : json);
        while (matcher.find()) {
            if (matcher.group(1).equals(key)) {
                try { return Integer.parseInt(matcher.group(2)); } catch (NumberFormatException ignored) { return fallback; }
            }
        }
        return fallback;
    }

    private static String escape(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.toString();
    }

    private static String unescape(String value) {
        if (value == null || value.indexOf('\\') < 0) return value == null ? null : value;
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                switch (next) {
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case 'u' -> {
                        if (i + 4 < value.length()) {
                            try { out.append((char) Integer.parseInt(value.substring(i + 1, i + 5), 16)); i += 4; }
                            catch (NumberFormatException ignored) { out.append(next); }
                        } else out.append(next);
                    }
                    default -> out.append(next);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
