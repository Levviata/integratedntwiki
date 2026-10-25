package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import com.levviata.integratedntwiki.shell.KeyChordStore;
import com.levviata.integratedntwiki.shell.KeyRebind;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Fabric variant of the wiki keybinds (same names, defaults and API as the NeoForge class).
 *
 * <p>NeoForge lets a key mapping carry a modifier (Ctrl+H, Alt+H, Alt+U) and rebind it; vanilla/Fabric key mappings are
 * a single key. So each mapping here is registered on its plain key and remembers its default modifier. While a mapping
 * is still on its default key the modifier is required (H, Ctrl+H, Alt+H and Alt+U behave as on NeoForge); once the
 * player rebinds it to another key the modifier requirement is dropped, because Fabric's controls screen cannot set one.
 * The browser's Controls menu can set a key AND a modifier (the modifier is kept in config/integratedntwiki-keychords.properties).
 * The three "Open wiki article" names end in .controls so their text says "(see controls menu)".
 */
public final class WikiKeys {
    private enum Modifier {
        NONE(0), CONTROL(GLFW.GLFW_MOD_CONTROL), ALT(GLFW.GLFW_MOD_ALT);

        final int mask;

        Modifier(int mask) { this.mask = mask; }
    }

    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(IntegratedNTWiki.MODID, "key"));

    private static final Map<KeyMapping, Modifier> DEFAULT_MODIFIER = new IdentityHashMap<>();

    /** Chords set from the browser's Controls menu (the game's own key mapping cannot hold a modifier). */
    private static final KeyChordStore CHORDS = new KeyChordStore(FMLPaths.CONFIGDIR.get().resolve("integratedntwiki-keychords.properties"));

    public static final KeyMapping OPEN_WIKI = mapping("key.integratedntwiki.openWiki.controls", Modifier.NONE, GLFW.GLFW_KEY_H);
    public static final KeyMapping OPEN_WIKI_LIQUID = mapping("key.integratedntwiki.openWikiLiquid.controls", Modifier.CONTROL, GLFW.GLFW_KEY_H);

    /** Alt+H: long-range block/entity search. Ctrl+Alt+H is this same key with Ctrl added (long-range liquid). */
    public static final KeyMapping OPEN_WIKI_LONG = mapping("key.integratedntwiki.openWikiLong.controls", Modifier.ALT, GLFW.GLFW_KEY_H);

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

    /** The modifier bits a mapping needs right now: the one set in the Controls menu for its current key, else its default one while it is on its default key. */
    private static int mask(KeyMapping mapping) {
        if (mapping.isUnbound()) return 0;
        int current = InputConstants.getKey(mapping.saveString()).getValue();
        Modifier base = DEFAULT_MODIFIER.getOrDefault(mapping, Modifier.NONE);
        return CHORDS.mods(mapping.getName(), current, mapping.getDefaultKey().getValue(), base.mask);
    }

    public static void register() {
        KeyMappingHelper.registerKeyMapping(OPEN_WIKI);
        KeyMappingHelper.registerKeyMapping(OPEN_WIKI_LIQUID);
        KeyMappingHelper.registerKeyMapping(OPEN_WIKI_LONG);
        KeyMappingHelper.registerKeyMapping(OPEN_CHROMIUM_TEST);
        KeyMappingHelper.registerKeyMapping(TOGGLE_URL_BAR);
        KeyMappingHelper.registerKeyMapping(OPEN_CONTROL_LIST);
        KeyMappingHelper.registerKeyMapping(OPEN_DESKTOP_SHELL);
    }

    /** The GLFW modifier bits a mapping needs right now (its default modifier while it is on its default key); 0 when none. */
    public static int modifierMask(KeyMapping mapping) {
        return mask(mapping);
    }

    /**
     * The key as the player sees it. Vanilla's text has no modifier, so the one this class requires is written in front
     * ("Alt + K"), matching what NeoForge's own text shows.
     */
    public static String keyText(KeyMapping mapping) {
        return KeyRebind.modsText(mask(mapping)) + mapping.getTranslatedKeyMessage().getString();
    }

    /** True when the mapping was pressed since the last call and its modifier (if it needs one) was held. */
    public static boolean consume(KeyMapping mapping) {
        return fired(mapping, ctrlDown(), altDown());
    }

    /** Which search a raw key press inside a screen asks for, or null when it is not a wiki key. Long chords first. */
    static SearchMode press(KeyEvent event) {
        if (chord(OPEN_WIKI_LONG, event))
            return SearchMode.of((event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, true);
        if (chord(OPEN_WIKI_LIQUID, event)) return SearchMode.LIQUID;
        return chord(OPEN_WIKI, event) ? SearchMode.NORMAL : null;
    }

    /**
     * In-game (no screen) vanilla counts a press for every mapping on the key whatever modifiers are held, so a mapping
     * only counts here when its own modifier is held (NeoForge resolves that itself). As on NeoForge the mode then
     * comes from the mapping plus the physical Ctrl/Alt state, so Ctrl+Alt+H gives the long-range liquid search.
     */
    static SearchMode consumeInGame() {
        boolean ctrl = ctrlDown(), alt = altDown();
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
        int mask = mask(mapping);
        return ((mask & KeyRebind.MOD_CONTROL) == 0 || ctrl) && ((mask & KeyRebind.MOD_ALT) == 0 || alt)
                && ((mask & KeyRebind.MOD_SHIFT) == 0 || shiftHeld());
    }

    private static boolean down(int left, int right) {
        long window = GLFW.glfwGetCurrentContext();
        return GLFW.glfwGetKey(window, left) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, right) == GLFW.GLFW_PRESS;
    }

    private static boolean ctrlDown() { return down(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL); }
    private static boolean altDown() { return down(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT); }

    private static boolean shiftHeld() {
        long window = GLFW.glfwGetCurrentContext();
        return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
    }

    /**
     * Rebinds a mapping from the browser's Controls menu: the game gets the key (and saves it), this class remembers the modifier
     * that goes with it, because vanilla / Fabric key mappings cannot hold one. Call on the game thread. {@code glfwKey} -1 unbinds.
     */
    public static void rebind(KeyMapping mapping, int glfwKey, int mods) {
        Minecraft mc = Minecraft.getInstance();
        mapping.setKey(glfwKey < 0 ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(glfwKey));
        KeyMapping.resetMapping();
        mc.options.save();
        if (glfwKey >= 0) CHORDS.set(mapping.getName(), glfwKey, mods);
    }

    /** Whether a raw key press is exactly this (rebindable) mapping, modifier included. */
    public static boolean pressed(KeyMapping mapping, KeyEvent event) {
        return chord(mapping, event);
    }

    private static boolean chord(KeyMapping mapping, KeyEvent event) {
        int mask = mask(mapping);
        return !mapping.isUnbound() && mapping.matches(event) && (event.modifiers() & mask) == mask;
    }
}
