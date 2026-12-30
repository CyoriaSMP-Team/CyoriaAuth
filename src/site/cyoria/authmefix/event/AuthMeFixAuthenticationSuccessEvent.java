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

public final class AuthMeFixAuthenticationSuccessEvent
extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final String level;

    public AuthMeFixAuthenticationSuccessEvent(Player player, String level) {
        this.player = player;
        this.level = level;
    }

    public Player getPlayer() {
        return this.player;
    }

    public String getAuthLevel() {
        return this.level;
    }

    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}

