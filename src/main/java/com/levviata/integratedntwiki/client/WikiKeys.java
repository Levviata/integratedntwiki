package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

/** The two wiki keybinds: H (normal) and Ctrl+H (liquids). */
public final class WikiKeys {
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(IntegratedNTWiki.MODID, "key"));

    public static final KeyMapping OPEN_WIKI = new KeyMapping(
            "key.integratedntwiki.openWiki", KeyConflictContext.UNIVERSAL, KeyModifier.NONE,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);
    public static final KeyMapping OPEN_WIKI_LIQUID = new KeyMapping(
            "key.integratedntwiki.openWikiLiquid", KeyConflictContext.UNIVERSAL, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    /** Phase 1 only: opens the bare Chromium proof screen. Removed once the real browser exists. */
    public static final KeyMapping OPEN_CHROMIUM_TEST = new KeyMapping(
            "key.integratedntwiki.chromiumTest", KeyConflictContext.UNIVERSAL, KeyModifier.NONE,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9, CATEGORY);

    /** Inside the browser window: shows or hides the URL bar (same as its toolbar button). */
    public static final KeyMapping TOGGLE_URL_BAR = new KeyMapping(
            "key.integratedntwiki.toggleUrlBar", KeyConflictContext.UNIVERSAL, KeyModifier.ALT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, CATEGORY);

    private WikiKeys() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_WIKI);
        event.register(OPEN_WIKI_LIQUID);
        event.register(OPEN_CHROMIUM_TEST);
        event.register(TOGGLE_URL_BAR);
    }

    /** Which wiki key (if any) a raw key press inside a screen corresponds to. */
    enum Press { NONE, NORMAL, LIQUID }

    static Press press(KeyEvent event) {
        if (chord(OPEN_WIKI_LIQUID, event)) return Press.LIQUID;
        return chord(OPEN_WIKI, event) ? Press.NORMAL : Press.NONE;
    }

    /** Whether a raw key press is exactly this (rebindable) mapping, modifier included. */
    public static boolean pressed(KeyMapping mapping, KeyEvent event) {
        return chord(mapping, event);
    }

    private static boolean chord(KeyMapping mapping, KeyEvent event) {
        int mask = switch (mapping.getKeyModifier()) {
            case CONTROL, CONTROL_OR_COMMAND -> GLFW.GLFW_MOD_CONTROL;
            case SHIFT -> GLFW.GLFW_MOD_SHIFT;
            case ALT -> GLFW.GLFW_MOD_ALT;
            default -> 0;
        };
        return !mapping.isUnbound() && mapping.matches(event) && (event.modifiers() & mask) == mask;
    }
}
