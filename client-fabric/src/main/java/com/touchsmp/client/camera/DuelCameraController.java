package com.touchsmp.client.camera;

import com.touchsmp.client.config.ClientConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Detached cinematic duel camera: smooth 3/4 orbit between Bot 1 & Bot 2
 * with automatic attacker/victim POV cuts on heavy hits.
 */
public final class DuelCameraController {
    public static volatile boolean active = false;
    public static double camX;
    public static double camY;
    public static double camZ;
    public static float camYaw;
    public static float camPitch;

    private static boolean poseReady = false;
    private static final int MODE_WIDE = 0;
    private static final int MODE_POV_ATTACKER = 1;
    private static final int MODE_POV_VICTIM = 2;

    private static int currentMode = MODE_WIDE;
    private static String povAttackerName = "";
    private static String povVictimName = "";
    private static String povReason = "";
    private static long povSwitchMs = 0L;
    private static long povEndMs = 0L;
    private static long povCooldownUntilMs = 0L;

    private static int prevHurt1 = 0;
    private static int prevHurt2 = 0;
    private static float prevHp1 = -1f;
    private static float prevHp2 = -1f;
    private static float momentumScore = 0f;
    private static int comboCountBy1 = 0;
    private static int comboCountBy2 = 0;
    private static long lastHitBy1Ms = 0L;
    private static long lastHitBy2Ms = 0L;
    private static long crystalBurstUntilMs = 0L;
    private static int prevCrystalCount = -1;
    private static long farApartSinceMs = 0L;

    private static double orbitAngle = 0.0;
    private static double smoothedRadius = 7.5;
    private static double smoothedHeight = 3.2;
    private static Vec3d smoothedPos = null;
    private static Vec3d smoothedLook = null;
    private static long lastFrameNs = 0L;

    private DuelCameraController() {
    }

    public static boolean hasPose() {
        return poseReady;
    }

    public static void toggle(MinecraftClient mc) {
        setActive(!active, mc);
    }

    public static void setActive(boolean enabled, MinecraftClient mc) {
        active = enabled;
        poseReady = false;
        smoothedPos = null;
        smoothedLook = null;
        currentMode = MODE_WIDE;
        lastFrameNs = 0L;
        comboCountBy1 = 0;
        comboCountBy2 = 0;
        lastHitBy1Ms = 0L;
        lastHitBy2Ms = 0L;
        crystalBurstUntilMs = 0L;
        prevCrystalCount = -1;
        farApartSinceMs = 0L;
        momentumScore = 0f;
        if (mc != null && mc.player != null) {
            mc.player.sendMessage(Text.literal(enabled
                    ? "§e[Cam Kèo] §aĐã BẬT Camera điện ảnh (Phím V để tắt)."
                    : "§7[Cam Kèo] Đã TẮT Camera (trở về góc nhìn nhân vật)."), false);
        }
    }

    public static void onDisconnect() {
        active = false;
        poseReady = false;
        smoothedPos = null;
        smoothedLook = null;
        comboCountBy1 = 0;
        comboCountBy2 = 0;
        crystalBurstUntilMs = 0L;
        farApartSinceMs = 0L;
    }

