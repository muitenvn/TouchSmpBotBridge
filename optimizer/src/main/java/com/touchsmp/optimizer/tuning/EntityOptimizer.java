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
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * Smart entity & item optimizer compatible with LetMeDespawn, Survival, and PvP:
 * - Enforces entities.max-per-chunk on CreatureSpawnEvent (honoring exempt-spawn-reasons & exempt-types).
 * - Enforces entities.max-items-per-chunk: merges matching items/XP first, then trims oldest cheap unprotected items only if still over cap.
 * - Reversibly pauses AI (setAware=false) on distant regular mobs (tightens to emergency-radius-blocks during Auto-Emergency).
 * - Selective safe /tsopt clean protecting named mobs, tamed pets, villagers, valuable/enchanted gear, and exempt-types.
 */
public class EntityOptimizer implements Listener {
    public record CleanResult(int items, int xp, int projectiles, int protectedCount) {
        public int totalRemoved() {
            return items + xp + projectiles;
        }
    }

    private final OptimizerConfig config;
    private final Set<UUID> pausedMobs = Collections.newSetFromMap(new HashMap<>());
    private volatile boolean emergencyTightenAi = false;
    private volatile long blockedSpawns = 0L;
    private volatile long mergedItems = 0L;
    private volatile long trimmedItems = 0L;

    public EntityOptimizer(OptimizerConfig config) {
        this.config = config;
    }

    public void setEmergencyTightenAi(boolean active) {
        this.emergencyTightenAi = active;
    }

    public long getBlockedSpawns() {
        return blockedSpawns;
    }

    public long getMergedItems() {
        return mergedItems;
    }

