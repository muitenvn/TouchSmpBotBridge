package com.touchsmp.bridge.api;

import com.touchsmp.bridge.config.LangManager;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe cached state snapshot synchronized directly with muitenvn/b-tver telemetry schema.
 */
public class BotStateSnapshot {
    public volatile String runtimeStatus = "unknown";
    public volatile String username = "";
    public volatile boolean alive = false;
    public volatile float hp = -1f;
    public volatile float maxHp = 20f;
    public volatile int food = -1;
    public volatile int oxygen = -1;
    public volatile int totemCount = -1;
    public volatile int gappleCount = -1;
    public volatile int waterBuckets = -1;
    public volatile int pearls = -1;
    public volatile int crystals = -1;
    public volatile int obsidian = -1;
    public volatile int blocks = -1;
    public volatile int emptySlots = -1;
    public volatile int armorCount = -1;
    public volatile String heldItem = "";
    public volatile String dimension = "";
    public volatile int pingMs = -1;
    public volatile boolean pvpMode = false;
    public volatile String pvpStyle = "full";
    public final Map<String, Boolean> pvpSkills = new ConcurrentHashMap<>();
    public volatile String huntTarget = "";
    public volatile String bodyguardTarget = "";
    public volatile String activeTask = "";
    public final List<String> owners = new CopyOnWriteArrayList<>();
    public final List<String> activeBots = new CopyOnWriteArrayList<>();
    public volatile boolean hasPos = false;
    public volatile double x = 0.0;
    public volatile double y = 0.0;
    public volatile double z = 0.0;
    public volatile long lastUpdatedMs = 0L;

    public BotStateSnapshot(List<String> defaultSkills) {
        if (defaultSkills != null) {
            for (String s : defaultSkills) {
                pvpSkills.put(canonicalSkillKey(s), true);
            }
        }
    }

    /** Maps b-tver JSON key "bow" <-> config/Vietnamese alias "cung". */
    public static String canonicalSkillKey(String raw) {
        if (raw == null) return "";
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if (lower.equals("cung")) return "bow";
        return lower;
    }

    public boolean isSkillEnabled(String skill) {
        return pvpSkills.getOrDefault(canonicalSkillKey(skill), true);
    }

    public void setSkillEnabled(String skill, boolean enabled) {
        pvpSkills.put(canonicalSkillKey(skill), enabled);
    }

    public String getEffectiveName(String fallbackName) {
        String u = username;
        if (u != null && !u.trim().isEmpty()) return u.trim();
        if (fallbackName != null && !fallbackName.trim().isEmpty()) return fallbackName.trim();
        return "HuyHoangVN";
    }

    public String getStatusBadge(LangManager lang, ApiState apiState, boolean onlineOnServer) {
        if (apiState == ApiState.AUTH_FAILED) return lang.get("status.auth-failed");
        if (apiState == ApiState.INSTANCE_MISMATCH) return lang.get("status.instance-mismatch");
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
        if (armorCount >= 0) sb.append(lang.get("status.summary-armor", "armor", String.valueOf(armorCount)));

        if (totemCount >= 0 || gappleCount >= 0 || pearls >= 0 || crystals >= 0) {
            sb.append("\n");
            boolean first = true;
            if (totemCount >= 0) {
                sb.append(lang.get("status.summary-totem-item", "totem", String.valueOf(totemCount)));
                first = false;
            }
            if (gappleCount >= 0) {
                if (!first) sb.append(" &7| ");
                sb.append(lang.get("status.summary-gapple-item", "gapple", String.valueOf(gappleCount)));
                first = false;
            }
            if (pearls >= 0) {
                if (!first) sb.append(" &7| ");
                sb.append(lang.get("status.summary-pearls-item", "pearls", String.valueOf(pearls)));
                first = false;
            }
            if (crystals >= 0) {
                if (!first) sb.append(" &7| ");
                sb.append(lang.get("status.summary-crystals-item", "crystals", String.valueOf(crystals)));
            }
        }
        if (obsidian >= 0 || waterBuckets >= 0 || (heldItem != null && !heldItem.isEmpty())) {
            sb.append("\n");
            boolean first = true;
            if (obsidian >= 0) {
                sb.append(lang.get("status.summary-obs-item", "obsidian", String.valueOf(obsidian)));
                first = false;
            }
            if (waterBuckets >= 0) {
                if (!first) sb.append(" &7| ");
                sb.append(lang.get("status.summary-water-item", "water", String.valueOf(waterBuckets)));
                first = false;
            }
            if (heldItem != null && !heldItem.isEmpty()) {
                if (!first) sb.append(" &7| ");
                sb.append(lang.get("status.summary-held", "item", heldItem));
            }
        }

        sb.append("\n").append(pvpMode ? lang.get("status.pvp-on") : lang.get("status.pvp-off"))
                .append(lang.get("status.summary-style", "style", pvpStyle.toUpperCase(Locale.ROOT)));
        if (pingMs >= 0) sb.append(lang.get("status.summary-ping", "ping", String.valueOf(pingMs)));
        if (hasPos) {
            String dimSuffix = (dimension != null && !dimension.isEmpty()) ? (" (" + dimension + ")") : "";
            sb.append("\n").append(lang.get("status.summary-pos",
                    "x", String.valueOf(Math.round(x)),
                    "y", String.valueOf(Math.round(y)),
                    "z", String.valueOf(Math.round(z))))
                    .append("§7").append(dimSuffix);
        }
        if (bodyguardTarget != null && !bodyguardTarget.isEmpty()) {
            sb.append("\n").append(lang.get("status.summary-guard", "target", bodyguardTarget));
        }
        if (huntTarget != null && !huntTarget.isEmpty()) {
            sb.append("\n").append(lang.get("status.summary-hunt", "target", huntTarget));
        }
        if (activeTask != null && !activeTask.isEmpty()) {
            sb.append("\n").append(lang.get("status.summary-task", "task", activeTask));
        }
        return sb.toString();
    }
}
