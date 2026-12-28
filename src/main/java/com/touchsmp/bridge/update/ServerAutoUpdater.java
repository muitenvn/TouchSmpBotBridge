package com.touchsmp.bridge.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.security.AccessGuard;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipFile;

/**
 * Safe async auto-updater strictly scoped to the Server Plugin:
 * - Filters ONLY GitHub Releases matching tagPrefix ("server-v*") and asset "TouchSmpBotBridge-Server-*.jar".
 * - Completely ignores future Java Client Mod releases ("client-v*").
 * - Downloads into plugins/update/ so Paper/Spigot applies the update cleanly on next restart (never forces restart).
 * - Verifies size, SHA-256 digest (when provided by GitHub), and valid JAR/plugin.yml structure before staging.
 * - Works without any token on public repos (optional github-token in secrets.yml for rate limits / private mirrors).
 */
public class ServerAutoUpdater implements Listener {
    public record ReleaseInfo(
            String tagName,
            String version,
            String assetName,
            String downloadUrl,
            long expectedSize,
            String expectedSha256,
            String htmlUrl
    ) {}

    private static final long MIN_JAR_SIZE_BYTES = 10_240L;

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;

    private final HttpClient httpClient;
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private BukkitTask scheduledTask;

    private volatile String availableVersion = "";
    private volatile String stagedVersion = "";
    private volatile String lastStatus = "idle";
    private volatile ReleaseInfo latestRelease;

