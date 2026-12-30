package com.touchsmp.optimizer.telemetry;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.UUID;

/**
 * Detects whether an online player is Java or Bedrock (via Floodgate API when installed,
 * safely falling back to dot-prefix check when Floodgate is absent).
 */
public final class PlatformDetector {
    private static volatile boolean floodgateChecked = false;
    private static volatile boolean floodgatePresent = false;

    private PlatformDetector() {}

    public static void refreshHook() {
        floodgatePresent = Bukkit.getPluginManager().isPluginEnabled("floodgate");
        floodgateChecked = true;
    }

    public static boolean isBedrock(Player player) {
        if (player == null) return false;
        if (!floodgateChecked) refreshHook();
        if (floodgatePresent) {
            try {
                if (FloodgateHook.isBedrock(player.getUniqueId())) {
                    return true;
                }
            } catch (Throwable ignored) {
                floodgatePresent = false;
            }
        }
        return player.getName().startsWith(".");
    }

    public static String label(Player player) {
        return isBedrock(player) ? "[Bedrock]" : "[Java]";
    }

    public static boolean hasFloodgate() {
        if (!floodgateChecked) refreshHook();
        return floodgatePresent;
    }

    // Isolated inner class so JVM never tries to load FloodgateApi if plugin isn't installed.
    private static final class FloodgateHook {
        private static boolean isBedrock(UUID uuid) {
            return FloodgateApi.getInstance().isFloodgatePlayer(uuid);
        }
    }
}
