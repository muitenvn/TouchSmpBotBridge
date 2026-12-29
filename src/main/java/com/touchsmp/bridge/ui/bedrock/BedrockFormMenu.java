package com.touchsmp.bridge.ui.bedrock;

import com.touchsmp.bridge.action.BotActionService;
import com.touchsmp.bridge.api.BotApiService;
import com.touchsmp.bridge.api.BotStateSnapshot;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.hud.BotHudService;
import com.touchsmp.bridge.kit.BotKitService;
import com.touchsmp.bridge.security.AccessGuard;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Touch-first Floodgate Cumulus UI for Bedrock/MCPE (runs on Server Plugin, zero pack needed).
 * Covers ALL 74 Bot commands across clean submenus + Server-Native Kits & Custom Give.
 */
public class BedrockFormMenu {
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;
    private final BotApiService api;
    private final BotActionService actions;
    private final BotKitService kits;
    private final BotHudService hud;
    private final Runnable onReload;

    public BedrockFormMenu(
            PluginConfig config,
            LangManager lang,
            AccessGuard guard,
            BotApiService api,
            BotActionService actions,
            BotKitService kits,
            BotHudService hud,
            Runnable onReload
    ) {
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        this.api = api;
        this.actions = actions;
        this.kits = kits;
        this.hud = hud;
        this.onReload = onReload;
    }

    private String cmd(String key, String fallback) { return config.getMappedCommand(key, fallback); }
    private String icon(String key, String fallback) { return config.getBedrockIcon(key, fallback); }

    public void openMainMenu(Player player) {
        if (!guard.isAuthorized(player, true, "bedrock.main")) return;
        api.fetchState(player, () -> showMainHub(player));
    }

    public void openQuickMenuDirect(Player player) {
        if (!guard.isAuthorized(player, true, "bedrock.quick")) return;
        openQuickMenu(player);
    }

    public void openKitsMenuDirect(Player player) {
        if (!guard.isAuthorized(player, true, "bedrock.kits")) return;
        openKitsMenu(player);
    }

