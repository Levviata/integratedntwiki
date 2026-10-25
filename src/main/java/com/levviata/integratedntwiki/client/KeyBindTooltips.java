package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.shell.ControlList;
import com.levviata.integratedntwiki.shell.Tooltips;
import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * A tooltip on this mod's rows of the game's Key Binds screen: what the key does, which the long names there cannot say. The screen has
 * no tooltips of its own for its rows, so one is drawn over it after a short hover. Only rows of this mod get one (the texts are
 * {@code integratedntwiki.tip.key.*}, the same as in the browser's Controls panel). The row's mapping is found by type, not by name,
 * because the screen's row class is private. Drawn from {@code ScreenEvent.Render.Foreground}: Minecraft 26.x posts only Background and
 * Foreground for a screen (a listener on {@code Render.Post} never runs there); if the screen ever looks different nothing is shown and nothing breaks.
 */
public final class KeyBindTooltips {
    private static Field mappingField;
    private static Class<?> mappingFieldOwner;
    private static Object hoveredRow;
    private static long hoveredSince;
    private static boolean reported;

    private KeyBindTooltips() {}

    public static void onRender(ScreenEvent.Render.Foreground event) {
        Screen screen = event.getScreen();
        if (!screen.getClass().getSimpleName().equals("KeyBindsScreen")) return;
        try {
            int mx = (int) event.getMouseX(), my = (int) event.getMouseY();
            KeyMapping mapping = null;
            Object row = null;
            for (GuiEventListener child : screen.children()) {
                if (!(child instanceof ContainerObjectSelectionList<?> list) || !list.isMouseOver(mx, my)) continue;
                for (Object entry : list.children()) {
                    row = rowAt((ContainerObjectSelectionList.Entry<?>) entry, my);
                    if (row != null) { mapping = mappingOf(entry); break; }
                }
            }
            if (mapping == null || !mapping.getName().startsWith(ControlList.MOD_PREFIX)) { hoveredRow = null; return; }
            long now = System.currentTimeMillis();
            if (row != hoveredRow) { hoveredRow = row; hoveredSince = now; }
            if (now - hoveredSince < Tooltips.DELAY_MS) return;
            String key = Tooltips.PREFIX + "key." + mapping.getName().substring(ControlList.MOD_PREFIX.length());
            String text = Component.translatable(key).getString();
            if (text.equals(key)) return;
            draw(event, text, mx, my, screen);
        } catch (ReflectiveOperationException | RuntimeException e) {
            hoveredRow = null; // an unexpected screen layout: no tooltip, never a crash in the render loop
            if (!reported) { reported = true; com.levviata.integratedntwiki.WikiLog.warn("Key Binds tooltips are off: {}", e.toString()); }
        }
    }

    /** The row's own widget (its key or reset button) when the pointer is in that widget's row, else null. */
    private static Object rowAt(ContainerObjectSelectionList.Entry<?> entry, int my) {
        for (GuiEventListener c : entry.children()) {
            if (c instanceof AbstractWidget w && my >= w.getY() && my < w.getY() + w.getHeight()) return w;
        }
        return null;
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

    private static void draw(ScreenEvent.Render.Foreground event, String text, int mx, int my, Screen screen) {
        var g = event.getGuiGraphics();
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
