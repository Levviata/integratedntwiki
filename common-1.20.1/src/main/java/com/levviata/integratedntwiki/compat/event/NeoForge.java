package com.levviata.integratedntwiki.compat.event;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Not NeoForge's event bus: a minimal typed bus with exactly the three events the shared {@code WikiEvents} subscribes to
 * ({@code NeoForge.EVENT_BUS.addListener(...)}), shared by the Forge and Fabric 1.20.1 targets. Each loader feeds it from
 * its own events (see {@code ForgeEventBridge} / {@code FabricEventBridge}).
 */
public final class NeoForge {
    public static final EventBus EVENT_BUS = new EventBus();

    private NeoForge() {}

    public static final class EventBus {
        // One functional interface per event: Consumer<E> overloads would clash after erasure.
        @FunctionalInterface public interface ScreenKeyListener { void accept(ScreenEvent.KeyPressed.Pre event); }
        @FunctionalInterface public interface TickListener { void accept(ClientTickEvent.Post event); }
        @FunctionalInterface public interface FrameListener { void accept(RenderFrameEvent.Pre event); }

        private final List<ScreenKeyListener> screenKeys = new CopyOnWriteArrayList<>();
        private final List<TickListener> ticks = new CopyOnWriteArrayList<>();
        private final List<FrameListener> frames = new CopyOnWriteArrayList<>();

        private EventBus() {}

        public void addListener(ScreenKeyListener listener) { screenKeys.add(listener); }
        public void addListener(TickListener listener) { ticks.add(listener); }
        public void addListener(FrameListener listener) { frames.add(listener); }

        public <E> E post(E event) {
            if (event instanceof ScreenEvent.KeyPressed.Pre e) screenKeys.forEach(l -> l.accept(e));
            else if (event instanceof ClientTickEvent.Post e) ticks.forEach(l -> l.accept(e));
            else if (event instanceof RenderFrameEvent.Pre e) frames.forEach(l -> l.accept(e));
            return event;
        }
    }
}
