package net.neoforged.fml.loading;

import java.nio.file.Path;
import java.util.function.Supplier;
import net.minecraftforge.fml.common.Loader;

/**
 * Cleanroom 1.12.2 compatibility shim (see common-1.12.2/COMPAT.md). Same type and member names as NeoForge's {@code FMLPaths},
 * so the shared sources that read the game / config directory compile unchanged.
 */
public enum FMLPaths {
    GAMEDIR(() -> Loader.instance().getConfigDir().getParentFile().toPath()),
    CONFIGDIR(() -> Loader.instance().getConfigDir().toPath());

    private final Supplier<Path> path;

    FMLPaths(Supplier<Path> path) {
        this.path = path;
    }

    public Path get() {
        return path.get();
    }
}
