/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.flow;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import site.cyoria.authmefix.flow.WorkflowState;

public final class WorkflowContext {
    private final String id = UUID.randomUUID().toString();
    private final UUID playerId;
    private final Purpose purpose;
    private final String ipHash;
    private final long expiresAt;
    private final Set<String> riskFlags = new LinkedHashSet<String>();
    private WorkflowState state = WorkflowState.JOINED;
    private int failedPasswords;

    public WorkflowContext(UUID playerId, Purpose purpose, String ipHash, long expiresAt) {
        this.playerId = playerId;
        this.purpose = purpose;
        this.ipHash = ipHash;
        this.expiresAt = expiresAt;
    }

    public String id() {
        return this.id;
    }

    public UUID playerId() {
        return this.playerId;
    }

    public Purpose purpose() {
        return this.purpose;
    }

    public String ipHash() {
        return this.ipHash;
    }

    public long expiresAt() {
        return this.expiresAt;
    }

    public WorkflowState state() {
        return this.state;
    }

    public void transition(WorkflowState next) {
        this.state = next;
    }

    public boolean expired() {
        return Instant.now().toEpochMilli() > this.expiresAt;
    }

    public void failedPassword() {
        ++this.failedPasswords;
        this.riskFlags.add("FAILED_PASSWORD");
    }

    public int failedPasswords() {
        return this.failedPasswords;
    }

    public Set<String> riskFlags() {
        return Set.copyOf(this.riskFlags);
    }

    public void risk(String flag) {
        this.riskFlags.add(flag);
    }

    public static enum Purpose {
        LOGIN,
        EMAIL_VERIFICATION,
        SENSITIVE_ACTION,
        EXTERNAL_APPROVAL;

    }
}

