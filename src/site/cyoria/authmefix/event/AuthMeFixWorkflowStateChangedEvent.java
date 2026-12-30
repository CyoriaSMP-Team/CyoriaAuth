/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.event.Event
 *  org.bukkit.event.HandlerList
 */
package site.cyoria.authmefix.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import site.cyoria.authmefix.flow.WorkflowContext;
import site.cyoria.authmefix.flow.WorkflowState;

public final class AuthMeFixWorkflowStateChangedEvent
extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final WorkflowContext workflow;
    private final WorkflowState previous;

    public AuthMeFixWorkflowStateChangedEvent(WorkflowContext workflow, WorkflowState previous) {
        this.workflow = workflow;
        this.previous = previous;
    }

    public WorkflowContext getWorkflow() {
        return this.workflow;
    }

    public WorkflowState getPreviousState() {
        return this.previous;
    }

    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}

