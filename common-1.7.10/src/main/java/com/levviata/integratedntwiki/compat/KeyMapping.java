package com.levviata.integratedntwiki.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

/**
 * Stand-in for the 26.x {@code KeyMapping} over a 1.7.10 {@link KeyBinding}. 1.7.10 key bindings have no modifiers and several
 * bindings on one key would shadow each other (the game keeps one binding per key code), so the chord (Ctrl / Alt / Shift, in GLFW
 * mask bits) is ours: it applies while the player has not moved the binding off its default key (a rebind drops the modifier, as
 * on Fabric), and presses are not read from {@code KeyBinding#isPressed} but dispatched by {@link #onKey} from the key events.
 */
public final class KeyMapping {
    private static final Map<KeyBinding, KeyMapping> CACHE = new WeakHashMap<>();
    private static final List<KeyMapping> CHORDS = new ArrayList<>();

    private final KeyBinding binding;
    private final int modifiers;
    private int pending;

    private KeyMapping(KeyBinding binding, int modifiers) {
        this.binding = binding;
        this.modifiers = modifiers;
    }

    /** A new binding (name, default key as an LWJGL 2 code, default chord as GLFW modifier bits, category). The caller registers {@link #binding()}. */
    public static synchronized KeyMapping create(String name, int lwjglKey, int modifierMask, String category) {
        KeyMapping m = new KeyMapping(new KeyBinding(name, lwjglKey, category), modifierMask);
        CACHE.put(m.binding, m);
        CHORDS.add(m);
        return m;
    }

    public static synchronized KeyMapping of(KeyBinding binding) {
        return CACHE.computeIfAbsent(binding, b -> new KeyMapping(b, 0));
    }

    public KeyBinding binding() {
        return binding;
    }

    public String getName() {
        return binding.getKeyDescription();
    }

    public boolean isUnbound() {
        return binding.getKeyCode() == 0;
    }

    /** The chord in force: the default one while the key is still the default key, none after a rebind. */
    public int modifierMask() {
        return binding.getKeyCode() == binding.getKeyCodeDefault() ? modifiers : 0;
    }

    /** True when {@code other} is on the same key with the same chord. */
    public boolean same(KeyMapping other) {
        return binding.getKeyCode() == other.binding.getKeyCode() && modifierMask() == other.modifierMask();
    }

    /** True once per dispatched press (see {@link #onKey}). */
    public synchronized boolean consumeClick() {
        if (pending <= 0) return false;
        pending--;
        return true;
    }

    /**
     * A key went down: queues a press on the most specific chord mappings on that key whose chord is held now (all of them when
     * several are equally specific, e.g. Ctrl+Alt+H reaches both Ctrl+H and Alt+H).
     */
    public static synchronized void onKey(int lwjglKey) {
        int held = GLFW.heldModifiers(), best = -1;
        List<KeyMapping> hits = new ArrayList<>();
        for (KeyMapping m : CHORDS) {
            if (m.isUnbound() || m.binding.getKeyCode() != lwjglKey) continue;
            int mask = m.modifierMask();
            if ((held & mask) != mask) continue;
            int bits = Integer.bitCount(mask);
            if (bits > best) { best = bits; hits.clear(); }
            if (bits == best) hits.add(m);
        }
        for (KeyMapping m : hits) m.pending = Math.min(m.pending + 1, 8);
    }

    /** All LWJGL 2 key codes the chord mappings use now (the screens poll these). */
    public static synchronized List<Integer> trackedKeys() {
        List<Integer> out = new ArrayList<>();
        for (KeyMapping m : CHORDS) if (!m.isUnbound() && !out.contains(m.binding.getKeyCode())) out.add(m.binding.getKeyCode());
        return out;
    }

    public int glfwKey() {
        return isUnbound() ? -1 : GLFW.fromLwjgl(binding.getKeyCode());
    }

    public boolean matches(KeyEvent event) {
        return !isUnbound() && glfwKey() == event.key();
    }

    /** The key as the player sees it, chord included ("Alt + K"). */
    public String keyText() {
        if (isUnbound()) return "";
        int mask = modifierMask();
        StringBuilder sb = new StringBuilder();
        if ((mask & GLFW.GLFW_MOD_CONTROL) != 0) sb.append("Ctrl + ");
        if ((mask & GLFW.GLFW_MOD_ALT) != 0) sb.append("Alt + ");
        if ((mask & GLFW.GLFW_MOD_SHIFT) != 0) sb.append("Shift + ");
        return sb.append(Keyboard.getKeyName(binding.getKeyCode())).toString();
    }
}
