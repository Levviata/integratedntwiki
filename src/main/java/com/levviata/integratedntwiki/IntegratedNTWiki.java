package com.levviata.integratedntwiki;

import com.levviata.integratedntwiki.client.WikiEvents;
import com.levviata.integratedntwiki.client.WikiKeys;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.shell.desktop.AwtDiagnostics;
import com.levviata.integratedntwiki.shell.desktop.AwtMonitors;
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
        // Read-only facts first (no AWT class is loaded by them), then the override, then AWT's answer: see AwtDiagnostics.
        String launch = AwtDiagnostics.launchArgument(AwtDiagnostics.jvmArguments());
        String atConstructor = System.getProperty(AwtDiagnostics.PROPERTY);
        AwtMonitors.allowDesktop(); // before any AWT class is touched (pop-out window needs it)
        AwtDiagnostics.Report awt = AwtDiagnostics.report(launch, atConstructor, System.getProperty(AwtDiagnostics.PROPERTY),
                AwtMonitors.available(), AwtDiagnostics.isMac());
        if (awt.problem()) WikiLog.warn("{}", awt.text());
        else WikiLog.info("{}", awt.text());
        container.registerConfig(ModConfig.Type.CLIENT, WikiConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener(WikiKeys::register);
        WikiEvents.register();
        // Close the desktop window and Chromium when the game starts stopping. They used to be closed only by a JVM shutdown hook, but an open
        // AWT window keeps the JVM alive, so the hook never ran and the game process (with the pop-out window) stayed up after the game closed.
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent e) -> {
            try {
                com.levviata.integratedntwiki.mcef.MCEF.shutdown();
            } catch (RuntimeException | Error t) {
                WikiLog.warn("Closing Chromium at game exit failed: {}", t.toString());
            }
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Render.Foreground e) -> // 26.x posts Foreground, not Post, for screens
                com.levviata.integratedntwiki.client.KeyBindTooltips.render(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));
        // Phase 7: the opt-in keyboard simulation of a controller and its overlay (only active while the controllerDiagnostics option is on)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre e) -> {
            if (com.levviata.integratedntwiki.client.PadDiagnostics.key(e.getScreen(), e.getKeyEvent().key(), e.getKeyEvent().modifiers(), true)) e.setCanceled(true);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.KeyReleased.Pre e) -> {
            if (com.levviata.integratedntwiki.client.PadDiagnostics.key(e.getScreen(), e.getKeyEvent().key(), e.getKeyEvent().modifiers(), false)) e.setCanceled(true);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Render.Foreground e) ->
                com.levviata.integratedntwiki.client.PadDiagnostics.render(e.getScreen(), e.getGuiGraphics()));
    }
}
