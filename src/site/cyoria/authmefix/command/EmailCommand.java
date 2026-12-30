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

import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import site.cyoria.authmefix.core.AuthService;

public final class EmailCommand
implements CommandExecutor,
TabCompleter {
    private final AuthService auth;

    public EmailCommand(AuthService a) {
        this.auth = a;
    }

    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        String string;
        if (!(s instanceof Player)) {
            s.sendMessage("Players only.");
            return true;
        }
        Player p = (Player)s;
        if (a.length == 0) {
            string = "Usage: /email add <address> or /email verify <code>";
        } else {
            switch (a[0].toLowerCase()) {
                case "add": {
                    if (a.length > 1) {
                        string = this.auth.startEmail(p, a[1]);
                        break;
                    }
                    string = "Usage: /email add <address>";
                    break;
                }
                case "verify": {
                    if (a.length > 1) {
                        string = this.auth.verifyEmail(p, a[1]);
                        break;
                    }
                    string = "Usage: /email verify <code>";
                    break;
                }
                case "resend": {
                    string = this.auth.resendEmail(p);
                    break;
                }
                default: {
                    string = "Unknown email action.";
                }
            }
        }
        String r = string;
        p.sendMessage("\u00a7e" + r);
        return true;
    }

    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 ? List.of("add", "verify", "resend") : List.of();
    }
}

