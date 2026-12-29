package com.touchsmp.bridge.kit;

import com.touchsmp.bridge.action.BotActionService;
import com.touchsmp.bridge.api.BotApiService;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.security.AccessGuard;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-native Kit & Custom Give service reading kits.yml (hot-reloadable).
 * Supports both DIRECT (bot.getInventory()) and DROP (survival drop at bot's feet) modes,
 * optional auto-equip (!macdo), 1.21+ item/enchant resolution without breaking Java 17 builds,
 * strict AccessGuard checks, material blocklist, and audit logging.
 */
public class BotKitService {
    public enum DeliveryMode {
        DIRECT,
        DROP;

        public static DeliveryMode parse(String raw, DeliveryMode fallback) {
            if (raw == null) return fallback;
            String s = raw.trim().toLowerCase(Locale.ROOT);
            if (s.equals("drop") || s.equals("tha") || s.equals("survival")) return DROP;
            if (s.equals("direct") || s.equals("give") || s.equals("inv")) return DIRECT;
            return fallback;
        }
    }

    public record KitDefinition(
            String id,
            String label,
            String description,
            String icon,
            Material displayMaterial,
            boolean clearFirst,
            boolean autoEquip,
            List<String> itemSpecs
    ) {}

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;
    private final BotActionService actions;
    private final BotApiService api;

    private File kitsFile;
    private FileConfiguration kitsConfig;
    private final Map<String, KitDefinition> kits = new LinkedHashMap<>();
    private final Map<String, List<String>> quickGroups = new LinkedHashMap<>();
    private final Set<String> blockedMaterials = new HashSet<>();

    private final Map<UUID, DeliveryMode> playerModePrefs = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> playerAutoEquipPrefs = new ConcurrentHashMap<>();

    public BotKitService(
            JavaPlugin plugin,
            PluginConfig config,
            LangManager lang,
            AccessGuard guard,
            BotActionService actions,
            BotApiService api
    ) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        this.actions = actions;
        this.api = api;
        reload();
    }

    public void reload() {
        this.kitsFile = new File(plugin.getDataFolder(), "kits.yml");
        com.touchsmp.bridge.config.YamlMigrationHelper.ensureAndMigrate(
                plugin, "kits.yml", kitsFile, Set.of("kits", "quick-give-groups")
        );
        this.kitsConfig = YamlConfiguration.loadConfiguration(kitsFile);
        this.kits.clear();
        this.quickGroups.clear();
        this.blockedMaterials.clear();

        for (String mat : kitsConfig.getStringList("settings.blocked-materials")) {
            if (mat != null && !mat.trim().isEmpty()) {
                blockedMaterials.add(mat.trim().toUpperCase(Locale.ROOT));
            }
        }

        ConfigurationSection groupSec = kitsConfig.getConfigurationSection("quick-give-groups");
        if (groupSec != null) {
            for (String key : groupSec.getKeys(false)) {
                List<String> items = new ArrayList<>();
                for (String it : groupSec.getStringList(key)) {
                    if (it != null && !it.trim().isEmpty()) items.add(it.trim().toUpperCase(Locale.ROOT));
                }
                if (!items.isEmpty()) quickGroups.put(key, items);
            }
        }

        ConfigurationSection kitSec = kitsConfig.getConfigurationSection("kits");
        if (kitSec != null) {
            for (String id : kitSec.getKeys(false)) {
                ConfigurationSection entry = kitSec.getConfigurationSection(id);
                if (entry == null) continue;
                String label = lang.color(entry.getString("label", "&f&l" + id));
                String desc = lang.color(entry.getString("description", ""));
                String icon = entry.getString("icon", config.getBedrockIcon("chest", "textures/blocks/chest_front.png"));
                Material dispMat = resolveMaterial(entry.getString("material", "CHEST"));
                if (dispMat == null || !dispMat.isItem()) dispMat = Material.CHEST;
                boolean clearFirst = entry.getBoolean("clear-first", false);
                boolean autoEquip = entry.getBoolean("auto-equip", false);
                List<String> specs = new ArrayList<>(entry.getStringList("items"));
                kits.put(id.toLowerCase(Locale.ROOT), new KitDefinition(id, label, desc, icon, dispMat, clearFirst, autoEquip, specs));
            }
        }
    }

    public List<KitDefinition> getKits() {
        return new ArrayList<>(kits.values());
    }

    public KitDefinition getKit(String id) {
        if (id == null) return null;
        return kits.get(id.trim().toLowerCase(Locale.ROOT));
    }

    public Map<String, List<String>> getQuickGroups() {
        return Collections.unmodifiableMap(quickGroups);
    }

    public int getMaxAmountPerGive() {
        return Math.max(1, Math.min(2304, kitsConfig.getInt("settings.max-amount-per-give", 256)));
    }

    public boolean isConfirmBeforeClear() {
        return kitsConfig.getBoolean("settings.confirm-before-clear", true);
    }

    public DeliveryMode getDefaultMode() {
        return DeliveryMode.parse(kitsConfig.getString("settings.default-mode", "direct"), DeliveryMode.DIRECT);
    }

    public DeliveryMode getPlayerMode(Player player) {
        if (player == null) return getDefaultMode();
        return playerModePrefs.getOrDefault(player.getUniqueId(), getDefaultMode());
    }

    public DeliveryMode togglePlayerMode(Player player) {
        DeliveryMode next = getPlayerMode(player) == DeliveryMode.DIRECT ? DeliveryMode.DROP : DeliveryMode.DIRECT;
        playerModePrefs.put(player.getUniqueId(), next);
        return next;
    }

    public boolean isPlayerAutoEquip(Player player) {
        if (player == null) return true;
        return playerAutoEquipPrefs.getOrDefault(player.getUniqueId(), true);
    }

    public boolean togglePlayerAutoEquip(Player player) {
        boolean next = !isPlayerAutoEquip(player);
        playerAutoEquipPrefs.put(player.getUniqueId(), next);
        return next;
    }

    public boolean giveKit(Player actor, String kitId) {
        return giveKit(actor, kitId, getPlayerMode(actor), null, null);
    }

    public boolean giveKit(Player actor, String kitId, DeliveryMode mode, Boolean autoEquipOverride) {
        return giveKit(actor, kitId, mode, autoEquipOverride, null);
    }

    public boolean giveKit(Player actor, String kitId, DeliveryMode mode, Boolean autoEquipOverride, String explicitBotName) {
        if (!guard.isAuthorized(actor, true, "kit.give")) return false;
        KitDefinition kit = getKit(kitId);
        if (kit == null) {
            actor.sendMessage(lang.msg("kit-not-found", "kit", kitId));
            return false;
        }
        Player bot = actions.findOnlineBot(explicitBotName);
        if (bot == null) {
            actor.sendMessage(lang.msg("bot-offline-server", "bot", actions.effectiveTargetName(explicitBotName)));
            return false;
        }

        List<ItemStack> stacks = new ArrayList<>();
        int skipped = 0;
        for (String spec : kit.itemSpecs()) {
            List<ItemStack> parsed = parseItemSpec(spec);
            if (parsed.isEmpty()) skipped++;
            else stacks.addAll(parsed);
        }

        if (stacks.isEmpty()) {
            actor.sendMessage(lang.msg("kit-empty", "kit", kit.id()));
            return false;
        }

        if (kit.clearFirst()) {
            bot.getInventory().clear();
        }

        deliverItems(bot, stacks, mode);
        plugin.getLogger().info("[Kit] " + actor.getName() + " delivered kit '" + kit.id()
                + "' (" + mode + ", " + stacks.size() + " stacks, skipped=" + skipped + ") -> " + bot.getName());

        String modeLabel = lang.get(mode == DeliveryMode.DROP ? "kits.mode-drop" : "kits.mode-direct");
        actor.sendMessage(lang.msg("kit-delivered",
                "kit", kit.label(),
                "bot", bot.getName(),
                "mode", modeLabel,
                "count", String.valueOf(stacks.size())));

        if (skipped > 0) {
            actor.sendMessage(lang.msg("kit-skipped-warn", "count", String.valueOf(skipped)));
        }

        boolean shouldEquip = autoEquipOverride != null ? autoEquipOverride : (kit.autoEquip() && isPlayerAutoEquip(actor));
        if (shouldEquip) {
            sendAutoEquipToBot(actor, explicitBotName, bot.getName());
        }
        return true;
    }

    public boolean giveCustomItem(
            Player actor,
            String materialName,
            int amount,
            boolean addBasicEnchants,
            boolean clearFirst,
            boolean autoEquip,
            DeliveryMode mode
    ) {
        return giveCustomItem(actor, materialName, amount, addBasicEnchants, clearFirst, autoEquip, mode, null);
    }

    public boolean giveCustomItem(
            Player actor,
            String materialName,
            int amount,
            boolean addBasicEnchants,
            boolean clearFirst,
            boolean autoEquip,
            DeliveryMode mode,
            String explicitBotName
    ) {
        if (!guard.isAuthorized(actor, true, "kit.custom-give")) return false;
        Player bot = actions.findOnlineBot(explicitBotName);
        if (bot == null) {
            actor.sendMessage(lang.msg("bot-offline-server", "bot", actions.effectiveTargetName(explicitBotName)));
            return false;
        }

        Material mat = resolveMaterial(materialName);
        if (mat == null || !mat.isItem() || mat.isAir()) {
            actor.sendMessage(lang.msg("kit-invalid-material", "item", String.valueOf(materialName)));
            return false;
        }
        if (blockedMaterials.contains(mat.name())) {
            actor.sendMessage(lang.msg("kit-blocked-material", "item", mat.name()));
            return false;
        }

        int safeAmount = Math.max(1, Math.min(getMaxAmountPerGive(), amount));
        List<ItemStack> stacks = buildStacks(mat, safeAmount, addBasicEnchants ? suggestEnchants(mat) : Map.of());

        if (clearFirst) {
            bot.getInventory().clear();
        }
        deliverItems(bot, stacks, mode);

        plugin.getLogger().info("[Kit] " + actor.getName() + " gave custom " + mat.name()
                + " x" + safeAmount + " (" + mode + ", enchant=" + addBasicEnchants
                + ", clear=" + clearFirst + ") -> " + bot.getName());

        String modeLabel = lang.get(mode == DeliveryMode.DROP ? "kits.mode-drop" : "kits.mode-direct");
        actor.sendMessage(lang.msg("kit-custom-delivered",
                "item", mat.name(),
                "amount", String.valueOf(safeAmount),
                "bot", bot.getName(),
                "mode", modeLabel));

        if (autoEquip) {
            sendAutoEquipToBot(actor, explicitBotName, bot.getName());
        }
        return true;
    }

    private void sendAutoEquipToBot(Player actor, String explicitBotName, String actualBotName) {
        String target = (explicitBotName != null && !explicitBotName.isBlank()) ? explicitBotName.trim() : null;
        com.touchsmp.bridge.api.BotNode node = api.resolveNodeForBotQuiet(target != null ? target : actualBotName);
        if (node == null) {
            return; // Avoid silently sending !macdo to a different bot node
        }
        com.touchsmp.bridge.api.ApiState st = api.getNodeState(node);
        if (st == com.touchsmp.bridge.api.ApiState.AUTH_FAILED
                || st == com.touchsmp.bridge.api.ApiState.INSTANCE_MISMATCH) {
            return;
        }
        api.sendCommandToBot(actor, target != null ? target : actualBotName,
                config.getMappedCommand("equip", "!macdo"), null);
    }

    private void deliverItems(Player bot, List<ItemStack> stacks, DeliveryMode mode) {
        if (mode == DeliveryMode.DROP) {
            for (ItemStack it : stacks) {
                Item dropped = bot.getWorld().dropItemNaturally(bot.getLocation(), it);
                dropped.setPickupDelay(0);
            }
            return;
        }
        for (ItemStack it : stacks) {
            Map<Integer, ItemStack> overflow = bot.getInventory().addItem(it);
            for (ItemStack left : overflow.values()) {
                Item dropped = bot.getWorld().dropItemNaturally(bot.getLocation(), left);
                dropped.setPickupDelay(0);
            }
        }
    }

    private List<ItemStack> parseItemSpec(String raw) {
        if (raw == null || raw.trim().isEmpty()) return List.of();
        String[] parts = raw.trim().split(":", 3);
        Material mat = resolveMaterial(parts[0]);
        if (mat == null || !mat.isItem() || mat.isAir() || blockedMaterials.contains(mat.name())) {
            return List.of();
        }
        int amount = 1;
        if (parts.length >= 2 && !parts[1].trim().isEmpty()) {
            try {
                amount = Math.max(1, Math.min(getMaxAmountPerGive(), Integer.parseInt(parts[1].trim())));
            } catch (NumberFormatException ignored) {}
        }
        Map<Enchantment, Integer> enchants = new LinkedHashMap<>();
        if (parts.length >= 3 && !parts[2].trim().isEmpty()) {
            for (String token : parts[2].split(",")) {
                String[] kv = token.trim().split("=", 2);
                if (kv.length != 2) continue;
                Enchantment ench = resolveEnchantment(kv[0].trim());
                if (ench == null) continue;
                try {
                    int lvl = Math.max(1, Math.min(10, Integer.parseInt(kv[1].trim())));
                    enchants.put(ench, lvl);
                } catch (NumberFormatException ignored) {}
            }
        }
        return buildStacks(mat, amount, enchants);
    }

    private List<ItemStack> buildStacks(Material mat, int amount, Map<Enchantment, Integer> enchants) {
        List<ItemStack> out = new ArrayList<>();
        int maxStack = Math.max(1, mat.getMaxStackSize());
        int remaining = amount;
        while (remaining > 0) {
            int qty = Math.min(maxStack, remaining);
            ItemStack item = new ItemStack(mat, qty);
            if (!enchants.isEmpty()) {
                for (Map.Entry<Enchantment, Integer> e : enchants.entrySet()) {
                    item.addUnsafeEnchantment(e.getKey(), e.getValue());
                }
            }
            out.add(item);
            remaining -= qty;
        }
        return out;
    }

    private Material resolveMaterial(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String clean = raw.trim().toUpperCase(Locale.ROOT).replace("MINECRAFT:", "");
        return Material.matchMaterial(clean);
    }

    private Enchantment resolveEnchantment(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String key = raw.trim().toLowerCase(Locale.ROOT).replace("minecraft:", "");
        try {
            return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private Map<Enchantment, Integer> suggestEnchants(Material mat) {
        Map<Enchantment, Integer> map = new LinkedHashMap<>();
        String name = mat.name();
        if (name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE") || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS")) {
            putEnch(map, "protection", 4);
            putEnch(map, "unbreaking", 3);
            putEnch(map, "mending", 1);
            if (name.endsWith("_BOOTS")) putEnch(map, "feather_falling", 4);
        } else if (name.endsWith("_SWORD")) {
            putEnch(map, "sharpness", 5);
            putEnch(map, "unbreaking", 3);
            putEnch(map, "mending", 1);
        } else if (name.endsWith("_AXE")) {
            putEnch(map, "sharpness", 5);
            putEnch(map, "efficiency", 5);
            putEnch(map, "unbreaking", 3);
            putEnch(map, "mending", 1);
        } else if (name.endsWith("_PICKAXE") || name.endsWith("_SHOVEL")) {
            putEnch(map, "efficiency", 5);
            putEnch(map, "unbreaking", 3);
            putEnch(map, "mending", 1);
        } else if (name.equals("BOW")) {
            putEnch(map, "power", 5);
            putEnch(map, "punch", 2);
            putEnch(map, "flame", 1);
            putEnch(map, "infinity", 1);
            putEnch(map, "unbreaking", 3);
        } else if (name.equals("CROSSBOW")) {
            putEnch(map, "quick_charge", 3);
            putEnch(map, "multishot", 1);
            putEnch(map, "unbreaking", 3);
            putEnch(map, "mending", 1);
        } else if (name.equals("TRIDENT")) {
            putEnch(map, "loyalty", 3);
            putEnch(map, "impaling", 5);
            putEnch(map, "unbreaking", 3);
            putEnch(map, "mending", 1);
        } else if (name.equals("MACE")) {
            putEnch(map, "density", 5);
            putEnch(map, "wind_burst", 1);
            putEnch(map, "unbreaking", 3);
            putEnch(map, "mending", 1);
        } else if (name.equals("ELYTRA") || name.equals("SHIELD")) {
            putEnch(map, "unbreaking", 3);
            putEnch(map, "mending", 1);
        }
        return map;
    }

    private void putEnch(Map<Enchantment, Integer> map, String key, int level) {
        Enchantment e = resolveEnchantment(key);
        if (e != null) map.put(e, level);
    }
}
