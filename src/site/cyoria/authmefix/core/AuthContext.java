/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.core;

import java.time.Instant;
import java.util.UUID;

public final class AuthContext {
    private final UUID uuid;
    private final String id;
    private final String ipHash;
    private final long expiresAt;
    private State state;
    private int failedPasswords;

    public AuthContext(UUID uuid, String ipHash, long expiresAt) {
        this.uuid = uuid;
        this.ipHash = ipHash;
        this.expiresAt = expiresAt;
        this.id = UUID.randomUUID().toString();
        this.state = State.PASSWORD_REQUIRED;
    }

    public UUID uuid() {
        return this.uuid;
    }

    public String id() {
        return this.id;
    }

    public String ipHash() {
        return this.ipHash;
    }

    public State state() {
        return this.state;
    }

    public void state(State s) {
        this.state = s;
    }

    public boolean expired() {
        return Instant.now().toEpochMilli() > this.expiresAt;
    }

    public int failedPasswords() {
        return this.failedPasswords;
    }

    public void failPassword() {
        ++this.failedPasswords;
    }

    public static enum State {
        PASSWORD_REQUIRED,
        TOTP_REQUIRED,
        AUTHENTICATED,
        DENIED,
        EXPIRED;

    }
}

