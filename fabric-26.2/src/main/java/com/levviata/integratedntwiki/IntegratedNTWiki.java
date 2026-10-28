package com.levviata.integratedntwiki;

import com.levviata.integratedntwiki.client.WikiEvents;
import com.levviata.integratedntwiki.client.WikiKeys;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.shell.desktop.AwtMonitors;
import com.levviata.integratedntwiki.fabric.EventBridge;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.ClientModInitializer;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

/**
 * Fabric entry point (client only). Replaces the NeoForge {@code @Mod} class of the same name; everything it wires up
 * is the shared code. The NeoForge-only parts (config registration + config screen factory, mod-bus key registration)
 * are replaced by their Fabric equivalents below.
 */
public class IntegratedNTWiki implements ClientModInitializer {
    public static final String MODID = "integratedntwiki";
    public static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void onInitializeClient() {
        AwtMonitors.allowDesktop(); // no-op when AwtPreLaunch already did it; the desktop window needs a non-headless AWT
        // NeoForge: container.registerConfig(ModConfig.Type.CLIENT, SPEC) -> config/integratedntwiki-client.toml
        WikiConfig.SPEC.bindAndLoad(FMLPaths.CONFIGDIR.get().resolve(MODID + "-client.toml"));
        WikiKeys.register();
        WikiEvents.register();
        // The NeoForge entry closes Chromium and the desktop window on ClientStoppingEvent; Fabric's equivalent (the exit watch in DesktopShell is the backstop)
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            try {
                com.levviata.integratedntwiki.mcef.MCEF.shutdown();
            } catch (RuntimeException | Error t) {
                LOGGER.warn("Closing Chromium at game exit failed: {}", t.toString());
            }
        });
        EventBridge.install();
    }
}
