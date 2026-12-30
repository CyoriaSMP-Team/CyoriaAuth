/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  fr.xephi.authme.api.v3.AuthMeApi
 *  org.bukkit.Bukkit
 *  org.bukkit.command.CommandSender
 *  org.bukkit.entity.Player
 */
package site.cyoria.authmefix.auth;

import fr.xephi.authme.api.v3.AuthMeApi;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class AuthMeAdapter {
    private final AuthMeApi api;

    public AuthMeAdapter(AuthMeApi api) {
        this.api = api;
    }

    public boolean registered(Player player) {
        return this.api.isRegistered(player.getName());
    }

    public boolean verifyPassword(Player player, String password) {
        return this.api.checkPassword(player.getName(), password);
    }

    public void finaliseLogin(Player player) {
        this.api.forceLogin(player);
    }

    public void logout(Player player) {
        this.api.forceLogout(player);
    }

    public void syncVerifiedEmail(Player player, String email) {
        Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("authme setemail " + player.getName() + " " + email));
    }
}

