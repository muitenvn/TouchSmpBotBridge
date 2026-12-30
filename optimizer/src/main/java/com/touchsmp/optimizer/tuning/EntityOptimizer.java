package com.touchsmp.optimizer.tuning;

import com.touchsmp.optimizer.config.OptimizerConfig;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * Smart entity optimizer compatible with LetMeDespawn, Survival, and PvP:
 * - Boosts item & XP orb merging in crowded chunks.
 * - Reversibly pauses AI (setAware=false) on distant regular mobs (restored on disable or player approach).
 * - Selective safe /tsopt clean protecting named items, valuable gear, tamed pets, and villagers with professions.
 */
public class EntityOptimizer implements Listener {
    public record CleanResult(int items, int xp, int projectiles, int protectedCount) {
        public int totalRemoved() {
            return items + xp + projectiles;
        }
    }

    private final OptimizerConfig config;
    private final Set<UUID> pausedMobs = Collections.newSetFromMap(new HashMap<>());

    public EntityOptimizer(OptimizerConfig config) {
        this.config = config;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (!config.isItemMergeEnabled()) return;
        Item spawned = event.getEntity();
        ItemStack stack = spawned.getItemStack();
        if (stack.getAmount() >= stack.getMaxStackSize()) return;
        Chunk chunk = spawned.getLocation().getChunk();
        int itemsInChunk = 0;
        for (Entity e : chunk.getEntities()) {
            if (e instanceof Item) itemsInChunk++;
        }
        if (itemsInChunk < config.getItemCrowdedThreshold()) return;

        double r = config.getItemMergeRadius();
        for (Entity near : spawned.getNearbyEntities(r, r * 0.6, r)) {
            if (near == spawned || !near.isValid() || !(near instanceof Item target)) continue;
            ItemStack other = target.getItemStack();
            if (!other.isSimilar(stack)) continue;
            int space = other.getMaxStackSize() - other.getAmount();
            if (space <= 0) continue;
            int move = Math.min(space, stack.getAmount());
            other.setAmount(other.getAmount() + move);
            target.setItemStack(other);
            int remain = stack.getAmount() - move;
            if (remain <= 0) {
                event.setCancelled(true);
                return;
            }
            stack.setAmount(remain);
            spawned.setItemStack(stack);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onXpSpawn(EntitySpawnEvent event) {
        if (!config.isXpMergeEnabled()) return;
        if (!(event.getEntity() instanceof ExperienceOrb orb)) return;
        Chunk chunk = orb.getLocation().getChunk();
        int orbsInChunk = 0;
        for (Entity e : chunk.getEntities()) {
            if (e instanceof ExperienceOrb) orbsInChunk++;
        }
        if (orbsInChunk < config.getXpCrowdedThreshold()) return;

        double r = config.getXpMergeRadius();
        for (Entity near : orb.getNearbyEntities(r, r * 0.7, r)) {
            if (near == orb || !near.isValid() || !(near instanceof ExperienceOrb target)) continue;
            int merged = Math.min(32767, target.getExperience() + orb.getExperience());
            target.setExperience(merged);
            event.setCancelled(true);
            return;
        }
    }

    /**
     * Periodically toggles setAware(false) for regular mobs far beyond players,
     * keeping bosses, pets, villagers with professions, named mobs, and active combat intact.
     */
    public void tickMobAiThrottle() {
        if (!config.isMobAiThrottleEnabled()) {
            if (!pausedMobs.isEmpty()) restoreAllMobs();
            return;
        }
        int radius = config.getMobAiRadius();
        double pauseDistSq = radius * radius;
        double resumeDistSq = Math.max(12, radius - 6) * Math.max(12, radius - 6);

        for (World w : Bukkit.getWorlds()) {
            List<Player> players = w.getPlayers();
            if (players.isEmpty()) continue;

            for (Entity e : w.getEntities()) {
                if (!(e instanceof Mob mob) || !mob.isValid()) continue;
                if (isProtectedMobForAi(mob)) {
                    if (pausedMobs.remove(mob.getUniqueId()) && !mob.isAware()) {
                        mob.setAware(true);
                    }
                    continue;
                }
                Location ml = mob.getLocation();
                double minDistSq = Double.MAX_VALUE;
                for (Player p : players) {
                    Location pl = p.getLocation();
                    double dx = ml.getX() - pl.getX();
                    double dz = ml.getZ() - pl.getZ();
                    double dSq = dx * dx + dz * dz;
                    if (dSq < minDistSq) minDistSq = dSq;
                }
                UUID uid = mob.getUniqueId();
                if (minDistSq > pauseDistSq) {
                    if (mob.isAware()) {
                        mob.setAware(false);
                        pausedMobs.add(uid);
                    }
                } else if (minDistSq <= resumeDistSq && pausedMobs.remove(uid)) {
                    mob.setAware(true);
                }
            }
        }
        pausedMobs.removeIf(uid -> {
            Entity e = Bukkit.getEntity(uid);
            return e == null || !e.isValid();
        });
    }

    public void restoreAllMobs() {
        for (UUID uid : new ArrayList<>(pausedMobs)) {
            Entity e = Bukkit.getEntity(uid);
            if (e instanceof Mob mob && mob.isValid()) {
                mob.setAware(true);
            }
        }
        pausedMobs.clear();
    }

    public int getPausedMobCount() {
        return pausedMobs.size();
    }

    public CleanResult clean(String mode) {
        String m = mode == null ? "all" : mode.trim().toLowerCase(Locale.ROOT);
        boolean doItems = m.equals("all") || m.equals("items") || m.equals("item");
        boolean doXp = m.equals("all") || m.equals("xp");
        boolean doProj = m.equals("all") || m.equals("projectiles") || m.equals("proj") || m.equals("arrows");

        int removedItems = 0;
        int removedXp = 0;
        int removedProj = 0;
        int protectedCount = 0;
        int minAgeTicks = config.getCleanMinItemAgeSeconds() * 20;

        for (World w : Bukkit.getWorlds()) {
            for (Entity e : new ArrayList<>(w.getEntities())) {
                if (!e.isValid()) continue;
                if (e instanceof Item item) {
                    if (!doItems) continue;
                    if (isProtectedItem(item)) {
                        protectedCount++;
                        continue;
                    }
                    if (minAgeTicks > 0 && item.getTicksLived() < minAgeTicks) {
                        protectedCount++;
                        continue;
                    }
                    item.remove();
                    removedItems++;
                } else if (e instanceof ExperienceOrb orb) {
                    if (!doXp) continue;
                    orb.remove();
                    removedXp++;
                } else if (e instanceof Projectile proj) {
                    if (!doProj) continue;
                    // Never remove Tridents (Loyalty / valuable gear) or Ender Pearls in flight
                    if (proj instanceof Trident || proj instanceof EnderPearl) {
                        protectedCount++;
                        continue;
                    }
                    if (proj instanceof AbstractArrow || proj instanceof Snowball || proj instanceof Egg
                            || proj instanceof Fireball || proj instanceof WindCharge) {
                        proj.remove();
                        removedProj++;
                    }
                } else if (e instanceof LivingEntity && !(e instanceof Player)) {
                    if (isProtectedEntity(e)) {
                        protectedCount++;
                    }
                }
            }
        }
        return new CleanResult(removedItems, removedXp, removedProj, protectedCount);
    }

    private boolean isProtectedMobForAi(Mob mob) {
        if (mob instanceof Boss) return true;
        if (mob.getTarget() instanceof Player) return true;
        if (config.isProtectNamed() && mob.customName() != null) return true;
        if (config.isProtectTamed() && mob instanceof Tameable t && t.isTamed()) return true;
        if (config.isProtectProfessions() && mob instanceof Villager v && v.getProfession() != Villager.Profession.NONE) return true;
        return mob.isLeashed();
    }

    private boolean isProtectedEntity(Entity e) {
        if (config.isProtectNamed() && e.customName() != null) return true;
        if (config.isProtectTamed() && e instanceof Tameable t && t.isTamed()) return true;
        if (config.isProtectProfessions() && e instanceof Villager v && v.getProfession() != Villager.Profession.NONE) return true;
        return false;
    }

    private boolean isProtectedItem(Item item) {
        ItemStack stack = item.getItemStack();
        if (config.isProtectNamed()) {
            if (item.customName() != null) return true;
            if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) return true;
        }
        if (config.isProtectValuable() && isValuableMaterial(stack.getType())) {
            return true;
        }
        return false;
    }

    private static boolean isValuableMaterial(Material mat) {
        if (mat == null) return false;
        String n = mat.name();
        if (n.startsWith("NETHERITE_") || n.startsWith("DIAMOND_")) {
            return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS")
                    || n.endsWith("_BOOTS") || n.endsWith("_SWORD") || n.endsWith("_AXE")
                    || n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE")
                    || n.equals("NETHERITE_INGOT") || n.equals("NETHERITE_SCRAP") || n.equals("NETHERITE_UPGRADE_SMITHING_TEMPLATE");
        }
        if (n.endsWith("SHULKER_BOX")) return true;
        return switch (mat) {
            case TOTEM_OF_UNDYING, ELYTRA, TRIDENT, MACE, HEAVY_CORE,
                 NETHER_STAR, BEACON, DRAGON_EGG, ENCHANTED_GOLDEN_APPLE,
                 HEART_OF_THE_SEA, OMINOUS_TRIAL_KEY, LODESTONE -> true;
            default -> false;
        };
    }
}
