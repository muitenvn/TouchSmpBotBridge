package com.touchsmp.optimizer.tuning;

import com.touchsmp.optimizer.config.OptimizerConfig;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.SpawnCategory;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Applies and persists per-world tuning settings (view/sim/send-view distance,
 * spawn-limits, ticks-per-spawns, gamerules) from config.yml -> worlds: via Paper 1.21.4 API.
 */
public class WorldTuningManager {
    public static final List<String> SPAWN_CATEGORIES = Arrays.asList(
            "monster", "animal", "water_animal", "water_ambient",
            "water_underground_creature", "axolotl", "ambient"
    );

    private final OptimizerConfig config;

    public WorldTuningManager(OptimizerConfig config) {
        this.config = config;
    }

    public int applyAllOnStartup() {
        if (!config.isApplyWorldsOnStartup()) return 0;
        int applied = 0;
        for (World w : Bukkit.getWorlds()) {
            applied += applyToWorld(w);
        }
        return applied;
    }

    public int applyToWorld(World w) {
        int changes = 0;
        changes += applySection(w, config.raw().getConfigurationSection("worlds.default"));
        changes += applySection(w, config.raw().getConfigurationSection("worlds." + w.getName()));
        return changes;
    }

    private int applySection(World w, ConfigurationSection sec) {
        if (sec == null) return 0;
        int changes = 0;

        int view = sec.getInt("view-distance", -1);
        if (view >= 2 && view <= 16) {
            w.setViewDistance(view);
            changes++;
        }
        int sim = sec.getInt("simulation-distance", -1);
        if (sim >= 2 && sim <= 12) {
            w.setSimulationDistance(sim);
            changes++;
        }
        int sendView = sec.getInt("send-view-distance", -1);
        if (sendView >= 2 && sendView <= 16) {
            w.setSendViewDistance(sendView);
            changes++;
        }

        ConfigurationSection limits = sec.getConfigurationSection("spawn-limits");
        if (limits != null) {
            for (String k : limits.getKeys(false)) {
                SpawnCategory cat = parseCategory(k);
                int val = limits.getInt(k, -1);
                if (cat != null && val >= 0) {
                    w.setSpawnLimit(cat, val);
                    changes++;
                }
            }
        }

        ConfigurationSection ticks = sec.getConfigurationSection("ticks-per-spawns");
        if (ticks != null) {
            for (String k : ticks.getKeys(false)) {
                SpawnCategory cat = parseCategory(k);
                int val = ticks.getInt(k, -1);
                if (cat != null && val >= 1) {
                    w.setTicksPerSpawns(cat, val);
                    changes++;
                }
            }
        }

        ConfigurationSection rules = sec.getConfigurationSection("gamerules");
        if (rules != null) {
            for (String name : rules.getKeys(false)) {
                Object val = rules.get(name);
                if (val != null && applyGameRule(w, name, String.valueOf(val)) == null) {
                    changes++;
                }
            }
        }
        return changes;
    }

    @SuppressWarnings("unchecked")
    public String applyGameRule(World w, String ruleName, String value) {
        GameRule<?> rawRule = GameRule.getByName(ruleName);
        if (rawRule == null) {
            return "Khong tim thay gamerule '" + ruleName + "'.";
        }
        try {
            if (rawRule.getType() == Boolean.class) {
                Boolean b = parseBoolStrict(value);
                w.setGameRule((GameRule<Boolean>) rawRule, b);
            } else if (rawRule.getType() == Integer.class) {
                Integer i = Integer.parseInt(value.trim());
                w.setGameRule((GameRule<Integer>) rawRule, i);
            } else {
                return "Kieu gamerule khong ho tro: " + ruleName;
            }
            return null;
        } catch (IllegalArgumentException e) {
            return "Gia tri khong hop le cho " + ruleName + ": " + value;
        }
    }

    public void persistWorldKey(String targetWorld, String subPath, Object value) {
        String section = targetWorld.equalsIgnoreCase("all") ? "default" : targetWorld;
        config.raw().set("worlds." + section + "." + subPath, value);
        config.save();
    }

    public static SpawnCategory parseCategory(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "monster", "monsters" -> SpawnCategory.MONSTER;
            case "animal", "animals" -> SpawnCategory.ANIMAL;
            case "water_animal", "water-animal" -> SpawnCategory.WATER_ANIMAL;
            case "water_ambient", "water-ambient" -> SpawnCategory.WATER_AMBIENT;
            case "water_underground_creature", "water-underground" -> SpawnCategory.WATER_UNDERGROUND_CREATURE;
            case "axolotl", "axolotls" -> SpawnCategory.AXOLOTL;
            case "ambient" -> SpawnCategory.AMBIENT;
            default -> null;
        };
    }

    private static boolean parseBoolStrict(String v) {
        String s = v.trim().toLowerCase(Locale.ROOT);
        if (s.equals("true") || s.equals("on") || s.equals("1")) return true;
        if (s.equals("false") || s.equals("off") || s.equals("0")) return false;
        throw new IllegalArgumentException("Expected boolean");
    }
}
