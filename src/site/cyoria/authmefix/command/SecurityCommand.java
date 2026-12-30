/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.entity.Player
 */
package site.cyoria.authmefix.command;

import java.util.Date;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import site.cyoria.authmefix.core.AuthService;
import site.cyoria.authmefix.data.SecurityRepository;

public final class SecurityCommand
implements CommandExecutor,
TabCompleter {
    private final AuthService auth;

    public SecurityCommand(AuthService a) {
        this.auth = a;
    }

    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player)) {
            s.sendMessage("Players only.");
            return true;
        }
        Player p = (Player)s;
        if (a.length == 0 || a[0].equalsIgnoreCase("sessions")) {
            for (SecurityRepository.Session x : this.auth.sessions(p)) {
                p.sendMessage("\u00a7e" + x.id() + " | " + x.authLevel() + " | expires " + String.valueOf(new Date(x.expiresAt())) + (x.revokedAt() > 0L ? " | revoked" : ""));
            }
            return true;
        }
        if (a[0].equalsIgnoreCase("logout") && a.length > 1) {
            p.sendMessage(this.auth.revoke(p, a[1]) ? "\u00a7aSession revoked." : "\u00a7cSession not found.");
            return true;
        }
        if (a[0].equalsIgnoreCase("reauth") && a.length > 1) {
            p.sendMessage("\u00a7e" + this.auth.reauthenticate(p, a[1]));
            return true;
        }
        if (a[0].equalsIgnoreCase("external")) {
            p.sendMessage("\u00a7e" + this.auth.requestExternalApproval(p));
            return true;
        }
        p.sendMessage("\u00a7e/security sessions|logout <session-id>|reauth <password>|external");
        return true;
    }

    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 ? List.of("sessions", "logout", "reauth", "external") : List.of();
    }
}

