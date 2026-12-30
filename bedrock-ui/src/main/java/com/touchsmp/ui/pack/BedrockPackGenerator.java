package com.touchsmp.ui.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.touchsmp.ui.config.PluginConfig;
import com.touchsmp.ui.model.MenuButton;
import com.touchsmp.ui.model.MenuCell;
import com.touchsmp.ui.model.MenuDefinition;
import com.touchsmp.ui.model.MenuRow;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Generates a 100% Geyser 2.13.0-compatible Bedrock Resource Pack (.mcpack):
 * - manifest.json format_version: 2 (avoids Geyser format_version 3 bug)
 * - Persistent UUIDs + auto-incrementing patch version in pack-meta.properties
 * - Pure-Java rounded 9-slice white tintable UI PNGs + sidecars + crisp 64x64 pack_icon.png
 * - ui/server_form.json preserving exact vanilla long_form & custom_form for other plugins,
 *   while switching tagged menus (#title_text) into horizontal/grid/staggered layouts.
 */
public class BedrockPackGenerator {
    public record BuildResult(File packFile, String version, int menuCount, int variantCount) {}

    public record PackOptions(
            String packName,
            String packDescription,
            String outputFile,
            int[] minEngineVersion,
            String permissionHideMode,
            String pluginVersion,
            String bindMode,
            boolean reskinVanillaForms,
            int vanillaGridColumns,
            int vanillaButtonHeight,
            double fontScaleLabel,
            double fontScaleSubtext,
            double vanillaFontScale,
            boolean showModeButton,
            double modeFooterScale,
            String modeFooterLabel,
            String panelBgColor,
            String panelBorderColor,
            String subBoxBgColor,
            String buttonBgColor,
            String buttonHoverColor,
            String buttonPressedColor,
            String buttonBorderColor
    ) {
        public PackOptions(
                String packName,
                String packDescription,
                String outputFile,
                int[] minEngineVersion,
                String permissionHideMode,
                String pluginVersion,
                String bindMode
        ) {
            this(packName, packDescription, outputFile, minEngineVersion, permissionHideMode,
                    pluginVersion, bindMode, true, 2, 34, 0.94, 0.80, 0.90, true,
                    0.78, "§fĐổi kiểu UI §7(lưới/rương/dọc)",
                    "#121824", "#334461", "#0B1019", "#212B3D", "#36557E", "#1E3554", "#4E8DF5");
        }

        public PackOptions(
                String packName,
                String packDescription,
                String outputFile,
                int[] minEngineVersion,
                String permissionHideMode,
                String pluginVersion,
                String bindMode,
                boolean reskinVanillaForms,
                int vanillaGridColumns,
                int vanillaButtonHeight
        ) {
            this(packName, packDescription, outputFile, minEngineVersion, permissionHideMode,
                    pluginVersion, bindMode, reskinVanillaForms, vanillaGridColumns, vanillaButtonHeight,
                    0.94, 0.80, 0.90, true,
                    0.78, "§fĐổi kiểu UI §7(lưới/rương/dọc)",
                    "#121824", "#334461", "#0B1019", "#212B3D", "#36557E", "#1E3554", "#4E8DF5");
        }

        public static PackOptions fromConfig(PluginConfig cfg, String pluginVersion) {
            return fromConfig(cfg, pluginVersion, "§fĐổi kiểu UI §7(lưới/rương/dọc)");
        }

        public static PackOptions fromConfig(PluginConfig cfg, String pluginVersion, String modeFooterLabel) {
            String lbl = (modeFooterLabel == null || modeFooterLabel.isBlank())
                    ? "§fĐổi kiểu UI §7(lưới/rương/dọc)" : modeFooterLabel;
            return new PackOptions(
                    cfg.getPackName(),
                    cfg.getPackDescription(),
                    cfg.getPackOutputFile(),
                    cfg.getMinEngineVersion(),
                    cfg.getPermissionHideMode(),
                    pluginVersion == null ? "" : pluginVersion.trim(),
                    cfg.getPackBindMode(),
                    cfg.isReskinVanillaForms(),
                    cfg.getVanillaGridColumns(),
                    cfg.getVanillaButtonHeight(),
                    cfg.getDefaultFontScaleLabel(),
                    cfg.getDefaultFontScaleSubtext(),
                    cfg.getVanillaFontScale(),
                    cfg.isShowModeButton(),
                    cfg.getModeFooterScale(),
                    lbl,
                    cfg.getDefaultPanelBgColor(),
                    cfg.getDefaultPanelBorderColor(),
                    cfg.getDefaultSubBoxBgColor(),
                    cfg.getDefaultButtonBgColor(),
                    cfg.getDefaultButtonHoverColor(),
                    cfg.getDefaultButtonPressedColor(),
                    cfg.getDefaultButtonBorderColor()
            );
        }

        public boolean isStaticBind() {
            return !"dynamic".equalsIgnoreCase(bindMode);
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final File dataFolder;
    private final PackOptions options;

    public BedrockPackGenerator(File dataFolder, PluginConfig config) {
        this(dataFolder, PackOptions.fromConfig(config, ""));
    }

    public BedrockPackGenerator(File dataFolder, PluginConfig config, String pluginVersion) {
        this(dataFolder, PackOptions.fromConfig(config, pluginVersion));
    }

    public BedrockPackGenerator(File dataFolder, PackOptions options) {
        this.dataFolder = dataFolder;
        this.options = options;
    }

    public BuildResult generate(Collection<MenuDefinition> menus, boolean bumpVersion) throws IOException {
        File packsDir = new File(dataFolder, "packs");
        if (!packsDir.exists() && !packsDir.mkdirs()) {
            throw new IOException("Could not create packs directory: " + packsDir);
        }

        // Load or create persistent pack UUIDs & version
        Properties meta = loadMeta();
        String headerUuid = meta.getProperty("header-uuid");
        String moduleUuid = meta.getProperty("module-uuid");
        if (isInvalidUuid(headerUuid)) headerUuid = UUID.randomUUID().toString();
        if (isInvalidUuid(moduleUuid) || moduleUuid.equals(headerUuid)) moduleUuid = UUID.randomUUID().toString();

        String lastPluginVer = meta.getProperty("last-plugin-version", "");
        boolean pluginUpgraded = !options.pluginVersion().isEmpty() && !options.pluginVersion().equals(lastPluginVer);

        int patch = parseInt(meta.getProperty("patch-version"), 0);
        if (bumpVersion || pluginUpgraded || patch <= 0) {
            patch++;
        }
        // Guarantee v1.0.7+ when upgrading from older v1.0.1–v1.0.6 cached packs
        if (pluginUpgraded && patch < 7) {
            patch = 7;
        }
        int[] ver = new int[]{1, 0, patch};
        meta.setProperty("header-uuid", headerUuid);
        meta.setProperty("module-uuid", moduleUuid);
        meta.setProperty("patch-version", String.valueOf(patch));
        if (!options.pluginVersion().isEmpty()) {
            meta.setProperty("last-plugin-version", options.pluginVersion());
        }
        saveMeta(meta);

        // Filter Bedrock-enabled menus
        List<MenuDefinition> bedrockMenus = new ArrayList<>();
        for (MenuDefinition m : menus) {
            if (m.supportsBedrock()) bedrockMenus.add(m);
        }

        int totalVariants = 0;
        JsonObject serverForm = buildServerFormJson(bedrockMenus);
        JsonArray longFormControls = serverForm.getAsJsonObject("long_form").getAsJsonArray("controls");
        // Subtract 1 for vanilla fallback control
        totalVariants = Math.max(0, longFormControls.size() - 1);

        JsonObject manifest = buildManifest(headerUuid, moduleUuid, ver);

        File outFile = new File(packsDir, options.outputFile());
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outFile))) {
            writeUtf8Entry(zos, "manifest.json", GSON.toJson(manifest));
            writeUtf8Entry(zos, "ui/server_form.json", GSON.toJson(serverForm));
            writeBytesEntry(zos, "pack_icon.png", createPackIconPng());
            writeBytesEntry(zos, "textures/ui/tsui_fill.png", createRoundedFillPng());
            writeUtf8Entry(zos, "textures/ui/tsui_fill.json", nineSliceSidecar(3, 16));
            writeBytesEntry(zos, "textures/ui/tsui_border.png", createRoundedBorderPng());
            writeUtf8Entry(zos, "textures/ui/tsui_border.json", nineSliceSidecar(3, 16));
            writeBytesEntry(zos, "textures/ui/tsui_close.png", createCloseIconPng());
        }

        String verStr = ver[0] + "." + ver[1] + "." + ver[2];
        return new BuildResult(outFile, verStr, bedrockMenus.size(), totalVariants);
    }

    private JsonObject buildManifest(String headerUuid, String moduleUuid, int[] version) {
        JsonObject root = new JsonObject();
        root.addProperty("format_version", 2);

        JsonObject header = new JsonObject();
        header.addProperty("name", options.packName());
        header.addProperty("description", options.packDescription());
        header.addProperty("uuid", headerUuid);
        header.add("version", intArray(version));
        header.add("min_engine_version", intArray(options.minEngineVersion()));
        root.add("header", header);

        JsonArray modules = new JsonArray();
        JsonObject mod = new JsonObject();
        mod.addProperty("description", "TouchSmpBedrockUI JSON UI layouts");
        mod.addProperty("type", "resources");
        mod.addProperty("uuid", moduleUuid);
        mod.add("version", intArray(version));
        modules.add(mod);
        root.add("modules", modules);

        JsonObject metadata = new JsonObject();
        JsonArray authors = new JsonArray();
        authors.add("TouchSMP");
        metadata.add("authors", authors);
        root.add("metadata", metadata);

        return root;
    }

    private JsonObject buildServerFormJson(List<MenuDefinition> menus) {
        JsonObject root = new JsonObject();
        root.addProperty("namespace", "server_form");

        // Keep screen entry identical to Mojang official server_form.json
        JsonObject screen = new JsonObject();
        screen.addProperty("$screen_content", "server_form.main_screen_content");
        JsonArray mappings = new JsonArray();
        mappings.add(buttonMapping("button.menu_cancel", "button.menu_exit", "global"));
        screen.add("button_mappings", mappings);
        root.add("third_party_server_screen@common.base_screen", screen);

        JsonObject mainContent = new JsonObject();
        mainContent.addProperty("type", "panel");
        mainContent.add("size", arr(0, 0));
        JsonArray mainControls = new JsonArray();
        JsonObject factoryWrap = new JsonObject();
        JsonObject factory = new JsonObject();
        factory.addProperty("type", "factory");
        JsonObject controlIds = new JsonObject();
        controlIds.addProperty("long_form", "@server_form.long_form");
        controlIds.addProperty("custom_form", "@server_form.custom_form");
        factory.add("control_ids", controlIds);
        factoryWrap.add("server_form_factory", factory);
        mainControls.add(factoryWrap);
        mainContent.add("controls", mainControls);
        root.add("main_screen_content", mainContent);

        // Dispatcher long_form: vanilla fallback + one conditional control per menu variant
        JsonObject longForm = new JsonObject();
        longForm.addProperty("type", "panel");
        longForm.add("size", strArr("100%", "100%"));
        JsonArray lfControls = new JsonArray();

        // 1. Default SimpleForm (shown when NO TouchSmpBedrockUI flag matches)
        JsonObject defaultWrap = new JsonObject();
        JsonObject defaultCtrl = new JsonObject();
        defaultCtrl.add("bindings", singleBinding(
                "#title_text",
                "((#title_text - '" + MenuDefinition.GLOBAL_PREFIX + "') = #title_text)",
                "#visible"
        ));
        defaultWrap.add("tsui_default_long_form@server_form.tsui_vanilla_long_form", defaultCtrl);
        lfControls.add(defaultWrap);

        // 1b. Classic single-column SimpleForm (shown when player chose /tsui mode classic)
        JsonObject classicWrap = new JsonObject();
        JsonObject classicCtrl = new JsonObject();
        classicCtrl.add("bindings", singleBinding(
                "#title_text",
                "(not ((#title_text - '" + MenuDefinition.CLASSIC_FLAG + "') = #title_text))",
                "#visible"
        ));
        classicWrap.add("tsui_classic_long_form_view@server_form.tsui_classic_long_form", classicCtrl);
        lfControls.add(classicWrap);

        // 2. Custom layout panels per menu & permission-visibility variant
        for (MenuDefinition menu : menus) {
            Map<String, List<String>> variants = menu.computePermissionVariants();
            for (Map.Entry<String, List<String>> entry : variants.entrySet()) {
                String variantKey = entry.getKey();
                List<String> visibleIds = entry.getValue();
                String controlName = "tsui_menu_" + sanitizeId(menu.id()) + "_" + variantKey;
                String flag = menu.getVariantFlag(variantKey);

                JsonObject variantPanel = buildMenuPanel(menu, visibleIds, flag);
                root.add(controlName, variantPanel);

                JsonObject wrap = new JsonObject();
                wrap.add(controlName + "@server_form." + controlName, new JsonObject());
                lfControls.add(wrap);
            }
        }

        longForm.add("controls", lfControls);
        root.add("long_form", longForm);

        // Add reusable vanilla/reskinned SimpleForm, classic single-column form & CustomForm definitions
        addVanillaLongFormControls(root);
        addClassicLongFormControls(root);
        addVanillaCustomFormControls(root);

        // Add reusable close button control
        root.add("tsui_close_button@common.button", buildCloseButton());

        return root;
    }

    private JsonObject buildMenuPanel(MenuDefinition menu, List<String> visibleIds, String flag) {
        int extraFooterH = options.showModeButton() ? 18 : 0;
        int totalH = menu.panelHeight() + extraFooterH;
        JsonObject panel = new JsonObject();
        panel.addProperty("type", "panel");
        panel.add("size", arr(menu.panelWidth(), totalH));
        panel.addProperty("anchor_from", "center");
        panel.addProperty("anchor_to", "center");
        panel.addProperty("layer", 5);
        panel.add("bindings", singleBinding(
                "#title_text",
                "(not ((#title_text - '" + flag + "') = #title_text))",
                "#visible"
        ));

        JsonArray controls = new JsonArray();

        // Rounded translucent background fill
        JsonObject bg = new JsonObject();
        bg.addProperty("type", "image");
        bg.addProperty("texture", "textures/ui/tsui_fill");
        bg.add("nineslice_size", singleInt(3));
        bg.add("size", strArr("100%", "100%"));
        bg.add("color", hexToRgbArray(menu.panelBgColor()));
        bg.addProperty("alpha", round2(menu.panelOpacity()));
        bg.addProperty("layer", 1);
        controls.add(named("bg", bg));

        // Crisp border overlay
        JsonObject border = new JsonObject();
        border.addProperty("type", "image");
        border.addProperty("texture", "textures/ui/tsui_border");
        border.add("nineslice_size", singleInt(3));
        border.add("size", strArr("100%", "100%"));
        border.add("color", hexToRgbArray(menu.panelBorderColor()));
        border.addProperty("alpha", 0.92);
        border.addProperty("layer", 2);
        controls.add(named("border", border));

        // Inner vertical stack: header + subtitle + scrolling rows
        JsonObject inner = new JsonObject();
        inner.addProperty("type", "stack_panel");
        inner.addProperty("orientation", "vertical");
        inner.addProperty("layer", 3);
        int pad = Math.max(2, menu.panelPadding());
        inner.add("size", strArr("100% - " + (pad * 2) + "px", "100% - " + (pad * 2) + "px"));
        inner.addProperty("anchor_from", "center");
        inner.addProperty("anchor_to", "center");

        JsonArray innerControls = new JsonArray();

        // Header bar (title + close X button)
        JsonObject header = new JsonObject();
        header.addProperty("type", "panel");
        header.add("size", mixedArr("100%", 18));
        JsonArray headerControls = new JsonArray();

        JsonObject titleLabel = new JsonObject();
        titleLabel.addProperty("type", "label");
        titleLabel.addProperty("text", "#title_text");
        titleLabel.addProperty("anchor_from", "left_middle");
        titleLabel.addProperty("anchor_to", "left_middle");
        titleLabel.add("offset", arr(2, 0));
        titleLabel.add("size", mixedArr("100% - 22px", "default"));
        titleLabel.addProperty("shadow", true);
        titleLabel.addProperty("layer", 4);
        JsonArray titleBind = new JsonArray();
        JsonObject tb = new JsonObject();
        tb.addProperty("binding_name", "#title_text");
        titleBind.add(tb);
        titleLabel.add("bindings", titleBind);
        headerControls.add(named("title_label", titleLabel));

        JsonObject closeWrap = new JsonObject();
        JsonObject closeRef = new JsonObject();
        closeRef.addProperty("anchor_from", "right_middle");
        closeRef.addProperty("anchor_to", "right_middle");
        closeRef.add("size", arr(14, 14));
        closeRef.addProperty("layer", 6);
        closeWrap.add("close_btn@server_form.tsui_close_button", closeRef);
        headerControls.add(closeWrap);

        header.add("controls", headerControls);
        innerControls.add(named("header", header));

        // Subtle divider gap
        innerControls.add(named("header_gap", spacerPanel("100%", 3)));

        // Subtitle (#form_text) — hidden automatically when empty
        if (menu.subtitle() != null && !menu.subtitle().isEmpty()) {
            JsonObject subPanel = new JsonObject();
            subPanel.addProperty("type", "panel");
            subPanel.add("size", mixedArr("100%", "100%c"));
            JsonArray sc = new JsonArray();
            JsonObject subLbl = new JsonObject();
            subLbl.addProperty("type", "label");
            subLbl.addProperty("text", "#form_text");
            subLbl.add("size", mixedArr("100% - 4px", "default"));
            subLbl.add("offset", arr(2, 0));
            subLbl.add("color", arrF(0.88, 0.91, 0.95));
            subLbl.addProperty("shadow", false);
            subLbl.addProperty("font_scale_factor", 0.85);
            JsonArray sb = new JsonArray();
            JsonObject sbo = new JsonObject();
            sbo.addProperty("binding_name", "#form_text");
            sb.add(sbo);
            subLbl.add("bindings", sb);
            sc.add(named("subtitle_label", subLbl));
            subPanel.add("controls", sc);
            innerControls.add(named("subtitle_panel", subPanel));
            innerControls.add(named("sub_gap", spacerPanel("100%", 4)));
        }

        // Vertical stack of rows (each row_stack owns its own direct form_buttons collection scope)
        JsonObject rowsStack = new JsonObject();
        rowsStack.addProperty("type", "stack_panel");
        rowsStack.addProperty("orientation", "vertical");
        rowsStack.add("size", mixedArr("100%", "100%c"));

        JsonArray rowControls = new JsonArray();
        Map<String, Integer> btnIndexMap = new HashMap<>();
        for (int i = 0; i < visibleIds.size(); i++) {
            btnIndexMap.put(visibleIds.get(i), i);
        }

        boolean hideEmpty = !"slot".equals(options.permissionHideMode());
        int innerWidthPx = Math.max(120, menu.panelWidth() - (pad * 2));
        int rowIdx = 0;

        for (MenuRow row : menu.rows()) {
            // Collect active cells for this variant
            List<MenuCell> activeCells = new ArrayList<>();
            for (MenuCell cell : row.cells()) {
                if (cell.spacer()) {
                    activeCells.add(cell);
                    continue;
                }
                if (hideEmpty && !btnIndexMap.containsKey(cell.buttonId())) {
                    continue;
                }
                activeCells.add(cell);
            }
            if (activeCells.isEmpty()) continue;

            if (rowIdx > 0 && menu.rowGap() > 0) {
                rowControls.add(named("rgap_" + rowIdx, spacerPanel("100%", menu.rowGap())));
            }

            JsonObject rowWrapper = buildRow(menu, row, activeCells, btnIndexMap, innerWidthPx, rowIdx);
            rowControls.add(named("row_" + rowIdx, rowWrapper));
            rowIdx++;
        }

        rowsStack.add("controls", rowControls);

        // Place rows inside scrollable area so small mobile screens never clip buttons
        JsonObject scrollWrap = new JsonObject();
        scrollWrap.addProperty("type", "panel");
        scrollWrap.add("size", strArr("100%", "fill"));
        JsonArray swc = new JsonArray();
        swc.add(named("rows_content", rowsStack));
        scrollWrap.add("controls", swc);

        innerControls.add(named("body_area", scrollWrap));

        if (options.showModeButton()) {
            int modeIdx = visibleIds.size();
            innerControls.add(named("footer_gap", spacerPanel("100%", 2)));
            innerControls.add(named("mode_footer_row", buildModeFooterRow(innerWidthPx, modeIdx)));
        }

        inner.add("controls", innerControls);
        controls.add(named("inner_stack", inner));

        panel.add("controls", controls);
        return panel;
    }

    private JsonObject buildModeFooterRow(int innerWidthPx, int modeBtnIndex) {
        JsonObject row = new JsonObject();
        row.addProperty("type", "panel");
        row.add("size", arr(innerWidthPx, 16));
        row.addProperty("collection_name", "form_buttons");
        JsonArray rcb = new JsonArray();
        JsonObject lenBind = new JsonObject();
        lenBind.addProperty("binding_name", "#form_button_contents");
        lenBind.addProperty("binding_name_override", "#collection_length");
        rcb.add(lenBind);
        row.add("bindings", rcb);

        int btnW = Math.min(132, Math.max(92, innerWidthPx / 2));
        int btnH = 15;
        JsonObject holder = new JsonObject();
        holder.addProperty("type", "panel");
        holder.add("size", arr(btnW, btnH));
        holder.addProperty("anchor_from", "right_middle");
        holder.addProperty("anchor_to", "right_middle");
        holder.addProperty("collection_index", modeBtnIndex);

        JsonObject btn = new JsonObject();
        btn.addProperty("type", "button");
        btn.addProperty("$pressed_button_name", "button.form_button_click");
        btn.add("size", arr(btnW, btnH));
        btn.addProperty("layer", 5);
        btn.addProperty("collection_index", modeBtnIndex);
        btn.addProperty("focus_enabled", true);
        btn.addProperty("focus_magnet_enabled", true);
        btn.addProperty("focus_wrap_enabled", true);
        btn.addProperty("sound_name", "random.click");
        btn.addProperty("sound_volume", 1.0);
        btn.addProperty("sound_pitch", 1.0);
        btn.addProperty("default_control", "default");
        btn.addProperty("hover_control", "hover");
        btn.addProperty("pressed_control", "pressed");

        JsonArray maps = new JsonArray();
        maps.add(buttonMapping("button.menu_select", "button.form_button_click", "pressed"));
        maps.add(buttonMapping("button.menu_ok", "button.form_button_click", "focused"));
        btn.add("button_mappings", maps);

        JsonArray bb = new JsonArray();
        JsonObject cd = new JsonObject();
        cd.addProperty("binding_type", "collection_details");
        cd.addProperty("binding_collection_name", "form_buttons");
        bb.add(cd);
        btn.add("bindings", bb);

        JsonArray bc = new JsonArray();
        bc.add(named("default", buildModeFooterState(btnW, btnH, "#202633", "#435375", 0)));
        bc.add(named("hover", buildModeFooterState(btnW, btnH, "#30496B", "#78A7DC", 0)));
        bc.add(named("pressed", buildModeFooterState(btnW, btnH, "#1A2B42", "#5B88BD", 1)));
        btn.add("controls", bc);

        JsonArray hc = new JsonArray();
        hc.add(named("btn@common.button", btn));
        holder.add("controls", hc);

        JsonArray rc = new JsonArray();
        rc.add(named("mode_holder", holder));
        row.add("controls", rc);
        return row;
    }

    private JsonObject buildModeFooterState(int btnW, int btnH, String fillHex, String borderHex, int pressOffsetY) {
        JsonObject state = new JsonObject();
        state.addProperty("type", "panel");
        state.add("size", arr(btnW, btnH));
        JsonArray c = new JsonArray();

        JsonObject fill = new JsonObject();
        fill.addProperty("type", "image");
        fill.addProperty("texture", "textures/ui/tsui_fill");
        fill.add("nineslice_size", singleInt(3));
        fill.add("size", arr(btnW, btnH));
        fill.add("color", hexToRgbArray(fillHex));
        fill.addProperty("alpha", 0.94);
        fill.addProperty("layer", 1);
        c.add(named("fill", fill));

        JsonObject border = new JsonObject();
        border.addProperty("type", "image");
        border.addProperty("texture", "textures/ui/tsui_border");
        border.add("nineslice_size", singleInt(3));
        border.add("size", arr(btnW, btnH));
        border.add("color", hexToRgbArray(borderHex));
        border.addProperty("alpha", 0.92);
        border.addProperty("layer", 2);
        c.add(named("border", border));

        JsonObject content = new JsonObject();
        content.addProperty("type", "panel");
        content.add("size", arr(btnW, btnH));
        content.addProperty("layer", 6);
        if (pressOffsetY != 0) content.add("offset", arr(0, pressOffsetY));

        JsonArray cc = new JsonArray();
        JsonObject icon = new JsonObject();
        icon.addProperty("type", "image");
        icon.addProperty("texture", "textures/items/comparator");
        icon.add("size", arr(10, 10));
        icon.addProperty("anchor_from", "left_middle");
        icon.addProperty("anchor_to", "left_middle");
        icon.add("offset", arr(5, 0));
        icon.addProperty("layer", 10);
        cc.add(named("icon", icon));

        JsonObject lbl = new JsonObject();
        lbl.addProperty("type", "label");
        lbl.addProperty("text", options.modeFooterLabel());
        lbl.add("color", arrF(0.92, 0.95, 1.0));
        lbl.addProperty("shadow", false);
        lbl.addProperty("anchor_from", "left_middle");
        lbl.addProperty("anchor_to", "left_middle");
        lbl.add("offset", arr(18, 0));
        lbl.add("size", arr(btnW - 22, 12));
        lbl.addProperty("font_scale_factor", round2(options.modeFooterScale()));
        lbl.addProperty("layer", 10);
        cc.add(named("label", lbl));

        content.add("controls", cc);
        c.add(named("content", content));
        state.add("controls", c);
        return state;
    }

    private JsonObject buildRow(
            MenuDefinition menu,
            MenuRow row,
            List<MenuCell> cells,
            Map<String, Integer> btnIndexMap,
            int panelInnerWidthPx,
            int rowIdx
    ) {
        int maxH = row.height();
        for (MenuCell c : cells) {
            if (c.height() > maxH) maxH = c.height();
        }

        // Row wrapper handles offset_y and alignment cleanly
        JsonObject wrapper = new JsonObject();
        wrapper.addProperty("type", "panel");
        wrapper.add("size", mixedArr("100%", maxH));

        JsonObject hStack = new JsonObject();
        hStack.addProperty("type", "stack_panel");
        hStack.addProperty("orientation", "horizontal");

        int rowPad = Math.max(0, row.padding());
        int totalGapPx = Math.max(0, (cells.size() - 1) * Math.max(0, row.gap()));
        int availablePx = Math.max(60, panelInnerWidthPx - (rowPad * 2) - totalGapPx);

        // Separate fixed-width vs weighted cells
        int fixedUsedPx = 0;
        double totalWeight = 0.0;
        for (MenuCell c : cells) {
            if (!c.widthSpec().isEmpty() && !c.widthSpec().endsWith("%")) {
                fixedUsedPx += parseInt(c.widthSpec().replace("px", "").trim(), 48);
            } else if (!c.widthSpec().isEmpty() && c.widthSpec().endsWith("%")) {
                double pct = parseDouble(c.widthSpec().replace("%", "").trim(), 0.0);
                fixedUsedPx += (int) Math.round(availablePx * (pct / 100.0));
            } else {
                totalWeight += c.weight();
            }
        }
        int remainingPx = Math.max(20, availablePx - fixedUsedPx);

        String anchor = switch (row.align()) {
            case "left" -> "left_middle";
            case "right" -> "right_middle";
            default -> "center";
        };
        hStack.addProperty("anchor_from", anchor);
        hStack.addProperty("anchor_to", anchor);
        hStack.add("offset", arr(row.offsetX(), row.offsetY()));
        hStack.add("size", mixedArr("100%c", maxH));
        // Direct parent of cell_r_c (collection_index: N) owns form_buttons scope + length binding
        hStack.addProperty("collection_name", "form_buttons");
        JsonArray rsb = new JsonArray();
        JsonObject lenBind = new JsonObject();
        lenBind.addProperty("binding_name", "#form_button_contents");
        lenBind.addProperty("binding_name_override", "#collection_length");
        rsb.add(lenBind);
        hStack.add("bindings", rsb);

        JsonArray hControls = new JsonArray();
        for (int i = 0; i < cells.size(); i++) {
            MenuCell cell = cells.get(i);
            if (i > 0 && row.gap() > 0) {
                hControls.add(named("cgap_" + rowIdx + "_" + i, spacerPanel(row.gap(), maxH)));
            }

            int cellWidthPx;
            if (!cell.widthSpec().isEmpty() && !cell.widthSpec().endsWith("%")) {
                cellWidthPx = Math.max(12, parseInt(cell.widthSpec().replace("px", "").trim(), 48));
            } else if (!cell.widthSpec().isEmpty() && cell.widthSpec().endsWith("%")) {
                double pct = parseDouble(cell.widthSpec().replace("%", "").trim(), 25.0);
                cellWidthPx = Math.max(12, (int) Math.round(availablePx * (pct / 100.0)));
            } else {
                double share = totalWeight > 0 ? (cell.weight() / totalWeight) : (1.0 / cells.size());
                cellWidthPx = Math.max(18, (int) Math.round(remainingPx * share));
            }

            if (cell.spacer()) {
                hControls.add(named("spacer_" + rowIdx + "_" + i, spacerPanel(cellWidthPx, cell.height())));
                continue;
            }

            Integer colIdx = btnIndexMap.get(cell.buttonId());
            if (colIdx == null) {
                hControls.add(named("empty_" + rowIdx + "_" + i, spacerPanel(cellWidthPx, cell.height())));
                continue;
            }

            MenuButton btn = menu.buttons().get(cell.buttonId());
            JsonObject slotCtrl = buildButtonCell(menu, cell, btn, colIdx, cellWidthPx);
            hControls.add(named("cell_" + rowIdx + "_" + i, slotCtrl));
        }

        hStack.add("controls", hControls);
        JsonArray wc = new JsonArray();
        wc.add(named("row_stack", hStack));
        wrapper.add("controls", wc);
        return wrapper;
    }

    private JsonObject buildButtonCell(MenuDefinition menu, MenuCell cell, MenuButton menuBtn, int collectionIndex, int widthPx) {
        boolean staticBind = options.isStaticBind();

        // Outer wrapper is a DIRECT child of row_stack (collection_name: "form_buttons")
        JsonObject holder = new JsonObject();
        holder.addProperty("type", "panel");
        holder.add("size", arr(widthPx, cell.height()));
        holder.addProperty("anchor_from", "center");
        holder.addProperty("anchor_to", "center");
        holder.addProperty("collection_index", collectionIndex);

        // Inherit @common.button (same base as Mojang server_form buttons & close button)
        JsonObject btn = new JsonObject();
        btn.addProperty("type", "button");
        btn.addProperty("$pressed_button_name", "button.form_button_click");
        btn.add("size", arr(widthPx, cell.height()));
        btn.add("offset", arr(cell.offsetX(), cell.offsetY()));
        btn.addProperty("layer", 4);
        btn.addProperty("collection_index", collectionIndex);
        btn.addProperty("focus_enabled", true);
        btn.addProperty("focus_magnet_enabled", true);
        btn.addProperty("focus_wrap_enabled", true);
        btn.addProperty("sound_name", "random.click");
        btn.addProperty("sound_volume", 1.0);
        btn.addProperty("sound_pitch", 1.0);
        if (collectionIndex == 0) {
            btn.addProperty("default_focus_precedence", 1);
        }

        btn.addProperty("default_control", "default");
        btn.addProperty("hover_control", "hover");
        btn.addProperty("pressed_control", "pressed");

        // Button mappings: touch/mouse + controller D-pad/A -> button.form_button_click
        JsonArray maps = new JsonArray();
        maps.add(buttonMapping("button.menu_select", "button.form_button_click", "pressed"));
        maps.add(buttonMapping("button.menu_ok", "button.form_button_click", "focused"));
        btn.add("button_mappings", maps);

        // Always keep collection_details so button.form_button_click sends exact #collection_index to Floodgate/Geyser
        JsonArray bindings = new JsonArray();
        JsonObject colDetails = new JsonObject();
        colDetails.addProperty("binding_type", "collection_details");
        colDetails.addProperty("binding_collection_name", "form_buttons");
        bindings.add(colDetails);

        // Only attach dynamic #visible filtering in dynamic/slot mode (compact static variants already exclude hidden buttons!)
        if (!staticBind || "slot".equals(options.permissionHideMode())) {
            JsonObject txtBind = new JsonObject();
            txtBind.addProperty("binding_name", "#form_button_text");
            txtBind.addProperty("binding_type", "collection");
            txtBind.addProperty("binding_collection_name", "form_buttons");
            bindings.add(txtBind);

            JsonObject visBind = new JsonObject();
            visBind.addProperty("binding_type", "view");
            visBind.addProperty("source_property_name", "(not (#form_button_text = ''))");
            visBind.addProperty("target_property_name", "#visible");
            bindings.add(visBind);
        }
        btn.add("bindings", bindings);

        // Embed flat panel content INSIDE each button state (default, hover, pressed) with strict layer order:
        // fill (1) < border (2) < content panel (6) < icon & label/subtext (10)
        JsonArray btnControls = new JsonArray();
        btnControls.add(named("default", buildButtonStateVisual(menu, cell, menuBtn, widthPx, cell.bgColor(), cell.borderColor(), cell.opacity(), collectionIndex, 0)));
        btnControls.add(named("hover", buildButtonStateVisual(menu, cell, menuBtn, widthPx, cell.hoverColor(), cell.borderColor(), 1.0, collectionIndex, 0)));
        btnControls.add(named("pressed", buildButtonStateVisual(menu, cell, menuBtn, widthPx, cell.pressedColor(), cell.borderColor(), 1.0, collectionIndex, 1)));
        btn.add("controls", btnControls);

        JsonArray hc = new JsonArray();
        hc.add(named("btn@common.button", btn));
        holder.add("controls", hc);
        return holder;
    }

    private JsonObject buildButtonStateVisual(
            MenuDefinition menu,
            MenuCell cell,
            MenuButton menuBtn,
            int widthPx,
            String fillHex,
            String borderHex,
            double opacity,
            int collectionIndex,
            int pressOffsetY
    ) {
        JsonObject state = new JsonObject();
        state.addProperty("type", "panel");
        state.add("size", strArr("100%", "100%"));
        state.addProperty("collection_index", collectionIndex);
        JsonArray c = new JsonArray();

        JsonObject fill = new JsonObject();
        fill.addProperty("type", "image");
        fill.addProperty("texture", "textures/ui/tsui_fill");
        fill.add("nineslice_size", singleInt(3));
        fill.add("size", strArr("100%", "100%"));
        fill.add("color", hexToRgbArray(fillHex));
        fill.addProperty("alpha", round2(opacity));
        fill.addProperty("layer", 1);
        c.add(named("fill", fill));

        JsonObject border = new JsonObject();
        border.addProperty("type", "image");
        border.addProperty("texture", "textures/ui/tsui_border");
        border.add("nineslice_size", singleInt(3));
        border.add("size", strArr("100%", "100%"));
        border.add("color", hexToRgbArray(borderHex));
        border.addProperty("alpha", 0.95);
        border.addProperty("layer", 2);
        c.add(named("border", border));

        c.add(named("content", buildButtonContent(menu, cell, menuBtn, widthPx, collectionIndex, pressOffsetY)));

        state.add("controls", c);
        return state;
    }

    /**
     * Builds button content using a flat "type": "panel" with explicit integer pixel sizes & offsets.
     * In static mode, renders separate `label` (larger, default 0.94) and `subtext` (default 0.80)
     * controls so both scale cleanly on phones without shrinking too small.
     */
    private JsonObject buildButtonContent(
            MenuDefinition menu,
            MenuCell cell,
            MenuButton menuBtn,
            int widthPx,
            int collectionIndex,
            int pressOffsetY
    ) {
        boolean staticBind = options.isStaticBind();
        boolean vertical = "vertical".equals(cell.style());
        boolean hasIcon = menuBtn != null && menuBtn.icon() != null && !menuBtn.icon().trim().isEmpty();
        boolean hasSub = menuBtn != null && menuBtn.subtext() != null && !menuBtn.subtext().trim().isEmpty();
        int heightPx = cell.height();
        int iconSz = Math.max(12, Math.min(36, cell.iconSize()));

        double baseLabelScale = menu.fontScaleLabel() > 0 ? menu.fontScaleLabel() : options.fontScaleLabel();
        double baseSubScale = menu.fontScaleSubtext() > 0 ? menu.fontScaleSubtext() : options.fontScaleSubtext();

        double labelScale = round2(PluginConfig.clampDouble(
                vertical
                        ? (widthPx >= 72 ? baseLabelScale - 0.04 : baseLabelScale - 0.10)
                        : (widthPx >= 110 ? baseLabelScale : (widthPx >= 84 ? baseLabelScale - 0.08 : baseLabelScale - 0.14)),
                0.68, 1.35));
        double subScale = round2(PluginConfig.clampDouble(
                vertical
                        ? (widthPx >= 72 ? baseSubScale - 0.02 : baseSubScale - 0.06)
                        : (widthPx >= 110 ? baseSubScale : (widthPx >= 84 ? baseSubScale - 0.04 : baseSubScale - 0.08)),
                0.62, 1.20));

        JsonObject panel = new JsonObject();
        panel.addProperty("type", "panel");
        panel.add("size", arr(widthPx, heightPx));
        panel.addProperty("anchor_from", "center");
        panel.addProperty("anchor_to", "center");
        if (pressOffsetY != 0) {
            panel.add("offset", arr(0, pressOffsetY));
        }
        panel.addProperty("collection_index", collectionIndex);
        panel.addProperty("layer", 6);

        JsonArray c = new JsonArray();

        if (hasIcon) {
            JsonObject img = new JsonObject();
            img.addProperty("type", "image");
            img.add("size", arr(iconSz, iconSz));
            img.addProperty("layer", 10);
            img.addProperty("collection_index", collectionIndex);

            if (vertical) {
                int topPad = Math.max(3, (heightPx - iconSz - (hasSub ? 22 : 12)) / 2);
                img.addProperty("anchor_from", "top_middle");
                img.addProperty("anchor_to", "top_middle");
                img.add("offset", arr(0, topPad));
            } else {
                int leftPad = widthPx >= 100 ? 6 : 4;
                img.addProperty("anchor_from", "left_middle");
                img.addProperty("anchor_to", "left_middle");
                img.add("offset", arr(leftPad, 0));
            }

            if (staticBind) {
                img.addProperty("texture", normalizeBedrockTexturePath(menuBtn.icon()));
            } else {
                JsonArray ib = new JsonArray();
                JsonObject bTex = new JsonObject();
                bTex.addProperty("binding_name", "#form_button_texture");
                bTex.addProperty("binding_name_override", "#texture");
                bTex.addProperty("binding_type", "collection");
                bTex.addProperty("binding_collection_name", "form_buttons");
                ib.add(bTex);
                JsonObject bFs = new JsonObject();
                bFs.addProperty("binding_name", "#form_button_texture_file_system");
                bFs.addProperty("binding_name_override", "#texture_file_system");
                bFs.addProperty("binding_type", "collection");
                bFs.addProperty("binding_collection_name", "form_buttons");
                ib.add(bFs);
                img.add("bindings", ib);
            }
            c.add(named("icon", img));
        }

        if (staticBind && menuBtn != null) {
            String mainText = translateLegacyColors(menuBtn.label());
            String subText = hasSub ? translateLegacyColors(menuBtn.subtext()) : "";

            if (vertical) {
                int lblW = Math.max(24, widthPx - 4);
                JsonObject label = new JsonObject();
                label.addProperty("type", "label");
                label.addProperty("text", mainText);
                label.add("color", arrF(1.0, 1.0, 1.0));
                label.addProperty("shadow", true);
                label.addProperty("anchor_from", "bottom_middle");
                label.addProperty("anchor_to", "bottom_middle");
                label.addProperty("text_alignment", "center");
                label.add("offset", arr(0, hasSub ? -13 : -6));
                label.add("size", arr(lblW, 12));
                label.addProperty("font_scale_factor", labelScale);
                label.addProperty("collection_index", collectionIndex);
                label.addProperty("layer", 10);
                c.add(named("label", label));

                if (hasSub) {
                    JsonObject sub = new JsonObject();
                    sub.addProperty("type", "label");
                    sub.addProperty("text", subText);
                    sub.add("color", arrF(0.92, 0.94, 0.98));
                    sub.addProperty("shadow", true);
                    sub.addProperty("anchor_from", "bottom_middle");
                    sub.addProperty("anchor_to", "bottom_middle");
                    sub.addProperty("text_alignment", "center");
                    sub.add("offset", arr(0, -3));
                    sub.add("size", arr(lblW, 10));
                    sub.addProperty("font_scale_factor", subScale);
                    sub.addProperty("collection_index", collectionIndex);
                    sub.addProperty("layer", 10);
                    c.add(named("subtext", sub));
                }
            } else {
                int leftPad = hasIcon ? ((widthPx >= 100 ? 6 : 4) + iconSz + 4) : 6;
                int lblW = Math.max(24, widthPx - leftPad - 3);

                JsonObject label = new JsonObject();
                label.addProperty("type", "label");
                label.addProperty("text", mainText);
                label.add("color", arrF(1.0, 1.0, 1.0));
                label.addProperty("shadow", true);
                label.addProperty("anchor_from", "left_middle");
                label.addProperty("anchor_to", "left_middle");
                label.addProperty("text_alignment", hasIcon ? "left" : "center");
                label.add("offset", arr(leftPad, hasSub ? -5 : 0));
                label.add("size", arr(lblW, hasSub ? Math.max(12, heightPx - 18) : Math.max(14, heightPx - 6)));
                label.addProperty("font_scale_factor", labelScale);
                label.addProperty("collection_index", collectionIndex);
                label.addProperty("layer", 10);
                c.add(named("label", label));

                if (hasSub) {
                    JsonObject sub = new JsonObject();
                    sub.addProperty("type", "label");
                    sub.addProperty("text", subText);
                    sub.add("color", arrF(0.92, 0.94, 0.98));
                    sub.addProperty("shadow", true);
                    sub.addProperty("anchor_from", "left_middle");
                    sub.addProperty("anchor_to", "left_middle");
                    sub.addProperty("text_alignment", hasIcon ? "left" : "center");
                    sub.add("offset", arr(leftPad, Math.min(11, Math.max(8, (heightPx / 2) - 10))));
                    sub.add("size", arr(lblW, 11));
                    sub.addProperty("font_scale_factor", subScale);
                    sub.addProperty("collection_index", collectionIndex);
                    sub.addProperty("layer", 10);
                    c.add(named("subtext", sub));
                }
            }
        } else {
            // Dynamic binding fallback
            JsonObject label = new JsonObject();
            label.addProperty("type", "label");
            label.addProperty("text", "#form_button_text");
            label.add("color", arrF(1.0, 1.0, 1.0));
            label.addProperty("shadow", true);
            label.addProperty("collection_index", collectionIndex);
            label.addProperty("layer", 10);
            if (vertical) {
                int lblW = Math.max(24, widthPx - 4);
                label.addProperty("anchor_from", "bottom_middle");
                label.addProperty("anchor_to", "bottom_middle");
                label.addProperty("text_alignment", "center");
                label.add("offset", arr(0, -4));
                label.add("size", arr(lblW, 22));
                label.addProperty("font_scale_factor", labelScale);
            } else {
                int leftPad = hasIcon ? ((widthPx >= 100 ? 6 : 4) + iconSz + 4) : 6;
                int lblW = Math.max(24, widthPx - leftPad - 3);
                int lblH = Math.max(14, heightPx - 6);
                label.addProperty("anchor_from", "left_middle");
                label.addProperty("anchor_to", "left_middle");
                label.addProperty("text_alignment", hasIcon ? "left" : "center");
                label.add("offset", arr(leftPad, 0));
                label.add("size", arr(lblW, lblH));
                label.addProperty("font_scale_factor", labelScale);
            }
            JsonArray lb = new JsonArray();
            JsonObject lbo = new JsonObject();
            lbo.addProperty("binding_name", "#form_button_text");
            lbo.addProperty("binding_type", "collection");
            lbo.addProperty("binding_collection_name", "form_buttons");
            lb.add(lbo);
            label.add("bindings", lb);
            c.add(named("label", label));
        }

        panel.add("controls", c);
        return panel;
    }

    private static String normalizeBedrockTexturePath(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replace('\\', '/');
        if (s.toLowerCase(Locale.ROOT).endsWith(".png")) {
            s = s.substring(0, s.length() - 4);
        }
        return s;
    }

    private static String translateLegacyColors(String raw) {
        if (raw == null) return "";
        String s = raw.replace("\\n", "\n");
        char[] chars = s.toCharArray();
        for (int i = 0; i < chars.length - 1; i++) {
            if (chars[i] == '&' && "0123456789AaBbCcDdEeFfKkLlMmNnOoRrGgHhIiJjPpQqSsTtUu".indexOf(chars[i + 1]) >= 0) {
                chars[i] = '§';
                chars[i + 1] = Character.toLowerCase(chars[i + 1]);
            }
        }
        return new String(chars);
    }

    private JsonObject buildCloseButton() {
        JsonObject btn = new JsonObject();
        btn.addProperty("type", "button");
        btn.addProperty("default_control", "default");
        btn.addProperty("hover_control", "hover");
        btn.addProperty("pressed_control", "pressed");
        btn.addProperty("focus_enabled", true);
        JsonArray maps = new JsonArray();
        maps.add(buttonMapping("button.menu_select", "button.menu_exit", "pressed"));
        maps.add(buttonMapping("button.menu_ok", "button.menu_exit", "focused"));
        btn.add("button_mappings", maps);

        JsonArray controls = new JsonArray();
        controls.add(named("default", closeVisual(0.75)));
        controls.add(named("hover", closeVisual(1.0)));
        controls.add(named("pressed", closeVisual(0.55)));
        btn.add("controls", controls);
        return btn;
    }

    private JsonObject closeVisual(double alpha) {
        JsonObject img = new JsonObject();
        img.addProperty("type", "image");
        img.addProperty("texture", "textures/ui/tsui_close");
        img.add("size", arr(12, 12));
        img.addProperty("anchor_from", "center");
        img.addProperty("anchor_to", "center");
        img.addProperty("alpha", alpha);
        return img;
    }

    private JsonObject buildDarkDialogFrame(int winW, int winH, String childControlRef) {
        int pad = 6;
        int innerW = winW - pad * 2;
        int innerH = winH - pad * 2;
        int headerH = 20;
        int gap1 = 2;
        int divH = 1;
        int gap2 = 4;
        int bodyH = innerH - headerH - gap1 - divH - gap2;

        JsonObject panel = new JsonObject();
        panel.addProperty("type", "panel");
        panel.add("size", arr(winW, winH));
        panel.addProperty("anchor_from", "center");
        panel.addProperty("anchor_to", "center");
        panel.addProperty("layer", 2);

        JsonArray controls = new JsonArray();

        JsonObject bg = new JsonObject();
        bg.addProperty("type", "image");
        bg.addProperty("texture", "textures/ui/tsui_fill");
        bg.add("nineslice_size", singleInt(3));
        bg.add("size", arr(winW, winH));
        bg.add("color", hexToRgbArray(options.panelBgColor()));
        bg.addProperty("alpha", 0.94);
        bg.addProperty("layer", 1);
        controls.add(named("bg", bg));

        JsonObject border = new JsonObject();
        border.addProperty("type", "image");
        border.addProperty("texture", "textures/ui/tsui_border");
        border.add("nineslice_size", singleInt(3));
        border.add("size", arr(winW, winH));
        border.add("color", hexToRgbArray(options.panelBorderColor()));
        border.addProperty("alpha", 0.95);
        border.addProperty("layer", 2);
        controls.add(named("border", border));

        JsonObject inner = new JsonObject();
        inner.addProperty("type", "stack_panel");
        inner.addProperty("orientation", "vertical");
        inner.addProperty("layer", 3);
        inner.add("size", arr(innerW, innerH));
        inner.addProperty("anchor_from", "center");
        inner.addProperty("anchor_to", "center");

        JsonArray innerControls = new JsonArray();

        // Header bar (#title_text + red close X button)
        JsonObject header = new JsonObject();
        header.addProperty("type", "panel");
        header.add("size", arr(innerW, headerH));
        JsonArray hc = new JsonArray();

        JsonObject titleLbl = new JsonObject();
        titleLbl.addProperty("type", "label");
        titleLbl.addProperty("text", "#title_text");
        titleLbl.add("color", arrF(1.0, 1.0, 1.0));
        titleLbl.addProperty("shadow", true);
        titleLbl.addProperty("font_scale_factor", 1.0);
        titleLbl.addProperty("anchor_from", "left_middle");
        titleLbl.addProperty("anchor_to", "left_middle");
        titleLbl.add("offset", arr(2, 0));
        titleLbl.add("size", arr(innerW - 24, 18));
        titleLbl.addProperty("layer", 4);
        titleLbl.add("bindings", singlePlainBinding("#title_text"));
        hc.add(named("title_label", titleLbl));

        JsonObject closeWrap = new JsonObject();
        JsonObject closeRef = new JsonObject();
        closeRef.addProperty("anchor_from", "right_middle");
        closeRef.addProperty("anchor_to", "right_middle");
        closeRef.add("offset", arr(-2, 0));
        closeRef.add("size", arr(14, 14));
        closeRef.addProperty("layer", 6);
        closeWrap.add("close_btn@server_form.tsui_close_button", closeRef);
        hc.add(closeWrap);

        header.add("controls", hc);
        innerControls.add(named("header", header));
        innerControls.add(named("header_gap_1", spacerPanel(innerW, gap1)));

        JsonObject div = new JsonObject();
        div.addProperty("type", "image");
        div.addProperty("texture", "textures/ui/tsui_fill");
        div.add("size", arr(innerW, divH));
        div.add("color", hexToRgbArray(options.panelBorderColor()));
        div.addProperty("alpha", 0.65);
        div.addProperty("layer", 3);
        innerControls.add(named("header_divider", div));
        innerControls.add(named("header_gap_2", spacerPanel(innerW, gap2)));

        JsonObject body = new JsonObject();
        body.addProperty("type", "panel");
        body.add("size", arr(innerW, bodyH));
        body.addProperty("layer", 3);
        JsonArray bc = new JsonArray();
        JsonObject childWrap = new JsonObject();
        JsonObject childProps = new JsonObject();
        childProps.add("size", arr(innerW, bodyH));
        childWrap.add("content@" + childControlRef, childProps);
        bc.add(childWrap);
        body.add("controls", bc);
        innerControls.add(named("body", body));

        inner.add("controls", innerControls);
        controls.add(named("inner", inner));

        panel.add("controls", controls);
        return panel;
    }

    private JsonObject buildDynamicButtonVisualState(
            int btnW,
            int btnH,
            String fillHex,
            String borderHex,
            double opacity,
            int pressOffsetY
    ) {
        JsonObject state = new JsonObject();
        state.addProperty("type", "panel");
        state.add("size", arr(btnW, btnH));
        JsonArray c = new JsonArray();

        JsonObject fill = new JsonObject();
        fill.addProperty("type", "image");
        fill.addProperty("texture", "textures/ui/tsui_fill");
        fill.add("nineslice_size", singleInt(3));
        fill.add("size", arr(btnW, btnH));
        fill.add("color", hexToRgbArray(fillHex));
        fill.addProperty("alpha", round2(opacity));
        fill.addProperty("layer", 1);
        c.add(named("fill", fill));

        JsonObject border = new JsonObject();
        border.addProperty("type", "image");
        border.addProperty("texture", "textures/ui/tsui_border");
        border.add("nineslice_size", singleInt(3));
        border.add("size", arr(btnW, btnH));
        border.add("color", hexToRgbArray(borderHex));
        border.addProperty("alpha", 0.95);
        border.addProperty("layer", 2);
        c.add(named("border", border));

        // Flat pixel panel (zero stack_panel / "fill" collapse issues on Bedrock 1.26+)
        JsonObject content = new JsonObject();
        content.addProperty("type", "panel");
        content.add("size", arr(btnW, btnH));
        content.addProperty("anchor_from", "center");
        content.addProperty("anchor_to", "center");
        if (pressOffsetY != 0) {
            content.add("offset", arr(0, pressOffsetY));
        }
        content.addProperty("layer", 6);

        JsonArray cc = new JsonArray();

        int iconSz = Math.min(20, Math.max(14, btnH - 12));
        JsonObject icon = new JsonObject();
        icon.addProperty("type", "image");
        icon.add("size", arr(iconSz, iconSz));
        icon.addProperty("anchor_from", "left_middle");
        icon.addProperty("anchor_to", "left_middle");
        icon.add("offset", arr(6, 0));
        icon.addProperty("layer", 10);
        JsonArray ib = new JsonArray();
        JsonObject imt = new JsonObject();
        imt.addProperty("binding_name", "#form_button_texture");
        imt.addProperty("binding_name_override", "#texture");
        imt.addProperty("binding_type", "collection");
        imt.addProperty("binding_collection_name", "form_buttons");
        ib.add(imt);
        JsonObject imf = new JsonObject();
        imf.addProperty("binding_name", "#form_button_texture_file_system");
        imf.addProperty("binding_name_override", "#texture_file_system");
        imf.addProperty("binding_type", "collection");
        imf.addProperty("binding_collection_name", "form_buttons");
        ib.add(imf);
        JsonObject imv = new JsonObject();
        imv.addProperty("binding_type", "view");
        imv.addProperty("source_property_name", "(not ((#texture = '') or (#texture = 'loading')))");
        imv.addProperty("target_property_name", "#visible");
        ib.add(imv);
        icon.add("bindings", ib);
        cc.add(named("icon", icon));

        int textLeft = 6 + iconSz + 4;
        int lblW = Math.max(28, btnW - textLeft - 4);
        int lblH = Math.max(16, btnH - 6);
        JsonObject label = new JsonObject();
        label.addProperty("type", "label");
        label.addProperty("text", "#form_button_text");
        label.add("color", arrF(1.0, 1.0, 1.0));
        label.addProperty("shadow", true);
        label.addProperty("text_alignment", "left");
        label.addProperty("anchor_from", "left_middle");
        label.addProperty("anchor_to", "left_middle");
        label.add("offset", arr(textLeft, 0));
        label.add("size", arr(lblW, lblH));
        double vScale = round2(PluginConfig.clampDouble(
                btnW >= 120 ? options.vanillaFontScale()
                        : (btnW >= 86 ? options.vanillaFontScale() - 0.08 : options.vanillaFontScale() - 0.12),
                0.68, 1.30));
        label.addProperty("font_scale_factor", vScale);
        label.addProperty("layer", 10);
        JsonArray lb = new JsonArray();
        JsonObject lbo = new JsonObject();
        lbo.addProperty("binding_name", "#form_button_text");
        lbo.addProperty("binding_type", "collection");
        lbo.addProperty("binding_collection_name", "form_buttons");
        lb.add(lbo);
        label.add("bindings", lb);
        cc.add(named("label", label));

        content.add("controls", cc);
        c.add(named("content", content));

        state.add("controls", c);
        return state;
    }

    private JsonObject buildDynamicGridButtonTemplate(int slotW, int slotH, int btnW, int btnH) {
        JsonObject holder = new JsonObject();
        holder.addProperty("type", "panel");
        holder.add("size", arr(slotW, slotH));

        JsonObject btn = new JsonObject();
        btn.addProperty("type", "button");
        btn.addProperty("$pressed_button_name", "button.form_button_click");
        btn.add("size", arr(btnW, btnH));
        btn.addProperty("anchor_from", "center");
        btn.addProperty("anchor_to", "center");
        btn.addProperty("layer", 4);
        btn.addProperty("focus_enabled", true);
        btn.addProperty("focus_magnet_enabled", true);
        btn.addProperty("focus_wrap_enabled", true);
        btn.addProperty("sound_name", "random.click");
        btn.addProperty("sound_volume", 1.0);
        btn.addProperty("sound_pitch", 1.0);
        btn.addProperty("default_control", "default");
        btn.addProperty("hover_control", "hover");
        btn.addProperty("pressed_control", "pressed");

        JsonArray maps = new JsonArray();
        maps.add(buttonMapping("button.menu_select", "button.form_button_click", "pressed"));
        maps.add(buttonMapping("button.menu_ok", "button.form_button_click", "focused"));
        btn.add("button_mappings", maps);

        JsonArray bb = new JsonArray();
        JsonObject colDetails = new JsonObject();
        colDetails.addProperty("binding_type", "collection_details");
        colDetails.addProperty("binding_collection_name", "form_buttons");
        bb.add(colDetails);
        btn.add("bindings", bb);

        JsonArray bc = new JsonArray();
        bc.add(named("default", buildDynamicButtonVisualState(btnW, btnH, options.buttonBgColor(), options.panelBorderColor(), 0.96, 0)));
        bc.add(named("hover", buildDynamicButtonVisualState(btnW, btnH, options.buttonHoverColor(), options.buttonBorderColor(), 1.0, 0)));
        bc.add(named("pressed", buildDynamicButtonVisualState(btnW, btnH, options.buttonPressedColor(), options.buttonBorderColor(), 1.0, 1)));
        btn.add("controls", bc);

        JsonArray hc = new JsonArray();
        hc.add(named("btn@common.button", btn));
        holder.add("controls", hc);
        return holder;
    }

    private void addVanillaLongFormControls(JsonObject root) {
        if (options.reskinVanillaForms()) {
            int winW = 296;
            int winH = 212;
            int innerW = winW - 12;   // 284
            int bodyH = winH - 12 - 20 - 2 - 1 - 4; // 173
            int paneW = innerW - 8;   // 276 (leaves room for 5px scrollbar)
            int cols = options.vanillaGridColumns();
            int btnH = options.vanillaButtonHeight();
            int slotH = btnH + 4;
            int slotW = paneW / cols;
            int btnW = slotW - 4;

            root.add("tsui_vanilla_long_form", buildDarkDialogFrame(winW, winH, "server_form.long_form_panel"));

            JsonObject lfp = new JsonObject();
            lfp.addProperty("type", "panel");
            lfp.add("size", arr(innerW, bodyH));
            lfp.addProperty("layer", 1);
            lfp.addProperty("anchor_from", "top_left");
            lfp.addProperty("anchor_to", "top_left");
            JsonArray lfpc = new JsonArray();
            JsonObject sp = new JsonObject();
            sp.addProperty("anchor_to", "top_left");
            sp.addProperty("anchor_from", "top_left");
            sp.addProperty("$show_background", false);
            sp.add("size", arr(innerW, bodyH));
            sp.addProperty("$scrolling_content", "server_form.long_form_scrolling_content");
            sp.add("$scroll_size", arr(5, bodyH - 2));
            sp.add("$scrolling_pane_size", arr(paneW, bodyH - 2));
            sp.add("$scrolling_pane_offset", arr(0, 0));
            sp.add("$scroll_bar_right_padding_size", arr(0, 0));
            JsonObject spw = new JsonObject();
            spw.add("scrolling_panel@common.scrolling_panel", sp);
            lfpc.add(spw);
            lfp.add("controls", lfpc);
            root.add("long_form_panel", lfp);

            JsonObject lfsc = new JsonObject();
            lfsc.addProperty("type", "stack_panel");
            lfsc.add("size", mixedArr(paneW, "100%c"));
            lfsc.addProperty("orientation", "vertical");
            lfsc.addProperty("anchor_from", "top_left");
            lfsc.addProperty("anchor_to", "top_left");
            JsonArray lfscc = new JsonArray();

            // Inset dark box for #form_text (auto-hidden when empty)
            JsonObject subBox = new JsonObject();
            subBox.addProperty("type", "panel");
            subBox.add("size", mixedArr(paneW, "100%c"));
            subBox.add("bindings", singleBinding("#form_text", "(not (#form_text = ''))", "#visible"));
            JsonArray sbc = new JsonArray();

            JsonObject subBg = new JsonObject();
            subBg.addProperty("type", "image");
            subBg.addProperty("texture", "textures/ui/tsui_fill");
            subBg.add("nineslice_size", singleInt(3));
            subBg.add("size", mixedArr(paneW, "100%sm"));
            subBg.add("color", hexToRgbArray(options.subBoxBgColor()));
            subBg.addProperty("alpha", 0.80);
            subBg.addProperty("layer", 1);
            sbc.add(named("sub_bg", subBg));

            JsonObject subPad = new JsonObject();
            subPad.addProperty("type", "stack_panel");
            subPad.addProperty("orientation", "vertical");
            subPad.add("size", mixedArr(paneW, "100%c"));
            subPad.addProperty("layer", 2);
            JsonArray spc = new JsonArray();
            spc.add(named("sub_pad_top", spacerPanel(paneW, 3)));
            JsonObject mlWrap = new JsonObject();
            mlWrap.addProperty("type", "panel");
            mlWrap.add("size", mixedArr(paneW, "100%c"));
            JsonObject ml = new JsonObject();
            ml.addProperty("type", "label");
            ml.add("offset", arr(6, 0));
            ml.add("color", arrF(0.88, 0.91, 0.95));
            ml.addProperty("font_scale_factor", 0.82);
            ml.add("size", mixedArr(paneW - 12, "default"));
            ml.addProperty("anchor_from", "top_left");
            ml.addProperty("anchor_to", "top_left");
            ml.addProperty("text", "#form_text");
            ml.add("bindings", singlePlainBinding("#form_text"));
            JsonArray mlwc = new JsonArray();
            mlwc.add(named("main_label", ml));
            mlWrap.add("controls", mlwc);
            spc.add(named("label_offset_panel", mlWrap));
            spc.add(named("sub_pad_bot", spacerPanel(paneW, 3)));
            subPad.add("controls", spc);
            sbc.add(named("sub_text_stack", subPad));
            subBox.add("controls", sbc);
            lfscc.add(named("subtitle_box", subBox));

            JsonObject subGap = spacerPanel(paneW, 4);
            subGap.add("bindings", singleBinding("#form_text", "(not (#form_text = ''))", "#visible"));
            lfscc.add(named("padding", subGap));

            JsonObject wp = new JsonObject();
            wp.addProperty("type", "panel");
            wp.add("size", mixedArr(paneW, "100%c"));
            JsonArray wpc = new JsonArray();
            JsonObject dbp = new JsonObject();
            dbp.add("long_form_dynamic_buttons_panel@server_form.long_form_dynamic_buttons_panel", new JsonObject());
            wpc.add(dbp);
            wp.add("controls", wpc);
            lfscc.add(named("wrapping_panel", wp));
            lfsc.add("controls", lfscc);
            root.add("long_form_scrolling_content", lfsc);

            // Dynamic scrollable grid template (2 columns by default, auto-wraps to any button count)
            root.add("tsui_dynamic_grid_button", buildDynamicGridButtonTemplate(slotW, slotH, btnW, btnH));

            if (cols >= 2) {
                JsonObject grid = new JsonObject();
                grid.addProperty("type", "grid");
                grid.add("size", mixedArr(paneW, "100%c"));
                grid.addProperty("anchor_from", "top_left");
                grid.addProperty("anchor_to", "top_left");
                grid.addProperty("grid_rescaling_type", "horizontal");
                grid.addProperty("grid_item_template", "server_form.tsui_dynamic_grid_button");
                grid.addProperty("collection_name", "form_buttons");
                JsonArray gb = new JsonArray();
                JsonObject gbo = new JsonObject();
                gbo.addProperty("binding_name", "#form_button_length");
                gbo.addProperty("binding_name_override", "#maximum_grid_items");
                gb.add(gbo);
                grid.add("bindings", gb);
                root.add("long_form_dynamic_buttons_panel", grid);
            } else {
                JsonObject dynPanel = new JsonObject();
                dynPanel.addProperty("type", "stack_panel");
                dynPanel.add("size", mixedArr(paneW, "100%c"));
                dynPanel.addProperty("orientation", "vertical");
                dynPanel.addProperty("anchor_from", "top_left");
                dynPanel.addProperty("anchor_to", "top_left");
                JsonObject dFact = new JsonObject();
                dFact.addProperty("name", "buttons");
                JsonObject dIds = new JsonObject();
                dIds.addProperty("button", "server_form.dynamic_button");
                dIds.addProperty("label", "@server_form.dynamic_label");
                dIds.addProperty("header", "@server_form.dynamic_header");
                dIds.addProperty("divider", "@settings_common.option_group_section_divider");
                dFact.add("control_ids", dIds);
                dynPanel.add("factory", dFact);
                dynPanel.addProperty("collection_name", "form_buttons");
                JsonArray dpb = new JsonArray();
                JsonObject dpbo = new JsonObject();
                dpbo.addProperty("binding_name", "#form_button_contents");
                dpbo.addProperty("binding_name_override", "#collection_length");
                dpb.add(dpbo);
                dynPanel.add("bindings", dpb);
                root.add("long_form_dynamic_buttons_panel", dynPanel);
            }

            // Keep dark-reskinned dynamic_button + label/header controls defined
            root.add("dynamic_button", buildDynamicGridButtonTemplate(paneW, slotH, paneW - 2, btnH));
            JsonObject dLbl = new JsonObject();
            dLbl.addProperty("$text", "#form_button_text");
            JsonArray dlbb = new JsonArray();
            JsonObject dlbbo = new JsonObject();
            dlbbo.addProperty("binding_name", "#form_button_text");
            dlbbo.addProperty("binding_type", "collection");
            dlbbo.addProperty("binding_collection_name", "form_buttons");
            dlbb.add(dlbbo);
            dLbl.add("$text_bindings", dlbb);
            root.add("dynamic_label@settings_common.option_group_spaced_label", dLbl);
            root.add("dynamic_header@settings_common.option_group_spaced_header", dLbl.deepCopy());
            return;
        }

        // Unskinned vanilla Mojang SimpleForm fallback (when pack.reskin-vanilla-forms: false)
        JsonObject vanilla = new JsonObject();
        vanilla.addProperty("$title_panel", "common_dialogs.standard_title_label");
        vanilla.add("$title_size", mixedArr("100% - 15px", 10));
        vanilla.add("$title_max_size", mixedArr("100% - 15px", 10));
        vanilla.add("size", arr(225, 200));
        vanilla.addProperty("$text_name", "#title_text");
        vanilla.addProperty("$title_text_binding_type", "none");
        vanilla.addProperty("$child_control", "server_form.long_form_panel");
        vanilla.addProperty("layer", 2);
        root.add("tsui_vanilla_long_form@common_dialogs.main_panel_no_buttons", vanilla);

        JsonObject lfp = new JsonObject();
        lfp.addProperty("type", "stack_panel");
        lfp.add("size", strArr("100%", "100%"));
        lfp.addProperty("orientation", "vertical");
        lfp.addProperty("layer", 1);
        lfp.addProperty("anchor_from", "top_left");
        lfp.addProperty("anchor_to", "top_left");
        JsonArray lfpc = new JsonArray();
        JsonObject sp = new JsonObject();
        sp.addProperty("anchor_to", "top_left");
        sp.addProperty("anchor_from", "top_left");
        sp.addProperty("$show_background", false);
        sp.add("size", strArr("100%", "100%"));
        sp.addProperty("$scrolling_content", "server_form.long_form_scrolling_content");
        sp.add("$scroll_size", mixedArr(5, "100% - 4px"));
        sp.add("$scrolling_pane_size", strArr("100% - 4px", "100% - 2px"));
        sp.add("$scrolling_pane_offset", arr(2, 0));
        sp.add("$scroll_bar_right_padding_size", arr(0, 0));
        JsonObject spw = new JsonObject();
        spw.add("scrolling_panel@common.scrolling_panel", sp);
        lfpc.add(spw);
        lfp.add("controls", lfpc);
        root.add("long_form_panel", lfp);

        JsonObject lfsc = new JsonObject();
        lfsc.addProperty("type", "stack_panel");
        lfsc.add("size", strArr("100% - 4px", "100%c"));
        lfsc.addProperty("orientation", "vertical");
        lfsc.addProperty("anchor_from", "top_left");
        lfsc.addProperty("anchor_to", "top_left");
        JsonArray lfscc = new JsonArray();
        JsonObject lblWrap = new JsonObject();
        lblWrap.addProperty("type", "panel");
        lblWrap.add("size", strArr("100%", "100%c"));
        JsonObject ml = new JsonObject();
        ml.addProperty("type", "label");
        ml.add("offset", arr(2, 2));
        ml.addProperty("color", "$main_header_text_color");
        ml.add("size", strArr("100%", "default"));
        ml.addProperty("anchor_from", "top_left");
        ml.addProperty("anchor_to", "top_left");
        ml.addProperty("text", "#form_text");
        ml.add("bindings", singlePlainBinding("#form_text"));
        JsonArray lwc = new JsonArray();
        lwc.add(named("main_label", ml));
        lblWrap.add("controls", lwc);
        lfscc.add(named("label_offset_panel", lblWrap));
        lfscc.add(named("padding", spacerPanel("100%", 4)));

        JsonObject wp = new JsonObject();
        wp.addProperty("type", "panel");
        wp.add("size", strArr("100%", "100%c"));
        JsonArray wpc = new JsonArray();
        JsonObject dbp = new JsonObject();
        dbp.add("long_form_dynamic_buttons_panel@server_form.long_form_dynamic_buttons_panel", new JsonObject());
        wpc.add(dbp);
        wp.add("controls", wpc);
        lfscc.add(named("wrapping_panel", wp));
        lfsc.add("controls", lfscc);
        root.add("long_form_scrolling_content", lfsc);

        JsonObject dynPanel = new JsonObject();
        dynPanel.addProperty("type", "stack_panel");
        dynPanel.add("size", strArr("100% - 4px", "100%c"));
        dynPanel.add("offset", arr(2, 0));
        dynPanel.addProperty("orientation", "vertical");
        dynPanel.addProperty("anchor_from", "top_middle");
        dynPanel.addProperty("anchor_to", "top_middle");
        JsonObject dFact = new JsonObject();
        dFact.addProperty("name", "buttons");
        JsonObject dIds = new JsonObject();
        dIds.addProperty("button", "server_form.dynamic_button");
        dIds.addProperty("label", "@server_form.dynamic_label");
        dIds.addProperty("header", "@server_form.dynamic_header");
        dIds.addProperty("divider", "@settings_common.option_group_section_divider");
        dFact.add("control_ids", dIds);
        dynPanel.add("factory", dFact);
        dynPanel.addProperty("collection_name", "form_buttons");
        JsonArray dpb = new JsonArray();
        JsonObject dpbo = new JsonObject();
        dpbo.addProperty("binding_name", "#form_button_contents");
        dpbo.addProperty("binding_name_override", "#collection_length");
        dpb.add(dpbo);
        dynPanel.add("bindings", dpb);
        root.add("long_form_dynamic_buttons_panel", dynPanel);

        JsonObject dynBtn = new JsonObject();
        dynBtn.addProperty("type", "stack_panel");
        dynBtn.add("size", mixedArr("100%", 32));
        dynBtn.addProperty("orientation", "horizontal");
        JsonArray dbc = new JsonArray();

        JsonObject pn = new JsonObject();
        pn.addProperty("type", "panel");
        pn.add("size", mixedArr(34, "100%c"));
        JsonArray pnb = new JsonArray();
        JsonObject pnbo = new JsonObject();
        pnbo.addProperty("binding_type", "view");
        pnbo.addProperty("source_control_name", "image");
        pnbo.addProperty("resolve_sibling_scope", true);
        pnbo.addProperty("source_property_name", "(not (#texture = ''))");
        pnbo.addProperty("target_property_name", "#visible");
        pnb.add(pnbo);
        pn.add("bindings", pnb);
        JsonArray pnc = new JsonArray();
        JsonObject im = new JsonObject();
        im.addProperty("type", "image");
        im.addProperty("layer", 2);
        im.add("size", arr(32, 32));
        im.add("offset", arr(0, 0));
        JsonArray imb = new JsonArray();
        JsonObject imt = new JsonObject();
        imt.addProperty("binding_name", "#form_button_texture");
        imt.addProperty("binding_name_override", "#texture");
        imt.addProperty("binding_type", "collection");
        imt.addProperty("binding_collection_name", "form_buttons");
        imb.add(imt);
        JsonObject imf = new JsonObject();
        imf.addProperty("binding_name", "#form_button_texture_file_system");
        imf.addProperty("binding_name_override", "#texture_file_system");
        imf.addProperty("binding_type", "collection");
        imf.addProperty("binding_collection_name", "form_buttons");
        imb.add(imf);
        JsonObject imv = new JsonObject();
        imv.addProperty("binding_type", "view");
        imv.addProperty("source_property_name", "(not ((#texture = '') or (#texture = 'loading')))");
        imv.addProperty("target_property_name", "#visible");
        imb.add(imv);
        im.add("bindings", imb);
        pnc.add(named("image", im));
        pn.add("controls", pnc);
        dbc.add(named("panel_name", pn));

        JsonObject fb = new JsonObject();
        fb.addProperty("$pressed_button_name", "button.form_button_click");
        fb.addProperty("anchor_from", "top_left");
        fb.addProperty("anchor_to", "top_left");
        fb.add("size", mixedArr("fill", 32));
        fb.addProperty("$button_text", "#form_button_text");
        fb.addProperty("$button_text_binding_type", "collection");
        fb.addProperty("$button_text_grid_collection_name", "form_buttons");
        fb.add("$button_text_max_size", mixedArr("100%", 20));
        JsonArray fbb = new JsonArray();
        JsonObject fbc = new JsonObject();
        fbc.addProperty("binding_type", "collection_details");
        fbc.addProperty("binding_collection_name", "form_buttons");
        fbb.add(fbc);
        fb.add("bindings", fbb);
        JsonObject fbw = new JsonObject();
        fbw.add("form_button@common_buttons.light_text_button", fb);
        dbc.add(fbw);

        dynBtn.add("controls", dbc);
        root.add("dynamic_button", dynBtn);

        JsonObject dLbl = new JsonObject();
        dLbl.addProperty("$text", "#form_button_text");
        JsonArray dlbb = new JsonArray();
        JsonObject dlbbo = new JsonObject();
        dlbbo.addProperty("binding_name", "#form_button_text");
        dlbbo.addProperty("binding_type", "collection");
        dlbbo.addProperty("binding_collection_name", "form_buttons");
        dlbb.add(dlbbo);
        dLbl.add("$text_bindings", dlbb);
        root.add("dynamic_label@settings_common.option_group_spaced_label", dLbl);
        root.add("dynamic_header@settings_common.option_group_spaced_header", dLbl.deepCopy());
    }

    private void addClassicLongFormControls(JsonObject root) {
        // True single-column vertical SimpleForm shown when a player selects /tsui mode classic
        JsonObject classic = new JsonObject();
        classic.addProperty("$title_panel", "common_dialogs.standard_title_label");
        classic.add("$title_size", mixedArr("100% - 15px", 10));
        classic.add("$title_max_size", mixedArr("100% - 15px", 10));
        classic.add("size", arr(240, 206));
        classic.addProperty("$text_name", "#title_text");
        classic.addProperty("$title_text_binding_type", "none");
        classic.addProperty("$child_control", "server_form.tsui_classic_long_form_panel");
        classic.addProperty("layer", 2);
        root.add("tsui_classic_long_form@common_dialogs.main_panel_no_buttons", classic);

        JsonObject lfp = new JsonObject();
        lfp.addProperty("type", "stack_panel");
        lfp.add("size", strArr("100%", "100%"));
        lfp.addProperty("orientation", "vertical");
        lfp.addProperty("layer", 1);
        lfp.addProperty("anchor_from", "top_left");
        lfp.addProperty("anchor_to", "top_left");
        JsonArray lfpc = new JsonArray();
        JsonObject sp = new JsonObject();
        sp.addProperty("anchor_to", "top_left");
        sp.addProperty("anchor_from", "top_left");
        sp.addProperty("$show_background", false);
        sp.add("size", strArr("100%", "100%"));
        sp.addProperty("$scrolling_content", "server_form.tsui_classic_scrolling_content");
        sp.add("$scroll_size", mixedArr(5, "100% - 4px"));
        sp.add("$scrolling_pane_size", strArr("100% - 4px", "100% - 2px"));
        sp.add("$scrolling_pane_offset", arr(2, 0));
        sp.add("$scroll_bar_right_padding_size", arr(0, 0));
        JsonObject spw = new JsonObject();
        spw.add("scrolling_panel@common.scrolling_panel", sp);
        lfpc.add(spw);
        lfp.add("controls", lfpc);
        root.add("tsui_classic_long_form_panel", lfp);

        JsonObject lfsc = new JsonObject();
        lfsc.addProperty("type", "stack_panel");
        lfsc.add("size", strArr("100% - 4px", "100%c"));
        lfsc.addProperty("orientation", "vertical");
        lfsc.addProperty("anchor_from", "top_left");
        lfsc.addProperty("anchor_to", "top_left");
        JsonArray lfscc = new JsonArray();
        JsonObject lblWrap = new JsonObject();
        lblWrap.addProperty("type", "panel");
        lblWrap.add("size", strArr("100%", "100%c"));
        JsonObject ml = new JsonObject();
        ml.addProperty("type", "label");
        ml.add("offset", arr(2, 2));
        ml.addProperty("color", "$main_header_text_color");
        ml.add("size", strArr("100%", "default"));
        ml.addProperty("anchor_from", "top_left");
        ml.addProperty("anchor_to", "top_left");
        ml.addProperty("text", "#form_text");
        ml.add("bindings", singlePlainBinding("#form_text"));
        JsonArray lwc = new JsonArray();
        lwc.add(named("main_label", ml));
        lblWrap.add("controls", lwc);
        lfscc.add(named("label_offset_panel", lblWrap));
        lfscc.add(named("padding", spacerPanel("100%", 4)));

        JsonObject wp = new JsonObject();
        wp.addProperty("type", "panel");
        wp.add("size", strArr("100%", "100%c"));
        JsonArray wpc = new JsonArray();
        JsonObject dynPanel = new JsonObject();
        dynPanel.addProperty("type", "stack_panel");
        dynPanel.add("size", strArr("100% - 4px", "100%c"));
        dynPanel.add("offset", arr(2, 0));
        dynPanel.addProperty("orientation", "vertical");
        dynPanel.addProperty("anchor_from", "top_middle");
        dynPanel.addProperty("anchor_to", "top_middle");
        JsonObject dFact = new JsonObject();
        dFact.addProperty("name", "buttons");
        JsonObject dIds = new JsonObject();
        dIds.addProperty("button", "server_form.dynamic_button");
        dIds.addProperty("label", "@server_form.dynamic_label");
        dIds.addProperty("header", "@server_form.dynamic_header");
        dIds.addProperty("divider", "@settings_common.option_group_section_divider");
        dFact.add("control_ids", dIds);
        dynPanel.add("factory", dFact);
        dynPanel.addProperty("collection_name", "form_buttons");
        JsonArray dpb = new JsonArray();
        JsonObject dpbo = new JsonObject();
        dpbo.addProperty("binding_name", "#form_button_contents");
        dpbo.addProperty("binding_name_override", "#collection_length");
        dpb.add(dpbo);
        dynPanel.add("bindings", dpb);
        wpc.add(named("classic_buttons_panel", dynPanel));
        wp.add("controls", wpc);
        lfscc.add(named("wrapping_panel", wp));
        lfsc.add("controls", lfscc);
        root.add("tsui_classic_scrolling_content", lfsc);
    }

    private void addVanillaCustomFormControls(JsonObject root) {
        if (options.reskinVanillaForms()) {
            int winW = 288;
            int winH = 212;
            int innerW = winW - 12; // 276
            int bodyH = winH - 12 - 20 - 2 - 1 - 4; // 173
            int paneW = innerW - 8; // 268
            root.add("custom_form", buildDarkDialogFrame(winW, winH, "server_form.custom_form_panel"));

            JsonObject cfp = new JsonObject();
            cfp.addProperty("anchor_to", "top_left");
            cfp.addProperty("anchor_from", "top_left");
            cfp.addProperty("$show_background", false);
            cfp.add("size", arr(innerW, bodyH));
            cfp.addProperty("$scrolling_content", "server_form.custom_form_scrolling_content");
            cfp.add("$scroll_size", arr(5, bodyH - 2));
            cfp.add("$scrolling_pane_size", arr(paneW, bodyH - 2));
            cfp.add("$scrolling_pane_offset", arr(0, 0));
            cfp.add("$scroll_bar_right_padding_size", arr(0, 0));
            root.add("custom_form_panel@common.scrolling_panel", cfp);
        } else {
            JsonObject cf = new JsonObject();
            cf.addProperty("$title_panel", "common_dialogs.standard_title_label");
            cf.add("$title_size", mixedArr("100% - 15px", 10));
            cf.add("$title_max_size", mixedArr("100% - 15px", 10));
            cf.add("size", arr(225, 200));
            cf.addProperty("$text_name", "#title_text");
            cf.addProperty("$title_text_binding_type", "none");
            cf.addProperty("$child_control", "server_form.custom_form_panel");
            cf.addProperty("layer", 2);
            root.add("custom_form@common_dialogs.main_panel_no_buttons", cf);

            JsonObject cfp = new JsonObject();
            cfp.addProperty("anchor_to", "top_left");
            cfp.addProperty("anchor_from", "top_left");
            cfp.addProperty("$show_background", false);
            cfp.add("size", strArr("100%", "100%"));
            cfp.addProperty("$scrolling_content", "server_form.custom_form_scrolling_content");
            cfp.add("$scroll_size", mixedArr(5, "100% - 4px"));
            cfp.add("$scrolling_pane_size", strArr("100% - 4px", "100% - 2px"));
            cfp.add("$scrolling_pane_offset", arr(2, 0));
            cfp.add("$scroll_bar_right_padding_size", arr(0, 0));
            root.add("custom_form_panel@common.scrolling_panel", cfp);
        }

        JsonObject gc = new JsonObject();
        gc.addProperty("type", "stack_panel");
        gc.add("size", strArr("100%", "100%c"));
        gc.addProperty("orientation", "vertical");
        gc.addProperty("anchor_from", "top_left");
        gc.addProperty("anchor_to", "top_left");
        JsonObject gFact = new JsonObject();
        gFact.addProperty("name", "buttons");
        JsonObject gIds = new JsonObject();
        gIds.addProperty("label", "@server_form.custom_label");
        gIds.addProperty("toggle", "@server_form.custom_toggle");
        gIds.addProperty("slider", "@server_form.custom_slider");
        gIds.addProperty("step_slider", "@server_form.custom_step_slider");
        gIds.addProperty("dropdown", "@server_form.custom_dropdown");
        gIds.addProperty("input", "@server_form.custom_input");
        gIds.addProperty("header", "@server_form.custom_header");
        gIds.addProperty("divider", "@settings_common.option_group_section_divider");
        gFact.add("control_ids", gIds);
        gc.add("factory", gFact);
        gc.addProperty("collection_name", "custom_form");
        JsonArray gcb = new JsonArray();
        JsonObject gcbo = new JsonObject();
        gcbo.addProperty("binding_name", "#custom_form_length");
        gcbo.addProperty("binding_name_override", "#collection_length");
        gcb.add(gcbo);
        gc.add("bindings", gcb);
        root.add("generated_contents", gc);

        JsonObject cfsc = new JsonObject();
        cfsc.addProperty("type", "stack_panel");
        cfsc.add("size", strArr("100% - 4px", "100%c"));
        cfsc.add("offset", arr(2, 0));
        cfsc.addProperty("orientation", "vertical");
        cfsc.addProperty("anchor_from", "top_left");
        cfsc.addProperty("anchor_to", "top_left");
        JsonArray cfscc = new JsonArray();
        JsonObject gfw = new JsonObject();
        gfw.add("generated_form@server_form.generated_contents", new JsonObject());
        cfscc.add(gfw);
        JsonObject subBtn = new JsonObject();
        subBtn.addProperty("$pressed_button_name", "button.submit_custom_form");
        subBtn.addProperty("anchor_from", "top_left");
        subBtn.addProperty("anchor_to", "top_left");
        subBtn.add("size", mixedArr("100%", 32));
        subBtn.addProperty("$button_text", "#submit_text");
        subBtn.addProperty("$button_text_binding_type", "global");
        subBtn.addProperty("$button_binding_condition", "once");
        JsonArray sbb = new JsonArray();
        JsonObject sbbo = new JsonObject();
        sbbo.addProperty("binding_name", "#submit_button_visible");
        sbbo.addProperty("binding_name_override", "#visible");
        sbb.add(sbbo);
        subBtn.add("bindings", sbb);
        JsonObject sbw = new JsonObject();
        sbw.add("submit_button@common_buttons.light_text_button", subBtn);
        cfscc.add(sbw);
        cfsc.add("controls", cfscc);
        root.add("custom_form_scrolling_content", cfsc);

        // Standard custom_form item bindings (label, header, toggle, slider, step_slider, dropdown, input)
        JsonArray customTextBind = new JsonArray();
        JsonObject ctb = new JsonObject();
        ctb.addProperty("binding_name", "#custom_text");
        ctb.addProperty("binding_type", "collection");
        ctb.addProperty("binding_collection_name", "custom_form");
        customTextBind.add(ctb);

        JsonObject clbl = new JsonObject();
        clbl.addProperty("$text", "#custom_text");
        clbl.add("$text_bindings", customTextBind.deepCopy());
        root.add("custom_label@settings_common.option_group_label", clbl);
        root.add("custom_header@settings_common.option_group_header", clbl.deepCopy());

        JsonObject cToggle = new JsonObject();
        cToggle.addProperty("$option_label", "#custom_text");
        cToggle.addProperty("$toggle_name", "custom_toggle");
        cToggle.addProperty("$toggle_state_binding_name", "#custom_toggle_state");
        cToggle.addProperty("$option_binding_name", "#custom_toggle_state");
        cToggle.addProperty("$toggle_binding_type", "collection");
        cToggle.addProperty("$toggle_enabled_binding_name", "#custom_toggle_enabled");
        cToggle.addProperty("$toggle_enabled_binding_type", "collection");
        cToggle.addProperty("$toggle_grid_collection_name", "custom_form");
        cToggle.add("$label_bindings", customTextBind.deepCopy());
        root.add("custom_toggle@settings_common.option_toggle", cToggle);

        JsonObject cSlider = new JsonObject();
        cSlider.addProperty("$option_label", "#custom_slider_text");
        cSlider.addProperty("$slider_name", "custom_slider");
        cSlider.addProperty("$slider_value_binding_name", "#custom_slider_value");
        cSlider.addProperty("$slider_tts_text_value", "#custom_slider_text_value");
        cSlider.addProperty("$slider_binding_type", "collection");
        cSlider.addProperty("$slider_collection_name", "custom_form");
        cSlider.addProperty("$slider_enabled_binding_name", "#custom_slider_enabled");
        cSlider.addProperty("$slider_enabled_binding_type", "collection");
        cSlider.addProperty("$slider_timeout_binding_type", "collection");
        cSlider.addProperty("$slider_timeout_binding_name", "#custom_slider_timeout");
        cSlider.add("$label_bindings", customTextBind.deepCopy());
        root.add("custom_slider@settings_common.option_slider", cSlider);

        JsonObject cStep = new JsonObject();
        cStep.addProperty("$option_label", "#custom_slider_step_text");
        cStep.addProperty("$slider_name", "custom_slider_step");
        cStep.addProperty("$slider_value_binding_name", "#custom_slider_step_value");
        cStep.addProperty("$slider_tts_text_value", "#custom_slider_step_text_value");
        cStep.addProperty("$slider_steps_binding_type", "collection");
        cStep.addProperty("$slider_steps_binding_name", "#custom_slider_steps");
        root.add("custom_step_slider@server_form.custom_slider", cStep);

        JsonObject cDrop = new JsonObject();
        cDrop.addProperty("type", "panel");
        cDrop.add("size", strArr("100%", "100%c"));
        cDrop.addProperty("layer", 2);
        JsonObject cdInner = new JsonObject();
        cdInner.addProperty("$option_label", "#custom_text");
        cdInner.addProperty("$dropdown_content", "server_form.custom_dropdown_content");
        cdInner.addProperty("$dropdown_area", "inside_header_panel");
        cdInner.addProperty("$dropdown_name", "custom_dropdown");
        cdInner.addProperty("$toggle_binding_type", "collection");
        cdInner.addProperty("$toggle_grid_collection_name", "custom_form");
        cdInner.addProperty("$options_dropdown_toggle_label_binding", "#dropdown_option_text");
        cdInner.addProperty("$options_dropdown_toggle_label_binding_type", "collection");
        cdInner.addProperty("$options_dropdown_toggle_label_binding_collection_name", "custom_form");
        cdInner.add("$dropdown_scroll_content_size", strArr("100%", "200%"));
        cdInner.add("$label_bindings", customTextBind.deepCopy());
        JsonArray cdc = new JsonArray();
        JsonObject cdw = new JsonObject();
        cdw.add("dropdown@settings_common.option_dropdown", cdInner);
        cdc.add(cdw);
        cDrop.add("controls", cdc);
        root.add("custom_dropdown", cDrop);

        JsonObject cdCont = new JsonObject();
        cdCont.add("$radio_buttons", new JsonArray());
        cdCont.addProperty("$toggle_focus_id_binding_type", "collection");
        cdCont.addProperty("$toggle_focus_id_collection_name", "custom_form");
        cdCont.addProperty("$toggle_focus_id_binding_name", "#custom_toggle_focus_id");
        JsonObject rf = new JsonObject();
        rf.addProperty("name", "buttons");
        rf.addProperty("control_name", "server_form.custom_dropdown_radio");
        cdCont.add("$radio_factory", rf);
        cdCont.addProperty("$radio_collection_name", "custom_dropdown");
        JsonArray rdb = new JsonArray();
        JsonObject rdbo = new JsonObject();
        rdbo.addProperty("binding_name", "#custom_dropdown_length");
        rdbo.addProperty("binding_type", "collection");
        rdbo.addProperty("binding_name_override", "#collection_length");
        rdbo.addProperty("binding_collection_name", "custom_form");
        rdb.add(rdbo);
        cdCont.add("$radio_bindings", rdb);
        root.add("custom_dropdown_content@settings_common.option_radio_dropdown_group", cdCont);

        JsonObject cRadio = new JsonObject();
        cRadio.addProperty("$toggle_name", "custom_dropdown_radio_toggle");
        cRadio.addProperty("$toggle_state_binding_name", "#custom_radio_toggled");
        cRadio.addProperty("$toggle_binding_type", "collection");
        cRadio.addProperty("$toggle_grid_collection_name", "custom_dropdown");
        cRadio.addProperty("$toggle_collection_details_type", "collection_details");
        cRadio.addProperty("$radio_label_text", "#custom_radio_text");
        JsonArray rlb = new JsonArray();
        JsonObject rlbo = new JsonObject();
        rlbo.addProperty("binding_name", "#custom_radio_text");
        rlbo.addProperty("binding_type", "collection");
        rlbo.addProperty("binding_collection_name", "custom_dropdown");
        rlb.add(rlbo);
        JsonObject rld = new JsonObject();
        rld.addProperty("binding_type", "collection_details");
        rlb.add(rld);
        cRadio.add("$radio_label_bindings", rlb);
        root.add("custom_dropdown_radio@settings_common.radio_with_label", cRadio);

        JsonObject cInput = new JsonObject();
        cInput.addProperty("$option_label", "#custom_text");
        cInput.addProperty("$option_place_holder_text", "#custom_placeholder_text");
        cInput.addProperty("$text_edit_box_placeholder_content_binding_name", "$option_place_holder_text");
        cInput.addProperty("$text_edit_box_placeholder_content_binding_type", "collection");
        cInput.addProperty("$text_edit_box_grid_collection_name", "custom_form");
        cInput.addProperty("$max_text_edit_length", 100);
        cInput.addProperty("$text_edit_box_content_binding_type", "collection");
        cInput.addProperty("$text_edit_box_content_binding_name", "#custom_input_text");
        cInput.addProperty("$option_binding_name", "#custom_input_text");
        cInput.addProperty("$text_box_enabled_binding_name", "#custom_input_enabled");
        cInput.addProperty("$text_box_name", "custom_input");
        cInput.add("$label_bindings", customTextBind.deepCopy());
        root.add("custom_input@settings_common.option_text_edit", cInput);
    }

    // ---- Pure-Java crisp PNG generators (zero missing textures) ----

    private byte[] createRoundedFillPng() throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fill(new RoundRectangle2D.Float(0, 0, 16, 16, 5, 5));
        g.dispose();
        return toPng(img);
    }

    private byte[] createRoundedBorderPng() throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, 15, 15, 5, 5));
        g.dispose();
        return toPng(img);
    }

    private byte[] createCloseIconPng() throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(235, 95, 95));
        g.fill(new RoundRectangle2D.Float(0, 0, 16, 16, 4, 4));
        g.setColor(Color.WHITE);
        g.fillRect(4, 4, 2, 2);
        g.fillRect(6, 6, 4, 4);
        g.fillRect(10, 4, 2, 2);
        g.fillRect(4, 10, 2, 2);
        g.fillRect(10, 10, 2, 2);
        g.dispose();
        return toPng(img);
    }

    private byte[] createPackIconPng() throws IOException {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(24, 30, 42));
        g.fill(new RoundRectangle2D.Float(0, 0, 64, 64, 12, 12));
        g.setColor(new Color(77, 156, 224));
        g.draw(new RoundRectangle2D.Float(2, 2, 60, 60, 10, 10));
        // Staggered 2 - 4 - 2 mini-grid icon
        g.setColor(new Color(54, 130, 196));
        g.fillRoundRect(10, 12, 20, 12, 3, 3);
        g.fillRoundRect(34, 12, 20, 12, 3, 3);
        g.setColor(new Color(82, 163, 122));
        g.fillRoundRect(10, 28, 9, 12, 2, 2);
        g.fillRoundRect(22, 28, 9, 12, 2, 2);
        g.fillRoundRect(33, 28, 9, 12, 2, 2);
        g.fillRoundRect(45, 28, 9, 12, 2, 2);
        g.setColor(new Color(196, 151, 77));
        g.fillRoundRect(10, 44, 20, 10, 3, 3);
        g.fillRoundRect(34, 44, 20, 10, 3, 3);
        g.dispose();
        return toPng(img);
    }

    private byte[] toPng(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private String nineSliceSidecar(int slice, int baseSize) {
        return "{\"nineslice_size\":" + slice + ",\"base_size\":[" + baseSize + "," + baseSize + "]}";
    }

    private void writeUtf8Entry(ZipOutputStream zos, String path, String content) throws IOException {
        writeBytesEntry(zos, path, content.getBytes(StandardCharsets.UTF_8));
    }

    private void writeBytesEntry(ZipOutputStream zos, String path, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(path);
        zos.putNextEntry(entry);
        zos.write(data);
        zos.closeEntry();
    }

    // ---- Persistent meta (UUID + patch version) ----

    private Properties loadMeta() {
        Properties props = new Properties();
        File f = new File(dataFolder, "pack-meta.properties");
        if (f.exists()) {
            try (FileInputStream in = new FileInputStream(f)) {
                props.load(in);
            } catch (IOException ignored) {}
        }
        return props;
    }

    private void saveMeta(Properties props) {
        File f = new File(dataFolder, "pack-meta.properties");
        try (FileOutputStream out = new FileOutputStream(f)) {
            props.store(out, "TouchSmpBedrockUI persistent pack UUIDs & version");
        } catch (IOException ignored) {}
    }

    // ---- JSON helpers ----

    private static JsonObject named(String key, JsonObject value) {
        JsonObject wrap = new JsonObject();
        wrap.add(key, value);
        return wrap;
    }

    private static JsonObject spacerPanel(Object w, Object h) {
        JsonObject p = new JsonObject();
        p.addProperty("type", "panel");
        p.add("size", mixedArr(w, h));
        return p;
    }

    private static JsonObject buttonMapping(String from, String to, String type) {
        JsonObject m = new JsonObject();
        m.addProperty("from_button_id", from);
        m.addProperty("to_button_id", to);
        m.addProperty("mapping_type", type);
        return m;
    }

    private static JsonArray singleBinding(String sourcePropName, String expr, String targetProp) {
        JsonArray arr = new JsonArray();
        JsonObject b1 = new JsonObject();
        b1.addProperty("binding_name", sourcePropName);
        arr.add(b1);
        JsonObject b2 = new JsonObject();
        b2.addProperty("binding_type", "view");
        b2.addProperty("source_property_name", expr);
        b2.addProperty("target_property_name", targetProp);
        arr.add(b2);
        return arr;
    }

    private static JsonArray singlePlainBinding(String name) {
        JsonArray arr = new JsonArray();
        JsonObject b = new JsonObject();
        b.addProperty("binding_name", name);
        arr.add(b);
        return arr;
    }

    private static JsonArray arr(int a, int b) {
        JsonArray j = new JsonArray();
        j.add(a);
        j.add(b);
        return j;
    }

    private static JsonArray arrF(double a, double b, double c) {
        JsonArray j = new JsonArray();
        j.add(round2(a));
        j.add(round2(b));
        j.add(round2(c));
        return j;
    }

    private static JsonArray strArr(String a, String b) {
        JsonArray j = new JsonArray();
        j.add(a);
        j.add(b);
        return j;
    }

    private static JsonArray mixedArr(Object a, Object b) {
        JsonArray j = new JsonArray();
        if (a instanceof Number n) j.add(n);
        else j.add(a.toString());
        if (b instanceof Number n) j.add(n);
        else j.add(b.toString());
        return j;
    }

    private static JsonArray intArray(int[] vals) {
        JsonArray j = new JsonArray();
        for (int v : vals) j.add(v);
        return j;
    }

    private static com.google.gson.JsonPrimitive singleInt(int v) {
        return new com.google.gson.JsonPrimitive(v);
    }

    private static JsonArray hexToRgbArray(String hex) {
        String h = hex == null ? "#2C3242" : hex.trim();
        if (h.startsWith("#")) h = h.substring(1);
        try {
            if (h.length() == 6) {
                int r = Integer.parseInt(h.substring(0, 2), 16);
                int g = Integer.parseInt(h.substring(2, 4), 16);
                int b = Integer.parseInt(h.substring(4, 6), 16);
                return arrF(r / 255.0, g / 255.0, b / 255.0);
            }
        } catch (NumberFormatException ignored) {}
        return arrF(0.17, 0.20, 0.26);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static String sanitizeId(String raw) {
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
    }

    private static boolean isInvalidUuid(String u) {
        if (u == null || u.trim().isEmpty()) return true;
        try {
            UUID.fromString(u.trim());
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private static int parseInt(String s, int def) {
        if (s == null) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double parseDouble(String s, double def) {
        if (s == null) return def;
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
