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
 * Shared business logic and command builder for ALL 74 Bot commands across 5 groups,
 * used identically by Bedrock Touch-First Forms, Java Chest GUI, and /bot commands.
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

    public String c(String key, String fallback) {
        return config.getMappedCommand(key, fallback);
    }

    public String getActiveBotName() {
        String apiName = api.getCachedState().username;
        if (apiName != null && !apiName.trim().isEmpty()) return apiName.trim();
        return config.getActiveBotConfigName();
    }

    public String setActiveBotName(String newName) {
        if (newName == null || newName.trim().isEmpty()) {
            return config.getActiveBotConfigName();
        }
        String raw = newName.trim();
        com.touchsmp.bridge.api.BotNode node = config.findNodeForBotExact(raw);
        String resolved = (node != null && !node.getBotName().isBlank()) ? node.getBotName() : raw;
        config.setActiveBotConfigName(resolved);
        return resolved;
    }

    public String effectiveTargetName(String explicitBotName) {
        if (explicitBotName != null && !explicitBotName.trim().isEmpty()) {
            return explicitBotName.trim();
        }
        return getActiveBotName();
    }

    public Player findOnlineBot() {
        return findOnlineBot(null);
    }

    /**
     * When explicitBotName is provided, matches ONLY that online player (never falls back to activeBot).
     */
    public Player findOnlineBot(String explicitBotName) {
        String target = effectiveTargetName(explicitBotName);
        Player exact = Bukkit.getPlayerExact(target);
        if (exact != null && exact.isOnline()) return exact;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().equalsIgnoreCase(target)) return p;
        }
        return null;
    }

    public List<Player> getOnlineTargetPlayers() {
        String activeBot = getActiveBotName();
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getName().equalsIgnoreCase(activeBot)) out.add(p);
        }
        return out;
    }

    public String formatCoords(Location loc) {
        return loc.getBlockX() + " " + loc.getBlockY() + " " + loc.getBlockZ();
    }

    public String formatTargetForGuard(Player target) {
        String name = target.getName();
        return (config.isStripBedrockDotForGuard() && name.startsWith(".")) ? name.substring(1) : name;
    }

    public String formatTargetForAttack(Player target) {
        String name = target.getName();
        return (config.isStripBedrockDotForAttack() && name.startsWith(".")) ? name.substring(1) : name;
    }

    // ---- Server-Native Direct Actions ----

    public void teleportBotToPlayer(Player player) {
        teleportBotToPlayer(player, null);
    }

    public void teleportBotToPlayer(Player player, String explicitBotName) {
        if (!guard.isAuthorized(player, true, "server.tp-bot-here")) return;
        Player bot = findOnlineBot(explicitBotName);
        if (bot == null) {
            player.sendMessage(lang.msg("bot-offline-server", "bot", effectiveTargetName(explicitBotName)));
            return;
        }
        bot.teleport(player.getLocation());
        player.sendMessage(lang.msg("tp-bot-to-player", "bot", bot.getName()));
    }

    public void teleportBotToTarget(Player sender, Player target) {
        teleportBotToTarget(sender, target, null);
    }

    public void teleportBotToTarget(Player sender, Player target, String explicitBotName) {
        if (!guard.isAuthorized(sender, true, "server.tp-bot-target")) return;
        Player bot = findOnlineBot(explicitBotName);
        if (bot == null) {
            sender.sendMessage(lang.msg("bot-offline-server", "bot", effectiveTargetName(explicitBotName)));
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
        teleportPlayerToBot(player, null);
    }

    public void teleportPlayerToBot(Player player, String explicitBotName) {
        if (!guard.isAuthorized(player, true, "server.tp-to-bot")) return;
        Player bot = findOnlineBot(explicitBotName);
        if (bot == null) {
            player.sendMessage(lang.msg("bot-offline-server", "bot", effectiveTargetName(explicitBotName)));
            return;
        }
        player.teleport(bot.getLocation());
        player.sendMessage(lang.msg("tp-player-to-bot", "bot", bot.getName()));
    }

    public void openBotInventory(Player player) {
        openBotInventory(player, null);
    }

    public void openBotInventory(Player player, String explicitBotName) {
        if (!guard.isAuthorized(player, true, "server.open-bot-inv")) return;
        Player bot = findOnlineBot(explicitBotName);
        if (bot == null) {
            player.sendMessage(lang.msg("bot-offline-server", "bot", effectiveTargetName(explicitBotName)));
            return;
        }
        player.openInventory(bot.getInventory());
        player.sendMessage(lang.msg("open-bot-inv", "bot", bot.getName()));
    }

    // ---- Batch & Skill Helpers ----

    public void sendCleanPvpStop(Player player) {
        api.sendBatch(player, Arrays.asList(c("pvp_off", "!pvp off"), c("stop", "!dung")));
    }

    public void togglePvpSkill(Player player, String skillId) {
        boolean current = api.getCachedState().isSkillEnabled(skillId);
        boolean next = !current;
        api.getCachedState().setSkillEnabled(skillId, next);
        api.sendCommand(player, c("pvp_skill", "!caidat") + " " + skillId + " " + (next ? "on" : "off"));
    }

    public void executePreset(Player player, PresetEntry preset) {
        if (preset == null || preset.commands().isEmpty()) return;
        if (preset.commands().size() == 1) api.sendCommand(player, preset.commands().get(0));
        else api.sendBatch(player, preset.commands());
    }

    // ---- Group 1: Movement & Teleport (21 commands) ----
    public String getWalkDirCommand(String dir, int blocks) {
        return c("walk_dir", "!di") + " " + dir + " " + Math.max(2, Math.min(256, blocks));
    }
    public String getTpaCommand(Player player) { return getTpaCommandFor(player.getName()); }
    public String getTpaCommandFor(String targetName) {
        String template = c("tpa", "!tpa {player}");
        return template.contains("{player}") ? template.replace("{player}", targetName) : (template + " " + targetName);
    }
    public String getTpAcceptCommand() { return c("tpaccept", "!tpaccept"); }
    public String getTpDenyCommand() { return c("tpdeny", "!tpdeny"); }
    public String getTpCancelCommand() { return c("tpcancel", "!tpcancel"); }
    public String getSpawnCommand() { return c("spawn", "!spawn"); }
    public String getWarpCommand(String warp) { return c("warp", "!warp") + " " + warp.trim(); }
    public String getFollowCommand(String arg) { return arg == null || arg.isBlank() ? c("follow", "!follow") : c("follow", "!follow") + " " + arg.trim(); }
    public String getSetHomeCommand() { return c("sethome", "!sethome"); }
    public String getHomeCommand(String name) { return name == null || name.isBlank() ? c("home", "!home") : c("home", "!home") + " " + name.trim(); }
    public String getPatrolCommand(String arg) { return arg == null || arg.isBlank() ? c("patrol", "!patrol") : c("patrol", "!patrol") + " " + arg.trim(); }
    public String getUnstuckCommand() { return c("unstuck", "!unstuck"); }
    public String getSneakCommand() { return c("sneak", "!ngoi"); }
    public String getJumpCommand() { return c("jump", "!nhay"); }
    public String getPosCommand() { return c("pos", "!pos"); }
    public String getLookCommand(String arg) { return c("look", "!look") + " " + arg.trim(); }
    public String getCircleCommand(String arg) { return arg == null || arg.isBlank() ? c("circle", "!circle") : c("circle", "!circle") + " " + arg.trim(); }
    public String getBackCommand() { return c("back", "!back"); }
    public String getSprintCommand(String mode) { return c("sprint", "!sprint") + " " + mode; }

    // ---- Group 2: Gather, Farm & Survival (18 commands) ----
    public String getChopCommand(String log, String count) {
        String base = c("chop", "!chop");
        if (log != null && !log.isBlank()) base += " " + log.trim();
        if (count != null && !count.isBlank()) base += " " + count.trim();
        return base;
    }
    public String getFarmCommand(String target, String count) {
        String base = c("farm", "!farm");
        if (target != null && !target.isBlank()) base += " " + target.trim();
        if (count != null && !count.isBlank()) base += " " + count.trim();
        return base;
    }
    public String getHuntCommand(String arg) { return arg == null || arg.isBlank() ? c("hunt", "!hunt") : c("hunt", "!hunt") + " " + arg.trim(); }
    public String getFishCommand(String arg) { return arg == null || arg.isBlank() ? c("fish", "!fish") : c("fish", "!fish") + " " + arg.trim(); }
    public String getPickupCommand(int radius) { return c("pickup", "!pickup") + " " + Math.max(2, Math.min(64, radius)); }
    public String getSmeltCommand(String item, String count) {
        String base = c("smelt", "!smelt") + " " + item.trim();
        if (count != null && !count.isBlank()) base += " " + count.trim();
        return base;
    }
    public String getCraftCommand(String item, String count) {
        String base = c("craft", "!craft") + " " + item.trim();
        if (count != null && !count.isBlank()) base += " " + count.trim();
        return base;
    }
    public String getSleepCommand() { return c("sleep", "!sleep"); }
    public String getRespawnCommand() { return c("respawn", "!respawn"); }
    public String getAfkCommand(String mode) { return mode == null || mode.isBlank() ? c("afk", "!afk") : c("afk", "!afk") + " " + mode; }
    public String getTunnelCommand(String dir, int length) {
        return c("tunnel", "!tunnel") + " " + dir + " " + Math.max(2, Math.min(64, length));
    }
    public String getPillarCommand(int height) { return c("pillar", "!pillar") + " " + Math.max(1, Math.min(16, height)); }
    public String getScanCommand(String block, int radius) {
        return c("scan", "!scan") + " " + block.trim() + " " + Math.max(4, Math.min(64, radius));
    }
    public String getPlantCommand(String arg) { return arg == null || arg.isBlank() ? c("plant", "!plant") : c("plant", "!plant") + " " + arg.trim(); }
    public String getUseCommand(String coords) { return coords == null || coords.isBlank() ? c("use", "!use") : c("use", "!use") + " " + coords.trim(); }
    public String getAttackMobCommand(String mode) { return c("attack_mob", "!attack_mob") + " " + mode; }
    public String getWanderCommand(String mode) { return c("wander", "!wander") + " " + mode; }

    // ---- Group 3: Inventory & Delivery (13 commands) ----
    public String getTotemCommand() { return c("totem", "!totem"); }
    public String getHoldItemCommand(String item) { return c("hold_item", "!cam") + " " + item.trim(); }
    public String getHotbarCommand(int slot) { return c("hotbar", "!hotbar") + " " + Math.max(1, Math.min(9, slot)); }
    public String getBotGiveCommand(String target, String item, String count) {
        String base = c("bot_give", "!give") + " " + target.trim() + " " + item.trim();
        if (count != null && !count.isBlank()) base += " " + count.trim();
        return base;
    }
    public String getTakeCommand(String item, String count) {
        String base = c("take", "!take") + " " + item.trim();
        if (count != null && !count.isBlank()) base += " " + count.trim();
        return base;
    }
    public String getSortCommand() { return c("sort", "!sort"); }
    public String getSwapCommand() { return c("swap", "!swap"); }

    // ---- Group 4: Combat & Support (7 commands) ----
    public String getAssistCommand(String arg) { return arg == null || arg.isBlank() ? c("assist", "!assist") : c("assist", "!assist") + " " + arg.trim(); }
    public String getRetreatCommand(int blocks) { return c("retreat", "!retreat") + " " + Math.max(4, Math.min(128, blocks)); }
    public String getShieldCommand(String mode) { return mode == null || mode.isBlank() ? c("shield", "!shield") : c("shield", "!shield") + " " + mode; }

    // ---- Group 5: Control, Comms & System (15 commands) ----
    public String getOwnerAddCommand(String targetName) { return c("owner_add", "!themchu") + " " + targetName.trim(); }
    public String getOwnerRemoveCommand(String targetName) { return c("owner_remove", "!xoachu") + " " + targetName.trim(); }
    public String getBotQuitCommand() { return c("bot_quit", "!thoat"); }
    public String getSyncCommand() { return c("sync", "!hud"); }
    public String getAuthCommand() { return c("auth", "!auth") + " TouchSMP 4.9.1"; }
    public String getPlayersListCommand() { return c("players", "!players"); }
    public String getMsgCommand(String target, String text) { return c("msg", "!msg") + " " + target.trim() + " " + text.trim(); }
    public String getServerCmd(String slashCmd) {
        String clean = slashCmd.trim();
        if (!clean.startsWith("/")) clean = "/" + clean;
        return c("server_cmd", "!server") + " " + clean;
    }
    public String getHelpCommand(String group) {
        return (group == null || group.isBlank()) ? c("help", "!help") : (c("help", "!help") + " " + group.trim());
    }

    // ---- 16 New Commands (v4.7.0, 90 total) ----
    public String getWaypointCommand(String args) { return args == null || args.isBlank() ? c("waypoint", "!waypoint") : c("waypoint", "!waypoint") + " " + args.trim(); }
    public String getYawCommand(String degrees) { return c("yaw", "!yaw") + " " + degrees.trim(); }
    public String getSwimCommand(String dir) { return dir == null || dir.isBlank() ? c("swim", "!swim") : c("swim", "!swim") + " " + dir.trim(); }
    public String getDodgeCommand(String dir) { return dir == null || dir.isBlank() ? c("dodge", "!dodge") : c("dodge", "!dodge") + " " + dir.trim(); }
    public String getBridgeCommand(String len) { return len == null || len.isBlank() ? c("bridge", "!bridge") : c("bridge", "!bridge") + " " + len.trim(); }
    public String getDigDownCommand(String depth) { return depth == null || depth.isBlank() ? c("digdown", "!digdown") : c("digdown", "!digdown") + " " + depth.trim(); }
    public String getTorchCommand() { return c("torch", "!torch"); }
    public String getWeatherCommand() { return c("weather", "!weather"); }
    public String getArmorCommand() { return c("armor", "!armor"); }
    public String getCountCommand(String item) { return c("count", "!count") + " " + item.trim(); }
    public String getOpenChestCommand() { return c("open", "!open"); }
    public String getTrashCommand(String item) { return item == null || item.isBlank() ? c("trash", "!trash") : c("trash", "!trash") + " " + item.trim(); }
    public String getTargetCommand(String target) { return target == null || target.isBlank() ? c("target", "!target") : c("target", "!target") + " " + target.trim(); }
    public String getBowCommand(String target) { return target == null || target.isBlank() ? c("bow", "!bow") : c("bow", "!bow") + " " + target.trim(); }
    public String getHealthCommand() { return c("health", "!health"); }
    public String getNearCommand(String radius) { return radius == null || radius.isBlank() ? c("near", "!near") : c("near", "!near") + " " + radius.trim(); }

    // ---- Lists ----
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
            if (!cmds.isEmpty()) out.add(new PresetEntry(lang.color(parts[0].trim()), expanded, cmds));
        }
        return out;
    }

    public String getStatusSummary(Player player) {
        Player botEntity = findOnlineBot();
        com.touchsmp.bridge.api.BotNode node = config.getActiveNode();
        return api.getCachedState().buildSummary(lang, getActiveBotName(), api.getNodeState(node), botEntity != null)
                + " §7" + node.getTypeBadge();
    }
}
