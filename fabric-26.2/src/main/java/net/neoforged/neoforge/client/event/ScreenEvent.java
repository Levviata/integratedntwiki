package net.neoforged.neoforge.client.event;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** Fabric-target compatibility shim (see fabric-26.2/COMPAT.md): only {@code KeyPressed.Pre}, which the shared code listens to. */
public abstract class ScreenEvent {
    private final Screen screen;
    private boolean canceled;

    protected ScreenEvent(Screen screen) {
        this.screen = screen;
    }

    public Screen getScreen() {
        return screen;
    }

    public boolean isCanceled() {
        return canceled;
    }

    public void setCanceled(boolean canceled) {
        this.canceled = canceled;
    }

    public abstract static class KeyPressed extends ScreenEvent {
        private final KeyEvent keyEvent;

        protected KeyPressed(Screen screen, KeyEvent keyEvent) {
            super(screen);
            this.keyEvent = keyEvent;
        }

        public KeyEvent getKeyEvent() {
            return keyEvent;
        }

        /** Fired before the screen sees the key; cancelling stops the screen from handling it. */
        public static class Pre extends KeyPressed {
            public Pre(Screen screen, KeyEvent keyEvent) {
                super(screen, keyEvent);
            }
        }
    }
}
