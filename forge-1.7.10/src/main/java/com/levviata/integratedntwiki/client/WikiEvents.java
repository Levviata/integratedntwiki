package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.wiki.WikiCookies;
import com.levviata.integratedntwiki.browser.UrlInput;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.client.screen.WikiScreen;
import com.levviata.integratedntwiki.compat.GLFW;
import com.levviata.integratedntwiki.compat.KeyEvent;
import com.levviata.integratedntwiki.compat.KeyMapping;
import com.levviata.integratedntwiki.compat.Minecraft;
import com.levviata.integratedntwiki.compat.Screen;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.desktop.DesktopShell;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import com.levviata.integratedntwiki.mcef.MCEF;
import com.levviata.integratedntwiki.shell.PadDiagnosticKeys;
import com.levviata.integratedntwiki.wiki.WikiSession;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import java.lang.reflect.Field;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;

/**
 * Turns key presses (in-game or inside any screen) into wiki lookups (Forge 1.7.10 version of the shared class: the same flow, driven
 * by FML's tick / render / key-input events). 1.7.10 has no keyboard event for screens, so a key press over a screen is detected by
 * polling the chord keys once per frame (a press shorter than a frame can be missed, and the screen still receives the key: see
 * COMPAT.md). Text-box detection reads the screen's {@link GuiTextField} fields (and NEI's search field), since 1.7.10 screens have
 * no focus tree.
 */
public final class WikiEvents {
    private static final WikiEvents INSTANCE = new WikiEvents();

    private WikiEvents() {}

    public static void register() {
        WikiCookies.relocateLegacyFile(); // a cookie file left in config/ moves to the user's data folder now, not at the next login
        KeyBindTooltips.register(); // tooltips on the Controls screen
        FMLCommonHandler.instance().bus().register(INSTANCE);
        MinecraftForge.EVENT_BUS.register(new Overlay()); // Phase 7 diagnostics overlay
    }

    private static boolean prewarmed;

