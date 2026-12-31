package com.touchsmp.client.gui;

import com.touchsmp.client.config.ClientConfig;
import com.touchsmp.client.state.BotState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Locale;

/**
 * High-FPS dual-card modern Bot HUD synced with /api/mod/state, SSE live stream, and all 5 UiThemes.
 * Caches text formatting, distance scans, and font widths every 300ms + uses minimal fill() calls
 * to keep 60 FPS locked on PojavLauncher and mobile devices.
 */
public final class BotHudRenderer {
    private static final class CachedCard {
        long lastRefreshMs = 0L;
        long lastUpdateSeen = -1L;
        int lastW = -1;
        boolean lastCompact = false;
        int lastTheme = -1;
        String header = "";
        String connLabel = "OFF";
        int connDot = 0xFF64748B;
        int tagW = 0;
        String statsLine = "";
        String supLine = "";
        String taskLine = "";
        String footerLine = "";
        boolean danger = false;
        boolean hit = false;
        float hpRatio = 0f;
        boolean hasHp = false;
    }

    private static final CachedCard PRIMARY_CACHE = new CachedCard();
    private static final CachedCard SECONDARY_CACHE = new CachedCard();

    private BotHudRenderer() {
    }

    public static void render(DrawContext ctx) {
        ClientConfig cfg = ClientConfig.get();
        if (cfg.hudMode == ClientConfig.HUD_HIDDEN) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.options.hudHidden || mc.currentScreen != null) return;

        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        TextRenderer tr = mc.textRenderer;
        long now = System.currentTimeMillis();

        ClientConfig.BotProfile activeProf = cfg.getActiveProfile();
        BotState.BotSnapshot primary = BotState.get(activeProf.name);
        boolean compact = cfg.hudMode == ClientConfig.HUD_COMPACT;
        int cardW = compact ? Math.min(136, sw - 12) : Math.min(172, sw - 12);
        int cardH = compact ? 30 : 54;
        if (!compact && (BotState.hasPendingTpa() || BotState.queueTotal > 0)) {
            cardH += 11;
        }

        int x;
        int y;
        if (cfg.hudCorner == ClientConfig.HUD_TOP_RIGHT) {
            x = sw - cardW - 6;
            y = 6;
        } else if (cfg.hudCorner == ClientConfig.HUD_BOTTOM_LEFT) {
            x = 6;
            y = sh - cardH - (sw < 360 ? 54 : 36);
        } else {
            x = 6;
            y = 6;
        }

        drawCard(ctx, mc, tr, cfg, PRIMARY_CACHE, primary, activeProf, x, y, cardW, cardH, compact, true, now);

