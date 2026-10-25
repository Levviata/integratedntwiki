package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.shell.ControlList;
import com.levviata.integratedntwiki.shell.Tooltips;
import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiControls;
import net.minecraft.client.gui.GuiKeyBindingList;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import java.lang.reflect.Method;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.opengl.GL11;

/**
 * A tooltip on this mod's rows of the game's Controls screen (Forge 1.7.10): what the key does, which the long names there cannot say.
 * Drawn over the screen after a short hover; only rows of this mod get one (the texts are {@code integratedntwiki.tip.key.*}, the same as in
 * the browser's Controls panel). The row's key binding is found by field type because the row class is private. The 26.x / 1.20-1.21
 * versions share one class for this ({@code client/KeyBindTooltips} in the common sources); this one replaces it here, because the
 * old Controls screen has no widget tree.
 */
public final class KeyBindTooltips {
    private static Object hoveredRow;
    private static long hoveredSince;
    private static boolean reported;
    private static Field listField, bindingField;
    private static Class<?> bindingOwner;

    private KeyBindTooltips() {}

    /** Called by {@code WikiEvents.register()}. */
    public static void register() {
        MinecraftForge.EVENT_BUS.register(new KeyBindTooltips.Handler());
    }

    public static final class Handler {
        @SubscribeEvent
        public void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
            render(event.gui, event.mouseX, event.mouseY);
        }
    }

    private static void render(GuiScreen gui, int mx, int my) {
        if (!(gui instanceof GuiControls)) { hoveredRow = null; return; }
        try {
            GuiKeyBindingList list = listOf(gui);
            KeyBinding binding = null;
            Object row = null;
            if (list != null) {
                int slot = bandSlot(list, gui, my);
                if (slot >= 0) {
                    row = entryAt(list, slot);
                    binding = bindingOf(row);
                }
            }
            if (binding == null || !binding.getKeyDescription().startsWith(ControlList.MOD_PREFIX)) { hoveredRow = null; return; }
            long now = System.currentTimeMillis();
            if (row != hoveredRow) { hoveredRow = row; hoveredSince = now; }
            if (now - hoveredSince < Tooltips.DELAY_MS) return;
            String key = Tooltips.keyTip(binding.getKeyDescription());
            String text = I18n.format(key);
            if (text.equals(key)) return;
            draw(gui, text, mx, my);
        } catch (Exception e) {
            hoveredRow = null; // an unexpected screen layout: no tooltip, never a crash in the render loop
            if (!reported) { reported = true; com.levviata.integratedntwiki.WikiLog.warn("Controls tooltips are off: {}", e.toString()); }
        }
    }

    private static GuiKeyBindingList listOf(GuiScreen gui) throws IllegalAccessException {
        if (listField == null) {
            for (Field f : GuiControls.class.getDeclaredFields()) {
                if (f.getType() == GuiKeyBindingList.class) { f.setAccessible(true); listField = f; break; }
            }
        }
        return listField == null ? null : (GuiKeyBindingList) listField.get(gui);
    }

    private static KeyBinding bindingOf(Object entry) throws IllegalAccessException {
        if (entry == null) return null;
        Class<?> type = entry.getClass();
        if (bindingOwner != type) {
            bindingOwner = type;
            bindingField = null;
            for (Field f : type.getDeclaredFields()) {
                if (f.getType() == KeyBinding.class) { f.setAccessible(true); bindingField = f; break; }
            }
        }
        return bindingField == null ? null : (KeyBinding) bindingField.get(entry);
    }

    // GuiSlot.getSlotIndexFromScreenCoords and GuiListExtended.getListEntry: asked by name, the development name or the obfuscated
    // one, because the mappings in use here do not name both (a reflective call is not renamed by the build).
    private static Method slotMethod, entryMethod;

    private static Method find(Class<?> type, Class<?>[] args, String... names) {
        for (String n : names) {
            try { return type.getMethod(n, args); } catch (NoSuchMethodException ignored) { }
        }
        return null;
    }

    private static int slotAt(GuiKeyBindingList list, int mx, int my) throws Exception {
        if (slotMethod == null) slotMethod = find(list.getClass(), new Class<?>[] {int.class, int.class}, "getSlotIndexFromScreenCoords", "func_148124_c");
        return slotMethod == null ? -1 : ((Integer) slotMethod.invoke(list, mx, my)).intValue();
    }

    /** The row at this height whatever the pointer's x: long key names are drawn left of the row's clickable part, and the list is wider than the screen. */
    private static int bandSlot(GuiKeyBindingList list, GuiScreen gui, int my) throws Exception {
        int slot = slotAt(list, gui.width / 2 + 22, my); // the list is 45 wider than the screen, so its middle is a little right of the screen's
        for (int x = 0; slot < 0 && x <= gui.width + 45; x += 6) slot = slotAt(list, x, my);
        return slot;
    }

    private static Object entryAt(GuiKeyBindingList list, int slot) throws Exception {
        if (entryMethod == null) entryMethod = find(list.getClass(), new Class<?>[] {int.class}, "getListEntry", "func_148180_b");
        return entryMethod == null ? null : entryMethod.invoke(list, slot);
    }

    private static void draw(GuiScreen gui, String text, int mx, int my) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        List<String> lines = Tooltips.wrap(text, Math.max(80, Math.min(220, gui.width / 2)), font::getStringWidth);
        int w = 0;
        for (String l : lines) w = Math.max(w, font.getStringWidth(l));
        w += 8;
        int lineH = font.FONT_HEIGHT + 1, h = lines.size() * lineH + 5;
        int x = Math.max(2, Math.min(mx + 8, gui.width - w - 2));
        int y = my + 18 + h > gui.height ? Math.max(2, my - h - 4) : my + 18;
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glPushMatrix();
        GL11.glTranslatef(0F, 0F, 300F);
        Gui.drawRect(x, y, x + w, y + h, 0xFF5A5A5A);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF171717);
        for (int i = 0; i < lines.size(); i++) font.drawString(lines.get(i), x + 4, y + 3 + i * lineH, 0xFFE6E6E6);
        GL11.glPopMatrix();
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }
}
