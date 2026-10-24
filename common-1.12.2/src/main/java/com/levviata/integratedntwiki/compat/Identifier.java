package com.levviata.integratedntwiki.compat;

import net.minecraft.util.ResourceLocation;

/** Stand-in for the 26.x {@code Identifier} (the 26.x name of {@code ResourceLocation}); a plain 1.12.2 {@code ResourceLocation}. */
public final class Identifier extends ResourceLocation {
    private Identifier(String namespace, String path) {
        super(namespace, path);
    }

    public static Identifier fromNamespaceAndPath(String namespace, String path) {
        return new Identifier(namespace, path);
    }
}
