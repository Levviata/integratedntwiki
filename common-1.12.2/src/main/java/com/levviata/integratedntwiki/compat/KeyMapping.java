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
