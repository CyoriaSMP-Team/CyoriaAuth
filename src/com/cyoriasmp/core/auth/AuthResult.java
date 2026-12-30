package com.cyoriasmp.core.auth;

/**
 * Password/authentication outcome shared by Minecraft commands and internal
 * HTTP callers.  It deliberately contains no password, hash, or token.
 */
public record AuthResult(
    boolean success,
    boolean registered,
    boolean secondFactorRequired,
    String message
) {
    public static AuthResult success(String message) {
        return new AuthResult(true, true, false, message);
    }

    public static AuthResult secondFactorRequired(String message) {
        return new AuthResult(false, true, true, message);
    }

    public static AuthResult notRegistered() {
        return new AuthResult(false, false, false, "User is not registered.");
    }

    public static AuthResult invalidPassword() {
        return new AuthResult(false, true, false, "Invalid username or password.");
    }

    public static AuthResult failure(String message) {
        return new AuthResult(false, false, false, message);
    }
}
