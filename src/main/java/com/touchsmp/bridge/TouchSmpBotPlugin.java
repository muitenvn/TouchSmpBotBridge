package com.touchsmp.bridge;

import com.touchsmp.bridge.action.BotActionService;
import com.touchsmp.bridge.action.ChatPromptManager;
import com.touchsmp.bridge.api.BotApiService;
import com.touchsmp.bridge.command.BotCommand;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.hud.BotHudService;
import com.touchsmp.bridge.item.RemoteItemService;
import com.touchsmp.bridge.kit.BotKitService;
import com.touchsmp.bridge.security.AccessGuard;
import com.touchsmp.bridge.ui.bedrock.BedrockFormMenu;
import com.touchsmp.bridge.ui.java.JavaGuiMenu;
import com.touchsmp.bridge.update.ServerAutoUpdater;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Main plugin entrypoint wiring configuration, data.yml, kits.yml, security guard,
 * backend API client (b-tver synced), shared business actions, live HUD, PDC remote item,
 * Bedrock Touch-First Forms, Java Chest GUI, and safe server-v* auto-updater.
 */
public class TouchSmpBotPlugin extends JavaPlugin {
    private PluginConfig pluginConfig;
    private LangManager langManager;
    private AccessGuard accessGuard;
    private BotApiService apiService;
    private BotActionService actionService;
    private BotKitService kitService;
    private ChatPromptManager chatPromptManager;
    private BotHudService hudService;
    private RemoteItemService remoteItemService;
    private ServerAutoUpdater autoUpdater;
    private BedrockFormMenu bedrockMenu;
    private JavaGuiMenu javaMenu;
    private boolean floodgateEnabled = false;

    @Override
    public void onEnable() {
        this.pluginConfig = new PluginConfig(this);
        this.langManager = new LangManager(this, pluginConfig);
        this.floodgateEnabled = Bukkit.getPluginManager().isPluginEnabled("floodgate");
        this.accessGuard = new AccessGuard(this, pluginConfig, floodgateEnabled);
        this.apiService = new BotApiService(this, pluginConfig, langManager, accessGuard);
        this.actionService = new BotActionService(pluginConfig, langManager, accessGuard, apiService);
        this.kitService = new BotKitService(this, pluginConfig, langManager, accessGuard, actionService, apiService);
        this.chatPromptManager = new ChatPromptManager(this, langManager);
        this.hudService = new BotHudService(this, pluginConfig, langManager, accessGuard, apiService, actionService);
        this.remoteItemService = new RemoteItemService(this, pluginConfig, langManager, accessGuard, this::openMenuFor);
        this.autoUpdater = new ServerAutoUpdater(this, pluginConfig, langManager, accessGuard);
        this.javaMenu = new JavaGuiMenu(
                pluginConfig, langManager, accessGuard, apiService,
                actionService, kitService, hudService, chatPromptManager, this::reloadAll
        );
        if (this.floodgateEnabled) {
            this.bedrockMenu = new BedrockFormMenu(
                    pluginConfig, langManager, accessGuard, apiService,
                    actionService, kitService, hudService, this::reloadAll
            );
            getLogger().info("Floodgate detected -> Bedrock Touch-First Cumulus Forms enabled.");
        }

        Bukkit.getPluginManager().registerEvents(remoteItemService, this);
        Bukkit.getPluginManager().registerEvents(javaMenu, this);
        Bukkit.getPluginManager().registerEvents(chatPromptManager, this);
        Bukkit.getPluginManager().registerEvents(hudService, this);
        Bukkit.getPluginManager().registerEvents(autoUpdater, this);

        BotCommand botCommand = new BotCommand(
                this, pluginConfig, langManager, accessGuard,
                apiService, actionService, kitService, remoteItemService, hudService, autoUpdater
        );
        PluginCommand cmd = getCommand("bot");
        if (cmd != null) {
            cmd.setExecutor(botCommand);
            cmd.setTabCompleter(botCommand);
        }

        hudService.start();
        autoUpdater.start();

        getLogger().info("TouchSmpBotBridge v" + getDescription().getVersion()
                + " enabled! (lang=" + langManager.getActiveLang()
                + ", floodgate=" + floodgateEnabled
                + ", kits=" + kitService.getKits().size()
                + ", keySource=" + pluginConfig.getApiKeySource()
                + ", autoUpdate=" + autoUpdater.isEnabled() + ")");

        if (!pluginConfig.hasApiKey()) {
            getLogger().warning("MOD_API_KEY is missing! Please configure plugins/TouchSmpBotBridge/secrets.yml or TSMP_MOD_API_KEY env var.");
        }

        if (pluginConfig.getLifecycleBoolean("auto-start", true)) {
            int delaySec = Math.max(5, pluginConfig.raw().getInt("auto-lifecycle.start-delay-seconds", 15));
            int maxRetries = Math.max(1, pluginConfig.raw().getInt("auto-lifecycle.max-retries", 4));
            int retryInterval = Math.max(10, pluginConfig.raw().getInt("auto-lifecycle.retry-interval-seconds", 20));
            getLogger().info("[AutoStart] Scheduled automatic Bot start in " + delaySec + "s...");
            Bukkit.getScheduler().runTaskLater(this,
                    () -> apiService.wakePing(ok -> apiService.autoStartBotSequence(1, maxRetries, retryInterval)),
                    delaySec * 20L);
        }
    }

    @Override
    public void onDisable() {
        if (autoUpdater != null) {
            autoUpdater.stop();
        }
        if (hudService != null) {
            hudService.stop();
        }
        if (apiService != null && pluginConfig != null
                && pluginConfig.getLifecycleBoolean("auto-stop-on-shutdown", true)) {
            apiService.stopBotSyncOnShutdown();
        }
    }

    public void reloadAll() {
        pluginConfig.reload();
        langManager.reload();
        kitService.reload();
        apiService.rebuildHttpClient();
        hudService.start();
        autoUpdater.start();
    }

    public void openMenuFor(Player player, boolean quick) {
        if (!accessGuard.isAuthorized(player, true, "openMenu")) {
            player.sendMessage(langManager.msg("no-permission"));
            return;
        }
        if (floodgateEnabled && bedrockMenu != null && accessGuard.isBedrockPlayer(player)) {
            if (quick) bedrockMenu.openQuickMenuDirect(player);
            else bedrockMenu.openMainMenu(player);
        } else {
            if (quick) javaMenu.openQuickMenuDirect(player);
            else javaMenu.openMainMenu(player);
        }
    }

    public void openKitsMenuFor(Player player) {
        if (!accessGuard.isAuthorized(player, true, "openKits")) {
            player.sendMessage(langManager.msg("no-permission"));
            return;
        }
        if (floodgateEnabled && bedrockMenu != null && accessGuard.isBedrockPlayer(player)) {
            bedrockMenu.openKitsMenuDirect(player);
        } else {
            javaMenu.openKitsMenuDirect(player);
        }
    }
}
