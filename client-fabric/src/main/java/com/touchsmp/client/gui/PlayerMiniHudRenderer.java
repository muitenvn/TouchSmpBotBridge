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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Compact mobile/PojavLauncher-friendly player Mini-HUD (no F3 needed!).
 * Shows coords + compass direction, FPS/Ping, personal supplies, and low durability alerts.
 */
public final class PlayerMiniHudRenderer {
    private PlayerMiniHudRenderer() {
    }

    public static void render(DrawContext ctx) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.showPlayerMiniHud) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null || mc.options.hudHidden || mc.currentScreen != null) {
            return;
        }

        PlayerEntity p = mc.player;
        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();

        List<String> lines = new ArrayList<>();
        if (cfg.miniHudCoords) {
            String dir = compassShort(p.getYaw());
            String dim = shortDim(mc);
            lines.add(String.format(Locale.ROOT, "§b%s §f%.0f %.0f %.0f §e[%s]", dim, p.getX(), p.getY(), p.getZ(), dir));
        }
        if (cfg.miniHudPerf) {
            int fps = mc.getCurrentFps();
            int ping = getPlayerPing(mc);
            String pingTxt = ping >= 0 ? (ping + "ms") : "--";
            String fpsCol = fps >= 50 ? "§a" : (fps >= 25 ? "§e" : "§c");
            lines.add(fpsCol + fps + " FPS §7| §b" + pingTxt);
        }
        if (cfg.miniHudSupplies) {
            int totems = countItem(p, Items.TOTEM_OF_UNDYING);
            int gapples = countItem(p, Items.GOLDEN_APPLE) + countItem(p, Items.ENCHANTED_GOLDEN_APPLE);
            int rockets = countItem(p, Items.FIREWORK_ROCKET);
            int pearls = countItem(p, Items.ENDER_PEARL);
            lines.add("§6T:" + totems + " §eG:" + gapples + " §dEp:" + pearls + " §fFw:" + rockets);
        }
        if (cfg.miniHudDurability) {
            String warn = lowestDurabilityWarning(p);
            if (!warn.isEmpty()) {
                lines.add(warn);
            }
        }
        if (lines.isEmpty()) return;

        int maxW = 0;
        for (String line : lines) {
            maxW = Math.max(maxW, tr.getWidth(line));
        }
        int padX = 5;
        int padY = 4;
        int lineH = 10;
        int boxW = Math.min(sw - 12, maxW + padX * 2 + 2);
        int boxH = lines.size() * lineH + padY * 2 - 1;

        int x = sw - boxW - 6;
        int y = sh - boxH - (sw < 360 ? 54 : 36);
        if (y < 6) y = 6;

        int bg = UiTheme.hudBg(cfg.hudOpacity);
        int br = UiTheme.hudBorder();
        ctx.fill(x, y, x + boxW, y + boxH, bg);
        ctx.fill(x, y, x + boxW, y + 1, br);
        ctx.fill(x, y + boxH - 1, x + boxW, y + boxH, br);
        ctx.fill(x, y, x + 1, y + boxH, br);
        ctx.fill(x + boxW - 1, y, x + boxW, y + boxH, br);
        ctx.fill(x + 1, y + 1, x + 3, y + boxH - 1, UiTheme.hudAccent());

        for (int i = 0; i < lines.size(); i++) {
            ctx.drawTextWithShadow(tr, tr.trimToWidth(lines.get(i), boxW - 8), x + padX + 1, y + padY + i * lineH, UiTheme.textPrimary());
        }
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
        String path = mc.world.getRegistryKey().getValue().getPath().toLowerCase(Locale.ROOT);
        if (path.contains("nether")) return "Nether";
        if (path.contains("end")) return "End";
        return "OW";
    }

    private static int getPlayerPing(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null || mc.player == null) return -1;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? -1 : e.getLatency();
    }

    private static int countItem(PlayerEntity p, net.minecraft.item.Item item) {
        int total = 0;
        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack st = p.getInventory().getStack(i);
            if (!st.isEmpty() && st.isOf(item)) total += st.getCount();
        }
        return total;
    }

    private static String lowestDurabilityWarning(PlayerEntity p) {
        EquipmentSlot[] slots = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND
        };
        String[] labels = {"Mũ", "Áo", "Quần", "Giày", "Tay"};
        int worstPct = 101;
        String worstLabel = "";
        int worstLeft = 0;
        for (int i = 0; i < slots.length; i++) {
            ItemStack st = p.getEquippedStack(slots[i]);
            if (st.isEmpty() || !st.isDamageable()) continue;
            int max = st.getMaxDamage();
            if (max <= 0) continue;
            int left = Math.max(0, max - st.getDamage());
            int pct = (int) Math.round((left * 100.0) / max);
            if (pct <= 22 && pct < worstPct) {
                worstPct = pct;
                worstLabel = labels[i];
                worstLeft = left;
            }
        }
        if (worstLabel.isEmpty()) return "";
        return "§c⚠ " + worstLabel + ": " + worstLeft + " (" + worstPct + "%)";
    }
}
