package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.wiki.WikiCookies;
import com.levviata.integratedntwiki.browser.UrlInput;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.client.jei.JeiHover;
import com.levviata.integratedntwiki.client.screen.WikiScreen;
import com.levviata.integratedntwiki.compat.GLFW;
import com.levviata.integratedntwiki.compat.KeyEvent;
import com.levviata.integratedntwiki.compat.Minecraft;
import com.levviata.integratedntwiki.compat.Screen;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.desktop.DesktopShell;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import com.levviata.integratedntwiki.mcef.MCEF;
import com.levviata.integratedntwiki.wiki.WikiSession;
import java.lang.reflect.Field;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

/**
 * Turns key presses (in-game or inside any screen) into wiki lookups (Cleanroom 1.12.2 version of the shared class: the same
 * flow, driven by Forge's tick / render / GUI-keyboard events; text-box detection reads the screen's {@link GuiTextField} fields,
 * since 1.12.2 screens have no focus tree).
 */
public final class WikiEvents {
    private static final WikiEvents INSTANCE = new WikiEvents();

    private WikiEvents() {}

    public static void register() {
        WikiCookies.relocateLegacyFile(); // a cookie file left in config/ moves to the user's data folder now, not at the next login
        KeyBindTooltips.register(); // tooltips on the Controls screen
        MinecraftForge.EVENT_BUS.register(INSTANCE);
    }

