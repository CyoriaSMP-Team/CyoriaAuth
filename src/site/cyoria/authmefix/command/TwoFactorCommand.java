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

public final class TwoFactorCommand
implements CommandExecutor,
TabCompleter {
    private final AuthService auth;

    public TwoFactorCommand(AuthService a) {
        this.auth = a;
    }

    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player)) {
            s.sendMessage("Players only.");
            return true;
        }
        Player p = (Player)s;
        if (a.length == 0) {
            p.sendMessage("\u00a7e/twofactor setup|confirm|code|recovery|regenerate|disable");
            return true;
        }
        String r = switch (a[0].toLowerCase()) {
            case "setup" -> this.auth.beginTotp(p);
            case "confirm" -> {
                if (a.length > 1) {
                    yield this.auth.confirmTotp(p, a[1]);
                }
                yield "Usage: /twofactor confirm <code>";
            }
            case "code" -> {
                if (a.length > 1) {
                    yield this.auth.verifyTotp(p, a[1]);
                }
                yield "Usage: /twofactor code <code>";
            }
            case "recovery" -> {
                if (a.length > 1) {
                    yield this.auth.verifyRecovery(p, a[1]);
                }
                yield "Usage: /twofactor recovery <code>";
            }
            case "regenerate" -> this.auth.regenerateRecovery(p);
            case "disable" -> this.auth.disableTotp(p);
            default -> "Unknown twofactor action.";
        };
        p.sendMessage("\u00a7e" + r);
        return true;
    }

    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 ? List.of("setup", "confirm", "code", "recovery", "regenerate", "disable") : List.of();
    }
}

