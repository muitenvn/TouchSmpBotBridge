package com.touchsmp.bridge.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;

/**
 * Zero-data-loss YAML auto-migration helper:
 * - Never overwrites values customized by the server admin.
 * - Never touches the file when nothing is missing (preserves all YAML comments).
 * - Creates a timestamped backup in plugins/<Plugin>/backups/ before modifying any file.
 * - Automatically inserts newly added keys and bumps config-version.
 * - Supports skipDeepMergeSections so user-deleted kits/presets/farms are not resurrected.
 */
public final class YamlMigrationHelper {
    private static final DateTimeFormatter BACKUP_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final int MAX_BACKUPS_PER_FILE = 5;

    private YamlMigrationHelper() {}

    public static void ensureAndMigrate(
            JavaPlugin plugin,
            String resourcePath,
            File targetFile,
            Set<String> skipDeepMergeSections
    ) {
        if (targetFile == null) return;

        if (!targetFile.exists()) {
            File parent = targetFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            if (plugin.getResource(resourcePath) != null) {
                plugin.saveResource(resourcePath, false);
            }
            return;
        }

        try (InputStream defStream = plugin.getResource(resourcePath)) {
            if (defStream == null) return;

            FileConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(defStream, StandardCharsets.UTF_8)
            );
            FileConfiguration disk = YamlConfiguration.loadConfiguration(targetFile);

            int defaultVer = defaults.getInt("config-version", 1);
            int diskVer = disk.getInt("config-version", 0);

            int addedKeys = mergeMissing(disk, defaults, "", skipDeepMergeSections);
            boolean versionChanged = diskVer < defaultVer;

            if (addedKeys == 0 && !versionChanged) {
                return;
            }

            // Always back up the admin's original file before writing any migration
            File backupFile = createBackup(plugin, targetFile, resourcePath, diskVer);

            if (versionChanged) {
                disk.set("config-version", defaultVer);
            }
            disk.save(targetFile);

            String backupName = backupFile != null ? ("backups/" + backupFile.getName()) : "(backup skipped)";
            plugin.getLogger().info("[Migration] Updated " + resourcePath
                    + " (v" + diskVer + " -> v" + defaultVer
                    + ", +" + addedKeys + " new key(s), existing settings preserved). Backup: " + backupName);
        } catch (Exception e) {
            plugin.getLogger().warning("[Migration] Could not migrate " + resourcePath
                    + " (keeping existing file intact): " + e.getMessage());
        }
    }

    private static int mergeMissing(
            ConfigurationSection target,
            ConfigurationSection defaults,
            String prefix,
            Set<String> skipDeepMergeSections
    ) {
        int added = 0;
        for (String key : defaults.getKeys(false)) {
            String fullPath = prefix.isEmpty() ? key : prefix + "." + key;
            if ("config-version".equals(fullPath)) {
                continue;
            }
            Object defVal = defaults.get(key);
            if (!target.contains(key)) {
                target.set(key, defVal);
                added += countLeaves(defVal);
                continue;
            }
            if (defVal instanceof ConfigurationSection defChild) {
                if (skipDeepMergeSections != null && skipDeepMergeSections.contains(fullPath)) {
                    continue;
                }
                ConfigurationSection targetChild = target.getConfigurationSection(key);
                if (targetChild != null) {
                    added += mergeMissing(targetChild, defChild, fullPath, skipDeepMergeSections);
                }
            }
        }
        return added;
    }

    private static int countLeaves(Object val) {
        if (val instanceof ConfigurationSection sec) {
            int n = 0;
            for (String k : sec.getKeys(false)) {
                n += countLeaves(sec.get(k));
            }
            return Math.max(1, n);
        }
        return 1;
    }

    private static File createBackup(JavaPlugin plugin, File source, String resourcePath, int oldVersion) {
        try {
            File backupDir = new File(plugin.getDataFolder(), "backups");
            if (!backupDir.exists() && !backupDir.mkdirs()) {
                return null;
            }
            String safeBase = resourcePath.replace("/", "_").replace("\\", "_");
            if (safeBase.endsWith(".yml")) {
                safeBase = safeBase.substring(0, safeBase.length() - 4);
            }
            String fileName = safeBase + "-v" + oldVersion + "-" + LocalDateTime.now().format(BACKUP_TS) + ".yml";
            File backupFile = new File(backupDir, fileName);
            Files.copy(source.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            pruneOldBackups(backupDir, safeBase + "-v");
            return backupFile;
        } catch (IOException e) {
            plugin.getLogger().warning("[Migration] Failed to create backup for " + resourcePath + ": " + e.getMessage());
            return null;
        }
    }

    private static void pruneOldBackups(File backupDir, String prefix) {
        File[] files = backupDir.listFiles((dir, name) -> name.startsWith(prefix) && name.endsWith(".yml"));
        if (files == null || files.length <= MAX_BACKUPS_PER_FILE) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        int toDelete = files.length - MAX_BACKUPS_PER_FILE;
        for (int i = 0; i < toDelete; i++) {
            //noinspection ResultOfMethodCallIgnored
            files[i].delete();
        }
    }
}
