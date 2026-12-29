package com.touchsmp.bridge.ui.java;

import com.touchsmp.bridge.action.BotActionService;
import com.touchsmp.bridge.action.ChatPromptManager;
import com.touchsmp.bridge.api.BotApiService;
import com.touchsmp.bridge.api.BotStateSnapshot;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.hud.BotHudService;
import com.touchsmp.bridge.kit.BotKitService;
import com.touchsmp.bridge.security.AccessGuard;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Mouse & keyboard optimized Server-side Java Chest GUI covering ALL 74 Bot commands
 * across 5 clean categories + Server-Native Kits & Shift+Click bot inventory priority.
 * (Distinct from the optional Java Client Mod.)
 */
public class JavaGuiMenu implements Listener {
    private static final int PAGE_SIZE = 28;
    private static final int[] CONTENT_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;
    private final BotApiService api;
    private final BotActionService actions;
    private final BotKitService kits;
    private final BotHudService hud;
    private final ChatPromptManager prompts;
    private final Runnable onReload;

    public JavaGuiMenu(
            PluginConfig config,
            LangManager lang,
            AccessGuard guard,
            BotApiService api,
            BotActionService actions,
            BotKitService kits,
            BotHudService hud,
            ChatPromptManager prompts,
            Runnable onReload
    ) {
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        this.api = api;
        this.actions = actions;
        this.kits = kits;
        this.hud = hud;
        this.prompts = prompts;
        this.onReload = onReload;
    }

    private String cmd(String key, String fallback) { return config.getMappedCommand(key, fallback); }

    public void openMainMenu(Player player) {
        if (!guard.isAuthorized(player, true, "java.main")) return;
        api.fetchState(player, () -> showMainHub(player));
    }

    public void openQuickMenuDirect(Player player) {
        if (!guard.isAuthorized(player, true, "java.quick")) return;
        openQuickMenu(player);
    }

    public void openKitsMenuDirect(Player player) {
        if (!guard.isAuthorized(player, true, "java.kits")) return;
        openKitsMenu(player);
    }

    private BridgeMenuHolder createMenu(int size, String title) {
        BridgeMenuHolder holder = new BridgeMenuHolder();
        Inventory inv = Bukkit.createInventory(holder, size, title.length() > 32 ? title.substring(0, 32) : title);
        holder.setInventory(inv);
        ItemStack glass = makeItem(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < size; i++) inv.setItem(i, glass);
        return holder;
    }

    private void showMainHub(Player player) {
        if (!guard.isAuthorized(player)) return;
        BridgeMenuHolder h = createMenu(54, lang.get("menus.main.title"));
        Inventory inv = h.getInventory();
        setButton(inv, h, 4, Material.NETHER_STAR, "&e&l" + actions.getActiveBotName(),
                splitLines(actions.getStatusSummary(player)), () -> api.handshake(player, ok -> showMainHub(player)));

        setSplitButton(inv, h, 19, Material.CLOCK, lang.get("menus.main.btn-quick"), () -> openQuickMenu(player));
        setSplitButton(inv, h, 20, Material.TOTEM_OF_UNDYING, lang.get("menus.main.btn-kits"), () -> openKitsMenu(player));
        setSplitButton(inv, h, 21, Material.ENDER_PEARL, lang.get("menus.main.btn-tp"), () -> openMoveMenu(player));
        setSplitButton(inv, h, 22, Material.DIAMOND_PICKAXE, lang.get("menus.main.btn-mine"), () -> openGatherSurvivalMenu(player));
        setSplitButton(inv, h, 23, Material.CHEST, lang.get("menus.main.btn-inv"), () -> openInventoryMenu(player));
        setSplitButton(inv, h, 24, Material.DIAMOND_SWORD, lang.get("menus.main.btn-pvp"), () -> openCombatMenu(player));
        setSplitButton(inv, h, 25, Material.COMPASS, lang.get("menus.main.btn-players"), () -> openPlayerListMenu(player, 0));

        setSplitButton(inv, h, 29, Material.WRITABLE_BOOK, lang.get("menus.main.btn-chat"), () -> openSystemChatMenu(player, 0));
        setSplitButton(inv, h, 30, Material.REDSTONE_TORCH, lang.get("menus.main.btn-power"), () -> openPowerMenu(player));
        setSplitButton(inv, h, 31, Material.NAME_TAG, lang.get("menus.main.btn-security"), () -> openSecurityMenu(player));
        String hudState = hud.isEnabledFor(player) ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label");
        setSplitButton(inv, h, 32, Material.SPYGLASS, lang.get("menus.main.btn-hud", "state", hudState), () -> {
            hud.toggle(player); showMainHub(player);
        });
        setSplitButton(inv, h, 33, Material.EMERALD, lang.get("menus.main.btn-ping"), () -> api.handshake(player, ok -> showMainHub(player)));
        setButton(inv, h, 49, Material.BARRIER, lang.get("menus.close"), List.of(), player::closeInventory);
        player.openInventory(inv);
    }

