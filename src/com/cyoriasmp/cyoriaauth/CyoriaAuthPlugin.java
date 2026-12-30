package com.cyoriasmp.cyoriaauth;

import com.cyoriasmp.core.auth.AuthMeFixModule;
import com.cyoriasmp.core.authui.AuthMeUiModule;
import com.cyoriasmp.core.scheduler.FoliaScheduler;
import fr.xephi.authme.api.v3.AuthMeApi;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

/**
 * CyoriaAuth — GPL-3.0 account/auth bridge for AuthMe servers.
 *
 * Extracts and decouples the authentication pieces previously embedded in
 * CyoriaCore (AuthMeFIX + AuthMeUI + LauncherSSO + VerifyBridge) and connects
 * them to the central account service at https://account.cyoriasmp.com.
 */
public final class CyoriaAuthPlugin extends JavaPlugin implements Listener {
    private CentralAccountClient central;
    private AuthMeFixModule authMeFix;
    private AuthMeUiModule authMeUi;
    private final Map<UUID, PendingDevice> pendingDevices = new ConcurrentHashMap<>();

    private record PendingDevice(String deviceCode, ScheduledTask pollTask) {}

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.central = new CentralAccountClient(this);

        try {
            this.authMeFix = new AuthMeFixModule(this);
            this.authMeFix.enable();
        } catch (Throwable error) {
            getLogger().log(Level.WARNING, "AuthMeFIX module failed to enable: " + error.getMessage(), error);
            this.authMeFix = null;
        }
        try {
            this.authMeUi = new AuthMeUiModule(this);
            this.authMeUi.enable();
        } catch (Throwable error) {
            getLogger().log(Level.WARNING, "AuthMeUI module failed to enable: " + error.getMessage(), error);
            this.authMeUi = null;
        }

