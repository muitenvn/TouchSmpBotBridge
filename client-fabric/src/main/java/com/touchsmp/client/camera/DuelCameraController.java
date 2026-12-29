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
    }

    public static void onClientTick(MinecraftClient mc) {
        if (!active || mc == null || mc.world == null) return;
        String b1 = ClientConfig.get().primaryBot;
        String b2 = ClientConfig.get().secondaryBot;
        PlayerEntity p1 = findPlayer(mc, b1);
        PlayerEntity p2 = findPlayer(mc, b2);
        if (p1 == null || p2 == null) return;

        long now = System.currentTimeMillis();
        boolean hit1 = p1.hurtTime > prevHurt1 + 2 || (prevHp1 > 0 && p1.getHealth() < prevHp1 - 1.5f);
        boolean hit2 = p2.hurtTime > prevHurt2 + 2 || (prevHp2 > 0 && p2.getHealth() < prevHp2 - 1.5f);
        prevHurt1 = p1.hurtTime;
        prevHurt2 = p2.hurtTime;
        prevHp1 = p1.getHealth();
        prevHp2 = p2.getHealth();

        if (hit1) momentumScore = MathHelper.clamp(momentumScore - 0.35f, -1f, 1f);
        if (hit2) momentumScore = MathHelper.clamp(momentumScore + 0.35f, -1f, 1f);
        momentumScore *= 0.96f;

        if (now > povCooldownUntilMs && (hit1 || hit2)) {
            if (hit2 && !hit1) {
                startPov(p1.getGameProfile().getName(), p2.getGameProfile().getName(), "COMBO", now);
            } else if (hit1 && !hit2) {
                startPov(p2.getGameProfile().getName(), p1.getGameProfile().getName(), "PHẢN ĐÒN", now);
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
        PlayerEntity p2 = findPlayer(mc, ClientConfig.get().secondaryBot);
        if (p1 == null && p2 == null) {
            poseReady = false;
            return;
        }
        long nowNs = System.nanoTime();
        double dt = lastFrameNs == 0L ? 0.016 : MathHelper.clamp((nowNs - lastFrameNs) / 1_000_000_000.0, 0.001, 0.08);
        lastFrameNs = nowNs;

        Vec3d targetPos;
        Vec3d targetLook;
        if (p1 != null && p2 != null) {
            Vec3d a = p1.getPos().add(0, 1.3, 0);
            Vec3d b = p2.getPos().add(0, 1.3, 0);
            if (currentMode != MODE_WIDE) {
                PlayerEntity focus = currentMode == MODE_POV_ATTACKER ? findPlayer(mc, povAttackerName) : findPlayer(mc, povVictimName);
                PlayerEntity other = currentMode == MODE_POV_ATTACKER ? findPlayer(mc, povVictimName) : findPlayer(mc, povAttackerName);
                if (focus != null && other != null) {
                    Vec3d dir = other.getPos().subtract(focus.getPos()).normalize();
                    targetPos = focus.getPos().add(0, 2.2, 0).subtract(dir.multiply(3.8));
                    targetLook = other.getPos().add(0, 1.2, 0);
                } else {
                    targetPos = a.lerp(b, 0.5).add(Math.cos(orbitAngle) * 7.5, 3.2, Math.sin(orbitAngle) * 7.5);
                    targetLook = a.lerp(b, 0.5);
                }
            } else {
                Vec3d mid = a.lerp(b, 0.5);
                double dist = a.distanceTo(b);
                orbitAngle += dt * 0.22;
                double wantedR = MathHelper.clamp(dist * 0.72 + 4.8, 5.8, 16.0);
                double wantedH = MathHelper.clamp(2.4 + dist * 0.16, 2.5, 6.2);
                smoothedRadius += (wantedR - smoothedRadius) * (1.0 - Math.exp(-3.0 * dt));
                smoothedHeight += (wantedH - smoothedHeight) * (1.0 - Math.exp(-3.0 * dt));
                targetPos = mid.add(Math.cos(orbitAngle) * smoothedRadius, smoothedHeight, Math.sin(orbitAngle) * smoothedRadius);
                targetLook = mid;
            }
        } else {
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

        // Subtle letterbox bars
        int barH = Math.max(14, sh / 26);
        ctx.fill(0, 0, sw, barH, 0xAA0A0D12);
        ctx.fill(0, sh - barH, sw, sh, 0xAA0A0D12);

        String label;
        int dotColor;
        if (currentMode == MODE_POV_ATTACKER) {
            label = "● POV " + povAttackerName + " | " + povReason;
            dotColor = 0xFF4ADE80;
        } else if (currentMode == MODE_POV_VICTIM) {
            label = "● POV " + povVictimName + " | CHỊU ĐÒN";
            dotColor = 0xFFF87171;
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
