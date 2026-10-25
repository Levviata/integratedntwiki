package com.levviata.integratedntwiki.fabric;

import com.levviata.integratedntwiki.shell.desktop.AwtMonitors;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Fabric "preLaunch" entry point: runs before Minecraft's own classes load, so before anything has made AWT read
 * {@code java.awt.headless} (it reads it once and keeps the answer). Without this the desktop window asked for
 * {@code -Djava.awt.headless=false} on Fabric, where the regular client entry point runs too late.
 */
public class AwtPreLaunch implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        AwtMonitors.allowDesktop();
    }
}
