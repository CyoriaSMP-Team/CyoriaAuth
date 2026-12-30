package com.cyoriasmp.core.auth;

import fr.xephi.authme.api.v3.AuthMeApi;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * AuthService backed by the existing AuthMe database/API and the merged
 * AuthMeFIX workflow for in-game authentication.
 */
public final class AuthMeAuthService implements AuthService {
    private final AuthMeApi authMe;
    private final AuthMeFixModule authMeFix;

    public AuthMeAuthService(AuthMeApi authMe, AuthMeFixModule authMeFix) {
        this.authMe = Objects.requireNonNull(authMe, "authMe");
        this.authMeFix = authMeFix;
    }

    @Override
    public boolean isRegistered(String username) {
        return username != null && !username.isBlank() && this.authMe.isRegistered(username);
    }

    @Override
    public UUID resolveUuid(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        Player online = Bukkit.getPlayerExact(username);
        return online != null ? online.getUniqueId() : Bukkit.getOfflinePlayer(username).getUniqueId();
    }

    @Override
    public AuthResult verifyPassword(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            return AuthResult.invalidPassword();
        }
        if (!this.isRegistered(username)) {
            return AuthResult.notRegistered();
        }
        try {
            return this.authMe.checkPassword(username, password)
                ? AuthResult.success("Password verified.")
                : AuthResult.invalidPassword();
        } catch (RuntimeException ignored) {
            // Do not expose AuthMe/database details to a public caller.
            return AuthResult.invalidPassword();
        }
    }

    @Override
    public boolean register(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            return false;
        }
        if (this.isRegistered(username)) {
            return false;
        }
        try {
            return this.authMe.registerPlayer(username, password);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    @Override
    public boolean changePassword(String username, String newPassword) {
        if (username == null || username.isBlank() || newPassword == null || newPassword.isEmpty()) {
            return false;
        }
        try {
            Method method = this.authMe.getClass().getMethod("changePassword", String.class, String.class);
            method.invoke(this.authMe, username, newPassword);
            return true;
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException ignored) {
            return false;
        }
    }

    @Override
    public boolean isAuthenticated(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        Player player = Bukkit.getPlayer(playerId);
        return player != null && this.authMe.isAuthenticated(player);
    }

    @Override
    public AuthResult login(Player player, String password) {
        if (player == null || password == null || password.isEmpty()) {
            return AuthResult.invalidPassword();
        }
        if (!this.isRegistered(player.getName())) {
            return AuthResult.notRegistered();
        }

        // AuthMeFIX owns the in-game workflow, including session resume and
        // optional/required TOTP.  The result message is shown to the player;
        // no credential is logged or returned to the caller.
        if (this.authMeFix != null && this.authMeFix.getWorkflowService() != null) {
            String message = this.authMeFix.getWorkflowService().login(player, password);
            if (message != null && message.contains("Login approved")) {
                return AuthResult.success(message);
            }
            if (message != null && (message.contains("Two-factor") || message.contains("2FA") || message.contains("authenticator"))) {
                return AuthResult.secondFactorRequired(message);
            }
            return new AuthResult(false, true, false, message == null ? "Login failed." : message);
        }

        AuthResult verified = this.verifyPassword(player.getName(), password);
        if (!verified.success()) {
            return verified;
        }
        this.authMe.forceLogin(player);
        return AuthResult.success("Login approved.");
    }

    @Override
    public boolean logout(UUID playerId) {
        Player player = playerId == null ? null : Bukkit.getPlayer(playerId);
        if (player == null) {
            return false;
        }
        try {
            this.authMe.forceLogout(player);
            if (this.authMeFix != null && this.authMeFix.getWorkflowService() != null) {
                this.authMeFix.getWorkflowService().leave(player);
            }
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }
}