    private void showMainHub(Player player) {
        if (!guard.isAuthorized(player)) return;
        String summary = actions.getStatusSummary(player);
        String hudState = hud.isEnabledFor(player) ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.main.title"))
                .content(summary)
                .button(lang.get("menus.main.btn-quick"), FormImage.Type.PATH, icon("quick", "textures/items/nether_star.png"))
                .button(lang.get("menus.main.btn-kits"), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.main.btn-tp"), FormImage.Type.PATH, icon("tp", "textures/items/ender_pearl.png"))
                .button(lang.get("menus.main.btn-mine"), FormImage.Type.PATH, icon("pickaxe", "textures/items/diamond_pickaxe.png"))
                .button(lang.get("menus.main.btn-inv"), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
                .button(lang.get("menus.main.btn-pvp"), FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button(lang.get("menus.main.btn-players"), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.main.btn-chat"), FormImage.Type.PATH, icon("book", "textures/items/book_writable.png"))
                .button(lang.get("menus.main.btn-power"), FormImage.Type.PATH, icon("redstone-torch", "textures/blocks/redstone_torch_on.png"))
                .button(lang.get("menus.main.btn-security"), FormImage.Type.PATH, icon("name-tag", "textures/items/name_tag.png"))
                .button(lang.get("menus.main.btn-hud", "state", hudState), FormImage.Type.PATH, icon("clock", "textures/items/clock_item.png"))
                .button(lang.get("menus.main.btn-ping"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.close"), FormImage.Type.PATH, icon("barrier", "textures/blocks/barrier.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> openQuickMenu(player);
                        case 1 -> openKitsMenu(player);
                        case 2 -> openMoveMenu(player);
                        case 3 -> openGatherSurvivalMenu(player);
                        case 4 -> openInventoryMenu(player);
                        case 5 -> openCombatMenu(player);
                        case 6 -> openPlayerListMenu(player);
                        case 7 -> openSystemChatMenu(player);
                        case 8 -> openPowerMenu(player);
                        case 9 -> openSecurityMenu(player);
                        case 10 -> { hud.toggle(player); showMainHub(player); }
                        case 11 -> api.handshake(player, ok -> showMainHub(player));
                        default -> {}
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    /** Emergency 1-tap menu (Sneak + Tap Remote on MCPE). */
    private void openQuickMenu(Player player) {
        String cStop = cmd("stop", "!dung");
        String cResume = cmd("resume", "!tiep");
        String cGuard = cmd("guard", "!hove");
        String cCome = cmd("come", "!den");
        String cEat = cmd("eat", "!an");
        String cEquip = cmd("equip", "!macdo");
        String cReturn = cmd("return_home", "!ve");
        String cStatus = cmd("status", "!trangthai");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.quick.title"))
                .content(lang.get("menus.quick.content"))
                .button(lang.get("menus.quick.btn-stop", "cmd", cStop), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.quick.btn-unstuck"), FormImage.Type.PATH, icon("slime", "textures/items/slimeball.png"))
                .button(lang.get("menus.quick.btn-guard", "cmd", cGuard), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.quick.btn-totem"), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.quick.btn-shield"), FormImage.Type.PATH, icon("chestplate", "textures/items/diamond_chestplate.png"))
                .button(lang.get("menus.quick.btn-retreat"), FormImage.Type.PATH, icon("feather", "textures/items/feather.png"))
                .button(lang.get("menus.quick.btn-kit-totem"), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.quick.btn-kit-supply"), FormImage.Type.PATH, icon("apple-gold", "textures/items/apple_golden.png"))
                .button(lang.get("menus.quick.btn-kit-pvp"), FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button(lang.get("menus.quick.btn-pull"), FormImage.Type.PATH, icon("tp", "textures/items/ender_pearl.png"))
                .button(lang.get("menus.quick.btn-resume", "cmd", cResume), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.quick.btn-come", "cmd", cCome), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.quick.btn-eat", "cmd", cEat), FormImage.Type.PATH, icon("apple-gold", "textures/items/apple_golden.png"))
                .button(lang.get("menus.quick.btn-equip", "cmd", cEquip), FormImage.Type.PATH, icon("chestplate", "textures/items/diamond_chestplate.png"))
                .button(lang.get("menus.quick.btn-return", "cmd", cReturn), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
                .button(lang.get("menus.quick.btn-respawn"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.quick.btn-status", "cmd", cStatus), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, cStop);
                        case 1 -> api.sendCommand(player, actions.getUnstuckCommand());
                        case 2 -> api.sendCommand(player, cGuard);
                        case 3 -> api.sendCommand(player, actions.getTotemCommand());
                        case 4 -> api.sendCommand(player, actions.getShieldCommand("on"));
                        case 5 -> api.sendCommand(player, actions.getRetreatCommand(24));
                        case 6 -> kits.giveKit(player, "quick-totem");
                        case 7 -> kits.giveKit(player, "supply");
                        case 8 -> kits.giveKit(player, "pvp-full");
                        case 9 -> actions.teleportBotToPlayer(player);
                        case 10 -> api.sendCommand(player, cResume);
                        case 11 -> api.sendCommand(player, cCome);
                        case 12 -> api.sendCommand(player, cEat);
                        case 13 -> api.sendCommand(player, cEquip);
                        case 14 -> api.sendCommand(player, cReturn);
                        case 15 -> api.sendCommand(player, actions.getRespawnCommand());
                        case 16 -> api.sendCommand(player, cStatus);
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    /** Server-Native Kits & Custom Give (11 kits + direct/drop + 2-step clear confirm). */
    private void openKitsMenu(Player player) {
        List<BotKitService.KitDefinition> kitList = kits.getKits();
        BotKitService.DeliveryMode mode = kits.getPlayerMode(player);
        boolean autoEquip = kits.isPlayerAutoEquip(player);
        String modeLbl = lang.get(mode == BotKitService.DeliveryMode.DROP ? "kits.mode-drop" : "kits.mode-direct");
        String eqLbl = autoEquip ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label");

        SimpleForm.Builder builder = SimpleForm.builder()
                .title(lang.get("kits.title"))
                .content(lang.get("kits.content", "bot", actions.getActiveBotName(), "mode", modeLbl, "equip", eqLbl))
                .button(lang.get("kits.btn-custom-give"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("kits.btn-toggle-mode", "mode", modeLbl), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
                .button(lang.get("kits.btn-toggle-equip", "state", eqLbl), FormImage.Type.PATH, icon("chestplate", "textures/items/diamond_chestplate.png"));

        for (BotKitService.KitDefinition k : kitList) {
            builder.button(k.description().isEmpty() ? k.label() : (k.label() + "\n" + k.description()),
                    FormImage.Type.PATH, k.icon());
        }
        builder.button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));

        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id == 0) openCustomGiveGroupMenu(player);
            else if (id == 1) { kits.togglePlayerMode(player); openKitsMenu(player); }
            else if (id == 2) { kits.togglePlayerAutoEquip(player); openKitsMenu(player); }
            else if (id >= 3 && id < 3 + kitList.size()) kits.giveKit(player, kitList.get(id - 3).id());
            else showMainHub(player);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openCustomGiveGroupMenu(Player player) {
        Map<String, List<String>> groups = kits.getQuickGroups();
        List<String> keys = new ArrayList<>(groups.keySet());
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(lang.get("kits.custom-title"))
                .content(lang.get("kits.custom-group-content"));
        for (String key : keys) {
            String lbl = lang.getOrDefault("kits.groups." + key, "&e&l" + key.toUpperCase(Locale.ROOT));
            String tex = switch (key) {
                case "combat" -> icon("sword-diamond", "textures/items/diamond_sword.png");
                case "armor-tools" -> icon("chestplate", "textures/items/diamond_chestplate.png");
                default -> icon("apple-gold", "textures/items/apple_golden.png");
            };
            builder.button(lbl, FormImage.Type.PATH, tex);
        }
        builder.button(lang.get("kits.btn-type-item"), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"));
        builder.button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));
        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id >= 0 && id < keys.size()) openCustomGiveForm(player, groups.get(keys.get(id)), false);
            else if (id == keys.size()) openCustomGiveForm(player, List.of("TOTEM_OF_UNDYING"), true);
            else openKitsMenu(player);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openCustomGiveForm(Player player, List<String> choices, boolean forceCustomInput) {
        List<String> amounts = Arrays.asList("1", "8", "16", "32", "64");
        CustomForm.Builder b = CustomForm.builder().title(lang.get("kits.custom-title"));
        if (!forceCustomInput) b.dropdown(lang.get("kits.custom-dropdown-item"), choices, 0);
        b.input(lang.get("kits.custom-input-item"), "VD: MACE, WIND_CHARGE", "");
        b.dropdown(lang.get("kits.custom-dropdown-amount"), amounts, 4);
        b.toggle(lang.get("kits.custom-toggle-enchant"), false);
        b.toggle(lang.get("kits.custom-toggle-equip"), kits.isPlayerAutoEquip(player));
        b.toggle(lang.get("kits.custom-toggle-clear"), false);
        b.toggle(lang.get("kits.custom-toggle-drop"), kits.getPlayerMode(player) == BotKitService.DeliveryMode.DROP);

        b.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int idx = 0;
            String selected = forceCustomInput ? "" : choices.get(resp.asDropdown(idx++));
            String typed = resp.asInput(idx++);
            int amount = Integer.parseInt(amounts.get(resp.asDropdown(idx++)));
            boolean enchant = resp.asToggle(idx++);
            boolean equip = resp.asToggle(idx++);
            boolean clear = resp.asToggle(idx++);
            BotKitService.DeliveryMode mode = resp.asToggle(idx)
                    ? BotKitService.DeliveryMode.DROP : BotKitService.DeliveryMode.DIRECT;
            String finalMat = (typed != null && !typed.trim().isEmpty()) ? typed.trim() : selected;
            if (clear && kits.isConfirmBeforeClear()) openClearConfirmForm(player, finalMat, amount, enchant, equip, mode);
            else kits.giveCustomItem(player, finalMat, amount, enchant, clear, equip, mode);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), b.build());
    }

    private void openClearConfirmForm(Player player, String mat, int amount, boolean enchant, boolean equip, BotKitService.DeliveryMode mode) {
        SimpleForm form = SimpleForm.builder()
                .title(lang.get("kits.confirm-clear-title"))
                .content(lang.get("kits.confirm-clear-content", "bot", actions.getActiveBotName(), "item", mat, "amount", String.valueOf(amount)))
                .button(lang.get("kits.confirm-clear-yes"), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("kits.confirm-clear-keep"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> kits.giveCustomItem(player, mat, amount, enchant, true, equip, mode);
                        case 1 -> kits.giveCustomItem(player, mat, amount, enchant, false, equip, mode);
                        default -> openKitsMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    // =========================================================================
    // Group 1: Movement & Teleport (All 21 commands)
    // =========================================================================
    private void openMoveMenu(Player player) {
        String myCoords = actions.formatCoords(player.getLocation());
        Player botEntity = actions.findOnlineBot();
        String botStatus = (botEntity != null)
                ? lang.get("menus.tp.bot-online", "bot", botEntity.getName())
                : lang.get("menus.tp.bot-offline");
        String cGoto = cmd("goto", "!goto");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.tp.title"))
                .content(botStatus + "\n" + lang.get("menus.tp.your-coords", "coords", myCoords))
                .button(lang.get("menus.tp.btn-pull"), FormImage.Type.PATH, icon("tp", "textures/items/ender_pearl.png"))
                .button(lang.get("menus.tp.btn-go"), FormImage.Type.PATH, icon("tp-eye", "textures/items/ender_eye.png"))
                .button(lang.get("menus.tp.btn-walk-dir"), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.tp.btn-walk", "cmd", cGoto, "coords", myCoords), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.tp.btn-goto-input"), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.tp.btn-come", "cmd", cmd("come", "!den")), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.tp.btn-follow"), FormImage.Type.PATH, icon("name-tag", "textures/items/name_tag.png"))
                .button(lang.get("menus.tp.btn-home-menu"), FormImage.Type.PATH, icon("bed", "textures/items/bed_red.png"))
                .button(lang.get("menus.tp.btn-patrol-circle"), FormImage.Type.PATH, icon("clock", "textures/items/clock_item.png"))
                .button(lang.get("menus.tp.btn-tpa-menu"), FormImage.Type.PATH, icon("quick", "textures/items/nether_star.png"))
                .button(lang.get("menus.tp.btn-unstuck"), FormImage.Type.PATH, icon("slime", "textures/items/slimeball.png"))
                .button(lang.get("menus.tp.btn-back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .button(lang.get("menus.tp.btn-look"), FormImage.Type.PATH, icon("tp-eye", "textures/items/ender_eye.png"))
                .button(lang.get("menus.tp.btn-sprint"), FormImage.Type.PATH, icon("feather", "textures/items/feather.png"))
                .button(lang.get("menus.tp.btn-sneak-jump"), FormImage.Type.PATH, icon("slime", "textures/items/slimeball.png"))
                .button(lang.get("menus.tp.btn-pos"), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.tp.btn-spawn"), FormImage.Type.PATH, icon("redstone-torch", "textures/blocks/redstone_torch_on.png"))
                .button(lang.get("menus.tp.btn-warp"), FormImage.Type.PATH, icon("book", "textures/items/book_writable.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> actions.teleportBotToPlayer(player);
                        case 1 -> actions.teleportPlayerToBot(player);
                        case 2 -> openWalkDirForm(player);
                        case 3 -> api.sendCommand(player, cGoto + " " + myCoords);
                        case 4 -> openGotoForm(player, myCoords);
                        case 5 -> api.sendCommand(player, cmd("come", "!den") + " " + player.getName());
                        case 6 -> openFollowForm(player);
                        case 7 -> openHomeMenu(player);
                        case 8 -> openPatrolCircleForm(player);
                        case 9 -> openTpaMenu(player);
                        case 10 -> api.sendCommand(player, actions.getUnstuckCommand());
                        case 11 -> api.sendCommand(player, actions.getBackCommand());
                        case 12 -> openLookForm(player);
                        case 13 -> openToggleForm(player, "Sprint (!sprint)", "sprint");
                        case 14 -> openPoseMenu(player);
                        case 15 -> api.sendCommand(player, actions.getPosCommand());
                        case 16 -> api.sendCommand(player, actions.getSpawnCommand());
                        case 17 -> openSingleInputForm(player, lang.get("menus.tp.btn-warp"), "Warp:", "spawn",
                                val -> api.sendCommand(player, actions.getWarpCommand(val)));
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openHomeMenu(Player player) {
        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.tp.home-title"))
                .button(lang.get("menus.tp.btn-sethome"), FormImage.Type.PATH, icon("bed", "textures/items/bed_red.png"))
                .button(lang.get("menus.tp.btn-home-go"), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.tp.btn-home-named"), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, actions.getSetHomeCommand());
                        case 1 -> api.sendCommand(player, actions.getHomeCommand(null));
                        case 2 -> openSingleInputForm(player, lang.get("menus.tp.home-title"), "Home name:", "base",
                                val -> api.sendCommand(player, actions.getHomeCommand(val)));
                        default -> openMoveMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openTpaMenu(Player player) {
        SimpleForm form = SimpleForm.builder()
                .title("TPA (!tpa / !tpaccept / !tpdeny / !tpcancel)")
                .button(lang.get("menus.tp.btn-tpa-me", "player", player.getName()), FormImage.Type.PATH, icon("quick", "textures/items/nether_star.png"))
                .button(lang.get("menus.tp.btn-tpaccept"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.tp.btn-tpdeny"), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.tp.btn-tpcancel"), FormImage.Type.PATH, icon("barrier", "textures/blocks/barrier.png"))
                .button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, actions.getTpaCommand(player));
                        case 1 -> api.sendCommand(player, actions.getTpAcceptCommand());
                        case 2 -> api.sendCommand(player, actions.getTpDenyCommand());
                        case 3 -> api.sendCommand(player, actions.getTpCancelCommand());
                        default -> openMoveMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openPoseMenu(Player player) {
        SimpleForm form = SimpleForm.builder()
                .title("!ngoi / !nhay")
                .button(lang.get("menus.quick.btn-sneak"), FormImage.Type.PATH, icon("clock", "textures/items/clock_item.png"))
                .button(lang.get("menus.quick.btn-jump"), FormImage.Type.PATH, icon("slime", "textures/items/slimeball.png"))
                .button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, actions.getSneakCommand());
                        case 1 -> api.sendCommand(player, actions.getJumpCommand());
                        default -> openMoveMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openWalkDirForm(Player player) {
        List<String> dirs = Arrays.asList("bac", "nam", "dong", "tay");
        List<String> labels = Arrays.asList(lang.get("menus.tp.dir-north"), lang.get("menus.tp.dir-south"), lang.get("menus.tp.dir-east"), lang.get("menus.tp.dir-west"));
        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.tp.dir-form-title"))
                .dropdown(lang.get("menus.tp.dir-dropdown"), labels, 0)
                .slider(lang.get("menus.tp.dir-slider"), 2, 128, 2, 24)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    api.sendCommand(player, actions.getWalkDirCommand(dirs.get(resp.asDropdown(0)), Math.round(resp.asSlider(1))));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openFollowForm(Player player) {
        SimpleForm form = SimpleForm.builder()
                .title("!follow")
                .button("&a&lFollow Me (" + player.getName() + ")", FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button("&e&lPick Online Player", FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button("&c&lStop Following (!follow off)", FormImage.Type.PATH, icon("barrier", "textures/blocks/barrier.png"))
                .button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, actions.getFollowCommand(player.getName()));
                        case 1 -> openPlayerListMenu(player);
                        case 2 -> api.sendCommand(player, actions.getFollowCommand("off"));
                        default -> openMoveMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openPatrolCircleForm(Player player) {
        List<String> modes = Arrays.asList("patrol", "patrol_off", "circle", "circle_off");
        List<String> labels = Arrays.asList("Tuần tra (!patrol <r>)", "Tắt tuần tra (!patrol off)", "Đi vòng tròn (!circle <r>)", "Tắt vòng tròn (!circle off)");
        CustomForm form = CustomForm.builder()
                .title("!patrol / !circle")
                .dropdown("Chế độ:", labels, 0)
                .slider("Bán kính (block):", 4, 48, 2, 12)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String m = modes.get(resp.asDropdown(0));
                    int r = Math.round(resp.asSlider(1));
                    switch (m) {
                        case "patrol" -> api.sendCommand(player, actions.getPatrolCommand(String.valueOf(r)));
                        case "patrol_off" -> api.sendCommand(player, actions.getPatrolCommand("off"));
                        case "circle" -> api.sendCommand(player, actions.getCircleCommand(String.valueOf(r)));
                        default -> api.sendCommand(player, actions.getCircleCommand("off"));
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openLookForm(Player player) {
        List<String> dirs = Arrays.asList("bac", "nam", "dong", "tay", player.getName());
        List<String> labels = Arrays.asList(lang.get("menus.tp.dir-north"), lang.get("menus.tp.dir-south"), lang.get("menus.tp.dir-east"), lang.get("menus.tp.dir-west"), "Nhìn tôi (" + player.getName() + ")");
        CustomForm form = CustomForm.builder()
                .title("!look")
                .dropdown("Hướng / mục tiêu:", labels, 4)
                .input("Hoặc nhập tọa độ / tên người chơi:", "VD: 100 64 -20", "")
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String custom = resp.asInput(1);
                    String target = (custom != null && !custom.trim().isEmpty()) ? custom.trim() : dirs.get(resp.asDropdown(0));
                    api.sendCommand(player, actions.getLookCommand(target));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openGotoForm(Player player, String defaultCoords) {
        openSingleInputForm(player, lang.get("menus.tp.goto-form-title"), lang.get("menus.tp.goto-form-label"), defaultCoords,
                coords -> api.sendCommand(player, cmd("goto", "!goto") + " " + coords));
    }

    // =========================================================================
    // Group 2: Gather, Farm & Survival (All 18 commands)
    // =========================================================================
    private void openGatherSurvivalMenu(Player player) {
        List<BotActionService.QuickFarmEntry> farms = actions.getQuickFarms();
        SimpleForm.Builder b = SimpleForm.builder()
                .title(lang.get("menus.mine.title"))
                .content(lang.get("menus.mine.content"))
                .button(lang.get("menus.mine.btn-custom"), FormImage.Type.PATH, icon("pickaxe", "textures/items/diamond_pickaxe.png"))
                .button(lang.get("menus.gather.btn-chop"), FormImage.Type.PATH, icon("axe", "textures/items/iron_axe.png"))
                .button(lang.get("menus.gather.btn-farm"), FormImage.Type.PATH, icon("wheat", "textures/items/wheat.png"))
                .button(lang.get("menus.gather.btn-plant"), FormImage.Type.PATH, icon("seeds", "textures/items/seeds_wheat.png"))
                .button(lang.get("menus.gather.btn-hunt"), FormImage.Type.PATH, icon("sword-iron", "textures/items/iron_sword.png"))
                .button(lang.get("menus.gather.btn-fish"), FormImage.Type.PATH, icon("fishing-rod", "textures/items/fishing_rod_uncast.png"))
                .button(lang.get("menus.gather.btn-pickup"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.gather.btn-craft"), FormImage.Type.PATH, icon("crafting-table", "textures/blocks/crafting_table_front.png"))
                .button(lang.get("menus.gather.btn-smelt"), FormImage.Type.PATH, icon("furnace", "textures/blocks/furnace_front_off.png"))
                .button(lang.get("menus.gather.btn-tunnel"), FormImage.Type.PATH, icon("pickaxe", "textures/items/diamond_pickaxe.png"))
                .button(lang.get("menus.gather.btn-pillar"), FormImage.Type.PATH, icon("cobblestone", "textures/blocks/cobblestone.png"))
                .button(lang.get("menus.gather.btn-scan"), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.gather.btn-use"), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.gather.btn-sleep"), FormImage.Type.PATH, icon("bed", "textures/items/bed_red.png"))
                .button(lang.get("menus.gather.btn-respawn"), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.gather.btn-afk"), FormImage.Type.PATH, icon("clock", "textures/items/clock_item.png"))
                .button(lang.get("menus.gather.btn-attack-mob"), FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button(lang.get("menus.gather.btn-wander"), FormImage.Type.PATH, icon("feather", "textures/items/feather.png"));

        for (BotActionService.QuickFarmEntry f : farms) {
            b.button(f.label() + "\n§f" + f.command(), FormImage.Type.PATH, f.icon());
        }
        b.button(lang.get("menus.mine.btn-return", "cmd", cmd("return_home", "!ve")), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"));
        b.button(lang.get("menus.mine.btn-cancel", "cmd", cmd("cancel_task", "!dung")), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"));
        b.button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));

        b.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id < 18) {
                switch (id) {
                    case 0 -> openMineForm(player);
                    case 1 -> openChopForm(player);
                    case 2 -> openFarmForm(player);
                    case 3 -> openSingleInputForm(player, "!plant", "Loại hạt / số lượng (bỏ trống = tự động):", "",
                            val -> api.sendCommand(player, actions.getPlantCommand(val)), true);
                    case 4 -> openHuntForm(player);
                    case 5 -> openToggleForm(player, "Câu cá (!fish)", "fish");
                    case 6 -> openSliderForm(player, "!pickup", "Bán kính nhặt đồ (block):", 2, 48, 16,
                            r -> api.sendCommand(player, actions.getPickupCommand(r)));
                    case 7 -> openItemCountForm(player, "!craft", "craft");
                    case 8 -> openItemCountForm(player, "!smelt", "smelt");
                    case 9 -> openTunnelForm(player);
                    case 10 -> openSliderForm(player, "!pillar", "Chiều cao leo (!pillar):", 1, 16, 3,
                            h -> api.sendCommand(player, actions.getPillarCommand(h)));
                    case 11 -> openScanForm(player);
                    case 12 -> openSingleInputForm(player, "!use", "Tọa độ X Y Z (bỏ trống = dùng tay/trước mặt):", "",
                            val -> api.sendCommand(player, actions.getUseCommand(val)), true);
                    case 13 -> api.sendCommand(player, actions.getSleepCommand());
                    case 14 -> api.sendCommand(player, actions.getRespawnCommand());
                    case 15 -> openToggleForm(player, "AFK An Toàn (!afk)", "afk");
                    case 16 -> openToggleForm(player, "Tự Đánh Quái (!attack_mob)", "attack_mob");
                    case 17 -> openToggleForm(player, "Tự Lang Thang (!wander)", "wander");
                }
                return;
            }
            int fIdx = id - 18;
            if (fIdx < farms.size()) api.sendCommand(player, farms.get(fIdx).command());
            else if (fIdx == farms.size()) api.sendCommand(player, cmd("return_home", "!ve"));
            else if (fIdx == farms.size() + 1) api.sendCommand(player, cmd("cancel_task", "!dung"));
            else showMainHub(player);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), b.build());
    }

    private void openMineForm(Player player) {
        List<String> blocks = config.getMiningBlocks();
        List<String> counts = new ArrayList<>(config.getMiningCounts());
        counts.add(0, lang.get("menus.mine.unlimited-label"));
        String cMine = cmd("mine", "!dao");
        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.mine.form-title"))
                .dropdown(lang.get("menus.mine.form-dropdown-block"), blocks, 0)
                .input(lang.get("menus.mine.form-input-block"), lang.get("menus.mine.form-input-placeholder"), "")
                .dropdown(lang.get("menus.mine.form-dropdown-count"), counts, Math.min(2, counts.size() - 1))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String custom = resp.asInput(1);
                    String block = (custom != null && !custom.trim().isEmpty()) ? custom.trim() : blocks.get(resp.asDropdown(0));
                    int idx = resp.asDropdown(2);
                    api.sendCommand(player, idx == 0 ? (cMine + " " + block) : (cMine + " " + block + " " + counts.get(idx)));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openChopForm(Player player) {
        List<String> logs = Arrays.asList("auto", "oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log", "dark_oak_log");
        List<String> counts = Arrays.asList("", "16", "32", "64", "128");
        CustomForm form = CustomForm.builder()
                .title("!chop")
                .dropdown("Loại gỗ:", logs, 0)
                .dropdown("Số lượng (trống = mặc định):", Arrays.asList("Mặc định", "16", "32", "64", "128"), 0)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String l = resp.asDropdown(0) == 0 ? null : logs.get(resp.asDropdown(0));
                    String cnt = counts.get(resp.asDropdown(1));
                    api.sendCommand(player, actions.getChopCommand(l, cnt));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openFarmForm(Player player) {
        List<String> crops = Arrays.asList("", "wheat", "carrots", "potatoes", "beetroots", "sugar_cane", "nether_wart");
        CustomForm form = CustomForm.builder()
                .title("!farm")
                .dropdown("Nông sản:", Arrays.asList("Tự động", "wheat", "carrots", "potatoes", "beetroots", "sugar_cane", "nether_wart"), 0)
                .input("Hoặc mã block / số lượng:", "VD: 64", "")
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String crop = crops.get(resp.asDropdown(0));
                    String extra = resp.asInput(1);
                    api.sendCommand(player, actions.getFarmCommand(crop, extra));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openHuntForm(Player player) {
        List<String> mobs = Arrays.asList("hostile", "zombie", "skeleton", "creeper", "spider", "cow", "pig", "sheep", "chicken", "off");
        CustomForm form = CustomForm.builder()
                .title("!hunt")
                .dropdown("Mục tiêu săn:", mobs, 0)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    api.sendCommand(player, actions.getHuntCommand(mobs.get(resp.asDropdown(0))));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openTunnelForm(Player player) {
        List<String> dirs = Arrays.asList("bac", "nam", "dong", "tay");
        CustomForm form = CustomForm.builder()
                .title("!tunnel (1x2)")
                .dropdown(lang.get("menus.tp.dir-dropdown"), Arrays.asList(lang.get("menus.tp.dir-north"), lang.get("menus.tp.dir-south"), lang.get("menus.tp.dir-east"), lang.get("menus.tp.dir-west")), 0)
                .slider("Độ dài hầm (block):", 2, 64, 2, 16)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    api.sendCommand(player, actions.getTunnelCommand(dirs.get(resp.asDropdown(0)), Math.round(resp.asSlider(1))));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openScanForm(Player player) {
        List<String> blocks = config.getMiningBlocks();
        CustomForm form = CustomForm.builder()
                .title("!scan")
                .dropdown("Chọn khối cần quét:", blocks, 0)
                .input("Hoặc nhập mã khối khác:", "diamond_ore", "")
                .slider("Bán kính quét:", 8, 64, 4, 24)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String custom = resp.asInput(1);
                    String block = (custom != null && !custom.trim().isEmpty()) ? custom.trim() : blocks.get(resp.asDropdown(0));
                    api.sendCommand(player, actions.getScanCommand(block, Math.round(resp.asSlider(2))));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openItemCountForm(Player player, String title, String type) {
        CustomForm form = CustomForm.builder()
                .title(title)
                .input("Mã vật phẩm:", type.equals("smelt") ? "iron_ore / raw_beef" : "torch / oak_planks", "")
                .input("Số lượng (tùy chọn):", "16", "")
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String item = resp.asInput(0);
                    String cnt = resp.asInput(1);
                    if (item == null || item.trim().isEmpty()) return;
                    String cmdStr = switch (type) {
                        case "smelt" -> actions.getSmeltCommand(item, cnt);
                        case "craft" -> actions.getCraftCommand(item, cnt);
                        default -> actions.getTakeCommand(item, cnt);
                    };
                    api.sendCommand(player, cmdStr);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    // =========================================================================
    // Group 3: Inventory & Delivery (All 13 commands + Server Kit/Inv)
    // =========================================================================
    private void openInventoryMenu(Player player) {
        String cEquip = cmd("equip", "!macdo");
        String cEat = cmd("eat", "!an");
        String cInv = cmd("inventory", "!tui");
        String cDrop = cmd("drop", "!vutdo");
        String cStore = cmd("store", "!catdo");
        String cReturn = cmd("return_home", "!ve");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.inv.title"))
                .content(lang.get("menus.inv.content"))
                .button(lang.get("menus.inv.btn-kits"), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.inv.btn-open"), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
                .button(lang.get("menus.inv.btn-equip", "cmd", cEquip), FormImage.Type.PATH, icon("chestplate", "textures/items/diamond_chestplate.png"))
                .button(lang.get("menus.inv.btn-eat", "cmd", cEat), FormImage.Type.PATH, icon("apple-gold", "textures/items/apple_golden.png"))
                .button(lang.get("menus.inv.btn-totem"), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.inv.btn-swap"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .button(lang.get("menus.inv.btn-hotbar"), FormImage.Type.PATH, icon("clock", "textures/items/clock_item.png"))
                .button(lang.get("menus.inv.btn-hold"), FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button(lang.get("menus.inv.btn-sort"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.inv.btn-report", "cmd", cInv), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.inv.btn-return", "cmd", cReturn), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.inv.btn-drop", "cmd", cDrop), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.inv.btn-store", "cmd", cStore), FormImage.Type.PATH, icon("cobblestone", "textures/blocks/cobblestone.png"))
                .button(lang.get("menus.inv.btn-take"), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
                .button(lang.get("menus.inv.btn-bot-give"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> openKitsMenu(player);
                        case 1 -> actions.openBotInventory(player);
                        case 2 -> api.sendCommand(player, cEquip);
                        case 3 -> api.sendCommand(player, cEat);
                        case 4 -> api.sendCommand(player, actions.getTotemCommand());
                        case 5 -> api.sendCommand(player, actions.getSwapCommand());
                        case 6 -> openHotbarForm(player);
                        case 7 -> openSingleInputForm(player, "!cam", "Tên vật phẩm muốn cầm:", "diamond_sword",
                                val -> api.sendCommand(player, actions.getHoldItemCommand(val)));
                        case 8 -> api.sendCommand(player, actions.getSortCommand());
                        case 9 -> api.sendCommand(player, cInv);
                        case 10 -> api.sendCommand(player, cReturn + " " + actions.formatTargetForGuard(player));
                        case 11 -> openDropMenu(player);
                        case 12 -> openStoreMenu(player);
                        case 13 -> openItemCountForm(player, "!take", "take");
                        case 14 -> openBotGiveForm(player, player.getName());
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openHotbarForm(Player player) {
        List<String> slots = Arrays.asList("1", "2", "3", "4", "5", "6", "7", "8", "9");
        CustomForm form = CustomForm.builder()
                .title("!hotbar (1-9)")
                .dropdown("Chọn ô thanh công cụ:", slots, 0)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    api.sendCommand(player, actions.getHotbarCommand(resp.asDropdown(0) + 1));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openDropMenu(Player player) {
        String cDrop = cmd("drop", "!vutdo");
        SimpleForm form = SimpleForm.builder()
                .title("!vutdo")
                .button("&e&lVứt Đồ Dư (giữ đồ xịn)", FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button("&c&lVứt TẤT CẢ (!vutdo all)", FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button("&b&lVứt Theo Tên Vật Phẩm", FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, cDrop);
                        case 1 -> api.sendCommand(player, cDrop + " all");
                        case 2 -> openSingleInputForm(player, "!vutdo", "Nhập vật phẩm [số lượng]:", "cobblestone 64",
                                val -> api.sendCommand(player, cDrop + " " + val));
                        default -> openInventoryMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openStoreMenu(Player player) {
        String cStore = cmd("store", "!catdo");
        SimpleForm form = SimpleForm.builder()
                .title("!catdo")
                .button("&a&lCất Đồ Dư Vào Rương", FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
                .button("&c&lCất TẤT CẢ (!catdo all)", FormImage.Type.PATH, icon("cobblestone", "textures/blocks/cobblestone.png"))
                .button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, cStore);
                        case 1 -> api.sendCommand(player, cStore + " all");
                        default -> openInventoryMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openBotGiveForm(Player player, String defaultTarget) {
        CustomForm form = CustomForm.builder()
                .title("!give (Bot ném đồ)")
                .input("Người nhận (có dấu . nếu là PE):", defaultTarget, defaultTarget)
                .input("Tên vật phẩm:", "totem_of_undying", "")
                .input("Số lượng (tùy chọn):", "1", "")
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String target = resp.asInput(0);
                    String item = resp.asInput(1);
                    String cnt = resp.asInput(2);
                    if (target != null && !target.isBlank() && item != null && !item.isBlank()) {
                        api.sendCommand(player, actions.getBotGiveCommand(target, item, cnt));
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    // =========================================================================
    // Group 4: Combat & Support (All 7 commands + 5 styles + 9 live toggles)
    // =========================================================================
    private void openCombatMenu(Player player) {
        BotStateSnapshot st = api.getCachedState();
        String cPvpOn = cmd("pvp_on", "!pvp on");
        String cPvpOff = cmd("pvp_off", "!pvp off");
        String cGuard = cmd("guard", "!hove");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.pvp.title"))
                .content(lang.get("menus.pvp.content",
                        "pvp", st.pvpMode ? lang.get("status.pvp-on") : lang.get("status.pvp-off"),
                        "style", st.pvpStyle.toUpperCase(Locale.ROOT)))
                .button(lang.get("menus.pvp.btn-on", "cmd", cPvpOn), FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button(lang.get("menus.pvp.btn-off", "cmd", cPvpOff), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.pvp.btn-clean-stop"), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.pvp.btn-guard-off"), FormImage.Type.PATH, icon("barrier", "textures/blocks/barrier.png"))
                .button(lang.get("menus.pvp.btn-assist"), FormImage.Type.PATH, icon("sword-iron", "textures/items/iron_sword.png"))
                .button(lang.get("menus.pvp.btn-retreat"), FormImage.Type.PATH, icon("feather", "textures/items/feather.png"))
                .button(lang.get("menus.pvp.btn-shield"), FormImage.Type.PATH, icon("chestplate", "textures/items/diamond_chestplate.png"))
                .button(lang.get("menus.pvp.btn-pick-target"), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.pvp.btn-style"), FormImage.Type.PATH, icon("bow", "textures/items/bow_standby.png"))
                .button(lang.get("menus.pvp.btn-skills"), FormImage.Type.PATH, icon("quick", "textures/items/nether_star.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, cPvpOn);
                        case 1 -> api.sendCommand(player, cPvpOff);
                        case 2 -> actions.sendCleanPvpStop(player);
                        case 3 -> api.sendCommand(player, cGuard + " off");
                        case 4 -> openAssistMenu(player);
                        case 5 -> openSliderForm(player, "!retreat", "Số block rút lui:", 8, 96, 24,
                                dist -> api.sendCommand(player, actions.getRetreatCommand(dist)));
                        case 6 -> openToggleForm(player, "Giơ Khiên (!shield)", "shield");
                        case 7 -> openPlayerListMenu(player);
                        case 8 -> openPvpStyleMenu(player);
                        case 9 -> openLiveSettingsForm(player);
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openAssistMenu(Player player) {
        SimpleForm form = SimpleForm.builder()
                .title("!assist")
                .button("&a&lAssist Me (" + player.getName() + ")", FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button("&e&lPick Ally Player", FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button("&c&lDisable Assist (!assist off)", FormImage.Type.PATH, icon("barrier", "textures/blocks/barrier.png"))
                .button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, actions.getAssistCommand(player.getName()));
                        case 1 -> openPlayerListMenu(player);
                        case 2 -> api.sendCommand(player, actions.getAssistCommand("off"));
                        default -> openCombatMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openPvpStyleMenu(Player player) {
        String cStyle = cmd("pvp_style", "!kieupvp");
        List<String> styles = config.getPvpStyles();
        SimpleForm.Builder builder = SimpleForm.builder().title(lang.get("menus.pvp.style-title"));
        String[] defaultIcons = {
                icon("quick", "textures/items/nether_star.png"),
                icon("sword-diamond", "textures/items/diamond_sword.png"),
                icon("tp-eye", "textures/items/ender_eye.png"),
                icon("bow", "textures/items/bow_standby.png"),
                icon("totem", "textures/items/totem.png")
        };
        for (int i = 0; i < styles.size(); i++) {
            String code = styles.get(i);
            builder.button(lang.getOrDefault("pvp-styles." + code, "&f&l" + code.toUpperCase(Locale.ROOT)),
                    FormImage.Type.PATH, defaultIcons[i % defaultIcons.length]);
        }
        builder.button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));
        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id >= 0 && id < styles.size()) api.sendCommand(player, cStyle + " " + styles.get(id));
            else openCombatMenu(player);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openLiveSettingsForm(Player player) {
        BotStateSnapshot st = api.getCachedState();
        String cSkill = cmd("pvp_skill", "!caidat");
        List<String> skills = config.getPvpSkills();

        CustomForm.Builder builder = CustomForm.builder().title(lang.get("menus.pvp.skills-title"));
        for (String skill : skills) {
            builder.toggle(lang.getOrDefault("pvp-skills." + skill, skill.toUpperCase(Locale.ROOT)), st.isSkillEnabled(skill));
        }
        builder.toggle(lang.get("forms.behavior.wander"), config.getSessionBoolean("enable-wander", true));
        builder.toggle(lang.get("forms.behavior.mob-combat"), config.getSessionBoolean("enable-mob-combat", true));
        builder.toggle(lang.get("forms.behavior.spawn-chest"), config.getSessionBoolean("enable-spawn-chest", true));

        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            List<String> cmds = new ArrayList<>();
            int idx = 0;
            for (String skill : skills) {
                boolean enabled = resp.asToggle(idx++);
                st.setSkillEnabled(skill, enabled);
                cmds.add(cSkill + " " + skill + " " + (enabled ? "on" : "off"));
            }
            boolean wander = resp.asToggle(idx++);
            boolean mob = resp.asToggle(idx++);
            boolean chest = resp.asToggle(idx);
            config.setSessionOverride("enable-wander", wander);
            config.setSessionOverride("enable-mob-combat", mob);
            config.setSessionOverride("enable-spawn-chest", chest);
            cmds.add(cSkill + " langthang " + (wander ? "on" : "off"));
            cmds.add(cSkill + " danhquai " + (mob ? "on" : "off"));
            cmds.add(cSkill + " ruongspawn " + (chest ? "on" : "off"));
            api.sendBatch(player, cmds);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    // =========================================================================
    // Players Picker (1-tap access into Attack, Guard, Assist, Follow, TPA, Deliver, Dump, Give, Msg, Look, TP, Owner)
    // =========================================================================
    private void openPlayerListMenu(Player player) {
        List<Player> targets = actions.getOnlineTargetPlayers();
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(lang.get("menus.players.title"))
                .content(lang.get("menus.players.content", "count", String.valueOf(targets.size())));
        for (Player target : targets) {
            builder.button(lang.get("menus.players.item-format", "player", target.getName(), "coords", actions.formatCoords(target.getLocation())),
                    FormImage.Type.PATH, icon("sword-iron", "textures/items/iron_sword.png"));
        }
        builder.button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));
        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id >= 0 && id < targets.size()) {
                Player chosen = targets.get(id);
                if (chosen.isOnline()) openPlayerActionMenu(player, chosen);
                else player.sendMessage(lang.msg("player-offline"));
            } else showMainHub(player);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openPlayerActionMenu(Player player, Player target) {
        String coords = actions.formatCoords(target.getLocation());
        String attackName = actions.formatTargetForAttack(target);
        String guardName = actions.formatTargetForGuard(target);
        String cAttack = cmd("attack", "!danh");
        String cGuard = cmd("guard", "!hove");
        String cGoto = cmd("goto", "!goto");
        String cReturn = cmd("return_home", "!ve");
        String cDrop = cmd("drop", "!vutdo");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.players.action-title", "player", target.getName()))
                .content(lang.get("menus.players.action-content", "player", target.getName(), "coords", coords))
                .button(lang.get("menus.players.btn-attack", "cmd", cAttack, "player", attackName), FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button(lang.get("menus.players.btn-guard", "cmd", cGuard, "clean_player", guardName), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.players.btn-assist-target", "player", guardName), FormImage.Type.PATH, icon("sword-iron", "textures/items/iron_sword.png"))
                .button(lang.get("menus.players.btn-follow-target", "player", guardName), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.players.btn-deliver", "cmd", cReturn, "player", guardName), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
                .button(lang.get("menus.players.btn-dump", "cmd", cDrop, "player", guardName), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.players.btn-bot-give", "player", target.getName()), FormImage.Type.PATH, icon("apple-gold", "textures/items/apple_golden.png"))
                .button(lang.get("menus.players.btn-tpa-target", "player", target.getName()), FormImage.Type.PATH, icon("quick", "textures/items/nether_star.png"))
                .button(lang.get("menus.players.btn-walk", "cmd", cGoto, "coords", coords), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.players.btn-tp"), FormImage.Type.PATH, icon("tp", "textures/items/ender_pearl.png"))
                .button(lang.get("menus.players.btn-look-target", "player", target.getName()), FormImage.Type.PATH, icon("tp-eye", "textures/items/ender_eye.png"))
                .button(lang.get("menus.players.btn-msg-target", "player", target.getName()), FormImage.Type.PATH, icon("sign", "textures/items/sign.png"))
                .button(lang.get("menus.players.btn-add-owner", "player", guardName), FormImage.Type.PATH, icon("name-tag", "textures/items/name_tag.png"))
                .button(lang.get("menus.players.btn-other"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, cAttack + " " + attackName);
                        case 1 -> api.sendCommand(player, cGuard + " on " + guardName);
                        case 2 -> api.sendCommand(player, actions.getAssistCommand(guardName));
                        case 3 -> api.sendCommand(player, actions.getFollowCommand(target.getName()));
                        case 4 -> api.sendCommand(player, cReturn + " " + guardName);
                        case 5 -> api.sendCommand(player, cDrop + " " + guardName);
                        case 6 -> openBotGiveForm(player, target.getName());
                        case 7 -> api.sendCommand(player, actions.getTpaCommandFor(target.getName()));
                        case 8 -> api.sendCommand(player, cGoto + " " + coords);
                        case 9 -> actions.teleportBotToTarget(player, target);
                        case 10 -> api.sendCommand(player, actions.getLookCommand(target.getName()));
                        case 11 -> openSingleInputForm(player, "!msg -> " + target.getName(), "Nội dung tin nhắn riêng:", "",
                                msg -> api.sendCommand(player, actions.getMsgCommand(target.getName(), msg)));
                        case 12 -> api.sendCommand(player, actions.getOwnerAddCommand(guardName));
                        default -> openPlayerListMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    // =========================================================================
    // Group 5: Control, Comms & System (All 15 commands + Combo presets)
    // =========================================================================
    private void openSystemChatMenu(Player player) {
        List<BotActionService.PresetEntry> presets = actions.getPresets();
        SimpleForm.Builder b = SimpleForm.builder()
                .title(lang.get("menus.chat.title"))
                .content(lang.get("menus.chat.content"))
                .button(lang.get("menus.chat.btn-custom"), FormImage.Type.PATH, icon("command-block", "textures/blocks/command_block.png"))
                .button(lang.get("menus.chat.btn-bot-chat", "cmd", cmd("chat", "!chat")), FormImage.Type.PATH, icon("sign", "textures/items/sign.png"))
                .button(lang.get("menus.chat.btn-server-cmd"), FormImage.Type.PATH, icon("command-block", "textures/blocks/command_block.png"))
                .button(lang.get("menus.chat.btn-msg"), FormImage.Type.PATH, icon("book", "textures/items/book_writable.png"))
                .button(lang.get("menus.chat.btn-players"), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.chat.btn-auth"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.chat.btn-help"), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"));

        for (BotActionService.PresetEntry p : presets) {
            b.button("§e§l" + p.label() + "\n§f" + p.rawCommands(), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"));
        }
        b.button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));

        b.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id < 7) {
                switch (id) {
                    case 0 -> openSingleInputForm(player, lang.get("menus.chat.custom-title"), lang.get("menus.chat.custom-label"), "",
                            c -> api.sendCommand(player, c));
                    case 1 -> openSingleInputForm(player, lang.get("menus.chat.bot-chat-title"), lang.get("menus.chat.bot-chat-label"), "",
                            m -> api.sendCommand(player, cmd("chat", "!chat") + " " + m));
                    case 2 -> openSingleInputForm(player, "!server", "Lệnh slash trên server:", "/home",
                            s -> api.sendCommand(player, actions.getServerCmd(s)));
                    case 3 -> openMsgForm(player);
                    case 4 -> api.sendCommand(player, actions.getPlayersListCommand());
                    case 5 -> api.sendCommand(player, actions.getAuthCommand());
                    case 6 -> openHelpGroupForm(player);
                }
                return;
            }
            int pIdx = id - 7;
            if (pIdx < presets.size()) actions.executePreset(player, presets.get(pIdx));
            else showMainHub(player);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), b.build());
    }

    private void openMsgForm(Player player) {
        CustomForm form = CustomForm.builder()
                .title("!msg")
                .input("Người nhận (có dấu . nếu là PE):", player.getName(), player.getName())
                .input("Nội dung tin nhắn:", "hello", "")
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String t = resp.asInput(0);
                    String m = resp.asInput(1);
                    if (t != null && !t.isBlank() && m != null && !m.isBlank()) {
                        api.sendCommand(player, actions.getMsgCommand(t, m));
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openHelpGroupForm(Player player) {
        List<String> groups = Arrays.asList("", "move", "farm", "items", "pvp", "core");
        CustomForm form = CustomForm.builder()
                .title("!help")
                .dropdown("Chọn nhóm lệnh:", Arrays.asList("Tất cả", "Di chuyển (move)", "Farm (farm)", "Túi đồ (items)", "PvP (pvp)", "Hệ thống (core)"), 0)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    api.sendCommand(player, actions.getHelpCommand(groups.get(resp.asDropdown(0))));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openPowerMenu(Player player) {
        boolean rand = config.getSessionBoolean("random-username", false);
        boolean autoStart = config.getLifecycleBoolean("auto-start", true);
        boolean autoStop = config.getLifecycleBoolean("auto-stop-on-shutdown", true);
        String name = actions.getActiveBotName();
        String host = config.getSessionString("host", "crossplayvn.seedloaf.gg");
        String ver = config.getSessionString("version", "1.21.4");
        String botDisplay = rand ? ("§e" + lang.get("messages.random-name")) : ("§a§l" + name);
        String onLbl = lang.get("menus.power.on-label");
        String offLbl = lang.get("menus.power.off-label");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.power.title"))
                .content(lang.get("menus.power.content",
                        "bot", botDisplay, "host", host, "version", ver,
                        "autostart", autoStart ? onLbl : offLbl, "autostop", autoStop ? onLbl : offLbl))
                .button(lang.get("menus.power.btn-start"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.power.btn-stop"), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.power.btn-quit-bot"), FormImage.Type.PATH, icon("barrier", "textures/blocks/barrier.png"))
                .button(lang.get("menus.power.btn-restart"), FormImage.Type.PATH, icon("clock", "textures/items/clock_item.png"))
                .button(lang.get("menus.power.btn-switch"), FormImage.Type.PATH, icon("name-tag", "textures/items/name_tag.png"))
                .button(lang.get("menus.power.btn-identity"), FormImage.Type.PATH, icon("book", "textures/items/book_writable.png"))
                .button(lang.get("menus.power.btn-behavior"), FormImage.Type.PATH, icon("redstone-torch", "textures/blocks/redstone_torch_on.png"))
                .button(lang.get("menus.power.btn-sync"), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.startBot(player);
                        case 1 -> api.stopBot(player);
                        case 2 -> api.sendCommand(player, actions.getBotQuitCommand());
                        case 3 -> api.restartBot(player);
                        case 4 -> openSwitchBotMenu(player);
                        case 5 -> openIdentityServerForm(player);
                        case 6 -> openBehaviorForm(player);
                        case 7 -> api.sendCommand(player, actions.getSyncCommand());
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openSwitchBotMenu(Player player) {
        List<String> known = new ArrayList<>(config.getKnownBots());
        for (String live : api.getCachedState().activeBots) {
            if (known.stream().noneMatch(s -> s.equalsIgnoreCase(live))) known.add(live);
        }
        String current = actions.getActiveBotName();
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(lang.get("menus.power.switch-title"))
                .content(lang.get("menus.power.switch-content", "bot", current));
        for (String bName : known) {
            boolean online = Bukkit.getPlayerExact(bName) != null;
            com.touchsmp.bridge.api.BotNode node = config.getNodeForBot(bName);
            boolean matchedNode = node != null && node.getBotName().equalsIgnoreCase(bName);
            String badge = matchedNode ? (" §7" + node.getTypeBadge()) : "";
            builder.button((bName.equalsIgnoreCase(current) ? "§a§l★ " : "§f§l") + bName + badge
                            + "\n" + (online ? lang.get("menus.power.switch-online") : lang.get("menus.power.switch-offline"))
                            + (matchedNode ? (" §7• " + node.getHostOnly()) : ""),
                    FormImage.Type.PATH, icon("name-tag", "textures/items/name_tag.png"));
        }
        builder.button(lang.get("menus.power.switch-add"), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"));
        builder.button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));
        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id >= 0 && id < known.size()) {
                actions.setActiveBotName(known.get(id));
                player.sendMessage(lang.msg("switched-bot", "bot", known.get(id)));
                openPowerMenu(player);
            } else if (id == known.size()) {
                openSingleInputForm(player, lang.get("menus.power.add-bot-title"), lang.get("menus.power.add-bot-label"), "",
                        newName -> {
                            actions.setActiveBotName(newName);
                            player.sendMessage(lang.msg("added-bot", "bot", newName));
                            openPowerMenu(player);
                        });
            } else openPowerMenu(player);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openIdentityServerForm(Player player) {
        List<String> playTimes = config.getPlayTimeOptions();
        String curMins = config.getSessionString("play-minutes", "720");
        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.power.identity-title"))
                .toggle(lang.get("forms.identity.random-user"), config.getSessionBoolean("random-username", false))
                .input(lang.get("forms.identity.custom-user"), "HuyHoangVN", config.getSessionString("custom-username", "HuyHoangVN"))
                .input(lang.get("forms.identity.host"), "crossplayvn.seedloaf.gg", config.getSessionString("host", "crossplayvn.seedloaf.gg"))
                .input(lang.get("forms.identity.port"), "25565", config.getSessionString("port", "25565"))
                .input(lang.get("forms.identity.version"), "1.21.4", config.getSessionString("version", "1.21.4"))
                .dropdown(lang.get("forms.identity.play-minutes"), playTimes, Math.max(0, playTimes.indexOf(curMins)))
                .input(lang.get("forms.identity.owners"), "Muitenvn,Ngocmuiten", config.getSessionString("command-owners", "Muitenvn,Ngocmuiten"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    config.setSessionOverride("random-username", resp.asToggle(0));
                    String n = resp.asInput(1); if (n != null && !n.trim().isEmpty()) actions.setActiveBotName(n.trim());
                    String h = resp.asInput(2); if (h != null && !h.trim().isEmpty()) config.setSessionOverride("host", h.trim());
                    String p = resp.asInput(3); if (p != null && !p.trim().isEmpty()) config.setSessionOverride("port", p.trim());
                    String v = resp.asInput(4); if (v != null && !v.trim().isEmpty()) config.setSessionOverride("version", v.trim());
                    config.setSessionOverride("play-minutes", playTimes.get(resp.asDropdown(5)));
                    String o = resp.asInput(6); config.setSessionOverride("command-owners", o == null ? "" : o.trim());
                    player.sendMessage(lang.msg("saved-config"));
                    openPowerMenu(player);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openBehaviorForm(Player player) {
        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.power.behavior-title"))
                .toggle(lang.get("forms.behavior.auto-start"), config.getLifecycleBoolean("auto-start", true))
                .toggle(lang.get("forms.behavior.auto-stop"), config.getLifecycleBoolean("auto-stop-on-shutdown", true))
                .toggle(lang.get("forms.behavior.attack"), config.getSessionBoolean("enable-attack", true))
                .toggle(lang.get("forms.behavior.wander"), config.getSessionBoolean("enable-wander", true))
                .toggle(lang.get("forms.behavior.mob-combat"), config.getSessionBoolean("enable-mob-combat", true))
                .toggle(lang.get("forms.behavior.respawn"), config.getSessionBoolean("enable-respawn", true))
                .toggle(lang.get("forms.behavior.spawn-chest"), config.getSessionBoolean("enable-spawn-chest", true))
                .toggle(lang.get("forms.behavior.chat-cmds"), config.getSessionBoolean("enable-chat-commands", true))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    config.setLifecycleOverride("auto-start", resp.asToggle(0));
                    config.setLifecycleOverride("auto-stop-on-shutdown", resp.asToggle(1));
                    config.setSessionOverride("enable-attack", resp.asToggle(2));
                    config.setSessionOverride("enable-wander", resp.asToggle(3));
                    config.setSessionOverride("enable-mob-combat", resp.asToggle(4));
                    config.setSessionOverride("enable-respawn", resp.asToggle(5));
                    config.setSessionOverride("enable-spawn-chest", resp.asToggle(6));
                    config.setSessionOverride("enable-chat-commands", resp.asToggle(7));
                    player.sendMessage(lang.msg("saved-behavior"));
                    openPowerMenu(player);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openSecurityMenu(Player player) {
        List<String> allowed = guard.getAllowedPlayers();
        List<String> blocked = guard.getBlockedPlayers();
        List<String> botOwners = api.getCachedState().owners;
        String empty = lang.get("messages.empty-list");
        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.security.title"))
                .content(lang.get("menus.security.content",
                        "allowed", allowed.isEmpty() ? empty : String.join(", ", allowed),
                        "blocked", blocked.isEmpty() ? empty : String.join(", ", blocked))
                        + "\n" + lang.get("menus.security.bot-owners", "owners", botOwners.isEmpty() ? empty : String.join(", ", botOwners)))
                .button(lang.get("menus.security.btn-allow"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.security.btn-block"), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.security.btn-unblock"), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.security.btn-owner-add"), FormImage.Type.PATH, icon("name-tag", "textures/items/name_tag.png"))
                .button(lang.get("menus.security.btn-owner-remove"), FormImage.Type.PATH, icon("barrier", "textures/blocks/barrier.png"))
                .button(lang.get("menus.security.btn-reload", "lang", lang.getActiveLang()), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> openSingleInputForm(player, lang.get("menus.security.allow-title"), lang.get("menus.security.input-label"), "",
                                s -> { guard.allowPlayer(s); player.sendMessage(lang.msg("allowed-added", "target", s)); openSecurityMenu(player); });
                        case 1 -> openSingleInputForm(player, lang.get("menus.security.block-title"), lang.get("menus.security.input-label"), "",
                                s -> { guard.blockPlayer(s); player.sendMessage(lang.msg("blocked-added", "target", s)); openSecurityMenu(player); });
                        case 2 -> openSingleInputForm(player, lang.get("menus.security.unblock-title"), lang.get("menus.security.input-label"), "",
                                s -> { boolean ok = guard.unblockPlayer(s); player.sendMessage(lang.msg(ok ? "unblocked-ok" : "unblocked-missing", "target", s)); openSecurityMenu(player); });
                        case 3 -> openSingleInputForm(player, lang.get("menus.security.owner-add-title"), lang.get("menus.security.input-label"), "",
                                s -> { api.sendCommand(player, actions.getOwnerAddCommand(s)); openSecurityMenu(player); });
                        case 4 -> openSingleInputForm(player, lang.get("menus.security.owner-remove-title"), lang.get("menus.security.input-label"), "",
                                s -> { api.sendCommand(player, actions.getOwnerRemoveCommand(s)); openSecurityMenu(player); });
                        case 5 -> { onReload.run(); player.sendMessage(lang.msg("reloaded", "lang", lang.getActiveLang())); openSecurityMenu(player); }
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    // ---- Reusable compact Form helpers ----
    private void openToggleForm(Player player, String title, String key) {
        SimpleForm form = SimpleForm.builder()
                .title(title)
                .button("&a&lBẬT (on)", FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button("&c&lTẮT (off)", FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    if (resp.clickedButtonId() == 0) api.sendCommand(player, cmd(key, "!" + key) + " on");
                    else if (resp.clickedButtonId() == 1) api.sendCommand(player, cmd(key, "!" + key) + " off");
                    else showMainHub(player);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openSliderForm(Player player, String title, String label, int min, int max, int def, java.util.function.IntConsumer cb) {
        CustomForm form = CustomForm.builder()
                .title(title)
                .slider(label, min, max, 1, def)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    cb.accept(Math.round(resp.asSlider(0)));
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openSingleInputForm(Player player, String title, String label, String def, java.util.function.Consumer<String> cb) {
        openSingleInputForm(player, title, label, def, cb, false);
    }

    private void openSingleInputForm(Player player, String title, String label, String def, java.util.function.Consumer<String> cb, boolean allowEmpty) {
        CustomForm form = CustomForm.builder()
                .title(title)
                .input(label, def == null ? "" : def, def == null ? "" : def)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String v = resp.asInput(0);
                    String clean = v == null ? "" : v.trim();
                    if (!allowEmpty && clean.isEmpty()) return;
                    cb.accept(clean);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }
}
