package com.cyoriasmp.core.auth;

import com.cyoriasmp.core.module.CyoriaModule;
import fr.xephi.authme.api.v3.AuthMeApi;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;
import site.cyoria.authmefix.api.OptionalApiServer;
import site.cyoria.authmefix.auth.AuthMeAdapter;
import site.cyoria.authmefix.command.AdminCommand;
import site.cyoria.authmefix.command.SecurityCommand;
import site.cyoria.authmefix.command.TwoFactorCommand;
import site.cyoria.authmefix.core.AuthService;
import site.cyoria.authmefix.core.Settings;
import site.cyoria.authmefix.data.Database;
import site.cyoria.authmefix.data.SecurityRepository;
import site.cyoria.authmefix.listener.PlayerListener;

import java.util.Objects;

/**
 * Hosts AuthMeFIX inside CyoriaCore's single Bukkit plugin lifecycle.
 *
 * AuthMeFIX's original JavaPlugin entry point is intentionally not used. The
 * service, repository, commands and listener are attached to CyoriaCore so
 * the final artifact has one plugin identity and one enable/disable sequence.
 */
public final class AuthMeFixModule implements CyoriaModule {
    private final JavaPlugin plugin;
    private final boolean registerCommands;
    private AuthService auth;
    private OptionalApiServer apiServer;

    public AuthMeFixModule(JavaPlugin plugin) {
        this(plugin, true);
    }

    public AuthMeFixModule(JavaPlugin plugin, boolean registerCommands) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.registerCommands = registerCommands;
    }

    @Override
    public void enable() throws Exception {
        Settings settings = Settings.load(plugin);
        AuthMeApi api = AuthMeApi.getInstance();
        if (api == null) {
            throw new IllegalStateException(
                "AuthMeFIX requires the standalone AuthMeReloaded public API"
            );
        }

        Database database = new Database(settings.database(), plugin.getLogger());
        database.migrate();
        SecurityRepository repository = new SecurityRepository(database);
        this.auth = new AuthService(
            plugin,
            settings,
            repository,
            new AuthMeAdapter(api),
            plugin.getLogger()
        );
        this.apiServer = new OptionalApiServer(this.auth, this.auth, settings.api());

        plugin.getServer().getPluginManager().registerEvents(
            new PlayerListener(this.auth),
            plugin
        );
        if (registerCommands) {
            register("twofactor", new TwoFactorCommand(this.auth));
            // /email is owned by AuthMeReloaded in the merged artifact. AuthMeFIX
            // keeps email workflow methods for its API/admin integrations without
            // replacing AuthMe's native command and subcommands.
            register("security", new SecurityCommand(this.auth));
            register("authmefix", new AdminCommand(this.auth));
        }

        this.auth.start();
        this.apiServer.start();
        plugin.getLogger().info(
            "AuthMeFIX module enabled with AuthMe " + api.getPluginVersion()
        );
    }

    private void register(String name, Object executor) {
        PluginCommand command = plugin.getCommand(name);
        if (command == null) {
            throw new IllegalStateException("Missing merged command: " + name);
        }
        command.setExecutor((CommandExecutor) executor);
        command.setTabCompleter((TabCompleter) executor);
    }

    public AuthService getAuthService() {
        if (this.auth == null) {
            throw new IllegalStateException("AuthMeFIX module is not enabled");
        }
        return this.auth;
    }

    /** Explicit name for callers so it is not confused with CyoriaCore's AuthService facade. */
    public AuthService getWorkflowService() {
        return this.getAuthService();
    }

    @Override
    public void disable() {
        if (this.apiServer != null) {
            this.apiServer.stop();
            this.apiServer = null;
        }
        if (this.auth != null) {
            this.auth.stop();
            this.auth = null;
        }
    }
}
