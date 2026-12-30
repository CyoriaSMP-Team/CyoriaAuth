/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.entity.Player
 *  org.bukkit.event.Event
 *  org.bukkit.event.HandlerList
 */
package site.cyoria.authmefix.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public final class AuthMeFixStepUpRequiredEvent
extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final String contextId;

    public AuthMeFixStepUpRequiredEvent(Player player, String contextId) {
        this.player = player;
        this.contextId = contextId;
    }

    public Player getPlayer() {
        return this.player;
    }

    public String getContextId() {
        return this.contextId;
    }

    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}

