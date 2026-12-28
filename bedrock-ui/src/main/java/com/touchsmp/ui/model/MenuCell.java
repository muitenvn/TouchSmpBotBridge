package com.touchsmp.ui.model;

/**
 * A single cell inside a layout row: either a button reference or an empty spacer.
 */
public record MenuCell(
        boolean spacer,
        String buttonId,
        String widthSpec,
        double weight,
        int height,
        int offsetX,
        int offsetY,
        int iconSize,
        String style,          // "horizontal" or "vertical"
        String bgColor,
        String hoverColor,
        String pressedColor,
        String borderColor,
        double opacity
) {}
