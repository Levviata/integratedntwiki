package com.levviata.integratedntwiki;

import com.levviata.integratedntwiki.client.WikiEvents;
import com.levviata.integratedntwiki.client.WikiKeys;
import com.levviata.integratedntwiki.config.WikiConfig;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.neoforged.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Cleanroom 1.12.2 entry point (client only). Replaces the NeoForge {@code @Mod} class of the same name; everything it wires up is
 * the shared code. NeoForge's config registration and key registration on the mod bus become the calls below.
 */
@Mod(modid = IntegratedNTWiki.MODID, name = "@{MOD_NAME}", version = "@{MOD_VERSION}", clientSideOnly = true)
public class IntegratedNTWiki {
    public static final String MODID = "integratedntwiki";
    public static final Logger LOGGER = LogManager.getLogger("IntegratedNTWiki");

    public IntegratedNTWiki() {
        com.levviata.integratedntwiki.shell.desktop.AwtMonitors.allowDesktop(); // before any AWT class is touched (pop-out window needs it)
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        // NeoForge: container.registerConfig(ModConfig.Type.CLIENT, SPEC) -> config/integratedntwiki-client.toml
        WikiConfig.SPEC.bindAndLoad(FMLPaths.CONFIGDIR.get().resolve(MODID + "-client.toml"));
        WikiKeys.register();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        WikiEvents.register();
    }
}
