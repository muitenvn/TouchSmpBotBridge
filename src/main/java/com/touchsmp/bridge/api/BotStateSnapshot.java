package com.touchsmp.bridge.api;

import com.touchsmp.bridge.config.LangManager;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe cached state snapshot for a managed Bot instance.
 */
public class BotStateSnapshot {
    public volatile String runtimeStatus = "unknown";
    public volatile String username = "";
    public volatile float hp = -1f;
    public volatile float maxHp = 20f;
    public volatile int food = -1;
    public volatile int totemCount = -1;
    public volatile int gappleCount = -1;
    public volatile int pearls = -1;
    public volatile int pingMs = -1;
    public volatile boolean pvpMode = false;
    public volatile String pvpStyle = "full";
    public final Map<String, Boolean> pvpSkills = new ConcurrentHashMap<>();
    public volatile String activeTask = "";
    public volatile boolean hasPos = false;
    public volatile double x = 0.0;
    public volatile double y = 0.0;
    public volatile double z = 0.0;
    public volatile long lastUpdatedMs = 0L;

    public BotStateSnapshot(List<String> defaultSkills) {
        if (defaultSkills != null) {
            for (String s : defaultSkills) {
                pvpSkills.put(s.toLowerCase(Locale.ROOT), true);
            }
        }
    }

    public boolean isSkillEnabled(String skill) {
        return pvpSkills.getOrDefault(skill.toLowerCase(Locale.ROOT), true);
    }

    public String getEffectiveName(String fallbackName) {
        String u = username;
        if (u != null && !u.trim().isEmpty()) return u.trim();
        if (fallbackName != null && !fallbackName.trim().isEmpty()) return fallbackName.trim();
        return "HuyHoangVN";
    }

    public String getStatusBadge(LangManager lang, ApiState apiState, boolean onlineOnServer) {
        if (apiState == ApiState.AUTH_FAILED) return lang.get("status.auth-failed");
        if (apiState == ApiState.WAKING) return lang.get("status.waking");
        return switch (runtimeStatus.toLowerCase(Locale.ROOT)) {
            case "running" -> lang.get("status.running");
            case "initializing" -> lang.get("status.initializing");
            case "stopped" -> lang.get("status.stopped");
            default -> onlineOnServer ? lang.get("status.online-server") : lang.get("status.unsynced");
        };
    }

    public String buildSummary(LangManager lang, String fallbackName, ApiState apiState, boolean onlineOnServer) {
        String name = getEffectiveName(fallbackName);
        String statusBadge = getStatusBadge(lang, apiState, onlineOnServer);

        StringBuilder sb = new StringBuilder();
        sb.append(lang.get("status.summary-line1", "bot", name, "status", statusBadge)).append("\n");
        if (hp >= 0f) {
            String hpCol = hp <= 8f ? "&c" : (hp <= 14f ? "&e" : "&a");
            sb.append(lang.get("status.summary-hp",
                    "color", hpCol,
                    "hp", String.valueOf(Math.round(hp)),
                    "max_hp", String.valueOf(Math.round(maxHp))));
        } else {
            sb.append(lang.get("status.summary-hp-unknown"));
        }
        if (food >= 0) sb.append(lang.get("status.summary-food", "food", String.valueOf(food)));
        if (totemCount >= 0) sb.append(lang.get("status.summary-totem", "totem", String.valueOf(totemCount)));
        if (gappleCount >= 0) sb.append(lang.get("status.summary-gapple", "gapple", String.valueOf(gappleCount)));
        if (pearls >= 0) sb.append(lang.get("status.summary-pearls", "pearls", String.valueOf(pearls)));
        sb.append("\n").append(pvpMode ? lang.get("status.pvp-on") : lang.get("status.pvp-off"))
                .append(lang.get("status.summary-style", "style", pvpStyle.toUpperCase(Locale.ROOT)));
        if (pingMs >= 0) sb.append(lang.get("status.summary-ping", "ping", String.valueOf(pingMs)));
        if (hasPos) {
            sb.append("\n").append(lang.get("status.summary-pos",
                    "x", String.valueOf(Math.round(x)),
                    "y", String.valueOf(Math.round(y)),
                    "z", String.valueOf(Math.round(z))));
        }
        if (activeTask != null && !activeTask.isEmpty()) {
            sb.append("\n").append(lang.get("status.summary-task", "task", activeTask));
        }
        return sb.toString();
    }
}
