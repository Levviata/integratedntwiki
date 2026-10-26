package com.levviata.integratedntwiki;

import com.levviata.integratedntwiki.client.WikiEvents;
import com.levviata.integratedntwiki.client.WikiKeys;
import com.levviata.integratedntwiki.config.WikiConfig;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import net.neoforged.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Forge 1.7.10 entry point (client only: {@code acceptableRemoteVersions = "*"} lets servers without the mod accept the client).
 * Replaces the NeoForge {@code @Mod} class of the same name; everything it wires up is the shared code.
 */
@Mod(modid = IntegratedNTWiki.MODID, name = "IntegratedNTWiki", version = Tags.VERSION, acceptableRemoteVersions = "*")
public class IntegratedNTWiki {
    public static final String MODID = "integratedntwiki";
    public static final Logger LOGGER = LogManager.getLogger("IntegratedNTWiki");

    public IntegratedNTWiki() {
        if (!cpw.mods.fml.common.FMLCommonHandler.instance().getSide().isClient()) return;
        com.levviata.integratedntwiki.shell.desktop.AwtMonitors.allowDesktop(); // before any AWT class is touched (pop-out window needs it)
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        if (!event.getSide().isClient()) return; // 1.7.10 has no client-only @Mod flag: on a dedicated server the mod does nothing
        // NeoForge: container.registerConfig(ModConfig.Type.CLIENT, SPEC) -> config/integratedntwiki-client.toml
        WikiConfig.SPEC.bindAndLoad(FMLPaths.CONFIGDIR.get().resolve(MODID + "-client.toml"));
        WikiKeys.register();
        com.levviata.integratedntwiki.compat.SystemClasspath.addModJar(); // java-cef's native finds org.lwjgl.glfw.GLFW (inside this jar) from the system class loader
    }

    /**
     * Chromium's start-up takes seconds on the thread that renders: here it happens behind the loading bar, where a pause is not
     * noticed, instead of freezing the title screen after it (or the first F9). Skipped when prewarming is off in the config.
     */
    @Mod.EventHandler
    public void postInit(cpw.mods.fml.common.event.FMLPostInitializationEvent event) {
        if (!event.getSide().isClient() || !WikiConfig.PREWARM.get()) return;
        try {
            com.levviata.integratedntwiki.mcef.MCEF.prewarmNow(8000);
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Chromium could not be started during loading (it starts when the browser is opened): " + e);
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (!event.getSide().isClient()) return;
        WikiEvents.register();
    }
}
