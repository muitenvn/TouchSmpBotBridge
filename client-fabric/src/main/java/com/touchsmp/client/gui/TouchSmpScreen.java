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
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Upgraded main control panel for TouchSmpBotBridge Client Mod.
 * Polished Obsidian Glass visual style with custom dark-slate input wells,
 * tactile beveled buttons, zero truncated labels, and responsive layout.
 */
public class TouchSmpScreen extends Screen {
    private static final int TAB_BOT = 0;
    private static final int TAB_TP = 1;
    private static final int TAB_ECO = 2;
    private static final int TAB_CLAIM = 3;
    private static final int TAB_UTIL = 4;

    private static final int SUB_QUICK = 0;
    private static final int SUB_COMBAT = 1;
    private static final int SUB_MOVE = 2;
    private static final int SUB_MINE = 3;
    private static final int SUB_KIT = 4;
    private static final int SUB_SQUAD = 5;
    private static final int SUB_NEW16 = 6;
    private static final int SUB_SETTINGS = 7;

    private static int activeTab = TAB_BOT;
    private static int activeSubTab = SUB_QUICK;
    private static int gridPage = 0;
    private static int playerPage = 0;
    private static int botPage = 0;
    private static int settingsPage = 0;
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

        // Main tabs row
        String[] tabLabels = vi
                ? new String[]{"Bot", "TP", "Kinh tế", "Đất/Nhóm", "Tiện ích"}
                : new String[]{"Bot", "TP", "Economy", "Claims", "Utility"};
        int tabY = panelY + 30;
        int tabGap = 3;
        int tabW = (panelW - 16 - tabGap * (tabLabels.length - 1)) / tabLabels.length;
        for (int i = 0; i < tabLabels.length; i++) {
            final int ti = i;
            UiTheme.Tone tTone = i == TAB_BOT ? UiTheme.Tone.PRIMARY : (activeTab == i ? UiTheme.Tone.INFO : UiTheme.Tone.NEUTRAL);
            addDrawableChild(new ModernButton(panelX + 8 + i * (tabW + tabGap), tabY, tabW, 18, tabLabels[i],
                    tTone, activeTab == i, b -> {
                activeTab = ti;
                gridPage = 0;
                playerPage = 0;
                init();
            }));
        }

        int bodyX = panelX + 8;
        int bodyY = tabY + 23;
        int bodyW = panelW - 16;
        int bodyH = panelY + panelH - bodyY - 24;

        if (activeTab == TAB_BOT) {
            buildBotTab(bodyX, bodyY, bodyW, bodyH, cfg, vi);
        } else if (activeTab == TAB_TP) {
            buildTeleportTab(bodyX, bodyY, bodyW, bodyH, vi);
        } else if (activeTab == TAB_ECO) {
            buildGridTab(ServerShortcuts.ECONOMY, bodyX, bodyY, bodyW, bodyH, 4, UiTheme.Tone.WARN, vi);
        } else if (activeTab == TAB_CLAIM) {
            buildGridTab(ServerShortcuts.CLAIM_CLAN, bodyX, bodyY, bodyW, bodyH, 4, UiTheme.Tone.INFO, vi);
        } else {
            buildGridTab(ServerShortcuts.UTILITY, bodyX, bodyY, bodyW, bodyH, 4, UiTheme.Tone.SUCCESS, vi);
        }

        // Footer bar: wider Radial label so Vietnamese NEVER truncates
        int fy = panelY + panelH - 21;
        int stopW = 62;
        int resW = 60;
        int radW = 84;
        int camW = 60;
        int fGap = 3;
        int squadW = Math.max(76, bodyW - (stopW + resW + radW + camW + fGap * 4));

