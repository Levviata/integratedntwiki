package com.levviata.integratedntwiki.shell;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Reads the mod's key mappings from the game: whatever is registered under {@link ControlList#MOD_PREFIX} right now, with the
 * key as the game would show it (modifier included) and the other mappings the game itself says clash with it. Only vanilla
 * {@link KeyMapping} members are used ({@code same} is the loader's own conflict test where it overrides it).
 */
public final class ControlSource {
    private ControlSource() {}

    /** The panel's text, in the player's language. */
    public static ControlList.Labels labels() {
        java.util.function.Function<String, String> t = k -> Component.translatable("integratedntwiki.keys." + k).getString();
        return new ControlList.Labels(t.apply("title"), t.apply("game"), t.apply("browser"), t.apply("mouse"), t.apply("unbound"),
                t.apply("conflict"), t.apply("anywhere"), t.apply("inBrowser"), t.apply("none"));
    }

    /** Everything the panel shows, read from the game now. */
    public static List<ControlList.Line> lines(Minecraft mc) {
        List<ControlList.Line> lines = new ArrayList<>(ControlList.build(read(mc), Shortcuts.describe(BrowserSession.maxTabs()), labels()));
        // Phase 7: the controller section, only while controller support is switched on
        if (com.levviata.integratedntwiki.config.WikiConfig.CONTROLLER_ENABLED.get())
            lines.addAll(ControlList.controller(Component.translatable("integratedntwiki.keys.controller").getString()));
        return lines;
    }

    /** The one place that reads the game's registered mappings. */
    private static KeyMapping[] allMappings(Minecraft mc) {
        return mc.options.keyMappings;
    }

    /**
     * Rebinds one of the mod's mappings, like the game's Key Binds screen does (the rules are {@link KeyRebind}'s). Call on the game thread.
     *
     * @param id       the mapping's name ({@link ControlList.Line#id()})
     * @param glfwKey  the new key, or -1 to unbind
     * @param mods     GLFW modifier bits held with it
     * @return false when no such mapping is registered
     */
    public static boolean rebind(Minecraft mc, String id, int glfwKey, int mods) {
        if (id.startsWith(ControlList.Line.PAD_ID)) { // a controller row waiting for a button: Esc puts back the default, any other key cancels
            com.levviata.integratedntwiki.client.PadRuntime.cancelCapture();
            if (glfwKey < 0) com.levviata.integratedntwiki.client.PadRuntime.resetSlot(id.substring(ControlList.Line.PAD_ID.length()));
            return true;
        }
        for (KeyMapping m : allMappings(mc)) {
            if (!m.getName().equals(id) || !m.getName().startsWith(ControlList.MOD_PREFIX)) continue;
            com.levviata.integratedntwiki.client.WikiKeys.rebind(m, glfwKey, mods);
            return true;
        }
        return false;
    }

    /**
     * Phase 7: a controller row was clicked: the next controller press moves its operation there. {@code done} runs on the render thread
     * once that happened (the menu reads its lines again). Clicking another row or a key ({@link #rebind}) ends the wait.
     */
    public static void capturePad(String id, Runnable done) {
        if (!id.startsWith(ControlList.Line.PAD_ID)) return;
        com.levviata.integratedntwiki.client.PadRuntime.capture(id.substring(ControlList.Line.PAD_ID.length()), done);
    }

    /** Ends a controller-button wait (the menu closed, or another row was clicked). */
    public static void cancelPadCapture() {
        com.levviata.integratedntwiki.client.PadRuntime.cancelCapture();
    }

    /**
     * The modifier a mod mapping has by default, as GLFW modifier bits (Shift 1, Ctrl 2, Alt 4), for the Controls menu's reset buttons.
     *
     * <p><b>This table duplicates the defaults declared in {@code client/WikiKeys}</b> (the {@code KeyModifier} argument of each
     * {@code new KeyMapping(...)}), and the two must be kept in step by hand: when a mapping's default modifier is added, changed or
     * removed there, change it here too, and add a case for every new modifier-bound mapping. Why it is a copy: the default <em>key</em> can be
     * read back from the mapping ({@code KeyMapping.getDefaultKey()}, vanilla, so it works on every target), but reading the default
     * <em>modifier</em> back needs a loader API ({@code KeyModifier} is NeoForge / Forge only) that this shared class must not name. A mapping
     * missing from the table falls to {@code default -> 0}, i.e. "no modifier", so a forgotten entry resets to the bare key (for example
     * Ctrl+H would come back as plain H and clash with the lookup key).
     */
    private static int defaultMods(String name) {
        return switch (name) {
            case ControlList.MOD_PREFIX + "openWikiLiquid" -> 2;
            case ControlList.MOD_PREFIX + "openWikiLong", ControlList.MOD_PREFIX + "toggleUrlBar", ControlList.MOD_PREFIX + "openControlList" -> 4;
            default -> 0;
        };
    }

    /** One row back to its default: a mod key mapping to its default key, a controller row to its default button. Game thread. */
    public static void resetRow(Minecraft mc, String id) {
        if (id.startsWith(ControlList.Line.PAD_ID)) {
            com.levviata.integratedntwiki.client.PadRuntime.cancelCapture();
            com.levviata.integratedntwiki.client.PadRuntime.resetSlot(id.substring(ControlList.Line.PAD_ID.length()));
            return;
        }
        for (KeyMapping m : allMappings(mc)) {
            if (!m.getName().equals(id) || !m.getName().startsWith(ControlList.MOD_PREFIX)) continue;
            com.levviata.integratedntwiki.client.WikiKeys.rebind(m, m.getDefaultKey().getValue(), defaultMods(m.getName()));
            return;
        }
    }

    /** Every mod key mapping back to its default key. Game thread. */
    public static void resetKeys(Minecraft mc) {
        for (KeyMapping m : allMappings(mc))
            if (m.getName().startsWith(ControlList.MOD_PREFIX)) resetRow(mc, m.getName());
    }

    /** Every controller row back to its default button. */
    public static void resetController() {
        com.levviata.integratedntwiki.client.PadRuntime.cancelCapture();
        com.levviata.integratedntwiki.client.PadRuntime.resetAll();
    }

    public static List<ControlList.Entry> read(Minecraft mc) {
        List<ControlList.Entry> out = new ArrayList<>();
        KeyMapping[] all = allMappings(mc);
        for (KeyMapping m : all) {
            if (!m.getName().startsWith(ControlList.MOD_PREFIX)) continue;
            List<String> clashes = new ArrayList<>();
            if (!m.isUnbound()) {
                for (KeyMapping o : all) {
                    if (o != m && !o.isUnbound() && m.same(o)) clashes.add(Component.translatable(o.getName()).getString());
                }
            }
            // the "(see controls menu)" wording is for the game's Key Binds screen; in this menu itself the plain name reads better
            String label = m.getName().endsWith(ControlList.CONTROLS_SUFFIX)
                    ? m.getName().substring(0, m.getName().length() - ControlList.CONTROLS_SUFFIX.length()) : m.getName();
            out.add(new ControlList.Entry(m.getName(), Component.translatable(label).getString(),
                    com.levviata.integratedntwiki.client.WikiKeys.keyText(m), m.isUnbound(), clashes));
        }
        out.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        return out;
    }
}
