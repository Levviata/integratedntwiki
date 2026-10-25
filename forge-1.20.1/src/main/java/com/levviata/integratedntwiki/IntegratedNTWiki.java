package com.levviata.integratedntwiki;

import com.levviata.integratedntwiki.client.WikiEvents;
import com.levviata.integratedntwiki.client.WikiKeys;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.forge.ForgeEventBridge;
import com.levviata.integratedntwiki.shell.desktop.AwtMonitors;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Forge 1.20.1 entry point (client only: mods.toml sets clientSideOnly). Replaces the NeoForge {@code @Mod} class of the
 * same name; everything it wires up is the shared code. The NeoForge-only parts (config screen factory, dist-restricted
 * {@code @Mod}, NeoForge event bus) are replaced by their Forge 1.20.1 equivalents.
 */
@Mod(IntegratedNTWiki.MODID)
public class IntegratedNTWiki {
    public static final String MODID = "integratedntwiki";
    public static final Logger LOGGER = LogUtils.getLogger();

    public IntegratedNTWiki(FMLJavaModLoadingContext context) {
        AwtMonitors.allowDesktop(); // before any AWT class is touched: the desktop window needs a non-headless AWT
        // -> config/integratedntwiki-client.toml, the same file name as on NeoForge
        context.registerConfig(ModConfig.Type.CLIENT, WikiConfig.SPEC);
        context.getModEventBus().addListener(WikiKeys::register);
        WikiEvents.register();
        ForgeEventBridge.install();
    }
}
