package com.levviata.integratedntwiki.compat;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.settings.KeyModifier;

/**
 * Stand-in for the 26.x {@code KeyMapping}: the members the shared sources read, over a 1.12.2 Forge {@link KeyBinding}
 * (key codes are translated to the GLFW numbering the shared code uses, see {@link GLFW}).
 */
public final class KeyMapping {
    private static final Map<KeyBinding, KeyMapping> CACHE = new WeakHashMap<>();

    private final KeyBinding binding;

    private KeyMapping(KeyBinding binding) {
        this.binding = binding;
    }

    public static synchronized KeyMapping of(KeyBinding binding) {
        return CACHE.computeIfAbsent(binding, KeyMapping::new);
    }

    public KeyBinding binding() {
        return binding;
    }

    /** The translation key / name, e.g. {@code key.integratedntwiki.openWiki}. */
    public String getName() {
        return binding.getKeyDescription();
    }

    public boolean isUnbound() {
        return binding.getKeyCode() == 0;
    }

    /**
     * The key this mapping has by default, in the shape the shared Controls menu code reads it ({@code getDefaultKey().getValue()}, as vanilla
     * 1.20+ {@code KeyMapping} does): a GLFW key code, -1 when the default is no key. Used by the reset buttons.
     */
    public Key getDefaultKey() {
        int d = binding.getKeyCodeDefault();
        return new Key(d == 0 ? -1 : GLFW.fromLwjgl(d));
    }

    /** The stand-in for vanilla's {@code InputConstants.Key}: just its value. */
    public static final class Key {
        private final int value;

        Key(int value) { this.value = value; }

        public int getValue() { return value; }
    }

    /** True when the game says this mapping and {@code other} clash (same key, modifier and context). */
    public boolean same(KeyMapping other) {
        return binding.conflicts(other.binding);
    }

    /** True once per queued press (the game's own counter). */
    public boolean consumeClick() {
        return binding.isPressed();
    }

    /** The bound key as a GLFW key code; -1 when unbound or a mouse button. */
    public int glfwKey() {
        return isUnbound() ? -1 : GLFW.fromLwjgl(binding.getKeyCode());
    }

    /** GLFW modifier bits the mapping needs besides its key. */
    public int modifierMask() {
        KeyModifier m = binding.getKeyModifier();
        if (m == KeyModifier.CONTROL) return GLFW.GLFW_MOD_CONTROL;
        if (m == KeyModifier.SHIFT) return GLFW.GLFW_MOD_SHIFT;
        if (m == KeyModifier.ALT) return GLFW.GLFW_MOD_ALT;
        return 0;
    }

    /** The key as the player sees it, modifier included ("Alt + K"). */
    public String keyText() {
        return binding.getDisplayName();
    }

    public boolean matches(KeyEvent event) {
        return !isUnbound() && glfwKey() == event.key();
    }
}
