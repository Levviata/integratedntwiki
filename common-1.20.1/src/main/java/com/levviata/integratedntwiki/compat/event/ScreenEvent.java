package com.levviata.integratedntwiki.compat.event;

import com.levviata.integratedntwiki.compat.KeyEvent;
import net.minecraft.client.gui.screens.Screen;

/** Only {@code KeyPressed.Pre}, the event the shared {@code WikiEvents} listens to; cancelling it swallows the key. */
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

        /** Fired before the screen sees the key. */
        public static class Pre extends KeyPressed {
            public Pre(Screen screen, KeyEvent keyEvent) {
                super(screen, keyEvent);
            }
        }
    }
}