    public long getTrimmedItems() {
        return trimmedItems;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        int maxPerChunk = config.getMaxEntitiesPerChunk();
        if (maxPerChunk <= 0) return;

        String reason = event.getSpawnReason().name();
        if (config.getExemptSpawnReasons().contains(reason)) return;

        Set<String> blockReasons = config.getBlockSpawnReasons();
        if (!blockReasons.isEmpty() && !blockReasons.contains(reason)) return;

        EntityType type = event.getEntityType();
        if (isExemptType(type, config.getEntityExemptTypes())) return;

        Chunk chunk = event.getLocation().getChunk();
        int mobCount = 0;
        for (Entity e : chunk.getEntities()) {
            if (e instanceof LivingEntity && !(e instanceof Player)) {
                mobCount++;
                if (mobCount >= maxPerChunk) {
                    event.setCancelled(true);
                    blockedSpawns++;
                    return;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        int maxItems = config.getMaxItemsPerChunk();
        boolean autoMerge = config.isAutoMergeItems();
        if (!autoMerge && maxItems <= 0) return;

        Item spawned = event.getEntity();
        ItemStack stack = spawned.getItemStack();
        Chunk chunk = spawned.getLocation().getChunk();

        List<Item> chunkItems = new ArrayList<>();
        for (Entity e : chunk.getEntities()) {
            if (e instanceof Item it && it.isValid()) {
                chunkItems.add(it);
            }
        }

        // Priority 1: auto-merge matching item stacks when crowded (>= 16 or >= max/2)
        int mergeTrigger = Math.min(16, maxItems > 0 ? Math.max(4, maxItems / 2) : 16);
        if (autoMerge && stack.getAmount() < stack.getMaxStackSize() && chunkItems.size() >= mergeTrigger) {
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
                mergedItems += move;
                int remain = stack.getAmount() - move;
                if (remain <= 0) {
                    event.setCancelled(true);
                    return;
                }
                stack.setAmount(remain);
                spawned.setItemStack(stack);
            }
        }

        // Priority 2: if chunk STILL exceeds max-items-per-chunk, trim oldest cheap unprotected items
        if (maxItems > 0 && chunkItems.size() >= maxItems) {
            int excess = (chunkItems.size() + 1) - maxItems;
            chunkItems.sort((a, b) -> Integer.compare(b.getTicksLived(), a.getTicksLived()));
            for (Item old : chunkItems) {
                if (excess <= 0) break;
                if (!old.isValid() || isProtectedItem(old)) continue;
                old.remove();
                trimmedItems++;
                excess--;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onXpSpawn(EntitySpawnEvent event) {
        if (!config.isAutoMergeItems()) return;
        if (!(event.getEntity() instanceof ExperienceOrb orb)) return;

        Chunk chunk = orb.getLocation().getChunk();
        int orbsInChunk = 0;
        for (Entity e : chunk.getEntities()) {
            if (e instanceof ExperienceOrb) orbsInChunk++;
        }
        if (orbsInChunk < 10) return;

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
     * keeping bosses, pets, villagers, named mobs, leashed mobs, and active combat intact.
     */
    public void tickMobAiThrottle() {
        if (!config.isMobAiThrottleEnabled() && !emergencyTightenAi) {
            if (!pausedMobs.isEmpty()) restoreAllMobs();
            return;
        }
        int radius = emergencyTightenAi
                ? Math.min(config.getMobAiRadius(), config.getMobAiEmergencyRadius())
                : config.getMobAiRadius();
        double pauseDistSq = radius * radius;
        double resumeDistSq = Math.max(12, radius - 6) * Math.max(12, radius - 6);
        Set<String> aiExempt = config.getMobAiExemptTypes();
        Set<String> globalExempt = config.getEntityExemptTypes();

        for (World w : Bukkit.getWorlds()) {
            List<Player> players = w.getPlayers();
            if (players.isEmpty()) continue;

            for (Entity e : w.getEntities()) {
                if (!(e instanceof Mob mob) || !mob.isValid()) continue;
                if (isProtectedMobForAi(mob, aiExempt, globalExempt)) {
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
        return clean(mode, false);
    }

    public CleanResult clean(String mode, boolean respectProjectileAge) {
        String m = mode == null ? "all" : mode.trim().toLowerCase(Locale.ROOT);
        boolean doItems = m.equals("all") || m.equals("items") || m.equals("item");
        boolean doXp = m.equals("all") || m.equals("xp");
        boolean doProj = m.equals("all") || m.equals("projectiles") || m.equals("proj") || m.equals("arrows");

        int removedItems = 0;
        int removedXp = 0;
        int removedProj = 0;
        int protectedCount = 0;
        int projMinAgeTicks = respectProjectileAge ? config.getCleanProjectilesMaxAgeSeconds() * 20 : 0;
        Set<String> exempt = config.getEntityExemptTypes();

        for (World w : Bukkit.getWorlds()) {
            for (Entity e : new ArrayList<>(w.getEntities())) {
                if (!e.isValid()) continue;
                if (isExemptType(e.getType(), exempt)) {
                    protectedCount++;
                    continue;
                }
                if (e instanceof Item item) {
                    if (!doItems) continue;
                    if (isProtectedItem(item)) {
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
                    if (proj instanceof Trident || proj instanceof EnderPearl) {
                        protectedCount++;
                        continue;
                    }
                    if (projMinAgeTicks > 0 && proj.getTicksLived() < projMinAgeTicks) {
                        protectedCount++;
                        continue;
                    }
                    if (proj instanceof AbstractArrow || proj instanceof Snowball || proj instanceof Egg
                            || proj instanceof Fireball || proj instanceof WindCharge) {
                        proj.remove();
                        removedProj++;
                    }
                } else if (e instanceof LivingEntity && !(e instanceof Player)) {
                    if (isProtectedLiving(e)) {
                        protectedCount++;
                    }
                }
            }
        }
        return new CleanResult(removedItems, removedXp, removedProj, protectedCount);
    }

    private boolean isProtectedMobForAi(Mob mob, Set<String> aiExempt, Set<String> globalExempt) {
        if (mob instanceof Boss) return true;
        if (isExemptType(mob.getType(), aiExempt)) return true;
        if (isExemptType(mob.getType(), globalExempt)) return true;
        if (mob.getTarget() instanceof Player) return true;
        if (config.isProtectNamedMobs() && mob.customName() != null) return true;
        if (config.isProtectTamedMobs() && mob instanceof Tameable t && t.isTamed()) return true;
        if (mob instanceof Villager v && v.getProfession() != Villager.Profession.NONE) return true;
        return mob.isLeashed();
    }

    private boolean isProtectedLiving(Entity e) {
        if (config.isProtectNamedMobs() && e.customName() != null) return true;
        if (config.isProtectTamedMobs() && e instanceof Tameable t && t.isTamed()) return true;
        if (e instanceof Villager v && v.getProfession() != Villager.Profession.NONE) return true;
        return false;
    }

    private boolean isProtectedItem(Item item) {
        ItemStack stack = item.getItemStack();
        if (config.isProtectNamedMobs()) {
            if (item.customName() != null) return true;
            if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) return true;
        }
        if (config.isProtectValuableItems()) {
            if (!stack.getEnchantments().isEmpty()) return true;
            if (stack.hasItemMeta() && stack.getItemMeta().hasEnchants()) return true;
            Material mat = stack.getType();
            String matName = mat.name();
            for (String kw : config.getValuableItemKeywords()) {
                if (matName.contains(kw)) return true;
            }
        }
        return false;
    }

    public static boolean isExemptType(EntityType type, Set<String> exemptNames) {
        if (type == null || exemptNames == null || exemptNames.isEmpty()) return false;
        String n = type.name();
        if (exemptNames.contains(n)) return true;
        // Match families cleanly (e.g. "BOAT" matches OAK_BOAT/ACACIA_CHEST_BOAT; "MINECART" matches HOPPER_MINECART)
        if (exemptNames.contains("BOAT") && (n.endsWith("_BOAT") || n.endsWith("_RAFT"))) return true;
        if (exemptNames.contains("MINECART") && n.endsWith("_MINECART")) return true;
        return false;
    }
}
