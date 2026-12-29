package com.touchsmp.bridge.api;

import java.util.Locale;

/**
 * Represents one independent Bot backend host (separate RAM/CPU/URL/API key).
 * Supported types:
 *   - "render": sleeps when idle (~40s cold start), needs /api/mod/ping wake-up and longer timeouts/retries.
 *   - "standard": always-on host (VPS, Railway, Koyeb, Pterodactyl, Termux), fast timeouts, no sleep ping.
 */
public final class BotNode {
    public static final String TYPE_RENDER = "render";
    public static final String TYPE_STANDARD = "standard";

    private final String id;
    private final boolean enabled;
    private final String type;
    private final String instance;
    private final String label;
    private final String url;
    private final String botName;
    private final Boolean randomUsername;
    private final String version;
    private final boolean autoStart;
    private final boolean autoStop;
    private final boolean primaryFallback;

    public BotNode(
            String id,
            boolean enabled,
            String type,
            String label,
            String url,
            String botName,
            String version,
            boolean autoStart,
            boolean autoStop,
            boolean primaryFallback
    ) {
        this(id, enabled, type, "", label, url, botName, null, version, autoStart, autoStop, primaryFallback);
    }

    public BotNode(
            String id,
            boolean enabled,
            String type,
            String instance,
            String label,
            String url,
            String botName,
            Boolean randomUsername,
            String version,
            boolean autoStart,
            boolean autoStop,
            boolean primaryFallback
    ) {
        this.id = (id == null || id.isBlank()) ? "default" : id.trim();
        this.enabled = enabled;
        this.type = normalizeType(type);
        this.instance = normalizeInstance(instance);
        this.label = (label == null || label.isBlank())
                ? (isRender() ? "Render" : "Standard")
                : label.trim();
        this.url = url == null ? "" : url.trim();
        this.botName = (botName == null || botName.isBlank()) ? "HuyHoangVN" : botName.trim();
        this.randomUsername = randomUsername;
        this.version = version == null ? "" : version.trim();
        this.autoStart = autoStart;
        this.autoStop = autoStop;
        this.primaryFallback = primaryFallback;
    }

    public static String normalizeInstance(String raw) {
        if (raw == null) return "";
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    public static String normalizeType(String raw) {
        if (raw == null) return TYPE_RENDER;
        String t = raw.trim().toLowerCase(Locale.ROOT);
        if (t.equals("standard") || t.equals("normal") || t.equals("always-on")
                || t.equals("alwayson") || t.equals("vps") || t.equals("thuong")
                || t.equals("aistudio") || t.equals("ai-studio")) {
            return TYPE_STANDARD;
        }
        return TYPE_RENDER;
    }

    public String getId() { return id; }
    public boolean isEnabled() { return enabled; }
    public String getType() { return type; }
    public boolean isRender() { return TYPE_RENDER.equals(type); }
    public boolean isStandard() { return TYPE_STANDARD.equals(type); }
    public String getInstance() { return instance; }
    public boolean hasInstance() { return !instance.isEmpty(); }
    public String getLabel() { return label; }
    public String getUrl() { return url; }
    public String getBotName() { return botName; }
    public Boolean getRandomUsernameOverride() { return randomUsername; }
    public String getVersion() { return version; }
    public boolean isAutoStart() { return autoStart; }
    public boolean isAutoStop() { return autoStop; }
    public boolean isPrimaryFallback() { return primaryFallback; }

    public boolean hasValidUrl() {
        String u = url.toLowerCase(Locale.ROOT);
        return (u.startsWith("http://") || u.startsWith("https://"))
                && !u.contains("change_me");
    }

    public String getTypeBadge() {
        String base = isRender() ? "[Render]" : "[Thường]";
        return hasInstance() ? (base + "(@" + instance + ")") : base;
    }

    public String getInstanceBadge() {
        return hasInstance() ? ("@" + instance) : "";
    }

    public String getHostOnly() {
        if (url.isEmpty()) return "(empty)";
        String s = url;
        int scheme = s.indexOf("://");
        if (scheme >= 0) s = s.substring(scheme + 3);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        return s;
    }
}