        String secName = cfg.getSecondaryBotName();
        if (cfg.showSecondaryHud && !secName.isEmpty()) {
            ClientConfig.BotProfile secProf = cfg.getProfile(secName);
            BotState.BotSnapshot sec = BotState.get(secProf.name);
            if (sec.alive || sec.lastUpdateMs > 0L) {
                int secW = compact ? Math.min(128, sw - 12) : Math.min(152, sw - 12);
                int secH = compact ? 28 : 42;
                int sx;
                int sy;
                if (sw < cardW + secW + 16) {
                    sx = x;
                    sy = (cfg.hudCorner == ClientConfig.HUD_BOTTOM_LEFT)
                            ? Math.max(6, y - secH - 4)
                            : Math.min(sh - secH - 36, y + cardH + 4);
                } else {
                    sx = (cfg.hudCorner == ClientConfig.HUD_TOP_RIGHT) ? 6 : (sw - secW - 6);
                    sy = (cfg.hudCorner == ClientConfig.HUD_BOTTOM_LEFT) ? (sh - secH - 36) : 6;
                }
                drawCard(ctx, mc, tr, cfg, SECONDARY_CACHE, sec, secProf, sx, sy, secW, secH, compact, false, now);
            }
        }
    }

    private static void drawCard(DrawContext ctx, MinecraftClient mc, TextRenderer tr, ClientConfig cfg,
                                 CachedCard c, BotState.BotSnapshot s, ClientConfig.BotProfile prof,
                                 int x, int y, int w, int h, boolean compact, boolean isPrimary, long now) {
        int theme = UiTheme.idx();
        if (now - c.lastRefreshMs >= 300L
                || c.lastUpdateSeen != s.lastUpdateMs
                || c.lastW != w
                || c.lastCompact != compact
                || c.lastTheme != theme) {
            refreshCardCache(mc, tr, c, s, prof, w, compact, isPrimary, now, theme);
        }

        // Crisp 3-fill card frame (far fewer GL draw calls than 8 separate fills)
        int bg = c.hit ? 0xDD45151B : UiTheme.hudBg(cfg.hudOpacity);
        int border = c.danger ? 0xFFF87171 : (c.hit ? 0xFFFB7185 : UiTheme.hudBorder());
        int stripe = s.instanceMismatch ? 0xFFEF4444
                : (s.alive ? (s.pvpMode ? 0xFFEF4444 : UiTheme.hudAccent()) : 0xFF64748B);

        ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, border);
        ctx.fill(x, y, x + w, y + h, bg);
        ctx.fill(x, y, x + 2, y + h, stripe);

        ctx.drawTextWithShadow(tr, c.header, x + 6, y + 4, 0xFFF8FAFC);
        ctx.drawTextWithShadow(tr, c.connLabel, x + w - c.tagW - 5, y + 4, c.connDot);

        int barX = x + 6;
        int barY = y + 15;
        int barW = w - 12;
        ctx.fill(barX, barY, barX + barW, barY + 4, 0x66000000);
        if (c.hasHp) {
            int fillCol = c.hpRatio > 0.5f ? 0xFF34D399 : (c.hpRatio > 0.25f ? 0xFFFBBF24 : 0xFFF87171);
            ctx.fill(barX, barY, barX + Math.round(barW * c.hpRatio), barY + 4, fillCol);
        }

        if (compact) {
            ctx.drawTextWithShadow(tr, c.statsLine, x + 6, y + 21, 0xFFCBD5E1);
            return;
        }
        ctx.drawTextWithShadow(tr, c.statsLine, x + 6, y + 22, 0xFFE2E8F0);
        if (isPrimary) {
            ctx.drawTextWithShadow(tr, c.supLine, x + 6, y + 32, 0xFFCBD5E1);
            ctx.drawTextWithShadow(tr, c.taskLine, x + 6, y + 42, c.danger ? 0xFFFCA5A5 : 0xFF94A3B8);
            if (!c.footerLine.isEmpty()) {
                ctx.drawTextWithShadow(tr, c.footerLine, x + 6, y + 53,
                        BotState.queueTotal > 0 ? 0xFF6EE7B7 : 0xFFFDE68A);
            }
        } else {
            ctx.drawTextWithShadow(tr, c.supLine, x + 6, y + 32, 0xFF94A3B8);
        }
    }

    private static void refreshCardCache(MinecraftClient mc, TextRenderer tr, CachedCard c,
                                         BotState.BotSnapshot s, ClientConfig.BotProfile prof,
                                         int w, boolean compact, boolean isPrimary, long now, int theme) {
        c.lastRefreshMs = now;
        c.lastUpdateSeen = s.lastUpdateMs;
        c.lastW = w;
        c.lastCompact = compact;
        c.lastTheme = theme;

        c.danger = BotState.isInDanger(s) || s.instanceMismatch;
        c.hit = BotState.isRecentlyDamaged(s);

        int effectiveConn = s.instanceMismatch ? BotState.CONN_MISMATCH
                : (s.connectionState != BotState.CONN_OFF ? s.connectionState
                : (isPrimary ? BotState.connectionState : BotState.CONN_OFF));
        c.connDot = s.instanceMismatch ? 0xFFF87171 : switch (effectiveConn) {
            case BotState.CONN_LIVE -> 0xFF34D399;
            case BotState.CONN_API -> 0xFF38BDF8;
            case BotState.CONN_SLEEPING -> 0xFFFBBF24;
            case BotState.CONN_MISMATCH -> 0xFFF87171;
            default -> 0xFF64748B;
        };
        c.connLabel = s.instanceMismatch ? "409!" : switch (effectiveConn) {
            case BotState.CONN_LIVE -> "LIVE";
            case BotState.CONN_API -> "API";
            case BotState.CONN_SLEEPING -> "SLEEP";
            case BotState.CONN_MISMATCH -> "409!";
            default -> "OFF";
        };
        c.tagW = tr.getWidth(c.connLabel);

        String baseName = (s.name == null || s.name.isBlank()) ? prof.name : s.name;
        String instTag = prof.hasInstance() ? (" §d@" + prof.instance) : "";
        String distTag = computeDistanceTag(mc, baseName, s);
        String rawHeader = (s.pvpMode ? "§c⚔ " : "") + baseName + instTag + (distTag.isEmpty() ? "" : (" §b" + distTag));
        c.header = tr.trimToWidth(rawHeader, Math.max(20, w - c.tagW - 14));

        float maxHp = Math.max(1f, s.maxHp);
        c.hasHp = s.hp >= 0f;
        c.hpRatio = c.hasHp ? Math.max(0f, Math.min(1f, s.hp / maxHp)) : 0f;

        String hpStr = c.hasHp ? String.valueOf(Math.round(s.hp)) : "--";
        String totStr = s.totemCount >= 0 ? String.valueOf(s.totemCount) : "--";
        String pingStr = s.pingMs >= 0 ? (s.pingMs + "ms") : "--";

        if (compact) {
            String line = "HP " + hpStr + " | T:" + totStr + " | " + (distTag.isEmpty() ? pingStr : (distTag + " " + pingStr));
            c.statsLine = tr.trimToWidth(line, w - 11);
            c.supLine = "";
            c.taskLine = "";
            c.footerLine = "";
            return;
        }

        String foodStr = s.food >= 0 ? String.valueOf(s.food) : "--";
        c.statsLine = tr.trimToWidth("§a❤" + hpStr + " §7| §eF:" + foodStr + " §7| §6T:" + totStr + " §7| §b" + pingStr, w - 11);

        if (isPrimary) {
            String supLine;
            if (s.crystals >= 0 || s.gappleCount >= 0 || s.pearls >= 0) {
                supLine = "§dCr:" + fmt(s.crystals) + " §6Ga:" + fmt(s.gappleCount) + " §3Ep:" + fmt(s.pearls)
                        + " §7| " + s.shortDimension();
            } else if (s.hasCoords()) {
                supLine = String.format(Locale.ROOT, "§7%s %.0f %.0f %.0f", s.shortDimension(), s.x, s.y, s.z);
            } else {
                supLine = "§7Kiểu: §e" + s.pvpStyle + " §7| " + (s.alive ? "§aOnline" : "§8Offline");
            }
            c.supLine = tr.trimToWidth(supLine, w - 11);

            String task = (s.activeTaskSummary != null && !s.activeTaskSummary.isBlank())
                    ? s.activeTaskSummary
                    : (s.lastCmd != null && !s.lastCmd.isBlank() ? s.lastCmd : "--");
            c.taskLine = tr.trimToWidth("§7" + (c.danger ? "§c⚠ NGUY HIỂM! " : "▸ ") + task, w - 11);

            if (BotState.queueTotal > 0) {
                c.footerLine = "§a⏳ Kit " + BotState.queueDone + "/" + BotState.queueTotal;
            } else if (BotState.hasPendingTpa()) {
                c.footerLine = tr.trimToWidth("§eTPA từ " + BotState.pendingTpaSender, w - 11);
            } else {
                c.footerLine = "";
            }
        } else {
            String sub = (s.pvpMode ? "§cPvP:" + s.pvpStyle : "§7Sẵn sàng")
                    + (s.guardEnabled ? " §b[Hộ vệ]" : "");
            c.supLine = tr.trimToWidth(sub, w - 11);
            c.taskLine = "";
            c.footerLine = "";
        }
    }

    private static String computeDistanceTag(MinecraftClient mc, String botName, BotState.BotSnapshot s) {
        if (mc == null || mc.player == null || mc.world == null) return "";
        if (botName != null && !botName.isBlank()) {
            for (PlayerEntity p : mc.world.getPlayers()) {
                if (p.getGameProfile().getName().equalsIgnoreCase(botName)) {
                    return Math.round(mc.player.distanceTo(p)) + "m";
                }
            }
        }
        if (s != null && s.hasCoords()) {
            String pDim = mc.world.getRegistryKey().getValue().getPath();
            String bDim = s.dimension == null ? "" : s.dimension.toLowerCase(Locale.ROOT);
            boolean sameDim = bDim.isEmpty()
                    || (pDim.contains("nether") && bDim.contains("nether"))
                    || (pDim.contains("end") && bDim.contains("end"))
                    || (pDim.contains("overworld") && (bDim.contains("overworld") || bDim.equals("world")));
            if (sameDim) {
                double dx = mc.player.getX() - s.x;
                double dy = mc.player.getY() - s.y;
                double dz = mc.player.getZ() - s.z;
                return Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz)) + "m";
            }
        }
        return "";
    }

    private static String fmt(int v) {
        return v >= 0 ? String.valueOf(v) : "-";
    }
}