        int fx = bodyX;
        addDrawableChild(new ModernButton(fx, fy, stopW, 16, vi ? "■ !dung" : "■ Stop",
                UiTheme.Tone.DANGER, false, b -> sendBot(cfg.cmd("dung"))));
        fx += stopW + fGap;
        addDrawableChild(new ModernButton(fx, fy, resW, 16, vi ? "▶ !tiep" : "▶ Resume",
                UiTheme.Tone.SUCCESS, false, b -> sendBot(cfg.cmd("tiep"))));
        fx += resW + fGap;
        addDrawableChild(new ModernButton(fx, fy, radW, 16, vi ? "◎ Vòng tròn" : "◎ Radial",
                UiTheme.Tone.WARN, false, b -> {
            if (client != null) client.setScreen(new BotRadialScreen());
        }));
        fx += radW + fGap;
        ClientConfig.BotProfile activeProf = cfg.getActiveProfile();
        String squadLbl = cfg.broadcastToSquad && !cfg.botSquad.isEmpty()
                ? (vi ? "Đội (" + cfg.botSquad.size() + " bot)" : "Squad (" + cfg.botSquad.size() + ")")
                : ("⇄ " + activeProf.displayLabel());
        addDrawableChild(new ModernButton(fx, fy, squadW, 16, squadLbl,
                cfg.broadcastToSquad ? UiTheme.Tone.ACCENT : UiTheme.Tone.INFO,
                activeTab == TAB_BOT && activeSubTab == SUB_SQUAD, b -> {
            activeTab = TAB_BOT;
            activeSubTab = SUB_SQUAD;
            editingBotId = null;
            squadShowOnline = false;
            init();
        }));
        fx += squadW + fGap;
        addDrawableChild(new ModernButton(fx, fy, camW, 16,
                DuelCameraController.active ? (vi ? "Tắt Cam" : "Cam OFF") : (vi ? "Cam Kèo" : "Duel Cam"),
                UiTheme.Tone.WARN, DuelCameraController.active, b -> {
            DuelCameraController.toggle(client);
            init();
        }));
    }

    private void buildBotTab(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        String[] subLabels = vi
                ? new String[]{"Nhanh", "Chiến", "Đi lại", "Đào", "Túi/Kit", "Chọn Bot", "Mới 16", "Cài đặt"}
                : new String[]{"Quick", "Combat", "Move", "Mine", "Kit", "Bots", "New 16", "Config"};
        int gap = 2;
        int sw = (w - gap * (subLabels.length - 1)) / subLabels.length;
        for (int i = 0; i < subLabels.length; i++) {
            final int si = i;
            UiTheme.Tone t = (i == SUB_NEW16) ? UiTheme.Tone.SUCCESS : UiTheme.Tone.PRIMARY;
            addDrawableChild(new ModernButton(x + i * (sw + gap), y, sw, 16, subLabels[i],
                    t, activeSubTab == i, b -> {
                activeSubTab = si;
                playerPage = 0;
                init();
            }));
        }

        int cy = y + 20;
        int ch = h - 20;
        switch (activeSubTab) {
            case SUB_QUICK -> buildBotQuick(x, cy, w, ch, cfg, vi);
            case SUB_COMBAT -> buildBotCombat(x, cy, w, ch, cfg, vi);
            case SUB_MOVE -> buildBotMove(x, cy, w, ch, cfg, vi);
            case SUB_MINE -> buildBotMine(x, cy, w, ch, cfg, vi);
            case SUB_KIT -> buildBotKit(x, cy, w, ch, cfg, vi);
            case SUB_SQUAD -> buildBotSquad(x, cy, w, ch, cfg, vi);
            case SUB_NEW16 -> buildBotNew16(x, cy, w, ch, cfg, vi);
            default -> buildBotSettings(x, cy, w, ch, cfg, vi);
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
        UiTheme.Tone svTone = svOn ? UiTheme.Tone.SUCCESS : UiTheme.Tone.NEUTRAL;
        String svOffMsg = vi
                ? "§e[SV Bridge] Đang tắt 'Gắn Plugin SV' trong Cài đặt → Trang 2!"
                : "§e[SV Bridge] 'SV Bridge' is disabled in Settings → Page 2!";
        addDrawableChild(new ModernButton(x, by, sw, bh, vi ? "⚡ Kéo Bot (SV)" : "⚡ Pull Bot (SV)",
                svTone, false, b -> {
            if (!cfg.serverPluginIntegration) {
                if (client != null && client.player != null) client.player.sendMessage(Text.literal(svOffMsg), false);
                return;
            }
            TouchSmpClientMod.runServerCommand(client, "bot here --bot " + targetBot);
        }));
        addDrawableChild(new ModernButton(x + sw + gap, by, sw, bh, vi ? "⚡ Tới Bot (SV)" : "⚡ TP Bot (SV)",
                svTone, false, b -> {
            if (!cfg.serverPluginIntegration) {
                if (client != null && client.player != null) client.player.sendMessage(Text.literal(svOffMsg), false);
                return;
            }
            TouchSmpClientMod.runServerCommand(client, "bot tp --bot " + targetBot);
        }));
        addDrawableChild(new ModernButton(x + (sw + gap) * 2, by, sw, bh, vi ? "⚡ Túi Bot (SV)" : "⚡ Bot Inv (SV)",
                svTone, false, b -> {
            if (!cfg.serverPluginIntegration) {
                if (client != null && client.player != null) client.player.sendMessage(Text.literal(svOffMsg), false);
                return;
            }
            TouchSmpClientMod.runServerCommand(client, "bot inv --bot " + targetBot);
        }));
        addDrawableChild(new ModernButton(x + (sw + gap) * 3, by, sw, bh, vi ? "◎ Tâm ngắm" : "◎ Crosshair",
                UiTheme.Tone.WARN, false, b -> {
            TouchSmpClientMod.triggerSmartCrosshair(client);
            if (client != null) client.setScreen(null);
        }));

        int iy = by + step;
        int kw = 24;
        int sendW = 48;
        quickCmdBox = addStyledInput(x, iy, w - kw - sendW - 6, bh, 160, quickCmdDraft,
                vi ? "Lệnh bot (!hove, !chat hi, !goto ...)" : "Bot command...");
        quickCmdBox.setChangedListener(s -> quickCmdDraft = s);

        addDrawableChild(new ModernButton(x + w - kw - sendW - 3, iy, kw, bh, "⌨", UiTheme.Tone.WARN, false, b -> {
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
                UiTheme.Tone.SUCCESS, true, b -> TouchSmpClientMod.startBotDuel(client, b1, b2)));
        addDrawableChild(new ModernButton(x + w - stopW, qy, stopW, bh, w < 340 ? (vi ? "■ DỪNG" : "■ STOP") : (vi ? "■ DỪNG KÈO" : "■ STOP DUEL"),
                UiTheme.Tone.DANGER, true, b -> TouchSmpClientMod.stopBotDuel(client)));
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
        String modeLabel = switch (cfg.kitDeliveryMode) {
            case ClientConfig.KIT_MODE_OP_GIVE -> vi ? "Chế độ: OP (/give)" : "Mode: OP (/give)";
            case ClientConfig.KIT_MODE_SURVIVAL -> vi ? "Chế độ: Ném túi" : "Mode: Survival Drop";
            default -> vi ? "Chế độ: Bridge (/bot kit)" : "Mode: Bridge";
        };
        addDrawableChild(new ModernButton(x, my, (w - gap) / 2, bh, modeLabel, UiTheme.Tone.PRIMARY, true, b -> {
            cfg.kitDeliveryMode = (cfg.kitDeliveryMode + 1) % 3;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + (w - gap) / 2 + gap, my, (w - gap) / 2, bh,
                cfg.kitUse121Syntax ? "Bản: 1.21+ (Mace/Wind)" : "Bản: 1.20.4 (No Mace)",
                UiTheme.Tone.ACCENT, cfg.kitUse121Syntax, b -> {
            cfg.kitUse121Syntax = !cfg.kitUse121Syntax;
            ClientConfig.save();
            init();
        }));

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
                vi ? "Đa Bot: " + (cfg.broadcastToSquad ? "ON" : "OFF") : "Squad: " + (cfg.broadcastToSquad ? "ON" : "OFF"),
                UiTheme.Tone.ACCENT, cfg.broadcastToSquad, b -> {
            cfg.broadcastToSquad = !cfg.broadcastToSquad;
            ClientConfig.save();
            init();
        }));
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
        addDrawableChild(new ModernButton(x, py, 28, bh, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage > 0) { playerPage--; init(); }
        }));
        pageBadgeText = (playerPage + 1) + "/" + totalPages;
        pageBadgeX = x + 44;
        pageBadgeY = py + (bh - 8) / 2;
        addDrawableChild(new ModernButton(x + 60, py, 28, bh, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage + 1 < totalPages) { playerPage++; init(); }
        }));
        addDrawableChild(new ModernButton(x + 92, py, 64, bh, "!players", UiTheme.Tone.INFO, false,
                b -> sendBot(cfg.cmd("players"))));
        addDrawableChild(new ModernButton(x + 160, py, 68, bh, vi ? "Quét Bot" : "Scan Bots", UiTheme.Tone.WARN, false,
                b -> TouchSmpClientMod.scanOnlinePlayersForBot(client)));
        addDrawableChild(new ModernButton(x + w - 76, py, 76, bh, vi ? "← DS Bot" : "← Bots", UiTheme.Tone.SUCCESS, true, b -> {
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
                    UiTheme.Tone.WARN, false, b -> BotApiClient.sendRestart(client, cfg.getActiveProfile().name)));
            addDrawableChild(new ModernButton(x + (tw + gap) * 2, r4, tw, bh, vi ? "Mở /menu SV" : "Server /menu",
                    UiTheme.Tone.SUCCESS, false, b -> {
                TouchSmpClientMod.runServerCommand(client, "menu");
                if (client != null) client.setScreen(null);
            }));

            int r5 = y + h - bh;
            addDrawableChild(new ModernButton(x, r5, (w - gap) / 2, bh, vi ? "◀ Trang 1: Kết nối & HUD" : "◀ Page 1: API & HUD",
                    UiTheme.Tone.PRIMARY, true, b -> { settingsPage = 0; init(); }));
            addDrawableChild(new ModernButton(x + (w - gap) / 2 + gap, r5, (w - gap) / 2, bh, vi ? "↻ Tải lại Config" : "↻ Reload Config",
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
        addDrawableChild(new ModernButton(x, r4, (w - gap) / 2, bh,
                vi ? "Trang 2: Tự động & Chat ▸" : "Page 2: Auto & Chat ▸",
                UiTheme.Tone.INFO, true, b -> { settingsPage = 1; init(); }));
        addDrawableChild(new ModernButton(x + (w - gap) / 2 + gap, r4, (w - gap) / 2, bh,
                vi ? "↻ Restart Bot đang chọn" : "↻ Restart Active Bot",
                UiTheme.Tone.WARN, false, b -> BotApiClient.sendRestart(client, cfg.getActiveProfile().name)));
    }

    private void buildTeleportTab(int x, int y, int w, int h, boolean vi) {
        int gap = 3;
        String[][] top = {
            {"★ /spawn", "spawn"}, {"★ /home", "home"}, {"★ /back", "back"}, {"★ /tpaccept", "tpaccept"},
            {"/rtp", "rtp"}, {"/warp shop", "warp shop"}, {"/warp pvp", "warp pvp"}, {"/sethome", "sethome"}
        };
        int bw = (w - gap * 3) / 4;
        for (int i = 0; i < top.length; i++) {
            String c = top[i][1];
            addDrawableChild(new ModernButton(x + (i % 4) * (bw + gap), y + (i / 4) * 22, bw, 19, top[i][0],
                    i < 4 ? UiTheme.Tone.PRIMARY : UiTheme.Tone.INFO, false, b -> {
                TouchSmpClientMod.runServerCommand(client, c);
                if (client != null) client.setScreen(null);
            }));
        }

        int sy = y + 47;
        searchBox = addStyledInput(x, sy, w - 69, 18, 48, searchDraft, vi ? "Tìm người chơi..." : "Search players...");
        searchBox.setChangedListener(s -> { searchDraft = s; playerPage = 0; });
        addKbBtn(x + w - 66, sy, 20, 18, vi ? "TÌM NGƯỜI CHƠI" : "SEARCH PLAYER", searchBox, "Muitenvn...", 48,
                v -> { searchDraft = v; playerPage = 0; });
        addDrawableChild(new ModernButton(x + w - 43, sy, 43, 18, vi ? "Lọc" : "Find", UiTheme.Tone.INFO, false, b -> init()));

        List<String> players = new ArrayList<>();
        String q = searchDraft.trim().toLowerCase(Locale.ROOT);
        for (String p : TouchSmpClientMod.getOnlinePlayerNames(client)) {
            if (q.isEmpty() || p.toLowerCase(Locale.ROOT).contains(q)) players.add(p);
        }
        int perPage = 4;
        int totalPages = Math.max(1, (players.size() + perPage - 1) / perPage);
        if (playerPage >= totalPages) playerPage = totalPages - 1;
        int start = playerPage * perPage;
        int end = Math.min(players.size(), start + perPage);

        int ry = sy + 22;
        for (int i = start; i < end; i++) {
            String pName = players.get(i);
            int rowY = ry + (i - start) * 20;
            addDrawableChild(new ModernButton(x, rowY, w - 132, 17, pName + " [TPA]", UiTheme.Tone.SUCCESS, false, b -> {
                TouchSmpClientMod.runServerCommand(client, "tpa " + pName);
                if (client != null) client.setScreen(null);
            }));
            addDrawableChild(new ModernButton(x + w - 129, rowY, 52, 17, "TPAHere", UiTheme.Tone.WARN, false, b -> {
                TouchSmpClientMod.runServerCommand(client, "tpahere " + pName);
                if (client != null) client.setScreen(null);
            }));
            addDrawableChild(new ModernButton(x + w - 74, rowY, 36, 17, "Pay", UiTheme.Tone.ACCENT, false, b -> {
                if (client != null) {
                    client.setScreen(new TouchKeyboardScreen(this, "PAY " + pName, "", "1000", 24,
                            v -> {}, v -> TouchSmpClientMod.runServerCommand(client, "pay " + pName + " " + v.trim()), "Chuyển"));
                }
            }));
            addDrawableChild(new ModernButton(x + w - 35, rowY, 35, 17, "/tp", UiTheme.Tone.INFO, false, b -> {
                TouchSmpClientMod.runServerCommand(client, "tp " + pName);
                if (client != null) client.setScreen(null);
            }));
        }

        int py = y + h - 18;
        addDrawableChild(new ModernButton(x, py, 30, 17, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage > 0) { playerPage--; init(); }
        }));
        pageBadgeText = (playerPage + 1) + "/" + totalPages;
        pageBadgeX = x + 46;
        pageBadgeY = py + 4;
        addDrawableChild(new ModernButton(x + 62, py, 30, 17, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage + 1 < totalPages) { playerPage++; init(); }
        }));
        addDrawableChild(new ModernButton(x + 97, py, 64, 17, "/homes", UiTheme.Tone.PRIMARY, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "homes");
            if (client != null) client.setScreen(null);
        }));
        addDrawableChild(new ModernButton(x + 164, py, 64, 17, "/warp", UiTheme.Tone.INFO, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "warp");
            if (client != null) client.setScreen(null);
        }));
        addDrawableChild(new ModernButton(x + 231, py, 64, 17, "/wild", UiTheme.Tone.SUCCESS, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "wild");
            if (client != null) client.setScreen(null);
        }));
    }

    private void buildGridTab(String[][] items, int x, int y, int w, int h, int cols, UiTheme.Tone groupTone, boolean vi) {
        int gap = 4;
        int rowGap = h < 150 ? 2 : 4;
        int rows = 5;
        int perPage = cols * rows;
        int totalPages = Math.max(1, (items.length + perPage - 1) / perPage);
        if (gridPage >= totalPages) gridPage = totalPages - 1;
        int start = gridPage * perPage;
        int end = Math.min(items.length, start + perPage);

        int bw = (w - gap * (cols - 1)) / cols;
        int bh = fitRowH(h - 22, rows, rowGap, 23);
        int step = bh + rowGap;
        for (int i = start; i < end; i++) {
            int idx = i - start;
            String label = items[i][0];
            String cmd = items[i][1];
            UiTheme.Tone tone = cmd.startsWith("tsui") ? UiTheme.Tone.ACCENT
                    : (idx < 4 ? groupTone : UiTheme.Tone.NEUTRAL);
            addDrawableChild(new ModernButton(x + (idx % cols) * (bw + gap), y + (idx / cols) * step, bw, bh,
                    label, tone, false, b -> {
                TouchSmpClientMod.runServerCommand(client, cmd);
                if (client != null) client.setScreen(null);
            }));
        }

        int fy = y + h - 20;
        addDrawableChild(new ModernButton(x, fy, 30, 18, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (gridPage > 0) { gridPage--; init(); }
        }));
        pageBadgeText = (gridPage + 1) + "/" + totalPages;
        pageBadgeX = x + 46;
        pageBadgeY = fy + 5;
        addDrawableChild(new ModernButton(x + 62, fy, 30, 18, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (gridPage + 1 < totalPages) { gridPage++; init(); }
        }));

        customServerCmdBox = addStyledInput(x + 98, fy, w - 174, 18, 160, customServerDraft,
                vi ? "Lệnh server bất kỳ..." : "Any server command...");
        customServerCmdBox.setChangedListener(s -> customServerDraft = s);
        addDrawableChild(new ModernButton(x + w - 73, fy, 20, 18, "⌨", UiTheme.Tone.WARN, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, vi ? "LỆNH SERVER" : "SERVER COMMAND",
                        customServerCmdBox.getText(), "spawn, home, tsui mode grid...", 160,
                        v -> { customServerDraft = v; customServerCmdBox.setText(v); },
                        v -> TouchSmpClientMod.runServerCommand(client, v.trim()), vi ? "▶ Chạy" : "▶ Run"));
            }
        }));
        addDrawableChild(new ModernButton(x + w - 50, fy, 50, 18, vi ? "Chạy" : "Run", UiTheme.Tone.SUCCESS, true, b -> {
            String t = customServerCmdBox.getText().trim();
            if (!t.isEmpty()) {
                TouchSmpClientMod.runServerCommand(client, t);
                if (client != null) client.setScreen(null);
            }
        }));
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
        String targetLbl = (cfg.broadcastToSquad && !cfg.botSquad.isEmpty())
                ? ("Đội:" + cfg.botSquad.size())
                : ap.displayLabel();
        String stateInfo = s.instanceMismatch ? " [409!]" : (" [HP:" + hp + " T:" + tot + "]");
        String title = "TouchSmpBotBridge v" + TouchSmpClientMod.MOD_VERSION + " (" + McCompat.MC_VERSION + ") • "
                + targetLbl + stateInfo;
        ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(title, panelW - 144), panelX + 19, panelY + 9, UiTheme.textPrimary());

        if (!pageBadgeText.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer, pageBadgeText, pageBadgeX, pageBadgeY, UiTheme.textMuted());
        }

        super.render(ctx, mouseX, mouseY, delta);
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
