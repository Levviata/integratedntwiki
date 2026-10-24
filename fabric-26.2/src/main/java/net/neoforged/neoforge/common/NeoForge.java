package net.neoforged.neoforge.common;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Fabric-target compatibility shim (see fabric-26.2/COMPAT.md). Not NeoForge's event bus: a minimal, typed bus with
 * exactly the three events the shared {@code WikiEvents} subscribes to, so that file runs unchanged. Fabric's own
 * events are bridged into it by {@code com.levviata.integratedntwiki.fabric.EventBridge}.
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
