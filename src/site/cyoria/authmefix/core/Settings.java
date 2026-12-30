/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 */
package site.cyoria.authmefix.core;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.time.Duration;
import java.util.Base64;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import site.cyoria.authmefix.core.Crypto;

public record Settings(String database, String encryptionKey, Duration contextTimeout, boolean sessionsEnabled, Duration sessionLifetime, boolean invalidateIp, boolean mfaEnabled, MfaMode defaultMode, boolean onSessionExpired, boolean onIpChange, boolean onFailedPasswords, int failedThreshold, Duration emailExpiry, Duration resendCooldown, int emailAttempts, MailSettings mail, ApiSettings api) {
    public static Settings load(JavaPlugin plugin) {
        ConfigurationSection c;
        org.bukkit.plugin.Plugin authMe = plugin.getServer().getPluginManager().getPlugin("AuthMe");
        File authMeFolder = authMe != null ? authMe.getDataFolder() : new File(plugin.getDataFolder(), "authme");
        File file = new File(authMeFolder, "config.yml");
        YamlConfiguration root = new YamlConfiguration();
        root.options().parseComments(true);
        try {
            root.load(file);
        }
        catch (Exception e) {
            throw new IllegalStateException("Cannot read AuthMe config: " + String.valueOf(file), e);
        }
        boolean changed = Settings.addDefaults(root);
        changed |= Settings.migrateLegacyDatabase(root, authMeFolder, plugin);
        if (root.getString("AuthMeFIX.encryption-key", "").isBlank()) {
            root.set("AuthMeFIX.encryption-key", (Object)Base64.getEncoder().encodeToString(Crypto.random(32)));
            changed = true;
            plugin.getLogger().warning("Generated AuthMeFIX encryption-key inside AuthMe/config.yml; back it up.");
        }
        if (changed) {
            try {
                root.save(file);
                plugin.getLogger().info("Added missing AuthMeFIX settings to AuthMe/config.yml.");
            }
            catch (Exception e) {
                throw new IllegalStateException("Cannot update AuthMe config: " + String.valueOf(file), e);
            }
        }
        if ((c = root.getConfigurationSection("AuthMeFIX")) == null) {
            throw new IllegalStateException("AuthMeFIX section is unavailable in AuthMe/config.yml");
        }
        return new Settings(c.getString("database"), c.getString("encryption-key"), Settings.duration(c.getString("context-timeout")), c.getBoolean("sessions.enabled"), Settings.duration(c.getString("sessions.lifetime")), c.getBoolean("sessions.invalidate-on-ip-change"), c.getBoolean("mfa.enabled"), Settings.mode(c.getString("mfa.default-mode")), c.getBoolean("mfa.on-session-expired"), c.getBoolean("mfa.on-ip-change"), c.getBoolean("mfa.on-recent-failed-passwords"), c.getInt("mfa.failed-password-threshold"), Settings.duration(c.getString("email.code-expiry")), Settings.duration(c.getString("email.resend-cooldown")), c.getInt("email.max-attempts"), Settings.authMeMail(root), new ApiSettings(c.getBoolean("api.enabled"), c.getString("api.bind", "127.0.0.1"), c.getInt("api.port", 8787), c.getString("api.bearer-token", "")));
    }

    private static boolean addDefaults(YamlConfiguration c) {
        boolean changed = false;
        changed |= Settings.put(c, "AuthMeFIX.database", "jdbc:sqlite:plugins/AuthMe/authmefix.db");
        changed |= Settings.put(c, "AuthMeFIX.encryption-key", "");
        changed |= Settings.put(c, "AuthMeFIX.context-timeout", "5m");
        changed |= Settings.put(c, "AuthMeFIX.sessions.enabled", true);
        changed |= Settings.put(c, "AuthMeFIX.sessions.lifetime", "7d");
        changed |= Settings.put(c, "AuthMeFIX.sessions.invalidate-on-ip-change", false);
        changed |= Settings.put(c, "AuthMeFIX.mfa.enabled", true);
        changed |= Settings.put(c, "AuthMeFIX.mfa.default-mode", "OPTIONAL");
        changed |= Settings.put(c, "AuthMeFIX.mfa.on-session-expired", false);
        changed |= Settings.put(c, "AuthMeFIX.mfa.on-ip-change", true);
        changed |= Settings.put(c, "AuthMeFIX.mfa.on-recent-failed-passwords", true);
        changed |= Settings.put(c, "AuthMeFIX.mfa.failed-password-threshold", 3);
        changed |= Settings.put(c, "AuthMeFIX.email.code-expiry", "15m");
        changed |= Settings.put(c, "AuthMeFIX.email.resend-cooldown", "60s");
        changed |= Settings.put(c, "AuthMeFIX.email.max-attempts", 5);
        changed |= Settings.put(c, "AuthMeFIX.api.enabled", false);
        changed |= Settings.put(c, "AuthMeFIX.api.bind", "127.0.0.1");
        changed |= Settings.put(c, "AuthMeFIX.api.port", 8787);
        return changed |= Settings.put(c, "AuthMeFIX.api.bearer-token", "");
    }

