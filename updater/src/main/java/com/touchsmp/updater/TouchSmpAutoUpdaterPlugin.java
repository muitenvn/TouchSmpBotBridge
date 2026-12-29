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
 * Standalone install-once GitHub Releases auto-updater for TouchSMP server plugins.
 * Manages TouchSmpBotBridge, TouchSmpBedrockUI (+ companion .mcpack), and any future
 * YAML-configured plugin targets without ever deleting/updating itself or touching configs/data.
 */
public class TouchSmpAutoUpdaterPlugin extends JavaPlugin implements Listener {
    public record TargetStatus(String name, String current, String latest, String staged, String state) {}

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

        getLogger().info("TouchSmpAutoUpdater v" + getDescription().getVersion()
                + " enabled! (targets=" + config.getTargets().size()
                + ", strategy=" + config.getReplaceStrategy()
                + ", pending=" + installer.getPendingCount() + ")");
    }

    @Override
    public void onDisable() {
        if (periodicTask != null) {
            periodicTask.cancel();
            periodicTask = null;
        }
        // Safely swap staged JARs & companion .mcpack files right as server shuts down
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
            if (!quietIfUpToDate) {
                sendSync(requester, lang.msg("checking", "count", String.valueOf(enabledTargets.size())));
            }

            Map<String, PluginInstaller.InstalledPlugin> installed = installer.scanInstalledPlugins();
            Map<String, List<GitHubReleaseClient.ReleaseInfo>> releaseCache = new HashMap<>();

            for (UpdateTarget target : enabledTargets) {
                processTarget(requester, target, installed, releaseCache, download, quietIfUpToDate);
            }
        } finally {
            busy.set(false);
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
            if (releaseCache.containsKey(target.repo())) {
                releases = releaseCache.get(target.repo());
            } else {
                releases = github.fetchReleases(target.repo());
                releaseCache.put(target.repo(), releases);
            }
        } catch (Exception e) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), currentVer(installed, target.name()), "-", stagedVer(target.name()), "ERROR: " + e.getMessage()));
            sendSync(requester, lang.msg("check-failed", "repo", target.repo(), "error", e.getMessage()));
            return;
        }

        // Find newest matching non-draft, non-prerelease release
        GitHubReleaseClient.ReleaseInfo best = null;
        GitHubReleaseClient.ReleaseAsset bestAsset = null;
        String bestVersion = "";

        for (GitHubReleaseClient.ReleaseInfo rel : releases) {
            if (rel.draft() || rel.prerelease()) continue;
            if (!target.tagPrefix().isEmpty() && !rel.tagName().startsWith(target.tagPrefix())) continue;

            GitHubReleaseClient.ReleaseAsset matchedAsset = null;
            for (GitHubReleaseClient.ReleaseAsset a : rel.assets()) {
                if (a.name().startsWith(target.assetPrefix()) && a.name().endsWith(target.assetSuffix())) {
                    matchedAsset = a;
                    break;
                }
            }
            if (matchedAsset == null) continue;

            String relVer = target.tagPrefix().isEmpty()
                    ? rel.tagName()
                    : rel.tagName().substring(target.tagPrefix().length());
            if (best == null || GitHubReleaseClient.compareVersions(relVer, bestVersion) > 0) {
                best = rel;
                bestAsset = matchedAsset;
                bestVersion = relVer;
            }
        }

        if (best == null || bestAsset == null) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), currentVer(installed, target.name()), "-", stagedVer(target.name()), "no-release"));
            return;
        }

        PluginInstaller.InstalledPlugin inst = installed.get(target.name().toLowerCase(Locale.ROOT));
        if (inst == null) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), "not-installed", bestVersion, "-", "skipped"));
            if (!quietIfUpToDate) {
                sendSync(requester, lang.msg("target-missing", "name", target.name(), "latest", bestVersion));
            }
            return;
        }

        if (GitHubReleaseClient.compareVersions(bestVersion, inst.version()) <= 0) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), inst.version(), bestVersion, stagedVer(target.name()), "up-to-date"));
            if (!quietIfUpToDate) {
                sendSync(requester, lang.msg("target-up-to-date", "name", target.name(), "version", inst.version()));
            }
            return;
        }

        PluginInstaller.PendingUpdate existing = installer.getPending(target.name());
        if (existing != null && GitHubReleaseClient.compareVersions(existing.targetVersion(), bestVersion) >= 0) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), inst.version(), bestVersion, existing.targetVersion(), "staged"));
            if (!quietIfUpToDate) {
                sendSync(requester, lang.msg("target-already-staged", "name", target.name(), "latest", existing.targetVersion()));
            }
            return;
        }

        if (!download) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), inst.version(), bestVersion, stagedVer(target.name()), "available"));
            sendSync(requester, lang.msg("target-available",
                    "name", target.name(), "current", inst.version(), "latest", bestVersion));
            return;
        }

        sendSync(requester, lang.msg("target-downloading", "name", target.name(), "latest", bestVersion));
        try {
            File stagedJar = installer.stageFilePath(target.name(), bestAsset.name());
            github.downloadAndVerify(bestAsset, stagedJar.toPath());
            installer.validateJar(stagedJar, target.name());
            installer.recordPendingPlugin(target.name(), bestVersion, inst.jarFile(), stagedJar, bestAsset.name());
            sendSync(requester, lang.msg("target-staged",
                    "name", target.name(), "file", bestAsset.name(), "latest", bestVersion));

            // Download companion assets (e.g., TouchSmpBedrockUI.mcpack -> plugins/Geyser-Spigot/packs/)
            for (UpdateTarget.ExtraAsset extra : target.extraAssets()) {
                GitHubReleaseClient.ReleaseAsset exAsset = null;
                for (GitHubReleaseClient.ReleaseAsset a : best.assets()) {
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
                    new TargetStatus(target.name(), inst.version(), bestVersion, bestVersion, "staged"));
        } catch (Exception e) {
            statuses.put(target.name().toLowerCase(Locale.ROOT),
                    new TargetStatus(target.name(), inst.version(), bestVersion, stagedVer(target.name()), "ERROR: " + e.getMessage()));
            sendSync(requester, lang.msg("target-failed", "name", target.name(), "error", e.getMessage()));
        }
    }

    public Collection<TargetStatus> getStatuses() {
        List<TargetStatus> out = new ArrayList<>();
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

    private void sendSync(CommandSender sender, String message) {
        if (sender == null || message == null) return;
        Bukkit.getScheduler().runTask(this, () -> sender.sendMessage(message));
    }
}
