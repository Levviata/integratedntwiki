package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.compat.sdl.GLFW;
import com.levviata.integratedntwiki.compat.KeyEvent;
import com.levviata.integratedntwiki.compat.KeyMapping;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import org.lwjgl.input.Keyboard;

/**
 * The wiki keybinds (Cleanroom 1.12.2): H (normal), Ctrl+H (liquids), Alt+H (long range), F9 (browser window), Alt+U (URL bar), Alt+K
 * (controls), F10 (desktop window). Same members as the NeoForge class; the mappings wrap Forge {@link KeyBinding}s.
 */
public final class WikiKeys {
    private static final String CATEGORY = "key.category.integratedntwiki.key";

    private static KeyMapping binding(String name, KeyModifier modifier, int lwjglKey) {
        return KeyMapping.of(new KeyBinding(name, KeyConflictContext.UNIVERSAL, modifier, lwjglKey, CATEGORY));
    }

    public static final KeyMapping OPEN_WIKI = binding("key.integratedntwiki.openWiki", KeyModifier.NONE, Keyboard.KEY_H);
    public static final KeyMapping OPEN_WIKI_LIQUID = binding("key.integratedntwiki.openWikiLiquid", KeyModifier.CONTROL, Keyboard.KEY_H);

    /** Alt+H: long-range block/entity search. Ctrl+Alt+H is this same key with Ctrl added (long-range liquid). */
    public static final KeyMapping OPEN_WIKI_LONG = binding("key.integratedntwiki.openWikiLong", KeyModifier.ALT, Keyboard.KEY_H);

    /** Phase 1 only: opens the bare Chromium proof screen. Removed once the real browser exists. */
    public static final KeyMapping OPEN_CHROMIUM_TEST = binding("key.integratedntwiki.chromiumTest", KeyModifier.NONE, Keyboard.KEY_F9);

    /** Inside the browser window: shows or hides the URL bar (same as its toolbar button). */
    public static final KeyMapping TOGGLE_URL_BAR = binding("key.integratedntwiki.toggleUrlBar", KeyModifier.ALT, Keyboard.KEY_U);

    /** Shows the controls key map (also the [Keys] button of either shell). */
    public static final KeyMapping OPEN_CONTROL_LIST = binding("key.integratedntwiki.openControlList", KeyModifier.ALT, Keyboard.KEY_K);

    /** Starts the desktop browser window directly (or brings it forward), continuing where the last desktop session left off. */
    public static final KeyMapping OPEN_DESKTOP_SHELL = binding("key.integratedntwiki.openDesktopShell", KeyModifier.NONE, Keyboard.KEY_F10);

    private WikiKeys() {}

    public static void register() {
        for (KeyMapping m : new KeyMapping[] {OPEN_WIKI, OPEN_WIKI_LIQUID, OPEN_WIKI_LONG, OPEN_CHROMIUM_TEST, TOGGLE_URL_BAR,
                OPEN_CONTROL_LIST, OPEN_DESKTOP_SHELL})
            ClientRegistry.registerKeyBinding(m.binding());
    }

    /** The key as the player sees it, modifier included ("Alt + K"). */
    public static String keyText(KeyMapping mapping) {
        return mapping.keyText();
    }

    /** True when the mapping was pressed since the last call (all queued presses are drained). */
    public static boolean consume(KeyMapping mapping) {
        boolean any = false;
        while (mapping.consumeClick()) any = true;
        return any;
    }

    /** The GLFW modifier bits (Ctrl / Shift / Alt) a mapping needs besides its key; 0 when none. */
    public static int modifierMask(KeyMapping mapping) {
        return mapping.modifierMask();
    }

    /**
     * Rebinds a mapping from the browser's Controls menu the way Forge's own Key Binds screen does (key + the active modifier).
     * Call on the game thread. {@code glfwKey} -1 unbinds.
     */
    public static void rebind(KeyMapping mapping, int glfwKey, int mods) {
        KeyBinding binding = mapping.binding();
        int lwjgl = glfwKey < 0 ? 0 : GLFW.toLwjgl(glfwKey);
        KeyModifier modifier = glfwKey < 0 ? KeyModifier.NONE
                : (mods & GLFW.GLFW_MOD_CONTROL) != 0 ? KeyModifier.CONTROL
                : (mods & GLFW.GLFW_MOD_SHIFT) != 0 ? KeyModifier.SHIFT
                : (mods & GLFW.GLFW_MOD_ALT) != 0 ? KeyModifier.ALT : KeyModifier.NONE;
        binding.setKeyModifierAndCode(modifier, lwjgl);
        net.minecraft.client.Minecraft.getMinecraft().gameSettings.setOptionKeyBinding(binding, lwjgl);
        KeyBinding.resetKeyBindingArrayAndHash();
        net.minecraft.client.Minecraft.getMinecraft().gameSettings.saveOptions();
    }

    /** Which search a raw key press inside a screen asks for, or null when it is not a wiki key. Long chords first. */
    static SearchMode press(KeyEvent event) {
        if (chord(OPEN_WIKI_LONG, event))
            return SearchMode.of((event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, true);
        if (chord(OPEN_WIKI_LIQUID, event)) return SearchMode.LIQUID;
        return chord(OPEN_WIKI, event) ? SearchMode.NORMAL : null;
    }

    /**
     * In-game (no screen) the mapping that fired does not say which modifiers Forge resolved (Ctrl+Alt+H may arrive as the
     * Ctrl+H or the Alt+H mapping), so the mode comes from the mapping plus the physical Ctrl/Alt state.
     */
    static SearchMode consumeInGame() {
        boolean ctrl = ctrlDown(), alt = altDown();
        SearchMode mode = null;
        while (OPEN_WIKI_LONG.consumeClick()) mode = SearchMode.stronger(mode, SearchMode.of(ctrl, true));
        while (OPEN_WIKI_LIQUID.consumeClick()) mode = SearchMode.stronger(mode, SearchMode.of(true, alt));
        while (OPEN_WIKI.consumeClick()) mode = SearchMode.stronger(mode, SearchMode.of(ctrl, alt));
        return mode;
    }

    private static boolean ctrlDown() { return (GLFW.heldModifiers() & GLFW.GLFW_MOD_CONTROL) != 0; }
    private static boolean altDown() { return (GLFW.heldModifiers() & GLFW.GLFW_MOD_ALT) != 0; }

    /** Whether a raw key press is exactly this (rebindable) mapping, modifier included. */
    public static boolean pressed(KeyMapping mapping, KeyEvent event) {
        return chord(mapping, event);
    }

    private static boolean chord(KeyMapping mapping, KeyEvent event) {
        int mask = modifierMask(mapping);
        return !mapping.isUnbound() && mapping.matches(event) && (event.modifiers() & mask) == mask;
    }
}
