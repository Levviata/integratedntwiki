package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.wiki.WikiCookies;
import com.levviata.integratedntwiki.browser.UrlInput;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.client.jei.JeiHover;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.mcef.MCEF;
import com.levviata.integratedntwiki.wiki.WikiSession;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.network.chat.Component;
import com.levviata.integratedntwiki.client.screen.WikiScreen;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import com.levviata.integratedntwiki.desktop.DesktopShell;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Turns key presses (in-game or inside any screen) into wiki lookups. */
public final class WikiEvents {
    private WikiEvents() {}

    public static void register() {
        WikiCookies.relocateLegacyFile(); // a cookie file left in config/ moves to the user's data folder now, not at the next login
        NeoForge.EVENT_BUS.addListener(WikiEvents::onScreenKey);
        NeoForge.EVENT_BUS.addListener(WikiEvents::onTick);
        NeoForge.EVENT_BUS.addListener(WikiEvents::onFrame);
    }

    /** Keeps the desktop window's browser running every frame (and the F9 hotkey served) while no Minecraft screen does. */
    private static void onFrame(RenderFrameEvent.Pre event) {
        DesktopShell.tick();
        PadRuntime.frame(); // Phase 7: controller input for the browser window
    }

    private static boolean prewarmed;

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!prewarmed) { // once, on the first tick after the game is up
            prewarmed = true;
            if (WikiConfig.PREWARM.get()) MCEF.prewarm();
            checkControlifyIntegration();
        }
        DesktopShell.tick(); // also from the tick, so the desktop window keeps running if the game stops rendering (minimized)
        Screen current = mc.gui.screen(); // read once (the staged older targets count this call)
        // the controller opened the desktop window and the game paused itself because its window lost the focus: back to the game
        if (current != null && DesktopShell.padLaunchRecent() && current.getClass().getSimpleName().equals("PauseScreen")) current.onClose();
        if (PadRuntime.takeLookup()) padLookup(mc, current); // Phase 7: the controller's launcher + lookup buttons, in game or over a menu
        if (mc.player == null || current != null) return;
        while (WikiKeys.OPEN_CHROMIUM_TEST.consumeClick()) ChromiumProofScreen.open(mc);
        if (WikiKeys.consume(WikiKeys.OPEN_CONTROL_LIST)) ChromiumProofScreen.openControls(mc, null);
        if (WikiKeys.consume(WikiKeys.OPEN_DESKTOP_SHELL)) DesktopShell.launch();
        SearchMode mode = WikiKeys.consumeInGame();
        if (mode != null) open(null, mode);
    }

    /** The controller's wiki lookup: like H, what is hovered in a menu or aimed at in game; with nothing there, the wiki home page. */
    private static void padLookup(Minecraft mc, Screen current) {
        if (current instanceof WikiScreen || current instanceof ChromiumProofScreen) return; // the browser has its own use for the buttons
        if (current == null && mc.player == null) return;
        DesktopShell.dockForLookup(); // in the game window, never in a native one: that would take the focus from Minecraft
        open(current, SearchMode.NORMAL);
    }

    /**
     * Controlify loads this mod's integration (only the NeoForge 26.2 build has one) during its own start-up, before the first tick.
     * If it did not, both mods would handle the controller in the browser window: say so once instead of failing silently.
     */
    private static void checkControlifyIntegration() {
        if (!ModList.get().isLoaded("controlify")) return;
        String peer = com.levviata.integratedntwiki.shell.PadCoexistence.peerName();
        if (peer != null) {
            com.levviata.integratedntwiki.WikiLog.info("{} integration active: this mod drives the browser window while its controller support is on, {} while it is off", peer, peer);
            return;
        }
        try {
            Class.forName("com.levviata.integratedntwiki.client.controlify.ControlifyIntegration", false, WikiEvents.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return; // this build has no Controlify integration
        }
        com.levviata.integratedntwiki.WikiLog.warn("Controlify is installed but did not load this mod's Controlify integration: controller input in the browser window may be handled twice");
    }

    private static void onScreenKey(ScreenEvent.KeyPressed.Pre event) {
        Screen screen = event.getScreen();
        if (screen instanceof WikiScreen || screen instanceof ChromiumProofScreen || typing(screen)) return;
        if (WikiKeys.pressed(WikiKeys.OPEN_CONTROL_LIST, event.getKeyEvent())) { // the controls key map over any other screen
            event.setCanceled(true);
            ChromiumProofScreen.openControls(Minecraft.getInstance(), screen);
            return;
        }
        if (WikiKeys.pressed(WikiKeys.OPEN_DESKTOP_SHELL, event.getKeyEvent())) { // the desktop window, from any screen
            event.setCanceled(true);
            DesktopShell.launch();
            return;
        }
        if (WikiKeys.pressed(WikiKeys.OPEN_CHROMIUM_TEST, event.getKeyEvent())) { // F9 over any other screen: the window floats over it
            event.setCanceled(true);
            ChromiumProofScreen.openOverlay(Minecraft.getInstance(), screen);
            return;
        }
        SearchMode mode = WikiKeys.press(event.getKeyEvent());
        if (mode == null) return;
        event.setCanceled(true);
        open(screen, mode);
    }

    private static boolean typing(Screen screen) {
        if (screen.getFocused() instanceof EditBox box && box.isFocused()) return true;
        if (textInput(screen)) return true;
        return ModList.get().isLoaded("jei") && JeiHover.typing();
    }

    /**
     * Text boxes that are not a focused {@code EditBox}, and the Key Binds screen: the sign and book editors (they type through their own text helper, and
     * a letter bound to a lookup key would otherwise start a lookup), multi-line boxes, and an EditBox nested in a container.
     * Matched by class name so one rule serves every Minecraft version this mod builds for.
     */
    private static boolean textInput(Screen screen) {
        for (Class<?> c = screen.getClass(); c != null; c = c.getSuperclass()) {
            String n = c.getSimpleName();
            // KeyBindsScreen: the next key pressed there becomes the new binding, so a lookup key must not also fire
            if (n.contains("SignEditScreen") || n.contains("BookEditScreen") || n.equals("KeyBindsScreen")) return true;
        }
        Object focused = screen.getFocused();
        for (int depth = 0; focused != null && depth < 8; depth++) {
            for (Class<?> c = focused.getClass(); c != null; c = c.getSuperclass()) {
                String n = c.getSimpleName();
                if (n.endsWith("EditBox") || n.contains("TextField")) {
                    return !(focused instanceof net.minecraft.client.gui.components.events.GuiEventListener l) || l.isFocused();
                }
            }
            focused = focused instanceof net.minecraft.client.gui.components.events.ContainerEventHandler h ? h.getFocused() : null;
        }
        return false;
    }

    private static volatile boolean resolving;

    /**
     * Finds what is hovered (in a screen) or in the crosshair (in-game, within the mode's own reach) and shows its
     * article in the integrated Chromium browser. The article name is resolved through the MediaWiki API first, so
     * the display-name / mapped-article fallback of the old H key still applies.
     */
    private static void open(Screen parent, SearchMode mode) {
        Minecraft mc = Minecraft.getInstance();
        Optional<WikiTarget> target = parent != null ? WikiTargets.hovered(parent) : WikiTargets.lookedAt(mode);
        if (MCEF.state() == MCEF.State.FAILED) { // Chromium could not start: the old native screen still works
            WikiScreen.open(parent, target.orElse(null), mode.liquid() ? "Nothing liquid to look up here" : "Nothing to look up here");
            return;
        }
        if (target.isEmpty()) {
            String key = mode.liquid() ? "integratedntwiki.search.nothingLiquid" : "integratedntwiki.search.nothing";
            ChromiumProofScreen.open(mc, parent, WikiUrls.HOME_URL, Component.translatable(key).getString());
            return;
        }
        if (resolving) return;
        resolving = true;
        List<String> names = target.get().candidates();
        WikiSession.INSTANCE.load(names).whenComplete((article, failure) -> mc.execute(() -> {
            resolving = false;
            String url = failure == null
                    ? WikiUrls.HOME_URL + "wiki/" + UrlInput.encodeTitle(article.title())
                    : UrlInput.SEARCH_URL + URLEncoder.encode(names.get(0), StandardCharsets.UTF_8);
            Screen now = mc.gui.screen();
            ChromiumProofScreen.open(mc, now instanceof ChromiumProofScreen ? parent : now, url, null);
        }));
    }
}
