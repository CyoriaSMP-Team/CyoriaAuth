package com.cyoriasmp.core.auth;

import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * The only credential boundary used by CyoriaCore features.
 *
 * AuthMe remains the password/hash storage implementation for the current
 * migration.  Callers must not access AuthMeApi or the AuthMe database
 * directly; that boundary is owned by AuthMeAuthService.
 */
public interface AuthService {
    boolean isRegistered(String username);

    UUID resolveUuid(String username);

    AuthResult verifyPassword(String username, String password);

    boolean register(String username, String password);

    boolean changePassword(String username, String newPassword);

    boolean isAuthenticated(UUID playerId);

    AuthResult login(Player player, String password);

    boolean logout(UUID playerId);
}
