package com.touchsmp.client.data;

import java.util.List;

/**
 * All 11 standard Kits synced with TouchSmpBotBridge Server Plugin (kits.yml).
 * Supports Bridge (/bot kit <id>), OP (/give), and Survival Drop delivery modes.
 */
public final class KitCatalog {
    private static final java.util.regex.Pattern ENCH_PATTERN =
            java.util.regex.Pattern.compile("id:\"([a-z0-9_]+)\",lvl:(\\d+)s?");

    public record KitItem(String itemId, int count, String enchant120, boolean is121Only) {
        /**
         * Returns item NBT (1.20.4) or Data Component syntax (1.21.0-1.21.4) for OP /give.
         */
        public String giveSuffix(boolean use121) {
            if (!use121) {
                return enchant120 == null ? "" : enchant120;
            }
            if ("firework_rocket".equals(itemId)) {
                return "[minecraft:fireworks={flight_duration:1}]";
            }
            if ("mace".equals(itemId)) {
                return "[minecraft:enchantments={levels:{\"minecraft:density\":5,\"minecraft:wind_burst\":1,\"minecraft:unbreaking\":3,\"minecraft:mending\":1}}]";
            }
            if (enchant120 == null || enchant120.isBlank()) {
                return "";
            }
            java.util.regex.Matcher m = ENCH_PATTERN.matcher(enchant120);
            StringBuilder sb = new StringBuilder();
            while (m.find()) {
                if (sb.length() > 0) sb.append(',');
                sb.append("\"minecraft:").append(m.group(1)).append("\":").append(m.group(2));
            }
            if (sb.length() == 0) {
                return "";
            }
            return "[minecraft:enchantments={levels:{" + sb + "}}]";
        }
    }

    public record KitDef(String id, String labelVi, String labelEn, String descVi, String descEn,
                         boolean autoEquipDefault, int accentColor, List<KitItem> items) {
        public String label(boolean vi) {
            return vi ? labelVi : labelEn;
        }

        public String desc(boolean vi) {
            return vi ? descVi : descEn;
        }
    }

