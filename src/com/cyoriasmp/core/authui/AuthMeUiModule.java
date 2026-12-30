package com.cyoriasmp.core.authui;

import com.cyoriasmp.core.module.CyoriaModule;
import com.cyoriasmp.core.authui.authentication.AuthenticationBridge;
import com.cyoriasmp.core.authui.commands.AuthMeUICommand;
import com.cyoriasmp.core.authui.configuration.SettingsManager;
import com.cyoriasmp.core.authui.dialogs.DialogManager;
import com.cyoriasmp.core.authui.listeners.AuthenticationStateListener;
import com.cyoriasmp.core.authui.listeners.ConfigurationPhaseListener;
import com.cyoriasmp.core.authui.listeners.DialogInteractionListener;
import com.cyoriasmp.core.authui.listeners.PlayerSessionListener;
import com.cyoriasmp.core.authui.statistics.AnalyticsHandler;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.logging.Level;

/**
 * AuthMeUI hosted by CyoriaCore's single Bukkit plugin lifecycle.
 *
 * The upstream AuthMeUI JavaPlugin entry point is intentionally not copied.
 * Its services and listeners receive the CyoriaCore JavaPlugin instance and
 * use a namespaced authmeui.yml file inside the CyoriaCore data folder.
 */
public final class AuthMeUiModule implements CyoriaModule {
    private final JavaPlugin plugin;
    private final boolean registerCommand;
    private final List<Listener> listeners = new ArrayList<>();

    private SettingsManager settingsManager;
    private AuthenticationBridge authBridge;
    private DialogManager dialogManager;
    private ConfigurationPhaseListener configurationPhaseListener;
    private AnalyticsHandler analyticsHandler;

    public AuthMeUiModule(JavaPlugin plugin) {
        this(plugin, true);
    }

    public AuthMeUiModule(JavaPlugin plugin, boolean registerCommand) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.registerCommand = registerCommand;
    }

    @Override
    public void enable() {
        this.settingsManager = new SettingsManager(plugin);
        this.authBridge = new AuthenticationBridge(plugin);
        this.dialogManager = new DialogManager(settingsManager, authBridge);

        if (!authBridge.isConnected()) {
            plugin.getLogger().log(
                Level.SEVERE,
                "Failed to connect to AuthMe for AuthMeUI; UI functionality will be limited."
            );
        }

        DialogInteractionListener interactionListener = new DialogInteractionListener(
            plugin,
            authBridge,
            dialogManager,
            settingsManager
        );

        if (settingsManager.useConfigurationPhase()) {
            this.configurationPhaseListener = new ConfigurationPhaseListener(
                plugin,
                authBridge,
                dialogManager,
                settingsManager
            );
            interactionListener.setConfigurationPhaseListener(configurationPhaseListener);
            registerListener(configurationPhaseListener);
            plugin.getLogger().info(
                "AuthMeUI configuration-phase authentication enabled."
            );
        } else {
            registerListener(new PlayerSessionListener(plugin, authBridge, dialogManager));
        }

        registerListener(interactionListener);
        registerListener(new AuthenticationStateListener(plugin, authBridge, dialogManager));

        if (registerCommand) {
            PluginCommand command = plugin.getCommand("authmeui");
            if (command == null) {
                throw new IllegalStateException("Missing merged command: authmeui");
            }
            AuthMeUICommand commandHandler = new AuthMeUICommand(
                settingsManager,
                authBridge,
                dialogManager
            );
            command.setExecutor(commandHandler);
            command.setTabCompleter(commandHandler);
        }

        if (settingsManager.isMetricsEnabled()) {
            this.analyticsHandler = new AnalyticsHandler(plugin);
        }

        plugin.getLogger().info(
            "AuthMeUI module enabled (Paper Dialog API; "
                + (settingsManager.useConfigurationPhase() ? "configuration-phase" : "post-join")
                + ")."
        );
    }

    private void registerListener(Listener listener) {
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        listeners.add(listener);
    }

    @Override
    public void disable() {
        for (Listener listener : listeners) {
            HandlerList.unregisterAll(listener);
        }
        listeners.clear();
        configurationPhaseListener = null;
        analyticsHandler = null;
        dialogManager = null;
        authBridge = null;
        settingsManager = null;
    }

    public SettingsManager getSettingsManager() {
        return settingsManager;
    }

    public AuthenticationBridge getAuthBridge() {
        return authBridge;
    }

    public DialogManager getDialogManager() {
        return dialogManager;
    }

    public ConfigurationPhaseListener getConfigurationPhaseListener() {
        return configurationPhaseListener;
    }
}
