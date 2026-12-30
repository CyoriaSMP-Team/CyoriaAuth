package com.cyoriasmp.core.scheduler;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class FoliaScheduler {
    private FoliaScheduler() {
    }

    public static void runForSender(Plugin plugin, CommandSender sender, Runnable task) {
        runForSender(plugin, sender, task, null);
    }

    public static void runForSender(Plugin plugin, CommandSender sender, Runnable task, Runnable retired) {
        if (sender instanceof Player player) {
            runForPlayer(plugin, player, task, retired);
        } else {
            plugin.getServer().getGlobalRegionScheduler().run(plugin, ignored -> task.run());
        }
    }

    public static void runForPlayer(Plugin plugin, Player player, Runnable task, Runnable retired) {
        player.getScheduler().run(plugin, ignored -> task.run(), retired);
    }
}
