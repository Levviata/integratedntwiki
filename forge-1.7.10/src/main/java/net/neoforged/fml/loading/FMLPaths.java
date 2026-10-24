package net.neoforged.fml.loading;

import java.io.File;
import java.nio.file.Path;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;

/**
 * Forge 1.7.10 compatibility shim (see common-1.7.10/COMPAT.md). Same type and member names as NeoForge's {@code FMLPaths}, so the
 * shared sources that read the game / config directory compile unchanged.
 */
public enum FMLPaths {
    GAMEDIR(() -> Minecraft.getMinecraft().mcDataDir.toPath()),
    CONFIGDIR(() -> new File(Minecraft.getMinecraft().mcDataDir, "config").toPath());

    private final Supplier<Path> path;

    FMLPaths(Supplier<Path> path) {
        this.path = path;
    }

    public Path get() {
        return path.get();
    }
}
