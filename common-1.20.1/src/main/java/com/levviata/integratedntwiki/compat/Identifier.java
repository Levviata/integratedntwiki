package com.levviata.integratedntwiki.compat;

import net.minecraft.resources.ResourceLocation;

/**
 * 1.20.1 stand-in for the 26.x {@code net.minecraft.resources.Identifier} (the 26.x name of {@code ResourceLocation}).
 * The shared sources only create one with {@link #fromNamespaceAndPath} and hand it to texture APIs, so this is a plain
 * {@link ResourceLocation} (non-final in 1.20.1) with the 26.x factory name. Staging rewrites the shared import to this class.
 */
public final class Identifier extends ResourceLocation {
    private Identifier(String namespace, String path) {
        super(namespace, path);
    }

    public static Identifier fromNamespaceAndPath(String namespace, String path) {
        return new Identifier(namespace, path);
    }
}
