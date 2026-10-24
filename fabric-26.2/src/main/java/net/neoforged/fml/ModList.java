package net.neoforged.fml;

import net.fabricmc.loader.api.FabricLoader;

/** Fabric-target compatibility shim (see fabric-26.2/COMPAT.md): only the {@code isLoaded} query the shared code uses. */
public final class ModList {
    private static final ModList INSTANCE = new ModList();

    private ModList() {}

    public static ModList get() {
        return INSTANCE;
    }

    public boolean isLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }
}
