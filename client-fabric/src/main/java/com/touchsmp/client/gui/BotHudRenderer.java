package com.touchsmp.client.gui;

import com.touchsmp.client.config.ClientConfig;
import com.touchsmp.client.state.BotState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.Locale;

/**
 * Dual-card modern Bot HUD synced with /api/mod/state, SSE live stream, and all 5 UiThemes.
 * Stacks vertically on narrow mobile screens (sw=320) so Bot 2 never overlaps Bot 1.
 */
public final class BotHudRenderer {
    private BotHudRenderer() {
    }

    public static void render(DrawContext ctx) {
        ClientConfig cfg = ClientConfig.get();
        if (cfg.hudMode == ClientConfig.HUD_HIDDEN) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.options.hudHidden) return;
        if (mc.currentScreen != null) return;

        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        TextRenderer tr = mc.textRenderer;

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

        drawCard(ctx, mc, tr, primary, activeProf, x, y, cardW, cardH, compact, true);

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
                drawCard(ctx, mc, tr, sec, secProf, sx, sy, secW, secH, compact, false);
            }
        }
    }

    private static void drawCard(DrawContext ctx, MinecraftClient mc, TextRenderer tr, BotState.BotSnapshot s,
                                 ClientConfig.BotProfile prof, int x, int y, int w, int h,
                                 boolean compact, boolean isPrimary) {
        ClientConfig cfg = ClientConfig.get();
        boolean danger = BotState.isInDanger(s) || s.instanceMismatch;
        boolean hit = BotState.isRecentlyDamaged(s);

        int bg = hit ? 0xDD45151B : UiTheme.hudBg(cfg.hudOpacity);
        int border = danger ? 0xFFF87171 : (hit ? 0xFFFB7185 : UiTheme.hudBorder());
        int effectiveConn = s.instanceMismatch ? BotState.CONN_MISMATCH
                : (s.connectionState != BotState.CONN_OFF ? s.connectionState
                : (isPrimary ? BotState.connectionState : BotState.CONN_OFF));
        int connDot = s.instanceMismatch ? 0xFFF87171 : switch (effectiveConn) {
            case BotState.CONN_LIVE -> 0xFF34D399;
            case BotState.CONN_API -> 0xFF38BDF8;
            case BotState.CONN_SLEEPING -> 0xFFFBBF24;
            case BotState.CONN_MISMATCH -> 0xFFF87171;
            default -> 0xFF64748B;
        };

        ctx.fill(x, y, x + w, y + h, bg);
        ctx.fill(x, y, x + w, y + 1, border);
        ctx.fill(x, y + h - 1, x + w, y + h, border);
        ctx.fill(x, y, x + 1, y + h, border);
        ctx.fill(x + w - 1, y, x + w, y + h, border);
        int stripe = s.instanceMismatch ? 0xFFEF4444
                : (s.alive ? (s.pvpMode ? 0xFFEF4444 : UiTheme.hudAccent()) : 0xFF64748B);
        ctx.fill(x + 1, y + 1, x + 3, y + h - 1, stripe);

        String baseName = (s.name == null || s.name.isBlank()) ? prof.name : s.name;
        String instTag = prof.hasInstance() ? (" §d@" + prof.instance) : "";
        String connLabel = s.instanceMismatch ? "409!" : switch (effectiveConn) {
            case BotState.CONN_LIVE -> "LIVE";
            case BotState.CONN_API -> "API";
            case BotState.CONN_SLEEPING -> "SLEEP";
            case BotState.CONN_MISMATCH -> "409!";
            default -> "OFF";
        };
        String distTag = computeDistanceTag(mc, baseName, s);
        String header = (s.pvpMode ? "§c⚔ " : "") + baseName + instTag + (distTag.isEmpty() ? "" : (" §b" + distTag));
        int tagW = tr.getWidth(connLabel);
        ctx.drawTextWithShadow(tr, tr.trimToWidth(header, w - tagW - 14), x + 6, y + 4, 0xFFF8FAFC);
        ctx.drawTextWithShadow(tr, connLabel, x + w - tagW - 5, y + 4, connDot);

        float maxHp = Math.max(1f, s.maxHp);
        float hpRatio = s.hp >= 0f ? Math.max(0f, Math.min(1f, s.hp / maxHp)) : 0f;
        int barX = x + 6;
        int barY = y + 15;
        int barW = w - 12;
        ctx.fill(barX, barY, barX + barW, barY + 4, 0x66000000);
        if (s.hp >= 0f) {
            int fillCol = hpRatio > 0.5f ? 0xFF34D399 : (hpRatio > 0.25f ? 0xFFFBBF24 : 0xFFF87171);
            ctx.fill(barX, barY, barX + Math.round(barW * hpRatio), barY + 4, fillCol);
        }

        String hpStr = s.hp >= 0f ? String.format(Locale.ROOT, "%.0f", s.hp) : "--";
        String totStr = s.totemCount >= 0 ? String.valueOf(s.totemCount) : "--";
        String pingStr = s.pingMs >= 0 ? (s.pingMs + "ms") : "--";

        if (compact) {
            String line = "HP " + hpStr + " | T:" + totStr + " | " + (distTag.isEmpty() ? pingStr : (distTag + " " + pingStr));
            ctx.drawTextWithShadow(tr, tr.trimToWidth(line, w - 11), x + 6, y + 21, 0xFFCBD5E1);
            return;
        }

        String foodStr = s.food >= 0 ? String.valueOf(s.food) : "--";
        String statsLine = "§a❤" + hpStr + " §7| §eF:" + foodStr + " §7| §6T:" + totStr + " §7| §b" + pingStr;
        ctx.drawTextWithShadow(tr, tr.trimToWidth(statsLine, w - 11), x + 6, y + 22, 0xFFE2E8F0);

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
            ctx.drawTextWithShadow(tr, tr.trimToWidth(supLine, w - 11), x + 6, y + 32, 0xFFCBD5E1);

            String task = (s.activeTaskSummary != null && !s.activeTaskSummary.isBlank())
                    ? s.activeTaskSummary
                    : (s.lastCmd != null && !s.lastCmd.isBlank() ? s.lastCmd : "--");
            String taskLine = "§7" + (danger ? "§c⚠ NGUY HIỂM! " : "▸ ") + task;
            ctx.drawTextWithShadow(tr, tr.trimToWidth(taskLine, w - 11), x + 6, y + 42, danger ? 0xFFFCA5A5 : 0xFF94A3B8);

            if (BotState.queueTotal > 0) {
                String q = "§a⏳ Kit " + BotState.queueDone + "/" + BotState.queueTotal;
                ctx.drawTextWithShadow(tr, q, x + 6, y + 53, 0xFF6EE7B7);
            } else if (BotState.hasPendingTpa()) {
                String t = "§eTPA từ " + BotState.pendingTpaSender;
                ctx.drawTextWithShadow(tr, tr.trimToWidth(t, w - 11), x + 6, y + 53, 0xFFFDE68A);
            }
        } else {
            String sub = (s.pvpMode ? "§cPvP:" + s.pvpStyle : "§7Sẵn sàng")
                    + (s.guardEnabled ? " §b[Hộ vệ]" : "");
            ctx.drawTextWithShadow(tr, tr.trimToWidth(sub, w - 11), x + 6, y + 32, 0xFF94A3B8);
        }
    }

    private static String computeDistanceTag(MinecraftClient mc, String botName, BotState.BotSnapshot s) {
        if (mc == null || mc.player == null || mc.world == null) return "";
        if (botName != null && !botName.isBlank()) {
            for (net.minecraft.entity.player.PlayerEntity p : mc.world.getPlayers()) {
                if (p.getGameProfile().getName().equalsIgnoreCase(botName)) {
                    int dist = (int) Math.round(mc.player.distanceTo(p));
                    return dist + "m";
                }
            }
        }
        if (s != null && s.hasCoords()) {
            String pDim = mc.world.getRegistryKey().getValue().getPath().toLowerCase(Locale.ROOT);
            String bDim = s.dimension == null ? "" : s.dimension.toLowerCase(Locale.ROOT);
            boolean sameDim = bDim.isEmpty()
                    || (pDim.contains("nether") && bDim.contains("nether"))
                    || (pDim.contains("end") && bDim.contains("end"))
                    || (pDim.contains("overworld") && (bDim.contains("overworld") || bDim.equals("world")));
            if (sameDim) {
                double dx = mc.player.getX() - s.x;
                double dy = mc.player.getY() - s.y;
                double dz = mc.player.getZ() - s.z;
                int dist = (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
                return dist + "m";
            }
        }
        return "";
    }

    private static String fmt(int v) {
        return v >= 0 ? String.valueOf(v) : "-";
    }
}
