package com.touchsmp.client.gui;

import com.touchsmp.client.config.ClientConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.Locale;

/**
 * Zero-allocation, throttled mobile/PojavLauncher player Mini-HUD (no F3 needed!).
 * Caches inventory counts, durability, ping, coords, and text widths every 500ms (2x/sec)
 * instead of scanning 200+ ItemStacks on every render frame — eliminating FPS drops!
 */
public final class PlayerMiniHudRenderer {
    private static final EquipmentSlot[] EQ_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND
    };
    private static final String[] EQ_LABELS = {"Mũ", "Áo", "Quần", "Giày", "Tay"};

    private static long lastRefreshMs = 0L;
    private static int cachedSw = -1;
    private static int cachedSh = -1;
    private static int cachedTheme = -1;
    private static String[] cachedLines = new String[0];
    private static int cachedBoxW = 0;
    private static int cachedBoxH = 0;

    private PlayerMiniHudRenderer() {
    }

    public static void render(DrawContext ctx) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.showPlayerMiniHud) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null || mc.options.hudHidden || mc.currentScreen != null) {
            return;
        }

        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        long now = System.currentTimeMillis();
        int theme = UiTheme.idx();

        if (now - lastRefreshMs >= 500L || sw != cachedSw || sh != cachedSh || theme != cachedTheme) {
            lastRefreshMs = now;
            cachedSw = sw;
            cachedSh = sh;
            cachedTheme = theme;
            rebuildCache(mc, cfg, sw);
        }

        String[] lines = cachedLines;
        if (lines.length == 0) return;

        int padX = 5;
        int padY = 4;
        int lineH = 10;
        int x = sw - cachedBoxW - 6;
        int y = sh - cachedBoxH - (sw < 360 ? 54 : 36);
        if (y < 6) y = 6;

        // Crisp 3-fill panel (minimal GL draw calls for PojavLauncher!)
        int bg = UiTheme.hudBg(cfg.hudOpacity);
        int br = UiTheme.hudBorder();
        ctx.fill(x - 1, y - 1, x + cachedBoxW + 1, y + cachedBoxH + 1, br);
        ctx.fill(x, y, x + cachedBoxW, y + cachedBoxH, bg);
        ctx.fill(x, y, x + 2, y + cachedBoxH, UiTheme.hudAccent());

        TextRenderer tr = mc.textRenderer;
        int textColor = UiTheme.textPrimary();
        for (int i = 0; i < lines.length; i++) {
            ctx.drawTextWithShadow(tr, lines[i], x + padX + 1, y + padY + i * lineH, textColor);
        }
    }

    private static void rebuildCache(MinecraftClient mc, ClientConfig cfg, int sw) {
        PlayerEntity p = mc.player;
        TextRenderer tr = mc.textRenderer;

        String[] tmp = new String[4];
        int count = 0;

        if (cfg.miniHudCoords) {
            String dir = compassShort(p.getYaw());
            String dim = shortDim(mc);
            tmp[count++] = String.format(Locale.ROOT, "§b%s §f%.0f %.0f %.0f §e[%s]", dim, p.getX(), p.getY(), p.getZ(), dir);
        }
        if (cfg.miniHudPerf) {
            int fps = mc.getCurrentFps();
            int ping = getPlayerPing(mc);
            String pingTxt = ping >= 0 ? (ping + "ms") : "--";
            String fpsCol = fps >= 50 ? "§a" : (fps >= 25 ? "§e" : "§c");
            tmp[count++] = fpsCol + fps + " FPS §7| §b" + pingTxt;
        }
        if (cfg.miniHudSupplies) {
            // Single inventory pass instead of 5 full scans!
            int totems = 0, gapples = 0, rockets = 0, pearls = 0;
            int invSize = p.getInventory().size();
            for (int i = 0; i < invSize; i++) {
                ItemStack st = p.getInventory().getStack(i);
                if (st.isEmpty()) continue;
                var item = st.getItem();
                if (item == Items.TOTEM_OF_UNDYING) totems += st.getCount();
                else if (item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE) gapples += st.getCount();
                else if (item == Items.FIREWORK_ROCKET) rockets += st.getCount();
                else if (item == Items.ENDER_PEARL) pearls += st.getCount();
            }
            tmp[count++] = "§6T:" + totems + " §eG:" + gapples + " §dEp:" + pearls + " §fFw:" + rockets;
        }
        if (cfg.miniHudDurability) {
            String warn = lowestDurabilityWarning(p);
            if (!warn.isEmpty()) {
                tmp[count++] = warn;
            }
        }

        if (count == 0) {
            cachedLines = new String[0];
            cachedBoxW = 0;
            cachedBoxH = 0;
            return;
        }

        int maxW = 0;
        for (int i = 0; i < count; i++) {
            int w = tr.getWidth(tmp[i]);
            if (w > maxW) maxW = w;
        }
        int boxW = Math.min(sw - 12, maxW + 12);
        String[] finalLines = new String[count];
        for (int i = 0; i < count; i++) {
            finalLines[i] = tr.trimToWidth(tmp[i], boxW - 8);
        }
        cachedLines = finalLines;
        cachedBoxW = boxW;
        cachedBoxH = count * 10 + 7;
    }

    public static String compassShort(float yaw) {
        float y = ((yaw % 360f) + 360f) % 360f;
        if (y >= 337.5f || y < 22.5f) return "N";
        if (y < 67.5f) return "TN";
        if (y < 112.5f) return "T";
        if (y < 157.5f) return "TB";
        if (y < 202.5f) return "B";
        if (y < 247.5f) return "ĐB";
        if (y < 292.5f) return "Đ";
        return "ĐN";
    }

    public static String compassVi(double dx, double dz) {
        double deg = Math.toDegrees(Math.atan2(dz, dx));
        if (deg >= -22.5 && deg < 22.5) return "Đông";
        if (deg < 67.5 && deg >= 22.5) return "Đông Nam";
        if (deg < 112.5 && deg >= 67.5) return "Nam";
        if (deg < 157.5 && deg >= 112.5) return "Tây Nam";
        if (deg >= 157.5 || deg < -157.5) return "Tây";
        if (deg >= -157.5 && deg < -112.5) return "Tây Bắc";
        if (deg >= -112.5 && deg < -67.5) return "Bắc";
        return "Đông Bắc";
    }

    public static String shortDim(MinecraftClient mc) {
        if (mc == null || mc.world == null) return "OW";
        String path = mc.world.getRegistryKey().getValue().getPath();
        if (path.contains("nether")) return "Nether";
        if (path.contains("end")) return "End";
        return "OW";
    }

    private static int getPlayerPing(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null || mc.player == null) return -1;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? -1 : e.getLatency();
    }

    private static String lowestDurabilityWarning(PlayerEntity p) {
        int worstPct = 101;
        String worstLabel = "";
        int worstLeft = 0;
        for (int i = 0; i < EQ_SLOTS.length; i++) {
            ItemStack st = p.getEquippedStack(EQ_SLOTS[i]);
            if (st.isEmpty() || !st.isDamageable()) continue;
            int max = st.getMaxDamage();
            if (max <= 0) continue;
            int left = Math.max(0, max - st.getDamage());
            int pct = (left * 100) / max;
            if (pct <= 22 && pct < worstPct) {
                worstPct = pct;
                worstLabel = EQ_LABELS[i];
                worstLeft = left;
            }
        }
        if (worstLabel.isEmpty()) return "";
        return "§c⚠ " + worstLabel + ": " + worstLeft + " (" + worstPct + "%)";
    }
}
