package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

/**
 * The wiki keybinds: H (normal), Ctrl+H (liquids), Alt+H (long range), F9 (browser window), Alt+U (URL bar), Alt+K (controls), F10 (desktop window).
 *
 * <p><b>Default modifiers are written twice.</b> Here, in the {@code KeyModifier} argument of each mapping below, and again in
 * {@code shell/ControlSource.defaultMods}, which the Controls menu's reset buttons ([R] on a row, [Reset Mod Keybinds]) use to put a mapping back
 * on its default key <em>and</em> modifier. If you add a mapping, or change the default modifier of an existing one (for example Alt+U to Ctrl+U),
 * update {@code ControlSource.defaultMods} in the same change; otherwise the reset button restores the wrong chord. The default key needs no copy:
 * it is read from the mapping itself ({@code getDefaultKey()}).
 */
public final class WikiKeys {
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(IntegratedNTWiki.MODID, "key"));

    public static final KeyMapping OPEN_WIKI = new KeyMapping(
            "key.integratedntwiki.openWiki", KeyConflictContext.UNIVERSAL, KeyModifier.NONE,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);
    public static final KeyMapping OPEN_WIKI_LIQUID = new KeyMapping(
            "key.integratedntwiki.openWikiLiquid", KeyConflictContext.UNIVERSAL, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    /** Alt+H: long-range block/entity search. Ctrl+Alt+H is this same key with Ctrl added (long-range liquid). */
    public static final KeyMapping OPEN_WIKI_LONG = new KeyMapping(
            "key.integratedntwiki.openWikiLong", KeyConflictContext.UNIVERSAL, KeyModifier.ALT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    /** Phase 1 only: opens the bare Chromium proof screen. Removed once the real browser exists. */
    public static final KeyMapping OPEN_CHROMIUM_TEST = new KeyMapping(
            "key.integratedntwiki.chromiumTest", KeyConflictContext.UNIVERSAL, KeyModifier.NONE,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9, CATEGORY);

    /** Inside the browser window: shows or hides the URL bar (same as its toolbar button). */
    public static final KeyMapping TOGGLE_URL_BAR = new KeyMapping(
            "key.integratedntwiki.toggleUrlBar", KeyConflictContext.UNIVERSAL, KeyModifier.ALT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, CATEGORY);

    /** Shows the controls key map (also the [Keys] button of either shell). */
    public static final KeyMapping OPEN_CONTROL_LIST = new KeyMapping(
            "key.integratedntwiki.openControlList", KeyConflictContext.UNIVERSAL, KeyModifier.ALT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);

    /** Starts the desktop browser window directly (or brings it forward), continuing where the last desktop session left off. */
    public static final KeyMapping OPEN_DESKTOP_SHELL = new KeyMapping(
            "key.integratedntwiki.openDesktopShell", KeyConflictContext.UNIVERSAL, KeyModifier.NONE,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F10, CATEGORY);

    private WikiKeys() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_WIKI);
        event.register(OPEN_WIKI_LIQUID);
        event.register(OPEN_WIKI_LONG);
        event.register(OPEN_CHROMIUM_TEST);
        event.register(TOGGLE_URL_BAR);
        event.register(OPEN_CONTROL_LIST);
        event.register(OPEN_DESKTOP_SHELL);
    }

    /** The key as the player sees it, modifier included ("Alt + K"): NeoForge's own text already carries the modifier. */
    public static String keyText(KeyMapping mapping) {
        return mapping.getTranslatedKeyMessage().getString();
    }

    /** True when the mapping was pressed since the last call (all queued presses are drained). */
    public static boolean consume(KeyMapping mapping) {
        boolean any = false;
        while (mapping.consumeClick()) any = true;
        return any;
    }

    /** The GLFW modifier bits (Ctrl / Shift / Alt) a mapping needs besides its key; 0 when none. */
    public static int modifierMask(KeyMapping mapping) {
        return switch (mapping.getKeyModifier()) {
            case CONTROL, CONTROL_OR_COMMAND -> GLFW.GLFW_MOD_CONTROL;
            case SHIFT -> GLFW.GLFW_MOD_SHIFT;
            case ALT -> GLFW.GLFW_MOD_ALT;
            default -> 0;
        };
    }

    /**
     * Rebinds a mapping the way NeoForge's own Key Binds screen does (key + the active modifier), for the browser's Controls menu.
     * Call on the game thread. {@code glfwKey} -1 unbinds.
     */
    public static void rebind(KeyMapping mapping, int glfwKey, int mods) {
        Minecraft mc = Minecraft.getInstance();
        InputConstants.Key key = glfwKey < 0 ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(glfwKey);
        KeyModifier modifier = glfwKey < 0 ? KeyModifier.NONE
                : (mods & GLFW.GLFW_MOD_CONTROL) != 0 ? KeyModifier.CONTROL
                : (mods & GLFW.GLFW_MOD_SHIFT) != 0 ? KeyModifier.SHIFT
                : (mods & GLFW.GLFW_MOD_ALT) != 0 ? KeyModifier.ALT : KeyModifier.NONE;
        mapping.setKeyModifierAndCode(modifier, key);
        KeyMapping.resetMapping();
        mc.options.save();
    }

    /** Which search a raw key press inside a screen asks for, or null when it is not a wiki key. Long chords first. */
    static SearchMode press(KeyEvent event) {
        if (chord(OPEN_WIKI_LONG, event))
            return SearchMode.of((event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, true);
        if (chord(OPEN_WIKI_LIQUID, event)) return SearchMode.LIQUID;
        return chord(OPEN_WIKI, event) ? SearchMode.NORMAL : null;
    }

    /**
     * In-game (no screen) the mapping that fired does not say which modifiers NeoForge resolved (Ctrl+Alt+H may
     * arrive as the Ctrl+H or the Alt+H mapping), so the mode comes from the mapping plus the physical Ctrl/Alt state.
     */
    static SearchMode consumeInGame() {
        boolean ctrl = ctrlDown(), alt = altDown();
        SearchMode mode = null;
        while (OPEN_WIKI_LONG.consumeClick()) mode = SearchMode.stronger(mode, SearchMode.of(ctrl, true));
        while (OPEN_WIKI_LIQUID.consumeClick()) mode = SearchMode.stronger(mode, SearchMode.of(true, alt));
        while (OPEN_WIKI.consumeClick()) mode = SearchMode.stronger(mode, SearchMode.of(ctrl, alt));
        return mode;
    }

    private static boolean down(int left, int right) {
        long window = GLFW.glfwGetCurrentContext();
        return GLFW.glfwGetKey(window, left) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, right) == GLFW.GLFW_PRESS;
    }

    private static boolean ctrlDown() { return down(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL); }
    private static boolean altDown() { return down(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT); }

    /** Whether a raw key press is exactly this (rebindable) mapping, modifier included. */
    public static boolean pressed(KeyMapping mapping, KeyEvent event) {
        return chord(mapping, event);
    }

    private static boolean chord(KeyMapping mapping, KeyEvent event) {
        int mask = modifierMask(mapping);
        return !mapping.isUnbound() && mapping.matches(event) && (event.modifiers() & mask) == mask;
    }
}
