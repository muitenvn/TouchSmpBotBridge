package com.touchsmp.client.gui;

import com.touchsmp.client.TouchSmpClientMod;
import com.touchsmp.client.api.BotApiClient;
import com.touchsmp.client.camera.DuelCameraController;
import com.touchsmp.client.compat.McCompat;
import com.touchsmp.client.config.ClientConfig;
import com.touchsmp.client.data.KitCatalog;
import com.touchsmp.client.data.ServerShortcuts;
import com.touchsmp.client.kit.KitDeliveryService;
import com.touchsmp.client.state.BotState;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Upgraded control panel for TouchSmpBotBridge Client Mod (PC & PojavLauncher).
 * Features 4 clean main tabs, ItemStack icons, hover tooltips, responsive sw=320 layouts,
 * Custom Shortcuts/Macros, Waypoints + Auto Death Point, and PC / Touch-Large modes.
 */
public class TouchSmpScreen extends Screen {
    private static final int TAB_BOT = 0;
    private static final int TAB_SERVER = 1;
    private static final int TAB_TP = 2;
    private static final int TAB_SETTINGS = 3;

    private static final int SUB_QUICK = 0;
    private static final int SUB_COMBAT = 1;
    private static final int SUB_MOVE = 2;
    private static final int SUB_MINE = 3;
    private static final int SUB_KIT = 4;
    private static final int SUB_SQUAD = 5;
    private static final int SUB_NEW16 = 6;

    private static int activeTab = TAB_BOT;
    private static int activeSubTab = SUB_QUICK;
    private static int tpSubTab = 0; // 0 = Online & Bạn, 1 = Mốc & Điểm chết
    private static boolean serverShowTemplates = false;
    private static int gridPage = 0;
    private static int playerPage = 0;
    private static int waypointPage = 0;
    private static int botPage = 0;
    private static int settingsPage = 0; // 0 = API & HUD, 1 = Tự động & Chat, 2 = PC / Mobile & Mini-HUD
    private static boolean squadShowOnline = false;
    private static String editingBotId = null;
    private static String editDraftType = "render";
    private static Boolean editDraftRandom = null;
    private static int moveStep = 10;

    private record InputWell(TextFieldWidget field, int x, int y, int w, int h) {
    }

    private final Screen parent;
    private int panelX, panelY, panelW, panelH;
    private final List<InputWell> inputWells = new ArrayList<>();
    private String pageBadgeText = "";
    private int pageBadgeX = 0;
    private int pageBadgeY = 0;

    private TextFieldWidget quickCmdBox;
    private TextFieldWidget gotoBox;
    private TextFieldWidget mineBlockBox;
    private TextFieldWidget searchBox;
    private TextFieldWidget botNameBox;
    private TextFieldWidget botInstBox;
    private TextFieldWidget editNameBox;
    private TextFieldWidget editInstBox;
    private TextFieldWidget editVerBox;
    private TextFieldWidget editUrlBox;
    private TextFieldWidget editKeyBox;
    private TextFieldWidget apiUrlBox;
    private TextFieldWidget apiKeyBox;
    private TextFieldWidget authModNameBox;
    private TextFieldWidget customServerCmdBox;

    private String quickCmdDraft = "";
    private String gotoDraft = "";
    private String mineDraft = "";
    private String searchDraft = "";
    private String newBotDraft = "";
    private String newInstDraft = "render";
    private String editNameDraft = "";
    private String editInstDraft = "";
    private String editVerDraft = "";
    private String editUrlDraft = "";
    private String editKeyDraft = "";
    private String apiUrlDraft = "";
    private String apiKeyDraft = "";
    private String authModNameDraft = "";
    private boolean settingsDraftsLoaded = false;
    private String customServerDraft = "";

    public TouchSmpScreen(Screen parent) {
        super(Text.literal("TouchSmpBotBridge"));
        this.parent = parent;
    }

    private TextFieldWidget addStyledInput(int x, int y, int w, int h, int maxLen, String value, String placeholder) {
        TextFieldWidget tf = new TextFieldWidget(textRenderer, x + 6, y + (h - 8) / 2, Math.max(12, w - 12), h - 4, Text.literal(""));
        tf.setDrawsBackground(false);
        tf.setEditableColor(0xFFF3F6FB);
        tf.setUneditableColor(0xFF94A3B8);
        tf.setMaxLength(maxLen);
        tf.setText(value == null ? "" : value);
        if (placeholder != null && !placeholder.isEmpty()) {
            tf.setPlaceholder(Text.literal("§7" + placeholder));
        }
        inputWells.add(new InputWell(tf, x, y, w, h));
        addDrawableChild(tf);
        return tf;
    }