    public static final List<KitDef> KITS = List.of(
        new KitDef("pvp-full", "★ PvP Full", "★ PvP Full",
            "Giáp Netherite + Vũ khí + Dụng cụ + 8 Totem + Combat/Anchor",
            "Netherite Armor + Weapons + Tools + 8 Totems + Combat/Anchor", true, 0xFFEF5350, List.of(
                new KitItem("netherite_helmet", 1, "{Enchantments:[{id:\"protection\",lvl:4s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s},{id:\"respiration\",lvl:3s},{id:\"aqua_affinity\",lvl:1s}]}", false),
                new KitItem("netherite_chestplate", 1, "{Enchantments:[{id:\"protection\",lvl:4s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("netherite_leggings", 1, "{Enchantments:[{id:\"protection\",lvl:4s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s},{id:\"swift_sneak\",lvl:3s}]}", false),
                new KitItem("netherite_boots", 1, "{Enchantments:[{id:\"protection\",lvl:4s},{id:\"unbreaking\",lvl:3s},{id:\"feather_falling\",lvl:4s},{id:\"depth_strider\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("elytra", 1, "{Enchantments:[{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("shield", 1, "{Enchantments:[{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("netherite_sword", 1, "{Enchantments:[{id:\"sharpness\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s},{id:\"sweeping_edge\",lvl:3s}]}", false),
                new KitItem("netherite_axe", 1, "{Enchantments:[{id:\"sharpness\",lvl:5s},{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("bow", 1, "{Enchantments:[{id:\"power\",lvl:5s},{id:\"punch\",lvl:2s},{id:\"flame\",lvl:1s},{id:\"infinity\",lvl:1s},{id:\"unbreaking\",lvl:3s}]}", false),
                new KitItem("crossbow", 1, "{Enchantments:[{id:\"quick_charge\",lvl:3s},{id:\"multishot\",lvl:1s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("trident", 1, "{Enchantments:[{id:\"loyalty\",lvl:3s},{id:\"impaling\",lvl:5s},{id:\"channeling\",lvl:1s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("mace", 1, "", true),
                new KitItem("netherite_pickaxe", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"fortune\",lvl:3s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("netherite_shovel", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("shears", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("totem_of_undying", 8, "", false),
                new KitItem("enchanted_golden_apple", 32, "", false),
                new KitItem("golden_apple", 64, "", false),
                new KitItem("golden_carrot", 64, "", false),
                new KitItem("end_crystal", 64, "", false),
                new KitItem("obsidian", 64, "", false),
                new KitItem("respawn_anchor", 64, "", false),
                new KitItem("glowstone", 64, "", false),
                new KitItem("wind_charge", 64, "", true),
                new KitItem("firework_rocket", 64, "", false),
                new KitItem("ender_pearl", 16, "", false),
                new KitItem("cobweb", 32, "", false),
                new KitItem("water_bucket", 1, "", false),
                new KitItem("powder_snow_bucket", 1, "", false),
                new KitItem("cobblestone", 64, "", false),
                new KitItem("torch", 64, "", false),
                new KitItem("arrow", 64, "", false)
            )),
        new KitDef("supply", "★ Tiếp Tế", "★ Supply",
            "8 Totem • Táo E/Vàng • Crystal • Obs • Pháo • Pearl",
            "8 Totem • Gapples • Crystal • Obs • Fireworks • Pearls", false, 0xFFFFCA28, List.of(
                new KitItem("totem_of_undying", 8, "", false),
                new KitItem("enchanted_golden_apple", 32, "", false),
                new KitItem("golden_apple", 64, "", false),
                new KitItem("golden_carrot", 64, "", false),
                new KitItem("end_crystal", 64, "", false),
                new KitItem("obsidian", 64, "", false),
                new KitItem("firework_rocket", 64, "", false),
                new KitItem("ender_pearl", 16, "", false)
            )),
        new KitDef("mining", "★ Đào Mỏ", "★ Mining",
            "Cúp • Rìu • Xẻng • Kéo • Shield • 64 Gỗ/Đá/Đuốc • Nước/Tuyết • Pearl",
            "Pick • Axe • Shovel • Shears • Shield • Log/Cobble/Torch • Buckets • Pearls", true, 0xFF4FC3F7, List.of(
                new KitItem("netherite_pickaxe", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"fortune\",lvl:3s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("netherite_axe", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("netherite_shovel", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("shears", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("shield", 1, "{Enchantments:[{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("oak_log", 64, "", false),
                new KitItem("cobblestone", 64, "", false),
                new KitItem("torch", 64, "", false),
                new KitItem("water_bucket", 1, "", false),
                new KitItem("powder_snow_bucket", 1, "", false),
                new KitItem("ender_pearl", 16, "", false),
                new KitItem("golden_carrot", 64, "", false)
            )),
        new KitDef("armor", "Giáp & 8 Totem", "Armor & 8 Totem",
            "Full Giáp Netherite + Elytra + Shield + 8 Totem",
            "Full Netherite + Elytra + Shield + 8 Totems", true, 0xFF26C6DA, List.of(
                new KitItem("netherite_helmet", 1, "{Enchantments:[{id:\"protection\",lvl:4s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("netherite_chestplate", 1, "{Enchantments:[{id:\"protection\",lvl:4s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("netherite_leggings", 1, "{Enchantments:[{id:\"protection\",lvl:4s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("netherite_boots", 1, "{Enchantments:[{id:\"protection\",lvl:4s},{id:\"unbreaking\",lvl:3s},{id:\"feather_falling\",lvl:4s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("shield", 1, "{Enchantments:[{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("elytra", 1, "{Enchantments:[{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("totem_of_undying", 8, "", false)
            )),
        new KitDef("weapons", "Vũ Khí + Mace", "Weapons + Mace",
            "Kiếm • Rìu • Cung • Nỏ • Đinh ba • Mace (1.21+)",
            "Sword • Axe • Bow • Crossbow • Trident • Mace", true, 0xFFFF7043, List.of(
                new KitItem("netherite_sword", 1, "{Enchantments:[{id:\"sharpness\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s},{id:\"sweeping_edge\",lvl:3s},{id:\"knockback\",lvl:1s}]}", false),
                new KitItem("netherite_axe", 1, "{Enchantments:[{id:\"sharpness\",lvl:5s},{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("bow", 1, "{Enchantments:[{id:\"power\",lvl:5s},{id:\"punch\",lvl:2s},{id:\"flame\",lvl:1s},{id:\"infinity\",lvl:1s},{id:\"unbreaking\",lvl:3s}]}", false),
                new KitItem("crossbow", 1, "{Enchantments:[{id:\"quick_charge\",lvl:3s},{id:\"multishot\",lvl:1s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("trident", 1, "{Enchantments:[{id:\"loyalty\",lvl:3s},{id:\"impaling\",lvl:5s},{id:\"channeling\",lvl:1s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("mace", 1, "", true),
                new KitItem("arrow", 64, "", false)
            )),
        new KitDef("combat", "Nhóm Combat", "Combat Pack",
            "64 Obs • 64 Anchor • Crystal • Glow • Wind • Pháo • Pearl • Tơ",
            "64 Obs • 64 Anchor • Crystal • Glow • Wind • Fireworks • Pearl • Web", false, 0xFFAB47BC, List.of(
                new KitItem("obsidian", 64, "", false),
                new KitItem("respawn_anchor", 64, "", false),
                new KitItem("end_crystal", 64, "", false),
                new KitItem("glowstone", 64, "", false),
                new KitItem("wind_charge", 64, "", true),
                new KitItem("firework_rocket", 64, "", false),
                new KitItem("ender_pearl", 16, "", false),
                new KitItem("cobweb", 32, "", false)
            )),
        new KitDef("mlg", "Nhóm MLG", "MLG Pack",
            "Nước • Tuyết • 64 Đá/Gỗ/Đuốc • Cúp • Xẻng • Kéo",
            "Water • Powder Snow • 64 Cobble/Log/Torch • Pick • Shovel • Shears", false, 0xFF29B6F6, List.of(
                new KitItem("water_bucket", 1, "", false),
                new KitItem("powder_snow_bucket", 1, "", false),
                new KitItem("cobblestone", 64, "", false),
                new KitItem("oak_log", 64, "", false),
                new KitItem("torch", 64, "", false),
                new KitItem("netherite_pickaxe", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("netherite_shovel", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false),
                new KitItem("shears", 1, "{Enchantments:[{id:\"efficiency\",lvl:5s},{id:\"unbreaking\",lvl:3s},{id:\"mending\",lvl:1s}]}", false)
            )),
        new KitDef("food", "Thực Phẩm", "Food Pack",
            "32 Táo E • 64 Táo vàng • 64 Cà rốt vàng",
            "32 EGapple • 64 Gapple • 64 Golden Carrot", false, 0xFF66BB6A, List.of(
                new KitItem("enchanted_golden_apple", 32, "", false),
                new KitItem("golden_apple", 64, "", false),
                new KitItem("golden_carrot", 64, "", false)
            )),
        new KitDef("quick-totem", "+8 Totem", "+8 Totem",
            "Bơm nhanh 8 Totem of Undying", "Quick 8 Totem of Undying", false, 0xFFFFEE58, List.of(
                new KitItem("totem_of_undying", 8, "", false)
            )),
        new KitDef("quick-firework", "+64 Pháo Hoa", "+64 Fireworks",
            "Bơm nhanh 64 Firework Rocket", "Quick 64 Firework Rockets", false, 0xFF90CAF9, List.of(
                new KitItem("firework_rocket", 64, "", false)
            )),
        new KitDef("quick-crystal", "+64 Crystal", "+64 Crystals",
            "Bơm nhanh 64 End Crystal", "Quick 64 End Crystals", false, 0xFFCE93D8, List.of(
                new KitItem("end_crystal", 64, "", false)
            )),
        new KitDef("quick-wind64", "+64 Wind (1.21+)", "+64 Wind (1.21+)",
            "Bơm nhanh 64 Wind Charge (1.21+)", "Quick 64 Wind Charges (1.21+)", false, 0xFF81D4FA, List.of(
                new KitItem("wind_charge", 64, "", true)
            ))
    );

    private KitCatalog() {
    }
}
