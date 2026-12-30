/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.api;

import java.util.Optional;
import java.util.UUID;
import site.cyoria.authmefix.flow.WorkflowContext;

public interface AuthenticationWorkflowService {
    public Optional<WorkflowContext> activeWorkflow(UUID var1);

    public Optional<WorkflowContext> workflow(String var1);

    public boolean approveExternal(String var1);

    public boolean denyExternal(String var1);
}