        bind("verify", this::onVerify);
        bind("device", (sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("This command must be used in game.");
                return true;
            }
            startDeviceFlow(player);
            return true;
        });
        bind("cyoriaauth", this::onAdmin);

        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("CyoriaAuth enabled (central=" + (central.configured() ? central.baseUrl() : "NOT CONFIGURED") + ")");
    }

    @Override
    public void onDisable() {
        for (PendingDevice pending : pendingDevices.values()) {
            if (pending.pollTask() != null) pending.pollTask().cancel();
        }
        pendingDevices.clear();
        if (authMeFix != null) {
            try { authMeFix.disable(); } catch (Throwable ignored) { }
            authMeFix = null;
        }
        if (authMeUi != null) {
            try { authMeUi.disable(); } catch (Throwable ignored) { }
            authMeUi = null;
        }
    }

    private void bind(String command, CommandExecutor executor) {
        if (getCommand(command) == null) {
            getLogger().warning("Missing command in plugin.yml: " + command);
            return;
        }
        getCommand(command).setExecutor(executor);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!getConfig().getBoolean("launcher-sso.enabled", true)
                || !getConfig().getBoolean("launcher-sso.auto-start", false)) return;
        Player player = event.getPlayer();
        FoliaScheduler.runForPlayer(this, player, () -> {
            AuthMeApi api = AuthMeApi.getInstance();
            if (api != null && api.isAuthenticated(player)) return;
            startDeviceFlow(player);
        }, null);
    }

    private boolean onVerify(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command must be used in game.");
            return true;
        }
        if (args.length != 1 || !args[0].matches("[0-9]{6}")) {
            player.sendMessage("§cUsage: /verify <6-digit-code>");
            return true;
        }
        String code = args[0];
        String name = player.getName();
        String uuid = player.getUniqueId().toString();
        Bukkit.getAsyncScheduler().runNow(this, task -> {
            CentralAccountClient.LinkResult result = central.claimDiscord(code, name, uuid);
            FoliaScheduler.runForPlayer(this, player, () -> {
                if (!player.isOnline()) return;
                if (result.success()) {
                    player.sendMessage("§a✅ Discord account linked via account.cyoriasmp.com");
                } else {
                    player.sendMessage("§cยืนยันตัวตนไม่สำเร็จ: " + safe(result.error()));
                }
            }, null);
        });
        return true;
    }

    private boolean onAdmin(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("cyoriaauth.admin")) {
            sender.sendMessage("§cNo permission.");
            return true;
        }
        String sub = args.length == 0 ? "status" : args[0].toLowerCase();
        if (sub.equals("reload")) {
            reloadConfig();
            central.reload();
            sender.sendMessage("§aCyoriaAuth config reloaded.");
            return true;
        }
        if (sub.equals("status")) {
            sender.sendMessage("§eCyoriaAuth status");
            sender.sendMessage("§7- Central: §f" + (central.configured() ? central.baseUrl() + " (server " + central.serverId() + ")" : "not configured"));
            sender.sendMessage("§7- AuthMeFIX: §f" + (authMeFix != null ? "enabled" : "disabled"));
            sender.sendMessage("§7- AuthMeUI: §f" + (authMeUi != null ? "enabled" : "disabled"));
            return true;
        }
        sender.sendMessage("§cUsage: /cyoriaauth <status|reload>");
        return true;
    }

    private void startDeviceFlow(Player player) {
        if (!getConfig().getBoolean("launcher-sso.enabled", true)) {
            player.sendMessage("§cLauncher SSO is disabled.");
            return;
        }
        if (!central.configured()) {
            player.sendMessage("§cCentral account service is not configured on this server.");
            return;
        }
        UUID playerId = player.getUniqueId();
        PendingDevice existing = pendingDevices.remove(playerId);
        if (existing != null && existing.pollTask() != null) existing.pollTask().cancel();

        Bukkit.getAsyncScheduler().runNow(this, task -> {
            CentralAccountClient.DeviceStart start = central.deviceStart(playerId.toString(), player.getName());
            FoliaScheduler.runForPlayer(this, player, () -> {
                if (!player.isOnline()) return;
                if (!start.success()) {
                    player.sendMessage("§cไม่สามารถเริ่ม Launcher SSO ได้: " + safe(start.error()));
                    return;
                }
                String uri = start.verificationUri() == null || start.verificationUri().isBlank()
                    ? getConfig().getString("launcher-sso.verification-uri", "https://account.cyoriasmp.com/device")
                    : start.verificationUri();
                player.sendMessage("§e[Cyoria] §fเปิด " + uri + " แล้วกรอกรหัส §a" + start.userCode()
                    + " §fเพื่อยืนยันบัญชี (หมดอายุใน " + (start.expiresInSeconds() / 60) + " นาที)");
                long period = Math.max(2, start.intervalSeconds());
                ScheduledTask poll = Bukkit.getAsyncScheduler().runAtFixedRate(this, pollTask -> {
                    if (!player.isOnline()) {
                        pendingDevices.remove(playerId);
                        pollTask.cancel();
                        return;
                    }
                    CentralAccountClient.DevicePoll result = central.devicePoll(playerId.toString(), start.deviceCode());
                    if (!result.success() || "ERROR".equals(result.status())) return;
                    switch (result.status()) {
                        case "PENDING", "SLOW_DOWN" -> { }
                        case "APPROVED" -> {
                            pollTask.cancel();
                            pendingDevices.remove(playerId);
                            FoliaScheduler.runForPlayer(this, player, () -> completeLogin(player, result), null);
                        }
                        case "EXPIRED", "INVALID_GRANT" -> {
                            pollTask.cancel();
                            pendingDevices.remove(playerId);
                            FoliaScheduler.runForPlayer(this, player, () -> {
                                if (player.isOnline()) player.sendMessage("§cDevice code หมดอายุหรือถูกยกเลิก กรุณาพิมพ์ /device ใหม่");
                            }, null);
                        }
                        default -> { }
                    }
                }, 3L, period, TimeUnit.SECONDS);
                pendingDevices.put(playerId, new PendingDevice(start.deviceCode(), poll));
            }, null);
        });
    }

    private void completeLogin(Player player, CentralAccountClient.DevicePoll result) {
        if (!player.isOnline()) return;
        AuthMeApi api = AuthMeApi.getInstance();
        if (api == null) {
            player.sendMessage("§cAuthMe is unavailable; cannot complete login.");
            return;
        }
        try {
            if (result.username() == null || !result.username().equalsIgnoreCase(player.getName())) {
                player.sendMessage("§cDevice code นี้ผูกกับบัญชีอื่น ไม่สามารถเข้าสู่ระบบได้");
                return;
            }
            CentralAccountClient.StatusResult status = central.accountStatus(player.getName(), player.getUniqueId().toString());
            if (!status.success() || !status.enrolled()) {
                player.sendMessage("§cบัญชีกลางยังไม่ได้ลงทะเบียน enrollment ไม่สำเร็จ");
                return;
            }
            api.forceLogin(player);
            player.sendMessage("§a[Cyoria] Signed in with your Cyoria Account");
        } catch (Throwable error) {
            player.sendMessage("§cไม่สามารถเข้าสู่ระบบได้: central account unavailable (fail closed)");
        }
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }
}
