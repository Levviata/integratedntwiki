package com.levviata.integratedntwiki.compat;

import java.util.function.BiFunction;
import net.minecraft.client.gui.GuiScreen;

/**
 * Stand-in for the 26.x {@code EditBox}: a single-line text field with caret, selection (shift+arrows, Ctrl+A), clipboard
 * (Ctrl+C/X/V), Home/End/Delete/Backspace, a hint shown while empty and unfocused, and an optional display formatter (password
 * mask). 1.12.2's own text field cannot mask its text, hence this class.
 */
public final class EditBox extends AbstractWidget {
    private final Font font;
    private String value = "";
    private int cursor, anchor, scroll, maxLength = 32;
    private Component hint;
    private BiFunction<String, Integer, FormattedCharSequence> formatter;

    public EditBox(Font font, int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
        this.font = font;
    }

    public void setMaxLength(int max) {
        maxLength = max;
        if (value.length() > max) setValue(value.substring(0, max));
    }

    public void setHint(Component hint) { this.hint = hint; }

    public void addFormatter(BiFunction<String, Integer, FormattedCharSequence> formatter) { this.formatter = formatter; }

    public String getValue() { return value; }

    public void setValue(String text) {
        value = text.length() > maxLength ? text.substring(0, maxLength) : text;
        cursor = anchor = value.length();
        scroll = 0;
    }

    private String shown() {
        return formatter == null ? value : formatter.apply(value, 0).toString();
    }

    @Override
    public boolean isFocusable() { return true; }

    private boolean hasSelection() { return cursor != anchor; }

    private void insert(String text) {
        int from = Math.min(cursor, anchor), to = Math.max(cursor, anchor);
        String next = value.substring(0, from) + text + value.substring(to);
        if (next.length() > maxLength) return;
        value = next;
        cursor = anchor = from + text.length();
    }

    private void move(int to, boolean select) {
        cursor = Math.max(0, Math.min(value.length(), to));
        if (!select) anchor = cursor;
    }

    @Override
    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        if (!visible) return;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        g.fill(x, y, x + w, y + h, isFocused() ? 0xFFFFFFFF : 0xFFA0A0A0);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000);
        int ty = y + (h - font.lineHeight) / 2, room = w - 8;
        String text = shown();
        if (text.isEmpty() && !isFocused() && hint != null) {
            g.text(font, hint.getString(), x + 4, ty, 0xFF707070, true);
            return;
        }
        if (cursor < scroll) scroll = cursor;
        while (scroll < cursor && font.width(text.substring(scroll, Math.min(cursor, text.length()))) > room) scroll++;
        String visibleText = font.renderer().trimStringToWidth(text.substring(Math.min(scroll, text.length())), room);
        if (hasSelection()) {
            int a = Math.max(scroll, Math.min(cursor, anchor)), b = Math.min(scroll + visibleText.length(), Math.max(cursor, anchor));
            if (b > a) {
                int sx = x + 4 + font.width(text.substring(scroll, a)), ex = x + 4 + font.width(text.substring(scroll, b));
                g.fill(sx, ty - 1, ex, ty + font.lineHeight, 0xFF3060C0);
            }
        }
        g.text(font, visibleText, x + 4, ty, 0xFFE0E0E0, true);
        if (isFocused() && (System.currentTimeMillis() / 500) % 2 == 0) {
            int cx = x + 4 + font.width(text.substring(Math.min(scroll, text.length()), Math.min(cursor, text.length())));
            g.fill(cx, ty - 1, cx + 1, ty + font.lineHeight, 0xFFFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!isMouseOver(mx, my)) return false;
        if (button == 0) {
            String text = shown();
            int rel = (int) mx - getX() - 4, at = scroll;
            while (at < text.length() && font.width(text.substring(scroll, at + 1)) <= rel) at++;
            move(at, false);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!isFocused() || !visible) return false;
        boolean ctrl = (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
        int key = event.key();
        if (ctrl) {
            if (key == GLFW.GLFW_KEY_A) { anchor = 0; cursor = value.length(); return true; }
            if (key == GLFW.GLFW_KEY_C) { if (hasSelection()) GuiScreen.setClipboardString(value.substring(Math.min(cursor, anchor), Math.max(cursor, anchor))); return true; }
            if (key == GLFW.GLFW_KEY_X) {
                if (hasSelection()) { GuiScreen.setClipboardString(value.substring(Math.min(cursor, anchor), Math.max(cursor, anchor))); insert(""); }
                return true;
            }
            if (key == GLFW.GLFW_KEY_V) { insert(GuiScreen.getClipboardString().replaceAll("[\\r\\n]", "")); return true; }
        }
        switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE:
                if (!hasSelection() && cursor > 0) anchor = cursor - 1;
                insert("");
                return true;
            case GLFW.GLFW_KEY_DELETE:
                if (!hasSelection() && cursor < value.length()) anchor = cursor + 1;
                insert("");
                return true;
            case GLFW.GLFW_KEY_LEFT: move(cursor - 1, shift); return true;
            case GLFW.GLFW_KEY_RIGHT: move(cursor + 1, shift); return true;
            case GLFW.GLFW_KEY_HOME: move(0, shift); return true;
            case GLFW.GLFW_KEY_END: move(value.length(), shift); return true;
            default: return false;
        }
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!isFocused() || !visible || event.codepoint() < 32 || event.codepoint() == 127) return false;
        insert(new String(Character.toChars(event.codepoint())));
        return true;
    }
}
