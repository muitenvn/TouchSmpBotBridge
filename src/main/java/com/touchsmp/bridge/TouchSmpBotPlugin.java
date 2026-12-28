package com.touchsmp.bridge;

import com.touchsmp.bridge.action.BotActionService;
import com.touchsmp.bridge.action.ChatPromptManager;
import com.touchsmp.bridge.api.BotApiService;
import com.touchsmp.bridge.command.BotCommand;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.hud.BotHudService;
import com.touchsmp.bridge.item.RemoteItemService;
import com.touchsmp.bridge.security.AccessGuard;
import com.touchsmp.bridge.ui.bedrock.BedrockFormMenu;
import com.touchsmp.bridge.ui.java.JavaGuiMenu;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Main plugin entrypoint wiring configuration, security guard, backend API client,
 * shared business actions, live HUD, PDC remote item, Bedrock Forms, and Java Chest GUI.
 */
public class TouchSmpBotPlugin extends JavaPlugin {
    private PluginConfig pluginConfig;
    private LangManager langManager;
    private AccessGuard accessGuard;
    private BotApiService apiService;
    private BotActionService actionService;
    private ChatPromptManager chatPromptManager;
    private BotHudService hudService;
    private RemoteItemService remoteItemService;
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
        this.chatPromptManager = new ChatPromptManager(this, langManager);
        this.hudService = new BotHudService(this, pluginConfig, langManager, accessGuard, apiService, actionService);
        this.remoteItemService = new RemoteItemService(this, pluginConfig, langManager, accessGuard, this::openMenuFor);
        this.javaMenu = new JavaGuiMenu(
                pluginConfig, langManager, accessGuard, apiService,
                actionService, hudService, chatPromptManager, this::reloadAll
        );
        if (this.floodgateEnabled) {
            this.bedrockMenu = new BedrockFormMenu(
                    pluginConfig, langManager, accessGuard, apiService,
                    actionService, hudService, this::reloadAll
            );
            getLogger().info("Floodgate detected -> Bedrock Cumulus Forms enabled.");
        }

        // Register event listeners
        Bukkit.getPluginManager().registerEvents(remoteItemService, this);
        Bukkit.getPluginManager().registerEvents(javaMenu, this);
        Bukkit.getPluginManager().registerEvents(chatPromptManager, this);
        Bukkit.getPluginManager().registerEvents(hudService, this);

        // Register /bot command and strict TabCompleter
        BotCommand botCommand = new BotCommand(
                this, pluginConfig, langManager, accessGuard,
                apiService, actionService, remoteItemService, hudService
        );
        PluginCommand cmd = getCommand("bot");
        if (cmd != null) {
            cmd.setExecutor(botCommand);
            cmd.setTabCompleter(botCommand);
        }

        // Start shared BossBar / ActionBar HUD service
        hudService.start();

        getLogger().info("TouchSmpBotBridge v" + getDescription().getVersion()
                + " enabled! (lang=" + langManager.getActiveLang()
                + ", floodgate=" + floodgateEnabled
                + ", keySource=" + pluginConfig.getApiKeySource() + ")");

        if (!pluginConfig.hasApiKey()) {
            getLogger().warning("MOD_API_KEY is missing! Please configure plugins/TouchSmpBotBridge/secrets.yml or TSMP_MOD_API_KEY env var.");
        }

        if (pluginConfig.raw().getBoolean("auto-lifecycle.auto-start", true)) {
            int delaySec = Math.max(5, pluginConfig.raw().getInt("auto-lifecycle.start-delay-seconds", 15));
            int maxRetries = Math.max(1, pluginConfig.raw().getInt("auto-lifecycle.max-retries", 4));
            int retryInterval = Math.max(10, pluginConfig.raw().getInt("auto-lifecycle.retry-interval-seconds", 20));
            getLogger().info("[AutoStart] Scheduled automatic Bot start in " + delaySec + "s...");
            Bukkit.getScheduler().runTaskLater(this,
                    () -> apiService.autoStartBotSequence(1, maxRetries, retryInterval),
                    delaySec * 20L);
        }
    }

    @Override
    public void onDisable() {
        if (hudService != null) {
            hudService.stop();
        }
        if (apiService != null && pluginConfig != null
                && pluginConfig.raw().getBoolean("auto-lifecycle.auto-stop-on-shutdown", true)) {
            apiService.stopBotSyncOnShutdown();
        }
    }

    public void reloadAll() {
        pluginConfig.reload();
        langManager.reload();
        apiService.rebuildHttpClient();
        hudService.start();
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
}