    public static void onClientTick(MinecraftClient mc) {
        if (!active || mc == null || mc.world == null) return;
        String b1 = ClientConfig.get().primaryBot;
        String b2 = ClientConfig.get().getSecondaryBotName();
        PlayerEntity p1 = findPlayer(mc, b1);
        PlayerEntity p2 = findPlayer(mc, b2);
        if (p1 == null || p2 == null) return;

        long now = System.currentTimeMillis();
        float hpDrop1 = (prevHp1 > 0f) ? (prevHp1 - p1.getHealth()) : 0f;
        float hpDrop2 = (prevHp2 > 0f) ? (prevHp2 - p2.getHealth()) : 0f;
        boolean hit1 = p1.hurtTime > prevHurt1 + 2 || hpDrop1 > 1.5f;
        boolean hit2 = p2.hurtTime > prevHurt2 + 2 || hpDrop2 > 1.5f;
        prevHurt1 = p1.hurtTime;
        prevHurt2 = p2.hurtTime;
        prevHp1 = p1.getHealth();
        prevHp2 = p2.getHealth();

        // Detect nearby EndCrystal count drop (throttled to every 4 ticks to avoid scanning all world entities every tick)
        int curCrystals = Math.max(0, prevCrystalCount);
        if (mc.player == null || (mc.player.age & 3) == 0) {
            curCrystals = 0;
            Vec3d mid = p1.getPos().lerp(p2.getPos(), 0.5);
            for (net.minecraft.entity.Entity e : mc.world.getEntities()) {
                if (e instanceof net.minecraft.entity.decoration.EndCrystalEntity
                        && e.getPos().squaredDistanceTo(mid) <= 18.0 * 18.0) {
                    curCrystals++;
                }
            }
        }
        boolean crystalBurst = (prevCrystalCount > curCrystals && (hit1 || hit2))
                || (prevCrystalCount > 0 && (hpDrop1 >= 6.0f || hpDrop2 >= 6.0f));
        prevCrystalCount = curCrystals;
        if (crystalBurst) {
            crystalBurstUntilMs = now + 1800L;
        }

        if (hit1) {
            momentumScore = MathHelper.clamp(momentumScore - (hpDrop1 >= 6f ? 0.55f : 0.35f), -1f, 1f);
            comboCountBy2 = (now - lastHitBy2Ms <= 2600L) ? comboCountBy2 + 1 : 1;
            comboCountBy1 = 0;
            lastHitBy2Ms = now;
        }
        if (hit2) {
            momentumScore = MathHelper.clamp(momentumScore + (hpDrop2 >= 6f ? 0.55f : 0.35f), -1f, 1f);
            comboCountBy1 = (now - lastHitBy1Ms <= 2600L) ? comboCountBy1 + 1 : 1;
            comboCountBy2 = 0;
            lastHitBy1Ms = now;
        }
        if (now - lastHitBy1Ms > 3200L) comboCountBy1 = 0;
        if (now - lastHitBy2Ms > 3200L) comboCountBy2 = 0;
        momentumScore *= 0.96f;

        if ((now > povCooldownUntilMs || crystalBurst) && (hit1 || hit2)) {
            if (crystalBurst) {
                String atk = hpDrop2 >= hpDrop1 ? p1.getGameProfile().getName() : p2.getGameProfile().getName();
                String vic = hpDrop2 >= hpDrop1 ? p2.getGameProfile().getName() : p1.getGameProfile().getName();
                startPov(atk, vic, "NỔ / CRYSTAL", now);
            } else if (hit2 && !hit1) {
                String r = comboCountBy1 >= 2 ? ("COMBO x" + comboCountBy1) : "ĐÒN TRÚNG";
                startPov(p1.getGameProfile().getName(), p2.getGameProfile().getName(), r, now);
            } else if (hit1 && !hit2) {
                String r = comboCountBy2 >= 2 ? ("PHẢN x" + comboCountBy2) : "PHẢN ĐÒN";
                startPov(p2.getGameProfile().getName(), p1.getGameProfile().getName(), r, now);
            }
        }
        if (currentMode == MODE_POV_ATTACKER && now > povSwitchMs) {
            currentMode = MODE_POV_VICTIM;
        }
        if (currentMode != MODE_WIDE && now > povEndMs) {
            currentMode = MODE_WIDE;
        }
    }

    private static void startPov(String attacker, String victim, String reason, long now) {
        currentMode = MODE_POV_ATTACKER;
        povAttackerName = attacker;
        povVictimName = victim;
        povReason = reason;
        povSwitchMs = now + 1100L;
        povEndMs = now + 2200L;
        povCooldownUntilMs = now + 4500L;
    }

