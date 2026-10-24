package com.levviata.integratedntwiki.compat;

/** Stand-in for the 26.x {@code AbstractWidget}: a rectangle that draws itself and takes the mouse and the keyboard when focused. */
public abstract class AbstractWidget {
    private int x, y, width, height;
    public boolean visible = true;
    public boolean active = true;
    private boolean focused;
    private Component message;

    protected AbstractWidget(int x, int y, int width, int height, Component message) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.message = message;
    }

    public int getX() { return x; }
    public int getY() { return y; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public void setX(int x) { this.x = x; }
    public void setY(int y) { this.y = y; }
    public void setWidth(int width) { this.width = width; }
    public Component getMessage() { return message; }
    public void setMessage(Component message) { this.message = message; }

    /** Whether a click on this widget gives it the keyboard (text fields do, buttons do not). */
    public boolean isFocusable() { return false; }

    public boolean isFocused() { return focused; }

    public void setFocused(boolean focused) { this.focused = focused; }

    public boolean isMouseOver(double mx, double my) {
        return visible && mx >= x && mx < x + width && my >= y && my < y + height;
    }

    public abstract void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick);

    public boolean mouseClicked(double mx, double my, int button) { return false; }

    public boolean keyPressed(KeyEvent event) { return false; }

    public boolean charTyped(CharacterEvent event) { return false; }
}
