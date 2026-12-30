/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.policy;

public enum PolicyDecision {
    ALLOW_SESSION,
    REQUIRE_PASSWORD,
    ALLOW_PASSWORD,
    REQUIRE_TOTP,
    REQUIRE_ENROLLMENT,
    DENY;

}

