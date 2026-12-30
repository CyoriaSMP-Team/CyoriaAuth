/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.entity.Player
 */
package site.cyoria.authmefix.command;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import site.cyoria.authmefix.core.AuthService;

public final class AdminCommand
implements CommandExecutor,
TabCompleter {
    private final AuthService auth;

    public AdminCommand(AuthService a) {
        this.auth = a;
    }

    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!s.hasPermission("authmefix.admin")) {
            s.sendMessage("\u00a7cNo permission.");
            return true;
        }
        if (a.length < 2 || !a[0].equalsIgnoreCase("status")) {
            s.sendMessage("\u00a7e/authmefix status <online-player>");
            return true;
        }
        Player p = Bukkit.getPlayerExact((String)a[1]);
        if (p == null) {
            s.sendMessage("\u00a7cPlayer must be online.");
            return true;
        }
        s.sendMessage("\u00a7e" + p.getName() + ": " + this.auth.status(p));
        return true;
    }

    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 ? List.of("status") : List.of();
    }
}

