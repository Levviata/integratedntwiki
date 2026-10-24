package net.neoforged.fml;

import net.minecraftforge.fml.common.Loader;

/** Cleanroom 1.12.2 compatibility shim (see common-1.12.2/COMPAT.md): only the {@code isLoaded} query the shared code uses. */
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
