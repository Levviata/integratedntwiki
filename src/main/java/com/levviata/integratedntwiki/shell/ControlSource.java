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
        return ControlList.build(read(mc), Shortcuts.describe(BrowserSession.maxTabs()), labels());
    }

    public static List<ControlList.Entry> read(Minecraft mc) {
        List<ControlList.Entry> out = new ArrayList<>();
        KeyMapping[] all = mc.options.keyMappings;
        for (KeyMapping m : all) {
            if (!m.getName().startsWith(ControlList.MOD_PREFIX)) continue;
            List<String> clashes = new ArrayList<>();
            if (!m.isUnbound()) {
                for (KeyMapping o : all) {
                    if (o != m && !o.isUnbound() && m.same(o)) clashes.add(Component.translatable(o.getName()).getString());
                }
            }
            out.add(new ControlList.Entry(m.getName(), Component.translatable(m.getName()).getString(),
                    com.levviata.integratedntwiki.client.WikiKeys.keyText(m), m.isUnbound(), clashes));
        }
        out.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        return out;
    }
}
