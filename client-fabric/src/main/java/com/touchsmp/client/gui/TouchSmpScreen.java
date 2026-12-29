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
 * Responsive across both desktop monitors and PojavLauncher mobile screens.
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
    private static final int SUB_SETTINGS = 6;

    private static int activeTab = TAB_BOT;
    private static int activeSubTab = SUB_QUICK;
    private static int gridPage = 0;
    private static int playerPage = 0;
    private static int moveStep = 10;

    private final Screen parent;
    private int panelX, panelY, panelW, panelH;

    private TextFieldWidget quickCmdBox;
    private TextFieldWidget gotoBox;
    private TextFieldWidget mineBlockBox;
    private TextFieldWidget searchBox;
    private TextFieldWidget botNameBox;
    private TextFieldWidget apiUrlBox;
    private TextFieldWidget apiKeyBox;
    private TextFieldWidget customServerCmdBox;

    private String quickCmdDraft = "";
    private String gotoDraft = "";
    private String mineDraft = "";
    private String searchDraft = "";
    private String customServerDraft = "";

    public TouchSmpScreen(Screen parent) {
        super(Text.literal("TouchSmpBotBridge"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        clearChildren();
        panelW = Math.min(this.width - 14, 496);
        panelH = Math.min(this.height - 12, 248);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        ClientConfig cfg = ClientConfig.get();
        boolean vi = cfg.isVietnamese();

        // Header utility buttons (Theme, Lang, Close)
        int hy = panelY + 4;
        addDrawableChild(new ModernButton(panelX + panelW - 22, hy, 18, 16, "✕", UiTheme.Tone.DANGER, false, b -> close()));
        addDrawableChild(new ModernButton(panelX + panelW - 50, hy, 26, 16, vi ? "VI" : "EN", UiTheme.Tone.INFO, false, b -> {
            cfg.language = vi ? "en_us" : "vi_vn";
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(panelX + panelW - 118, hy, 66, 16, "Màu", UiTheme.Tone.ACCENT, false, b -> {
            UiTheme.cycleTheme();
            init();
        }));

        // Main tabs row
        String[] tabLabels = vi
                ? new String[]{"Bot", "TP", "Kinh tế", "Đất/Nhóm", "Tiện ích"}
                : new String[]{"Bot", "TP", "Economy", "Claims", "Utility"};
        int tabY = panelY + 25;
        int tabGap = 3;
        int tabW = (panelW - 16 - tabGap * (tabLabels.length - 1)) / tabLabels.length;
        for (int i = 0; i < tabLabels.length; i++) {
            final int ti = i;
            addDrawableChild(new ModernButton(panelX + 8 + i * (tabW + tabGap), tabY, tabW, 18, tabLabels[i],
                    i == TAB_BOT ? UiTheme.Tone.PRIMARY : UiTheme.Tone.NEUTRAL, activeTab == i, b -> {
                activeTab = ti;
                gridPage = 0;
                playerPage = 0;
                init();
            }));
        }

        int bodyX = panelX + 8;
        int bodyY = tabY + 22;
        int bodyW = panelW - 16;
        int bodyH = panelY + panelH - bodyY - 22;

        if (activeTab == TAB_BOT) {
            buildBotTab(bodyX, bodyY, bodyW, bodyH, cfg, vi);
        } else if (activeTab == TAB_TP) {
            buildTeleportTab(bodyX, bodyY, bodyW, bodyH, vi);
        } else if (activeTab == TAB_ECO) {
            buildGridTab(ServerShortcuts.ECONOMY, bodyX, bodyY, bodyW, bodyH, 4, vi);
        } else if (activeTab == TAB_CLAIM) {
            buildGridTab(ServerShortcuts.CLAIM_CLAN, bodyX, bodyY, bodyW, bodyH, 4, vi);
        } else {
            buildGridTab(ServerShortcuts.UTILITY, bodyX, bodyY, bodyW, bodyH, 4, vi);
        }

        // Footer bar: active bot summary + quick server bridge / mode pills
        int fy = panelY + panelH - 19;
        addDrawableChild(new ModernButton(bodyX, fy, 68, 15, vi ? "⏹ !dung" : "⏹ Stop",
                UiTheme.Tone.DANGER, false, b -> sendBot(cfg.cmd("dung"))));
        addDrawableChild(new ModernButton(bodyX + 71, fy, 62, 15, vi ? "▶ !tiep" : "▶ Resume",
                UiTheme.Tone.SUCCESS, false, b -> sendBot(cfg.cmd("tiep"))));
        addDrawableChild(new ModernButton(bodyX + 136, fy, 66, 15, vi ? "◎ Vòng tròn" : "◎ Radial",
                UiTheme.Tone.WARN, false, b -> {
            if (client != null) client.setScreen(new BotRadialScreen());
        }));
        String squadLbl = cfg.broadcastToSquad && !cfg.botSquad.isEmpty()
                ? (vi ? "Đội (" + cfg.botSquad.size() + ")" : "Squad (" + cfg.botSquad.size() + ")")
                : ("1 Bot: " + cfg.primaryBot);
        addDrawableChild(new ModernButton(bodyX + 205, fy, Math.max(76, bodyW - 266), 15, squadLbl,
                cfg.broadcastToSquad ? UiTheme.Tone.ACCENT : UiTheme.Tone.INFO, cfg.broadcastToSquad, b -> {
            cfg.broadcastToSquad = !cfg.broadcastToSquad;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(bodyX + bodyW - 58, fy, 58, 15,
                DuelCameraController.active ? (vi ? "Tắt Cam" : "Cam OFF") : (vi ? "Cam Kèo" : "Duel Cam"),
                UiTheme.Tone.WARN, DuelCameraController.active, b -> {
            DuelCameraController.toggle(client);
            init();
        }));
    }

    private void buildBotTab(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        String[] subLabels = vi
                ? new String[]{"Nhanh", "Chiến đấu", "Di chuyển", "Đào/Farm", "Túi/Kit", "Đội/Kèo", "Cài đặt"}
                : new String[]{"Quick", "Combat", "Move", "Mine/Farm", "Inv/Kit", "Squad", "Settings"};
        int gap = 2;
        int sw = (w - gap * (subLabels.length - 1)) / subLabels.length;
        for (int i = 0; i < subLabels.length; i++) {
            final int si = i;
            addDrawableChild(new ModernButton(x + i * (sw + gap), y, sw, 16, subLabels[i],
                    UiTheme.Tone.PRIMARY, activeSubTab == i, b -> {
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
            default -> buildBotSettings(x, cy, w, ch, cfg, vi);
        }
    }

    private void buildBotQuick(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int cols = 4;
        int gap = 3;
        int bw = (w - gap * (cols - 1)) / cols;
        int bh = 20;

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
            addDrawableChild(new ModernButton(x + c * (bw + gap), y + r * (bh + 3), bw, bh, actions[i][0], t, false,
                    b -> sendBot(cmd)));
        }

        // Server Bridge row (works seamlessly with TouchSmpBotBridge Server v4.5.0!)
        int by = y + 4 * (bh + 3) + 2;
        int sw = (w - gap * 3) / 4;
        addDrawableChild(new ModernButton(x, by, sw, 19, vi ? "⚡ Kéo Bot (SV)" : "⚡ Pull Bot (SV)",
                UiTheme.Tone.SUCCESS, false, b -> TouchSmpClientMod.runServerCommand(client, "bot here")));
        addDrawableChild(new ModernButton(x + sw + gap, by, sw, 19, vi ? "⚡ Tới Bot (SV)" : "⚡ TP Bot (SV)",
                UiTheme.Tone.SUCCESS, false, b -> TouchSmpClientMod.runServerCommand(client, "bot tp")));
        addDrawableChild(new ModernButton(x + (sw + gap) * 2, by, sw, 19, vi ? "⚡ Túi Bot (SV)" : "⚡ Bot Inv (SV)",
                UiTheme.Tone.SUCCESS, false, b -> TouchSmpClientMod.runServerCommand(client, "bot inv")));
        addDrawableChild(new ModernButton(x + (sw + gap) * 3, by, sw, 19, vi ? "🎯 Tâm ngắm" : "🎯 Crosshair",
                UiTheme.Tone.WARN, false, b -> {
            TouchSmpClientMod.triggerSmartCrosshair(client);
            if (client != null) client.setScreen(null);
        }));

        // Quick command input + Touch Keyboard + Send
        int iy = Math.min(y + h - 20, by + 24);
        int kw = 24;
        int sendW = 46;
        quickCmdBox = new TextFieldWidget(textRenderer, x, iy, w - kw - sendW - 6, 18, Text.literal("Cmd"));
        quickCmdBox.setMaxLength(160);
        quickCmdBox.setText(quickCmdDraft);
        quickCmdBox.setChangedListener(s -> quickCmdDraft = s);
        quickCmdBox.setPlaceholder(Text.literal(vi ? "Lệnh bot (!hove, !chat hi, !goto ...)" : "Bot command..."));
        addDrawableChild(quickCmdBox);

        addDrawableChild(new ModernButton(x + w - kw - sendW - 3, iy, kw, 18, "⌨", UiTheme.Tone.WARN, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, vi ? "NHẬP LỆNH BOT" : "BOT COMMAND",
                        quickCmdBox.getText(), "!hove, !goto 10 64 20...", 160,
                        val -> quickCmdDraft = val,
                        val -> sendBot(val), vi ? "▶ Gửi" : "▶ Send"));
            }
        }));
        addDrawableChild(new ModernButton(x + w - sendW, iy, sendW, 18, vi ? "Gửi" : "Send",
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
        int topW = (w - gap * 4) / 5;
        addDrawableChild(new ModernButton(x, y, topW, 20, "⚔ !pvp on", UiTheme.Tone.DANGER, s.pvpMode,
                b -> { s.pvpMode = true; sendBot(cfg.cmd("pvp") + " on"); init(); }));
        addDrawableChild(new ModernButton(x + (topW + gap), y, topW, 20, "🛡 !pvp off", UiTheme.Tone.SUCCESS, !s.pvpMode,
                b -> { s.pvpMode = false; sendBot(cfg.cmd("pvp") + " off"); init(); }));
        addDrawableChild(new ModernButton(x + (topW + gap) * 2, y, topW, 20, vi ? "Hộ vệ" : "Guard", UiTheme.Tone.INFO, s.guardEnabled,
                b -> sendBot(cfg.cmd("hove"))));
        addDrawableChild(new ModernButton(x + (topW + gap) * 3, y, topW, 20, vi ? "Hỗ trợ" : "Assist", UiTheme.Tone.ACCENT, false,
                b -> sendBot(cfg.cmd("assist"))));
        addDrawableChild(new ModernButton(x + (topW + gap) * 4, y, topW, 20, vi ? "Khiên" : "Shield", UiTheme.Tone.WARN, false,
                b -> sendBot(cfg.cmd("shield"))));

        // PvP Styles row
        int sy = y + 25;
        String[] styleIds = {"full", "kiem", "crystal", "cung", "thu"};
        String[] styleLabels = vi ? new String[]{"Full", "Kiếm", "Crystal", "Cung", "Thủ"}
                : new String[]{"Full", "Sword", "Crystal", "Bow", "Def"};
        int stw = (w - gap * 4) / 5;
        for (int i = 0; i < styleIds.length; i++) {
            String sid = styleIds[i];
            boolean cur = sid.equalsIgnoreCase(s.pvpStyle);
            addDrawableChild(new ModernButton(x + i * (stw + gap), sy, stw, 18,
                    (cur ? "★ " : "") + styleLabels[i], UiTheme.Tone.WARN, cur, b -> {
                s.pvpStyle = sid;
                sendBot(cfg.cmd("kieupvp") + " " + sid);
                init();
            }));
        }

        // 6 Live PvP Skill switches (mapped cung <-> bow automatically)
        int ky = sy + 24;
        int kw = (w - gap * 2) / 3;
        addSkillBtn(x, ky, kw, "Crystal", s.skillCrystal, "crystal", cfg, s);
        addSkillBtn(x + kw + gap, ky, kw, "Pearl", s.skillPearl, "pearl", cfg, s);
        addSkillBtn(x + (kw + gap) * 2, ky, kw, "Ninja", s.skillNinja, "ninja", cfg, s);
        addSkillBtn(x, ky + 23, kw, vi ? "Cung (bow)" : "Bow", s.skillBow, "cung", cfg, s);
        addSkillBtn(x + kw + gap, ky + 23, kw, "Mace (1.21+)", s.skillMace, "mace", cfg, s);
        addSkillBtn(x + (kw + gap) * 2, ky + 23, kw, "Cobweb", s.skillCobweb, "cobweb", cfg, s);

        // 3 Live !caidat switches
        int oy = ky + 50;
        addSettingSwitch(x, oy, kw, vi ? "Lang thang" : "Wander", s.settingWander, "langthang", cfg, s);
        addSettingSwitch(x + kw + gap, oy, kw, vi ? "Đánh quái" : "Attack Mob", s.settingAttackMob, "danhquai", cfg, s);
        addSettingSwitch(x + (kw + gap) * 2, oy, kw, vi ? "Rương spawn" : "Spawn Chest", s.settingSpawnChest, "ruongspawn", cfg, s);

        // Quick action row
        int qy = oy + 26;
        int qw = (w - gap * 2) / 3;
        addDrawableChild(new ModernButton(x, qy, qw, 20, vi ? "Xem !caidat" : "View !caidat",
                UiTheme.Tone.INFO, false, b -> sendBot(cfg.cmd("caidat"))));
        addDrawableChild(new ModernButton(x + qw + gap, qy, qw, 20, vi ? "Rút lui khẩn" : "Retreat",
                UiTheme.Tone.WARN, false, b -> sendBot(cfg.cmd("retreat"))));
        addDrawableChild(new ModernButton(x + (qw + gap) * 2, qy, qw, 20, vi ? "⏹ DỪNG KÈO" : "⏹ STOP DUEL",
                UiTheme.Tone.DANGER, true, b -> sendBot(cfg.cmd("dung"))));
    }

    private void addSkillBtn(int x, int y, int w, String label, boolean on, String key, ClientConfig cfg, BotState.BotSnapshot s) {
        addDrawableChild(new ModernButton(x, y, w, 20, label + ": " + (on ? "ON" : "OFF"),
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

    private void addSettingSwitch(int x, int y, int w, String label, boolean on, String key, ClientConfig cfg, BotState.BotSnapshot s) {
        addDrawableChild(new ModernButton(x, y, w, 20, label + ": " + (on ? "ON" : "OFF"),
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
        // Step selector
        int[] steps = {5, 10, 20, 50};
        int sw = (w - gap * 3) / 4;
        for (int i = 0; i < steps.length; i++) {
            final int st = steps[i];
            addDrawableChild(new ModernButton(x + i * (sw + gap), y, sw, 17, st + " bl",
                    UiTheme.Tone.INFO, moveStep == st, b -> {
                moveStep = st;
                init();
            }));
        }

        // Compass row
        int cy = y + 21;
        addDrawableChild(new ModernButton(x, cy, sw, 20, vi ? "⬆ Bắc" : "⬆ North", UiTheme.Tone.PRIMARY, false,
                b -> sendBot(cfg.cmd("di") + " bac " + moveStep)));
        addDrawableChild(new ModernButton(x + sw + gap, cy, sw, 20, vi ? "⬇ Nam" : "⬇ South", UiTheme.Tone.PRIMARY, false,
                b -> sendBot(cfg.cmd("di") + " nam " + moveStep)));
        addDrawableChild(new ModernButton(x + (sw + gap) * 2, cy, sw, 20, vi ? "➡ Đông" : "➡ East", UiTheme.Tone.PRIMARY, false,
                b -> sendBot(cfg.cmd("di") + " dong " + moveStep)));
        addDrawableChild(new ModernButton(x + (sw + gap) * 3, cy, sw, 20, vi ? "⬅ Tây" : "⬅ West", UiTheme.Tone.PRIMARY, false,
                b -> sendBot(cfg.cmd("di") + " tay " + moveStep)));

        // Action grid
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
        int gy = cy + 24;
        for (int i = 0; i < cmds.length; i++) {
            int r = i / 4;
            int c = i % 4;
            String cmd = cmds[i][1];
            addDrawableChild(new ModernButton(x + c * (sw + gap), gy + r * 22, sw, 19, cmds[i][0],
                    r == 0 ? UiTheme.Tone.SUCCESS : UiTheme.Tone.NEUTRAL, false, b -> sendBot(cmd)));
        }

        // Custom XYZ input
        int iy = gy + 4 * 22 + 3;
        gotoBox = new TextFieldWidget(textRenderer, x, iy, w - 78, 18, Text.literal("XYZ"));
        gotoBox.setText(gotoDraft);
        gotoBox.setChangedListener(s -> gotoDraft = s);
        gotoBox.setPlaceholder(Text.literal("X Y Z..."));
        addDrawableChild(gotoBox);
        addDrawableChild(new ModernButton(x + w - 75, iy, 22, 18, "⌨", UiTheme.Tone.WARN, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, "TỌA ĐỘ !goto", gotoBox.getText(), "120 64 -45", 64,
                        v -> gotoDraft = v, v -> sendBot(cfg.cmd("goto") + " " + v.trim()), "▶ Đi"));
            }
        }));
        addDrawableChild(new ModernButton(x + w - 50, iy, 50, 18, "!goto", UiTheme.Tone.PRIMARY, true, b -> {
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
            addDrawableChild(new ModernButton(x + c * (bw + gap), y + r * 24, bw, 21, items[i][0], tone, false, b -> {
                if ("_SMART_MINE".equals(cmd)) {
                    TouchSmpClientMod.triggerSmartMine(client);
                    if (client != null) client.setScreen(null);
                } else {
                    sendBot(cmd);
                }
            }));
        }

        int iy = y + 4 * 24 + 8;
        mineBlockBox = new TextFieldWidget(textRenderer, x, iy, w - 78, 18, Text.literal("Block"));
        mineBlockBox.setText(mineDraft);
        mineBlockBox.setChangedListener(s -> mineDraft = s);
        mineBlockBox.setPlaceholder(Text.literal(vi ? "Mã block (diamond_ore, oak_log...)" : "Block ID..."));
        addDrawableChild(mineBlockBox);
        addDrawableChild(new ModernButton(x + w - 75, iy, 22, 18, "⌨", UiTheme.Tone.WARN, false, b -> {
            if (client != null) {
                client.setScreen(new TouchKeyboardScreen(this, "MÃ KHỐI !dao", mineBlockBox.getText(),
                        "diamond_ore, oak_log...", 64,
                        v -> mineDraft = v, v -> sendBot(cfg.cmd("dao") + " " + v.trim() + " 64"), "▶ Đào"));
            }
        }));
        addDrawableChild(new ModernButton(x + w - 50, iy, 50, 18, "!dao 64", UiTheme.Tone.SUCCESS, true, b -> {
            String t = mineBlockBox.getText().trim();
            if (!t.isEmpty()) sendBot(cfg.cmd("dao") + " " + t + " 64");
        }));

        int ey = iy + 24;
        int ew = (w - gap * 2) / 3;
        addDrawableChild(new ModernButton(x, ey, ew, 19, vi ? "Nung sắt (!smelt)" : "Smelt Iron", UiTheme.Tone.NEUTRAL, false,
                b -> sendBot(cfg.cmd("smelt") + " raw_iron 16")));
        addDrawableChild(new ModernButton(x + ew + gap, ey, ew, 19, vi ? "Chế tạo (!craft)" : "Craft", UiTheme.Tone.NEUTRAL, false,
                b -> sendBot(cfg.cmd("craft") + " torch 16")));
        addDrawableChild(new ModernButton(x + (ew + gap) * 2, ey, ew, 19, vi ? "Cất đồ (!catdo)" : "Store (!catdo)", UiTheme.Tone.INFO, false,
                b -> sendBot(cfg.cmd("catdo"))));
    }

    private void buildBotKit(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        int cols = 4;
        int kw = (w - gap * (cols - 1)) / cols;
        // All 11 Kits in 3 crisp rows + Clear button in 12th slot
        for (int i = 0; i < KitCatalog.KITS.size(); i++) {
            KitCatalog.KitDef k = KitCatalog.KITS.get(i);
            int r = i / cols;
            int c = i % cols;
            addDrawableChild(new ModernButton(x + c * (kw + gap), y + r * 22, kw, 19, k.label(vi),
                    i < 3 ? UiTheme.Tone.WARN : (i >= 8 ? UiTheme.Tone.SUCCESS : UiTheme.Tone.INFO), false,
                    b -> KitDeliveryService.deliverKit(client, k)));
        }
        addDrawableChild(new ModernButton(x + 3 * (kw + gap), y + 2 * 22, kw, 19,
                vi ? "🗑 Xóa kho" : "🗑 Clear Inv", UiTheme.Tone.DANGER, false,
                b -> KitDeliveryService.clearBotInventory(client)));

        // Delivery mode + toggles row
        int my = y + 3 * 22 + 4;
        String modeLabel = switch (cfg.kitDeliveryMode) {
            case ClientConfig.KIT_MODE_OP_GIVE -> vi ? "Chế độ: OP (/give)" : "Mode: OP (/give)";
            case ClientConfig.KIT_MODE_SURVIVAL -> vi ? "Chế độ: Ném túi" : "Mode: Survival Drop";
            default -> vi ? "Chế độ: Bridge (/bot kit)" : "Mode: Bridge";
        };
        addDrawableChild(new ModernButton(x, my, (w - gap) / 2, 18, modeLabel, UiTheme.Tone.PRIMARY, true, b -> {
            cfg.kitDeliveryMode = (cfg.kitDeliveryMode + 1) % 3;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + (w - gap) / 2 + gap, my, (w - gap) / 2, 18,
                cfg.kitUse121Syntax ? "Bản: 1.21+ (Mace/Wind)" : "Bản: 1.20.4 (No Mace)",
                UiTheme.Tone.ACCENT, cfg.kitUse121Syntax, b -> {
            cfg.kitUse121Syntax = !cfg.kitUse121Syntax;
            ClientConfig.save();
            init();
        }));

        int ty = my + 21;
        int tw = (w - gap * 3) / 4;
        addDrawableChild(new ModernButton(x, ty, tw, 17, (cfg.kitAutoStop ? "✔ " : "✖ ") + "!dung",
                UiTheme.Tone.SUCCESS, cfg.kitAutoStop, b -> { cfg.kitAutoStop = !cfg.kitAutoStop; ClientConfig.save(); init(); }));
        addDrawableChild(new ModernButton(x + (tw + gap), ty, tw, 17, (cfg.kitAutoEquip ? "✔ " : "✖ ") + "!macdo",
                UiTheme.Tone.SUCCESS, cfg.kitAutoEquip, b -> { cfg.kitAutoEquip = !cfg.kitAutoEquip; ClientConfig.save(); init(); }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, ty, tw, 17, (cfg.kitAutoResume ? "✔ " : "✖ ") + "!tiep",
                UiTheme.Tone.SUCCESS, cfg.kitAutoResume, b -> { cfg.kitAutoResume = !cfg.kitAutoResume; ClientConfig.save(); init(); }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 3, ty, tw, 17, vi ? "⛔ Hủy" : "⛔ Cancel",
                UiTheme.Tone.DANGER, false, b -> KitDeliveryService.cancel()));

        // Inventory ops row
        int iy = ty + 21;
        String[][] ops = {
            {"!tui", cfg.cmd("tui")}, {"!vutdo", cfg.cmd("vutdo")}, {"!catdo", cfg.cmd("catdo")},
            {"!take all", cfg.cmd("take") + " all"}, {"!sort", cfg.cmd("sort")}, {"!swap", cfg.cmd("swap")}
        };
        int ow = (w - gap * 5) / 6;
        for (int i = 0; i < ops.length; i++) {
            String cmd = ops[i][1];
            addDrawableChild(new ModernButton(x + i * (ow + gap), iy, ow, 18, ops[i][0], UiTheme.Tone.NEUTRAL, false,
                    b -> sendBot(cmd)));
        }
    }

    private void buildBotSquad(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        botNameBox = new TextFieldWidget(textRenderer, x, y, w - 184, 18, Text.literal("BotName"));
        botNameBox.setText(cfg.primaryBot);
        botNameBox.setPlaceholder(Text.literal(vi ? "Tên Bot chính (B1)..." : "Primary bot name..."));
        addDrawableChild(botNameBox);
        addDrawableChild(new ModernButton(x + w - 181, y, 42, 18, vi ? "Lưu B1" : "Save", UiTheme.Tone.SUCCESS, false, b -> {
            String n = botNameBox.getText().trim();
            if (!n.isEmpty()) {
                cfg.primaryBot = n;
                ClientConfig.save();
                BotApiClient.fetchState(client, n, false);
                init();
            }
        }));
        addDrawableChild(new ModernButton(x + w - 136, y, 44, 18, vi ? "▶ Bật" : "▶ Start", UiTheme.Tone.SUCCESS, false,
                b -> BotApiClient.sendPower(client, cfg.primaryBot, true)));
        addDrawableChild(new ModernButton(x + w - 89, y, 42, 18, vi ? "⏹ Tắt" : "⏹ Stop", UiTheme.Tone.DANGER, false,
                b -> BotApiClient.sendPower(client, cfg.primaryBot, false)));
        addDrawableChild(new ModernButton(x + w - 44, y, 44, 18, vi ? "Quét" : "Scan", UiTheme.Tone.INFO, false,
                b -> TouchSmpClientMod.scanOnlinePlayersForBot(client)));

        // Online players rows (max 5 rows)
        List<String> players = TouchSmpClientMod.getOnlinePlayerNames(client);
        int perPage = 5;
        int totalPages = Math.max(1, (players.size() + perPage - 1) / perPage);
        if (playerPage >= totalPages) playerPage = totalPages - 1;
        int start = playerPage * perPage;
        int end = Math.min(players.size(), start + perPage);

        int ry = y + 23;
        for (int i = start; i < end; i++) {
            String pName = players.get(i);
            boolean isB1 = pName.equalsIgnoreCase(cfg.primaryBot);
            boolean isB2 = pName.equalsIgnoreCase(cfg.secondaryBot);
            boolean inSq = cfg.isInSquad(pName);

            int rowY = ry + (i - start) * 20;
            addDrawableChild(new ModernButton(x, rowY, w - 188, 17, pName,
                    isB1 ? UiTheme.Tone.SUCCESS : (isB2 ? UiTheme.Tone.WARN : UiTheme.Tone.NEUTRAL), isB1 || isB2,
                    b -> sendBot(cfg.cmd("den") + " " + pName)));
            addDrawableChild(new ModernButton(x + w - 185, rowY, 26, 17, "B1", UiTheme.Tone.SUCCESS, isB1, b -> {
                cfg.primaryBot = pName;
                ClientConfig.save();
                init();
            }));
            addDrawableChild(new ModernButton(x + w - 156, rowY, 26, 17, "B2", UiTheme.Tone.WARN, isB2, b -> {
                cfg.secondaryBot = isB2 ? "" : pName;
                ClientConfig.save();
                init();
            }));
            addDrawableChild(new ModernButton(x + w - 127, rowY, 38, 17, inSq ? "✓Đội" : "+Đội", UiTheme.Tone.ACCENT, inSq, b -> {
                cfg.toggleSquadMember(pName);
                init();
            }));
            addDrawableChild(new ModernButton(x + w - 86, rowY, 42, 17, "!den", UiTheme.Tone.PRIMARY, false,
                    b -> sendBot(cfg.cmd("den") + " " + pName)));
            addDrawableChild(new ModernButton(x + w - 41, rowY, 41, 17, "!danh", UiTheme.Tone.DANGER, false,
                    b -> sendBot(cfg.cmd("danh") + " " + pName)));
        }

        int py = y + h - 18;
        addDrawableChild(new ModernButton(x, py, 44, 16, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage > 0) { playerPage--; init(); }
        }));
        addDrawableChild(new ModernButton(x + 47, py, 44, 16, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage + 1 < totalPages) { playerPage++; init(); }
        }));
        addDrawableChild(new ModernButton(x + 96, py, 64, 16, "!players", UiTheme.Tone.INFO, false,
                b -> sendBot(cfg.cmd("players"))));
        addDrawableChild(new ModernButton(x + 163, py, 76, 16, vi ? "Đa Bot: " + (cfg.broadcastToSquad ? "ON" : "OFF")
                : "Squad: " + (cfg.broadcastToSquad ? "ON" : "OFF"),
                UiTheme.Tone.ACCENT, cfg.broadcastToSquad, b -> {
            cfg.broadcastToSquad = !cfg.broadcastToSquad;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + w - 110, py, 110, 16, vi ? "Nhận diện (!auth)" : "Auth Bot",
                UiTheme.Tone.WARN, false, b -> TouchSmpClientMod.sendAuthToBot(client, cfg.primaryBot)));
    }

    private void buildBotSettings(int x, int y, int w, int h, ClientConfig cfg, boolean vi) {
        int gap = 3;
        // API URL
        apiUrlBox = new TextFieldWidget(textRenderer, x, y, w - 98, 17, Text.literal("API URL"));
        apiUrlBox.setMaxLength(180);
        apiUrlBox.setText(cfg.apiBaseUrl);
        apiUrlBox.setPlaceholder(Text.literal("https://b-tver.onrender.com"));
        addDrawableChild(apiUrlBox);
        addDrawableChild(new ModernButton(x + w - 95, y, 42, 17, vi ? "Lưu" : "Save", UiTheme.Tone.SUCCESS, false, b -> {
            cfg.apiBaseUrl = apiUrlBox.getText().trim();
            ClientConfig.save();
        }));
        addDrawableChild(new ModernButton(x + w - 50, y, 50, 17, "Ping", UiTheme.Tone.INFO, false,
                b -> BotApiClient.sendPing(client, true)));

        // Secret API Key (saved separately to touchsmp-secrets.json)
        int ky = y + 21;
        apiKeyBox = new TextFieldWidget(textRenderer, x, ky, w - 98, 17, Text.literal("API Key"));
        apiKeyBox.setMaxLength(180);
        apiKeyBox.setText(cfg.apiKey);
        apiKeyBox.setPlaceholder(Text.literal("MOD_API_KEY (touchsmp-secrets.json)"));
        addDrawableChild(apiKeyBox);
        addDrawableChild(new ModernButton(x + w - 95, ky, 42, 17, vi ? "Lưu Key" : "Key", UiTheme.Tone.WARN, false, b -> {
            cfg.apiKey = apiKeyBox.getText().trim();
            ClientConfig.saveSecrets();
            BotApiClient.sendHandshake(client, true);
        }));
        addDrawableChild(new ModernButton(x + w - 50, ky, 50, 17, "Sync", UiTheme.Tone.PRIMARY, false, b -> {
            BotApiClient.sendHandshake(client, true);
            BotApiClient.fetchState(client, cfg.primaryBot, true);
        }));

        // Row 1 toggles
        int r1 = ky + 23;
        int tw = (w - gap * 2) / 3;
        String transLbl = switch (cfg.transportMode) {
            case ClientConfig.TRANSPORT_MSG -> vi ? "Kênh: /msg" : "Channel: /msg";
            case ClientConfig.TRANSPORT_CHAT -> vi ? "Kênh: Chat" : "Channel: Chat";
            default -> vi ? "Kênh: API v2" : "Channel: API v2";
        };
        addDrawableChild(new ModernButton(x, r1, tw, 18, transLbl, UiTheme.Tone.PRIMARY, cfg.transportMode == 0, b -> {
            cfg.transportMode = (cfg.transportMode + 1) % 3;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + tw + gap, r1, tw, 18,
                "Live SSE: " + (BotApiClient.isStreamConnected() ? "LIVE" : (cfg.liveStreamEnabled ? "ON" : "OFF")),
                BotApiClient.isStreamConnected() ? UiTheme.Tone.SUCCESS : UiTheme.Tone.INFO, cfg.liveStreamEnabled, b -> {
            cfg.liveStreamEnabled = !cfg.liveStreamEnabled;
            ClientConfig.save();
            if (cfg.liveStreamEnabled) BotApiClient.startLiveStream(client);
            else BotApiClient.stopLiveStream();
            init();
        }));
        String hudLbl = switch (cfg.hudMode) {
            case ClientConfig.HUD_COMPACT -> "HUD: Gọn";
            case ClientConfig.HUD_HIDDEN -> "HUD: Tắt";
            default -> "HUD: Đầy đủ";
        };
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, r1, tw, 18, hudLbl, UiTheme.Tone.ACCENT, cfg.hudMode != 2, b -> {
            cfg.hudMode = (cfg.hudMode + 1) % 3;
            ClientConfig.save();
            init();
        }));

        // Row 2 toggles
        int r2 = r1 + 22;
        String cornerLbl = switch (cfg.hudCorner) {
            case ClientConfig.HUD_TOP_RIGHT -> vi ? "Góc HUD: Phải trên" : "HUD: Top-Right";
            case ClientConfig.HUD_BOTTOM_LEFT -> vi ? "Góc HUD: Trái dưới" : "HUD: Bottom-Left";
            default -> vi ? "Góc HUD: Trái trên" : "HUD: Top-Left";
        };
        addDrawableChild(new ModernButton(x, r2, tw, 18, cornerLbl, UiTheme.Tone.NEUTRAL, false, b -> {
            cfg.hudCorner = (cfg.hudCorner + 1) % 3;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + tw + gap, r2, tw, 18, (cfg.autoAcceptBotTpa ? "✔ " : "✖ ") + "Tự nhận TPA",
                UiTheme.Tone.SUCCESS, cfg.autoAcceptBotTpa, b -> {
            cfg.autoAcceptBotTpa = !cfg.autoAcceptBotTpa;
            ClientConfig.save();
            init();
        }));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, r2, tw, 18, (cfg.autoAuthOnJoin ? "✔ " : "✖ ") + "Tự !auth",
                UiTheme.Tone.WARN, cfg.autoAuthOnJoin, b -> {
            cfg.autoAuthOnJoin = !cfg.autoAuthOnJoin;
            ClientConfig.save();
            init();
        }));

        // Row 3: Server UI Mode shortcuts (TouchSmpBedrockUI v1.0.5)
        int r3 = r2 + 24;
        addDrawableChild(new ModernButton(x, r3, tw, 18, "Server UI: Lưới", UiTheme.Tone.INFO, false,
                b -> TouchSmpClientMod.runServerCommand(client, "tsui mode grid")));
        addDrawableChild(new ModernButton(x + tw + gap, r3, tw, 18, "Server UI: Rương", UiTheme.Tone.INFO, false,
                b -> TouchSmpClientMod.runServerCommand(client, "tsui mode chest")));
        addDrawableChild(new ModernButton(x + (tw + gap) * 2, r3, tw, 18, "Server UI: Dọc", UiTheme.Tone.INFO, false,
                b -> TouchSmpClientMod.runServerCommand(client, "tsui mode classic")));

        // Row 4: Reload config & open server /menu
        int r4 = r3 + 23;
        addDrawableChild(new ModernButton(x, r4, (w - gap) / 2, 18, vi ? "↻ Tải lại Config JSON" : "↻ Reload Config",
                UiTheme.Tone.PRIMARY, false, b -> {
            ClientConfig.load();
            init();
        }));
        addDrawableChild(new ModernButton(x + (w - gap) / 2 + gap, r4, (w - gap) / 2, 18, vi ? "Mở /menu Server" : "Open Server /menu",
                UiTheme.Tone.SUCCESS, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "menu");
            if (client != null) client.setScreen(null);
        }));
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
            addDrawableChild(new ModernButton(x + (i % 4) * (bw + gap), y + (i / 4) * 21, bw, 18, top[i][0],
                    i < 4 ? UiTheme.Tone.PRIMARY : UiTheme.Tone.INFO, false, b -> {
                TouchSmpClientMod.runServerCommand(client, c);
                if (client != null) client.setScreen(null);
            }));
        }

        int sy = y + 46;
        searchBox = new TextFieldWidget(textRenderer, x, sy, w - 46, 17, Text.literal("Search"));
        searchBox.setText(searchDraft);
        searchBox.setChangedListener(s -> { searchDraft = s; playerPage = 0; });
        searchBox.setPlaceholder(Text.literal(vi ? "Tìm người chơi..." : "Search players..."));
        addDrawableChild(searchBox);
        addDrawableChild(new ModernButton(x + w - 43, sy, 43, 17, vi ? "Lọc" : "Find", UiTheme.Tone.INFO, false, b -> init()));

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

        int ry = sy + 21;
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

        // Bottom TP extended strip
        int py = y + h - 18;
        addDrawableChild(new ModernButton(x, py, 36, 16, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage > 0) { playerPage--; init(); }
        }));
        addDrawableChild(new ModernButton(x + 39, py, 36, 16, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (playerPage + 1 < totalPages) { playerPage++; init(); }
        }));
        addDrawableChild(new ModernButton(x + 79, py, 64, 16, "/homes", UiTheme.Tone.PRIMARY, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "homes");
            if (client != null) client.setScreen(null);
        }));
        addDrawableChild(new ModernButton(x + 146, py, 64, 16, "/warp", UiTheme.Tone.INFO, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "warp");
            if (client != null) client.setScreen(null);
        }));
        addDrawableChild(new ModernButton(x + 213, py, 64, 16, "/wild", UiTheme.Tone.SUCCESS, false, b -> {
            TouchSmpClientMod.runServerCommand(client, "wild");
            if (client != null) client.setScreen(null);
        }));
    }

    private void buildGridTab(String[][] items, int x, int y, int w, int h, int cols, boolean vi) {
        int gap = 3;
        int rows = 5;
        int perPage = cols * rows;
        int totalPages = Math.max(1, (items.length + perPage - 1) / perPage);
        if (gridPage >= totalPages) gridPage = totalPages - 1;
        int start = gridPage * perPage;
        int end = Math.min(items.length, start + perPage);

        int bw = (w - gap * (cols - 1)) / cols;
        int bh = 22;
        for (int i = start; i < end; i++) {
            int idx = i - start;
            String label = items[i][0];
            String cmd = items[i][1];
            addDrawableChild(new ModernButton(x + (idx % cols) * (bw + gap), y + (idx / cols) * (bh + 3), bw, bh,
                    label, cmd.startsWith("tsui") ? UiTheme.Tone.ACCENT : UiTheme.Tone.NEUTRAL, false, b -> {
                TouchSmpClientMod.runServerCommand(client, cmd);
                if (client != null) client.setScreen(null);
            }));
        }

        int fy = y + h - 20;
        addDrawableChild(new ModernButton(x, fy, 46, 18, "◀", UiTheme.Tone.NEUTRAL, false, b -> {
            if (gridPage > 0) { gridPage--; init(); }
        }));
        addDrawableChild(new ModernButton(x + 49, fy, 46, 18, "▶", UiTheme.Tone.NEUTRAL, false, b -> {
            if (gridPage + 1 < totalPages) { gridPage++; init(); }
        }));

        customServerCmdBox = new TextFieldWidget(textRenderer, x + 100, fy, w - 150, 18, Text.literal("ServerCmd"));
        customServerCmdBox.setText(customServerDraft);
        customServerCmdBox.setChangedListener(s -> customServerDraft = s);
        customServerCmdBox.setPlaceholder(Text.literal(vi ? "Lệnh server bất kỳ..." : "Any server command..."));
        addDrawableChild(customServerCmdBox);
        addDrawableChild(new ModernButton(x + w - 47, fy, 47, 18, vi ? "Chạy" : "Run", UiTheme.Tone.SUCCESS, true, b -> {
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
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Custom scrim (never calls super.renderBackground() to prevent 1.21.4 double-blur crash)
        ctx.fill(0, 0, this.width, this.height, UiTheme.scrimBg());

        // Panel & Header
        ctx.fill(panelX, panelY, panelX + panelW, panelY + panelH, UiTheme.panelBg());
        ctx.fill(panelX, panelY, panelX + panelW, panelY + 23, UiTheme.headerBg());
        int br = UiTheme.borderColor();
        ctx.fill(panelX, panelY, panelX + panelW, panelY + 1, UiTheme.primaryAccent());
        ctx.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, br);
        ctx.fill(panelX, panelY, panelX + 1, panelY + panelH, br);
        ctx.fill(panelX + panelW - 1, panelY, panelX + panelW, panelY + panelH, br);
        ctx.fill(panelX, panelY + 23, panelX + panelW, panelY + 24, UiTheme.dividerColor());

        ClientConfig cfg = ClientConfig.get();
        BotState.BotSnapshot s = BotState.get(cfg.primaryBot);
        int dotCol = switch (BotState.connectionState) {
            case BotState.CONN_LIVE -> 0xFF34D399;
            case BotState.CONN_API -> 0xFF38BDF8;
            case BotState.CONN_SLEEPING -> 0xFFFBBF24;
            default -> 0xFF64748B;
        };
        ctx.fill(panelX + 8, panelY + 9, panelX + 13, panelY + 14, dotCol);

        String hp = s.hp >= 0f ? String.format(Locale.ROOT, "%.0f", s.hp) : "--";
        String tot = s.totemCount >= 0 ? String.valueOf(s.totemCount) : "--";
        String title = "TouchSmpBotBridge v" + TouchSmpClientMod.MOD_VERSION + " (" + McCompat.MC_VERSION + ") • "
                + cfg.primaryBot + " [HP:" + hp + " T:" + tot + "]";
        ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(title, panelW - 140), panelX + 17, panelY + 8, UiTheme.textPrimary());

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
