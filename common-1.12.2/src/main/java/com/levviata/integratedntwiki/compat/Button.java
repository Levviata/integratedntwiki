package com.levviata.integratedntwiki.compat;

/** Stand-in for the 26.x {@code Button} (and its builder): a labelled push button drawn in the GUI's flat style. */
public final class Button extends AbstractWidget {
    @FunctionalInterface
    public interface OnPress {
        void onPress(Button button);
    }

    private final OnPress onPress;
    private final Font font = Minecraft.getInstance().font();

    private Button(int x, int y, int w, int h, Component message, OnPress onPress) {
        super(x, y, w, h, message);
        this.onPress = onPress;
    }

    public static Builder builder(Component message, OnPress onPress) {
        return new Builder(message, onPress);
    }

    public static final class Builder {
        private final Component message;
        private final OnPress onPress;
        private int x, y, w = 150, h = 20;

        private Builder(Component message, OnPress onPress) {
            this.message = message;
            this.onPress = onPress;
        }

        public Builder bounds(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            return this;
        }

        public Button build() {
            return new Button(x, y, w, h, message, onPress);
        }
    }

    @Override
    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        if (!visible) return;
        boolean hover = isMouseOver(mouseX, mouseY);
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        g.fill(x, y, x + w, y + h, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hover ? 0xFF6F6F8F : 0xFF4A4A4A);
        String text = getMessage().getString();
        g.text(font, text, x + (w - font.width(text)) / 2, y + (h - font.lineHeight) / 2, active ? 0xFFFFFFFF : 0xFFA0A0A0, true);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!visible || !active || button != 0 || !isMouseOver(mx, my)) return false;
        onPress.onPress(this);
        return true;
    }
}
