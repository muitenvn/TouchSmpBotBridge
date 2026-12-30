package com.touchsmp.client;

import com.touchsmp.client.api.BotApiClient;
import com.touchsmp.client.camera.DuelCameraController;
import com.touchsmp.client.compat.McCompat;
import com.touchsmp.client.config.ClientConfig;
import com.touchsmp.client.gui.BotHudRenderer;
import com.touchsmp.client.gui.BotRadialScreen;
import com.touchsmp.client.gui.ScreenButtonInjector;
import com.touchsmp.client.gui.TouchSmpScreen;
import com.touchsmp.client.kit.KitDeliveryService;
import com.touchsmp.client.state.BotState;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TouchSmpClientMod implements ClientModInitializer {
    public static final String MOD_ID = "touchsmpbridge";
    public static final String MOD_VERSION = "1.0.10";
    public static final Logger LOGGER = LoggerFactory.getLogger("TouchSmpBotBridge");

    private static KeyBinding openMenuKey;
    private static KeyBinding radialMenuKey;
    private static KeyBinding smartCrosshairKey;
    private static KeyBinding smartMineKey;
    private static KeyBinding duelCameraKey;
    private static KeyBinding emergencyStopKey;

    private static Screen pendingScreen = null;
    private static int pendingScreenDelayTicks = 0;

    private static int joinAuthDelayTicks = -1;
    private static boolean deathPointCaptured = false;
    private static long lastBotCmdMs = 0L;
    private static long lastAutoAcceptMs = 0L;
    private static long lastAutoDetectMs = 0L;
    private static boolean printingCompact = false;
    private static final Pattern HP_PATTERN = Pattern.compile("(?i)(?:hp|máu)[:\\s]+(\\d+(?:\\.\\d+)?)");
    private static final Pattern TOTEM_PATTERN = Pattern.compile("(?i)totem[:\\s]+(\\d+)");
    private static final Pattern CHAT_SENDER_PATTERN = Pattern.compile("^\\s*(?:<([A-Za-z0-9_.]{3,20})>|\\[([A-Za-z0-9_.]{3,20})\\]|([A-Za-z0-9_.]{3,20})\\s*(?:whispers to you|->\\s*you|»|:))");
    private static final java.util.Set<String> IGNORED_CHAT_SENDERS = java.util.Set.of(
            "bot", "touchsmp", "system", "server", "admin", "info", "warn", "warning",
            "error", "shop", "notice", "alert", "announce", "broadcast", "console", "tip", "help"
    );

    @Override
    public void onInitializeClient() {
        ClientConfig.load();

        openMenuKey = registerKey("key.touchsmpbridge.open_menu", GLFW.GLFW_KEY_H);
        radialMenuKey = registerKey("key.touchsmpbridge.radial_menu", GLFW.GLFW_KEY_G);
        smartCrosshairKey = registerKey("key.touchsmpbridge.smart_crosshair", GLFW.GLFW_KEY_J);
        smartMineKey = registerKey("key.touchsmpbridge.smart_mine", GLFW.GLFW_KEY_K);
        duelCameraKey = registerKey("key.touchsmpbridge.duel_camera", GLFW.GLFW_KEY_V);
        emergencyStopKey = registerKey("key.touchsmpbridge.emergency_stop", GLFW.GLFW_KEY_X);

        ScreenButtonInjector.register();
        registerClientCommands();

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        McCompat.registerHudRenderer((ctx, tickDelta) -> {
            BotHudRenderer.render(ctx);
            com.touchsmp.client.gui.PlayerMiniHudRenderer.render(ctx);
            DuelCameraController.renderCinemaOverlay(ctx);
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            joinAuthDelayTicks = 50;
            BotApiClient.ensurePollerRunning();
            ClientConfig cfg = ClientConfig.get();
            ClientConfig.BotProfile active = cfg.getActiveProfile();
            if (cfg.transportMode == ClientConfig.TRANSPORT_API && !cfg.resolveEffectiveApiKey(active).isEmpty()) {
                BotApiClient.sendHandshake(client, active, false);
                BotApiClient.fetchState(client, active.name, false);
                if (cfg.liveStreamEnabled) {
                    BotApiClient.startLiveStream(client);
                }
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            joinAuthDelayTicks = -1;
            pendingScreen = null;
            pendingScreenDelayTicks = 0;
            deathPointCaptured = false;
            BotState.pendingTpaExpireMs = 0L;
            BotState.pendingTpaSender = "";
            BotState.connectionState = BotState.CONN_OFF;
            DuelCameraController.onDisconnect();
            KitDeliveryService.cancel();
            BotApiClient.stopLiveStream();
        });

        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (overlay || printingCompact) return true;
            return onGameMessage(message);
        });

        Runtime.getRuntime().addShutdownHook(new Thread(BotApiClient::shutdown));
        LOGGER.info("TouchSmpBotBridge Client {} (MC {}) initialized! Active bot: {} ({} profile(s))",
                MOD_VERSION, McCompat.MC_VERSION, ClientConfig.get().getActiveProfile().displayLabel(),
                ClientConfig.get().getBots().size());
    }

    private static void registerClientCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("botui")
                .executes(ctx -> {
                    scheduleOpenScreen(new TouchSmpScreen(null));
                    return 1;
                })
                .then(ClientCommandManager.literal("radial").executes(ctx -> {
                    scheduleOpenScreen(new BotRadialScreen());
                    return 1;
                }))
                .then(ClientCommandManager.literal("cam").executes(ctx -> {
                    DuelCameraController.toggle(MinecraftClient.getInstance());
                    return 1;
                }))
                .then(ClientCommandManager.literal("buttons").executes(ctx -> {
                    ClientConfig cfg = ClientConfig.get();
                    cfg.showQuickOpenButtons = !cfg.showQuickOpenButtons;
                    ClientConfig.save();
                    ctx.getSource().sendFeedback(Text.literal("§b[TouchSMP] §fNút mở nhanh (Túi đồ/Pause): "
                            + (cfg.showQuickOpenButtons ? "§aBẬT" : "§cTẮT")));
                    return 1;
                }))
                .then(ClientCommandManager.literal("next").executes(ctx -> {
                    ClientConfig cfg = ClientConfig.get();
                    ClientConfig.BotProfile bp = cfg.cycleTargetBot(1);
                    MinecraftClient mc = MinecraftClient.getInstance();
                    BotApiClient.fetchState(mc, bp.name, false);
                    BotApiClient.restartLiveStream(mc);
                    ctx.getSource().sendFeedback(Text.literal("§a[TouchSMP] Đã chuyển Bot đích: §f"
                            + bp.displayLabel() + " §7(key=" + cfg.resolveKeySourceLabel(bp) + ")"));
                    return 1;
                }))
                .then(ClientCommandManager.literal("synccmds").executes(ctx -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    BotApiClient.syncCommandsFromBackend(mc, ClientConfig.get().getActiveProfile(), true);
                    return 1;
                }))
                .then(ClientCommandManager.literal("bots").executes(ctx -> {
                    ClientConfig cfg = ClientConfig.get();
                    ClientConfig.BotProfile active = cfg.getActiveProfile();
                    StringBuilder sb = new StringBuilder("§b[TouchSMP] Danh sách Bot (" + cfg.getBots().size() + "):");
                    for (ClientConfig.BotProfile p : cfg.getBots()) {
                        boolean isAct = p.id.equalsIgnoreCase(active.id);
                        sb.append("\n").append(isAct ? "§a★ " : "§7- ")
                                .append("§f").append(p.name)
                                .append(p.hasInstance() ? (" §d@" + p.instance) : "")
                                .append(" §7(").append(p.hostOnly(cfg.apiBaseUrl))
                                .append(", key=").append(cfg.resolveKeySourceLabel(p)).append(")");
                    }
                    ctx.getSource().sendFeedback(Text.literal(sb.toString()));
                    return 1;
                }))
                .then(ClientCommandManager.literal("bot")
                    .then(ClientCommandManager.argument("name", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .executes(ctx -> {
                            String target = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "name");
                            ClientConfig cfg = ClientConfig.get();
                            ClientConfig.BotProfile bp = cfg.selectBot(target);
                            MinecraftClient mc = MinecraftClient.getInstance();
                            BotApiClient.fetchState(mc, bp.name, false);
                            BotApiClient.restartLiveStream(mc);
                            ctx.getSource().sendFeedback(Text.literal("§a[TouchSMP] Bot đích: §f"
                                    + bp.displayLabel() + " §7(key=" + cfg.resolveKeySourceLabel(bp) + ")"));
                            return 1;
                        })))
            )
        );
    }

    public static void scheduleOpenScreen(Screen screen) {
        pendingScreen = screen;
        pendingScreenDelayTicks = 2; // wait for ChatScreen to close cleanly
    }

    private static KeyBinding registerKey(String translationKey, int defaultKey) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(
                translationKey, InputUtil.Type.KEYSYM, defaultKey, "category.touchsmpbridge.main"));
    }

    private void onClientTick(MinecraftClient mc) {
        if (mc.player == null) return;

        if (pendingScreen != null) {
            if (pendingScreenDelayTicks > 0) {
                pendingScreenDelayTicks--;
            } else {
                Screen s = pendingScreen;
                pendingScreen = null;
                mc.setScreen(s);
            }
        }

        while (openMenuKey.wasPressed()) {
            mc.setScreen(new TouchSmpScreen(null));
        }
        while (radialMenuKey.wasPressed()) {
            int keyCode = KeyBindingHelper.getBoundKeyOf(radialMenuKey).getCode();
            mc.setScreen(new BotRadialScreen(true, keyCode));
        }
        while (smartCrosshairKey.wasPressed()) {
            triggerSmartCrosshair(mc);
        }
        while (smartMineKey.wasPressed()) {
            triggerSmartMine(mc);
        }
        while (duelCameraKey.wasPressed()) {
            DuelCameraController.toggle(mc);
        }
        while (emergencyStopKey.wasPressed()) {
            sendBotCommand(mc, ClientConfig.get().cmd("dung"), true);
        }

        if (joinAuthDelayTicks > 0) {
            joinAuthDelayTicks--;
            if (joinAuthDelayTicks == 0 && ClientConfig.get().autoAuthOnJoin) {
                sendAuthToBot(mc, ClientConfig.get().getActiveProfile().name);
            }
        }

        if (mc.player.isDead() || mc.player.getHealth() <= 0f) {
            if (!deathPointCaptured && mc.world != null) {
                deathPointCaptured = true;
                String dim = mc.world.getRegistryKey().getValue().getPath().toLowerCase(Locale.ROOT);
                double dx = Math.floor(mc.player.getX());
                double dy = Math.floor(mc.player.getY());
                double dz = Math.floor(mc.player.getZ());
                ClientConfig.get().lastDeathPoint = new ClientConfig.Waypoint(
                        "Điểm chết cuối", dim, dx, dy, dz, System.currentTimeMillis());
                ClientConfig.save();
                mc.player.sendMessage(Text.literal(String.format(Locale.ROOT,
                        "§c[Điểm chết] §fĐã tự lưu §e%.0f %.0f %.0f §7(%s)§f — mở Tab §bTP & Mốc §fhoặc bấm §a↺ /back§f!",
                        dx, dy, dz, dim)), false);
            }
        } else {
            deathPointCaptured = false;
        }

        KitDeliveryService.tick(mc);
        DuelCameraController.onClientTick(mc);
    }

    private boolean onGameMessage(Text message) {
        if (message == null) return true;
        String raw = message.getString();
        if (raw == null || raw.isEmpty()) return true;
        String lower = raw.toLowerCase(Locale.ROOT);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return true;

        ClientConfig cfg = ClientConfig.get();
        String matchedBot = "";
        for (ClientConfig.BotProfile bp : cfg.getBots()) {
            if (bp != null && !bp.name.isBlank() && lower.contains(bp.name.toLowerCase(Locale.ROOT))) {
                matchedBot = bp.name;
                break;
            }
        }
        if (matchedBot.isEmpty() && cfg.primaryBot != null && !cfg.primaryBot.isBlank()
                && lower.contains(cfg.primaryBot.toLowerCase(Locale.ROOT))) {
            matchedBot = cfg.primaryBot;
        }

        // Auto-detect unknown bots replying with TouchSMP/status markers when enabled
        if (matchedBot.isEmpty() && cfg.autoDetectBot
                && System.currentTimeMillis() - lastAutoDetectMs > 3000L
                && (lower.contains("touchsmp") || lower.contains("auth ok")
                    || (lower.contains("hp:") && lower.contains("totem:"))
                    || (lower.contains("whispers") && lower.contains("!")))) {
            Matcher sm = CHAT_SENDER_PATTERN.matcher(raw);
            if (sm.find()) {
                String candidate = sm.group(1) != null ? sm.group(1)
                        : (sm.group(2) != null ? sm.group(2) : sm.group(3));
                String self = mc.player.getGameProfile().getName();
                if (candidate != null && !candidate.equalsIgnoreCase(self)
                        && !IGNORED_CHAT_SENDERS.contains(candidate.toLowerCase(Locale.ROOT))) {
                    int added = cfg.discoverBots(List.of(candidate), cfg.getActiveProfile());
                    if (added > 0) {
                        lastAutoDetectMs = System.currentTimeMillis();
                        matchedBot = candidate;
                        printingCompact = true;
                        try {
                            mc.player.sendMessage(Text.literal("§a[Auto-Detect] §fĐã phát hiện & lưu bot mới: §e" + candidate), false);
                        } finally {
                            printingCompact = false;
                        }
                    }
                }
            }
        }

        if (matchedBot.isEmpty()) return true;

        // Auto-detect incoming Bot TPA from ANY configured bot (require actual TPA request syntax)
        boolean looksLikeTpa = lower.contains("has requested to teleport to you")
                || lower.contains("wants to teleport to you")
                || lower.contains("teleport to you")
                || lower.contains("muốn dịch chuyển đến bạn")
                || lower.contains("dịch chuyển đến bạn");
        boolean startsWithBotOrSystem = lower.startsWith(matchedBot.toLowerCase(Locale.ROOT))
                || lower.contains(matchedBot.toLowerCase(Locale.ROOT) + " whispers")
                || lower.contains(matchedBot.toLowerCase(Locale.ROOT) + " ->")
                || lower.contains("[tpa]")
                || lower.contains("tpa");
        if (looksLikeTpa && startsWithBotOrSystem) {
            BotState.pendingTpaSender = matchedBot;
            BotState.pendingTpaExpireMs = System.currentTimeMillis() + 60_000L;
            if (cfg.autoAcceptBotTpa && System.currentTimeMillis() - lastAutoAcceptMs > 4000L) {
                lastAutoAcceptMs = System.currentTimeMillis();
                mc.player.networkHandler.sendChatCommand("tpaccept");
                printingCompact = true;
                try {
                    mc.player.sendMessage(Text.literal("§a[TPA] Tự động chấp nhận từ Bot §e" + matchedBot), false);
                } finally {
                    printingCompact = false;
                }
            }
        }

        // Parse simple fallback telemetry from bot whispers
        BotState.BotSnapshot s = BotState.get(matchedBot);
        Matcher mh = HP_PATTERN.matcher(raw);
        if (mh.find()) {
            try {
                s.hp = Float.parseFloat(mh.group(1));
                s.alive = s.hp > 0f;
            } catch (Exception ignored) {
            }
        }
        Matcher mt = TOTEM_PATTERN.matcher(raw);
        if (mt.find()) {
            try {
                s.totemCount = Integer.parseInt(mt.group(1));
            } catch (Exception ignored) {
            }
        }

        // Compact verbose bot replies when enabled (skip already-short lines & TPA prompts)
        if (cfg.compactBotReplies && raw.length() > 95
                && !lower.contains("teleport to you") && !lower.contains("dịch chuyển đến bạn")) {
            String compact = raw.replaceAll("\\s+", " ").trim();
            if (compact.length() > 86) {
                compact = compact.substring(0, 83) + "...";
            }
            printingCompact = true;
            try {
                mc.player.sendMessage(Text.literal("§8[" + matchedBot + "] §7" + compact), false);
            } finally {
                printingCompact = false;
            }
            return false;
        }
        return true;
    }

    /**
     * Starts a 1v1 PvP Duel between B1 and B2, routing each bot's commands to its own backend.
     */
    public static void startBotDuel(MinecraftClient mc, String b1, String b2) {
        if (mc == null || mc.player == null) return;
        String first = b1 == null ? "" : b1.trim();
        String second = b2 == null ? "" : b2.trim();
        if (first.isEmpty() || second.isEmpty()) {
            mc.player.sendMessage(Text.literal("§c[Kèo PvP] Chưa chọn đủ B1 và B2! Vào tab Chọn Bot/Online để gán."), false);
            return;
        }
        if (first.equalsIgnoreCase(second)) {
            mc.player.sendMessage(Text.literal("§c[Kèo PvP] B1 và B2 không được trùng tên (§e" + first + "§c)!"), false);
            return;
        }
        ClientConfig cfg = ClientConfig.get();
        cfg.setPrimaryDuelBot(first);
        cfg.setSecondaryDuelBot(second);

        BotState.get(first).pvpMode = true;
        BotState.get(second).pvpMode = true;
        String resume = cfg.cmd("tiep");
        String pvp = cfg.cmd("pvp");

        List<String[]> pairs = new ArrayList<>();
        pairs.add(new String[]{first, resume});
        pairs.add(new String[]{first, pvp + " " + second});
        pairs.add(new String[]{second, resume});
        pairs.add(new String[]{second, pvp + " " + first});

        if (cfg.transportMode == ClientConfig.TRANSPORT_API) {
            BotApiClient.sendBatch(mc, pairs, false);
        } else if (cfg.transportMode == ClientConfig.TRANSPORT_MSG) {
            for (String[] pair : pairs) {
                mc.player.networkHandler.sendChatCommand("msg " + pair[0] + " " + pair[1]);
            }
        } else {
            mc.player.networkHandler.sendChatMessage(pvp + " " + second);
            mc.player.sendMessage(Text.literal("§e[Kèo PvP] Đang ở kênh Chat chung — chỉ gửi được lệnh cho 1 bot! Hãy đổi sang §bAPI v2 §ehoặc §b/msg §eđể đấu 2 bot."), false);
            return;
        }
        mc.player.sendMessage(Text.literal("§a⚔ [Kèo PvP] Đã khởi động §f" + first + " §evs §f" + second
                + " §7(!tiep + !pvp <đối thủ>)!"), false);
    }

    /**
     * Stops the current PvP Duel: ALWAYS sends !pvp off + !dung to BOTH B1 and B2
     * (plus all active multi-bot targets when Đa Bot is enabled), regardless of broadcast toggle.
     */
    public static void stopBotDuel(MinecraftClient mc) {
        if (mc == null || mc.player == null) return;
        ClientConfig cfg = ClientConfig.get();
        List<String> targets = new ArrayList<>();
        if (cfg.primaryBot != null && !cfg.primaryBot.isBlank()) {
            targets.add(cfg.primaryBot.trim());
        }
        String sec = cfg.getSecondaryBotName();
        if (!sec.isEmpty() && targets.stream().noneMatch(t -> t.equalsIgnoreCase(sec))) {
            targets.add(sec);
        }
        if (cfg.broadcastToSquad) {
            for (String t : cfg.activeTargets()) {
                if (t != null && !t.isBlank() && targets.stream().noneMatch(x -> x.equalsIgnoreCase(t.trim()))) {
                    targets.add(t.trim());
                }
            }
        }
        if (targets.isEmpty()) {
            mc.player.sendMessage(Text.literal("§c[Kèo PvP] Chưa có bot nào để dừng!"), false);
            return;
        }
        String pvpOff = cfg.cmd("pvp") + " off";
        String stop = cfg.cmd("dung");
        List<String[]> pairs = new ArrayList<>();
        for (String b : targets) {
            BotState.get(b).pvpMode = false;
            pairs.add(new String[]{b, pvpOff});
            pairs.add(new String[]{b, stop});
        }
        if (cfg.transportMode == ClientConfig.TRANSPORT_API) {
            BotApiClient.sendBatch(mc, pairs, false);
        } else if (cfg.transportMode == ClientConfig.TRANSPORT_MSG) {
            for (String[] pair : pairs) {
                mc.player.networkHandler.sendChatCommand("msg " + pair[0] + " " + pair[1]);
            }
        } else {
            mc.player.networkHandler.sendChatMessage(pvpOff);
            mc.player.networkHandler.sendChatMessage(stop);
        }
        mc.player.sendMessage(Text.literal("§c■ [Dừng Kèo] Đã gửi !pvp off + !dung tới §f" + String.join(", ", targets) + "§c!"), false);
    }

    /**
     * Pulls the active bot — or ALL active targets when Đa Bot mode is enabled — to the player via Server Plugin.
     */
    public static void pullBotsHereServer(MinecraftClient mc) {
        if (mc == null || mc.player == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.serverPluginIntegration) {
            boolean vi = cfg.isVietnamese();
            mc.player.sendMessage(Text.literal(vi
                    ? "§e[SV Bridge] Đang tắt 'Gắn Plugin SV' trong Cài đặt → Trang 2!"
                    : "§e[SV Bridge] 'SV Bridge' is disabled in Settings → Page 2!"), false);
            return;
        }
        List<String> targets = cfg.activeTargets();
        for (String bot : targets) {
            runServerCommand(mc, "bot here --bot " + bot);
        }
        if (targets.size() > 1) {
            mc.player.sendMessage(Text.literal("§a[Đa Bot • SV] Đang kéo §f" + targets.size()
                    + " bot §atới chỗ bạn: §b" + String.join(", ", targets)), false);
        }
    }

    /**
     * Restarts the active bot — or ALL active targets when Đa Bot mode is enabled.
     */
    public static void restartActiveTargets(MinecraftClient mc) {
        if (mc == null || mc.player == null) return;
        List<String> targets = ClientConfig.get().activeTargets();
        for (String bot : targets) {
            BotApiClient.sendRestart(mc, bot);
        }
    }

    public static void triggerSmartCrosshair(MinecraftClient mc) {
        if (mc == null || mc.player == null) return;
        HitResult hr = mc.crosshairTarget;
        if (hr instanceof EntityHitResult ehr && ehr.getEntity() instanceof PlayerEntity target) {
            String name = target.getGameProfile().getName();
            sendBotCommand(mc, ClientConfig.get().cmd("danh") + " " + name, true);
        } else if (hr instanceof BlockHitResult bhr && hr.getType() == HitResult.Type.BLOCK) {
            int x = bhr.getBlockPos().getX();
            int y = bhr.getBlockPos().getY() + 1;
            int z = bhr.getBlockPos().getZ();
            sendBotCommand(mc, ClientConfig.get().cmd("goto") + " " + x + " " + y + " " + z, true);
        } else {
            mc.player.sendMessage(Text.literal("§e[Tâm ngắm] Chưa trỏ vào người chơi hoặc khối nào!"), false);
        }
    }

    public static void triggerSmartMine(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        HitResult hr = mc.crosshairTarget;
        if (hr instanceof BlockHitResult bhr && hr.getType() == HitResult.Type.BLOCK) {
            String blockId = Registries.BLOCK.getId(mc.world.getBlockState(bhr.getBlockPos()).getBlock()).getPath();
            sendBotCommand(mc, ClientConfig.get().cmd("dao") + " " + blockId + " 64", true);
        } else {
            mc.player.sendMessage(Text.literal("§e[Tâm ngắm] Không có khối nào ở tâm ngắm!"), false);
        }
    }

    public static void sendBotCommand(MinecraftClient mc, String command, boolean notify) {
        sendBotCommandToTargets(mc, ClientConfig.get().activeTargets(), command, notify);
    }

    public static void sendBotCommandToTargets(MinecraftClient mc, List<String> targets, String command, boolean notify) {
        if (mc == null || mc.player == null || command == null || command.isBlank()) return;
        long now = System.currentTimeMillis();
        if (now - lastBotCmdMs < 140L) return;
        lastBotCmdMs = now;

        ClientConfig cfg = ClientConfig.get();
        List<String> list = (targets == null || targets.isEmpty()) ? List.of(cfg.primaryBot) : targets;

        if (cfg.transportMode == ClientConfig.TRANSPORT_API) {
            if (list.size() == 1) {
                BotApiClient.sendCommand(mc, list.get(0), command, notify);
            } else {
                List<String[]> pairs = new ArrayList<>();
                for (String b : list) {
                    pairs.add(new String[]{b, command});
                }
                BotApiClient.sendBatch(mc, pairs, notify);
            }
            return;
        }
        if (cfg.transportMode == ClientConfig.TRANSPORT_MSG) {
            for (String b : list) {
                mc.player.networkHandler.sendChatCommand("msg " + b + " " + command);
            }
            if (notify) mc.player.sendMessage(Text.literal("§a[/msg -> " + String.join(",", list) + "] §f" + command), false);
            return;
        }
        mc.player.networkHandler.sendChatMessage(command);
        if (notify) mc.player.sendMessage(Text.literal("§e[Chat] §f" + command), false);
    }

    public static void sendAuthToBot(MinecraftClient mc, String botName) {
        if (mc == null || mc.player == null || botName == null || botName.isBlank()) return;
        String authCmd = ClientConfig.get().cmd("auth") + " " + ClientConfig.get().authModName + " " + MOD_VERSION;
        mc.player.networkHandler.sendChatCommand("msg " + botName.trim() + " " + authCmd);
        mc.player.sendMessage(Text.literal("§a[Nhận diện] Đã gửi §e" + authCmd + " §atới §f" + botName), false);
    }

    public static void scanOnlinePlayersForBot(MinecraftClient mc) {
        if (mc == null || mc.getNetworkHandler() == null || mc.player == null) return;
        String self = mc.player.getGameProfile().getName();
        String authCmd = ClientConfig.get().cmd("auth") + " " + ClientConfig.get().authModName + " " + MOD_VERSION;
        int count = 0;
        for (PlayerListEntry e : mc.getNetworkHandler().getPlayerList()) {
            String name = e.getProfile().getName();
            if (name == null || name.equalsIgnoreCase(self)) continue;
            mc.player.networkHandler.sendChatCommand("msg " + name + " " + authCmd);
            count++;
            if (count >= 12) break;
        }
        mc.player.sendMessage(Text.literal(count > 0
                ? "§b[Quét Bot] Đã gửi " + authCmd + " tới " + count + " người online."
                : "§e[Quét Bot] Không có người chơi khác đang online."), false);
    }

    public static void runServerCommand(MinecraftClient mc, String slashlessCmd) {
        if (mc == null || mc.player == null || slashlessCmd == null || slashlessCmd.isBlank()) return;
        String raw = slashlessCmd.trim();
        ClientConfig.get().addRecentServerCmd(raw);
        ClientConfig.save();
        String[] parts = raw.split(";");
        for (String part : parts) {
            String clean = part.trim();
            if (clean.startsWith("/")) clean = clean.substring(1).trim();
            if (!clean.isEmpty()) {
                mc.player.networkHandler.sendChatCommand(clean);
            }
        }
    }

    public static List<String> getOnlinePlayerNames(MinecraftClient mc) {
        List<String> list = new ArrayList<>();
        if (mc == null || mc.getNetworkHandler() == null) return list;
        for (PlayerListEntry e : mc.getNetworkHandler().getPlayerList()) {
            String n = e.getProfile().getName();
            if (n != null && !n.isBlank()) list.add(n);
        }
        list.sort(String.CASE_INSENSITIVE_ORDER);
        return list;
    }
}
