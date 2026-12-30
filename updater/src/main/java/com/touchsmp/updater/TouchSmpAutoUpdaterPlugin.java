package com.touchsmp.updater;

import com.touchsmp.updater.command.UpdaterCommand;
import com.touchsmp.updater.config.LangManager;
import com.touchsmp.updater.config.UpdaterConfig;
import com.touchsmp.updater.core.GitHubReleaseClient;
import com.touchsmp.updater.core.PluginInstaller;
import com.touchsmp.updater.model.UpdateTarget;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Standalone GitHub Releases auto-updater for TouchSMP server plugins.
 * Manages TouchSmpBotBridge, TouchSmpBedrockUI (+ companion .mcpack), TouchSmpOptimizer,
 * any future YAML-configured plugin targets (including first-time installs), and safe
 * atomic self-updates via Paper's plugins/update/<running-jar-name> folder.
 */
public class TouchSmpAutoUpdaterPlugin extends JavaPlugin implements Listener {
    public record TargetStatus(String name, String current, String latest, String staged, String state) {}

    private static final String SELF_REPO = "muitenvn/TouchSmpBotBridge";
    private static final String SELF_TAG_PREFIX = "updater-v";
    private static final String SELF_ASSET_PREFIX = "TouchSmpAutoUpdater-";
    private static final String SELF_ASSET_SUFFIX = ".jar";

    private UpdaterConfig config;
    private LangManager lang;
    private GitHubReleaseClient github;
    private PluginInstaller installer;
    private BukkitTask periodicTask;
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private final Map<String, TargetStatus> statuses = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        this.config = new UpdaterConfig(this);
        this.lang = new LangManager(this, config);
        this.github = new GitHubReleaseClient(config);
        this.installer = new PluginInstaller(this, config);

        PluginCommand cmd = getCommand("tsupdate");
        if (cmd != null) {
            UpdaterCommand exec = new UpdaterCommand(this, config, lang, installer);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }

        Bukkit.getPluginManager().registerEvents(this, this);
        schedulePeriodicChecks();

