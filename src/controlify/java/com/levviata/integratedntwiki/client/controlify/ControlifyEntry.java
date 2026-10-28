package com.levviata.integratedntwiki.client.controlify;

import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.entrypoint.ControlifyEntrypoint;
import dev.isxander.controlify.api.entrypoint.InitContext;
import dev.isxander.controlify.api.entrypoint.PreInitContext;

/**
 * The Controlify entrypoint for Controlify 3.x (Minecraft 26.x and the 1.21.1 long-term-support line): its methods take context objects.
 * Controlify 2.x (Fabric 1.20.1) has a different entrypoint signature, so that target compiles its own {@code ControlifyEntry} of the same
 * name from {@code fabric-1.20.1/src/controlify}; everything else is {@link ControlifyIntegration}. Found by Controlify through the service
 * file (NeoForge) or the {@code controlify} entrypoint of {@code fabric.mod.json} (Fabric); it must be listed in only one of them, or
 * Controlify (which reads both) would create it twice.
 */
public final class ControlifyEntry implements ControlifyEntrypoint {
    @Override
    public void onControlifyPreInit(PreInitContext context) {
        new ControlifyIntegration().register();
    }

    @Override
    public void onControlifyInit(InitContext context) {}

    @Override
    public void onControllersDiscovered(ControlifyApi controlify) {}
}
