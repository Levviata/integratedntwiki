package com.levviata.integratedntwiki.config;

import com.levviata.integratedntwiki.browser.ExternalBrowser;
import com.levviata.integratedntwiki.client.SearchMode;
import com.levviata.integratedntwiki.shell.PadSettings;
import com.levviata.integratedntwiki.shell.desktop.SnapSettings;
import java.util.List;
import java.util.Locale;
import net.neoforged.neoforge.common.ModConfigSpec;

/** In-game configurable settings (Mods > IntegratedNTWiki > Config). */
public final class WikiConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** Entries formatted as "registry_id=Article name" or "Display name=Article name". */
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MAPPINGS =
            BUILDER.comment(
                            "Maps an item/block/liquid/entity to a wiki article.",
                            "Format: registry_id=Article  (e.g. hbm:ingot_steel=Steel) or Display Name=Article.",
                            "Only used when the display name finds no article.")
                    .defineListAllowEmpty(
                            "mappedObjects", List.of(), () -> "hbm:example=Main Page", WikiConfig::validMapping);

    public static final ModConfigSpec.BooleanValue CACHE_LOGIN_COOKIE =
            BUILDER.comment("Remember the wiki login between sessions.")
                    .define("cacheLoginCookie", true);

    public static final ModConfigSpec.BooleanValue WINDOW_BORDERS =
            BUILDER.comment("Show a basic window border with minimize and close buttons.")
                    .define("windowBorders", false);

    public static final ModConfigSpec.BooleanValue FOCUS_SEARCH_ON_ERROR =
            BUILDER.comment("Focus the search bar when no article is found.")
                    .define("focusSearchOnError", true);

    public static final ModConfigSpec.ConfigValue<String> EXTERNAL_BROWSER_PATH =
            BUILDER.comment(
                            "Program used to open links that leave nucleartech.wiki (they never open inside the integrated browser).",
                            "Web links and mailto: links both go to this program (a mailto: link is handed to it, and it opens its own mail handler).",
                            "xmpp: links always go to the system's XMPP client, never to a browser.",
                            "Empty or missing file: the system default browser / mail program. Default: Microsoft Edge when installed (Windows).")
                    .define("externalBrowserPath", ExternalBrowser.defaultBrowserPath());

    public static final ModConfigSpec.IntValue BROWSER_FPS_MINECRAFT =
            BUILDER.comment(
                            "Most frames per second Chromium may produce for the browser window inside Minecraft (1 to 60; Chromium's own default is 30).",
                            "Each frame costs the game a few milliseconds on its main thread, so a higher value can lower the game's frame rate.",
                            "Only works with MCEF's Chromium build (see nativesSource); the upstream build always uses 30. The wiki is read, not played, so 30 is plenty.")
                    .defineInRange("browserFpsMinecraft", 30, 1, 60);

    public static final ModConfigSpec.IntValue BROWSER_FPS_DESKTOP =
            BUILDER.comment(
                            "Most frames per second Chromium may produce for the browser in its own desktop window (1 to 60; Chromium's own default is 30).",
                            "Cheap compared with the in-game window: the frame is copied by the window system, not the game's renderer.",
                            "Only works with MCEF's Chromium build (see nativesSource). 60 is the most Chromium's off-screen mode allows.")
                    .defineInRange("browserFpsDesktop", 60, 1, 60);

    public static final ModConfigSpec.BooleanValue SMOOTH_SCROLLING =
            BUILDER.comment(
                            "Spread each mouse-wheel notch over several small steps, like Chrome's smooth scrolling.",
                            "Off: one jump per notch, so the page only repaints as often as the wheel turns (about 20 times a second).",
                            "Not used on macOS, whose own wheel events are already smooth.")
                    .define("smoothScrolling", true);

    public static final ModConfigSpec.ConfigValue<String> NATIVES_SOURCE =
            BUILDER.comment(
                            "Which Chromium runtime is downloaded: 'auto' (MCEF's own build of the same java-cef; if it is not published or cannot be reached,",
                            "the upstream CinemaMod build is used and the log says so), 'mcef' (only MCEF's build; stop if it is missing) or 'upstream'.",
                            "MCEF's build adds the frame rate settings above and the experimental threaded loop; everything else is identical.",
                            "Takes effect the next time the game starts. The log line 'Chromium runtime:' tells which build is running.")
                    .define("nativesSource", "auto", v -> v instanceof String s && (s.equals("auto") || s.equals("mcef") || s.equals("upstream")));

    public static final ModConfigSpec.BooleanValue THREADED_CHROMIUM_LOOP =
            BUILDER.comment(
                            "Windows only, needs MCEF's Chromium build: Chromium runs on its own thread instead of being driven by the game's",
                            "frame loop, so the browser keeps working while the game stalls (dragging the game window, loading screens).",
                            "On by default on Windows; off by default on Linux and macOS, where it is not supported (the setting is ignored there).",
                            "If the browser misbehaves or the game crashes with this on, turn it off. Takes effect the next time the game starts.")
                    .define("threadedChromiumLoop", System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win"));

    public static final ModConfigSpec.IntValue SHELL_SCALE =
            BUILDER.comment(
                            "Size of the browser window's own tabs and toolbar (not the web page), in screen pixels per unit.",
                            "0 = follow Minecraft's GUI scale. Lower = smaller shell and more room for the wiki.",
                            "Shared by the window inside Minecraft and the desktop window: changing it in one changes the other.",
                            "Ctrl+scroll over the window frame or toolbar changes it while the browser is open.")
                    .defineInRange("shellScale", 0, 0, 8);

    public static final ModConfigSpec.IntValue RESIZE_GRAB =
            BUILDER.comment(
                            "Width, in screen pixels, of the strip along every edge and corner of the browser window that resizes it when dragged.",
                            "Bigger is easier to grab but covers more of the page's edge (and of the empty tab bar). Never thinner than the window frame.",
                            "Used by the window inside Minecraft, the desktop window and the article window.")
                    .defineInRange("resizeGrabSize", com.levviata.integratedntwiki.shell.WindowResize.DEFAULT_GRAB,
                            com.levviata.integratedntwiki.shell.WindowResize.MIN_GRAB, com.levviata.integratedntwiki.shell.WindowResize.MAX_GRAB);

    public static final ModConfigSpec.IntValue MAX_TABS =
            BUILDER.comment(
                            "Most tabs the browser window may have open at once (new tabs and links stop opening at the limit).",
                            "Ctrl+1..Ctrl+N switch to tab N and only exist up to this number; Ctrl+9 (last tab) needs 9 or more.")
                    .defineInRange("maxTabs", 24, 1, 48);

    public static final ModConfigSpec.DoubleValue RANGE_SEARCH =
            BUILDER.comment("Reach in blocks of the normal block/entity search (H). Independent of the other three ranges.")
                    .defineInRange("rangeSearch", 4.5, 0.5, 512.0);

    public static final ModConfigSpec.DoubleValue LIQUID_RANGE_SEARCH =
            BUILDER.comment("Reach in blocks of the normal liquid search (Ctrl+H). Independent of the other three ranges.")
                    .defineInRange("liquidRangeSearch", 4.5, 0.5, 512.0);

    public static final ModConfigSpec.DoubleValue LONG_RANGE_SEARCH =
            BUILDER.comment("Reach in blocks of the long-range block/entity search (Alt+H). Independent of the other three ranges.")
                    .defineInRange("longRangeSearch", 64.0, 0.5, 512.0);

    public static final ModConfigSpec.DoubleValue LIQUID_LONG_RANGE_SEARCH =
            BUILDER.comment("Reach in blocks of the long-range liquid search (Ctrl+Alt+H). Independent of the other three ranges.")
                    .defineInRange("liquidLongRangeSearch", 32.0, 0.5, 512.0);

    /**
     * Saved page markers (Phase 8.5): one line per marker, written and read by the browser window ({@code MarkerCodec}
     * format). Any string is accepted here on purpose: a single damaged line must never make the config reject the whole
     * list, so reading skips what it cannot parse instead.
     */
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MARKERS =
            BUILDER.comment(
                            "Saved wiki page markers. Managed from the browser window (marker button, Ctrl+D, right-click > Add marker here).",
                            "One line per marker; lines that cannot be read are skipped. Delete a line to delete that marker.")
                    .defineListAllowEmpty("markers", List.of(), () -> "", o -> o instanceof String);

    public static final ModConfigSpec.BooleanValue VERBOSE_LOGGING =
            BUILDER.comment(
                            "Print routine diagnostics (navigation, tabs, snapping, desktop window, Chromium lifecycle) to the log.",
                            "Off by default; warnings and errors are always logged. Can also be turned on without editing this file with",
                            "-Dintegratedntwiki.debug=true or the environment variable INTEGRATEDNTWIKI_DEBUG=true.")
                    .define("verboseLogging", false);

    // ---- desktop shell and snapping (Phase 10)

    public static final ModConfigSpec.BooleanValue PREWARM =
            BUILDER.comment(
                            "Check and prepare the installed Chromium runtime in the background when the game starts, so the first browser window",
                            "opens sooner. Does nothing until Chromium has been downloaded once. Turn off to make no request until you open the browser.")
                    .define("prewarmBrowser", true);

    public static final ModConfigSpec.BooleanValue DESKTOP_WINDOW =
            BUILDER.comment(
                            "Allow the browser window to leave the Minecraft window and become a native desktop window",
                            "(drag it past the edge of the game window, or use the window menu). Needs a desktop session (not headless).")
                    .define("desktopWindow", true);

    public static final ModConfigSpec.BooleanValue DESKTOP_ON_TOP =
            BUILDER.comment(
                            "Keep the desktop browser window above the Minecraft window, so you can keep playing, search JEI or press H while it is visible.",
                            "Clicking Minecraft does not hide it. On Windows this also works over a fullscreen game (the game is moved below the window while it is open).",
                            "If your game is in exclusive fullscreen through a graphics-driver override, use windowed or borderless mode instead.")
                    .define("desktopWindowOnTop", true);

    public static final ModConfigSpec.IntValue DESKTOP_PUMP_BOOST_MS =
            BUILDER.comment(
                            "Keeps the desktop browser window smooth while Minecraft is not the active window or is minimized.",
                            "Minecraft slows itself down then (to a few frames per second) and the browser can only move when the game does, so the",
                            "window turned choppy. This is how many milliseconds of each game frame are spent keeping the browser moving instead.",
                            "0 turns it off (the window then follows the game's slowed-down rate). Does nothing while Minecraft is the active window.")
                    .defineInRange("desktopPumpBoostMs", 90, 0, 500);

    public static final ModConfigSpec.BooleanValue GLOBAL_SEARCH_HOTKEY =
            BUILDER.comment(
                            "Windows only: the wiki search key (H by default) also works while Minecraft is not the active window: what you are aiming at",
                            "in the game opens in the desktop browser window. OFF by default because Windows hands the key to this mod ALONE while it is",
                            "claimed, so typing that letter in any other program does nothing during that time. It is claimed only while Minecraft is in the",
                            "background, a world is open, and the desktop browser window itself is not the active window (so you can type in it).",
                            "Needs globalHotkey to be allowed to run at all; another program that owns the key keeps it.")
                    .define("globalSearchHotkey", false);

    public static final ModConfigSpec.BooleanValue GLOBAL_HOTKEY =
            BUILDER.comment(
                            "Windows only: F9 (the key bound to 'Open browser window') also works while Minecraft is not the active window.",
                            "The key is claimed system-wide ONLY while Minecraft is in the background, and released as soon as Minecraft is active again;",
                            "another program that already owns the key keeps it (this then simply does nothing). Turn off to never register it.")
                    .define("globalHotkey", true);

    public static final ModConfigSpec.ConfigValue<String> DESKTOP_SESSION =
            BUILDER.comment(
                            "Written by the mod: where the desktop browser window was and the last page either browser showed, as \"x,y,w,h|url\" (\"|url\" before the desktop window was used).",
                            "The 'Open desktop browser window' key reopens it there, and the browser inside Minecraft starts on the same page. Cookies and logins are not stored here (they are Chromium's own).",
                            "Empty it to forget the place and page.")
                    .define("desktopLastSession", "");

    public static final ModConfigSpec.BooleanValue SNAP_ENABLED =
            BUILDER.comment("Snap the browser window to the left / top / right / bottom of the screen when dragged against an edge.")
                    .define("snapEnabled", SnapSettings.DEFAULT_ENABLED);

    public static final ModConfigSpec.IntValue SNAP_ACTIVATION =
            BUILDER.comment("How close (pixels) the pointer must be to a screen edge for the snap preview to appear.")
                    .defineInRange("snapActivationDistance", SnapSettings.DEFAULT_ACTIVATION, SnapSettings.MIN_ACTIVATION, SnapSettings.MAX_ACTIVATION);

    public static final ModConfigSpec.IntValue SNAP_INTENT_DELAY =
            BUILDER.comment("Milliseconds the pointer must stay at an edge before the snap preview appears when the move looks deliberate (thrown at the edge or pressed against it).")
                    .defineInRange("snapIntentDelayMillis", SnapSettings.DEFAULT_INTENT_DELAY, 0, SnapSettings.MAX_DELAY);

    public static final ModConfigSpec.IntValue SNAP_IDLE_DELAY =
            BUILDER.comment("Milliseconds before the snap preview appears when the move does not look deliberate (slow drift, lingering near an edge). Keeps accidental snaps away.")
                    .defineInRange("snapDelayMillis", SnapSettings.DEFAULT_IDLE_DELAY, 0, SnapSettings.MAX_DELAY);

    public static final ModConfigSpec.IntValue SNAP_INTENT_SPEED =
            BUILDER.comment("Speed (screen pixels per second) towards an edge from which a move counts as deliberate.")
                    .defineInRange("snapIntentSpeed", SnapSettings.DEFAULT_INTENT_SPEED, 50, 20000);

    public static final ModConfigSpec.BooleanValue SNAP_PREVIEW =
            BUILDER.comment("Show the outline of where the window will snap while dragging. The snap still happens on release when off.")
                    .define("snapPreview", SnapSettings.DEFAULT_PREVIEW);

    public static final ModConfigSpec.DoubleValue SNAP_FRACTION =
            BUILDER.comment("How much of the screen a snapped window covers across the snap direction (0.5 = half).")
                    .defineInRange("snapFraction", SnapSettings.DEFAULT_FRACTION, SnapSettings.MIN_FRACTION, SnapSettings.MAX_FRACTION);

    public static final ModConfigSpec.IntValue DESKTOP_WIDTH =
            BUILDER.comment("Size of the desktop window when it is opened centred (screen pixels, never larger than the screen).")
                    .defineInRange("desktopWindowWidth", SnapSettings.DEFAULT_DESKTOP_W, 300, 16384);

    public static final ModConfigSpec.IntValue DESKTOP_HEIGHT =
            BUILDER.comment("Height of the desktop window when it is opened centred.")
                    .defineInRange("desktopWindowHeight", SnapSettings.DEFAULT_DESKTOP_H, 180, 16384);

    public static final ModConfigSpec.IntValue TEAR_OFF_DISTANCE =
            BUILDER.comment("How far (GUI units) past the edge of the Minecraft window the pointer must drag the browser window to pull it onto the desktop.")
                    .defineInRange("tearOffDistance", SnapSettings.DEFAULT_TEAR_OFF, 0, 200);

    // ---- controller support (Phase 7)

    public static final ModConfigSpec.BooleanValue CONTROLLER_ENABLED =
            BUILDER.comment(
                            "Use a connected game controller (PlayStation, Xbox, Nintendo Switch 2 or any other the system reports as a gamepad)",
                            "to drive the browser window: left stick = pointer, right stick = scroll. Only while a browser window is open and",
                            "Minecraft is the active window; mouse and keyboard keep working at all times.",
                            "L1 + R1 together look up the wiki like the H key; held for 1 s they open the desktop window.",
                            "With Controlify installed (NeoForge 26.2): on = this mod drives the browser window and Controlify stays out of it;",
                            "off = Controlify drives it with its virtual mouse. With another controller mod, turn this off if both react to the controller.")
                    .define("controllerEnabled", true);

    public static final ModConfigSpec.DoubleValue CONTROLLER_DEADZONE =
            BUILDER.comment(
                            "How far a stick must move from centre before it counts (0.05 - 0.9). Raise it if the pointer drifts on its own.")
                    .defineInRange("controllerDeadzone", 0.20, 0.05, 0.90);

    public static final ModConfigSpec.IntValue CONTROLLER_POINTER_SPEED =
            BUILDER.comment("Pointer speed at full stick deflection, in GUI units per second.")
                    .defineInRange("controllerPointerSpeed", 900, 100, 4000);

    public static final ModConfigSpec.IntValue CONTROLLER_SCROLL_SPEED =
            BUILDER.comment("Scroll speed at full stick deflection, in mouse-wheel notches per second.")
                    .defineInRange("controllerScrollSpeed", 14, 1, 80);

    public static final ModConfigSpec.BooleanValue CONTROLLER_SWAP_NINTENDO =
            BUILDER.comment(
                            "Switch 2 controllers only: swap the A/B and X/Y buttons. The game reads buttons by position, so the button in the",
                            "bottom position is the primary (click) button. If a driver reports them by printed label instead and A/B feel",
                            "reversed on your controller, turn this on.")
                    .define("controllerSwapNintendoFace", false);

    public static final ModConfigSpec.ConfigValue<String> CONTROLLER_BINDINGS =
            BUILDER.comment(
                            "Your controller layout, set from the browser's Controls menu (click a controller row, then press the button you want).",
                            "Only the changes from the default layout are stored, as slot=CONTROL pairs separated by ';'. Empty = the default layout.")
                    .define("controllerBindings", "");

    public static final ModConfigSpec.BooleanValue CONTROLLER_DIAGNOSTICS =
            BUILDER.comment(
                            "Developer tool, off by default. While a browser window is open, the keyboard simulates a controller (Z X C V = face buttons,",
                            "W A S D = left stick, I J K L = right stick, arrow keys = D-pad, Q E = shoulders, 1 2 = triggers, 3 4 = stick clicks,",
                            "Enter / Backspace / Home = menu buttons, H = half deflection, P = next controller type) and an overlay shows what each",
                            "input resolved to. Typing into the page is disabled while this is on. It exercises the same code a real controller uses.")
                    .define("controllerDiagnostics", false);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private WikiConfig() {}

    /** The reach for a search mode: each mode reads its own entry, nothing is shared. */
    public static double range(SearchMode mode) {
        return switch (mode) {
            case NORMAL -> RANGE_SEARCH.get();
            case LIQUID -> LIQUID_RANGE_SEARCH.get();
            case LONG -> LONG_RANGE_SEARCH.get();
            case LONG_LIQUID -> LIQUID_LONG_RANGE_SEARCH.get();
        };
    }

    /** The snapping / desktop-window settings as one value (call on the render thread; it is safe to hand to other threads). */
    public static SnapSettings snapSettings() {
        return new SnapSettings(SNAP_ENABLED.get(), SNAP_ACTIVATION.get(), SnapSettings.DEFAULT_EXIT_FACTOR, SNAP_PREVIEW.get(),
                SNAP_FRACTION.get(), DESKTOP_WIDTH.get(), DESKTOP_HEIGHT.get(), TEAR_OFF_DISTANCE.get(),
                SNAP_INTENT_DELAY.get(), SNAP_IDLE_DELAY.get(), SNAP_INTENT_SPEED.get());
    }

    /** The controller settings as one value (thresholds and repeat timing are fixed at their defaults). */
    public static PadSettings padSettings() {
        PadSettings d = PadSettings.defaults();
        return new PadSettings(CONTROLLER_DEADZONE.get(), d.triggerPress(), d.triggerRelease(), CONTROLLER_POINTER_SPEED.get(), d.pointerFastFactor(),
                CONTROLLER_SCROLL_SPEED.get(), d.repeatDelayMs(), d.repeatIntervalMs(), d.zoomRepeatIntervalMs(), CONTROLLER_SWAP_NINTENDO.get());
    }

    private static boolean validMapping(Object entry) {
        return entry instanceof String s && s.indexOf('=') > 0 && !s.endsWith("=");
    }

    /** Returns the mapped article for an object id or display name, or null. */
    public static String mappedArticle(String id, String displayName) {
        String article = null;
        for (String entry : MAPPINGS.get()) {
            int split = entry.indexOf('=');
            String key = entry.substring(0, split).trim();
            if (key.equalsIgnoreCase(id)) return entry.substring(split + 1).trim();
            if (article == null && key.toLowerCase(Locale.ROOT).equals(displayName.toLowerCase(Locale.ROOT)))
                article = entry.substring(split + 1).trim();
        }
        return article;
    }
}
