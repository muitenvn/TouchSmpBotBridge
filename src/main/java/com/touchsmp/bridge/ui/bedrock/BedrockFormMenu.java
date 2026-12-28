package com.touchsmp.bridge.ui.bedrock;

import com.touchsmp.bridge.action.BotActionService;
import com.touchsmp.bridge.api.BotApiService;
import com.touchsmp.bridge.api.BotStateSnapshot;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.hud.BotHudService;
import com.touchsmp.bridge.security.AccessGuard;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Clean, native Minecraft-styled Floodgate Cumulus UI (SimpleForm / CustomForm)
 * with native Bedrock icons on the left and zero hardcoded display text or commands.
 */
public class BedrockFormMenu {
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;
    private final BotApiService api;
    private final BotActionService actions;
    private final BotHudService hud;
    private final Runnable onReload;

    public BedrockFormMenu(
            PluginConfig config,
            LangManager lang,
            AccessGuard guard,
            BotApiService api,
            BotActionService actions,
            BotHudService hud,
            Runnable onReload
    ) {
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        this.api = api;
        this.actions = actions;
        this.hud = hud;
        this.onReload = onReload;
    }

    private String cmd(String key, String fallback) {
        return config.getMappedCommand(key, fallback);
    }

    private String icon(String key, String fallback) {
        return config.getBedrockIcon(key, fallback);
    }

    public void openMainMenu(Player player) {
        if (!guard.isAuthorized(player, true, "bedrock.main")) return;
        api.fetchState(player, () -> showMainHub(player));
    }

    public void openQuickMenuDirect(Player player) {
        if (!guard.isAuthorized(player, true, "bedrock.quick")) return;
        openQuickMenu(player);
    }

