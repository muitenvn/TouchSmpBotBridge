package com.touchsmp.bridge.action;

import com.touchsmp.bridge.api.BotApiService;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.security.AccessGuard;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Shared business logic used identically by Bedrock Forms, Java Chest GUI, and /bot commands.
 * Guarantees 100% parity across all platforms and makes future Java Client Mod integration trivial.
 */
public class BotActionService {
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;
    private final BotApiService api;

    public record QuickFarmEntry(String label, String command, String icon) {}
    public record PresetEntry(String label, String rawCommands, List<String> commands) {}

    public BotActionService(PluginConfig config, LangManager lang, AccessGuard guard, BotApiService api) {
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        this.api = api;
    }

    public String getActiveBotName() {
        String apiName = api.getCachedState().username;
        if (apiName != null && !apiName.trim().isEmpty()) return apiName.trim();
        return config.getActiveBotConfigName();
    }

    public void setActiveBotName(String newName) {
        config.setActiveBotConfigName(newName);
    }

    public Player findOnlineBot() {
        String active = getActiveBotName();
        Player exact = Bukkit.getPlayerExact(active);
        if (exact != null && exact.isOnline()) return exact;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().equalsIgnoreCase(active)) return p;
        }
        return null;
    }

    public List<Player> getOnlineTargetPlayers() {
        String activeBot = getActiveBotName();
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getName().equalsIgnoreCase(activeBot)) {
                out.add(p);
            }
        }
        return out;
    }

    public String formatCoords(Location loc) {
        return loc.getBlockX() + " " + loc.getBlockY() + " " + loc.getBlockZ();
    }

    public String formatTargetForGuard(Player target) {
        String name = target.getName();
        if (config.isStripBedrockDotForGuard() && name.startsWith(".")) {
            return name.substring(1);
        }
        return name;
    }

    public String formatTargetForAttack(Player target) {
        String name = target.getName();
        if (config.isStripBedrockDotForAttack() && name.startsWith(".")) {
            return name.substring(1);
        }
        return name;
    }

    public void teleportBotToPlayer(Player player) {
        if (!guard.isAuthorized(player, true, "server.tp-bot-here")) return;
        Player bot = findOnlineBot();
        if (bot == null) {
            player.sendMessage(lang.msg("bot-offline-server", "bot", getActiveBotName()));
            return;
        }
        bot.teleport(player.getLocation());
        player.sendMessage(lang.msg("tp-bot-to-player", "bot", bot.getName()));
    }

    public void teleportBotToTarget(Player sender, Player target) {
        if (!guard.isAuthorized(sender, true, "server.tp-bot-target")) return;
        Player bot = findOnlineBot();
        if (bot == null) {
            sender.sendMessage(lang.msg("bot-offline-server", "bot", getActiveBotName()));
            return;
        }
        if (target == null || !target.isOnline()) {
            sender.sendMessage(lang.msg("player-offline"));
            return;
        }
        bot.teleport(target.getLocation());
        sender.sendMessage(lang.msg("tp-bot-to-target", "bot", bot.getName(), "target", target.getName()));
    }

    public void teleportPlayerToBot(Player player) {
        if (!guard.isAuthorized(player, true, "server.tp-to-bot")) return;
        Player bot = findOnlineBot();
        if (bot == null) {
            player.sendMessage(lang.msg("bot-offline-server", "bot", getActiveBotName()));
            return;
        }
        player.teleport(bot.getLocation());
        player.sendMessage(lang.msg("tp-player-to-bot", "bot", bot.getName()));
    }

    public void openBotInventory(Player player) {
        if (!guard.isAuthorized(player, true, "server.open-bot-inv")) return;
        Player bot = findOnlineBot();
        if (bot == null) {
            player.sendMessage(lang.msg("bot-offline-server", "bot", getActiveBotName()));
            return;
        }
        player.openInventory(bot.getInventory());
        player.sendMessage(lang.msg("open-bot-inv", "bot", bot.getName()));
    }

    public void sendCleanPvpStop(Player player) {
        String cPvpOff = config.getMappedCommand("pvp_off", "!pvp off");
        String cStop = config.getMappedCommand("stop", "!stop");
        api.sendBatch(player, Arrays.asList(cPvpOff, cStop));
    }

    public void togglePvpSkill(Player player, String skillId) {
        boolean current = api.getCachedState().isSkillEnabled(skillId);
        boolean next = !current;
        api.getCachedState().setSkillEnabled(skillId, next);
        String cSkill = config.getMappedCommand("pvp_skill", "!caidat");
        api.sendCommand(player, cSkill + " " + skillId + " " + (next ? "on" : "off"));
    }

    public void executePreset(Player player, PresetEntry preset) {
        if (preset == null || preset.commands().isEmpty()) return;
        if (preset.commands().size() == 1) {
            api.sendCommand(player, preset.commands().get(0));
        } else {
            api.sendBatch(player, preset.commands());
        }
    }

    public String getTpaCommand(Player player) {
        String template = config.getMappedCommand("tpa", "!tpa {player}");
        return template.replace("{player}", player.getName());
    }

    public String getTpaCommandFor(String targetName) {
        String template = config.getMappedCommand("tpa", "!tpa {player}");
        return template.replace("{player}", targetName);
    }

    public String getTpAcceptCommand() {
        return config.getMappedCommand("tpaccept", "!tpaccept");
    }

    public String getTpDenyCommand() {
        return config.getMappedCommand("tpdeny", "!tpdeny");
    }

    public String getTpCancelCommand() {
        return config.getMappedCommand("tpcancel", "!tpcancel");
    }

    public String getSpawnCommand() {
        return config.getMappedCommand("spawn", config.getMappedCommand("chat", "!chat") + " /spawn");
    }

    public String getWalkDirCommand(String direction, int blocks) {
        int safe = Math.max(2, Math.min(256, blocks));
        return config.getMappedCommand("walk_dir", "!di") + " " + direction + " " + safe;
    }

    public String getOwnerAddCommand(String targetName) {
        return config.getMappedCommand("owner_add", "!themchu") + " " + targetName;
    }

    public String getOwnerRemoveCommand(String targetName) {
        return config.getMappedCommand("owner_remove", "!xoachu") + " " + targetName;
    }

    public String getSneakCommand() {
        return config.getMappedCommand("sneak", "!ngoi");
    }

    public String getJumpCommand() {
        return config.getMappedCommand("jump", "!nhay");
    }

    public String getBotQuitCommand() {
        return config.getMappedCommand("bot_quit", "!thoat");
    }

    public String getSyncCommand() {
        return config.getMappedCommand("sync", "!hud");
    }

    public List<QuickFarmEntry> getQuickFarms() {
        List<QuickFarmEntry> out = new ArrayList<>();
        String defaultIcon = config.getBedrockIcon("pickaxe", "textures/items/diamond_pickaxe.png");
        for (String line : config.raw().getStringList("mining.quick-farms")) {
            if (line == null || !line.contains("::")) continue;
            String[] parts = line.split("::", 3);
            if (parts.length < 2 || parts[1].trim().isEmpty()) continue;
            String label = lang.color(parts[0].trim());
            String cmd = config.expandCommandPlaceholders(parts[1].trim());
            String icon = (parts.length >= 3 && !parts[2].trim().isEmpty()) ? parts[2].trim() : defaultIcon;
            out.add(new QuickFarmEntry(label, cmd, icon));
        }
        return out;
    }

    public List<PresetEntry> getPresets() {
        List<PresetEntry> out = new ArrayList<>();
        for (String line : config.raw().getStringList("presets")) {
            if (line == null || !line.contains("::")) continue;
            String[] parts = line.split("::", 2);
            String expanded = config.expandCommandPlaceholders(parts[1].trim());
            if (expanded.isEmpty()) continue;
            List<String> cmds = new ArrayList<>();
            for (String c : expanded.split(";")) {
                if (!c.trim().isEmpty()) cmds.add(c.trim());
            }
            if (!cmds.isEmpty()) {
                out.add(new PresetEntry(lang.color(parts[0].trim()), expanded, cmds));
            }
        }
        return out;
    }

    public String getStatusSummary(Player player) {
        Player botEntity = findOnlineBot();
        return api.getCachedState().buildSummary(lang, getActiveBotName(), api.getApiState(), botEntity != null);
    }
}