        getLogger().info("TouchSmpAutoUpdater v" + PluginInstaller.getOwnVersion(this)
                + " enabled! (targets=" + config.getTargets().size()
                + ", self-update=" + config.isSelfUpdateEnabled()
                + ", auto-install=" + config.isAutoInstallMissing()
                + ", strategy=" + config.getReplaceStrategy()
                + ", pending=" + installer.getPendingCount() + ")");
    }

    @Override
    public void onDisable() {
        if (periodicTask != null) {
            periodicTask.cancel();
            periodicTask = null;
        }
        // Safely swap non-self staged JARs & companion .mcpack files right as server shuts down.
        // Self-updates are staged into plugins/update/ and applied atomically by Paper itself!
        if (installer != null) {
            installer.applyPendingOnShutdown();
        }
    }

    public void reloadAll() {
        config.reload();
        lang.reload();
        github.rebuild();
        schedulePeriodicChecks();
    }

    private void schedulePeriodicChecks() {
        if (periodicTask != null) {
            periodicTask.cancel();
            periodicTask = null;
        }
        if (!config.isEnabled()) return;
        long initialDelayTicks = config.isCheckOnStartup() ? config.getStartupDelaySeconds() * 20L : config.getCheckIntervalMinutes() * 60L * 20L;
        long periodTicks = config.getCheckIntervalMinutes() * 60L * 20L;
        periodicTask = Bukkit.getScheduler().runTaskTimerAsynchronously(this,
                () -> checkAll(Bukkit.getConsoleSender(), config.isAutoDownload(), true),
                initialDelayTicks, periodTicks);
    }

    public void checkAllAsync(CommandSender requester, boolean download) {
        if (!config.isEnabled() && requester == Bukkit.getConsoleSender()) {
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> checkAll(requester, download, false));
    }

    private void checkAll(CommandSender requester, boolean download, boolean quietIfUpToDate) {
        if (!busy.compareAndSet(false, true)) {
            sendSync(requester, lang.msg("busy"));
            return;
        }
        try {
            List<UpdateTarget> enabledTargets = new ArrayList<>();
            for (UpdateTarget t : config.getTargets()) {
                if (t.enabled()) enabledTargets.add(t);
            }
            int totalChecks = enabledTargets.size() + (config.isSelfUpdateEnabled() ? 1 : 0);
            if (!quietIfUpToDate) {
                sendSync(requester, lang.msg("checking", "count", String.valueOf(totalChecks)));
            }

            Map<String, PluginInstaller.InstalledPlugin> installed = installer.scanInstalledPlugins();
            Map<String, List<GitHubReleaseClient.ReleaseInfo>> releaseCache = new HashMap<>();

            // 1. Safe self-update check (plugins/update/<exact-running-jar-name>)
            if (config.isSelfUpdateEnabled()) {
                processSelfUpdate(requester, releaseCache, download, quietIfUpToDate);
            }

            // 2. Managed plugin targets (including first-time installs for missing plugins)
            for (UpdateTarget target : enabledTargets) {
                processTarget(requester, target, installed, releaseCache, download, quietIfUpToDate);
            }
        } finally {
            busy.set(false);
        }
    }

    private void processSelfUpdate(
            CommandSender requester,
            Map<String, List<GitHubReleaseClient.ReleaseInfo>> releaseCache,
            boolean download,
            boolean quietIfUpToDate
    ) {
        String key = getName().toLowerCase(Locale.ROOT);
        String ownVer = PluginInstaller.getOwnVersion(this);
        List<GitHubReleaseClient.ReleaseInfo> releases;
        try {
            releases = fetchCached(releaseCache, SELF_REPO);
        } catch (Exception e) {
            statuses.put(key, new TargetStatus(getName() + " (self)", ownVer, "-", selfStagedLabel(), "ERROR: " + e.getMessage()));
            sendSync(requester, lang.msg("check-failed", "repo", SELF_REPO, "error", e.getMessage()));
            return;
        }

        ReleaseMatch match = findLatestMatch(releases, SELF_TAG_PREFIX, SELF_ASSET_PREFIX, SELF_ASSET_SUFFIX);
        if (match == null) {
            statuses.put(key, new TargetStatus(getName() + " (self)", ownVer, "-", selfStagedLabel(), "no-release"));
            return;
        }

        if (GitHubReleaseClient.compareVersions(match.version(), ownVer) <= 0) {
            statuses.put(key, new TargetStatus(getName() + " (self)", ownVer, match.version(), selfStagedLabel(), "up-to-date"));
            if (!quietIfUpToDate) {
                sendSync(requester, lang.msg("target-up-to-date", "name", getName(), "version", ownVer));
            }
            return;
        }

        String staged = installer.getSelfPendingVersion();
        if (!staged.isEmpty() && GitHubReleaseClient.compareVersions(staged, match.version()) >= 0) {
            statuses.put(key, new TargetStatus(getName() + " (self)", ownVer, match.version(), staged, "staged-self"));
            if (!quietIfUpToDate) {
                sendSync(requester, lang.msg("target-already-staged", "name", getName(), "latest", staged));
            }
            return;
        }

        if (!download) {
            statuses.put(key, new TargetStatus(getName() + " (self)", ownVer, match.version(), selfStagedLabel(), "available"));
            sendSync(requester, lang.msg("target-available", "name", getName(), "current", ownVer, "latest", match.version()));
            return;
        }

        sendSync(requester, lang.msg("target-downloading", "name", getName(), "latest", match.version()));
        try {
            File stagedJar = installer.stageFilePath(getName(), match.asset().name());
            github.downloadAndVerify(match.asset(), stagedJar.toPath());
            String destName = installer.stageSelfUpdateToPaperFolder(stagedJar, match.version());
            sendSync(requester, lang.msg("self-staged", "file", destName, "latest", match.version()));
            statuses.put(key, new TargetStatus(getName() + " (self)", ownVer, match.version(), match.version(), "staged-self"));
        } catch (Exception e) {
            statuses.put(key, new TargetStatus(getName() + " (self)", ownVer, match.version(), selfStagedLabel(), "ERROR: " + e.getMessage()));
            sendSync(requester, lang.msg("target-failed", "name", getName(), "error", e.getMessage()));
        }
    }

    private void processTarget(
            CommandSender requester,
            UpdateTarget target,
            Map<String, PluginInstaller.InstalledPlugin> installed,
            Map<String, List<GitHubReleaseClient.ReleaseInfo>> releaseCache,
            boolean download,
            boolean quietIfUpToDate
    ) {
        List<GitHubReleaseClient.ReleaseInfo> releases;
        try {
            releases = fetchCached(releaseCache, target.repo());
        } catch (Exception e) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), currentVer(installed, target.name()), "-", stagedVer(target.name()), "ERROR: " + e.getMessage()));
            sendSync(requester, lang.msg("check-failed", "repo", target.repo(), "error", e.getMessage()));
            return;
        }

        ReleaseMatch match = findLatestMatch(releases, target.tagPrefix(), target.assetPrefix(), target.assetSuffix());
        if (match == null) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), currentVer(installed, target.name()), "-", stagedVer(target.name()), "no-release"));
            return;
        }

        PluginInstaller.InstalledPlugin inst = installed.get(target.name().toLowerCase(Locale.ROOT));
        boolean isFreshInstall = (inst == null);
        String currentVersion = isFreshInstall ? "not-installed" : inst.version();

        if (!isFreshInstall && GitHubReleaseClient.compareVersions(match.version(), inst.version()) <= 0) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), inst.version(), match.version(), stagedVer(target.name()), "up-to-date"));
            if (!quietIfUpToDate) {
                sendSync(requester, lang.msg("target-up-to-date", "name", target.name(), "version", inst.version()));
            }
            return;
        }

        PluginInstaller.PendingUpdate existing = installer.getPending(target.name());
        if (existing != null && GitHubReleaseClient.compareVersions(existing.targetVersion(), match.version()) >= 0) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), currentVersion, match.version(), existing.targetVersion(),
                            isFreshInstall ? "staged-install" : "staged"));
            if (!quietIfUpToDate) {
                sendSync(requester, lang.msg("target-already-staged", "name", target.name(), "latest", existing.targetVersion()));
            }
            return;
        }

        // Allow first-time install if auto-install-missing is ON OR user explicitly ran /tsupdate download
        if (isFreshInstall && !config.isAutoInstallMissing() && quietIfUpToDate) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), currentVersion, match.version(), "-", "install-available"));
            return;
        }

        if (!download) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), currentVersion, match.version(), stagedVer(target.name()),
                            isFreshInstall ? "install-available" : "available"));
            sendSync(requester, lang.msg(isFreshInstall ? "target-install-available" : "target-available",
                    "name", target.name(), "current", currentVersion, "latest", match.version()));
            return;
        }

        sendSync(requester, lang.msg(isFreshInstall ? "target-installing" : "target-downloading",
                "name", target.name(), "latest", match.version()));
        try {
            File stagedJar = installer.stageFilePath(target.name(), match.asset().name());
            github.downloadAndVerify(match.asset(), stagedJar.toPath());
            installer.validateJar(stagedJar, target.name());
            installer.recordPendingPlugin(target.name(), match.version(), isFreshInstall ? null : inst.jarFile(), stagedJar, match.asset().name());
            sendSync(requester, lang.msg(isFreshInstall ? "target-install-staged" : "target-staged",
                    "name", target.name(), "file", match.asset().name(), "latest", match.version()));

            // Download companion assets (e.g., TouchSmpBedrockUI.mcpack -> plugins/Geyser-Spigot/packs/)
            for (UpdateTarget.ExtraAsset extra : target.extraAssets()) {
                GitHubReleaseClient.ReleaseAsset exAsset = null;
                for (GitHubReleaseClient.ReleaseAsset a : match.release().assets()) {
                    if (a.name().equalsIgnoreCase(extra.name())) {
                        exAsset = a;
                        break;
                    }
                }
                if (exAsset == null) continue;
                File stagedExtra = installer.stageFilePath(target.name(), exAsset.name());
                github.downloadAndVerify(exAsset, stagedExtra.toPath());
                if ("mcpack".equals(extra.type())) {
                    installer.validateMcpack(stagedExtra);
                }
                installer.recordPendingExtra(target.name(), stagedExtra, extra);
                sendSync(requester, lang.msg("target-extra-staged",
                        "name", target.name(), "file", exAsset.name(), "dest", extra.dest()));
            }

            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), currentVersion, match.version(), match.version(),
                            isFreshInstall ? "staged-install" : "staged"));
        } catch (Exception e) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), currentVersion, match.version(), stagedVer(target.name()), "ERROR: " + e.getMessage()));
            sendSync(requester, lang.msg("target-failed", "name", target.name(), "error", e.getMessage()));
        }
    }

    private record ReleaseMatch(GitHubReleaseClient.ReleaseInfo release, GitHubReleaseClient.ReleaseAsset asset, String version) {}

    private List<GitHubReleaseClient.ReleaseInfo> fetchCached(
            Map<String, List<GitHubReleaseClient.ReleaseInfo>> cache,
            String repo
    ) throws Exception {
        if (cache.containsKey(repo)) {
            return cache.get(repo);
        }
        List<GitHubReleaseClient.ReleaseInfo> list = github.fetchReleases(repo);
        cache.put(repo, list);
        return list;
    }

    private static ReleaseMatch findLatestMatch(
            List<GitHubReleaseClient.ReleaseInfo> releases,
            String tagPrefix,
            String assetPrefix,
            String assetSuffix
    ) {
        GitHubReleaseClient.ReleaseInfo best = null;
        GitHubReleaseClient.ReleaseAsset bestAsset = null;
        String bestVersion = "";
        for (GitHubReleaseClient.ReleaseInfo rel : releases) {
            if (rel.draft() || rel.prerelease()) continue;
            if (!tagPrefix.isEmpty() && !rel.tagName().startsWith(tagPrefix)) continue;

            GitHubReleaseClient.ReleaseAsset matchedAsset = null;
            for (GitHubReleaseClient.ReleaseAsset a : rel.assets()) {
                if (a.name().startsWith(assetPrefix) && a.name().endsWith(assetSuffix)) {
                    matchedAsset = a;
                    break;
                }
            }
            if (matchedAsset == null) continue;

            String relVer = tagPrefix.isEmpty() ? rel.tagName() : rel.tagName().substring(tagPrefix.length());
            if (best == null || GitHubReleaseClient.compareVersions(relVer, bestVersion) > 0) {
                best = rel;
                bestAsset = matchedAsset;
                bestVersion = relVer;
            }
        }
        return (best == null || bestAsset == null) ? null : new ReleaseMatch(best, bestAsset, bestVersion);
    }

    public Collection<TargetStatus> getStatuses() {
        List<TargetStatus> out = new ArrayList<>();
        String selfKey = getName().toLowerCase(Locale.ROOT);
        TargetStatus selfStatus = statuses.get(selfKey);
        if (selfStatus != null) {
            out.add(selfStatus);
        } else {
            out.add(new TargetStatus(getName() + " (self)",
                    PluginInstaller.getOwnVersion(this), "-", selfStagedLabel(),
                    config.isSelfUpdateEnabled() ? "idle" : "disabled"));
        }

        Map<String, PluginInstaller.InstalledPlugin> installed = installer.scanInstalledPlugins();
        for (UpdateTarget t : config.getTargets()) {
            TargetStatus s = statuses.get(t.name().toLowerCase(Locale.ROOT));
            if (s != null) {
                out.add(s);
            } else {
                out.add(new TargetStatus(t.name(), currentVer(installed, t.name()), "-", stagedVer(t.name()), t.enabled() ? "idle" : "disabled"));
            }
        }
        return out;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!config.isNotifyOpsOnJoin()) return;
        Player p = event.getPlayer();
        if (!p.hasPermission("touchsmp.updater")) return;
        int pending = installer.getPendingCount();
        if (pending > 0) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (p.isOnline()) {
                    p.sendMessage(lang.msg("join-pending", "count", String.valueOf(pending)));
                }
            }, 60L);
        }
    }

    private String currentVer(Map<String, PluginInstaller.InstalledPlugin> installed, String name) {
        PluginInstaller.InstalledPlugin p = installed.get(name.toLowerCase(Locale.ROOT));
        return p != null ? p.version() : "not-installed";
    }

    private String stagedVer(String name) {
        PluginInstaller.PendingUpdate p = installer.getPending(name);
        return p != null ? p.targetVersion() : "-";
    }

    private String selfStagedLabel() {
        String s = installer.getSelfPendingVersion();
        return s.isEmpty() ? "-" : s;
    }

    private void sendSync(CommandSender sender, String message) {
        if (sender == null || message == null) return;
        Bukkit.getScheduler().runTask(this, () -> sender.sendMessage(message));
    }
}
