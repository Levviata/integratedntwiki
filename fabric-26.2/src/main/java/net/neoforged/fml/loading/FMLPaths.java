package net.neoforged.fml.loading;

import java.nio.file.Path;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Fabric-target compatibility shim (see fabric-26.2/COMPAT.md). Same type and member names as NeoForge's
 * {@code FMLPaths}, so the shared sources that read the game / config directory compile unchanged.
 */
public enum FMLPaths {
    GAMEDIR(() -> FabricLoader.getInstance().getGameDir()),
    CONFIGDIR(() -> FabricLoader.getInstance().getConfigDir());

    private final Supplier<Path> path;

    FMLPaths(Supplier<Path> path) {
        this.path = path;
    }

    public Path get() {
        return path.get();
    }
}
