package com.levviata.integratedntwiki.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import com.levviata.integratedntwiki.shell.KeyChordStore;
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
    /** Chords set from the browser's Controls menu (1.7.10 bindings hold a key only); created on first use. */
    private static KeyChordStore store;

    private static synchronized KeyChordStore store() {
        if (store == null) store = new KeyChordStore(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("integratedntwiki-keychords.properties"));
        return store;
    }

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

    /** The chord in force: the one set in the Controls menu for the current key, else the default one while the key is still the default key. */
    public int modifierMask() {
        if (isUnbound()) return 0;
        return store().mods(getName(), GLFW.fromLwjgl(binding.getKeyCode()), GLFW.fromLwjgl(binding.getKeyCodeDefault()), modifiers);
    }

    /**
     * Rebinds from the browser's Controls menu: the game gets the key (and saves it), the chord is remembered here (1.7.10 key
     * bindings carry no modifier). Call on the game thread. {@code glfwKey} -1 unbinds.
     */
    public void rebind(int glfwKey, int mods) {
        binding.setKeyCode(glfwKey < 0 ? 0 : GLFW.toLwjgl(glfwKey));
        KeyBinding.resetKeyBindingArrayAndHash();
        net.minecraft.client.Minecraft.getMinecraft().gameSettings.saveOptions();
        if (glfwKey >= 0) store().set(getName(), glfwKey, mods);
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
