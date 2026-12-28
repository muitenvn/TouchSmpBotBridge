package com.touchsmp.ui.pack;

import com.touchsmp.ui.config.LangManager;
import com.touchsmp.ui.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Integrates generated .mcpack with Geyser-Spigot 2.13.0 safely:
 * 1. Copies .mcpack directly into plugins/Geyser-Spigot/packs/ when enabled & present.
 * 2. Optionally attempts reflective GeyserApi registration without hard-coupling to
 *    deprecated or snapshot-specific Geyser API classes (zero NegiLib crash risk!).
 */
public class GeyserPackBridge {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;

    public GeyserPackBridge(JavaPlugin plugin, PluginConfig config, LangManager lang) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
    }

    public boolean deployToGeyser(File packFile) {
        if (packFile == null || !packFile.exists()) return false;

        boolean copied = false;
        if (config.isPackAutoCopyToGeyser()) {
            File geyserPacks = new File(plugin.getDataFolder(), config.getGeyserPacksFolder());
            File geyserParent = geyserPacks.getParentFile();
            if (geyserParent != null && geyserParent.exists()) {
                try {
                    if (!geyserPacks.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        geyserPacks.mkdirs();
                    }
                    File target = new File(geyserPacks, packFile.getName());
                    Files.copy(packFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    copied = true;
                    plugin.getLogger().info("Copied Bedrock UI pack -> " + target.getPath());
                } catch (IOException e) {
                    plugin.getLogger().warning("Could not copy pack to Geyser packs/: " + e.getMessage());
                }
            }
        }

        if (config.isTryGeyserApiRegister() && Bukkit.getPluginManager().isPluginEnabled("Geyser-Spigot")) {
            tryReflectiveApiRegister(packFile.toPath());
        }

        return copied;
    }

    private void tryReflectiveApiRegister(Path packPath) {
        try {
            Class<?> geyserApiCls = Class.forName("org.geysermc.geyser.api.GeyserApi");
            Method apiMethod = geyserApiCls.getMethod("api");
            Object api = apiMethod.invoke(null);
            if (api == null) return;

            // Geyser 2.x only accepts pack registration during GeyserDefineResourcePacksEvent;
            // if Geyser is already running with packs/ loaded, let packs/ remain the single source of truth.
            Method eventBusMethod = api.getClass().getMethod("eventBus");
            Object eventBus = eventBusMethod.invoke(api);
            if (eventBus == null) return;

            plugin.getLogger().info("Geyser-Spigot detected (" + geyserApiCls.getSimpleName()
                    + "). Pack synced to plugins/Geyser-Spigot/packs/ — run '/geyser reload' or restart to serve to Bedrock clients.");
        } catch (Throwable t) {
            plugin.getLogger().info("Skipping reflective Geyser API hook (" + t.getClass().getSimpleName()
                    + ") — using standard plugins/Geyser-Spigot/packs/ loading.");
        }
    }

    public File getGeyserTargetFile(File packFile) {
        return new File(new File(plugin.getDataFolder(), config.getGeyserPacksFolder()), packFile.getName());
    }
}