    /** Keeps the desktop window's browser running every frame (and the F9 hotkey served) while no Minecraft screen does. */
    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        DesktopShell.tick();
        PadRuntime.frame(); // Phase 7: the controller driver, once per rendered frame
    }

    /** Phase 7: the opt-in keyboard simulation of a controller's overlay, drawn over the browser window (NeoForge: ScreenEvent.Render.Foreground). */
    @SubscribeEvent
    public void onScreenDrawn(GuiScreenEvent.DrawScreenEvent.Post event) {
        PadDiagnostics.render(Screen.wrap(event.getGui()), new com.levviata.integratedntwiki.compat.GuiGraphicsExtractor());
    }

    private static boolean prewarmed;

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (!prewarmed) { // once, on the first tick after the game is up
            prewarmed = true;
            if (WikiConfig.PREWARM.get()) MCEF.prewarm();
        }
        DesktopShell.tick(); // also from the tick, so the desktop window keeps running if the game stops rendering (minimized)
        net.minecraft.client.Minecraft real = net.minecraft.client.Minecraft.getMinecraft();
        GuiScreen current = real.currentScreen;
        // Phase 7: the controller's launcher + lookup buttons: like H, what is hovered in a menu or aimed at in game, else the wiki home page
        if (PadRuntime.takeLookup() && !(current instanceof WikiScreen) && !(current instanceof ChromiumProofScreen) && (current != null || real.player != null)) {
            DesktopShell.dockForLookup(); // in the game window, never in a native one: that would take the focus from the game
            open(current == null ? null : Screen.wrap(current), SearchMode.NORMAL);
        }
        if (real.player == null || real.currentScreen != null) return;
        while (WikiKeys.OPEN_CHROMIUM_TEST.consumeClick()) ChromiumProofScreen.open(mc);
        if (WikiKeys.consume(WikiKeys.OPEN_CONTROL_LIST)) ChromiumProofScreen.openControls(mc, null);
        if (WikiKeys.consume(WikiKeys.OPEN_DESKTOP_SHELL)) DesktopShell.launch();
        SearchMode mode = WikiKeys.consumeInGame();
        if (mode != null) open(null, mode);
    }

    @SubscribeEvent
    public void onScreenKey(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        GuiScreen gui = event.getGui();
        // Phase 7: the keyboard simulation of a controller (only while controllerDiagnostics is on and a browser window is open); releases matter too
        if (PadDiagnostics.key(Screen.wrap(gui), GLFW.fromLwjgl(Keyboard.getEventKey()), GLFW.heldModifiers(), Keyboard.getEventKeyState())) {
            event.setCanceled(true);
            return;
        }
        if (!Keyboard.getEventKeyState()) return;
        if (gui instanceof WikiScreen || gui instanceof ChromiumProofScreen || typing(gui)) return;
        Screen screen = Screen.wrap(gui);
        KeyEvent key = new KeyEvent(GLFW.fromLwjgl(Keyboard.getEventKey()), Keyboard.getEventKey(), GLFW.heldModifiers());
        if (WikiKeys.pressed(WikiKeys.OPEN_CONTROL_LIST, key)) { // the controls key map over any other screen
            event.setCanceled(true);
            ChromiumProofScreen.openControls(Minecraft.getInstance(), screen);
            return;
        }
        if (WikiKeys.pressed(WikiKeys.OPEN_DESKTOP_SHELL, key)) { // the desktop window, from any screen
            event.setCanceled(true);
            DesktopShell.launch();
            return;
        }
        if (WikiKeys.pressed(WikiKeys.OPEN_CHROMIUM_TEST, key)) { // F9 over any other screen: the window floats over it
            event.setCanceled(true);
            ChromiumProofScreen.openOverlay(Minecraft.getInstance(), screen);
            return;
        }
        SearchMode mode = WikiKeys.press(key);
        if (mode == null) return;
        event.setCanceled(true);
        open(screen, mode);
    }

    private static boolean typing(GuiScreen screen) {
        if (textInput(screen)) return true;
        return Loader.isModLoaded("jei") && JeiHover.typing();
    }

    private static final Map<Class<?>, List<Field>> TEXT_FIELDS = new ConcurrentHashMap<>();

    /**
     * A focused text box on the screen: any {@link GuiTextField} field of the screen (searched up its class chain), plus the sign and
     * book editors, which type through their own helpers. A letter bound to a lookup key would otherwise start a lookup.
     */
    private static boolean textInput(GuiScreen screen) {
        for (Class<?> c = screen.getClass(); c != null; c = c.getSuperclass()) {
            String n = c.getSimpleName();
            if (n.contains("GuiEditSign") || n.contains("GuiScreenBook") || n.contains("SignEdit") || n.contains("BookEdit") || n.equals("GuiControls")) return true; // GuiControls: the next key pressed becomes the binding
        }
        for (Field f : textFields(screen.getClass())) {
            try {
                if (f.get(screen) instanceof GuiTextField box && box.isFocused()) return true;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // an unreadable field is not a text box we can see: keep looking
            }
        }
        return false;
    }

    private static List<Field> textFields(Class<?> type) {
        return TEXT_FIELDS.computeIfAbsent(type, t -> {
            List<Field> out = new ArrayList<>();
            for (Class<?> c = t; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (!GuiTextField.class.isAssignableFrom(f.getType())) continue;
                    try {
                        f.setAccessible(true);
                        out.add(f);
                    } catch (RuntimeException ignored) {
                        // module access denied: that box cannot be inspected
                    }
                }
            }
            return out;
        });
    }

    private static volatile boolean resolving;

    /** The global search key (Minecraft not the active window): what is aimed at is looked up like H does, and shown in the desktop window. */
    public static void lookupFromBackground() {
        open(null, SearchMode.NORMAL);
    }

    /**
     * Finds what is hovered (in a screen) or in the crosshair (in-game, within the mode's own reach) and shows its article in the
     * integrated Chromium browser. The article name is resolved through the MediaWiki API first, so the display-name /
     * mapped-article fallback of the old H key still applies.
     */
    private static void open(Screen parent, SearchMode mode) {
        Minecraft mc = Minecraft.getInstance();
        Optional<WikiTarget> target = parent != null ? WikiTargets.hovered(innerOf(parent)) : WikiTargets.lookedAt(mode);
        if (MCEF.state() == MCEF.State.FAILED) { // Chromium could not start: the old native screen still works
            WikiScreen.open(parent, target.orElse(null), mode.liquid() ? "Nothing liquid to look up here" : "Nothing to look up here");
            return;
        }
        if (target.isEmpty()) {
            String key = mode.liquid() ? "integratedntwiki.search.nothingLiquid" : "integratedntwiki.search.nothing";
            ChromiumProofScreen.open(mc, parent, WikiUrls.HOME_URL, I18n.format(key));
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

    private static GuiScreen innerOf(Screen screen) {
        return screen instanceof Screen.Foreign f ? f.inner() : screen;
    }
}