    private static boolean migrateLegacyDatabase(YamlConfiguration config, File authMeFolder, JavaPlugin plugin) {
        String legacyUrl = "jdbc:sqlite:plugins/AuthMeFIX/authmefix.db";
        if (!legacyUrl.equals(config.getString("AuthMeFIX.database"))) {
            return false;
        }
        File legacy = new File("plugins/AuthMeFIX/authmefix.db").getAbsoluteFile();
        File target = new File(authMeFolder, "authmefix.db").getAbsoluteFile();
        if (legacy.isFile() && !target.exists()) {
            try {
                File parent = target.getParentFile();
                if (parent != null) {
                    Files.createDirectories(parent.toPath(), new FileAttribute[0]);
                }
                Files.copy(legacy.toPath(), target.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
                plugin.getLogger().info("Copied legacy AuthMeFIX database to " + String.valueOf(target));
            } catch (Exception copyFailure) {
                throw new IllegalStateException("Cannot migrate legacy AuthMeFIX database", copyFailure);
            }
        }
        config.set("AuthMeFIX.database", (Object)"jdbc:sqlite:plugins/AuthMe/authmefix.db");
        return true;
    }

    private static boolean put(YamlConfiguration c, String path, Object value) {
        if (c.contains(path)) {
            return false;
        }
        c.set(path, value);
        return true;
    }

    private static MailSettings authMeMail(YamlConfiguration c) {
        String account = c.getString("Email.mailAccount", "");
        String password = c.getString("Email.mailPassword", "");
        String oauth2Token = c.getString("Email.emailOauth2Token", "");
        String from = c.getString("Email.mailAddress", account);
        return new MailSettings(!account.isBlank() && (!password.isBlank() || !oauth2Token.isBlank()), c.getString("Email.mailSMTP", ""), c.getInt("Email.mailPort", 465), account, password, from, c.getString("Email.mailSenderName", ""), c.getBoolean("Email.useTls", true), c.getBoolean("Email.sslCheckServerIdentity", true), oauth2Token);
    }

    private static MfaMode mode(String value) {
        try {
            return MfaMode.valueOf(value.toUpperCase());
        }
        catch (Exception ignored) {
            return MfaMode.OPTIONAL;
        }
    }

    private static Duration duration(String raw) {
        if (raw == null || raw.isBlank()) {
            return Duration.ZERO;
        }
        raw = raw.trim().toLowerCase();
        long number = Long.parseLong(raw.replaceAll("[^0-9]", ""));
        if (raw.endsWith("d")) {
            return Duration.ofDays(number);
        }
        if (raw.endsWith("h")) {
            return Duration.ofHours(number);
        }
        if (raw.endsWith("m")) {
            return Duration.ofMinutes(number);
        }
        return Duration.ofSeconds(number);
    }

    public byte[] key() {
        try {
            byte[] decoded = Base64.getDecoder().decode(this.encryptionKey);
            return decoded.length == 32 ? decoded : new byte[]{};
        }
        catch (Exception ignored) {
            return new byte[0];
        }
    }

    public static enum MfaMode {
        OFF,
        OPTIONAL,
        RISK_BASED,
        STRICT,
        REQUIRED_ENROLLMENT;

    }

    public record MailSettings(boolean enabled, String host, int port, String username, String password, String from, String senderName, boolean port25UseTls, boolean checkServerIdentity, String oauth2Token) {
    }

    public record ApiSettings(boolean enabled, String bind, int port, String bearerToken) {
    }
}
