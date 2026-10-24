package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.compat.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * Fabric 1.20.1 variant of the wiki keybinds (same names, defaults and API as the NeoForge class). Vanilla/Fabric key
 * mappings are a single key, so each mapping is registered on its plain key and remembers its default modifier; while it is
 * on its default key the modifier is required (H, Ctrl+H, Alt+H, Alt+U behave as on NeoForge), after a rebind it is dropped.
 */
public final class WikiKeys {
    private enum Modifier {
        NONE(0), CONTROL(GLFW.GLFW_MOD_CONTROL), ALT(GLFW.GLFW_MOD_ALT);

        final int mask;

        Modifier(int mask) { this.mask = mask; }
    }

    /** Same translation key (and text) as the 26.2 category identifier {@code integratedntwiki:key}. */
    private static final String CATEGORY = "key.category.integratedntwiki.key";

    private static final Map<KeyMapping, Modifier> DEFAULT_MODIFIER = new IdentityHashMap<>();

    public static final KeyMapping OPEN_WIKI = mapping("key.integratedntwiki.openWiki", Modifier.NONE, GLFW.GLFW_KEY_H);
    public static final KeyMapping OPEN_WIKI_LIQUID = mapping("key.integratedntwiki.openWikiLiquid", Modifier.CONTROL, GLFW.GLFW_KEY_H);

    /** Alt+H: long-range block/entity search. Ctrl+Alt+H is this same key with Ctrl added (long-range liquid). */
    public static final KeyMapping OPEN_WIKI_LONG = mapping("key.integratedntwiki.openWikiLong", Modifier.ALT, GLFW.GLFW_KEY_H);

    /** Phase 1 only: opens the bare Chromium proof screen. Removed once the real browser exists. */
    public static final KeyMapping OPEN_CHROMIUM_TEST = mapping("key.integratedntwiki.chromiumTest", Modifier.NONE, GLFW.GLFW_KEY_F9);

    /** Inside the browser window: shows or hides the URL bar (same as its toolbar button). */
    public static final KeyMapping TOGGLE_URL_BAR = mapping("key.integratedntwiki.toggleUrlBar", Modifier.ALT, GLFW.GLFW_KEY_U);

    /** Shows the controls key map (also the [Keys] button of either shell). */
    public static final KeyMapping OPEN_CONTROL_LIST = mapping("key.integratedntwiki.openControlList", Modifier.ALT, GLFW.GLFW_KEY_K);

    /** Starts the desktop browser window directly (or brings it forward), continuing where the last desktop session left off. */
    public static final KeyMapping OPEN_DESKTOP_SHELL = mapping("key.integratedntwiki.openDesktopShell", Modifier.NONE, GLFW.GLFW_KEY_F10);

    private WikiKeys() {}

    private static KeyMapping mapping(String name, Modifier modifier, int key) {
        KeyMapping mapping = new KeyMapping(name, InputConstants.Type.KEYSYM, key, CATEGORY);
        DEFAULT_MODIFIER.put(mapping, modifier);
        return mapping;
    }

    /** The modifier a mapping needs right now: its default one, while it is still on its default key. */
    private static Modifier modifier(KeyMapping mapping) {
        return mapping.isDefault() ? DEFAULT_MODIFIER.getOrDefault(mapping, Modifier.NONE) : Modifier.NONE;
    }

    public static void register() {
        KeyBindingHelper.registerKeyBinding(OPEN_WIKI);
        KeyBindingHelper.registerKeyBinding(OPEN_WIKI_LIQUID);
        KeyBindingHelper.registerKeyBinding(OPEN_WIKI_LONG);
        KeyBindingHelper.registerKeyBinding(OPEN_CHROMIUM_TEST);
        KeyBindingHelper.registerKeyBinding(TOGGLE_URL_BAR);
        KeyBindingHelper.registerKeyBinding(OPEN_CONTROL_LIST);
        KeyBindingHelper.registerKeyBinding(OPEN_DESKTOP_SHELL);
    }

    /** The GLFW modifier bits a mapping needs right now (its default modifier while it is on its default key); 0 when none. */
    public static int modifierMask(KeyMapping mapping) {
        return modifier(mapping).mask;
    }

    /**
     * The key as the player sees it. Vanilla's text has no modifier, so the one this class requires is written in front
     * ("Alt + K"), matching what Forge's own text shows.
     */
    public static String keyText(KeyMapping mapping) {
        String key = mapping.getTranslatedKeyMessage().getString();
        return switch (modifier(mapping)) {
            case NONE -> key;
            case CONTROL -> "Ctrl + " + key;
            case ALT -> "Alt + " + key;
        };
    }

    /** True when the mapping was pressed since the last call and its modifier (if it needs one) was held. */
    public static boolean consume(KeyMapping mapping) {
        return fired(mapping, KeyChords.ctrlDown(), KeyChords.altDown());
    }

    /** Which search a raw key press inside a screen asks for, or null when it is not a wiki key. Long chords first. */
    static SearchMode press(KeyEvent event) {
        if (chord(OPEN_WIKI_LONG, event))
            return SearchMode.of((event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, true);
        if (chord(OPEN_WIKI_LIQUID, event)) return SearchMode.LIQUID;
        return chord(OPEN_WIKI, event) ? SearchMode.NORMAL : null;
    }

    /**
     * In-game vanilla counts a press for every mapping on the key whatever modifiers are held, so a mapping only counts
     * when its own modifier is held. The mode then comes from the mapping plus the physical Ctrl/Alt state.
     */
    static SearchMode consumeInGame() {
        boolean ctrl = KeyChords.ctrlDown(), alt = KeyChords.altDown();
        SearchMode mode = null;
        if (fired(OPEN_WIKI_LONG, ctrl, alt)) mode = SearchMode.stronger(mode, SearchMode.of(ctrl, true));
        if (fired(OPEN_WIKI_LIQUID, ctrl, alt)) mode = SearchMode.stronger(mode, SearchMode.of(true, alt));
        if (fired(OPEN_WIKI, ctrl, alt)) mode = SearchMode.stronger(mode, SearchMode.of(ctrl, alt));
        return mode;
    }

    /** Drains the mapping's queued presses; true when there was one and the mapping's modifier is held. */
    private static boolean fired(KeyMapping mapping, boolean ctrl, boolean alt) {
        boolean clicked = false;
        while (mapping.consumeClick()) clicked = true;
        if (!clicked) return false;
        return switch (modifier(mapping)) {
            case NONE -> true;
            case CONTROL -> ctrl;
            case ALT -> alt;
        };
    }

    /** Whether a raw key press is exactly this (rebindable) mapping, modifier included. */
    public static boolean pressed(KeyMapping mapping, KeyEvent event) {
        return chord(mapping, event);
    }

    private static boolean chord(KeyMapping mapping, KeyEvent event) {
        return KeyChords.chord(mapping, modifier(mapping).mask, event);
    }
}
