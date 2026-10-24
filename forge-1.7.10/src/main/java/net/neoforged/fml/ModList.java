package net.neoforged.fml;

import cpw.mods.fml.common.Loader;

/** Forge 1.7.10 compatibility shim (see common-1.7.10/COMPAT.md): only the {@code isLoaded} query the shared code uses. */
public final class ModList {
    private static final ModList INSTANCE = new ModList();

    private ModList() {}

    public static ModList get() {
        return INSTANCE;
    }

    public boolean isLoaded(String modId) {
        return Loader.isModLoaded(modId);
    }
}