    private void openQuickMenu(Player player) {
        BridgeMenuHolder h = createMenu(45, lang.get("menus.quick.title"));
        Inventory inv = h.getInventory();
        String cStop = cmd("stop", "!dung"), cResume = cmd("resume", "!tiep"), cGuard = cmd("guard", "!hove");
        String cCome = cmd("come", "!den"), cEat = cmd("eat", "!an"), cEquip = cmd("equip", "!macdo");
        String cReturn = cmd("return_home", "!ve"), cStatus = cmd("status", "!trangthai");

        setSplitButton(inv, h, 10, Material.RED_CONCRETE, lang.get("menus.quick.btn-stop", "cmd", cStop), () -> api.sendCommand(player, cStop));
        setSplitButton(inv, h, 11, Material.SLIME_BALL, lang.get("menus.quick.btn-unstuck"), () -> api.sendCommand(player, actions.getUnstuckCommand()));
        setSplitButton(inv, h, 12, Material.TOTEM_OF_UNDYING, lang.get("menus.quick.btn-guard", "cmd", cGuard), () -> api.sendCommand(player, cGuard));
        setSplitButton(inv, h, 13, Material.TOTEM_OF_UNDYING, lang.get("menus.quick.btn-totem"), () -> api.sendCommand(player, actions.getTotemCommand()));
        setSplitButton(inv, h, 14, Material.SHIELD, lang.get("menus.quick.btn-shield"), () -> api.sendCommand(player, actions.getShieldCommand("on")));
        setSplitButton(inv, h, 15, Material.FEATHER, lang.get("menus.quick.btn-retreat"), () -> api.sendCommand(player, actions.getRetreatCommand(24)));
        setSplitButton(inv, h, 16, Material.ENDER_PEARL, lang.get("menus.quick.btn-pull"), () -> actions.teleportBotToPlayer(player));

        setSplitButton(inv, h, 28, Material.TOTEM_OF_UNDYING, lang.get("menus.quick.btn-kit-totem"), () -> kits.giveKit(player, "quick-totem"));
        setSplitButton(inv, h, 29, Material.ENCHANTED_GOLDEN_APPLE, lang.get("menus.quick.btn-kit-supply"), () -> kits.giveKit(player, "supply"));
        setSplitButton(inv, h, 30, Material.NETHERITE_SWORD, lang.get("menus.quick.btn-kit-pvp"), () -> kits.giveKit(player, "pvp-full"));
        setSplitButton(inv, h, 31, Material.LIME_CONCRETE, lang.get("menus.quick.btn-resume", "cmd", cResume), () -> api.sendCommand(player, cResume));
        setSplitButton(inv, h, 32, Material.GOLDEN_APPLE, lang.get("menus.quick.btn-eat", "cmd", cEat), () -> api.sendCommand(player, cEat));
        setSplitButton(inv, h, 33, Material.DIAMOND_CHESTPLATE, lang.get("menus.quick.btn-equip", "cmd", cEquip), () -> api.sendCommand(player, cEquip));
        setSplitButton(inv, h, 34, Material.PAPER, lang.get("menus.quick.btn-status", "cmd", cStatus), () -> api.sendCommand(player, cStatus));

        setButton(inv, h, 40, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        player.openInventory(inv);
    }

    private void openKitsMenu(Player player) {
        List<BotKitService.KitDefinition> kitList = kits.getKits();
        BotKitService.DeliveryMode mode = kits.getPlayerMode(player);
        String modeLbl = lang.get(mode == BotKitService.DeliveryMode.DROP ? "kits.mode-drop" : "kits.mode-direct");
        String eqLbl = kits.isPlayerAutoEquip(player) ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label");

        BridgeMenuHolder h = createMenu(54, lang.get("kits.title"));
        Inventory inv = h.getInventory();
        setSplitButton(inv, h, 2, Material.EMERALD, lang.get("kits.btn-custom-give"), () ->
                prompts.prompt(player, lang.msg("prompt-custom-give"),
                        input -> {
                            String[] parts = input.trim().split("\\s+");
                            int amount = 64;
                            if (parts.length >= 2) try { amount = Integer.parseInt(parts[1]); } catch (NumberFormatException ignored) {}
                            kits.giveCustomItem(player, parts[0], amount, false, false, kits.isPlayerAutoEquip(player), kits.getPlayerMode(player));
                            openKitsMenu(player);
                        }, () -> openKitsMenu(player)));
        setSplitButton(inv, h, 4, Material.CHEST, lang.get("kits.btn-toggle-mode", "mode", modeLbl), () -> { kits.togglePlayerMode(player); openKitsMenu(player); });
        setSplitButton(inv, h, 6, Material.DIAMOND_CHESTPLATE, lang.get("kits.btn-toggle-equip", "state", eqLbl), () -> { kits.togglePlayerAutoEquip(player); openKitsMenu(player); });

        for (int i = 0; i < kitList.size() && i < CONTENT_SLOTS.length; i++) {
            BotKitService.KitDefinition k = kitList.get(i);
            List<String> lore = new ArrayList<>();
            if (!k.description().isEmpty()) lore.add(k.description());
            lore.add("&7/bot kit " + k.id());
            lore.add("&7Mode: " + modeLbl);
            setButton(inv, h, CONTENT_SLOTS[i], k.displayMaterial(), k.label(), lore, () -> kits.giveKit(player, k.id()));
        }
        setButton(inv, h, 49, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        player.openInventory(inv);
    }

    // Group 1: All 21 Movement & Teleport commands
    private void openMoveMenu(Player player) {
        BridgeMenuHolder h = createMenu(54, lang.get("menus.tp.title"));
        Inventory inv = h.getInventory();
        String myCoords = actions.formatCoords(player.getLocation());
        String cGoto = cmd("goto", "!goto");

        setButton(inv, h, 4, Material.NETHER_STAR, "&b&l" + actions.getActiveBotName(),
                List.of(lang.get("menus.tp.your-coords", "coords", myCoords)), null);
        setSplitButton(inv, h, 10, Material.ENDER_PEARL, lang.get("menus.tp.btn-pull"), () -> { player.closeInventory(); actions.teleportBotToPlayer(player); });
        setSplitButton(inv, h, 11, Material.ENDER_EYE, lang.get("menus.tp.btn-go"), () -> { player.closeInventory(); actions.teleportPlayerToBot(player); });
        setSplitButton(inv, h, 12, Material.COMPASS, lang.get("menus.tp.btn-walk-dir"), () -> openWalkDirMenu(player));
        setSplitButton(inv, h, 13, Material.COMPASS, lang.get("menus.tp.btn-walk", "cmd", cGoto, "coords", myCoords), () -> api.sendCommand(player, cGoto + " " + myCoords));
        setSplitButton(inv, h, 14, Material.PAPER, lang.get("menus.tp.btn-goto-input"), () ->
                prompts.prompt(player, lang.msg("prompt-goto", "coords", myCoords),
                        in -> { api.sendCommand(player, cGoto + " " + in); openMoveMenu(player); }, () -> openMoveMenu(player)));
        setSplitButton(inv, h, 15, Material.EMERALD, lang.get("menus.tp.btn-come", "cmd", cmd("come", "!den")), () -> api.sendCommand(player, cmd("come", "!den") + " " + player.getName()));
        setSplitButton(inv, h, 16, Material.NAME_TAG, lang.get("menus.tp.btn-follow"), () -> api.sendCommand(player, actions.getFollowCommand(player.getName())));

        setSplitButton(inv, h, 19, Material.RED_BED, lang.get("menus.tp.btn-sethome"), () -> api.sendCommand(player, actions.getSetHomeCommand()));
        setSplitButton(inv, h, 20, Material.BLUE_BED, lang.get("menus.tp.btn-home-go"), () -> api.sendCommand(player, actions.getHomeCommand(null)));
        setSplitButton(inv, h, 21, Material.CLOCK, "&e&l!patrol 12", () -> api.sendCommand(player, actions.getPatrolCommand("12")));
        setSplitButton(inv, h, 22, Material.RECOVERY_COMPASS, "&e&l!circle 12", () -> api.sendCommand(player, actions.getCircleCommand("12")));
        setSplitButton(inv, h, 23, Material.SLIME_BALL, lang.get("menus.tp.btn-unstuck"), () -> api.sendCommand(player, actions.getUnstuckCommand()));
        setSplitButton(inv, h, 24, Material.ARROW, lang.get("menus.tp.btn-back"), () -> api.sendCommand(player, actions.getBackCommand()));
        setSplitButton(inv, h, 25, Material.FEATHER, "&a&l!sprint on/off", () ->
                prompts.prompt(player, "&eNhập &bon&e hoặc &boff&e cho !sprint:", in -> api.sendCommand(player, actions.getSprintCommand(in)), () -> openMoveMenu(player)));

        setSplitButton(inv, h, 28, Material.NETHER_STAR, lang.get("menus.tp.btn-tpa-me", "player", player.getName()), () -> api.sendCommand(player, actions.getTpaCommand(player)));
        setSplitButton(inv, h, 29, Material.EMERALD, lang.get("menus.tp.btn-tpaccept"), () -> api.sendCommand(player, actions.getTpAcceptCommand()));
        setSplitButton(inv, h, 30, Material.REDSTONE, lang.get("menus.tp.btn-tpdeny"), () -> api.sendCommand(player, actions.getTpDenyCommand()));
        setSplitButton(inv, h, 31, Material.BARRIER, lang.get("menus.tp.btn-tpcancel"), () -> api.sendCommand(player, actions.getTpCancelCommand()));
        setSplitButton(inv, h, 32, Material.REDSTONE_TORCH, lang.get("menus.tp.btn-spawn"), () -> api.sendCommand(player, actions.getSpawnCommand()));
        setSplitButton(inv, h, 33, Material.WRITABLE_BOOK, lang.get("menus.tp.btn-warp"), () ->
                prompts.prompt(player, "&eNhập tên warp:", in -> api.sendCommand(player, actions.getWarpCommand(in)), () -> openMoveMenu(player)));
        setSplitButton(inv, h, 34, Material.SPYGLASS, lang.get("menus.tp.btn-look"), () -> api.sendCommand(player, actions.getLookCommand(player.getName())));

        setButton(inv, h, 38, Material.LEATHER_BOOTS, lang.get("menus.quick.btn-sneak"), List.of(), () -> api.sendCommand(player, actions.getSneakCommand()));
        setButton(inv, h, 40, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        setButton(inv, h, 41, Material.SLIME_BLOCK, lang.get("menus.quick.btn-jump"), List.of(), () -> api.sendCommand(player, actions.getJumpCommand()));
        setButton(inv, h, 42, Material.MAP, "&b&l!pos", List.of(), () -> api.sendCommand(player, actions.getPosCommand()));
        player.openInventory(inv);
    }

    private void openWalkDirMenu(Player player) {
        BridgeMenuHolder h = createMenu(36, lang.get("menus.tp.dir-form-title"));
        Inventory inv = h.getInventory();
        setButton(inv, h, 4, Material.COMPASS, "&b&l" + lang.get("menus.tp.dir-north") + " (24)", List.of("&7!di bac 24"), () -> api.sendCommand(player, actions.getWalkDirCommand("bac", 24)));
        setButton(inv, h, 12, Material.COMPASS, "&b&l" + lang.get("menus.tp.dir-west") + " (24)", List.of("&7!di tay 24"), () -> api.sendCommand(player, actions.getWalkDirCommand("tay", 24)));
        setButton(inv, h, 14, Material.COMPASS, "&b&l" + lang.get("menus.tp.dir-east") + " (24)", List.of("&7!di dong 24"), () -> api.sendCommand(player, actions.getWalkDirCommand("dong", 24)));
        setButton(inv, h, 22, Material.COMPASS, "&b&l" + lang.get("menus.tp.dir-south") + " (24)", List.of("&7!di nam 24"), () -> api.sendCommand(player, actions.getWalkDirCommand("nam", 24)));
        setButton(inv, h, 31, Material.ARROW, lang.get("menus.back"), List.of(), () -> openMoveMenu(player));
        player.openInventory(inv);
    }

    // Group 2: All 18 Gather, Farm & Survival commands
    private void openGatherSurvivalMenu(Player player) {
        BridgeMenuHolder h = createMenu(54, lang.get("menus.mine.title"));
        Inventory inv = h.getInventory();
        setSplitButton(inv, h, 4, Material.DIAMOND_PICKAXE, lang.get("menus.mine.btn-custom"), () -> openMineBlockPicker(player, 0));

        setSplitButton(inv, h, 10, Material.IRON_AXE, lang.get("menus.gather.btn-chop"), () -> api.sendCommand(player, actions.getChopCommand(null, null)));
        setSplitButton(inv, h, 11, Material.WHEAT, lang.get("menus.gather.btn-farm"), () -> api.sendCommand(player, actions.getFarmCommand(null, null)));
        setSplitButton(inv, h, 12, Material.WHEAT_SEEDS, lang.get("menus.gather.btn-plant"), () -> api.sendCommand(player, actions.getPlantCommand(null)));
        setSplitButton(inv, h, 13, Material.IRON_SWORD, lang.get("menus.gather.btn-hunt"), () -> api.sendCommand(player, actions.getHuntCommand("hostile")));
        setSplitButton(inv, h, 14, Material.FISHING_ROD, lang.get("menus.gather.btn-fish"), () -> api.sendCommand(player, actions.getFishCommand(null)));
        setSplitButton(inv, h, 15, Material.HOPPER, lang.get("menus.gather.btn-pickup"), () -> api.sendCommand(player, actions.getPickupCommand(16)));
        setSplitButton(inv, h, 16, Material.CRAFTING_TABLE, lang.get("menus.gather.btn-craft"), () ->
                prompts.prompt(player, "&eNhập <vật_phẩm> [số_lượng] cho !craft:", in -> {
                    String[] p = in.trim().split("\\s+", 2); api.sendCommand(player, actions.getCraftCommand(p[0], p.length > 1 ? p[1] : null));
                }, () -> openGatherSurvivalMenu(player)));

        setSplitButton(inv, h, 19, Material.FURNACE, lang.get("menus.gather.btn-smelt"), () ->
                prompts.prompt(player, "&eNhập <vật_phẩm> [số_lượng] cho !smelt:", in -> {
                    String[] p = in.trim().split("\\s+", 2); api.sendCommand(player, actions.getSmeltCommand(p[0], p.length > 1 ? p[1] : null));
                }, () -> openGatherSurvivalMenu(player)));
        setSplitButton(inv, h, 20, Material.STONE_PICKAXE, lang.get("menus.gather.btn-tunnel"), () -> api.sendCommand(player, actions.getTunnelCommand("bac", 16)));
        setSplitButton(inv, h, 21, Material.COBBLESTONE, lang.get("menus.gather.btn-pillar"), () -> api.sendCommand(player, actions.getPillarCommand(3)));
        setSplitButton(inv, h, 22, Material.COMPASS, lang.get("menus.gather.btn-scan"), () ->
                prompts.prompt(player, "&eNhập tên khối cho !scan:", in -> api.sendCommand(player, actions.getScanCommand(in, 24)), () -> openGatherSurvivalMenu(player)));
        setSplitButton(inv, h, 23, Material.TRIPWIRE_HOOK, lang.get("menus.gather.btn-use"), () -> api.sendCommand(player, actions.getUseCommand(null)));
        setSplitButton(inv, h, 24, Material.RED_BED, lang.get("menus.gather.btn-sleep"), () -> api.sendCommand(player, actions.getSleepCommand()));
        setSplitButton(inv, h, 25, Material.TOTEM_OF_UNDYING, lang.get("menus.gather.btn-respawn"), () -> api.sendCommand(player, actions.getRespawnCommand()));

        setSplitButton(inv, h, 29, Material.CLOCK, lang.get("menus.gather.btn-afk"), () -> api.sendCommand(player, actions.getAfkCommand("on")));
        setSplitButton(inv, h, 31, Material.NETHERITE_SWORD, lang.get("menus.gather.btn-attack-mob"), () ->
                api.sendCommand(player, actions.getAttackMobCommand(config.getSessionBoolean("enable-mob-combat", true) ? "off" : "on")));
        setSplitButton(inv, h, 33, Material.FEATHER, lang.get("menus.gather.btn-wander"), () ->
                api.sendCommand(player, actions.getWanderCommand(config.getSessionBoolean("enable-wander", true) ? "off" : "on")));

        List<BotActionService.QuickFarmEntry> farms = actions.getQuickFarms();
        for (int i = 0; i < Math.min(6, farms.size()); i++) {
            BotActionService.QuickFarmEntry f = farms.get(i);
            setButton(inv, h, 37 + i, guessMaterial(f.command(), Material.IRON_PICKAXE), f.label(), List.of("&f" + f.command()), () -> api.sendCommand(player, f.command()));
        }

        setSplitButton(inv, h, 47, Material.CHEST, lang.get("menus.mine.btn-return", "cmd", cmd("return_home", "!ve")), () -> api.sendCommand(player, cmd("return_home", "!ve")));
        setButton(inv, h, 49, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        setSplitButton(inv, h, 51, Material.REDSTONE_BLOCK, lang.get("menus.mine.btn-cancel", "cmd", cmd("cancel_task", "!dung")), () -> api.sendCommand(player, cmd("cancel_task", "!dung")));
        player.openInventory(inv);
    }

    private void openMineBlockPicker(Player player, int page) {
        List<String> blocks = config.getMiningBlocks();
        int maxPage = Math.max(0, (blocks.size() - 1) / PAGE_SIZE);
        int curPage = Math.max(0, Math.min(page, maxPage));
        BridgeMenuHolder h = createMenu(54, lang.get("menus.mine.form-title"));
        Inventory inv = h.getInventory();
        int start = curPage * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < blocks.size(); i++) {
            String block = blocks.get(start + i);
            Material mat = Material.matchMaterial(block.toUpperCase(Locale.ROOT));
            if (mat == null || !mat.isItem()) mat = Material.STONE;
            setButton(inv, h, CONTENT_SLOTS[i], mat, "&e&l" + block, List.of(lang.get("menus.click-pick-amount")), () -> openMineAmountPicker(player, block));
        }
        setButton(inv, h, 48, Material.WRITABLE_BOOK, lang.get("menus.mine.btn-type-block"), List.of(), () ->
                prompts.prompt(player, lang.msg("prompt-mine-block"), in -> openMineAmountPicker(player, in.trim()), () -> openMineBlockPicker(player, curPage)));
        setButton(inv, h, 49, Material.ARROW, lang.get("menus.back"), List.of(), () -> openGatherSurvivalMenu(player));
        if (curPage > 0) setButton(inv, h, 45, Material.SPECTRAL_ARROW, lang.get("menus.prev-page"), List.of(), () -> openMineBlockPicker(player, curPage - 1));
        if (curPage < maxPage) setButton(inv, h, 53, Material.SPECTRAL_ARROW, lang.get("menus.next-page"), List.of(), () -> openMineBlockPicker(player, curPage + 1));
        player.openInventory(inv);
    }

    private void openMineAmountPicker(Player player, String block) {
        List<String> counts = config.getMiningCounts();
        String cMine = cmd("mine", "!dao");
        BridgeMenuHolder h = createMenu(36, lang.get("menus.mine.form-title") + ": " + block);
        Inventory inv = h.getInventory();
        setButton(inv, h, 4, Material.NETHERITE_PICKAXE, "&d&l" + block + " (" + lang.get("menus.mine.unlimited-label") + ")",
                List.of("&f" + cMine + " " + block), () -> { api.sendCommand(player, cMine + " " + block); openGatherSurvivalMenu(player); });
        int[] slots = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};
        for (int i = 0; i < counts.size() && i < slots.length; i++) {
            String cnt = counts.get(i);
            setButton(inv, h, slots[i], Material.DIAMOND_PICKAXE, "&a&l" + block + " x" + cnt,
                    List.of("&f" + cMine + " " + block + " " + cnt), () -> { api.sendCommand(player, cMine + " " + block + " " + cnt); openGatherSurvivalMenu(player); });
        }
        setButton(inv, h, 31, Material.ARROW, lang.get("menus.back"), List.of(), () -> openMineBlockPicker(player, 0));
        player.openInventory(inv);
    }

    // Group 3: All 13 Inventory & Delivery commands + Server Kit / Shift+Click Bot Inventory
    private void openInventoryMenu(Player player) {
        String cEquip = cmd("equip", "!macdo"), cEat = cmd("eat", "!an"), cInv = cmd("inventory", "!tui");
        String cDrop = cmd("drop", "!vutdo"), cStore = cmd("store", "!catdo"), cReturn = cmd("return_home", "!ve");

        BridgeMenuHolder h = createMenu(54, lang.get("menus.inv.title"));
        Inventory inv = h.getInventory();
        setSplitButton(inv, h, 10, Material.CHEST, lang.get("menus.inv.btn-open"), () -> actions.openBotInventory(player));
        setSplitButton(inv, h, 11, Material.TOTEM_OF_UNDYING, lang.get("menus.inv.btn-kits"), () -> openKitsMenu(player));
        setSplitButton(inv, h, 12, Material.DIAMOND_CHESTPLATE, lang.get("menus.inv.btn-equip", "cmd", cEquip), () -> api.sendCommand(player, cEquip));
        setSplitButton(inv, h, 13, Material.GOLDEN_APPLE, lang.get("menus.inv.btn-eat", "cmd", cEat), () -> api.sendCommand(player, cEat));
        setSplitButton(inv, h, 14, Material.TOTEM_OF_UNDYING, lang.get("menus.inv.btn-totem"), () -> api.sendCommand(player, actions.getTotemCommand()));
        setSplitButton(inv, h, 15, Material.SPECTRAL_ARROW, lang.get("menus.inv.btn-swap"), () -> api.sendCommand(player, actions.getSwapCommand()));
        setSplitButton(inv, h, 16, Material.EMERALD, lang.get("menus.inv.btn-sort"), () -> api.sendCommand(player, actions.getSortCommand()));

        setSplitButton(inv, h, 19, Material.PAPER, lang.get("menus.inv.btn-report", "cmd", cInv), () -> api.sendCommand(player, cInv));
        setSplitButton(inv, h, 20, Material.COMPASS, lang.get("menus.inv.btn-return", "cmd", cReturn), () -> api.sendCommand(player, cReturn + " " + actions.formatTargetForGuard(player)));
        setSplitButton(inv, h, 21, Material.REDSTONE, lang.get("menus.inv.btn-drop", "cmd", cDrop), () -> api.sendCommand(player, cDrop));
        setSplitButton(inv, h, 22, Material.COBBLESTONE, lang.get("menus.inv.btn-store", "cmd", cStore), () -> api.sendCommand(player, cStore));
        setSplitButton(inv, h, 23, Material.BARREL, lang.get("menus.inv.btn-take"), () ->
                prompts.prompt(player, "&eNhập <vật_phẩm|all> [số_lượng] cho !take:", in -> {
                    String[] p = in.trim().split("\\s+", 2); api.sendCommand(player, actions.getTakeCommand(p[0], p.length > 1 ? p[1] : null));
                }, () -> openInventoryMenu(player)));
        setSplitButton(inv, h, 24, Material.DIAMOND_SWORD, lang.get("menus.inv.btn-hold"), () ->
                prompts.prompt(player, "&eNhập tên vật phẩm muốn cầm (!cam):", in -> api.sendCommand(player, actions.getHoldItemCommand(in)), () -> openInventoryMenu(player)));
        setSplitButton(inv, h, 25, Material.GOLD_INGOT, lang.get("menus.inv.btn-bot-give"), () ->
                prompts.prompt(player, "&eNhập <tên_người> <vật_phẩm> [số_lượng] cho !give:", in -> {
                    String[] p = in.trim().split("\\s+", 3);
                    if (p.length >= 2) api.sendCommand(player, actions.getBotGiveCommand(p[0], p[1], p.length > 2 ? p[2] : null));
                }, () -> openInventoryMenu(player)));

        // Direct 1-9 hotbar strip
        for (int s = 1; s <= 9; s++) {
            final int slotNum = s;
            setButton(inv, h, 27 + s, Material.CLOCK, "&b!hotbar " + s, List.of(), () -> api.sendCommand(player, actions.getHotbarCommand(slotNum)));
        }

        setButton(inv, h, 49, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        player.openInventory(inv);
    }

    // Group 4: All 7 Combat & Support commands + 5 styles + 9 live toggles
    private void openCombatMenu(Player player) {
        BotStateSnapshot st = api.getCachedState();
        BridgeMenuHolder h = createMenu(45, lang.get("menus.pvp.title"));
        Inventory inv = h.getInventory();
        setButton(inv, h, 4, Material.NETHERITE_SWORD, "&c&lPvP",
                splitLines(lang.get("menus.pvp.content", "pvp", st.pvpMode ? lang.get("status.pvp-on") : lang.get("status.pvp-off"), "style", st.pvpStyle.toUpperCase(Locale.ROOT))), null);

        setSplitButton(inv, h, 19, Material.DIAMOND_SWORD, lang.get("menus.pvp.btn-on", "cmd", cmd("pvp_on", "!pvp on")), () -> api.sendCommand(player, cmd("pvp_on", "!pvp on")));
        setSplitButton(inv, h, 20, Material.TOTEM_OF_UNDYING, lang.get("menus.pvp.btn-off", "cmd", cmd("pvp_off", "!pvp off")), () -> api.sendCommand(player, cmd("pvp_off", "!pvp off")));
        setSplitButton(inv, h, 21, Material.REDSTONE_BLOCK, lang.get("menus.pvp.btn-clean-stop"), () -> actions.sendCleanPvpStop(player));
        setSplitButton(inv, h, 22, Material.BARRIER, lang.get("menus.pvp.btn-guard-off"), () -> api.sendCommand(player, cmd("guard", "!hove") + " off"));
        setSplitButton(inv, h, 23, Material.IRON_SWORD, lang.get("menus.pvp.btn-assist"), () -> api.sendCommand(player, actions.getAssistCommand(player.getName())));
        setSplitButton(inv, h, 24, Material.FEATHER, lang.get("menus.pvp.btn-retreat"), () -> api.sendCommand(player, actions.getRetreatCommand(24)));
        setSplitButton(inv, h, 25, Material.SHIELD, lang.get("menus.pvp.btn-shield"), () -> api.sendCommand(player, actions.getShieldCommand("on")));

        setSplitButton(inv, h, 29, Material.COMPASS, lang.get("menus.pvp.btn-pick-target"), () -> openPlayerListMenu(player, 0));
        setSplitButton(inv, h, 31, Material.BOW, lang.get("menus.pvp.btn-style"), () -> openPvpStyleMenu(player));
        setSplitButton(inv, h, 33, Material.NETHER_STAR, lang.get("menus.pvp.btn-skills"), () -> openLiveSettingsMenu(player));

        setButton(inv, h, 40, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        player.openInventory(inv);
    }

    private void openPvpStyleMenu(Player player) {
        String cStyle = cmd("pvp_style", "!kieupvp");
        List<String> styles = config.getPvpStyles();
        Material[] mats = {Material.NETHER_STAR, Material.DIAMOND_SWORD, Material.END_CRYSTAL, Material.BOW, Material.SHIELD};
        BridgeMenuHolder h = createMenu(36, lang.get("menus.pvp.style-title"));
        Inventory inv = h.getInventory();
        int[] slots = {11, 12, 13, 14, 15};
        for (int i = 0; i < styles.size() && i < slots.length; i++) {
            String code = styles.get(i);
            setButton(inv, h, slots[i], mats[i % mats.length], lang.getOrDefault("pvp-styles." + code, "&f&l" + code.toUpperCase(Locale.ROOT)),
                    List.of("&7" + cStyle + " " + code), () -> { api.sendCommand(player, cStyle + " " + code); openCombatMenu(player); });
        }
        setButton(inv, h, 31, Material.ARROW, lang.get("menus.back"), List.of(), () -> openCombatMenu(player));
        player.openInventory(inv);
    }

    private void openLiveSettingsMenu(Player player) {
        BotStateSnapshot st = api.getCachedState();
        List<String> skills = config.getPvpSkills();
        Material[] mats = {Material.END_CRYSTAL, Material.ENDER_PEARL, Material.FEATHER, Material.BOW, Material.ANVIL, Material.COBWEB};
        BridgeMenuHolder h = createMenu(45, lang.get("menus.pvp.skills-title"));
        Inventory inv = h.getInventory();
        int[] slots = {10, 11, 12, 14, 15, 16};
        for (int i = 0; i < skills.size() && i < slots.length; i++) {
            String skill = skills.get(i);
            boolean on = st.isSkillEnabled(skill);
            setButton(inv, h, slots[i], mats[i % mats.length],
                    (on ? "&a&l" : "&c&l") + lang.getOrDefault("pvp-skills." + skill, skill.toUpperCase(Locale.ROOT)),
                    List.of(on ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label"), lang.get("menus.click-to-toggle")),
                    () -> { actions.togglePvpSkill(player, skill); openLiveSettingsMenu(player); });
        }
        String cSkill = cmd("pvp_skill", "!caidat");
        addLiveBehaviorToggle(inv, h, 29, Material.COMPASS, lang.get("forms.behavior.wander"), "enable-wander", "langthang", cSkill, player);
        addLiveBehaviorToggle(inv, h, 31, Material.IRON_SWORD, lang.get("forms.behavior.mob-combat"), "enable-mob-combat", "danhquai", cSkill, player);
        addLiveBehaviorToggle(inv, h, 33, Material.CHEST, lang.get("forms.behavior.spawn-chest"), "enable-spawn-chest", "ruongspawn", cSkill, player);
        setButton(inv, h, 40, Material.ARROW, lang.get("menus.back"), List.of(), () -> openCombatMenu(player));
        player.openInventory(inv);
    }

    private void addLiveBehaviorToggle(Inventory inv, BridgeMenuHolder h, int slot, Material mat, String label, String cfgKey, String cmdKey, String cSkill, Player p) {
        boolean on = config.getSessionBoolean(cfgKey, true);
        setButton(inv, h, slot, mat, (on ? "&a&l" : "&c&l") + label,
                List.of(on ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label"), lang.get("menus.click-to-toggle")),
                () -> {
                    boolean next = !on;
                    config.setSessionOverride(cfgKey, next);
                    api.sendCommand(p, cSkill + " " + cmdKey + " " + (next ? "on" : "off"));
                    openLiveSettingsMenu(p);
                });
    }

    private void openPlayerListMenu(Player player, int page) {
        List<Player> targets = actions.getOnlineTargetPlayers();
        int maxPage = Math.max(0, (targets.size() - 1) / PAGE_SIZE);
        int curPage = Math.max(0, Math.min(page, maxPage));
        BridgeMenuHolder h = createMenu(54, lang.get("menus.players.title") + " (" + (curPage + 1) + "/" + (maxPage + 1) + ")");
        Inventory inv = h.getInventory();
        int start = curPage * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < targets.size(); i++) {
            Player target = targets.get(start + i);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            if (meta != null) {
                if (!target.getName().startsWith(".")) meta.setOwningPlayer(target);
                List<String> lines = splitLines(lang.get("menus.players.item-format", "player", target.getName(), "coords", actions.formatCoords(target.getLocation())));
                meta.setDisplayName(lines.isEmpty() ? target.getName() : lines.get(0));
                if (lines.size() > 1) meta.setLore(lines.subList(1, lines.size()));
                head.setItemMeta(meta);
            }
            int slot = CONTENT_SLOTS[i];
            inv.setItem(slot, head);
            h.bind(slot, () -> { if (target.isOnline()) openPlayerActionMenu(player, target); else openPlayerListMenu(player, curPage); });
        }
        if (curPage > 0) setButton(inv, h, 45, Material.SPECTRAL_ARROW, lang.get("menus.prev-page"), List.of(), () -> openPlayerListMenu(player, curPage - 1));
        setButton(inv, h, 49, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        if (curPage < maxPage) setButton(inv, h, 53, Material.SPECTRAL_ARROW, lang.get("menus.next-page"), List.of(), () -> openPlayerListMenu(player, curPage + 1));
        player.openInventory(inv);
    }

    private void openPlayerActionMenu(Player player, Player target) {
        String coords = actions.formatCoords(target.getLocation());
        String attackName = actions.formatTargetForAttack(target);
        String guardName = actions.formatTargetForGuard(target);
        String cAttack = cmd("attack", "!danh"), cGuard = cmd("guard", "!hove"), cGoto = cmd("goto", "!goto");
        String cReturn = cmd("return_home", "!ve"), cDrop = cmd("drop", "!vutdo");

        BridgeMenuHolder h = createMenu(54, lang.get("menus.players.action-title", "player", target.getName()));
        Inventory inv = h.getInventory();
        setButton(inv, h, 4, Material.PLAYER_HEAD, "&e&l" + target.getName(), splitLines(lang.get("menus.players.action-content", "player", target.getName(), "coords", coords)), null);

        setSplitButton(inv, h, 10, Material.DIAMOND_SWORD, lang.get("menus.players.btn-attack", "cmd", cAttack, "player", attackName), () -> api.sendCommand(player, cAttack + " " + attackName));
        setSplitButton(inv, h, 11, Material.TOTEM_OF_UNDYING, lang.get("menus.players.btn-guard", "cmd", cGuard, "clean_player", guardName), () -> api.sendCommand(player, cGuard + " on " + guardName));
        setSplitButton(inv, h, 12, Material.IRON_SWORD, lang.get("menus.players.btn-assist-target", "player", guardName), () -> api.sendCommand(player, actions.getAssistCommand(guardName)));
        setSplitButton(inv, h, 13, Material.COMPASS, lang.get("menus.players.btn-follow-target", "player", guardName), () -> api.sendCommand(player, actions.getFollowCommand(target.getName())));
        setSplitButton(inv, h, 14, Material.CHEST, lang.get("menus.players.btn-deliver", "cmd", cReturn, "player", guardName), () -> api.sendCommand(player, cReturn + " " + guardName));
        setSplitButton(inv, h, 15, Material.EMERALD, lang.get("menus.players.btn-dump", "cmd", cDrop, "player", guardName), () -> api.sendCommand(player, cDrop + " " + guardName));
        setSplitButton(inv, h, 16, Material.GOLD_INGOT, lang.get("menus.players.btn-bot-give", "player", target.getName()), () ->
                prompts.prompt(player, "&eNhập <vật_phẩm> [số_lượng] ném cho " + target.getName() + ":", in -> {
                    String[] p = in.trim().split("\\s+", 2); api.sendCommand(player, actions.getBotGiveCommand(target.getName(), p[0], p.length > 1 ? p[1] : null));
                }, () -> openPlayerActionMenu(player, target)));

        setSplitButton(inv, h, 28, Material.NETHER_STAR, lang.get("menus.players.btn-tpa-target", "player", target.getName()), () -> api.sendCommand(player, actions.getTpaCommandFor(target.getName())));
        setSplitButton(inv, h, 30, Material.COMPASS, lang.get("menus.players.btn-walk", "cmd", cGoto, "coords", coords), () -> api.sendCommand(player, cGoto + " " + coords));
        setSplitButton(inv, h, 31, Material.ENDER_PEARL, lang.get("menus.players.btn-tp"), () -> { player.closeInventory(); actions.teleportBotToTarget(player, target); });
        setSplitButton(inv, h, 32, Material.SPYGLASS, lang.get("menus.players.btn-look-target", "player", target.getName()), () -> api.sendCommand(player, actions.getLookCommand(target.getName())));
        setSplitButton(inv, h, 33, Material.OAK_SIGN, lang.get("menus.players.btn-msg-target", "player", target.getName()), () ->
                prompts.prompt(player, "&eNhập tin nhắn riêng cho " + target.getName() + ":", in -> api.sendCommand(player, actions.getMsgCommand(target.getName(), in)), () -> openPlayerActionMenu(player, target)));
        setSplitButton(inv, h, 34, Material.NAME_TAG, lang.get("menus.players.btn-add-owner", "player", guardName), () -> api.sendCommand(player, actions.getOwnerAddCommand(guardName)));

        setButton(inv, h, 49, Material.ARROW, lang.get("menus.players.btn-other"), List.of(), () -> openPlayerListMenu(player, 0));
        player.openInventory(inv);
    }

    // Group 5: All 15 System, Comms & Control commands + Combo presets
    private void openSystemChatMenu(Player player, int page) {
        List<BotActionService.PresetEntry> presets = actions.getPresets();
        String cChat = cmd("chat", "!chat");
        BridgeMenuHolder h = createMenu(54, lang.get("menus.chat.title"));
        Inventory inv = h.getInventory();

        setSplitButton(inv, h, 10, Material.COMMAND_BLOCK, lang.get("menus.chat.btn-custom"), () ->
                prompts.prompt(player, lang.msg("prompt-custom-cmd"), in -> { api.sendCommand(player, in); openSystemChatMenu(player, page); }, () -> openSystemChatMenu(player, page)));
        setSplitButton(inv, h, 11, Material.OAK_SIGN, lang.get("menus.chat.btn-bot-chat", "cmd", cChat), () ->
                prompts.prompt(player, lang.msg("prompt-bot-chat"), in -> { api.sendCommand(player, cChat + " " + in); openSystemChatMenu(player, page); }, () -> openSystemChatMenu(player, page)));
        setSplitButton(inv, h, 12, Material.REPEATING_COMMAND_BLOCK, lang.get("menus.chat.btn-server-cmd"), () ->
                prompts.prompt(player, "&eNhập lệnh slash server (VD: /home):", in -> api.sendCommand(player, actions.getServerCmd(in)), () -> openSystemChatMenu(player, page)));
        setSplitButton(inv, h, 13, Material.WRITABLE_BOOK, lang.get("menus.chat.btn-msg"), () ->
                prompts.prompt(player, "&eNhập <tên_người> <nội_dung> cho !msg:", in -> {
                    String[] p = in.trim().split("\\s+", 2); if (p.length >= 2) api.sendCommand(player, actions.getMsgCommand(p[0], p[1]));
                }, () -> openSystemChatMenu(player, page)));
        setSplitButton(inv, h, 14, Material.COMPASS, lang.get("menus.chat.btn-players"), () -> api.sendCommand(player, actions.getPlayersListCommand()));
        setSplitButton(inv, h, 15, Material.EMERALD, lang.get("menus.chat.btn-auth"), () -> api.sendCommand(player, actions.getAuthCommand()));
        setSplitButton(inv, h, 16, Material.BOOK, lang.get("menus.chat.btn-help"), () -> api.sendCommand(player, actions.getHelpCommand(null)));

        for (int i = 0; i < Math.min(14, presets.size()); i++) {
            BotActionService.PresetEntry p = presets.get(i);
            setButton(inv, h, CONTENT_SLOTS[i + 7], Material.PAPER, "&e&l" + p.label(), List.of("&f" + p.rawCommands()), () -> actions.executePreset(player, p));
        }

        setButton(inv, h, 49, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        player.openInventory(inv);
    }

    private void openPowerMenu(Player player) {
        boolean rand = config.getSessionBoolean("random-username", false);
        String name = actions.getActiveBotName();
        String onLbl = lang.get("menus.power.on-label"), offLbl = lang.get("menus.power.off-label");
        BridgeMenuHolder h = createMenu(45, lang.get("menus.power.title"));
        Inventory inv = h.getInventory();
        setButton(inv, h, 4, Material.NETHER_STAR, "&e&l" + name,
                splitLines(lang.get("menus.power.content",
                        "bot", rand ? ("&e" + lang.get("messages.random-name")) : ("&a&l" + name),
                        "host", config.getSessionString("host", "crossplayvn.seedloaf.gg"),
                        "version", config.getSessionString("version", "1.21.4"),
                        "autostart", config.getLifecycleBoolean("auto-start", true) ? onLbl : offLbl,
                        "autostop", config.getLifecycleBoolean("auto-stop-on-shutdown", true) ? onLbl : offLbl)), null);
        setSplitButton(inv, h, 19, Material.EMERALD_BLOCK, lang.get("menus.power.btn-start"), () -> api.startBot(player));
        setSplitButton(inv, h, 21, Material.REDSTONE_BLOCK, lang.get("menus.power.btn-stop"), () -> api.stopBot(player));
        setSplitButton(inv, h, 22, Material.BARRIER, lang.get("menus.power.btn-quit-bot"), () -> api.sendCommand(player, actions.getBotQuitCommand()));
        setSplitButton(inv, h, 23, Material.CLOCK, lang.get("menus.power.btn-restart"), () -> api.restartBot(player));
        setSplitButton(inv, h, 25, Material.NAME_TAG, lang.get("menus.power.btn-switch"), () -> openSwitchBotMenu(player));
        setSplitButton(inv, h, 29, Material.WRITABLE_BOOK, lang.get("menus.power.btn-identity"), () -> openIdentityMenu(player));
        setSplitButton(inv, h, 31, Material.REDSTONE_TORCH, lang.get("menus.power.btn-behavior"), () -> openBehaviorMenu(player));
        setSplitButton(inv, h, 33, Material.COMPASS, lang.get("menus.power.btn-sync"), () -> api.sendCommand(player, actions.getSyncCommand()));
        setButton(inv, h, 40, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        player.openInventory(inv);
    }

    private void openSwitchBotMenu(Player player) {
        List<String> known = new ArrayList<>(config.getKnownBots());
        for (String live : api.getCachedState().activeBots) {
            if (known.stream().noneMatch(s -> s.equalsIgnoreCase(live))) known.add(live);
        }
        String current = actions.getActiveBotName();
        BridgeMenuHolder h = createMenu(45, lang.get("menus.power.switch-title"));
        Inventory inv = h.getInventory();
        for (int i = 0; i < known.size() && i < 21; i++) {
            String bName = known.get(i);
            boolean active = bName.equalsIgnoreCase(current);
            com.touchsmp.bridge.api.BotNode node = config.getNodeForBot(bName);
            boolean matchedNode = node != null && node.getBotName().equalsIgnoreCase(bName);
            List<String> lore = new ArrayList<>();
            lore.add(Bukkit.getPlayerExact(bName) != null ? lang.get("menus.power.switch-online") : lang.get("menus.power.switch-offline"));
            if (matchedNode) {
                lore.add("&7Node: &f" + node.getId() + " &e" + node.getTypeBadge());
                lore.add("&7Host: &b" + node.getHostOnly());
            }
            setButton(inv, h, CONTENT_SLOTS[i], active ? Material.ENCHANTED_BOOK : Material.NAME_TAG,
                    (active ? "&a&l★ " : "&f&l") + bName + (matchedNode ? (" &7" + node.getTypeBadge()) : ""),
                    lore,
                    () -> { actions.setActiveBotName(bName); player.sendMessage(lang.msg("switched-bot", "bot", bName)); openPowerMenu(player); });
        }
        setSplitButton(inv, h, 39, Material.PAPER, lang.get("menus.power.switch-add"), () ->
                prompts.prompt(player, lang.msg("prompt-add-bot"), in -> { actions.setActiveBotName(in); player.sendMessage(lang.msg("added-bot", "bot", in)); openPowerMenu(player); }, () -> openSwitchBotMenu(player)));
        setButton(inv, h, 41, Material.ARROW, lang.get("menus.back"), List.of(), () -> openPowerMenu(player));
        player.openInventory(inv);
    }

    private void openIdentityMenu(Player player) {
        BridgeMenuHolder h = createMenu(36, lang.get("menus.power.identity-title"));
        Inventory inv = h.getInventory();
        boolean rand = config.getSessionBoolean("random-username", false);
        String customName = config.getSessionString("custom-username", "HuyHoangVN");
        setButton(inv, h, 11, rand ? Material.LIME_DYE : Material.GRAY_DYE, "&e&l" + lang.get("forms.identity.random-user"),
                List.of(rand ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label"), lang.get("menus.click-to-toggle")),
                () -> { config.setSessionOverride("random-username", !rand); player.sendMessage(lang.msg("saved-config")); openIdentityMenu(player); });
        setButton(inv, h, 13, Material.NAME_TAG, "&e&l" + lang.get("forms.identity.custom-user"), List.of("&f" + customName, lang.get("menus.click-to-edit")),
                () -> prompts.prompt(player, lang.msg("prompt-edit-field", "field", lang.get("forms.identity.custom-user"), "current", customName),
                        in -> { actions.setActiveBotName(in); player.sendMessage(lang.msg("saved-config")); openIdentityMenu(player); }, () -> openIdentityMenu(player)));
        setButton(inv, h, 15, Material.BOOK, lang.get("menus.power.session-info-title"), Arrays.asList(
                "&7Host: &f" + config.getSessionString("host", "crossplayvn.seedloaf.gg") + ":" + config.getSessionString("port", "25565"),
                "&7Version: &f" + config.getSessionString("version", "1.21.4"),
                "&7Play Minutes: &f" + config.getSessionString("play-minutes", "720"),
                "&7Owners: &f" + config.getSessionString("command-owners", "Muitenvn,Ngocmuiten"),
                lang.get("menus.power.edit-in-config-hint")), null);
        setButton(inv, h, 31, Material.ARROW, lang.get("menus.back"), List.of(), () -> openPowerMenu(player));
        player.openInventory(inv);
    }

    private void openBehaviorMenu(Player player) {
        BridgeMenuHolder h = createMenu(45, lang.get("menus.power.behavior-title"));
        Inventory inv = h.getInventory();
        addLifecycleToggle(inv, h, 10, lang.get("forms.behavior.auto-start"), "auto-start", player);
        addLifecycleToggle(inv, h, 11, lang.get("forms.behavior.auto-stop"), "auto-stop-on-shutdown", player);
        addSessionToggle(inv, h, 12, lang.get("forms.behavior.attack"), "enable-attack", player);
        addSessionToggle(inv, h, 13, lang.get("forms.behavior.wander"), "enable-wander", player);
        addSessionToggle(inv, h, 14, lang.get("forms.behavior.mob-combat"), "enable-mob-combat", player);
        addSessionToggle(inv, h, 15, lang.get("forms.behavior.respawn"), "enable-respawn", player);
        addSessionToggle(inv, h, 16, lang.get("forms.behavior.spawn-chest"), "enable-spawn-chest", player);
        addSessionToggle(inv, h, 22, lang.get("forms.behavior.chat-cmds"), "enable-chat-commands", player);
        setButton(inv, h, 40, Material.ARROW, lang.get("menus.back"), List.of(), () -> openPowerMenu(player));
        player.openInventory(inv);
    }

    private void addLifecycleToggle(Inventory inv, BridgeMenuHolder h, int slot, String label, String key, Player p) {
        boolean cur = config.getLifecycleBoolean(key, true);
        setButton(inv, h, slot, cur ? Material.LIME_CONCRETE : Material.RED_CONCRETE, (cur ? "&a&l" : "&c&l") + label,
                List.of(cur ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label"), lang.get("menus.click-to-toggle")),
                () -> { config.setLifecycleOverride(key, !cur); p.sendMessage(lang.msg("saved-behavior")); openBehaviorMenu(p); });
    }

    private void addSessionToggle(Inventory inv, BridgeMenuHolder h, int slot, String label, String key, Player p) {
        boolean cur = config.getSessionBoolean(key, true);
        setButton(inv, h, slot, cur ? Material.LIME_CONCRETE : Material.RED_CONCRETE, (cur ? "&a&l" : "&c&l") + label,
                List.of(cur ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label"), lang.get("menus.click-to-toggle")),
                () -> { config.setSessionOverride(key, !cur); p.sendMessage(lang.msg("saved-behavior")); openBehaviorMenu(p); });
    }

    private void openSecurityMenu(Player player) {
        List<String> allowed = guard.getAllowedPlayers(), blocked = guard.getBlockedPlayers(), botOwners = api.getCachedState().owners;
        String empty = lang.get("messages.empty-list");
        BridgeMenuHolder h = createMenu(45, lang.get("menus.security.title"));
        Inventory inv = h.getInventory();
        List<String> info = new ArrayList<>(splitLines(lang.get("menus.security.content",
                "allowed", allowed.isEmpty() ? empty : String.join(", ", allowed),
                "blocked", blocked.isEmpty() ? empty : String.join(", ", blocked))));
        info.add(lang.get("menus.security.bot-owners", "owners", botOwners.isEmpty() ? empty : String.join(", ", botOwners)));
        setButton(inv, h, 4, Material.SHIELD, "&e&l" + lang.get("menus.security.title"), info, null);
        setSplitButton(inv, h, 19, Material.EMERALD, lang.get("menus.security.btn-allow"), () ->
                prompts.prompt(player, lang.msg("prompt-security-allow"), in -> { guard.allowPlayer(in); player.sendMessage(lang.msg("allowed-added", "target", in)); openSecurityMenu(player); }, () -> openSecurityMenu(player)));
        setSplitButton(inv, h, 20, Material.REDSTONE_BLOCK, lang.get("menus.security.btn-block"), () ->
                prompts.prompt(player, lang.msg("prompt-security-block"), in -> { guard.blockPlayer(in); player.sendMessage(lang.msg("blocked-added", "target", in)); openSecurityMenu(player); }, () -> openSecurityMenu(player)));
        setSplitButton(inv, h, 21, Material.TOTEM_OF_UNDYING, lang.get("menus.security.btn-unblock"), () ->
                prompts.prompt(player, lang.msg("prompt-security-unblock"), in -> { boolean ok = guard.unblockPlayer(in); player.sendMessage(lang.msg(ok ? "unblocked-ok" : "unblocked-missing", "target", in)); openSecurityMenu(player); }, () -> openSecurityMenu(player)));
        setSplitButton(inv, h, 23, Material.NAME_TAG, lang.get("menus.security.btn-owner-add"), () ->
                prompts.prompt(player, lang.msg("prompt-security-owner-add"), in -> { api.sendCommand(player, actions.getOwnerAddCommand(in)); openSecurityMenu(player); }, () -> openSecurityMenu(player)));
        setSplitButton(inv, h, 24, Material.BARRIER, lang.get("menus.security.btn-owner-remove"), () ->
                prompts.prompt(player, lang.msg("prompt-security-owner-remove"), in -> { api.sendCommand(player, actions.getOwnerRemoveCommand(in)); openSecurityMenu(player); }, () -> openSecurityMenu(player)));
        setSplitButton(inv, h, 25, Material.PAPER, lang.get("menus.security.btn-reload", "lang", lang.getActiveLang()), () -> {
            onReload.run(); player.sendMessage(lang.msg("reloaded", "lang", lang.getActiveLang())); openSecurityMenu(player);
        });
        setButton(inv, h, 40, Material.ARROW, lang.get("menus.back-main"), List.of(), () -> showMainHub(player));
        player.openInventory(inv);
    }

    private void setSplitButton(Inventory inv, BridgeMenuHolder holder, int slot, Material mat, String text, Runnable action) {
        List<String> lines = splitLines(text);
        setButton(inv, holder, slot, mat, lines.isEmpty() ? "" : lines.get(0), lines.size() > 1 ? lines.subList(1, lines.size()) : List.of(), action);
    }

    private void setButton(Inventory inv, BridgeMenuHolder holder, int slot, Material mat, String name, List<String> lore, Runnable action) {
        inv.setItem(slot, makeItem(mat, name, lore));
        holder.bind(slot, action);
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(lang.color(name));
            List<String> colored = new ArrayList<>(lore.size());
            for (String line : lore) colored.add(lang.color(line));
            meta.setLore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            it.setItemMeta(meta);
        }
        return it;
    }

    private List<String> splitLines(String text) {
        return (text == null || text.isEmpty()) ? List.of() : Arrays.asList(text.split("\\r?\\n"));
    }

    private Material guessMaterial(String command, Material fallback) {
        String lower = command.toLowerCase(Locale.ROOT);
        if (lower.contains("oak_log")) return Material.OAK_LOG;
        if (lower.contains("iron_ore")) return Material.IRON_ORE;
        if (lower.contains("diamond_ore")) return Material.DIAMOND_ORE;
        if (lower.contains("obsidian")) return Material.OBSIDIAN;
        if (lower.contains("chop")) return Material.IRON_AXE;
        if (lower.contains("farm")) return Material.WHEAT;
        return fallback;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof BridgeMenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!guard.isAuthorized(player, true, "java.gui")) {
            player.closeInventory();
            player.sendMessage(lang.msg("no-permission"));
            return;
        }
        if (event.getRawSlot() >= 0 && event.getRawSlot() < event.getView().getTopInventory().getSize()) {
            holder.trigger(event.getRawSlot());
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof BridgeMenuHolder) event.setCancelled(true);
    }
}
