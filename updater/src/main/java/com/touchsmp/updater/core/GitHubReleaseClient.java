package com.touchsmp.updater.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.touchsmp.updater.config.UpdaterConfig;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight GitHub Releases client using JDK 17 HttpClient (zero extra dependencies).
 * Fetches /releases?per_page=30 ONCE per repo per cycle so tracking multiple plugins
 * inside one monorepo only consumes 1 API call.
 */
public class GitHubReleaseClient {
    public record ReleaseAsset(String name, String downloadUrl, long size, String sha256) {}
    public record ReleaseInfo(String tagName, String version, boolean draft, boolean prerelease, List<ReleaseAsset> assets) {}

    private final UpdaterConfig config;
    private volatile HttpClient http;

    public GitHubReleaseClient(UpdaterConfig config) {
        this.config = config;
        rebuild();
    }

    public void rebuild() {
        this.http = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(config.getApiTimeoutSeconds()))
                .build();
    }

    public List<ReleaseInfo> fetchReleases(String repo) throws IOException, InterruptedException {
        if (repo == null || !repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
            throw new IOException("Invalid repo format: " + repo);
        }
        String url = "https://api.github.com/repos/" + repo + "/releases?per_page=100";
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(url))
                .GET()
                .timeout(Duration.ofSeconds(config.getApiTimeoutSeconds()))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TouchSmpAutoUpdater/1.1.0")
                .header("X-GitHub-Api-Version", "2022-11-28");
        String tok = config.getGithubToken();
        if (!tok.isEmpty()) {
            req.header("Authorization", "Bearer " + tok);
        }

        HttpResponse<String> resp = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IOException("HTTP " + resp.statusCode() + " from GitHub API");
        }

        JsonArray arr = JsonParser.parseString(resp.body()).getAsJsonArray();
        List<ReleaseInfo> out = new ArrayList<>();
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) continue;
            JsonObject obj = el.getAsJsonObject();
            String tag = str(obj, "tag_name");
            boolean draft = bool(obj, "draft");
            boolean pre = bool(obj, "prerelease");
            List<ReleaseAsset> assets = new ArrayList<>();
            if (obj.has("assets") && obj.get("assets").isJsonArray()) {
                for (JsonElement aEl : obj.getAsJsonArray("assets")) {
                    if (!aEl.isJsonObject()) continue;
                    JsonObject a = aEl.getAsJsonObject();
                    String name = str(a, "name");
                    String dl = str(a, "browser_download_url");
                    long size = a.has("size") && !a.get("size").isJsonNull() ? a.get("size").getAsLong() : -1L;
                    String digest = str(a, "digest");
                    String sha256 = "";
                    if (digest.toLowerCase(Locale.ROOT).startsWith("sha256:")) {
                        sha256 = digest.substring("sha256:".length()).trim().toLowerCase(Locale.ROOT);
                    }
                    if (!name.isEmpty() && !dl.isEmpty()) {
                        assets.add(new ReleaseAsset(name, dl, size, sha256));
                    }
                }
            }
            out.add(new ReleaseInfo(tag, tag, draft, pre, assets));
        }
        return out;
    }

    public void downloadAndVerify(ReleaseAsset asset, Path dest) throws IOException, InterruptedException {
        Files.createDirectories(dest.getParent());
        Path tmp = dest.resolveSibling(dest.getFileName().toString() + ".part");
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(asset.downloadUrl()))
                .GET()
                .timeout(Duration.ofSeconds(config.getDownloadTimeoutSeconds()))
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "TouchSmpAutoUpdater/1.1.0");
        String tok = config.getGithubToken();
        if (!tok.isEmpty()) {
            req.header("Authorization", "Bearer " + tok);
        }

        HttpResponse<InputStream> resp = http.send(req.build(), HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() != 200) {
            throw new IOException("Download failed HTTP " + resp.statusCode());
        }
        try (InputStream in = resp.body()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        }

        long actualSize = Files.size(tmp);
        if (actualSize < 1024) {
            Files.deleteIfExists(tmp);
            throw new IOException("Downloaded file too small (" + actualSize + " bytes)");
        }
        if (asset.size() > 0 && actualSize != asset.size()) {
            Files.deleteIfExists(tmp);
            throw new IOException("Size mismatch: expected " + asset.size() + ", got " + actualSize);
        }
        if (!asset.sha256().isEmpty()) {
            String actualHash = sha256Hex(tmp);
            if (!actualHash.equalsIgnoreCase(asset.sha256())) {
                Files.deleteIfExists(tmp);
                throw new IOException("SHA-256 mismatch for " + asset.name());
            }
        }
        Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
    }

    public static String sha256Hex(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("SHA-256 calculation failed: " + e.getMessage(), e);
        }
    }

    public static int compareVersions(String a, String b) {
        String[] pa = cleanVersion(a).split("\\.");
        String[] pb = cleanVersion(b).split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int na = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int nb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (na != nb) return Integer.compare(na, nb);
        }
        return 0;
    }

    public static String cleanVersion(String v) {
        if (v == null) return "0";
        String s = v.trim();
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        return s.replaceAll("[^0-9.]", "");
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String str(JsonObject o, String k) {
        return (o.has(k) && !o.get(k).isJsonNull()) ? o.get(k).getAsString() : "";
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() && o.get(k).getAsBoolean();
    }
}
