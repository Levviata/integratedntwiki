package com.levviata.integratedntwiki.fabric;

import com.levviata.integratedntwiki.compat.KeyEvent;
import com.levviata.integratedntwiki.compat.event.ClientTickEvent;
import com.levviata.integratedntwiki.compat.event.NeoForge;
import com.levviata.integratedntwiki.compat.event.ScreenEvent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;

/**
 * Feeds Fabric API (0.92, 1.20.1) events into the small event bus the shared {@code WikiEvents} subscribes to.
 * The per-frame event is posted by {@code MinecraftMixin}, because Fabric API has no render-frame event.
 */
public final class FabricEventBridge {
    private FabricEventBridge() {}

    public static void install() {
        // NeoForge ClientTickEvent.Post: after Minecraft.tick()
        ClientTickEvents.END_CLIENT_TICK.register(client -> NeoForge.EVENT_BUS.post(new ClientTickEvent.Post()));

        // NeoForge ScreenEvent.KeyPressed.Pre: before the screen handles the key; cancelling swallows it.
        ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) ->
                ScreenKeyboardEvents.allowKeyPress(screen).register((s, key, scancode, modifiers) -> {
                    ScreenEvent.KeyPressed.Pre event = new ScreenEvent.KeyPressed.Pre(s, new KeyEvent(key, scancode, modifiers));
                    NeoForge.EVENT_BUS.post(event);
                    if (event.isCanceled()) return false;
                    // Phase 7: the opt-in keyboard simulation of a controller (only active while controllerDiagnostics is on)
                    return !com.levviata.integratedntwiki.client.PadDiagnostics.key(s, key, modifiers, true);
                }));
        ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) ->
                ScreenKeyboardEvents.allowKeyRelease(screen).register((s, key, scancode, modifiers) ->
                        !com.levviata.integratedntwiki.client.PadDiagnostics.key(s, key, modifiers, false)));

        // The Key Binds screen's tooltips: drawn over the screen after it rendered.
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) ->
                ScreenEvents.afterRender(screen).register((s, graphics, mouseX, mouseY, tickDelta) -> {
                    // above everything the screen drew: the 1.20 GUI orders by depth, so lift the tooltip over items
                    graphics.pose().pushPose();
                    graphics.pose().translate(0, 0, 400);
                    try {
                        var extractor = new com.levviata.integratedntwiki.compat.GuiGraphicsExtractor(graphics);
                        com.levviata.integratedntwiki.client.KeyBindTooltips.render(s, extractor, mouseX, mouseY);
                        com.levviata.integratedntwiki.client.PadDiagnostics.render(s, extractor); // Phase 7 overlay
                    } finally { graphics.pose().popPose(); }
                }));
    }
}
