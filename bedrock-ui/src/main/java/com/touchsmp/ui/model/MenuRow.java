package com.touchsmp.ui.model;

import java.util.List;

public record MenuRow(
        int height,
        int gap,
        int padding,
        int offsetX,
        int offsetY,
        String align,      // "center", "left", "right"
        List<MenuCell> cells
) {}
