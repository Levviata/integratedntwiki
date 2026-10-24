package com.levviata.integratedntwiki;

import com.levviata.integratedntwiki.client.WikiEvents;
import com.levviata.integratedntwiki.client.WikiKeys;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import org.slf4j.Logger;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/** Client-only addon: opens the Nuclear Tech wiki article for whatever the player points at. */
@Mod(value = IntegratedNTWiki.MODID, dist = Dist.CLIENT)
public class IntegratedNTWiki {
    public static final String MODID = "integratedntwiki";
    public static final Logger LOGGER = LogUtils.getLogger();

    public IntegratedNTWiki(IEventBus modBus, ModContainer container) {
        com.levviata.integratedntwiki.shell.desktop.AwtMonitors.allowDesktop(); // before any AWT class is touched (pop-out window needs it)
        container.registerConfig(ModConfig.Type.CLIENT, WikiConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener(WikiKeys::register);
        WikiEvents.register();
    }
}