    private void showMainHub(Player player) {
        if (!guard.isAuthorized(player)) return;
        String summary = actions.getStatusSummary(player);
        String hudState = hud.isEnabledFor(player) ? lang.get("menus.power.on-label") : lang.get("menus.power.off-label");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.main.title"))
                .content(summary)
                .button(lang.get("menus.main.btn-quick"), FormImage.Type.PATH, icon("quick", "textures/items/nether_star.png"))
                .button(lang.get("menus.main.btn-tp"), FormImage.Type.PATH, icon("tp", "textures/items/ender_pearl.png"))
                .button(lang.get("menus.main.btn-players"), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.main.btn-pvp"), FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button(lang.get("menus.main.btn-mine"), FormImage.Type.PATH, icon("pickaxe", "textures/items/diamond_pickaxe.png"))
                .button(lang.get("menus.main.btn-inv"), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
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
                        case 1 -> openTeleportMenu(player);
                        case 2 -> openPlayerListMenu(player);
                        case 3 -> openPvpMenu(player);
                        case 4 -> openMineMenu(player);
                        case 5 -> openInventoryMenu(player);
                        case 6 -> openChatAndPresetsMenu(player);
                        case 7 -> openPowerMenu(player);
                        case 8 -> openSecurityMenu(player);
                        case 9 -> {
                            hud.toggle(player);
                            showMainHub(player);
                        }
                        case 10 -> api.handshake(player, ok -> showMainHub(player));
                        default -> {}
                    }
                })
                .build();

        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openQuickMenu(Player player) {
        String cStop = cmd("stop", "!stop");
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
                .button(lang.get("menus.quick.btn-resume", "cmd", cResume), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.quick.btn-guard", "cmd", cGuard), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.quick.btn-come", "cmd", cCome), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.quick.btn-eat", "cmd", cEat), FormImage.Type.PATH, icon("apple-gold", "textures/items/apple_golden.png"))
                .button(lang.get("menus.quick.btn-equip", "cmd", cEquip), FormImage.Type.PATH, icon("chestplate", "textures/items/diamond_chestplate.png"))
                .button(lang.get("menus.quick.btn-return", "cmd", cReturn), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
                .button(lang.get("menus.quick.btn-status", "cmd", cStatus), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, cStop);
                        case 1 -> api.sendCommand(player, cResume);
                        case 2 -> api.sendCommand(player, cGuard);
                        case 3 -> api.sendCommand(player, cCome);
                        case 4 -> api.sendCommand(player, cEat);
                        case 5 -> api.sendCommand(player, cEquip);
                        case 6 -> api.sendCommand(player, cReturn);
                        case 7 -> api.sendCommand(player, cStatus);
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openTeleportMenu(Player player) {
        String myCoords = actions.formatCoords(player.getLocation());
        Player botEntity = actions.findOnlineBot();
        String botStatus = (botEntity != null)
                ? lang.get("menus.tp.bot-online", "bot", botEntity.getName())
                : lang.get("menus.tp.bot-offline");
        String cGoto = cmd("goto", "!goto");
        String cChat = cmd("chat", "!chat");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.tp.title"))
                .content(botStatus + "\n" + lang.get("menus.tp.your-coords", "coords", myCoords))
                .button(lang.get("menus.tp.btn-pull"), FormImage.Type.PATH, icon("tp", "textures/items/ender_pearl.png"))
                .button(lang.get("menus.tp.btn-go"), FormImage.Type.PATH, icon("tp-eye", "textures/items/ender_eye.png"))
                .button(lang.get("menus.tp.btn-walk", "cmd", cGoto, "coords", myCoords), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.tp.btn-goto-input"), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.tp.btn-tpaccept"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.tp.btn-tpa-me", "player", player.getName()), FormImage.Type.PATH, icon("quick", "textures/items/nether_star.png"))
                .button(lang.get("menus.tp.btn-spawn"), FormImage.Type.PATH, icon("redstone-torch", "textures/blocks/redstone_torch_on.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> actions.teleportBotToPlayer(player);
                        case 1 -> actions.teleportPlayerToBot(player);
                        case 2 -> api.sendCommand(player, cGoto + " " + myCoords);
                        case 3 -> openGotoForm(player, myCoords);
                        case 4 -> api.sendCommand(player, cChat + " /tpaccept");
                        case 5 -> api.sendCommand(player, cChat + " /tpa " + player.getName());
                        case 6 -> api.sendCommand(player, cChat + " /spawn");
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openGotoForm(Player player, String defaultCoords) {
        String cGoto = cmd("goto", "!goto");
        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.tp.goto-form-title"))
                .input(lang.get("menus.tp.goto-form-label"), "120 64 -45", defaultCoords)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String coords = resp.asInput(0);
                    if (coords != null && !coords.trim().isEmpty()) {
                        api.sendCommand(player, cGoto + " " + coords.trim());
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openPlayerListMenu(Player player) {
        List<Player> targets = actions.getOnlineTargetPlayers();
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(lang.get("menus.players.title"))
                .content(lang.get("menus.players.content", "count", String.valueOf(targets.size())));

        for (Player target : targets) {
            String pos = actions.formatCoords(target.getLocation());
            builder.button(lang.get("menus.players.item-format", "player", target.getName(), "coords", pos),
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
            } else {
                showMainHub(player);
            }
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

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.players.action-title", "player", target.getName()))
                .content(lang.get("menus.players.action-content", "player", target.getName(), "coords", coords))
                .button(lang.get("menus.players.btn-attack", "cmd", cAttack, "player", attackName), FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button(lang.get("menus.players.btn-guard", "cmd", cGuard, "clean_player", guardName), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.players.btn-walk", "cmd", cGoto, "coords", coords), FormImage.Type.PATH, icon("players", "textures/items/compass_item.png"))
                .button(lang.get("menus.players.btn-tp"), FormImage.Type.PATH, icon("tp", "textures/items/ender_pearl.png"))
                .button(lang.get("menus.players.btn-other"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, cAttack + " " + attackName);
                        case 1 -> api.sendCommand(player, cGuard + " " + guardName);
                        case 2 -> api.sendCommand(player, cGoto + " " + coords);
                        case 3 -> actions.teleportBotToTarget(player, target);
                        default -> openPlayerListMenu(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openPvpMenu(Player player) {
        BotStateSnapshot st = api.getCachedState();
        String cPvpOn = cmd("pvp_on", "!pvp on");
        String cPvpOff = cmd("pvp_off", "!pvp off");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.pvp.title"))
                .content(lang.get("menus.pvp.content",
                        "pvp", st.pvpMode ? lang.get("status.pvp-on") : lang.get("status.pvp-off"),
                        "style", st.pvpStyle.toUpperCase(Locale.ROOT)))
                .button(lang.get("menus.pvp.btn-on", "cmd", cPvpOn), FormImage.Type.PATH, icon("sword-diamond", "textures/items/diamond_sword.png"))
                .button(lang.get("menus.pvp.btn-off", "cmd", cPvpOff), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.pvp.btn-clean-stop"), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.pvp.btn-pick-target"), FormImage.Type.PATH, icon("sword-iron", "textures/items/iron_sword.png"))
                .button(lang.get("menus.pvp.btn-style"), FormImage.Type.PATH, icon("bow", "textures/items/bow_standby.png"))
                .button(lang.get("menus.pvp.btn-skills"), FormImage.Type.PATH, icon("quick", "textures/items/nether_star.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.sendCommand(player, cPvpOn);
                        case 1 -> api.sendCommand(player, cPvpOff);
                        case 2 -> actions.sendCleanPvpStop(player);
                        case 3 -> openPlayerListMenu(player);
                        case 4 -> openPvpStyleMenu(player);
                        case 5 -> openPvpSkillsForm(player);
                        default -> showMainHub(player);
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
            String label = lang.getOrDefault("pvp-styles." + code, "&f&l" + code.toUpperCase(Locale.ROOT));
            builder.button(label, FormImage.Type.PATH, defaultIcons[i % defaultIcons.length]);
        }
        builder.button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));

        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id >= 0 && id < styles.size()) {
                api.sendCommand(player, cStyle + " " + styles.get(id));
            } else {
                openPvpMenu(player);
            }
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openPvpSkillsForm(Player player) {
        BotStateSnapshot st = api.getCachedState();
        String cSkill = cmd("pvp_skill", "!caidat");
        List<String> skills = config.getPvpSkills();

        CustomForm.Builder builder = CustomForm.builder().title(lang.get("menus.pvp.skills-title"));
        for (String skill : skills) {
            String label = lang.getOrDefault("pvp-skills." + skill, skill.toUpperCase(Locale.ROOT));
            builder.toggle(label, st.isSkillEnabled(skill));
        }

        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            List<String> cmds = new ArrayList<>();
            for (int i = 0; i < skills.size(); i++) {
                String skill = skills.get(i);
                boolean enabled = resp.asToggle(i);
                st.pvpSkills.put(skill.toLowerCase(Locale.ROOT), enabled);
                cmds.add(cSkill + " " + skill + " " + (enabled ? "on" : "off"));
            }
            api.sendBatch(player, cmds);
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openMineMenu(Player player) {
        List<BotActionService.QuickFarmEntry> farms = actions.getQuickFarms();
        String cReturn = cmd("return_home", "!ve");
        String cCancel = cmd("cancel_task", "!dung");

        SimpleForm.Builder builder = SimpleForm.builder()
                .title(lang.get("menus.mine.title"))
                .content(lang.get("menus.mine.content"))
                .button(lang.get("menus.mine.btn-custom"), FormImage.Type.PATH, icon("pickaxe", "textures/items/diamond_pickaxe.png"));

        for (BotActionService.QuickFarmEntry farm : farms) {
            builder.button(farm.label() + "\n§f" + farm.command(), FormImage.Type.PATH, farm.icon());
        }

        builder.button(lang.get("menus.mine.btn-return", "cmd", cReturn), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"));
        builder.button(lang.get("menus.mine.btn-cancel", "cmd", cCancel), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"));
        builder.button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));

        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id == 0) {
                openMineForm(player);
            } else if (id >= 1 && id <= farms.size()) {
                api.sendCommand(player, farms.get(id - 1).command());
            } else if (id == farms.size() + 1) {
                api.sendCommand(player, cReturn);
            } else if (id == farms.size() + 2) {
                api.sendCommand(player, cCancel);
            } else {
                showMainHub(player);
            }
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openMineForm(Player player) {
        List<String> blocks = config.getMiningBlocks();
        List<String> counts = config.getMiningCounts();
        String cMine = cmd("mine", "!dao");

        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.mine.form-title"))
                .dropdown(lang.get("menus.mine.form-dropdown-block"), blocks, 0)
                .input(lang.get("menus.mine.form-input-block"), lang.get("menus.mine.form-input-placeholder"), "")
                .dropdown(lang.get("menus.mine.form-dropdown-count"), counts, Math.min(1, counts.size() - 1))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String preset = blocks.get(resp.asDropdown(0));
                    String custom = resp.asInput(1);
                    String count = counts.get(resp.asDropdown(2));
                    String block = (custom != null && !custom.trim().isEmpty()) ? custom.trim() : preset;
                    api.sendCommand(player, cMine + " " + block + " " + count);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openInventoryMenu(Player player) {
        String cEquip = cmd("equip", "!macdo");
        String cEat = cmd("eat", "!an");
        String cInv = cmd("inventory", "!tui");
        String cDrop = cmd("drop", "!vutdo");
        String cStore = cmd("store", "!catdo");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.inv.title"))
                .content(lang.get("menus.inv.content"))
                .button(lang.get("menus.inv.btn-open"), FormImage.Type.PATH, icon("chest", "textures/blocks/chest_front.png"))
                .button(lang.get("menus.inv.btn-equip", "cmd", cEquip), FormImage.Type.PATH, icon("chestplate", "textures/items/diamond_chestplate.png"))
                .button(lang.get("menus.inv.btn-eat", "cmd", cEat), FormImage.Type.PATH, icon("apple-gold", "textures/items/apple_golden.png"))
                .button(lang.get("menus.inv.btn-report", "cmd", cInv), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.inv.btn-drop", "cmd", cDrop), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.inv.btn-store", "cmd", cStore), FormImage.Type.PATH, icon("cobblestone", "textures/blocks/cobblestone.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> actions.openBotInventory(player);
                        case 1 -> api.sendCommand(player, cEquip);
                        case 2 -> api.sendCommand(player, cEat);
                        case 3 -> api.sendCommand(player, cInv);
                        case 4 -> api.sendCommand(player, cDrop);
                        case 5 -> api.sendCommand(player, cStore);
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openChatAndPresetsMenu(Player player) {
        List<BotActionService.PresetEntry> presets = actions.getPresets();
        String cChat = cmd("chat", "!chat");

        SimpleForm.Builder builder = SimpleForm.builder()
                .title(lang.get("menus.chat.title"))
                .content(lang.get("menus.chat.content"))
                .button(lang.get("menus.chat.btn-custom"), FormImage.Type.PATH, icon("command-block", "textures/blocks/command_block.png"))
                .button(lang.get("menus.chat.btn-bot-chat", "cmd", cChat), FormImage.Type.PATH, icon("sign", "textures/items/sign.png"));

        for (BotActionService.PresetEntry preset : presets) {
            builder.button("§e§l" + preset.label() + "\n§f" + preset.rawCommands(),
                    FormImage.Type.PATH, icon("paper", "textures/items/paper.png"));
        }
        builder.button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));

        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id == 0) {
                openCustomCmdForm(player);
            } else if (id == 1) {
                openBotChatForm(player);
            } else if (id >= 2 && id < 2 + presets.size()) {
                actions.executePreset(player, presets.get(id - 2));
            } else {
                showMainHub(player);
            }
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openCustomCmdForm(Player player) {
        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.chat.custom-title"))
                .input(lang.get("menus.chat.custom-label"), lang.get("menus.chat.custom-placeholder"), "")
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String c = resp.asInput(0);
                    if (c != null && !c.trim().isEmpty()) api.sendCommand(player, c.trim());
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openBotChatForm(Player player) {
        String cChat = cmd("chat", "!chat");
        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.chat.bot-chat-title"))
                .input(lang.get("menus.chat.bot-chat-label"), lang.get("menus.chat.bot-chat-placeholder"), "")
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String m = resp.asInput(0);
                    if (m != null && !m.trim().isEmpty()) api.sendCommand(player, cChat + " " + m.trim());
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openPowerMenu(Player player) {
        boolean rand = config.raw().getBoolean("session.random-username", false);
        boolean autoStart = config.raw().getBoolean("auto-lifecycle.auto-start", true);
        boolean autoStop = config.raw().getBoolean("auto-lifecycle.auto-stop-on-shutdown", true);
        String name = actions.getActiveBotName();
        String host = config.raw().getString("session.host", "crossplayvn.seedloaf.gg");
        String ver = config.raw().getString("session.version", "1.21.4");

        String botDisplay = rand ? ("§e" + lang.get("messages.random-name")) : ("§a§l" + name);
        String onLbl = lang.get("menus.power.on-label");
        String offLbl = lang.get("menus.power.off-label");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.power.title"))
                .content(lang.get("menus.power.content",
                        "bot", botDisplay,
                        "host", host,
                        "version", ver,
                        "autostart", autoStart ? onLbl : offLbl,
                        "autostop", autoStop ? onLbl : offLbl))
                .button(lang.get("menus.power.btn-start"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.power.btn-stop"), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.power.btn-restart"), FormImage.Type.PATH, icon("clock", "textures/items/clock_item.png"))
                .button(lang.get("menus.power.btn-switch"), FormImage.Type.PATH, icon("name-tag", "textures/items/name_tag.png"))
                .button(lang.get("menus.power.btn-identity"), FormImage.Type.PATH, icon("book", "textures/items/book_writable.png"))
                .button(lang.get("menus.power.btn-behavior"), FormImage.Type.PATH, icon("redstone-torch", "textures/blocks/redstone_torch_on.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> api.startBot(player);
                        case 1 -> api.stopBot(player);
                        case 2 -> api.restartBot(player);
                        case 3 -> openSwitchBotMenu(player);
                        case 4 -> openIdentityServerForm(player);
                        case 5 -> openBehaviorForm(player);
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openSwitchBotMenu(Player player) {
        List<String> known = config.getKnownBots();
        String current = actions.getActiveBotName();

        SimpleForm.Builder builder = SimpleForm.builder()
                .title(lang.get("menus.power.switch-title"))
                .content(lang.get("menus.power.switch-content", "bot", current));

        for (String bName : known) {
            boolean online = Bukkit.getPlayerExact(bName) != null;
            builder.button((bName.equalsIgnoreCase(current) ? "§a§l★ " : "§f§l") + bName
                            + "\n" + (online ? lang.get("menus.power.switch-online") : lang.get("menus.power.switch-offline")),
                    FormImage.Type.PATH, icon("name-tag", "textures/items/name_tag.png"));
        }
        builder.button(lang.get("menus.power.switch-add"), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"));
        builder.button(lang.get("menus.back"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"));

        builder.validResultHandler(resp -> {
            if (!guard.isAuthorized(player)) return;
            int id = resp.clickedButtonId();
            if (id >= 0 && id < known.size()) {
                String picked = known.get(id);
                actions.setActiveBotName(picked);
                player.sendMessage(lang.msg("switched-bot", "bot", picked));
                openPowerMenu(player);
            } else if (id == known.size()) {
                openAddBotNameForm(player);
            } else {
                openPowerMenu(player);
            }
        });
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    private void openAddBotNameForm(Player player) {
        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.power.add-bot-title"))
                .input(lang.get("menus.power.add-bot-label"), "BotFarm01", "")
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String newName = resp.asInput(0);
                    if (newName != null && !newName.trim().isEmpty()) {
                        actions.setActiveBotName(newName.trim());
                        player.sendMessage(lang.msg("added-bot", "bot", newName.trim()));
                    }
                    openPowerMenu(player);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openIdentityServerForm(Player player) {
        boolean rand = config.raw().getBoolean("session.random-username", false);
        String customName = config.raw().getString("session.custom-username", "HuyHoangVN");
        String host = config.raw().getString("session.host", "crossplayvn.seedloaf.gg");
        String port = config.raw().getString("session.port", "25565");
        String ver = config.raw().getString("session.version", "1.21.4");
        String owners = config.raw().getString("session.command-owners", "Muitenvn,.Ngocmuiten");
        String curMins = config.raw().getString("session.play-minutes", "720");
        List<String> playTimes = config.getPlayTimeOptions();
        int minIdx = Math.max(0, playTimes.indexOf(curMins));

        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.power.identity-title"))
                .toggle(lang.get("forms.identity.random-user"), rand)
                .input(lang.get("forms.identity.custom-user"), "HuyHoangVN", customName)
                .input(lang.get("forms.identity.host"), "crossplayvn.seedloaf.gg", host)
                .input(lang.get("forms.identity.port"), "25565", port)
                .input(lang.get("forms.identity.version"), "1.21.4", ver)
                .dropdown(lang.get("forms.identity.play-minutes"), playTimes, minIdx)
                .input(lang.get("forms.identity.owners"), "Muitenvn,.Ngocmuiten", owners)
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    config.raw().set("session.random-username", resp.asToggle(0));
                    String n = resp.asInput(1);
                    if (n != null && !n.trim().isEmpty()) actions.setActiveBotName(n.trim());
                    String h = resp.asInput(2);
                    if (h != null && !h.trim().isEmpty()) config.raw().set("session.host", h.trim());
                    String p = resp.asInput(3);
                    if (p != null && !p.trim().isEmpty()) config.raw().set("session.port", p.trim());
                    String v = resp.asInput(4);
                    if (v != null && !v.trim().isEmpty()) config.raw().set("session.version", v.trim());
                    config.raw().set("session.play-minutes", playTimes.get(resp.asDropdown(5)));
                    String o = resp.asInput(6);
                    config.raw().set("session.command-owners", o == null ? "" : o.trim());
                    config.save();
                    player.sendMessage(lang.msg("saved-config"));
                    openPowerMenu(player);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openBehaviorForm(Player player) {
        CustomForm form = CustomForm.builder()
                .title(lang.get("menus.power.behavior-title"))
                .toggle(lang.get("forms.behavior.auto-start"), config.raw().getBoolean("auto-lifecycle.auto-start", true))
                .toggle(lang.get("forms.behavior.auto-stop"), config.raw().getBoolean("auto-lifecycle.auto-stop-on-shutdown", true))
                .toggle(lang.get("forms.behavior.attack"), config.raw().getBoolean("session.enable-attack", true))
                .toggle(lang.get("forms.behavior.wander"), config.raw().getBoolean("session.enable-wander", true))
                .toggle(lang.get("forms.behavior.mob-combat"), config.raw().getBoolean("session.enable-mob-combat", true))
                .toggle(lang.get("forms.behavior.respawn"), config.raw().getBoolean("session.enable-respawn", true))
                .toggle(lang.get("forms.behavior.spawn-chest"), config.raw().getBoolean("session.enable-spawn-chest", true))
                .toggle(lang.get("forms.behavior.chat-cmds"), config.raw().getBoolean("session.enable-chat-commands", true))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    config.raw().set("auto-lifecycle.auto-start", resp.asToggle(0));
                    config.raw().set("auto-lifecycle.auto-stop-on-shutdown", resp.asToggle(1));
                    config.raw().set("session.enable-attack", resp.asToggle(2));
                    config.raw().set("session.enable-wander", resp.asToggle(3));
                    config.raw().set("session.enable-mob-combat", resp.asToggle(4));
                    config.raw().set("session.enable-respawn", resp.asToggle(5));
                    config.raw().set("session.enable-spawn-chest", resp.asToggle(6));
                    config.raw().set("session.enable-chat-commands", resp.asToggle(7));
                    config.save();
                    player.sendMessage(lang.msg("saved-behavior"));
                    openPowerMenu(player);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openSecurityMenu(Player player) {
        List<String> allowed = guard.getAllowedPlayers();
        List<String> blocked = guard.getBlockedPlayers();
        String empty = lang.get("messages.empty-list");

        SimpleForm form = SimpleForm.builder()
                .title(lang.get("menus.security.title"))
                .content(lang.get("menus.security.content",
                        "allowed", allowed.isEmpty() ? empty : String.join(", ", allowed),
                        "blocked", blocked.isEmpty() ? empty : String.join(", ", blocked)))
                .button(lang.get("menus.security.btn-allow"), FormImage.Type.PATH, icon("emerald", "textures/items/emerald.png"))
                .button(lang.get("menus.security.btn-block"), FormImage.Type.PATH, icon("redstone-dust", "textures/items/redstone_dust.png"))
                .button(lang.get("menus.security.btn-unblock"), FormImage.Type.PATH, icon("totem", "textures/items/totem.png"))
                .button(lang.get("menus.security.btn-reload", "lang", lang.getActiveLang()), FormImage.Type.PATH, icon("paper", "textures/items/paper.png"))
                .button(lang.get("menus.back-main"), FormImage.Type.PATH, icon("arrow", "textures/items/arrow.png"))
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    switch (resp.clickedButtonId()) {
                        case 0 -> openSecurityInputForm(player, 0);
                        case 1 -> openSecurityInputForm(player, 1);
                        case 2 -> openSecurityInputForm(player, 2);
                        case 3 -> {
                            onReload.run();
                            player.sendMessage(lang.msg("reloaded", "lang", lang.getActiveLang()));
                            openSecurityMenu(player);
                        }
                        default -> showMainHub(player);
                    }
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }

    private void openSecurityInputForm(Player player, int mode) {
        String titleKey = switch (mode) {
            case 0 -> "menus.security.allow-title";
            case 1 -> "menus.security.block-title";
            default -> "menus.security.unblock-title";
        };
        CustomForm form = CustomForm.builder()
                .title(lang.get(titleKey))
                .input(lang.get("menus.security.input-label"), "Muitenvn / .Ngocmuiten", "")
                .validResultHandler(resp -> {
                    if (!guard.isAuthorized(player)) return;
                    String target = resp.asInput(0);
                    if (target != null && !target.trim().isEmpty()) {
                        String clean = target.trim();
                        if (mode == 0) {
                            guard.allowPlayer(clean);
                            player.sendMessage(lang.msg("allowed-added", "target", clean));
                        } else if (mode == 1) {
                            guard.blockPlayer(clean);
                            player.sendMessage(lang.msg("blocked-added", "target", clean));
                        } else {
                            boolean ok = guard.unblockPlayer(clean);
                            player.sendMessage(lang.msg(ok ? "unblocked-ok" : "unblocked-missing", "target", clean));
                        }
                    }
                    openSecurityMenu(player);
                })
                .build();
        FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }
}
