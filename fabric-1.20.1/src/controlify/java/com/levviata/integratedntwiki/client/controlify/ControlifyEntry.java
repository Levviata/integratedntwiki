package com.levviata.integratedntwiki.client.controlify;

import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.entrypoint.ControlifyEntrypoint;

/**
 * The Controlify entrypoint for Controlify 2.x (Fabric 1.20.1, the only line Controlify has for that version): its methods take the
 * {@link ControlifyApi} itself instead of the context objects of 3.x. Same name as the shared {@code ControlifyEntry} in
 * {@code src/controlify}, which {@code fabric-1.20.1/build.gradle} leaves out; all behaviour is {@link ControlifyIntegration}.
 */
public final class ControlifyEntry implements ControlifyEntrypoint {
    @Override
    public void onControlifyPreInit(ControlifyApi controlify) {
        new ControlifyIntegration().register();
    }

    @Override
    public void onControllersDiscovered(ControlifyApi controlify) {}
}