    public static void onRenderFrame(MinecraftClient mc) {
        if (!active || mc == null || mc.world == null) {
            poseReady = false;
            return;
        }
        PlayerEntity p1 = findPlayer(mc, ClientConfig.get().primaryBot);
        PlayerEntity p2 = findPlayer(mc, ClientConfig.get().getSecondaryBotName());
        if (p1 == null && p2 == null) {
            poseReady = false;
            return;
        }
        long nowNs = System.nanoTime();
        long nowMs = System.currentTimeMillis();
        double dt = lastFrameNs == 0L ? 0.016 : MathHelper.clamp((nowNs - lastFrameNs) / 1_000_000_000.0, 0.001, 0.08);
        lastFrameNs = nowNs;

        Vec3d targetPos;
        Vec3d targetLook;
        if (p1 != null && p2 != null) {
            Vec3d a = p1.getPos().add(0, 1.3, 0);
            Vec3d b = p2.getPos().add(0, 1.3, 0);
            double dist = a.distanceTo(b);
            if (dist > 22.0) {
                if (farApartSinceMs == 0L) farApartSinceMs = nowMs;
            } else {
                farApartSinceMs = 0L;
            }
            boolean reframeFar = farApartSinceMs > 0L && (nowMs - farApartSinceMs) > 2200L;

            if (currentMode != MODE_WIDE && !reframeFar) {
                PlayerEntity focus = currentMode == MODE_POV_ATTACKER ? findPlayer(mc, povAttackerName) : findPlayer(mc, povVictimName);
                PlayerEntity other = currentMode == MODE_POV_ATTACKER ? findPlayer(mc, povVictimName) : findPlayer(mc, povAttackerName);
                if (focus != null && other != null) {
                    Vec3d diff = other.getPos().subtract(focus.getPos());
                    Vec3d dir = diff.lengthSquared() > 1e-4 ? diff.normalize() : new Vec3d(1, 0, 0);
                    targetPos = focus.getPos().add(0, 2.2, 0).subtract(dir.multiply(3.8));
                    targetLook = other.getPos().add(0, 1.2, 0);
                } else {
                    targetPos = a.lerp(b, 0.5).add(Math.cos(orbitAngle) * 7.5, 3.2, Math.sin(orbitAngle) * 7.5);
                    targetLook = a.lerp(b, 0.5);
                }
            } else {
                Vec3d mid = a.lerp(b, 0.5);
                orbitAngle += dt * (reframeFar ? 0.34 : 0.22);
                double maxR = reframeFar ? 26.0 : 16.0;
                double wantedR = MathHelper.clamp(dist * (reframeFar ? 0.85 : 0.72) + 4.8, 5.8, maxR);
                double wantedH = MathHelper.clamp(2.4 + dist * (reframeFar ? 0.26 : 0.16), 2.5, reframeFar ? 11.5 : 6.2);
                smoothedRadius += (wantedR - smoothedRadius) * (1.0 - Math.exp(-3.0 * dt));
                smoothedHeight += (wantedH - smoothedHeight) * (1.0 - Math.exp(-3.0 * dt));
                targetPos = mid.add(Math.cos(orbitAngle) * smoothedRadius, smoothedHeight, Math.sin(orbitAngle) * smoothedRadius);
                targetLook = mid;
            }
        } else {
            farApartSinceMs = 0L;
            PlayerEntity solo = p1 != null ? p1 : p2;
            orbitAngle += dt * 0.25;
            Vec3d mid = solo.getPos().add(0, 1.3, 0);
            targetPos = mid.add(Math.cos(orbitAngle) * 6.5, 2.8, Math.sin(orbitAngle) * 6.5);
            targetLook = mid;
        }

        double alpha = 1.0 - Math.exp(-6.0 * dt);
        smoothedPos = (smoothedPos == null) ? targetPos : smoothedPos.lerp(targetPos, alpha);
        smoothedLook = (smoothedLook == null) ? targetLook : smoothedLook.lerp(targetLook, alpha);

        camX = smoothedPos.x;
        camY = smoothedPos.y;
        camZ = smoothedPos.z;
        Vec3d d = smoothedLook.subtract(smoothedPos);
        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
        camYaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        camPitch = (float) (-Math.toDegrees(Math.atan2(d.y, horiz)));
        poseReady = true;
    }

