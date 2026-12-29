package com.touchsmp.bridge.hud;

import com.touchsmp.bridge.action.BotActionService;
import com.touchsmp.bridge.api.ApiState;
import com.touchsmp.bridge.api.BotApiService;
import com.touchsmp.bridge.api.BotStateSnapshot;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.security.AccessGuard;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared live HUD (BossBar + ActionBar) for both Java and Bedrock players without
 * requiring any client mod installation. Only polls the Render API when at least
 * one authorized player has the HUD enabled.
 */
public class BotHudService implements Listener {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;
    private final BotApiService api;
    private final BotActionService actions;

    private final Set<UUID> enabledPlayers = ConcurrentHashMap.newKeySet();
    private BossBar bossBar;
    private BukkitTask renderTask;
    private BukkitTask pollTask;

    public BotHudService(
            JavaPlugin plugin,
            PluginConfig config,
            LangManager lang,
            AccessGuard guard,
            BotApiService api,
            BotActionService actions
    ) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        this.api = api;
        this.actions = actions;
    }

    public void start() {
        stop();
        this.bossBar = Bukkit.createBossBar("TouchSMP Bot", BarColor.GREEN, BarStyle.SOLID);
        this.bossBar.setVisible(false);

        if (config.raw().getBoolean("hud.enabled-by-default", false)) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (guard.isAuthorized(p)) {
                    enabledPlayers.add(p.getUniqueId());
                }
            }
        }

        // Update UI bars every 2 seconds locally (zero network cost)
        this.renderTask = Bukkit.getScheduler().runTaskTimer(plugin, this::renderHud, 40L, 40L);

        // Poll Render API only when someone actively views the HUD (default 20s saves Render Free hours)
        int pollSec = Math.max(5, Math.min(120, config.raw().getInt("hud.poll-interval-seconds", 20)));
        this.pollTask = Bukkit.getScheduler().runTaskTimer(plugin, this::pollIfActive, pollSec * 20L, pollSec * 20L);
    }

    public void stop() {
        if (renderTask != null) {
            renderTask.cancel();
            renderTask = null;
        }
        if (pollTask != null) {
            pollTask.cancel();
            pollTask = null;
        }
        if (bossBar != null) {
            bossBar.removeAll();
            bossBar.setVisible(false);
        }
    }

    public boolean isEnabledFor(Player player) {
        return player != null && enabledPlayers.contains(player.getUniqueId());
    }

    public boolean toggle(Player player) {
        if (!guard.isAuthorized(player, true, "hud.toggle")) return false;
        UUID uuid = player.getUniqueId();
        if (enabledPlayers.contains(uuid)) {
            enabledPlayers.remove(uuid);
            if (bossBar != null) bossBar.removePlayer(player);
            player.sendMessage(lang.msg("hud-disabled"));
            return false;
        }
        enabledPlayers.add(uuid);
        api.fetchStateSilent(this::renderHud);
        renderHud();
        player.sendMessage(lang.msg("hud-enabled"));
        return true;
    }

    private void pollIfActive() {
        if (enabledPlayers.isEmpty()) return;
        ApiState stNow = api.getApiState();
        if (stNow == ApiState.AUTH_FAILED || stNow == ApiState.INSTANCE_MISMATCH) return;
        // Skip spamming Render Free when bot is explicitly stopped and was checked within last 60s
        BotStateSnapshot snap = api.getCachedState();
        if ("stopped".equalsIgnoreCase(snap.runtimeStatus)
                && System.currentTimeMillis() - snap.lastUpdatedMs < 60_000L) {
            return;
        }
        boolean anyOnline = false;
        for (UUID uuid : enabledPlayers) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline() && guard.isAuthorized(p)) {
                anyOnline = true;
                break;
            }
        }
        if (anyOnline) {
            api.fetchStateSilent(null);
        }
    }

    private void renderHud() {
        if (bossBar == null) return;
        boolean showBoss = config.raw().getBoolean("hud.show-bossbar", true);
        boolean showAction = config.raw().getBoolean("hud.show-actionbar", true);

        BotStateSnapshot st = api.getCachedState();
        ApiState apiState = api.getApiState();
        String botName = actions.getActiveBotName();
        boolean onlineServer = actions.findOnlineBot() != null;
        String statusBadge = st.getStatusBadge(lang, apiState, onlineServer);

        double progress = 1.0;
        BarColor color = BarColor.GREEN;
        if (apiState == ApiState.AUTH_FAILED || apiState == ApiState.INSTANCE_MISMATCH) {
            color = BarColor.RED;
        } else if (apiState == ApiState.WAKING || "initializing".equalsIgnoreCase(st.runtimeStatus)) {
            color = BarColor.YELLOW;
        } else if ("stopped".equalsIgnoreCase(st.runtimeStatus) || (!onlineServer && apiState == ApiState.UNREACHABLE)) {
            color = BarColor.RED;
            progress = 0.0;
        } else if (st.hp >= 0f && st.maxHp > 0f) {
            progress = Math.max(0.0, Math.min(1.0, st.hp / st.maxHp));
            color = progress <= 0.35 ? BarColor.RED : (progress <= 0.7 ? BarColor.YELLOW : BarColor.GREEN);
        }

        String hpText = st.hp >= 0f ? (Math.round(st.hp) + "/" + Math.round(st.maxHp)) : "--";
        String foodText = st.food >= 0 ? String.valueOf(st.food) : "--";
        String pvpText = st.pvpMode ? lang.get("status.pvp-on") : lang.get("status.pvp-off");
        String barTitle = lang.get("hud.bossbar",
                "bot", botName,
                "status", statusBadge,
                "hp", hpText,
                "food", foodText,
                "pvp", pvpText);
        String actionText = lang.get("hud.actionbar",
                "bot", botName,
                "status", statusBadge,
                "hp", hpText,
                "food", foodText,
                "task", (st.activeTask != null && !st.activeTask.isEmpty()) ? st.activeTask : lang.get("hud.idle"),
                "style", st.pvpStyle.toUpperCase(Locale.ROOT));

        bossBar.setTitle(barTitle);
        bossBar.setColor(color);
        bossBar.setProgress(progress);

        boolean anyVisible = false;
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean want = enabledPlayers.contains(p.getUniqueId()) && guard.isAuthorized(p);
            if (want && showBoss) {
                if (!bossBar.getPlayers().contains(p)) bossBar.addPlayer(p);
                anyVisible = true;
            } else {
                if (bossBar.getPlayers().contains(p)) bossBar.removePlayer(p);
            }
            if (want && showAction) {
                p.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacy(actionText));
            }
        }
        bossBar.setVisible(anyVisible && showBoss);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (config.raw().getBoolean("hud.enabled-by-default", false) && guard.isAuthorized(player)) {
            enabledPlayers.add(player.getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (bossBar != null) bossBar.removePlayer(event.getPlayer());
        if (!config.raw().getBoolean("hud.enabled-by-default", false)) {
            enabledPlayers.remove(event.getPlayer().getUniqueId());
        }
    }
}