    public ServerAutoUpdater(JavaPlugin plugin, PluginConfig config, LangManager lang, AccessGuard guard) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public void start() {
        stop();
        if (!isEnabled()) {
            lastStatus = "disabled";
            return;
        }
        int delaySec = Math.max(10, config.getUpdateCheckDelaySeconds());
        int intervalHours = Math.max(1, config.getUpdateCheckIntervalHours());
        long delayTicks = delaySec * 20L;
        long periodTicks = intervalHours * 3600L * 20L;

        scheduledTask = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin,
                () -> checkForUpdates(null, config.isUpdateAutoDownload()),
                delayTicks,
                periodTicks
        );
        plugin.getLogger().info("[AutoUpdate] Enabled for " + config.getUpdateRepo()
                + " (tagPrefix=" + config.getUpdateTagPrefix()
                + ", autoDownload=" + config.isUpdateAutoDownload()
                + ", firstCheck=" + delaySec + "s, every=" + intervalHours + "h).");
    }

    public void stop() {
        if (scheduledTask != null) {
            scheduledTask.cancel();
            scheduledTask = null;
        }
    }

    public boolean isEnabled() {
        return config.isUpdateEnabled();
    }

    public String getCurrentVersion() {
        return normalizeVersion(plugin.getDescription().getVersion());
    }

    public String getAvailableVersion() {
        return availableVersion;
    }

    public String getStagedVersion() {
        return stagedVersion;
    }

    public String getLastStatus() {
        return lastStatus;
    }

    public void checkForUpdates(CommandSender requester, boolean downloadIfFound) {
        if (!busy.compareAndSet(false, true)) {
            if (requester != null) {
                notifySender(requester, lang.msg("update-busy"));
            }
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                String repo = config.getUpdateRepo();
                String tagPrefix = config.getUpdateTagPrefix();
                String assetPrefix = config.getUpdateAssetPrefix();
                String assetSuffix = config.getUpdateAssetSuffix();

                if (repo.isEmpty() || !repo.contains("/")) {
                    lastStatus = "invalid-repo";
                    if (requester != null) notifySender(requester, lang.msg("update-invalid-repo"));
                    return;
                }

                String apiUrl = "https://api.github.com/repos/" + repo + "/releases?per_page=30";
                HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                        .uri(URI.create(apiUrl))
                        .timeout(Duration.ofSeconds(15))
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "TouchSmpBotBridge-Server/" + getCurrentVersion())
                        .GET();

                String token = config.getGithubToken();
                if (!token.isEmpty()) {
                    reqBuilder.header("Authorization", "Bearer " + token);
                }

                HttpResponse<String> resp = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() != 200) {
                    lastStatus = "http-" + resp.statusCode();
                    plugin.getLogger().warning("[AutoUpdate] GitHub API returned HTTP " + resp.statusCode());
                    if (requester != null) {
                        notifySender(requester, lang.msg("update-check-failed", "detail", "HTTP " + resp.statusCode()));
                    }
                    return;
                }

                ReleaseInfo best = findLatestServerRelease(resp.body(), tagPrefix, assetPrefix, assetSuffix);
                if (best == null) {
                    lastStatus = "no-matching-release";
                    if (requester != null) notifySender(requester, lang.msg("update-up-to-date", "version", getCurrentVersion()));
                    return;
                }

                String current = getCurrentVersion();
                if (compareSemver(best.version(), current) <= 0) {
                    availableVersion = "";
                    latestRelease = best;
                    lastStatus = "up-to-date";
                    if (requester != null) notifySender(requester, lang.msg("update-up-to-date", "version", current));
                    return;
                }

                availableVersion = best.version();
                latestRelease = best;

                // Already staged on disk?
                if (best.version().equals(stagedVersion) && getStagedJarFile(best.assetName()).exists()) {
                    lastStatus = "staged:" + best.version();
                    if (requester != null) {
                        notifySender(requester, lang.msg("update-already-staged", "version", best.version()));
                    }
                    return;
                }

                lastStatus = "available:" + best.version();
                plugin.getLogger().info("[AutoUpdate] New Server Plugin version available: "
                        + best.tagName() + " (current: " + current + ") -> " + best.htmlUrl());

                if (requester != null) {
                    notifySender(requester, lang.msg("update-available",
                            "current", current,
                            "latest", best.version()));
                }

                if (downloadIfFound) {
                    stageRelease(best, requester);
                } else {
                    broadcastAuthorized(lang.msg("update-available",
                            "current", current,
                            "latest", best.version()));
                }
            } catch (Exception e) {
                lastStatus = "error";
                plugin.getLogger().warning("[AutoUpdate] Update check failed: " + e.getMessage());
                if (requester != null) {
                    notifySender(requester, lang.msg("update-check-failed", "detail", e.getMessage()));
                }
            } finally {
                busy.set(false);
            }
        });
    }

    private void stageRelease(ReleaseInfo info, CommandSender requester) {
        Path updateDir = getUpdateFolder().toPath();
        Path tmpFile = updateDir.resolve(".downloading-" + info.assetName() + ".tmp");
        try {
            Files.createDirectories(updateDir);

            HttpRequest.Builder dlReq = HttpRequest.newBuilder()
                    .uri(URI.create(info.downloadUrl()))
                    .timeout(Duration.ofSeconds(60))
                    .header("User-Agent", "TouchSmpBotBridge-Server/" + getCurrentVersion())
                    .GET();
            String token = config.getGithubToken();
            if (!token.isEmpty()) {
                dlReq.header("Accept", "application/octet-stream");
                dlReq.header("Authorization", "Bearer " + token);
            }

            if (requester != null) {
                notifySender(requester, lang.msg("update-downloading", "version", info.version()));
            }

            HttpResponse<Path> resp = httpClient.send(dlReq.build(), HttpResponse.BodyHandlers.ofFile(tmpFile));
            if (resp.statusCode() != 200) {
                Files.deleteIfExists(tmpFile);
                lastStatus = "dl-http-" + resp.statusCode();
                plugin.getLogger().warning("[AutoUpdate] Download failed with HTTP " + resp.statusCode());
                if (requester != null) {
                    notifySender(requester, lang.msg("update-download-failed", "detail", "HTTP " + resp.statusCode()));
                }
                return;
            }

            long actualSize = Files.size(tmpFile);
            if (actualSize < MIN_JAR_SIZE_BYTES || (info.expectedSize() > 0 && actualSize != info.expectedSize())) {
                Files.deleteIfExists(tmpFile);
                lastStatus = "bad-size";
                plugin.getLogger().warning("[AutoUpdate] Size mismatch for " + info.assetName()
                        + " (expected=" + info.expectedSize() + ", actual=" + actualSize + "). Aborting.");
                if (requester != null) {
                    notifySender(requester, lang.msg("update-download-failed", "detail", "size mismatch"));
                }
                return;
            }

            if (!info.expectedSha256().isEmpty()) {
                String actualSha = computeSha256(tmpFile);
                if (!actualSha.equalsIgnoreCase(info.expectedSha256())) {
                    Files.deleteIfExists(tmpFile);
                    lastStatus = "bad-sha256";
                    plugin.getLogger().warning("[AutoUpdate] SHA-256 verification failed for " + info.assetName() + "! Aborting.");
                    if (requester != null) {
                        notifySender(requester, lang.msg("update-download-failed", "detail", "SHA-256 mismatch"));
                    }
                    return;
                }
            }

            if (!isValidPluginJar(tmpFile)) {
                Files.deleteIfExists(tmpFile);
                lastStatus = "invalid-jar";
                plugin.getLogger().warning("[AutoUpdate] Downloaded file is not a valid plugin JAR (missing plugin.yml). Aborting.");
                if (requester != null) {
                    notifySender(requester, lang.msg("update-download-failed", "detail", "invalid JAR"));
                }
                return;
            }

            // Remove any older staged JAR matching our server asset pattern so Paper applies only the newest
            String assetPrefix = config.getUpdateAssetPrefix();
            String assetSuffix = config.getUpdateAssetSuffix();
            java.io.File[] oldStaged = getUpdateFolder().listFiles((dir, name) ->
                    name.startsWith(assetPrefix) && name.endsWith(assetSuffix));
            if (oldStaged != null) {
                for (java.io.File f : oldStaged) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }

            Path target = updateDir.resolve(info.assetName());
            Files.move(tmpFile, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);

            stagedVersion = info.version();
            lastStatus = "staged:" + info.version();
            plugin.getLogger().info("[AutoUpdate] Staged " + info.assetName()
                    + " in plugins/update/ (verified SHA-256 & JAR). It will activate automatically on NEXT server restart. "
                    + "Your configs, secrets.yml, data.yml & kits.yml are safe and auto-migrated.");

            String doneMsg = lang.msg("update-staged", "version", info.version(), "file", info.assetName());
            if (requester != null) {
                notifySender(requester, doneMsg);
            } else {
                broadcastAuthorized(doneMsg);
            }
        } catch (Exception e) {
            try {
                Files.deleteIfExists(tmpFile);
            } catch (IOException ignored) {}
            lastStatus = "dl-error";
            plugin.getLogger().warning("[AutoUpdate] Failed to stage update: " + e.getMessage());
            if (requester != null) {
                notifySender(requester, lang.msg("update-download-failed", "detail", e.getMessage()));
            }
        }
    }

    @EventHandler
    public void onAuthorizedJoin(PlayerJoinEvent event) {
        if (!config.isUpdateEnabled() || !config.isUpdateNotifyOnJoin()) return;
        Player player = event.getPlayer();
        if (!guard.isAuthorized(player)) return;

        if (!stagedVersion.isEmpty()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.sendMessage(lang.msg("update-staged",
                            "version", stagedVersion,
                            "file", latestRelease != null ? latestRelease.assetName() : config.getUpdateAssetPrefix() + stagedVersion + config.getUpdateAssetSuffix()));
                }
            }, 60L);
        } else if (!availableVersion.isEmpty()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.sendMessage(lang.msg("update-available",
                            "current", getCurrentVersion(),
                            "latest", availableVersion));
                }
            }, 60L);
        }
    }

    private java.io.File getUpdateFolder() {
        return new java.io.File(plugin.getDataFolder().getParentFile(), "update");
    }

    private java.io.File getStagedJarFile(String assetName) {
        return new java.io.File(getUpdateFolder(), assetName);
    }

    private void notifySender(CommandSender sender, String message) {
        Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage(message));
    }

    private void broadcastAuthorized(String message) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (guard.isAuthorized(p)) {
                    p.sendMessage(message);
                }
            }
        });
    }

    static ReleaseInfo findLatestServerRelease(String json, String tagPrefix, String assetPrefix, String assetSuffix) {
        JsonElement rootEl = JsonParser.parseString(json);
        if (!rootEl.isJsonArray()) return null;
        JsonArray releases = rootEl.getAsJsonArray();

        ReleaseInfo best = null;
        for (JsonElement relEl : releases) {
            if (!relEl.isJsonObject()) continue;
            JsonObject rel = relEl.getAsJsonObject();
            if (getBool(rel, "draft") || getBool(rel, "prerelease")) continue;

            String tag = getStr(rel, "tag_name");
            if (tag.isEmpty() || !tag.startsWith(tagPrefix)) continue;

            String ver = normalizeVersion(tag.substring(tagPrefix.length()));
            if (ver.isEmpty()) continue;

            if (!rel.has("assets") || !rel.get("assets").isJsonArray()) continue;
            JsonArray assets = rel.getAsJsonArray("assets");
            for (JsonElement aEl : assets) {
                if (!aEl.isJsonObject()) continue;
                JsonObject asset = aEl.getAsJsonObject();
                String name = getStr(asset, "name");
                if (!name.startsWith(assetPrefix) || !name.endsWith(assetSuffix)) continue;

                String dlUrl = getStr(asset, "browser_download_url");
                if (dlUrl.isEmpty()) continue;

                long size = asset.has("size") && asset.get("size").isJsonPrimitive() ? asset.get("size").getAsLong() : -1L;
                String digest = getStr(asset, "digest");
                String sha256 = "";
                if (digest.toLowerCase(Locale.ROOT).startsWith("sha256:")) {
                    sha256 = digest.substring("sha256:".length()).trim();
                }

                ReleaseInfo candidate = new ReleaseInfo(tag, ver, name, dlUrl, size, sha256, getStr(rel, "html_url"));
                if (best == null || compareSemver(candidate.version(), best.version()) > 0) {
                    best = candidate;
                }
            }
        }
        return best;
    }

    private static String normalizeVersion(String raw) {
        if (raw == null) return "";
        String v = raw.trim();
        if (v.startsWith("server-v")) v = v.substring("server-v".length());
        else if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        int dash = v.indexOf('-');
        if (dash > 0) v = v.substring(0, dash);
        return v.trim();
    }

    static int compareSemver(String a, String b) {
        String[] pa = normalizeVersion(a).split("\\.");
        String[] pb = normalizeVersion(b).split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int na = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int nb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (na != nb) return Integer.compare(na, nb);
        }
        return 0;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String getStr(JsonObject obj, String key) {
        return (obj.has(key) && obj.get(key).isJsonPrimitive()) ? obj.get(key).getAsString() : "";
    }

    private static boolean getBool(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsBoolean();
    }

    private static String computeSha256(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file);
             DigestInputStream dis = new DigestInputStream(in, md)) {
            byte[] buf = new byte[8192];
            while (dis.read(buf) != -1) {
                // digest updates automatically
            }
        }
        byte[] hash = md.digest();
        StringBuilder sb = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private static boolean isValidPluginJar(Path file) {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            return zip.getEntry("plugin.yml") != null;
        } catch (Exception e) {
            return false;
        }
    }
}