    public static void renderCinemaOverlay(DrawContext ctx) {
        if (!active) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.textRenderer == null) return;
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        long now = System.currentTimeMillis();

        // Subtle letterbox bars
        int barH = Math.max(14, sh / 26);
        ctx.fill(0, 0, sw, barH, 0xAA0A0D12);
        ctx.fill(0, sh - barH, sw, sh, 0xAA0A0D12);

        String b1 = ClientConfig.get().primaryBot;
        String b2 = ClientConfig.get().getSecondaryBotName();
        String label;
        int dotColor;
        if (now < crystalBurstUntilMs) {
            label = "● NỔ / CRYSTAL! " + (povAttackerName.isEmpty() ? "" : ("(" + povAttackerName + ")"));
            dotColor = 0xFFD946EF;
        } else if (currentMode == MODE_POV_ATTACKER) {
            label = "● POV " + povAttackerName + " | " + povReason;
            dotColor = 0xFF4ADE80;
        } else if (currentMode == MODE_POV_VICTIM) {
            label = "● POV " + povVictimName + " | CHỊU ĐÒN";
            dotColor = 0xFFF87171;
        } else if (farApartSinceMs > 0L && (now - farApartSinceMs) > 2200L) {
            label = "● CAM KÈO | Tự thu khung 2 bot xa";
            dotColor = 0xFF38BDF8;
        } else {
            label = "● CAM KÈO | Góc rộng 3/4 (Phím V tắt)";
            dotColor = 0xFFFBBF24;
        }
        TextRenderer tr = mc.textRenderer;
        int w = tr.getWidth(label) + 16;
        int x = (sw - w) / 2;
        int y = barH + 6;
        ctx.fill(x, y, x + w, y + 16, 0xCC11161F);
        ctx.fill(x, y, x + w, y + 1, dotColor);
        ctx.drawTextWithShadow(tr, Text.literal(label), x + 8, y + 4, 0xFFF1F5F9);

        // Advantage + combo readout above bottom letterbox
        String adv = "";
        if (momentumScore > 0.14f || comboCountBy1 >= 2) {
            adv = "Ưu thế: " + b1 + (comboCountBy1 >= 2 ? (" (x" + comboCountBy1 + ")") : "");
        } else if (momentumScore < -0.14f || comboCountBy2 >= 2) {
            adv = "Ưu thế: " + (b2.isEmpty() ? "B2" : b2) + (comboCountBy2 >= 2 ? (" (x" + comboCountBy2 + ")") : "");
        } else if (prevHp1 > 0f && prevHp2 > 0f) {
            if (prevHp1 > prevHp2 + 2.5f) adv = "Ưu thế: " + b1;
            else if (prevHp2 > prevHp1 + 2.5f) adv = "Ưu thế: " + (b2.isEmpty() ? "B2" : b2);
        }
        if (!adv.isEmpty()) {
            int aw = tr.getWidth(adv) + 14;
            int ax = (sw - aw) / 2;
            int ay = sh - barH - 18;
            ctx.fill(ax, ay, ax + aw, ay + 14, 0xBB0F172A);
            ctx.drawCenteredTextWithShadow(tr, adv, sw / 2, ay + 3, momentumScore >= 0f ? 0xFF86EFAC : 0xFFFCA5A5);
        }

        // Momentum bar at bottom bar
        int mW = Math.min(180, sw / 3);
        int mx = (sw - mW) / 2;
        int my = sh - barH / 2 - 2;
        ctx.fill(mx, my, mx + mW, my + 4, 0x66FFFFFF);
        int mid = mx + mW / 2;
        int fill = (int) (momentumScore * (mW / 2f));
        if (fill >= 0) ctx.fill(mid, my, mid + fill, my + 4, 0xFF4ADE80);
        else ctx.fill(mid + fill, my, mid, my + 4, 0xFFF87171);
    }

    private static PlayerEntity findPlayer(MinecraftClient mc, String name) {
        if (name == null || name.isBlank() || mc.world == null) return null;
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p.getGameProfile().getName().equalsIgnoreCase(name.trim())) {
                return p;
            }
        }
        return null;
    }
}
