package com.touchsmp.updater.model;

import java.util.List;

/**
 * Defines one tracked plugin updated from GitHub Releases.
 */
public record UpdateTarget(
        String name,
        boolean enabled,
        String repo,
        String tagPrefix,
        String assetPrefix,
        String assetSuffix,
        List<ExtraAsset> extraAssets
) {
    public record ExtraAsset(String name, String dest, String type) {}
}
