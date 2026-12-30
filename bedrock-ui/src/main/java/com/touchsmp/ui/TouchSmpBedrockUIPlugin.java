package com.touchsmp.ui;

import com.touchsmp.ui.command.TsuiCommand;
import com.touchsmp.ui.config.LangManager;
import com.touchsmp.ui.config.PlayerPrefsStore;
import com.touchsmp.ui.config.PluginConfig;
import com.touchsmp.ui.menu.ActionExecutor;
import com.touchsmp.ui.menu.MenuManager;
import com.touchsmp.ui.menu.MenuRenderer;
import com.touchsmp.ui.model.MenuDefinition;
import com.touchsmp.ui.pack.BedrockPackGenerator;
import com.touchsmp.ui.pack.GeyserPackBridge;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;

/**
 * Main entrypoint for TouchSmpBedrockUI:
 * - Paper 1.21.4 + Geyser 2.13.0 + Floodgate 2.2.5 companion plugin (ZERO NegiLib).
 * - Bedrock (MCPE): YAML-driven horizontal/grid/staggered JSON UI via .mcpack + SimpleForm title flags.
 * - Per-player UI mode preference (grid | chest | classic) saved in data.yml.
 * - Java Edition: Classic Chest GUI (never forces Bedrock forms on Java).
 */
public class TouchSmpBedrockUIPlugin extends JavaPlugin {
    private PluginConfig pluginConfig;
    private LangManager langManager;
    private PlayerPrefsStore playerPrefs;
    private ActionExecutor actionExecutor;
    private MenuRenderer menuRenderer;
    private MenuManager menuManager;
    private BedrockPackGenerator packGenerator;
    private GeyserPackBridge geyserBridge;
    private boolean floodgateEnabled;
    private boolean lastCopySucceeded;

    @Override
    public void onEnable() {
        this.pluginConfig = new PluginConfig(this);
        this.langManager = new LangManager(this, pluginConfig);
        this.playerPrefs = new PlayerPrefsStore(this);
        this.floodgateEnabled = Bukkit.getPluginManager().isPluginEnabled("floodgate");

        this.actionExecutor = new ActionExecutor(this, pluginConfig, langManager, this::openMenuById);
        this.menuRenderer = new MenuRenderer(this, pluginConfig, langManager, playerPrefs, actionExecutor, floodgateEnabled);
        this.menuManager = new MenuManager(this, pluginConfig, langManager, menuRenderer::open);
        this.packGenerator = new BedrockPackGenerator(getDataFolder(),
                BedrockPackGenerator.PackOptions.fromConfig(pluginConfig, getDescription().getVersion(),
                        langManager.color(langManager.get("pack.mode-footer-label"))));
        this.geyserBridge = new GeyserPackBridge(this, pluginConfig, langManager);

        this.menuManager.reload();
        Bukkit.getPluginManager().registerEvents(menuRenderer, this);

        PluginCommand cmd = getCommand("tsui");
        if (cmd != null) {
            TsuiCommand exec = new TsuiCommand(this, langManager, playerPrefs, menuManager, menuRenderer);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }

        if (!floodgateEnabled) {
            getLogger().warning("Floodgate not detected — Java Chest GUI works, Bedrock forms disabled.");
        }

        if (pluginConfig.isPackAutoBuildOnStart()) {
            try {
                BedrockPackGenerator.BuildResult res = rebuildPack(false);
                getLogger().info("Generated " + res.packFile().getName()
                        + " v" + res.version()
                        + " (" + res.menuCount() + " menu(s), " + res.variantCount() + " layout variant(s)).");
            } catch (Exception e) {
                getLogger().warning("Could not auto-generate .mcpack on startup: " + e.getMessage());
            }
        }

        getLogger().info("TouchSmpBedrockUI v" + getDescription().getVersion()
                + " enabled! (lang=" + langManager.getActiveLang()
                + ", menus=" + menuManager.getMenus().size()
                + ", floodgate=" + floodgateEnabled + ")");
    }

    public void reloadAll() {
        pluginConfig.reload();
        langManager.reload();
        playerPrefs.reload();
        menuManager.reload();
        this.packGenerator = new BedrockPackGenerator(getDataFolder(),
                BedrockPackGenerator.PackOptions.fromConfig(pluginConfig, getDescription().getVersion(),
                        langManager.color(langManager.get("pack.mode-footer-label"))));
    }

    public BedrockPackGenerator.BuildResult rebuildPack(boolean manualTrigger) throws IOException {
        boolean bump = manualTrigger && pluginConfig.isAutoBumpVersion();
        BedrockPackGenerator.BuildResult res = packGenerator.generate(menuManager.getMenus(), bump);
        this.lastCopySucceeded = geyserBridge.deployToGeyser(res.packFile());
        return res;
    }

    public boolean isLastCopySucceeded() {
        return lastCopySucceeded;
    }

    private void openMenuById(Player player, String id) {
        MenuDefinition menu = menuManager.getMenu(id);
        if (menu == null) {
            player.sendMessage(langManager.msg("menu-not-found", "menu", id));
            return;
        }
        menuRenderer.open(player, menu);
    }
}
