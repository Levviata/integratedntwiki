package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.shell.ControlList;
import com.levviata.integratedntwiki.shell.Tooltips;
import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A tooltip on this mod's rows of the game's Key Binds screen: what the key does, which the long names there cannot say. The screen has
 * no tooltips of its own for its rows, so one is drawn over it after a short hover. Only rows of this mod get one (the texts are
 * {@code integratedntwiki.tip.key.*}, the same as in the browser's Controls panel).
 * <p>
 * Loader-neutral: each loader's glue calls {@link #render} once per frame for the open screen, after it is drawn (NeoForge
 * {@code ScreenEvent.Render.Foreground} on 26.x / {@code Render.Post} earlier, Forge's {@code Render.Post}, Fabric's {@code afterRender}).
 * The screen is recognised by its shape, not its name (class names differ per mapping): a selection list whose rows hold a
 * {@code KeyMapping}. The row's mapping is found by field type because the row class is private; if a screen ever looks different
 * nothing is shown and nothing breaks. The pointer is matched with the row's own {@code isMouseOver}: a row scrolled out of view keeps
 * the positions its buttons had when last drawn, so matching on the buttons picks the wrong row.
 */
public final class KeyBindTooltips {
    private static Field mappingField;
    private static Class<?> mappingFieldOwner;
    private static Object hoveredRow;
    private static long hoveredSince;
    private static boolean reported;

    private KeyBindTooltips() {}

    public static void render(Screen screen, GuiGraphicsExtractor g, int mx, int my) {
        try {
            KeyMapping mapping = null;
            Object row = null;
            for (GuiEventListener child : screen.children()) {
                if (!(child instanceof ContainerObjectSelectionList<?> list) || !list.isMouseOver(mx, my)) continue;
                // The entry's own rectangle is kept current for every entry; its buttons only move when it is drawn, so an entry scrolled
                // out of view keeps the buttons' old positions and would match the wrong row.
                // A row is a full-width band: the long key names are drawn to the left of the row's clickable part on 1.20 and older, so the row
                // is picked by the pointer's height only (tested at the middle of the row), not by where along it the pointer is.
                int cx = list.getRowLeft() + list.getRowWidth() / 2;
                for (ContainerObjectSelectionList.Entry<?> entry : list.children()) {
                    if (!entry.isMouseOver(cx, my)) continue;
                    row = entry;
                    mapping = mappingOf(entry);
                    break;
                }
            }
            if (mapping == null || !mapping.getName().startsWith(ControlList.MOD_PREFIX)) { hoveredRow = null; return; }
            long now = System.currentTimeMillis();
            if (row != hoveredRow) { hoveredRow = row; hoveredSince = now; }
            if (now - hoveredSince < Tooltips.DELAY_MS) return;
            String key = Tooltips.keyTip(mapping.getName());
            String text = Component.translatable(key).getString();
            if (text.equals(key)) return;
            draw(g, text, mx, my, screen);
        } catch (ReflectiveOperationException | RuntimeException e) {
            hoveredRow = null; // an unexpected screen layout: no tooltip, never a crash in the render loop
            if (!reported) { reported = true; com.levviata.integratedntwiki.WikiLog.warn("Key Binds tooltips are off: {}", e.toString()); }
        }
    }

    private static KeyMapping mappingOf(Object entry) throws ReflectiveOperationException {
        Class<?> type = entry.getClass();
        if (mappingFieldOwner != type) {
            mappingFieldOwner = type;
            mappingField = null;
            for (Field f : type.getDeclaredFields()) {
                if (f.getType() == KeyMapping.class) { f.setAccessible(true); mappingField = f; break; }
            }
        }
        return mappingField == null ? null : (KeyMapping) mappingField.get(entry);
    }

    private static void draw(GuiGraphicsExtractor g, String text, int mx, int my, Screen screen) {
        g.nextStratum(); // a layer of its own, above the list and its buttons
        var font = Minecraft.getInstance().font;
        List<String> lines = Tooltips.wrap(text, Math.max(80, Math.min(220, screen.width / 2)), font::width);
        int w = 0;
        for (String l : lines) w = Math.max(w, font.width(l));
        w += 8;
        int lineH = font.lineHeight + 1, h = lines.size() * lineH + 5;
        int x = Math.max(2, Math.min(mx + 8, screen.width - w - 2));
        int y = my + 18 + h > screen.height ? Math.max(2, my - h - 4) : my + 18;
        g.fill(x, y, x + w, y + h, 0xFF5A5A5A);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF171717);
        for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x + 4, y + 3 + i * lineH, 0xFFE6E6E6, false);
    }
}
