package com.touchsmp.bridge.security;

import com.touchsmp.bridge.config.PluginConfig;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Strict security guard enforcing whitelist-only access independently of OP or wildcard permissions.
 * Runtime edits (allow/block/UUID bindings) are saved inside data.yml so config.yml comments remain intact.
 */
public class AccessGuard {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final boolean floodgatePresent;
    private final Map<String, Long> deniedLogCooldown = new ConcurrentHashMap<>();

    public AccessGuard(JavaPlugin plugin, PluginConfig config, boolean floodgatePresent) {
        this.plugin = plugin;
        this.config = config;
        this.floodgatePresent = floodgatePresent;
    }

    public boolean isBedrockPlayer(Player player) {
        if (player == null) return false;
        if (floodgatePresent) {
            try {
                if (FloodgateApi.getInstance().isFloodgatePlayer(player.getUniqueId())) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    public boolean isAuthorized(Player player) {
        return isAuthorized(player, false, null);
    }

    public boolean isAuthorized(Player player, boolean logIfDenied, String context) {
        if (player == null) return false;
        String name = player.getName();
        String lowerName = name.toLowerCase(Locale.ROOT);

        // 1. Explicit blocklist always wins
        if (containsIgnoreCase(getBlockedPlayers(), name)) {
            if (logIfDenied) logDenied(player, "blocked-list", context);
            return false;
        }

        // 2. Strict whitelist-only check (independent from OP / permissions)
        boolean whitelistOnly = config.raw().getBoolean("security.whitelist-only", true);
        boolean allowed = whitelistOnly
                ? containsIgnoreCase(getAllowedPlayers(), name)
                : player.hasPermission("touchsmp.bot");

        if (!allowed) {
            if (logIfDenied) logDenied(player, whitelistOnly ? "not-whitelisted" : "no-perm", context);
            return false;
        }

        // 3. Anti-spoof for Bedrock "." prefixed names when Floodgate is active
        if (floodgatePresent && name.startsWith(".") && !isBedrockPlayer(player)) {
            if (logIfDenied) logDenied(player, "spoofed-bedrock-prefix", context);
            return false;
        }

        // 4. UUID binding check / first-login binding (persisted in data.yml)
        if (config.raw().getBoolean("security.bind-uuid-on-first-join", true)) {
            String uuidKey = encodeKey(lowerName);
            String boundPath = "security.bound-uuids." + uuidKey;
            String boundUuid = config.data().getString(boundPath, "");
            if (boundUuid == null || boundUuid.trim().isEmpty()) {
                boundUuid = config.raw().getString(boundPath, "");
            }
            String actualUuid = player.getUniqueId().toString();
            if (boundUuid == null || boundUuid.trim().isEmpty()) {
                if (containsIgnoreCase(getAllowedPlayers(), name)) {
                    config.data().set(boundPath, actualUuid);
                    config.saveData();
                    plugin.getLogger().info("[Security] Bound UUID for whitelisted user " + name + " -> " + actualUuid);
                }
            } else if (!boundUuid.trim().equalsIgnoreCase(actualUuid)) {
                if (logIfDenied) logDenied(player, "uuid-mismatch", context);
                return false;
            }
        }

        return true;
    }

    public List<String> getAllowedPlayers() {
        List<String> out = new ArrayList<>();
        for (String s : config.raw().getStringList("security.allowed-players")) addUniqueIgnoreCase(out, s);
        for (String s : config.data().getStringList("security.extra-allowed")) addUniqueIgnoreCase(out, s);
        return out;
    }

    public List<String> getBlockedPlayers() {
        List<String> out = new ArrayList<>();
        for (String s : config.raw().getStringList("security.blocked-players")) addUniqueIgnoreCase(out, s);
        for (String s : config.data().getStringList("security.blocked")) addUniqueIgnoreCase(out, s);
        return out;
    }

    public void allowPlayer(String target) {
        String clean = target.trim();
        removeIgnoreCaseData("security.blocked", clean);
        if (!containsIgnoreCase(config.raw().getStringList("security.allowed-players"), clean)) {
            addIgnoreCaseData("security.extra-allowed", clean);
        }
        config.saveData();
    }

    public void blockPlayer(String target) {
        String clean = target.trim();
        removeIgnoreCaseData("security.extra-allowed", clean);
        addIgnoreCaseData("security.blocked", clean);
        config.saveData();
    }

    public boolean unblockPlayer(String target) {
        boolean removed = removeIgnoreCaseData("security.blocked", target.trim());
        if (removed) config.saveData();
        return removed;
    }

    public boolean unbindUuid(String target) {
        String clean = target.trim().toLowerCase(Locale.ROOT);
        String key = encodeKey(clean);
        ConfigurationSection sec = config.data().getConfigurationSection("security.bound-uuids");
        if (sec != null && sec.contains(key)) {
            config.data().set("security.bound-uuids." + key, null);
            config.saveData();
            return true;
        }
        return false;
    }

    private String encodeKey(String lowerName) {
        return lowerName.replace(".", "_dot_");
    }

    private boolean containsIgnoreCase(List<String> list, String target) {
        for (String item : list) {
            if (item != null && item.trim().equalsIgnoreCase(target)) return true;
        }
        return false;
    }

    private void addUniqueIgnoreCase(List<String> list, String target) {
        if (target == null || target.trim().isEmpty()) return;
        String clean = target.trim();
        if (!containsIgnoreCase(list, clean)) list.add(clean);
    }

    private boolean addIgnoreCaseData(String path, String target) {
        List<String> list = new ArrayList<>(config.data().getStringList(path));
        if (containsIgnoreCase(list, target)) return false;
        list.add(target);
        config.data().set(path, list);
        return true;
    }

    private boolean removeIgnoreCaseData(String path, String target) {
        List<String> list = new ArrayList<>(config.data().getStringList(path));
        boolean removed = list.removeIf(s -> s != null && s.trim().equalsIgnoreCase(target));
        if (removed) config.data().set(path, list);
        return removed;
    }

    private void logDenied(Player player, String reason, String context) {
        if (!config.raw().getBoolean("security.log-denied", true)) return;
        String mapKey = player.getName() + ":" + reason;
        long now = System.currentTimeMillis();
        Long last = deniedLogCooldown.get(mapKey);
        if (last != null && now - last < 5000L) return;
        deniedLogCooldown.put(mapKey, now);
        plugin.getLogger().warning("[Security] Denied " + player.getName()
                + " (uuid=" + player.getUniqueId() + ", bedrock=" + isBedrockPlayer(player)
                + ", op=" + player.isOp() + ", reason=" + reason
                + (context != null ? ", via=" + context : "") + ")");
    }
}
