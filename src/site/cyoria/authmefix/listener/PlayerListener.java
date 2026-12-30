/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerCommandPreprocessEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 */
package site.cyoria.authmefix.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import site.cyoria.authmefix.core.AuthService;

public final class PlayerListener
implements Listener {
    private final AuthService auth;

    public PlayerListener(AuthService auth) {
        this.auth = auth;
    }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        this.auth.join(e.getPlayer());
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        this.auth.leave(e.getPlayer());
    }

    @EventHandler(priority=EventPriority.LOWEST, ignoreCancelled=true)
    public void login(PlayerCommandPreprocessEvent e) {
        String[] p = e.getMessage().trim().split("\\s+");
        String root = p[0].toLowerCase();
        if (root.equals("/login") || root.equals("/l") || root.equals("/log")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage("\u00a7e" + (p.length < 2 ? "Usage: /login <password>" : this.auth.login(e.getPlayer(), p[1])));
        }
    }
}