    private void addKbBtn(int x, int y, int w, int h, String title, TextFieldWidget tf,
                          String placeholder, int maxLen, java.util.function.Consumer<String> onConfirm) {
        addDrawableChild(new ModernButton(x, y, w, h, "⌨", UiTheme.Tone.WARN, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, title, tf.getText(), placeholder, maxLen,
                        val -> {
                            tf.setText(val);
                            if (onConfirm != null) onConfirm.accept(val);
                        }, null, "✔ Lưu"));
            }
        }));
    }

    @Override
    protected void init() {
        clearChildren();
        inputWells.clear();
        pageBadgeText = "";

        panelW = Math.min(this.width - 14, 504);
        panelH = Math.min(this.height - 8, 260);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        ClientConfig cfg = ClientConfig.get();
        boolean vi = cfg.isVietnamese();

        // Header utility pills (well-spaced inside 26px header bar)
        int hy = panelY + 4;
        addDrawableChild(new ModernButton(panelX + panelW - 24, hy, 18, 17, "✕", UiTheme.Tone.DANGER, false, b -> close()));
        addDrawableChild(new ModernButton(panelX + panelW - 52, hy, 25, 17, vi ? "VI" : "EN", UiTheme.Tone.INFO, false, b -> {
            cfg.language = vi ? "en_us" : "vi_vn";
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(panelX + panelW - 116, hy, 61, 17, UiTheme.getThemeName(), UiTheme.Tone.ACCENT, false, b -> {
            UiTheme.cycleTheme();
            init();
        }));

        // Main tabs row: 4 crisp tabs (fits cleanly even at sw=320 ~70px each!)
        String[] tabLabels = vi
                ? new String[]{"Bot", "Server", "TP & Mốc", "Cài đặt"}
                : new String[]{"Bot", "Server", "TP & Pins", "Settings"};
        ItemStack[] tabIcons = {
                new ItemStack(Items.COMMAND_BLOCK),
                new ItemStack(Items.CHEST),
                new ItemStack(Items.ENDER_PEARL),
                new ItemStack(Items.COMPARATOR)
        };
        int tabY = panelY + 30;
        int tabGap = 3;
        int tabH = cfg.touchLargeMode ? 21 : 18;
        int tabW = (panelW - 16 - tabGap * (tabLabels.length - 1)) / tabLabels.length;
        for (int i = 0; i < tabLabels.length; i++) {
            final int ti = i;
            UiTheme.Tone tTone = i == TAB_BOT ? UiTheme.Tone.PRIMARY : (activeTab == i ? UiTheme.Tone.INFO : UiTheme.Tone.NEUTRAL);
            addDrawableChild(new ModernButton(panelX + 8 + i * (tabW + tabGap), tabY, tabW, tabH, tabLabels[i],
                    tTone, activeTab == i, b -> {
                activeTab = ti;
                gridPage = 0;
                playerPage = 0;
                waypointPage = 0;
                init();
            }).setIcon(tabIcons[i]));
        }

        int bodyX = panelX + 8;
        int bodyY = tabY + tabH + 4;
        int bodyW = panelW - 16;
        int bodyH = panelY + panelH - bodyY - 24;

        if (activeTab == TAB_BOT) {
            buildBotTab(bodyX, bodyY, bodyW, bodyH, cfg, vi);
        } else if (activeTab == TAB_SERVER) {
            buildServerTab(bodyX, bodyY, bodyW, bodyH, cfg, vi);
        } else if (activeTab == TAB_TP) {
            buildTpAndWaypointsTab(bodyX, bodyY, bodyW, bodyH, cfg, vi);
        } else {
            buildBotSettings(bodyX, bodyY, bodyW, bodyH, cfg, vi);
        }

        // Responsive footer bar: fits cleanly at sw=320 (bodyW=290) AND wide PC screens!
        int fy = panelY + panelH - 21;
        int fGap = 3;
        boolean narrow = bodyW < 340;
        int stopW = narrow ? 48 : 62;
        int resW = narrow ? 48 : 60;
        int radW = narrow ? 54 : 84;
        int camW = narrow ? 48 : 60;
        int squadW = Math.max(54, bodyW - (stopW + resW + radW + camW + fGap * 4));

        int fx = bodyX;
        addDrawableChild(new ModernButton(fx, fy, stopW, 16, narrow ? "■Dừng" : (vi ? "■ !dung" : "■ Stop"),
                UiTheme.Tone.DANGER, false, b -> sendBot(cfg.cmd("dung")))
                .setTooltipText("Dừng khẩn cấp Bot (!dung)"));
        fx += stopW + fGap;
        addDrawableChild(new ModernButton(fx, fy, resW, 16, narrow ? "▶Tiếp" : (vi ? "▶ !tiep" : "▶ Resume"),
                UiTheme.Tone.SUCCESS, false, b -> sendBot(cfg.cmd("tiep")))
                .setTooltipText("Cho Bot tiếp tục (!tiep)"));
        fx += resW + fGap;
        addDrawableChild(new ModernButton(fx, fy, radW, 16, narrow ? "◎Vòng" : (vi ? "◎ Vòng tròn" : "◎ Radial"),
                UiTheme.Tone.WARN, false, b -> {
            if (client != null) client.setScreen(new BotRadialScreen());
        }).setTooltipText("Mở Vòng tròn Bot nhanh"));
        fx += radW + fGap;
        ClientConfig.BotProfile activeProf = cfg.getActiveProfile();
        String squadLbl = cfg.isMultiTargetActive()
                ? (narrow ? ("Đa:" + cfg.activeTargets().size()) : (vi ? "Đa Bot (" + cfg.activeTargets().size() + ")" : "All (" + cfg.activeTargets().size() + ")"))
                : ("⇄ " + (narrow ? activeProf.name : activeProf.displayLabel()));
        String targetTip = cfg.isMultiTargetActive()
                ? ("Đang bật Đa Bot (" + String.join(", ", cfg.activeTargets()) + ") — Bấm để chỉnh")
                : ("Đổi Bot đích: " + activeProf.displayLabel());
        addDrawableChild(new ModernButton(fx, fy, squadW, 16, squadLbl,
                cfg.broadcastToSquad ? UiTheme.Tone.ACCENT : UiTheme.Tone.INFO,
                activeTab == TAB_BOT && activeSubTab == SUB_SQUAD, b -> {
            activeTab = TAB_BOT;
            activeSubTab = SUB_SQUAD;
            editingBotId = null;
            squadShowOnline = false;
            init();
        }).setTooltipText(targetTip));
        fx += squadW + fGap;
        addDrawableChild(new ModernButton(fx, fy, camW, 16,
                DuelCameraController.active ? (narrow ? "Cam●" : (vi ? "Tắt Cam" : "Cam OFF")) : (narrow ? "Cam" : (vi ? "Cam Kèo" : "Duel Cam")),
                UiTheme.Tone.WARN, DuelCameraController.active, b -> {
            DuelCameraController.toggle(client);
            init();
        }).setTooltipText("Bật/Tắt Camera Kèo điện ảnh (Phím V)"));
    }

    private void buildBotTab(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        if (activeSubTab > SUB_NEW16) activeSubTab = SUB_QUICK;
        String[] subLabels = vi
                ? new String[]{"Nhanh", "Chiến", "Đi lại", "Đào", "Kit", "Chọn Bot", "Mới 16"}
                : new String[]{"Quick", "Combat", "Move", "Mine", "Kit", "Bots", "New 16"};
        int gap = 2;
        int subH = cfg.touchLargeMode ? 19 : 16;
        int sw = (w - gap * (subLabels.length - 1)) / subLabels.length;
        for (int i = 0; i < subLabels.length; i++) {
            final int si = i;
            UiTheme.Tone t = (i == SUB_NEW16) ? UiTheme.Tone.SUCCESS : UiTheme.Tone.PRIMARY;
            addDrawableChild(new ModernButton(x + i * (sw + gap), y, sw, subH, subLabels[i],
                    t, activeSubTab == i, b -> {
                activeSubTab = si;
                playerPage = 0;
                init();
            }));
        }

        int cy = y + subH + 4;
        int ch = h - subH - 4;
        switch (activeSubTab) {
            case SUB_QUICK -> buildBotQuick(x, cy, w, ch, cfg, vi);
            case SUB_COMBAT -> buildBotCombat(x, cy, w, ch, cfg, vi);
            case SUB_MOVE -> buildBotMove(x, cy, w, ch, cfg, vi);
            case SUB_MINE -> buildBotMine(x, cy, w, ch, cfg, vi);
            case SUB_KIT -> buildBotKit(x, cy, w, ch, cfg, vi);
            case SUB_SQUAD -> buildBotSquad(x, cy, w, ch, cfg, vi);
            default -> buildBotNew16(x, cy, w, ch, cfg, vi);
        }
    }

    private static int fitRowH(int availH, int rows, int gap, int maxH) {
        if (rows <= 0) return maxH;
        int h = (availH - gap * (rows - 1)) / rows;
        return Math.max(13, Math.min(maxH, h));
    }

    private void buildBotNew16(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int cols = 4;
        int gap = 3;
        int rowGap = h < 142 ? 2 : 3;
        int secGap = h < 142 ? 2 : 4;
        int bh = fitRowH(h - secGap, 6, rowGap, 21);
        int step = bh + rowGap;
        int bw = (w - gap * (cols - 1)) / cols;

        String[][] cmds = {
            // Move (4)
            {"!waypoint", cfg.cmd("waypoint")}, {"!yaw 0", cfg.cmd("yaw") + " 0"},
            {"!swim up", cfg.cmd("swim") + " up"}, {"!dodge", cfg.cmd("dodge")},
            // Survival (4)
            {"!bridge", cfg.cmd("bridge")}, {"!digdown", cfg.cmd("digdown")},
            {"!torch", cfg.cmd("torch")}, {"!weather", cfg.cmd("weather")},
            // Inventory (4)
            {"!armor", cfg.cmd("armor")}, {"!count", cfg.cmd("count") + " totem_of_undying"},
            {"!open", cfg.cmd("open")}, {"!trash", cfg.cmd("trash")},
            // Combat & Info (4)
            {"!target", cfg.cmd("target")}, {"!bow", cfg.cmd("bow")},
            {"!health", cfg.cmd("health")}, {"!near", cfg.cmd("near")}
        };
        for (int i = 0; i < cmds.length; i++) {
            int r = i / cols;
            int c = i % cols;
            String cmd = cmds[i][1];
            UiTheme.Tone tone = switch (r) {
                case 0 -> UiTheme.Tone.PRIMARY;
                case 1 -> UiTheme.Tone.WARN;
                case 2 -> UiTheme.Tone.INFO;
                default -> UiTheme.Tone.DANGER;
            };
            addDrawableChild(new ModernButton(x + c * (bw + gap), y + r * step, bw, bh, cmds[i][0], tone, false,
                    b -> sendBot(cmd)));
        }

        // 4 Live API GET endpoints (/inventory, /players, /pos, /health)
        int ay = y + 4 * step + secGap;
        addDrawableChild(new ModernButton(x, ay, bw, bh, "API: /inventory", UiTheme.Tone.SUCCESS, false,
                b -> BotApiClient.fetchInventory(client)));
        addDrawableChild(new ModernButton(x + (bw + gap), ay, bw, bh, "API: /players", UiTheme.Tone.SUCCESS, false,
                b -> BotApiClient.fetchPlayers(client)));
        addDrawableChild(new ModernButton(x + (bw + gap) * 2, ay, bw, bh, "API: /pos", UiTheme.Tone.SUCCESS, false,
                b -> BotApiClient.fetchPos(client)));
        addDrawableChild(new ModernButton(x + (bw + gap) * 3, ay, bw, bh, "API: /health", UiTheme.Tone.SUCCESS, false,
                b -> BotApiClient.fetchHealth(client)));

        // 2 quick POST /api/mod/action pills
        int qy = ay + step;
        int hw = (w - gap) / 2;
        addDrawableChild(new ModernButton(x, qy, hw, bh, vi ? "Action: Về nhà (home)" : "Action: home",
                UiTheme.Tone.ACCENT, false, b -> BotApiClient.sendAction(client, "home", null)));
        addDrawableChild(new ModernButton(x + hw + gap, qy, hw, bh, vi ? "Action: Quét quanh (scan)" : "Action: scan",
                UiTheme.Tone.ACCENT, false, b -> BotApiClient.sendAction(client, "scan", null)));
    }

    private void buildBotQuick(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int cols = 4;
        int gap = 3;
        int rowGap = h < 142 ? 2 : 3;
        int secGap = h < 142 ? 2 : 3;
        int bh = fitRowH(h - secGap, 6, rowGap, 20);
        int step = bh + rowGap;
        int bw = (w - gap * (cols - 1)) / cols;

        String[][] actions = {
            {vi ? "Lại đây (!den)" : "Come (!den)", cfg.cmd("den")},
            {vi ? "Hộ vệ (!hove)" : "Guard (!hove)", cfg.cmd("hove")},
            {vi ? "Ép ăn (!an)" : "Eat (!an)", cfg.cmd("an")},
            {vi ? "Mặc đồ (!macdo)" : "Equip (!macdo)", cfg.cmd("macdo")},
            {vi ? "Totem (!totem)" : "Totem (!totem)", cfg.cmd("totem")},
            {vi ? "Túi đồ (!tui)" : "Inv (!tui)", cfg.cmd("tui")},
            {vi ? "Trạng thái" : "Status", cfg.cmd("trangthai")},
            {vi ? "Giao đồ (!ve)" : "Return (!ve)", cfg.cmd("ve")},
            {vi ? "Rút lui (!retreat)" : "Retreat", cfg.cmd("retreat")},
            {vi ? "Ngồi (!ngoi)" : "Sneak (!ngoi)", cfg.cmd("ngoi")},
            {vi ? "Ngủ (!sleep)" : "Sleep (!sleep)", cfg.cmd("sleep")},
            {vi ? "Hồi sinh" : "Respawn", cfg.cmd("respawn")},
            {vi ? "AFK (!afk)" : "AFK (!afk)", cfg.cmd("afk")},
            {vi ? "Ping (!ping)" : "Ping (!ping)", cfg.cmd("ping")},
            {vi ? "HUD (!hud)" : "HUD (!hud)", cfg.cmd("hud")},
            {vi ? "Gỡ kẹt (!unstuck)" : "Unstuck", cfg.cmd("unstuck")}
        };
        for (int i = 0; i < actions.length; i++) {
            int r = i / cols;
            int c = i % cols;
            String cmd = actions[i][1];
            UiTheme.Tone t = r == 0 ? UiTheme.Tone.PRIMARY : (r == 1 ? UiTheme.Tone.INFO : UiTheme.Tone.NEUTRAL);
            addDrawableChild(new ModernButton(x + c * (bw + gap), y + r * step, bw, bh, actions[i][0], t, false,
                    b -> sendBot(cmd)));
        }

        int by = y + 4 * step + secGap;
        int sw = (w - gap * 3) / 4;
        String targetBot = cfg.getActiveProfile().name;
        boolean svOn = cfg.serverPluginIntegration;
        boolean multiOn = cfg.isMultiTargetActive();
        int targetCount = cfg.activeTargets().size();
        UiTheme.Tone svTone = svOn ? UiTheme.Tone.SUCCESS : UiTheme.Tone.NEUTRAL;
        String svOffMsg = vi
                ? "§e[SV Bridge] Đang tắt 'Gắn Plugin SV' trong Cài đặt → Trang 2!"
                : "§e[SV Bridge] 'SV Bridge' is disabled in Settings → Page 2!";
        String pullLbl = multiOn
                ? (vi ? ("⚡ Kéo (" + targetCount + ")") : ("⚡ Pull (" + targetCount + ")"))
                : (vi ? "⚡ Kéo Bot (SV)" : "⚡ Pull Bot (SV)");
        addDrawableChild(new ModernButton(x, by, sw, bh, pullLbl,
                svTone, multiOn, b -> TouchSmpClientMod.pullBotsHereServer(client))
                .setTooltipText(multiOn
                        ? ("Kéo TẤT CẢ " + targetCount + " Bot: " + String.join(", ", cfg.activeTargets()))
                        : ("Kéo Bot " + targetBot + " tới chỗ bạn (bot here)")));
        addDrawableChild(new ModernButton(x + sw + gap, by, sw, bh, vi ? "⚡ Tới Bot (SV)" : "⚡ TP Bot (SV)",
                svTone, false, b -> {
            if (!cfg.serverPluginIntegration) {
                if (client != null && client.player != null) client.player.sendMessage(Text.literal(svOffMsg), false);
                return;
            }
            TouchSmpClientMod.runServerCommand(client, "bot tp --bot " + targetBot);
        }).setTooltipText("Dịch chuyển tới Bot đang chọn: " + targetBot));
        addDrawableChild(new ModernButton(x + (sw + gap) * 2, by, sw, bh, vi ? "⚡ Túi Bot (SV)" : "⚡ Bot Inv (SV)",
                svTone, false, b -> {
            if (!cfg.serverPluginIntegration) {
                if (client != null && client.player != null) client.player.sendMessage(Text.literal(svOffMsg), false);
                return;
            }
            TouchSmpClientMod.runServerCommand(client, "bot inv --bot " + targetBot);
        }).setTooltipText("Mở túi đồ Bot đang chọn: " + targetBot));
        addDrawableChild(new ModernButton(x + (sw + gap) * 3, by, sw, bh, vi ? "◎ Tâm ngắm" : "◎ Crosshair",
                UiTheme.Tone.WARN, false, b -> {
            TouchSmpClientMod.triggerSmartCrosshair(client);
            if (client != null) client.setScreen(null);
        }));

        int iy = by + step;
        boolean narrow = w < 340;
        int allW = narrow ? 52 : 76;
        int kw = narrow ? 22 : 24;
        int sendW = narrow ? 42 : 48;
        addDrawableChild(new ModernButton(x, iy, allW, bh, cfg.broadcastScopeLabel(narrow, vi),
                UiTheme.Tone.ACCENT, cfg.broadcastToSquad, b -> {
            cfg.broadcastToSquad = !cfg.broadcastToSquad;
            ClientConfig.save();
            init();
        }).setTooltipText("1 chạm áp dụng cho nhiều/TẤT CẢ Bot (Kit, Kéo Bot, Lệnh, Restart)"));
        int boxX = x + allW + gap;
        int boxW = w - allW - kw - sendW - gap * 3;
        quickCmdBox = addStyledInput(boxX, iy, boxW, bh, 160, quickCmdDraft,
                vi ? "Lệnh bot (!hove, !chat hi, !goto ...)" : "Bot command...");
        quickCmdBox.setChangedListener(s -> quickCmdDraft = s);

        addDrawableChild(new ModernButton(boxX + boxW + gap, iy, kw, bh, "⌨", UiTheme.Tone.WARN, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, vi ? "NHẬP LỆNH BOT" : "BOT COMMAND",
                        quickCmdBox.getText(), "!hove, !goto 10 64 20...", 160,
                        val -> quickCmdDraft = val,
                        val -> sendBot(val), vi ? "▶ Gửi" : "▶ Send"));
            }
        }));
        addDrawableChild(new ModernButton(x + w - sendW, iy, sendW, bh, vi ? "Gửi" : "Send",
                UiTheme.Tone.PRIMARY, true, b -> {
            String cmd = quickCmdBox.getText().trim();
            if (!cmd.isEmpty()) {
                sendBot(cmd);
                quickCmdDraft = "";
                quickCmdBox.setText("");
            }
        }));
    }

    private void buildBotCombat(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        BotState.BotSnapshot s = BotState.get(cfg.primaryBot);
        int gap = 3;
        int rowGap = h < 142 ? 2 : 4;
        int bh = fitRowH(h, 6, rowGap, 20);
        int step = bh + rowGap;

        int topW = (w - gap * 4) / 5;
        addDrawableChild(new ModernButton(x, y, topW, bh, "⚔ !pvp on", UiTheme.Tone.DANGER, s.pvpMode,
                b -> { s.pvpMode = true; sendBot(cfg.cmd("pvp") + " on"); init(); }));
        addDrawableChild(new ModernButton(x + (topW + gap), y, topW, bh, "🛡 !pvp off", UiTheme.Tone.SUCCESS, !s.pvpMode,
                b -> { s.pvpMode = false; sendBot(cfg.cmd("pvp") + " off"); init(); }));
        addDrawableChild(new ModernButton(x + (topW + gap) * 2, y, topW, bh, vi ? "Hộ vệ" : "Guard", UiTheme.Tone.INFO, s.guardEnabled,
                b -> sendBot(cfg.cmd("hove"))));
        addDrawableChild(new ModernButton(x + (topW + gap) * 3, y, topW, bh, vi ? "Hỗ trợ" : "Assist", UiTheme.Tone.ACCENT, false,
                b -> sendBot(cfg.cmd("assist"))));
        addDrawableChild(new ModernButton(x + (topW + gap) * 4, y, topW, bh, vi ? "Khiên" : "Shield", UiTheme.Tone.WARN, false,
                b -> sendBot(cfg.cmd("shield"))));

        int sy = y + step;
        String[] styleIds = {"full", "kiem", "crystal", "cung", "thu"};
        String[] styleLabels = vi ? new String[]{"Full", "Kiếm", "Crystal", "Cung", "Thủ"}
                : new String[]{"Full", "Sword", "Crystal", "Bow", "Def"};
        int stw = (w - gap * 4) / 5;
        for (int i = 0; i < styleIds.length; i++) {
            String sid = styleIds[i];
            boolean cur = sid.equalsIgnoreCase(s.pvpStyle);
            addDrawableChild(new ModernButton(x + i * (stw + gap), sy, stw, bh,
                    (cur ? "★ " : "") + styleLabels[i], UiTheme.Tone.WARN, cur, b -> {
                s.pvpStyle = sid;
                sendBot(cfg.cmd("kieupvp") + " " + sid);
                init();
            }));
        }

        int ky = sy + step;
        int kw = (w - gap * 2) / 3;
        addSkillBtn(x, ky, kw, bh, "Crystal", s.skillCrystal, "crystal", cfg, s);
        addSkillBtn(x + kw + gap, ky, kw, bh, "Pearl", s.skillPearl, "pearl", cfg, s);
        addSkillBtn(x + (kw + gap) * 2, ky, kw, bh, "Ninja", s.skillNinja, "ninja", cfg, s);
        addSkillBtn(x, ky + step, kw, bh, vi ? "Cung (bow)" : "Bow", s.skillBow, "cung", cfg, s);
        addSkillBtn(x + kw + gap, ky + step, kw, bh, "Mace (1.21+)", s.skillMace, "mace", cfg, s);
        addSkillBtn(x + (kw + gap) * 2, ky + step, kw, bh, "Cobweb", s.skillCobweb, "cobweb", cfg, s);

        int oy = ky + 2 * step;
        addSettingSwitch(x, oy, kw, bh, vi ? "Lang thang" : "Wander", s.settingWander, "langthang", cfg, s);
        addSettingSwitch(x + kw + gap, oy, kw, bh, vi ? "Đánh quái" : "Attack Mob", s.settingAttackMob, "danhquai", cfg, s);
        addSettingSwitch(x + (kw + gap) * 2, oy, kw, bh, vi ? "Rương spawn" : "Spawn Chest", s.settingSpawnChest, "ruongspawn", cfg, s);

        int qy = oy + step;
        int smallW = w < 340 ? Math.max(46, w * 18 / 100) : 68;
        int stopW = w < 340 ? Math.max(66, w * 25 / 100) : 84;
        int duelW = Math.max(60, w - (smallW * 2 + stopW + gap * 3));
        String b1 = cfg.primaryBot == null || cfg.primaryBot.isBlank() ? "B1" : cfg.primaryBot;
        String b2 = cfg.getSecondaryBotName();
        String duelLbl = w < 340
                ? (vi ? ("⚔ Kèo: " + b1) : ("⚔ Duel"))
                : (vi ? ("⚔ Tạo Kèo: " + b1 + " vs " + (b2.isEmpty() ? "?" : b2))
                      : ("⚔ Duel: " + b1 + " vs " + (b2.isEmpty() ? "?" : b2)));
        addDrawableChild(new ModernButton(x, qy, smallW, bh, w < 340 ? "Cài" : "!caidat",
                UiTheme.Tone.INFO, false, b -> sendBot(cfg.cmd("caidat"))));
        addDrawableChild(new ModernButton(x + smallW + gap, qy, smallW, bh, vi ? "Rút lui" : "Retreat",
                UiTheme.Tone.WARN, false, b -> sendBot(cfg.cmd("retreat"))));
        addDrawableChild(new ModernButton(x + (smallW + gap) * 2, qy, duelW, bh, duelLbl,
                UiTheme.Tone.SUCCESS, true, b -> TouchSmpClientMod.startBotDuel(client, b1, b2))
                .setTooltipText("Khởi động kèo PvP: !tiep + !pvp <đối thủ> cho cả " + b1 + " và " + (b2.isEmpty() ? "B2" : b2)));
        addDrawableChild(new ModernButton(x + w - stopW, qy, stopW, bh, w < 340 ? (vi ? "■ DỪNG" : "■ STOP") : (vi ? "■ DỪNG KÈO" : "■ STOP DUEL"),
                UiTheme.Tone.DANGER, true, b -> TouchSmpClientMod.stopBotDuel(client))
                .setTooltipText("Gửi !pvp off + !dung cho cả B1, B2 (và toàn bộ Bot khi bật Đa Bot)"));
    }

    private void addSkillBtn(int x, int y, int w, int h, String label, boolean on, String key, ClientConfig cfg, BotState.BotSnapshot s) {
        addDrawableChild(new ModernButton(x, y, w, h, label + ": " + (on ? "ON" : "OFF"),
                on ? UiTheme.Tone.SUCCESS : UiTheme.Tone.NEUTRAL, on, b -> {
            boolean next = !on;
            switch (BotState.mapSkillKey(key)) {
                case "crystal" -> s.skillCrystal = next;
                case "pearl" -> s.skillPearl = next;
                case "ninja" -> s.skillNinja = next;
                case "bow" -> s.skillBow = next;
                case "mace" -> s.skillMace = next;
                case "cobweb" -> s.skillCobweb = next;
                default -> {}
            }
            sendBot(cfg.cmd("caidat") + " " + key + " " + (next ? "on" : "off"));
            init();
        }));
    }

    private void addSettingSwitch(int x, int y, int w, int h, String label, boolean on, String key, ClientConfig cfg, BotState.BotSnapshot s) {
        addDrawableChild(new ModernButton(x, y, w, h, label + ": " + (on ? "ON" : "OFF"),
                on ? UiTheme.Tone.INFO : UiTheme.Tone.NEUTRAL, on, b -> {
            boolean next = !on;
            switch (key) {
                case "langthang" -> s.settingWander = next;
                case "danhquai" -> s.settingAttackMob = next;
                case "ruongspawn" -> s.settingSpawnChest = next;
                default -> {}
            }
            sendBot(cfg.cmd("caidat") + " " + key + " " + (next ? "on" : "off"));
            init();
        }));
    }

    private void buildBotMove(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        int rowGap = h < 142 ? 2 : 3;
        int bh = fitRowH(h, 7, rowGap, 19);
        int step = bh + rowGap;

        int[] steps = {5, 10, 20, 50};
        int sw = (w - gap * 3) / 4;
        for (int i = 0; i < steps.length; i++) {
            final int st = steps[i];
            addDrawableChild(new ModernButton(x + i * (sw + gap), y, sw, bh, st + " bl",
                    UiTheme.Tone.INFO, moveStep == st, b -> {
                moveStep = st;
                init();
            }));
        }

        int cy = y + step;
        addDrawableChild(new ModernButton(x, cy, sw, bh, vi ? "▲ Bắc" : "▲ North", UiTheme.Tone.PRIMARY, false,
                b -> sendBot(cfg.cmd("di") + " bac " + moveStep)));
        addDrawableChild(new ModernButton(x + sw + gap, cy, sw, bh, vi ? "▼ Nam" : "▼ South", UiTheme.Tone.PRIMARY, false,
                b -> sendBot(cfg.cmd("di") + " nam " + moveStep)));
        addDrawableChild(new ModernButton(x + (sw + gap) * 2, cy, sw, bh, vi ? "▶ Đông" : "▶ East", UiTheme.Tone.PRIMARY, false,
                b -> sendBot(cfg.cmd("di") + " dong " + moveStep)));
        addDrawableChild(new ModernButton(x + (sw + gap) * 3, cy, sw, bh, vi ? "◀ Tây" : "◀ West", UiTheme.Tone.PRIMARY, false,
                b -> sendBot(cfg.cmd("di") + " tay " + moveStep)));

        String[][] cmds = {
            {vi ? "Goto Tôi" : "Goto Me", buildGotoMe(cfg)},
            {"!sethome", cfg.cmd("sethome")},
            {"!home", cfg.cmd("home")},
            {"!back", cfg.cmd("back")},
            {"!spawn", cfg.cmd("spawn")},
            {"!tpa", cfg.cmd("tpa")},
            {"!tpaccept", cfg.cmd("tpaccept")},
            {"!tpdeny", cfg.cmd("tpdeny")},
            {"!tpcancel", cfg.cmd("tpcancel")},
            {"!follow", cfg.cmd("follow")},
            {"!patrol", cfg.cmd("patrol")},
            {"!circle", cfg.cmd("circle")},
            {"!sprint", cfg.cmd("sprint")},
            {"!nhay", cfg.cmd("nhay")},
            {"!pos", cfg.cmd("pos")},
            {"!unstuck", cfg.cmd("unstuck")}
        };
        int gy = cy + step;
        for (int i = 0; i < cmds.length; i++) {
            int r = i / 4;
            int c = i % 4;
            String cmd = cmds[i][1];
            addDrawableChild(new ModernButton(x + c * (sw + gap), gy + r * step, sw, bh, cmds[i][0],
                    r == 0 ? UiTheme.Tone.SUCCESS : UiTheme.Tone.NEUTRAL, false, b -> sendBot(cmd)));
        }

        int iy = gy + 4 * step;
        gotoBox = addStyledInput(x, iy, w - 78, bh, 64, gotoDraft, "X Y Z...");
        gotoBox.setChangedListener(s -> gotoDraft = s);
        addDrawableChild(new ModernButton(x + w - 75, iy, 22, bh, "⌨", UiTheme.Tone.WARN, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, "TỌA ĐỘ !goto", gotoBox.getText(), "120 64 -45", 64,
                        v -> gotoDraft = v, v -> sendBot(cfg.cmd("goto") + " " + v.trim()), "▶ Đi"));
            }
        }));
        addDrawableChild(new ModernButton(x + w - 50, iy, 50, bh, "!goto", UiTheme.Tone.PRIMARY, true, b -> {
            String t = gotoBox.getText().trim();
            if (!t.isEmpty()) sendBot(cfg.cmd("goto") + " " + t);
        }));
    }

    private String buildGotoMe(ClientConfig cfg) {
        if (client == null || client.player == null) return cfg.cmd("den");
        return cfg.cmd("goto") + " " + (int) Math.floor(client.player.getX()) + " "
                + (int) Math.floor(client.player.getY()) + " " + (int) Math.floor(client.player.getZ());
    }

    private void buildBotMine(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        int rowGap = h < 142 ? 2 : 3;
        int bh = fitRowH(h, 6, rowGap, 21);
        int step = bh + rowGap;
        int bw = (w - gap * 3) / 4;
        String[][] items = {
            {vi ? "Đá x64" : "Stone x64", cfg.cmd("dao") + " stone 64"},
            {vi ? "Than x64" : "Coal x64", cfg.cmd("dao") + " coal_ore 64"},
            {vi ? "Sắt x64" : "Iron x64", cfg.cmd("dao") + " iron_ore 64"},
            {vi ? "KC x32" : "Diamond x32", cfg.cmd("dao") + " diamond_ore 32"},
            {vi ? "Chặt gỗ" : "Chop (!chop)", cfg.cmd("chop")},
            {vi ? "Nông sản" : "Farm (!farm)", cfg.cmd("farm")},
            {vi ? "Săn quái" : "Hunt (!hunt)", cfg.cmd("hunt")},
            {vi ? "Câu cá" : "Fish (!fish)", cfg.cmd("fish")},
            {vi ? "Nhặt đồ" : "Pickup", cfg.cmd("pickup")},
            {vi ? "Gieo hạt" : "Plant", cfg.cmd("plant")},
            {vi ? "Đào hầm" : "Tunnel", cfg.cmd("tunnel")},
            {vi ? "Xây trụ" : "Pillar", cfg.cmd("pillar")},
            {vi ? "Dùng tay" : "Use", cfg.cmd("use")},
            {vi ? "Giao (!ve)" : "Deliver", cfg.cmd("ve")},
            {vi ? "Quét obs" : "Scan Obs", cfg.cmd("scan") + " obsidian 32"},
            {vi ? "⛏ Tâm ngắm" : "⛏ Mine Aim", "_SMART_MINE"}
        };
        for (int i = 0; i < items.length; i++) {
            int r = i / 4;
            int c = i % 4;
            String cmd = items[i][1];
            UiTheme.Tone tone = "_SMART_MINE".equals(cmd) ? UiTheme.Tone.WARN : (r == 0 ? UiTheme.Tone.INFO : UiTheme.Tone.NEUTRAL);
            addDrawableChild(new ModernButton(x + c * (bw + gap), y + r * step, bw, bh, items[i][0], tone, false, b -> {
                if ("_SMART_MINE".equals(cmd)) {
                    TouchSmpClientMod.triggerSmartMine(client);
                    if (client != null) client.setScreen(null);
                } else {
                    sendBot(cmd);
                }
            }));
        }

        int iy = y + 4 * step;
        mineBlockBox = addStyledInput(x, iy, w - 78, bh, 64, mineDraft,
                vi ? "Mã block (diamond_ore, oak_log...)" : "Block ID...");
        mineBlockBox.setChangedListener(s -> mineDraft = s);
        addDrawableChild(new ModernButton(x + w - 75, iy, 22, bh, "⌨", UiTheme.Tone.WARN, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, "MÃ KHỐI !dao", mineBlockBox.getText(),
                        "diamond_ore, oak_log...", 64,
                        v -> mineDraft = v, v -> sendBot(cfg.cmd("dao") + " " + v.trim() + " 64"), "▶ Đào"));
            }
        }));
        addDrawableChild(new ModernButton(x + w - 50, iy, 50, bh, "!dao 64", UiTheme.Tone.SUCCESS, true, b -> {
            String t = mineBlockBox.getText().trim();
            if (!t.isEmpty()) sendBot(cfg.cmd("dao") + " " + t + " 64");
        }));

        int ey = iy + step;
        int ew = (w - gap * 2) / 3;
        addDrawableChild(new ModernButton(x, ey, ew, bh, vi ? "Nung sắt (!smelt)" : "Smelt Iron", UiTheme.Tone.NEUTRAL, false,
                b -> sendBot(cfg.cmd("smelt") + " raw_iron 16")));
        addDrawableChild(new ModernButton(x + ew + gap, ey, ew, bh, vi ? "Chế tạo (!craft)" : "Craft", UiTheme.Tone.NEUTRAL, false,
                b -> sendBot(cfg.cmd("craft") + " torch 16")));
        addDrawableChild(new ModernButton(x + (ew + gap) * 2, ey, ew, bh, vi ? "Cất đồ (!catdo)" : "Store (!catdo)", UiTheme.Tone.INFO, false,
                b -> sendBot(cfg.cmd("catdo"))));
    }

    private void buildBotKit(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        int rowGap = h < 142 ? 2 : 3;
        int bh = fitRowH(h, 6, rowGap, 20);
        int step = bh + rowGap;
        int cols = 4;
        int kw = (w - gap * (cols - 1)) / cols;
        for (int i = 0; i < KitCatalog.KITS.size(); i++) {
            KitCatalog.KitDef k = KitCatalog.KITS.get(i);
            int r = i / cols;
            int c = i % cols;
            addDrawableChild(new ModernButton(x + c * (kw + gap), y + r * step, kw, bh, k.label(vi),
                    i < 3 ? UiTheme.Tone.WARN : (i >= 8 ? UiTheme.Tone.SUCCESS : UiTheme.Tone.INFO), false,
                    b -> KitDeliveryService.deliverKit(client, k)));
        }

        int my = y + 3 * step;
        boolean narrow = w < 340;
        String modeLabel = switch (cfg.kitDeliveryMode) {
            case ClientConfig.KIT_MODE_OP_GIVE -> narrow ? "OP (/give)" : (vi ? "Chế độ: OP (/give)" : "Mode: OP (/give)");
            case ClientConfig.KIT_MODE_SURVIVAL -> narrow ? (vi ? "Ném túi" : "Drop") : (vi ? "Chế độ: Ném túi" : "Mode: Survival Drop");
            default -> narrow ? "Bridge (/bot)" : (vi ? "Chế độ: Bridge (/bot kit)" : "Mode: Bridge");
        };
        int modeW = narrow ? 104 : (w - gap * 2) * 38 / 100;
        int verW = narrow ? 94 : (w - gap * 2) * 33 / 100;
        int allW = w - modeW - verW - gap * 2;
        addDrawableChild(new ModernButton(x, my, modeW, bh, modeLabel, UiTheme.Tone.PRIMARY, true, b -> {
            cfg.kitDeliveryMode = (cfg.kitDeliveryMode + 1) % 3;
            ClientConfig.save();
            init();
        }).setTooltipText("Đổi cách cấp Kit: Bridge (/bot kit) / OP (/give) / Ném túi"));
        addDrawableChild(new ModernButton(x + modeW + gap, my, verW, bh,
                narrow ? (cfg.kitUse121Syntax ? "1.21+ (Mace)" : "1.20.4")
                       : (cfg.kitUse121Syntax ? "Bản: 1.21+ (Mace/Wind)" : "Bản: 1.20.4 (No Mace)"),
                UiTheme.Tone.ACCENT, cfg.kitUse121Syntax, b -> {
            cfg.kitUse121Syntax = !cfg.kitUse121Syntax;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + modeW + verW + gap * 2, my, allW, bh,
                cfg.broadcastScopeLabel(narrow, vi),
                UiTheme.Tone.SUCCESS, cfg.broadcastToSquad, b -> {
            cfg.broadcastToSquad = !cfg.broadcastToSquad;
            ClientConfig.save();
            init();
        }).setTooltipText(cfg.isMultiTargetActive()
                ? ("Đang cấp Kit cùng lúc cho " + cfg.activeTargets().size() + " Bot: " + String.join(", ", cfg.activeTargets()))
                : "Bật để bấm 1 lần cấp Kit cho 2 / TẤT CẢ Bot cùng lúc!"));

        int ty = my + step;
        int tw = (w - gap * 4) / 5;
        addDrawableChild(new ModernButton(x, ty, tw, bh, (cfg.kitAutoStop ? "✔ " : "✖ ") + "!dung",
                UiTheme.Tone.SUCCESS, cfg.kitAutoStop, b -> { cfg.kitAutoStop = !cfg.kitAutoStop; ClientConfig.save(); init(); }));
        addDrawableChild(new ModernButton(x + (tw + gap), ty, tw, bh, (cfg.kitAutoEquip ? "✔ " : "✖ ") + "!macdo",
                UiTheme.Tone.SUCCESS, cfg.kitAutoEquip, b -> { cfg.kitAutoEquip = !cfg.kitAutoEquip; ClientConfig.save(); init(); }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, ty, tw, bh, (cfg.kitAutoResume ? "✔ " : "✖ ") + "!tiep",
                UiTheme.Tone.SUCCESS, cfg.kitAutoResume, b -> { cfg.kitAutoResume = !cfg.kitAutoResume; ClientConfig.save(); init(); }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 3, ty, tw, bh, vi ? "✖ Xóa kho" : "✖ Clear",
                UiTheme.Tone.DANGER, false, b -> KitDeliveryService.clearBotInventory(client)));
        addDrawableChild(new ModernButton(x + (tw + gap) * 4, ty, tw, bh, vi ? "■ Hủy" : "■ Cancel",
                UiTheme.Tone.WARN, false, b -> KitDeliveryService.cancel()));

        int iy = ty + step;
        String[][] ops = {
            {"!tui", cfg.cmd("tui")}, {"!vutdo", cfg.cmd("vutdo")}, {"!catdo", cfg.cmd("catdo")},
            {"!take all", cfg.cmd("take") + " all"}, {"!sort", cfg.cmd("sort")}, {"!swap", cfg.cmd("swap")}
        };
        int ow = (w - gap * 5) / 6;
        for (int i = 0; i < ops.length; i++) {
            String cmd = ops[i][1];
            addDrawableChild(new ModernButton(x + i * (ow + gap), iy, ow, bh, ops[i][0], UiTheme.Tone.NEUTRAL, false,
                    b -> sendBot(cmd)));
        }
    }

    private void buildBotSquad(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        if (editingBotId != null) {
            ClientConfig.BotProfile ep = cfg.findProfile(editingBotId);
            if (ep == null) {
                editingBotId = null;
            } else {
                buildBotEditor(ep, x, y, w, h, cfg, vi);
                return;
            }
        }
        if (squadShowOnline) {
            buildOnlinePlayersView(x, y, w, h, cfg, vi);
            return;
        }

        int gap = 3;
        int rowGap = h < 142 ? 2 : 3;
        int bh = fitRowH(h, 6, rowGap, 19);
        int step = bh + rowGap;

        // Top row: add unlimited bots with optional instance tag + sync from /api/mod/bots
        int syncW = 46;
        int addW = 46;
        int kbW = 18;
        int instW = 58;
        int nameW = Math.max(70, w - (instW + addW + syncW + kbW * 2 + gap * 5));
        botNameBox = addStyledInput(x, y, nameW, bh, 32, newBotDraft,
                vi ? "Tên Bot mới..." : "New bot name...");
        botNameBox.setChangedListener(s -> newBotDraft = s);
        addKbBtn(x + nameW + gap, y, kbW, bh, vi ? "TÊN BOT MỚI" : "NEW BOT NAME",
                botNameBox, "HuyHoangVN", 32, v -> newBotDraft = v);
        int instX = x + nameW + kbW + gap * 2;
        botInstBox = addStyledInput(instX, y, instW, bh, 24, newInstDraft, "render/aistudio");
        botInstBox.setChangedListener(s -> newInstDraft = s);
        addKbBtn(instX + instW + gap, y, kbW, bh, "INSTANCE (render/aistudio)",
                botInstBox, "render / aistudio", 24, v -> newInstDraft = v);
        addDrawableChild(new ModernButton(instX + instW + kbW + gap * 2, y, addW, bh, vi ? "+Thêm" : "+Add",
                UiTheme.Tone.SUCCESS, true, b -> {
            String n = botNameBox.getText().trim();
            if (n.isEmpty()) return;
            String inst = ClientConfig.normalizeInstance(botInstBox.getText());
            String type = ("aistudio".equals(inst) || "ai-studio".equals(inst)) ? "standard" : "render";
            String ver = "standard".equals(type) ? "1.21.4" : "1.20.4";
            ClientConfig.BotProfile created = cfg.addOrUpdateBot(null, n, inst, "", type, ver, null, null);
            newBotDraft = "";
            if (created != null && client != null && client.player != null) {
                client.player.sendMessage(Text.literal("§a[TouchSMP] Đã thêm & chọn Bot đích: §f"
                        + created.displayLabel() + " §7(key=" + cfg.resolveKeySourceLabel(created) + ")"), false);
                BotApiClient.fetchState(client, created.name, false);
                BotApiClient.restartLiveStream(client);
            }
            init();
        }));
        addDrawableChild(new ModernButton(x + w - syncW, y, syncW, bh, "↻ Sync",
                UiTheme.Tone.INFO, false, b -> BotApiClient.fetchBotsList(client, cfg.getActiveProfile(), true)));

        // Paginated unlimited BotProfile list (4 rows per page, responsive height)
        List<ClientConfig.BotProfile> allBots = cfg.getBots();
        ClientConfig.BotProfile active = cfg.getActiveProfile();
        String curB2 = cfg.getSecondaryBotName();
        int perPage = 4;
        int totalPages = Math.max(1, (allBots.size() + perPage - 1) / perPage);
        if (botPage >= totalPages) botPage = totalPages - 1;
        if (botPage < 0) botPage = 0;
        int start = botPage * perPage;
        int end = Math.min(allBots.size(), start + perPage);

        int ry = y + step;
        for (int i = start; i < end; i++) {
            ClientConfig.BotProfile bp = allBots.get(i);
            boolean isActive = bp.id.equalsIgnoreCase(active.id);
            boolean isB1 = cfg.primaryBot != null && cfg.primaryBot.equalsIgnoreCase(bp.name);
            boolean isB2 = !curB2.isEmpty() && curB2.equalsIgnoreCase(bp.name);
            boolean inSq = cfg.isInSquad(bp.name);
            BotState.BotSnapshot snap = BotState.get(bp.name);
            String prefix = isActive ? "★ " : (snap.alive ? "● " : "○ ");
            String warn = snap.instanceMismatch ? " [409!]" : "";
            String lbl = prefix + bp.displayLabel() + warn;

            int rowY = ry + (i - start) * step;
            int editW = 20;
            int rstW = 20;
            int stopW = 20;
            int startW = 20;
            int sqW = 30;
            int b2W = 22;
            int b1W = 22;
            int mainW = Math.max(76, w - (b1W + b2W + sqW + startW + stopW + rstW + editW + gap * 7));

            UiTheme.Tone rowTone = snap.instanceMismatch
                    ? UiTheme.Tone.DANGER
                    : (isActive ? UiTheme.Tone.SUCCESS : (snap.alive ? UiTheme.Tone.INFO : UiTheme.Tone.NEUTRAL));

            int rx = x;
            addDrawableChild(new ModernButton(rx, rowY, mainW, bh, lbl, rowTone, isActive, b -> {
                ClientConfig.BotProfile sel = cfg.selectBot(bp.id);
                if (client != null && client.player != null) {
                    client.player.sendMessage(Text.literal("§a[TouchSMP] Đã chọn Bot đích: §f"
                            + sel.displayLabel() + " §7(host=" + sel.hostOnly(cfg.apiBaseUrl)
                            + ", key=" + cfg.resolveKeySourceLabel(sel) + ")"), false);
                    BotApiClient.fetchState(client, sel.name, false);
                    BotApiClient.restartLiveStream(client);
                }
                init();
            }));
            rx += mainW + gap;
            addDrawableChild(new ModernButton(rx, rowY, b1W, bh, "B1",
                    UiTheme.Tone.SUCCESS, isB1, b -> {
                cfg.setPrimaryDuelBot(bp.id);
                init();
            }));
            rx += b1W + gap;
            addDrawableChild(new ModernButton(rx, rowY, b2W, bh, "B2",
                    UiTheme.Tone.WARN, isB2, b -> {
                cfg.setSecondaryDuelBot(bp.name);
                init();
            }));
            rx += b2W + gap;
            addDrawableChild(new ModernButton(rx, rowY, sqW, bh, inSq ? "✓Đ" : "+Đ",
                    UiTheme.Tone.ACCENT, inSq, b -> {
                cfg.toggleSquadMember(bp.name);
                init();
            }));
            rx += sqW + gap;
            addDrawableChild(new ModernButton(rx, rowY, startW, bh, "▶",
                    UiTheme.Tone.SUCCESS, false, b -> BotApiClient.sendPower(client, bp.name, true)));
            rx += startW + gap;
            addDrawableChild(new ModernButton(rx, rowY, stopW, bh, "■",
                    UiTheme.Tone.DANGER, false, b -> BotApiClient.sendPower(client, bp.name, false)));
            rx += stopW + gap;
            addDrawableChild(new ModernButton(rx, rowY, rstW, bh, "↻",
                    UiTheme.Tone.INFO, false, b -> BotApiClient.sendRestart(client, bp.name)));
            rx += rstW + gap;
            addDrawableChild(new ModernButton(rx, rowY, editW, bh, "⚙",
                    UiTheme.Tone.WARN, false, b -> {
                editingBotId = bp.id;
                editDraftType = bp.type;
                editDraftRandom = bp.randomUsername;
                editNameDraft = bp.name == null ? "" : bp.name;
                editInstDraft = bp.instance == null ? "" : bp.instance;
                editVerDraft = bp.version == null ? "" : bp.version;
                editUrlDraft = bp.apiBaseUrl == null ? "" : bp.apiBaseUrl;
                editKeyDraft = bp.apiKey == null ? "" : bp.apiKey;
                init();
            }));
        }

        // Bottom controls row (aligned to exact 6th slot height)
        int py = y + h - bh;
        addDrawableChild(new ModernButton(x, py, 28, bh, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (botPage > 0) { botPage--; init(); }
        }));
        pageBadgeText = (botPage + 1) + "/" + totalPages;
        pageBadgeX = x + 44;
        pageBadgeY = py + (bh - 8) / 2;
        addDrawableChild(new ModernButton(x + 60, py, 28, bh, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (botPage + 1 < totalPages) { botPage++; init(); }
        }));
        int bx = x + 92;
        int rem = w - 92 - gap * 2;
        int sqBtnW = Math.max(70, rem * 42 / 100);
        int onlBtnW = Math.max(58, rem * 34 / 100);
        int authBtnW = Math.max(46, rem - sqBtnW - onlBtnW);
        addDrawableChild(new ModernButton(bx, py, sqBtnW, bh,
                cfg.broadcastScopeLabel(w < 340, vi),
                UiTheme.Tone.ACCENT, cfg.broadcastToSquad, b -> {
            cfg.broadcastToSquad = !cfg.broadcastToSquad;
            ClientConfig.save();
            init();
        }).setTooltipText("Khi BẬT: chưa tích +Đ thì gửi cho TẤT CẢ Bot; có tích +Đ thì gửi cho nhóm đã tích."));
        addDrawableChild(new ModernButton(bx + sqBtnW + gap, py, onlBtnW, bh,
                vi ? "Online" : "Players", UiTheme.Tone.INFO, false, b -> {
            squadShowOnline = true;
            playerPage = 0;
            init();
        }));
        addDrawableChild(new ModernButton(x + w - authBtnW, py, authBtnW, bh, "!auth",
                UiTheme.Tone.WARN, false, b -> TouchSmpClientMod.sendAuthToBot(client, active.name)));
    }

    private void buildBotEditor(ClientConfig.BotProfile ep, int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        int rowGap = h < 142 ? 2 : 3;
        int bh = fitRowH(h, 6, rowGap, 19);
        int step = bh + rowGap;
        int kbW = 20;

        int hw = (w - gap) / 2;
        editNameBox = addStyledInput(x, y, hw - kbW - 2, bh, 32, editNameDraft, vi ? "Tên Bot" : "Bot Name");
        editNameBox.setChangedListener(s -> editNameDraft = s);
        addKbBtn(x + hw - kbW, y, kbW, bh, vi ? "TÊN BOT" : "BOT NAME", editNameBox, "HuyHoangVN", 32, v -> editNameDraft = v);
        editInstBox = addStyledInput(x + hw + gap, y, hw - kbW - 2, bh, 24, editInstDraft, "instance (render / aistudio)");
        editInstBox.setChangedListener(s -> editInstDraft = s);
        addKbBtn(x + w - kbW, y, kbW, bh, "INSTANCE", editInstBox, "render / aistudio", 24, v -> editInstDraft = v);

        int r1 = y + step;
        int tw = (w - gap * 2) / 3;
        editVerBox = addStyledInput(x, r1, tw - kbW - 2, bh, 16, editVerDraft, "ver (1.20.4 / 1.21.4)");
        editVerBox.setChangedListener(s -> editVerDraft = s);
        addKbBtn(x + tw - kbW, r1, kbW, bh, "PHIÊN BẢN MC", editVerBox, "1.20.4 / 1.21.4", 16, v -> editVerDraft = v);
        addDrawableChild(new ModernButton(x + tw + gap, r1, tw, bh,
                "render".equals(editDraftType) ? "Loại: Render" : "Loại: Thường",
                "render".equals(editDraftType) ? UiTheme.Tone.WARN : UiTheme.Tone.INFO, false, b -> {
            editDraftType = "render".equals(editDraftType) ? "standard" : "render";
            init();
        }));
        String randLbl = editDraftRandom == null
                ? (vi ? "Random: Chung" : "Rand: Inherit")
                : (editDraftRandom ? (vi ? "Random: BẬT" : "Rand: ON") : (vi ? "Random: TẮT" : "Rand: OFF"));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, r1, tw, bh, randLbl,
                UiTheme.Tone.ACCENT, Boolean.TRUE.equals(editDraftRandom), b -> {
            if (editDraftRandom == null) editDraftRandom = Boolean.TRUE;
            else if (editDraftRandom) editDraftRandom = Boolean.FALSE;
            else editDraftRandom = null;
            init();
        }));

        int r2 = r1 + step;
        editUrlBox = addStyledInput(x, r2, w - kbW - 3, bh, 180, editUrlDraft,
                vi ? "URL riêng (để trống = dùng URL chung)" : "Override URL (empty = global)");
        editUrlBox.setChangedListener(s -> editUrlDraft = s);
        addKbBtn(x + w - kbW, r2, kbW, bh, vi ? "URL RIÊNG CỦA BOT" : "BOT URL", editUrlBox, "https://...", 180, v -> editUrlDraft = v);

        int r3 = r2 + step;
        editKeyBox = addStyledInput(x, r3, w - kbW - 3, bh, 180, editKeyDraft,
                vi ? "Key riêng (để trống = key chung + @" + (ep.hasInstance() ? ep.instance : "instance") + ")" : "Override key (empty = shared)");
        editKeyBox.setChangedListener(s -> editKeyDraft = s);
        addKbBtn(x + w - kbW, r3, kbW, bh, vi ? "API KEY RIÊNG" : "BOT API KEY", editKeyBox, "MOD_API_KEY...", 180, v -> editKeyDraft = v);

        int r4 = r3 + step;
        addDrawableChild(new ModernButton(x, r4, tw, bh,
                "Key: " + cfg.resolveKeySourceLabel(ep), UiTheme.Tone.NEUTRAL, false, b -> {}));
        addDrawableChild(new ModernButton(x + tw + gap, r4, tw, bh,
                vi ? "↻ Ping & Sync" : "↻ Ping & Sync",
                UiTheme.Tone.INFO, false, b -> {
            BotApiClient.sendPing(client, ep, true);
            BotApiClient.sendHandshake(client, ep, true);
        }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, r4, tw, bh,
                vi ? "↻ Restart Bot" : "↻ Restart Bot",
                UiTheme.Tone.WARN, false, b -> BotApiClient.sendRestart(client, ep.name)));

        int r5 = y + h - bh;
        int qw = (w - gap * 2) / 3;
        addDrawableChild(new ModernButton(x, r5, qw, bh, vi ? "✔ Lưu & Chọn" : "✔ Save", UiTheme.Tone.SUCCESS, true, b -> {
            String n = editNameDraft.trim();
            if (n.isEmpty()) return;
            ClientConfig.BotProfile saved = cfg.addOrUpdateBot(
                    ep.id, n,
                    editInstDraft.trim(),
                    editUrlDraft.trim(),
                    editDraftType,
                    editVerDraft.trim(),
                    editDraftRandom,
                    editKeyDraft.trim()
            );
            editingBotId = null;
            if (saved != null) {
                BotState.get(saved.name).instanceMismatch = false;
                BotApiClient.fetchState(client, saved.name, false);
                BotApiClient.restartLiveStream(client);
            }
            init();
        }));
        addDrawableChild(new ModernButton(x + qw + gap, r5, qw, bh, vi ? "← Quay lại" : "← Back",
                UiTheme.Tone.NEUTRAL, false, b -> {
            editingBotId = null;
            init();
        }));
        addDrawableChild(new ModernButton(x + (qw + gap) * 2, r5, qw, bh, vi ? "✖ Xoá Bot" : "✖ Delete",
                UiTheme.Tone.DANGER, false, b -> {
            cfg.removeBot(ep.id);
            editingBotId = null;
            init();
        }));
    }

    private void buildOnlinePlayersView(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        int rowGap = h < 142 ? 2 : 3;
        int bh = fitRowH(h, 6, rowGap, 19);
        int step = bh + rowGap;

        List<String> players = TouchSmpClientMod.getOnlinePlayerNames(client);
        String curB2 = cfg.getSecondaryBotName();
        int perPage = 5;
        int totalPages = Math.max(1, (players.size() + perPage - 1) / perPage);
        if (playerPage >= totalPages) playerPage = totalPages - 1;
        int start = playerPage * perPage;
        int end = Math.min(players.size(), start + perPage);

        for (int i = start; i < end; i++) {
            String pName = players.get(i);
            boolean isKnown = cfg.isKnownBotName(pName);
            boolean isB1 = cfg.primaryBot != null && cfg.primaryBot.equalsIgnoreCase(pName);
            boolean isB2 = !curB2.isEmpty() && curB2.equalsIgnoreCase(pName);
            int rowY = y + (i - start) * step;
            int b1W = 22;
            int b2W = 22;
            int addW = 36;
            int denW = 36;
            int atkW = 38;
            int mainW = Math.max(66, w - (b1W + b2W + addW + denW + atkW + gap * 5));
            int rx = x;
            addDrawableChild(new ModernButton(rx, rowY, mainW, bh, (isKnown ? "★ " : "") + pName,
                    isKnown ? UiTheme.Tone.SUCCESS : UiTheme.Tone.NEUTRAL, isKnown,
                    b -> sendBot(cfg.cmd("den") + " " + pName)));
            rx += mainW + gap;
            addDrawableChild(new ModernButton(rx, rowY, b1W, bh, "B1",
                    UiTheme.Tone.SUCCESS, isB1, b -> {
                cfg.setPrimaryDuelBot(pName);
                init();
            }));
            rx += b1W + gap;
            addDrawableChild(new ModernButton(rx, rowY, b2W, bh, "B2",
                    UiTheme.Tone.WARN, isB2, b -> {
                cfg.setSecondaryDuelBot(pName);
                init();
            }));
            rx += b2W + gap;
            addDrawableChild(new ModernButton(rx, rowY, addW, bh, "+Bot",
                    UiTheme.Tone.ACCENT, isKnown, b -> {
                ClientConfig.BotProfile added = cfg.selectBot(pName);
                BotApiClient.fetchState(client, added.name, false);
                BotApiClient.restartLiveStream(client);
                squadShowOnline = false;
                init();
            }));
            rx += addW + gap;
            addDrawableChild(new ModernButton(rx, rowY, denW, bh, "!den",
                    UiTheme.Tone.PRIMARY, false, b -> sendBot(cfg.cmd("den") + " " + pName)));
            rx += denW + gap;
            addDrawableChild(new ModernButton(rx, rowY, atkW, bh, "!danh",
                    UiTheme.Tone.DANGER, false, b -> sendBot(cfg.cmd("danh") + " " + pName)));
        }

        int py = y + h - bh;
        addDrawableChild(new ModernButton(x, py, 24, bh, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage > 0) { playerPage--; init(); }
        }));
        pageBadgeText = (playerPage + 1) + "/" + totalPages;
        pageBadgeX = x + 38;
        pageBadgeY = py + (bh - 8) / 2;
        addDrawableChild(new ModernButton(x + 52, py, 24, bh, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage + 1 < totalPages) { playerPage++; init(); }
        }));
        int bx = x + 80;
        int rem = w - 80 - gap * 2;
        int pBtnW = Math.max(46, rem * 31 / 100);
        int scBtnW = Math.max(48, rem * 34 / 100);
        int bkBtnW = Math.max(48, rem - pBtnW - scBtnW);
        addDrawableChild(new ModernButton(bx, py, pBtnW, bh, w < 340 ? "DS" : "!players", UiTheme.Tone.INFO, false,
                b -> sendBot(cfg.cmd("players"))).setTooltipText("Hỏi Bot danh sách người chơi online (!players)"));
        addDrawableChild(new ModernButton(bx + pBtnW + gap, py, scBtnW, bh, vi ? "Quét" : "Scan", UiTheme.Tone.WARN, false,
                b -> TouchSmpClientMod.scanOnlinePlayersForBot(client)).setTooltipText("Gửi !auth tới người chơi online để tìm Bot"));
        addDrawableChild(new ModernButton(x + w - bkBtnW, py, bkBtnW, bh, vi ? "← DS Bot" : "← Bots", UiTheme.Tone.SUCCESS, true, b -> {
            squadShowOnline = false;
            init();
        }));
    }

    private void buildBotSettings(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        if (!settingsDraftsLoaded) {
            apiUrlDraft = cfg.apiBaseUrl == null ? "" : cfg.apiBaseUrl;
            apiKeyDraft = cfg.apiKey == null ? "" : cfg.apiKey;
            authModNameDraft = cfg.authModName == null ? "" : cfg.authModName;
            settingsDraftsLoaded = true;
        }
        int gap = 3;
        int rowGap = h < 142 ? 2 : 3;
        int bh = fitRowH(h, 6, rowGap, 19);
        int step = bh + rowGap;
        int kbW = 20;
        int tw = (w - gap * 2) / 3;

        if (settingsPage == 2) {
            // Page 3: PC / Phone Layout Mode, HUD Opacity & Player Mini-HUD (no F3 needed!)
            int r0 = y;
            addDrawableChild(new ModernButton(x, r0, (w - gap) / 2, bh,
                    cfg.touchLargeMode ? (vi ? "Bố cục: Chạm lớn (PE)" : "Layout: Touch Large")
                                       : (vi ? "Bố cục: Gọn (PC)" : "Layout: Compact PC"),
                    UiTheme.Tone.PRIMARY, cfg.touchLargeMode, b -> {
                cfg.touchLargeMode = !cfg.touchLargeMode;
                ClientConfig.save();
                init();
            }).setTooltipText("Tăng chiều cao nút & ít cột hơn khi chơi trên PojavLauncher"));
            int opPct = Math.round(cfg.hudOpacity * 100f);
            addDrawableChild(new ModernButton(x + (w - gap) / 2 + gap, r0, (w - gap) / 2, bh,
                    (vi ? "Độ mờ HUD: " : "HUD Opacity: ") + opPct + "%",
                    UiTheme.Tone.INFO, false, b -> {
                if (cfg.hudOpacity < 0.70f) cfg.hudOpacity = 0.80f;
                else if (cfg.hudOpacity < 0.90f) cfg.hudOpacity = 0.95f;
                else cfg.hudOpacity = 0.60f;
                ClientConfig.save();
                init();
            }));

            int r1 = r0 + step;
            addDrawableChild(new ModernButton(x, r1, tw, bh,
                    (cfg.showPlayerMiniHud ? "✔ " : "✖ ") + "Mini-HUD",
                    UiTheme.Tone.SUCCESS, cfg.showPlayerMiniHud, b -> {
                cfg.showPlayerMiniHud = !cfg.showPlayerMiniHud;
                ClientConfig.save();
                init();
            }).setTooltipText("HUD cá nhân (không cần bấm F3)"));
            addDrawableChild(new ModernButton(x + tw + gap, r1, tw, bh,
                    (cfg.miniHudCoords ? "✔ " : "✖ ") + (vi ? "Tọa độ + Hướng" : "Coords + Dir"),
                    UiTheme.Tone.INFO, cfg.miniHudCoords, b -> {
                cfg.miniHudCoords = !cfg.miniHudCoords;
                ClientConfig.save();
                init();
            }));
            addDrawableChild(new ModernButton(x + (tw + gap) * 2, r1, tw, bh,
                    (cfg.miniHudPerf ? "✔ " : "✖ ") + "FPS / Ping",
                    UiTheme.Tone.INFO, cfg.miniHudPerf, b -> {
                cfg.miniHudPerf = !cfg.miniHudPerf;
                ClientConfig.save();
                init();
            }));

            int r2 = r1 + step;
            addDrawableChild(new ModernButton(x, r2, tw, bh,
                    (cfg.miniHudSupplies ? "✔ " : "✖ ") + (vi ? "Totem/Táo/Fw" : "Supplies"),
                    UiTheme.Tone.WARN, cfg.miniHudSupplies, b -> {
                cfg.miniHudSupplies = !cfg.miniHudSupplies;
                ClientConfig.save();
                init();
            }));
            addDrawableChild(new ModernButton(x + tw + gap, r2, tw, bh,
                    (cfg.miniHudDurability ? "✔ " : "✖ ") + (vi ? "Cảnh báo bền" : "Durability"),
                    UiTheme.Tone.DANGER, cfg.miniHudDurability, b -> {
                cfg.miniHudDurability = !cfg.miniHudDurability;
                ClientConfig.save();
                init();
            }));
            addDrawableChild(new ModernButton(x + (tw + gap) * 2, r2, tw, bh,
                    (cfg.showQuickOpenButtons ? "✔ " : "✖ ") + (vi ? "Nút Túi/Pause" : "Inv/Pause Btn"),
                    UiTheme.Tone.ACCENT, cfg.showQuickOpenButtons, b -> {
                cfg.showQuickOpenButtons = !cfg.showQuickOpenButtons;
                ClientConfig.save();
                init();
            }));

            int r3 = r2 + step;
            addDrawableChild(new ModernButton(x, r3, (w - gap) / 2, bh,
                    vi ? "Đổi Theme: " + UiTheme.getThemeName() : "Theme: " + UiTheme.getThemeName(),
                    UiTheme.Tone.ACCENT, false, b -> {
                UiTheme.cycleTheme();
                init();
            }).setTooltipText("Đồng bộ màu cả Menu lẫn Bot HUD & Mini-HUD"));
            addDrawableChild(new ModernButton(x + (w - gap) / 2 + gap, r3, (w - gap) / 2, bh,
                    vi ? "↻ Reset Lịch Sử Lệnh" : "↻ Clear Recent Cmds",
                    UiTheme.Tone.NEUTRAL, false, b -> {
                cfg.recentServerCmds.clear();
                ClientConfig.save();
                init();
            }));

            int r5 = y + h - bh;
            addDrawableChild(new ModernButton(x, r5, (w - gap) / 2, bh,
                    vi ? "◀ Trang 1: API & HUD" : "◀ Page 1: API & HUD",
                    UiTheme.Tone.PRIMARY, false, b -> { settingsPage = 0; init(); }));
            addDrawableChild(new ModernButton(x + (w - gap) / 2 + gap, r5, (w - gap) / 2, bh,
                    vi ? "◀ Trang 2: Tự động & Chat" : "◀ Page 2: Auto & Chat",
                    UiTheme.Tone.INFO, false, b -> { settingsPage = 1; init(); }));
            return;
        }

        if (settingsPage == 1) {
            // Page 2: Automation, Auth Name, HUD extras & Integration toggles
            authModNameBox = addStyledInput(x, y, w - kbW - 56 - gap * 2, bh, 32, authModNameDraft, "TouchSMP");
            authModNameBox.setChangedListener(s -> authModNameDraft = s);
            addKbBtn(x + w - kbW - 56 - gap, y, kbW, bh, "AUTH MOD NAME", authModNameBox, "TouchSMP", 32, v -> authModNameDraft = v);
            addDrawableChild(new ModernButton(x + w - 56, y, 56, bh, vi ? "Lưu Tên" : "Save Name",
                    UiTheme.Tone.SUCCESS, false, b -> {
                String val = authModNameDraft.trim();
                if (!val.isEmpty()) {
                    cfg.authModName = val;
                    ClientConfig.save();
                }
            }));

            int r1 = y + step;
            addDrawableChild(new ModernButton(x, r1, tw, bh,
                    (cfg.showSecondaryHud ? "✔ " : "✖ ") + (vi ? "HUD Bot 2" : "HUD B2"),
                    UiTheme.Tone.ACCENT, cfg.showSecondaryHud, b -> {
                cfg.showSecondaryHud = !cfg.showSecondaryHud;
                ClientConfig.save();
                init();
            }));
            addDrawableChild(new ModernButton(x + tw + gap, r1, tw, bh,
                    (cfg.autoAuthOnJoin ? "✔ " : "✖ ") + (vi ? "Auto !auth" : "Auto Auth"),
                    UiTheme.Tone.SUCCESS, cfg.autoAuthOnJoin, b -> {
                cfg.autoAuthOnJoin = !cfg.autoAuthOnJoin;
                ClientConfig.save();
                init();
            }));
            addDrawableChild(new ModernButton(x + (tw + gap) * 2, r1, tw, bh,
                    (cfg.autoDetectBot ? "✔ " : "✖ ") + (vi ? "Auto nhận Bot" : "Auto Detect"),
                    UiTheme.Tone.INFO, cfg.autoDetectBot, b -> {
                cfg.autoDetectBot = !cfg.autoDetectBot;
                ClientConfig.save();
                init();
            }));

            int r2 = r1 + step;
            addDrawableChild(new ModernButton(x, r2, tw, bh,
                    (cfg.compactBotReplies ? "✔ " : "✖ ") + (vi ? "Rút gọn Chat" : "Compact Chat"),
                    UiTheme.Tone.WARN, cfg.compactBotReplies, b -> {
                cfg.compactBotReplies = !cfg.compactBotReplies;
                ClientConfig.save();
                init();
            }));
            addDrawableChild(new ModernButton(x + tw + gap, r2, tw, bh,
                    (cfg.serverPluginIntegration ? "✔ " : "✖ ") + (vi ? "Gắn Plugin SV" : "SV Bridge"),
                    UiTheme.Tone.PRIMARY, cfg.serverPluginIntegration, b -> {
                cfg.serverPluginIntegration = !cfg.serverPluginIntegration;
                ClientConfig.save();
                init();
            }));
            addDrawableChild(new ModernButton(x + (tw + gap) * 2, r2, tw, bh,
                    (cfg.showQuickOpenButtons ? "✔ " : "✖ ") + (vi ? "Nút Túi/Pause" : "Inv/Pause Btn"),
                    UiTheme.Tone.ACCENT, cfg.showQuickOpenButtons, b -> {
                cfg.showQuickOpenButtons = !cfg.showQuickOpenButtons;
                ClientConfig.save();
                init();
            }));

            int r3 = r2 + step;
            addDrawableChild(new ModernButton(x, r3, tw, bh, "Server UI: Lưới", UiTheme.Tone.INFO, false,
                    b -> TouchSmpClientMod.runServerCommand(client, "tsui mode grid")));
            addDrawableChild(new ModernButton(x + tw + gap, r3, tw, bh, "Server UI: Rương", UiTheme.Tone.INFO, false,
                    b -> TouchSmpClientMod.runServerCommand(client, "tsui mode chest")));
            addDrawableChild(new ModernButton(x + (tw + gap) * 2, r3, tw, bh, "Server UI: Dọc", UiTheme.Tone.INFO, false,
                    b -> TouchSmpClientMod.runServerCommand(client, "tsui mode classic")));

            int r4 = r3 + step;
            addDrawableChild(new ModernButton(x, r4, tw, bh, vi ? "↻ Sync Lệnh API" : "↻ Sync Cmds",
                    UiTheme.Tone.INFO, false, b -> BotApiClient.syncCommandsFromBackend(client, cfg.getActiveProfile(), true)));
            addDrawableChild(new ModernButton(x + tw + gap, r4, tw, bh, vi ? "↻ Restart Bot" : "↻ Restart Bot",
                    UiTheme.Tone.WARN, false, b -> TouchSmpClientMod.restartActiveTargets(client)));
            addDrawableChild(new ModernButton(x + (tw + gap) * 2, r4, tw, bh, vi ? "Mở /menu SV" : "Server /menu",
                    UiTheme.Tone.SUCCESS, false, b -> {
                TouchSmpClientMod.runServerCommand(client, "menu");
                if (client != null) client.setScreen(null);
            }));

            int r5 = y + h - bh;
            addDrawableChild(new ModernButton(x, r5, tw, bh, vi ? "◀ Trang 1" : "◀ Page 1",
                    UiTheme.Tone.PRIMARY, false, b -> { settingsPage = 0; init(); }));
            addDrawableChild(new ModernButton(x + tw + gap, r5, tw, bh, vi ? "Trang 3: PE/HUD ▸" : "Page 3: PE/HUD ▸",
                    UiTheme.Tone.ACCENT, true, b -> { settingsPage = 2; init(); }));
            addDrawableChild(new ModernButton(x + (tw + gap) * 2, r5, tw, bh, vi ? "↻ Tải lại Config" : "↻ Reload Config",
                    UiTheme.Tone.NEUTRAL, false, b -> { ClientConfig.load(); settingsDraftsLoaded = false; init(); }));
            return;
        }

        // Page 1: API URL / Key + Transport / Live / HUD Corner / Random / Auto-TPA
        apiUrlBox = addStyledInput(x, y, w - kbW - 98 - gap, bh, 180, apiUrlDraft, "https://b-tver.onrender.com");
        apiUrlBox.setChangedListener(s -> apiUrlDraft = s);
        addKbBtn(x + w - kbW - 98, y, kbW, bh, "API BASE URL", apiUrlBox, "https://b-tver.onrender.com", 180, v -> apiUrlDraft = v);
        addDrawableChild(new ModernButton(x + w - 95, y, 42, bh, vi ? "Lưu" : "Save", UiTheme.Tone.SUCCESS, false, b -> {
            cfg.apiBaseUrl = apiUrlDraft.trim();
            ClientConfig.save();
        }));
        addDrawableChild(new ModernButton(x + w - 50, y, 50, bh, "Ping", UiTheme.Tone.INFO, false,
                b -> BotApiClient.sendPing(client, cfg.getActiveProfile(), true)));

        int ky = y + step;
        apiKeyBox = addStyledInput(x, ky, w - kbW - 98 - gap, bh, 180, apiKeyDraft, "MOD_API_KEY gốc (tự nối @render/@aistudio)");
        apiKeyBox.setChangedListener(s -> apiKeyDraft = s);
        addKbBtn(x + w - kbW - 98, ky, kbW, bh, "MOD_API_KEY", apiKeyBox, "MOD_API_KEY...", 180, v -> apiKeyDraft = v);
        addDrawableChild(new ModernButton(x + w - 95, ky, 42, bh, vi ? "Lưu Key" : "Key", UiTheme.Tone.WARN, false, b -> {
            cfg.apiKey = apiKeyDraft.trim();
            ClientConfig.saveSecrets();
            BotApiClient.sendHandshake(client, cfg.getActiveProfile(), true);
        }));
        addDrawableChild(new ModernButton(x + w - 50, ky, 50, bh, "Sync", UiTheme.Tone.PRIMARY, false, b -> {
            ClientConfig.BotProfile ap = cfg.getActiveProfile();
            BotApiClient.sendHandshake(client, ap, true);
            BotApiClient.fetchState(client, ap.name, true);
        }));

        int r1 = ky + step;
        String transLbl = switch (cfg.transportMode) {
            case ClientConfig.TRANSPORT_MSG -> vi ? "Kênh: /msg" : "Channel: /msg";
            case ClientConfig.TRANSPORT_CHAT -> vi ? "Kênh: Chat" : "Channel: Chat";
            default -> vi ? "Kênh: API v2" : "Channel: API v2";
        };
        addDrawableChild(new ModernButton(x, r1, tw, bh, transLbl, UiTheme.Tone.PRIMARY, cfg.transportMode == 0, b -> {
            cfg.transportMode = (cfg.transportMode + 1) % 3;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + tw + gap, r1, tw, bh,
                "Live SSE: " + (BotApiClient.isStreamConnected() ? "LIVE" : (cfg.liveStreamEnabled ? "ON" : "OFF")),
                BotApiClient.isStreamConnected() ? UiTheme.Tone.SUCCESS : UiTheme.Tone.INFO, cfg.liveStreamEnabled, b -> {
            cfg.liveStreamEnabled = !cfg.liveStreamEnabled;
            ClientConfig.save();
            if (cfg.liveStreamEnabled) BotApiClient.restartLiveStream(client);
            else BotApiClient.stopLiveStream();
            init();
        }));
        String hudLbl = switch (cfg.hudMode) {
            case ClientConfig.HUD_COMPACT -> "HUD: Gọn";
            case ClientConfig.HUD_HIDDEN -> "HUD: Tắt";
            default -> "HUD: Đầy đủ";
        };
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, r1, tw, bh, hudLbl, UiTheme.Tone.ACCENT, cfg.hudMode != 2, b -> {
            cfg.hudMode = (cfg.hudMode + 1) % 3;
            ClientConfig.save();
            init();
        }));

        int r2 = r1 + step;
        String cornerLbl = switch (cfg.hudCorner) {
            case ClientConfig.HUD_TOP_RIGHT -> vi ? "Góc HUD: Phải trên" : "HUD: Top-Right";
            case ClientConfig.HUD_BOTTOM_LEFT -> vi ? "Góc HUD: Trái dưới" : "HUD: Bottom-Left";
            default -> vi ? "Góc HUD: Trái trên" : "HUD: Top-Left";
        };
        addDrawableChild(new ModernButton(x, r2, tw, bh, cornerLbl, UiTheme.Tone.NEUTRAL, false, b -> {
            cfg.hudCorner = (cfg.hudCorner + 1) % 3;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + tw + gap, r2, tw, bh, (cfg.autoAcceptBotTpa ? "✔ " : "✖ ") + "Tự nhận TPA",
                UiTheme.Tone.SUCCESS, cfg.autoAcceptBotTpa, b -> {
            cfg.autoAcceptBotTpa = !cfg.autoAcceptBotTpa;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, r2, tw, bh, (cfg.randomUsername ? "✔ " : "✖ ") + "Random tên",
                UiTheme.Tone.WARN, cfg.randomUsername, b -> {
            cfg.randomUsername = !cfg.randomUsername;
            ClientConfig.save();
            init();
        }));

        int r3 = r2 + step;
        addDrawableChild(new ModernButton(x, r3, tw, bh,
                (cfg.showQuickOpenButtons ? "✔ " : "✖ ") + (vi ? "Nút Túi/Pause" : "Inv/Pause Btn"),
                UiTheme.Tone.ACCENT, cfg.showQuickOpenButtons, b -> {
            cfg.showQuickOpenButtons = !cfg.showQuickOpenButtons;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + tw + gap, r3, tw, bh, vi ? "↻ Tải Config" : "↻ Reload Config",
                UiTheme.Tone.PRIMARY, false, b -> {
            ClientConfig.load();
            settingsDraftsLoaded = false;
            init();
        }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, r3, tw, bh, vi ? "Mở /menu SV" : "Server /menu",
                UiTheme.Tone.SUCCESS, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "menu");
            if (client != null) client.setScreen(null);
        }));

        int r4 = y + h - bh;
        addDrawableChild(new ModernButton(x, r4, tw, bh,
                vi ? "Trang 2: Tự động ▸" : "Page 2: Auto ▸",
                UiTheme.Tone.INFO, true, b -> { settingsPage = 1; init(); }));
        addDrawableChild(new ModernButton(x + tw + gap, r4, tw, bh,
                vi ? "Trang 3: PE/HUD ▸" : "Page 3: PE/HUD ▸",
                UiTheme.Tone.ACCENT, true, b -> { settingsPage = 2; init(); }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, r4, tw, bh,
                vi ? "↻ Restart Bot" : "↻ Restart Bot",
                UiTheme.Tone.WARN, false, b -> TouchSmpClientMod.restartActiveTargets(client)));
    }

    private void buildServerTab(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        boolean large = cfg.touchLargeMode;
        int topH = large ? 20 : 17;
        int tw = (w - gap * 2) / 3;
        addDrawableChild(new ModernButton(x, y, tw, topH,
                vi ? "★ Lệnh của tôi" : "★ My Shortcuts",
                UiTheme.Tone.PRIMARY, !serverShowTemplates, b -> { serverShowTemplates = false; gridPage = 0; init(); }));
        addDrawableChild(new ModernButton(x + tw + gap, y, tw, topH,
                vi ? "+ Mẫu thêm" : "+ Templates",
                UiTheme.Tone.INFO, serverShowTemplates, b -> { serverShowTemplates = true; gridPage = 0; init(); }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, y, tw, topH,
                vi ? "+ Tạo Lệnh/Macro" : "+ Add Macro",
                UiTheme.Tone.SUCCESS, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, vi ? "LỆNH HOẶC MACRO (;)" : "CMD OR MACRO (;)",
                        "", "vd: feed; heal  hoặc  homes", 120, v -> {},
                        v -> {
                            String raw = v.trim();
                            if (raw.isEmpty()) return;
                            String label = raw.length() > 14 ? raw.substring(0, 13) + "…" : raw;
                            cfg.addOrUpdateShortcut(label.startsWith("/") ? label : ("/" + label), raw);
                            TouchSmpClientMod.runServerCommand(client, raw);
                        }, vi ? "Lưu & Chạy" : "Save & Run"));
            }
        }).setTooltipText("Nhấn ';' để nối nhiều lệnh (macro), vd: feed; heal"));

        int gy = y + topH + 4;
        boolean hasRecent = !serverShowTemplates && cfg.recentServerCmds != null && !cfg.recentServerCmds.isEmpty();
        int recentH = hasRecent ? 18 : 0;
        int gridAvailH = h - (topH + 4) - recentH - 22;

        int cols = (large || w < 330) ? 2 : 3;
        int rows = large ? 4 : 4;
        int perPage = cols * rows;
        int bw = (w - gap * (cols - 1)) / cols;
        int bh = fitRowH(gridAvailH, rows, 3, large ? 25 : 22);
        int step = bh + 3;

        int totalItems = serverShowTemplates ? ServerShortcuts.OPTIONAL_TEMPLATES.length : cfg.customShortcuts.size();
        int totalPages = Math.max(1, (totalItems + perPage - 1) / perPage);
        if (gridPage >= totalPages) gridPage = totalPages - 1;
        int start = gridPage * perPage;
        int end = Math.min(totalItems, start + perPage);

        for (int i = start; i < end; i++) {
            int idx = i - start;
            int bx = x + (idx % cols) * (bw + gap);
            int by = gy + (idx / cols) * step;
            if (serverShowTemplates) {
                String[] tpl = ServerShortcuts.OPTIONAL_TEMPLATES[i];
                String lbl = tpl[0];
                String cmd = tpl[1];
                addDrawableChild(new ModernButton(bx, by, bw, bh, "+ " + lbl, UiTheme.Tone.INFO, false, b -> {
                    cfg.addOrUpdateShortcut(lbl, cmd);
                    if (client != null && client.player != null) {
                        client.player.sendMessage(Text.literal("§a[Server] Đã ghim §f" + lbl + " §avào Lệnh của tôi!"), false);
                    }
                    serverShowTemplates = false;
                    gridPage = 0;
                    init();
                }).setTooltipText("Bấm để ghim /" + cmd + " vào Lệnh của tôi"));
            } else {
                ClientConfig.CustomShortcut sc = cfg.customShortcuts.get(i);
                int delW = 16;
                UiTheme.Tone tone = sc.isMacro() ? UiTheme.Tone.ACCENT
                        : (sc.command.startsWith("tsui") ? UiTheme.Tone.INFO
                        : (sc.command.equals("bot") ? UiTheme.Tone.WARN : UiTheme.Tone.PRIMARY));
                addDrawableChild(new ModernButton(bx, by, bw - delW - 2, bh, sc.label, tone, false, b -> {
                    TouchSmpClientMod.runServerCommand(client, sc.command);
                    if (client != null) client.setScreen(null);
                }).setTooltipText((sc.isMacro() ? "Macro: " : "/") + sc.command));
                addDrawableChild(new ModernButton(bx + bw - delW, by, delW, bh, "×", UiTheme.Tone.DANGER, false, b -> {
                    cfg.removeShortcut(sc.label);
                    init();
                }).setTooltipText("Xoá nút " + sc.label));
            }
        }

        if (hasRecent) {
            int ry = y + h - 41;
            int maxRec = Math.min(cfg.recentServerCmds.size(), w < 340 ? 3 : 4);
            int rw = (w - gap * (maxRec - 1)) / maxRec;
            for (int i = 0; i < maxRec; i++) {
                String rc = cfg.recentServerCmds.get(i);
                addDrawableChild(new ModernButton(x + i * (rw + gap), ry, rw, 16, "↺ /" + rc,
                        UiTheme.Tone.NEUTRAL, false, b -> {
                    TouchSmpClientMod.runServerCommand(client, rc);
                    if (client != null) client.setScreen(null);
                }).setTooltipText("Chạy lại lệnh gần đây: /" + rc));
            }
        }

        int fy = y + h - 20;
        addDrawableChild(new ModernButton(x, fy, 24, 18, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (gridPage > 0) { gridPage--; init(); }
        }));
        pageBadgeText = (gridPage + 1) + "/" + totalPages;
        pageBadgeX = x + 38;
        pageBadgeY = fy + 5;
        addDrawableChild(new ModernButton(x + 52, fy, 24, 18, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (gridPage + 1 < totalPages) { gridPage++; init(); }
        }));
        int inpX = x + 80;
        int inpW = Math.max(60, w - 80 - 70);
        customServerCmdBox = addStyledInput(inpX, fy, inpW, 18, 160, customServerDraft,
                vi ? "Lệnh / macro (a; b)..." : "Cmd / macro...");
        customServerCmdBox.setChangedListener(s -> customServerDraft = s);
        addDrawableChild(new ModernButton(x + w - 67, fy, 19, 18, "⌨", UiTheme.Tone.WARN, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, vi ? "LỆNH SERVER" : "SERVER COMMAND",
                        customServerDraft, "homes, spawn, rtp...", 160,
                        v -> customServerDraft = v,
                        v -> TouchSmpClientMod.runServerCommand(client, v.trim()), vi ? "▶ Chạy" : "▶ Run"));
            }
        }));
        addDrawableChild(new ModernButton(x + w - 45, fy, 45, 18, vi ? "Chạy" : "Run", UiTheme.Tone.SUCCESS, true, b -> {
            String t = customServerDraft.trim();
            if (!t.isEmpty()) {
                TouchSmpClientMod.runServerCommand(client, t);
                if (client != null) client.setScreen(null);
            }
        }));
    }

    private void buildTpAndWaypointsTab(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        boolean large = cfg.touchLargeMode;
        int subH = large ? 20 : 17;
        int hw = (w - gap) / 2;
        addDrawableChild(new ModernButton(x, y, hw, subH,
                vi ? "Online & Bạn bè" : "Online & Friends",
                UiTheme.Tone.INFO, tpSubTab == 0, b -> { tpSubTab = 0; playerPage = 0; init(); })
                .setIcon(new ItemStack(Items.ENDER_PEARL)));
        addDrawableChild(new ModernButton(x + hw + gap, y, hw, subH,
                vi ? "Mốc & Điểm chết" : "Waypoints & Death",
                UiTheme.Tone.WARN, tpSubTab == 1, b -> { tpSubTab = 1; waypointPage = 0; init(); })
                .setIcon(new ItemStack(Items.COMPASS)));

        int cy = y + subH + 4;
        int ch = h - subH - 4;
        if (tpSubTab == 1) {
            buildWaypointsView(x, cy, w, ch, cfg, vi);
        } else {
            buildTpOnlineView(x, cy, w, ch, cfg, vi);
        }
    }

    private void buildTpOnlineView(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        int rowGap = h < 130 ? 2 : 3;
        int bh = fitRowH(h, 6, rowGap, cfg.touchLargeMode ? 22 : 19);
        int step = bh + rowGap;

        int sy = y;
        searchBox = addStyledInput(x, sy, w - 69, bh, 48, searchDraft, vi ? "Tìm người chơi..." : "Search players...");
        searchBox.setChangedListener(s -> { searchDraft = s; playerPage = 0; });
        addKbBtn(x + w - 66, sy, 20, bh, vi ? "TÌM NGƯỜI CHƠI" : "SEARCH PLAYER", searchBox, "Muitenvn...", 48,
                v -> { searchDraft = v; playerPage = 0; });
        addDrawableChild(new ModernButton(x + w - 43, sy, 43, bh, vi ? "Lọc" : "Find", UiTheme.Tone.INFO, false, b -> init()));

        List<String> players = new ArrayList<>();
        String q = searchDraft.trim().toLowerCase(Locale.ROOT);
        for (String p : TouchSmpClientMod.getOnlinePlayerNames(client)) {
            if (q.isEmpty() || p.toLowerCase(Locale.ROOT).contains(q)) players.add(p);
        }
        // Sort pinned friends to the very top
        players.sort((a, b) -> {
            boolean pa = cfg.isPinnedFriend(a);
            boolean pb = cfg.isPinnedFriend(b);
            if (pa != pb) return pa ? -1 : 1;
            return a.compareToIgnoreCase(b);
        });

        int perPage = 4;
        int totalPages = Math.max(1, (players.size() + perPage - 1) / perPage);
        if (playerPage >= totalPages) playerPage = totalPages - 1;
        int start = playerPage * perPage;
        int end = Math.min(players.size(), start + perPage);

        int ry = sy + step;
        for (int i = start; i < end; i++) {
            String pName = players.get(i);
            boolean pinned = cfg.isPinnedFriend(pName);
            int rowY = ry + (i - start) * step;
            int pinW = 18;
            int tpaW = w < 330 ? 34 : 42;
            int msgW = w < 330 ? 32 : 38;
            int payW = w < 330 ? 30 : 34;
            int tpW = w < 330 ? 28 : 34;
            int mainW = Math.max(60, w - (pinW + tpaW + msgW + payW + tpW + gap * 5));
            int rx = x;
            addDrawableChild(new ModernButton(rx, rowY, pinW, bh, pinned ? "★" : "☆",
                    pinned ? UiTheme.Tone.WARN : UiTheme.Tone.NEUTRAL, pinned, b -> {
                cfg.togglePinnedFriend(pName);
                init();
            }).setTooltipText(pinned ? "Bỏ ghim bạn bè" : "Ghim lên đầu danh sách"));
            rx += pinW + gap;
            addDrawableChild(new ModernButton(rx, rowY, mainW, bh, pName,
                    pinned ? UiTheme.Tone.SUCCESS : UiTheme.Tone.NEUTRAL, pinned, b -> {
                TouchSmpClientMod.runServerCommand(client, "tpa " + pName);
                if (client != null) client.setScreen(null);
            }).setTooltipText("Bấm gửi /tpa " + pName));
            rx += mainW + gap;
            addDrawableChild(new ModernButton(rx, rowY, tpaW, bh, "TPA", UiTheme.Tone.PRIMARY, false, b -> {
                TouchSmpClientMod.runServerCommand(client, "tpa " + pName);
                if (client != null) client.setScreen(null);
            }));
            rx += tpaW + gap;
            addDrawableChild(new ModernButton(rx, rowY, msgW, bh, "/msg", UiTheme.Tone.INFO, false, b -> {
                if (client != null) {
                    client.setScreen(new TouchKeyboardScreen(this, "NHẮN " + pName, "", "Nội dung...", 120,
                            v -> {}, v -> TouchSmpClientMod.runServerCommand(client, "msg " + pName + " " + v.trim()), "Gửi"));
                }
            }));
            rx += msgW + gap;
            addDrawableChild(new ModernButton(rx, rowY, payW, bh, "Pay", UiTheme.Tone.ACCENT, false, b -> {
                if (client != null) {
                    client.setScreen(new TouchKeyboardScreen(this, "PAY " + pName, "", "1000", 24,
                            v -> {}, v -> TouchSmpClientMod.runServerCommand(client, "pay " + pName + " " + v.trim()), "Gửi"));
                }
            }));
            rx += payW + gap;
            addDrawableChild(new ModernButton(rx, rowY, tpW, bh, "/tp", UiTheme.Tone.SUCCESS, false, b -> {
                TouchSmpClientMod.runServerCommand(client, "tp " + pName);
                if (client != null) client.setScreen(null);
            }));
        }

        // Responsive bottom row (fits cleanly at sw=320 / w=290!)
        int py = y + h - bh;
        addDrawableChild(new ModernButton(x, py, 24, bh, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage > 0) { playerPage--; init(); }
        }));
        pageBadgeText = (playerPage + 1) + "/" + totalPages;
        pageBadgeX = x + 38;
        pageBadgeY = py + (bh - 8) / 2;
        addDrawableChild(new ModernButton(x + 52, py, 24, bh, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage + 1 < totalPages) { playerPage++; init(); }
        }));
        int bx = x + 80;
        int rem = w - 80 - gap * 2;
        int qW = rem / 3;
        addDrawableChild(new ModernButton(bx, py, qW, bh, "/homes", UiTheme.Tone.PRIMARY, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "homes");
            if (client != null) client.setScreen(null);
        }));
        addDrawableChild(new ModernButton(bx + qW + gap, py, qW, bh, "/spawn", UiTheme.Tone.INFO, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "spawn");
            if (client != null) client.setScreen(null);
        }));
        addDrawableChild(new ModernButton(bx + (qW + gap) * 2, py, w - 80 - (qW + gap) * 2, bh, "/rtp", UiTheme.Tone.SUCCESS, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "rtp");
            if (client != null) client.setScreen(null);
        }));
    }

    private void buildWaypointsView(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        int rowGap = h < 130 ? 2 : 3;
        int bh = fitRowH(h, 6, rowGap, cfg.touchLargeMode ? 22 : 19);
        int step = bh + rowGap;

        int hw = (w - gap) / 2;
        addDrawableChild(new ModernButton(x, y, hw, bh, vi ? "+ Lưu chỗ đang đứng" : "+ Save Here",
                UiTheme.Tone.SUCCESS, true, b -> {
            if (client == null || client.player == null || client.world == null) return;
            String dim = client.world.getRegistryKey().getValue().getPath().toLowerCase(Locale.ROOT);
            double px = Math.floor(client.player.getX());
            double py = Math.floor(client.player.getY());
            double pz = Math.floor(client.player.getZ());
            client.setScreen(new TouchKeyboardScreen(this, vi ? "TÊN MỐC TỌA ĐỘ" : "WAYPOINT NAME",
                    "", "Nhà, Farm, Portal...", 28, v -> {},
                    v -> cfg.addOrUpdateWaypoint(v.trim(), dim, px, py, pz), vi ? "✔ Lưu" : "✔ Save"));
        }));
        addDrawableChild(new ModernButton(x + hw + gap, y, hw, bh, vi ? "↺ Quay lại chỗ chết (/back)" : "↺ /back",
                UiTheme.Tone.WARN, cfg.hasRecentDeathPoint(), b -> {
            TouchSmpClientMod.runServerCommand(client, "back");
            if (client != null) client.setScreen(null);
        }));

        List<ClientConfig.Waypoint> list = new ArrayList<>();
        if (cfg.lastDeathPoint != null) list.add(cfg.lastDeathPoint);
        if (cfg.waypoints != null) list.addAll(cfg.waypoints);

        int perPage = 4;
        int totalPages = Math.max(1, (list.size() + perPage - 1) / perPage);
        if (waypointPage >= totalPages) waypointPage = totalPages - 1;
        int start = waypointPage * perPage;
        int end = Math.min(list.size(), start + perPage);

        int ry = y + step;
        for (int i = start; i < end; i++) {
            ClientConfig.Waypoint wp = list.get(i);
            boolean isDeath = (wp == cfg.lastDeathPoint);
            int rowY = ry + (i - start) * step;
            String distInfo = formatWaypointDistance(wp);
            String label = (isDeath ? "☠ " : "◆ ") + wp.name + " (" + wp.shortDim()
                    + (distInfo.isEmpty() ? "" : (" " + distInfo)) + ")";

            int gotoW = w < 330 ? 38 : 46;
            int shareW = w < 330 ? 34 : 38;
            int delW = 18;
            int mainW = Math.max(70, w - (gotoW + shareW + delW + gap * 3));

            int rx = x;
            addDrawableChild(new ModernButton(rx, rowY, mainW, bh, label,
                    isDeath ? UiTheme.Tone.DANGER : UiTheme.Tone.INFO, isDeath, b -> {
                if (client != null && client.player != null) {
                    client.player.sendMessage(Text.literal(String.format(Locale.ROOT,
                            "§b[Mốc] §f%s: §e%.0f %.0f %.0f §7(%s %s)",
                            wp.name, wp.x, wp.y, wp.z, wp.shortDim(), distInfo)), false);
                }
            }).setTooltipText(String.format(Locale.ROOT, "%s • %.0f %.0f %.0f (%s)", wp.name, wp.x, wp.y, wp.z, wp.shortDim())));
            rx += mainW + gap;
            addDrawableChild(new ModernButton(rx, rowY, gotoW, bh, "Bot Đi", UiTheme.Tone.PRIMARY, false, b ->
                    sendBot(String.format(Locale.ROOT, "%s %.0f %.0f %.0f", cfg.cmd("goto"), wp.x, wp.y, wp.z)))
                    .setTooltipText("Gửi lệnh !goto cho Bot đi tới mốc này"));
            rx += gotoW + gap;
            addDrawableChild(new ModernButton(rx, rowY, shareW, bh, "Chat", UiTheme.Tone.SUCCESS, false, b -> {
                if (client != null && client.player != null) {
                    client.player.networkHandler.sendChatMessage(String.format(Locale.ROOT,
                            "[Mốc %s] %.0f %.0f %.0f (%s)", wp.name, wp.x, wp.y, wp.z, wp.shortDim()));
                    client.setScreen(null);
                }
            }).setTooltipText("Chia sẻ tọa độ mốc ra chat"));
            rx += shareW + gap;
            addDrawableChild(new ModernButton(rx, rowY, delW, bh, "×", UiTheme.Tone.DANGER, false, b -> {
                if (isDeath) {
                    cfg.lastDeathPoint = null;
                    ClientConfig.save();
                } else {
                    cfg.removeWaypoint(wp.name);
                }
                init();
            }));
        }

        int py = y + h - bh;
        addDrawableChild(new ModernButton(x, py, 24, bh, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (waypointPage > 0) { waypointPage--; init(); }
        }));
        pageBadgeText = (waypointPage + 1) + "/" + totalPages;
        pageBadgeX = x + 38;
        pageBadgeY = py + (bh - 8) / 2;
        addDrawableChild(new ModernButton(x + 52, py, 24, bh, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (waypointPage + 1 < totalPages) { waypointPage++; init(); }
        }));
        if (client != null && client.player != null) {
            String cur = String.format(Locale.ROOT, "%.0f %.0f %.0f [%s]",
                    client.player.getX(), client.player.getY(), client.player.getZ(),
                    PlayerMiniHudRenderer.compassShort(client.player.getYaw()));
            addDrawableChild(new ModernButton(x + 82, py, w - 82, bh, "📍 " + cur, UiTheme.Tone.NEUTRAL, false, b -> {
                client.keyboard.setClipboard(String.format(Locale.ROOT, "%.0f %.0f %.0f",
                        client.player.getX(), client.player.getY(), client.player.getZ()));
                client.player.sendMessage(Text.literal("§a[Tọa độ] Đã chép vào clipboard: §f" + cur), false);
            }).setTooltipText("Bấm để copy tọa độ đang đứng"));
        }
    }

    private String formatWaypointDistance(ClientConfig.Waypoint wp) {
        if (client == null || client.player == null || client.world == null || wp == null) return "";
        String pDim = client.world.getRegistryKey().getValue().getPath().toLowerCase(Locale.ROOT);
        boolean sameDim = (pDim.contains("nether") && wp.dimension.contains("nether"))
                || (pDim.contains("end") && wp.dimension.contains("end"))
                || (pDim.contains("overworld") && wp.dimension.contains("overworld"));
        if (!sameDim) return "";
        double dx = wp.x - client.player.getX();
        double dz = wp.z - client.player.getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        return dist + "m " + PlayerMiniHudRenderer.compassVi(dx, dz);
    }

    private void sendBot(String cmd) {
        TouchSmpClientMod.sendBotCommand(client, cmd, true);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Clicking anywhere inside a styled input well focuses its TextFieldWidget
        for (InputWell iw : inputWells) {
            if (mouseX >= iw.x && mouseX <= iw.x + iw.w && mouseY >= iw.y && mouseY <= iw.y + iw.h) {
                setFocused(iw.field);
                iw.field.setFocused(true);
                iw.field.mouseClicked(mouseX, mouseY, button);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Clean scrim (never calls super.renderBackground() to prevent 1.21.4 double-blur crash)
        ctx.fill(0, 0, this.width, this.height, UiTheme.scrimBg());

        // Soft outer panel drop shadow
        ctx.fill(panelX - 2, panelY + 2, panelX + panelW + 2, panelY + panelH + 3, 0x55000000);

        // Main panel body with subtle rounded corners
        int br = UiTheme.borderColor();
        ctx.fill(panelX + 1, panelY, panelX + panelW - 1, panelY + panelH, UiTheme.panelBg());
        ctx.fill(panelX, panelY + 1, panelX + 1, panelY + panelH - 1, UiTheme.panelBg());
        ctx.fill(panelX + panelW - 1, panelY + 1, panelX + panelW, panelY + panelH - 1, UiTheme.panelBg());

        // Header bar
        ctx.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 25, UiTheme.headerBg());
        ctx.fill(panelX + 2, panelY, panelX + panelW - 2, panelY + 1, UiTheme.primaryAccent());
        ctx.fill(panelX + 1, panelY + 25, panelX + panelW - 1, panelY + 26, UiTheme.dividerColor());

        // Footer subtle separator
        ctx.fill(panelX + 6, panelY + panelH - 24, panelX + panelW - 6, panelY + panelH - 23, UiTheme.withAlpha(br, 0x66));

        // Panel crisp border
        ctx.fill(panelX + 1, panelY + panelH - 1, panelX + panelW - 1, panelY + panelH, br);
        ctx.fill(panelX, panelY + 1, panelX + 1, panelY + panelH - 1, br);
        ctx.fill(panelX + panelW - 1, panelY + 1, panelX + panelW, panelY + panelH - 1, br);

        // Render Obsidian Glass input wells behind text fields
        for (InputWell iw : inputWells) {
            boolean foc = iw.field.isFocused();
            int ib = foc ? UiTheme.primaryAccent() : br;
            ctx.fill(iw.x + 1, iw.y, iw.x + iw.w - 1, iw.y + iw.h, UiTheme.inputBg());
            ctx.fill(iw.x, iw.y + 1, iw.x + 1, iw.y + iw.h - 1, UiTheme.inputBg());
            ctx.fill(iw.x + iw.w - 1, iw.y + 1, iw.x + iw.w, iw.y + iw.h - 1, UiTheme.inputBg());
            ctx.fill(iw.x + 1, iw.y, iw.x + iw.w - 1, iw.y + 1, ib);
            ctx.fill(iw.x + 1, iw.y + iw.h - 1, iw.x + iw.w - 1, iw.y + iw.h, ib);
            ctx.fill(iw.x, iw.y + 1, iw.x + 1, iw.y + iw.h - 1, ib);
            ctx.fill(iw.x + iw.w - 1, iw.y + 1, iw.x + iw.w, iw.y + iw.h - 1, ib);
            if (foc) {
                ctx.fill(iw.x + 2, iw.y + 1, iw.x + iw.w - 2, iw.y + 2, UiTheme.withAlpha(UiTheme.primaryAccent(), 0x33));
            }
        }

        // Connection dot + title
        ClientConfig cfg = ClientConfig.get();
        ClientConfig.BotProfile ap = cfg.getActiveProfile();
        BotState.BotSnapshot s = BotState.get(ap.name);
        int connSt = s.instanceMismatch ? BotState.CONN_MISMATCH
                : (s.connectionState != BotState.CONN_OFF ? s.connectionState : BotState.connectionState);
        int dotCol = switch (connSt) {
            case BotState.CONN_LIVE -> 0xFF34D399;
            case BotState.CONN_API -> 0xFF38BDF8;
            case BotState.CONN_SLEEPING -> 0xFFFBBF24;
            case BotState.CONN_MISMATCH -> 0xFFF87171;
            default -> 0xFF64748B;
        };
        ctx.fill(panelX + 9, panelY + 10, panelX + 14, panelY + 15, dotCol);

        String hp = s.hp >= 0f ? String.format(Locale.ROOT, "%.0f", s.hp) : "--";
        String tot = s.totemCount >= 0 ? String.valueOf(s.totemCount) : "--";
        String targetLbl = cfg.isMultiTargetActive()
                ? ("Đa Bot:" + cfg.activeTargets().size())
                : ap.displayLabel();
        String stateInfo = s.instanceMismatch ? " [409!]" : (" [HP:" + hp + " T:" + tot + "]");
        String title = "TouchSmpBotBridge v" + TouchSmpClientMod.MOD_VERSION + " (" + McCompat.MC_VERSION + ") • "
                + targetLbl + stateInfo;
        ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(title, panelW - 144), panelX + 19, panelY + 9, UiTheme.textPrimary());

        if (!pageBadgeText.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer, pageBadgeText, pageBadgeX, pageBadgeY, UiTheme.textMuted());
        }

        super.render(ctx, mouseX, mouseY, delta);
        ModernButton.renderHoveredTooltip(ctx, textRenderer, this.width, this.height, mouseX, mouseY, this.children());
    }

    @Override
    public void close() {
        if (this.client != null) this.client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
