package com.levviata.integratedntwiki.fabric;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Feeds Fabric's events into the small event bus the shared {@code WikiEvents} subscribes to (see COMPAT.md).
 * The per-frame event is posted by {@code MinecraftMixin}, because Fabric API has no render-frame event.
 */
public final class EventBridge {
    private EventBridge() {}

    public static void install() {
        // NeoForge ClientTickEvent.Post: after Minecraft.tick()
        ClientTickEvents.END_CLIENT_TICK.register(client -> NeoForge.EVENT_BUS.post(new ClientTickEvent.Post()));

        // NeoForge ScreenEvent.KeyPressed.Pre: before the screen handles the key; cancelling swallows it.
        ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) ->
                ScreenKeyboardEvents.allowKeyPress(screen).register((s, keyEvent) -> {
                    ScreenEvent.KeyPressed.Pre event = new ScreenEvent.KeyPressed.Pre(s, keyEvent);
                    NeoForge.EVENT_BUS.post(event);
                    if (event.isCanceled()) return false;
                    // Phase 7: the opt-in keyboard simulation of a controller (NeoForge: ScreenEvent.KeyPressed.Pre in the mod entry point)
                    return !com.levviata.integratedntwiki.client.PadDiagnostics.key(s, keyEvent.key(), keyEvent.modifiers(), true);
                }));
        ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) ->
                ScreenKeyboardEvents.allowKeyRelease(screen).register((s, keyEvent) ->
                        !com.levviata.integratedntwiki.client.PadDiagnostics.key(s, keyEvent.key(), keyEvent.modifiers(), false)));

        // The Key Binds screen's tooltips: drawn over the screen after it rendered.
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) ->
                ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, tickDelta) ->
                {
                    com.levviata.integratedntwiki.client.KeyBindTooltips.render(s, graphics, mouseX, mouseY);
                    com.levviata.integratedntwiki.client.PadDiagnostics.render(s, graphics); // Phase 7 overlay (only while controllerDiagnostics is on)
                }));
    }
}
