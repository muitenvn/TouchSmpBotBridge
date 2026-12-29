package com.touchsmp.ui.menu;

import com.touchsmp.ui.config.LangManager;
import com.touchsmp.ui.config.PluginConfig;
import com.touchsmp.ui.model.MenuAction;
import com.touchsmp.ui.model.MenuButton;
import com.touchsmp.ui.model.MenuCell;
import com.touchsmp.ui.model.MenuDefinition;
import com.touchsmp.ui.model.MenuRow;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.BiConsumer;

/**
 * Loads all YAML menus from plugins/TouchSmpBedrockUI/menus/*.yml and registers
 * their commands/aliases dynamically without requiring plugin.yml edits or restarts.
 */
public class MenuManager {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;
    private final BiConsumer<Player, MenuDefinition> opener;

    private final Map<String, MenuDefinition> menus = new LinkedHashMap<>();
    private final List<Command> registeredDynamicCommands = new ArrayList<>();

    public MenuManager(
            JavaPlugin plugin,
            PluginConfig config,
            LangManager lang,
            BiConsumer<Player, MenuDefinition> opener
    ) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
        this.opener = opener;
    }

    public void reload() {
        unregisterDynamicCommands();
        menus.clear();

        File menusDir = new File(plugin.getDataFolder(), "menus");
        if (!menusDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            menusDir.mkdirs();
        }
        File sampleFile = new File(menusDir, "menu_nhanh.yml");
        File[] existing = menusDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (!sampleFile.exists() && (existing == null || existing.length == 0)) {
            plugin.saveResource("menus/menu_nhanh.yml", false);
        }

        File[] files = menusDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) return;
        Arrays.sort(files, Comparator.comparing(File::getName));

        Set<String> usedFlags = new HashSet<>();
        int autoFlagIndex = 0;

        for (File file : files) {
            try {
                MenuDefinition def = parseMenu(file, usedFlags, autoFlagIndex++);
                if (def != null) {
                    menus.put(def.id().toLowerCase(Locale.ROOT), def);
                    usedFlags.add(def.flagCode().toLowerCase(Locale.ROOT));
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Failed to load menu YAML " + file.getName() + ": " + e.getMessage());
            }
        }

        registerDynamicCommands();
    }

    public Collection<MenuDefinition> getMenus() {
        return Collections.unmodifiableCollection(menus.values());
    }

    public MenuDefinition getMenu(String id) {
        if (id == null) return null;
        return menus.get(id.trim().toLowerCase(Locale.ROOT));
    }

    private MenuDefinition parseMenu(File file, Set<String> usedFlags, int autoIdx) {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        String fallbackId = file.getName().substring(0, file.getName().length() - 4);
        String id = yml.getString("id", fallbackId).trim();
        if (id.isEmpty()) id = fallbackId;

        String command = yml.getString("command", "").trim();
        if (command.startsWith("/")) command = command.substring(1);

        List<String> aliases = new ArrayList<>();
        for (String a : yml.getStringList("aliases")) {
            if (a != null && !a.trim().isEmpty()) {
                String clean = a.trim();
                if (clean.startsWith("/")) clean = clean.substring(1);
                aliases.add(clean);
            }
        }

        String title = yml.getString("title", id);
        String subtitle = yml.getString("subtitle", "");
        String platform = yml.getString("platform", config.getDefaultPlatform()).trim().toLowerCase(Locale.ROOT);
        if (!platform.equals("bedrock") && !platform.equals("java") && !platform.equals("both")) {
            platform = "both";
        }

        String flag = yml.getString("flag", "").trim().toLowerCase(Locale.ROOT);
        if (flag.isEmpty() || usedFlags.contains(flag)) {
            flag = generateUniqueFlag(usedFlags, autoIdx);
        }

        int panelW = yml.getInt("panel.width", config.getDefaultPanelWidth());
        int panelH = yml.getInt("panel.height", config.getDefaultPanelHeight());
        String panelBg = yml.getString("panel.bg-color", config.getDefaultPanelBgColor());
        String panelBorder = yml.getString("panel.border-color", config.getDefaultPanelBorderColor());
        double panelOpacity = PluginConfig.clamp01(yml.getDouble("panel.opacity", config.getDefaultPanelOpacity()));
        int panelPadding = Math.max(0, yml.getInt("panel.padding", 6));
        int rowGap = Math.max(0, yml.getInt("panel.row-gap", config.getDefaultRowGap()));

        // Parse buttons first
        Map<String, MenuButton> buttons = new LinkedHashMap<>();
        List<Map<?, ?>> btnList = yml.getMapList("buttons");
        for (Map<?, ?> map : btnList) {
            String bId = str(map, "id", "").trim();
            if (bId.isEmpty()) continue;
            String label = str(map, "label", bId);
            String subtext = str(map, "subtext", "");
            String icon = str(map, "icon", "");
            String perm = str(map, "permission", "");
            Material mat = resolveJavaMaterial(str(map, "java-material", ""), icon);

            List<MenuAction> actions = new ArrayList<>();
            Object rawActions = map.get("actions");
            if (rawActions instanceof List<?> aList) {
                for (Object item : aList) {
                    if (item != null) {
                        MenuAction parsed = MenuAction.parse(item.toString());
                        if (parsed != null) actions.add(parsed);
                    }
                }
            }
            buttons.put(bId, new MenuButton(bId, label, subtext, icon, mat, perm, actions));
        }

        // Parse layout.rows
        List<MenuRow> rows = new ArrayList<>();
        List<Map<?, ?>> rowList = yml.getMapList("layout.rows");
        for (Map<?, ?> rMap : rowList) {
            int rHeight = intVal(rMap, "height", 40);
            int rGap = intVal(rMap, "gap", config.getDefaultCellGap());
            int rPadding = intVal(rMap, "padding", 0);
            int rOffsetX = intVal(rMap, "offset_x", intVal(rMap, "offset-x", 0));
            int rOffsetY = intVal(rMap, "offset_y", intVal(rMap, "offset-y", 0));
            String rAlign = str(rMap, "align", "center").toLowerCase(Locale.ROOT);

            List<MenuCell> cells = new ArrayList<>();
            Object rawCells = rMap.get("cells");
            if (rawCells instanceof List<?> cList) {
                for (Object cObj : cList) {
                    if (!(cObj instanceof Map<?, ?> cMap)) continue;
                    boolean isSpacer = boolVal(cMap, "spacer", false)
                            || (str(cMap, "type", "").equalsIgnoreCase("spacer"));
                    String buttonId = str(cMap, "button", "").trim();
                    if (buttonId.isEmpty() && !isSpacer) {
                        isSpacer = true;
                    }
                    String widthSpec = str(cMap, "width", "").trim();
                    double weight = dblVal(cMap, "weight", 1.0);
                    if (weight <= 0) weight = 1.0;
                    int cHeight = intVal(cMap, "height", rHeight);
                    int cOffX = intVal(cMap, "offset_x", intVal(cMap, "offset-x", 0));
                    int cOffY = intVal(cMap, "offset_y", intVal(cMap, "offset-y", 0));
                    int iconSize = intVal(cMap, "icon-size", intVal(cMap, "icon_size", config.getDefaultIconSize()));
                    String style = str(cMap, "style", "horizontal").toLowerCase(Locale.ROOT);
                    String bg = str(cMap, "bg-color", str(cMap, "bg_color", config.getDefaultButtonBgColor()));
                    String hover = str(cMap, "hover-color", str(cMap, "hover_color", config.getDefaultButtonHoverColor()));
                    String pressed = str(cMap, "pressed-color", str(cMap, "pressed_color", config.getDefaultButtonPressedColor()));
                    String border = str(cMap, "border-color", str(cMap, "border_color", config.getDefaultButtonBorderColor()));
                    double opacity = PluginConfig.clamp01(dblVal(cMap, "opacity", config.getDefaultButtonOpacity()));

                    cells.add(new MenuCell(isSpacer, buttonId, widthSpec, weight, cHeight, cOffX, cOffY,
                            iconSize, style, bg, hover, pressed, border, opacity));
                }
            }
            if (!cells.isEmpty()) {
                rows.add(new MenuRow(rHeight, rGap, rPadding, rOffsetX, rOffsetY, rAlign, cells));
            }
        }

        // Auto-generate simple 2-column grid rows if YAML omitted layout.rows
        if (rows.isEmpty() && !buttons.isEmpty()) {
            List<String> ids = new ArrayList<>(buttons.keySet());
            for (int i = 0; i < ids.size(); i += 2) {
                List<MenuCell> cells = new ArrayList<>();
                for (int j = i; j < Math.min(i + 2, ids.size()); j++) {
                    cells.add(new MenuCell(false, ids.get(j), "", 1.0, 38, 0, 0,
                            config.getDefaultIconSize(), "horizontal",
                            config.getDefaultButtonBgColor(), config.getDefaultButtonHoverColor(),
                            config.getDefaultButtonPressedColor(), config.getDefaultButtonBorderColor(),
                            config.getDefaultButtonOpacity()));
                }
                rows.add(new MenuRow(38, config.getDefaultCellGap(), 0, 0, 0, "center", cells));
            }
        }

        // Java Chest GUI overrides
        int javaRows = Math.max(1, Math.min(6, yml.getInt("java.rows", 4)));
        Map<String, Integer> javaSlots = new LinkedHashMap<>();
        ConfigurationSection slotSec = yml.getConfigurationSection("java.slots");
        if (slotSec != null) {
            for (String k : slotSec.getKeys(false)) {
                javaSlots.put(k, slotSec.getInt(k));
            }
        }

        double fontScaleLabel = yml.getDouble("panel.font-scale-label", yml.getDouble("font-scale-label", 0.0));
        double fontScaleSubtext = yml.getDouble("panel.font-scale-subtext", yml.getDouble("font-scale-subtext", 0.0));

        return new MenuDefinition(id, command, aliases, title, subtitle, platform, flag,
                panelW, panelH, panelBg, panelBorder, panelOpacity, panelPadding, rowGap,
                rows, javaRows, javaSlots, buttons, fontScaleLabel, fontScaleSubtext);
    }

    private String generateUniqueFlag(Set<String> used, int startIdx) {
        int n = startIdx + 1;
        while (true) {
            String candidate = String.format("%02x", n & 0xFF);
            if (!used.contains(candidate)) return candidate;
            n++;
        }
    }

    private void registerDynamicCommands() {
        CommandMap map = getCommandMap();
        if (map == null) return;

        for (MenuDefinition menu : menus.values()) {
            if (menu.command().isEmpty()) continue;

            Command existing = map.getCommand(menu.command());
            if (existing != null && !registeredDynamicCommands.contains(existing)) {
                plugin.getLogger().warning("Command /" + menu.command()
                        + " is already registered by another plugin (e.g. zMenu). "
                        + "Still accessible via /tsui open " + menu.id() + " or aliases.");
                // Register only non-conflicting aliases
                for (String alias : menu.aliases()) {
                    if (map.getCommand(alias) == null) {
                        Command aliasCmd = createMenuCommand(alias, List.of(), menu);
                        map.register(plugin.getName().toLowerCase(Locale.ROOT), aliasCmd);
                        registeredDynamicCommands.add(aliasCmd);
                    }
                }
                continue;
            }

            List<String> freeAliases = new ArrayList<>();
            for (String alias : menu.aliases()) {
                if (map.getCommand(alias) == null) {
                    freeAliases.add(alias);
                }
            }
            Command cmd = createMenuCommand(menu.command(), freeAliases, menu);
            map.register(plugin.getName().toLowerCase(Locale.ROOT), cmd);
            registeredDynamicCommands.add(cmd);
        }
    }

    private Command createMenuCommand(String name, List<String> aliases, MenuDefinition menu) {
        return new Command(name, "Open menu " + menu.id(), "/" + name, aliases) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(lang.msg("player-only"));
                    return true;
                }
                opener.accept(player, menu);
                return true;
            }
        };
    }

    private void unregisterDynamicCommands() {
        CommandMap map = getCommandMap();
        if (map == null) return;
        for (Command cmd : registeredDynamicCommands) {
            cmd.unregister(map);
        }
        try {
            Field knownField = map.getClass().getDeclaredField("knownCommands");
            knownField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Command> known = (Map<String, Command>) knownField.get(map);
            for (Command cmd : registeredDynamicCommands) {
                known.entrySet().removeIf(e -> e.getValue() == cmd);
            }
        } catch (Throwable ignored) {}
        registeredDynamicCommands.clear();
    }

    private CommandMap getCommandMap() {
        try {
            Field f = Bukkit.getServer().getClass().getDeclaredField("commandMap");
            f.setAccessible(true);
            return (CommandMap) f.get(Bukkit.getServer());
        } catch (Throwable t) {
            plugin.getLogger().warning("Could not access Bukkit CommandMap: " + t.getMessage());
            return null;
        }
    }

    private Material resolveJavaMaterial(String explicit, String bedrockIcon) {
        if (explicit != null && !explicit.trim().isEmpty()) {
            Material m = Material.matchMaterial(explicit.trim().toUpperCase(Locale.ROOT));
            if (m != null && m != Material.AIR) return m;
        }
        if (bedrockIcon == null || bedrockIcon.isEmpty()) return Material.PAPER;
        String low = bedrockIcon.toLowerCase(Locale.ROOT);
        if (low.contains("bed_red") || low.contains("bed")) return Material.RED_BED;
        if (low.contains("compass")) return Material.COMPASS;
        if (low.contains("ender_pearl")) return Material.ENDER_PEARL;
        if (low.contains("ender_eye")) return Material.ENDER_EYE;
        if (low.contains("emerald")) return Material.EMERALD;
        if (low.contains("barrier")) return Material.BARRIER;
        if (low.contains("nether_star")) return Material.NETHER_STAR;
        if (low.contains("arrow")) return Material.ARROW;
        if (low.contains("command_block")) return Material.COMMAND_BLOCK;
        if (low.contains("diamond_sword")) return Material.DIAMOND_SWORD;
        if (low.contains("iron_sword")) return Material.IRON_SWORD;
        if (low.contains("pickaxe")) return Material.DIAMOND_PICKAXE;
        if (low.contains("chest")) return Material.CHEST;
        if (low.contains("totem")) return Material.TOTEM_OF_UNDYING;
        if (low.contains("book")) return Material.BOOK;
        return Material.PAPER;
    }

    private static String str(Map<?, ?> map, String key, String def) {
        Object v = map.get(key);
        return v == null ? def : v.toString();
    }

    private static int intVal(Map<?, ?> map, String key, int def) {
        Object v = map.get(key);
        if (v instanceof Number n) return n.intValue();
        if (v == null) return def;
        try {
            return Integer.parseInt(v.toString().trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double dblVal(Map<?, ?> map, String key, double def) {
        Object v = map.get(key);
        if (v instanceof Number n) return n.doubleValue();
        if (v == null) return def;
        try {
            return Double.parseDouble(v.toString().trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean boolVal(Map<?, ?> map, String key, boolean def) {
        Object v = map.get(key);
        if (v instanceof Boolean b) return b;
        if (v == null) return def;
        return Boolean.parseBoolean(v.toString().trim());
    }
}
