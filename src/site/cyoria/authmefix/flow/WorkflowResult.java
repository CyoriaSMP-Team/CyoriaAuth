/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.flow;

import site.cyoria.authmefix.flow.WorkflowContext;

public record WorkflowResult(Status status, String message, WorkflowContext context) {
    public static WorkflowResult of(Status s, String m, WorkflowContext c) {
        return new WorkflowResult(s, m, c);
    }

    public static enum Status {
        ACCEPTED,
        STEP_UP_REQUIRED,
        ENROLLMENT_REQUIRED,
        DENIED,
        EXPIRED,
        INVALID,
        COMPLETED;

    }
}