    /** Keeps the desktop window's browser running every frame, runs queued game-thread tasks, and watches the chord keys over screens. */
    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft.drain();
        DesktopShell.tick();
        pollScreenKeys();
        pollDiagnosticKeys();
        PadRuntime.frame(); // Phase 7: the controller driver, once per rendered frame
    }

    /** Phase 7: the overlay of the opt-in keyboard simulation of a controller (NeoForge: ScreenEvent.Render.Foreground). Forge's GUI events are on its own bus. */
    public static final class Overlay {
        @SubscribeEvent
        public void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
            PadDiagnostics.render(Screen.wrap(event.gui), new com.levviata.integratedntwiki.compat.GuiGraphicsExtractor());
        }
    }

    private static final int[] DIAGNOSTIC_KEYS = diagnosticKeys();
    private final Set<Integer> diagDown = new HashSet<>();

    private static int[] diagnosticKeys() {
        Set<Integer> keys = new java.util.LinkedHashSet<>(PadDiagnosticKeys.BUTTONS.keySet());
        for (int k : new int[]{PadDiagnosticKeys.K_W, PadDiagnosticKeys.K_A, PadDiagnosticKeys.K_S, PadDiagnosticKeys.K_D, PadDiagnosticKeys.K_I,
                PadDiagnosticKeys.K_J, PadDiagnosticKeys.K_K, PadDiagnosticKeys.K_L, PadDiagnosticKeys.K_H, PadDiagnosticKeys.K_P}) keys.add(k);
        int[] out = new int[keys.size()];
        int i = 0;
        for (int k : keys) out[i++] = k;
        return out;
    }

    /**
     * Phase 7 diagnostics: 1.7.10 has no keyboard event for screens, so the simulated controller's keys are polled once per frame
     * (edges only), like the chord keys above. Unlike the other targets the key also reaches the page, since nothing can swallow it here.
     */
    private void pollDiagnosticKeys() {
        GuiScreen gui = net.minecraft.client.Minecraft.getMinecraft().currentScreen;
        if (!(gui instanceof ChromiumProofScreen)) {
            for (int glfw : diagDown) PadRuntime.keys().key(glfw, false); // the window closed with keys held: let go of them
            diagDown.clear();
            return;
        }
        Screen screen = Screen.wrap(gui);
        int mods = GLFW.heldModifiers();
        for (int glfw : DIAGNOSTIC_KEYS) {
            int code = GLFW.toLwjgl(glfw);
            if (code == 0) continue;
            boolean now = Keyboard.isKeyDown(code);
            if (now && diagDown.add(glfw)) PadDiagnostics.key(screen, glfw, mods, true);
            else if (!now && diagDown.remove(glfw)) PadDiagnostics.key(screen, glfw, mods, false);
        }
    }

    /** In-game key presses (1.7.10 posts this only while no screen is open). */
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent()) KeyMapping.onKey(Keyboard.getEventKey());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        Minecraft.drain();
        if (!prewarmed) { // once, on the first tick after the game is up
            prewarmed = true;
            if (WikiConfig.PREWARM.get()) MCEF.prewarm();
        }
        DesktopShell.tick(); // also from the tick, so the desktop window keeps running if the game stops rendering (minimized)
        net.minecraft.client.Minecraft real = net.minecraft.client.Minecraft.getMinecraft();
        GuiScreen current = real.currentScreen;
        // Phase 7: the controller's launcher + lookup buttons: like H, what is hovered in a menu or aimed at in game, else the wiki home page
        if (PadRuntime.takeLookup() && !(current instanceof WikiScreen) && !(current instanceof ChromiumProofScreen) && (current != null || real.thePlayer != null)) {
            DesktopShell.dockForLookup(); // in the game window, never in a native one: that would take the focus from the game
            open(current == null ? null : Screen.wrap(current), SearchMode.NORMAL);
        }
        if (real.thePlayer == null || real.currentScreen != null) return;
        while (WikiKeys.OPEN_CHROMIUM_TEST.consumeClick()) ChromiumProofScreen.open(mc);
        if (WikiKeys.consume(WikiKeys.OPEN_CONTROL_LIST)) ChromiumProofScreen.openControls(mc, null);
        if (WikiKeys.consume(WikiKeys.OPEN_DESKTOP_SHELL)) DesktopShell.launch();
        SearchMode mode = WikiKeys.consumeInGame();
        if (mode != null) open(null, mode);
    }

    private final Set<Integer> down = new HashSet<>();

    /** Rising edges of the chord keys while a screen is open, as the key presses the other targets get from a keyboard event. */
    private void pollScreenKeys() {
        GuiScreen gui = net.minecraft.client.Minecraft.getMinecraft().currentScreen;
        if (gui == null) {
            down.clear();
            return;
        }
        for (int code : KeyMapping.trackedKeys()) {
            boolean now = Keyboard.isKeyDown(code);
            if (now && down.add(code)) onScreenKey(gui, code);
            else if (!now) down.remove(code);
        }
    }

    private void onScreenKey(GuiScreen gui, int lwjglKey) {
        if (gui instanceof WikiScreen || gui instanceof ChromiumProofScreen || typing(gui)) return;
        Screen screen = Screen.wrap(gui);
        KeyEvent key = new KeyEvent(GLFW.fromLwjgl(lwjglKey), lwjglKey, GLFW.heldModifiers());
        if (WikiKeys.pressed(WikiKeys.OPEN_CONTROL_LIST, key)) { // the controls key map over any other screen
            ChromiumProofScreen.openControls(Minecraft.getInstance(), screen);
            return;
        }
        if (WikiKeys.pressed(WikiKeys.OPEN_DESKTOP_SHELL, key)) { // the desktop window, from any screen
            DesktopShell.launch();
            return;
        }
        if (WikiKeys.pressed(WikiKeys.OPEN_CHROMIUM_TEST, key)) { // F9 over any other screen: the window floats over it
            ChromiumProofScreen.openOverlay(Minecraft.getInstance(), screen);
            return;
        }
        SearchMode mode = WikiKeys.press(key);
        if (mode != null) open(screen, mode);
    }

    private static boolean typing(GuiScreen screen) {
        return textInput(screen) || WikiTargets.neiTyping();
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
                        // access denied: that box cannot be inspected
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
