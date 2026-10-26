package com.levviata.integratedntwiki.neoforge;

import com.levviata.integratedntwiki.compat.KeyEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Feeds NeoForge 1.21.1's events into the small event bus the shared {@code WikiEvents} subscribes to (the same bus the 1.20.1
 * targets use, so the shared sources stay unchanged apart from the import seams). NeoForge events in, the 26.2-shaped events out:
 * 1.21.1's {@code ScreenEvent.KeyPressed.Pre} exposes key / scancode / modifiers separately, 26.x wraps them in a {@code KeyEvent}.
 */
public final class NeoForgeEventBridge {
    private NeoForgeEventBridge() {}

    public static void install() {
        // ClientTickEvent.Post: after Minecraft.tick()
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) ->
                com.levviata.integratedntwiki.compat.event.NeoForge.EVENT_BUS.post(
                        new com.levviata.integratedntwiki.compat.event.ClientTickEvent.Post()));

        // RenderFrameEvent.Pre: once per frame, before the frame is rendered
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre event) ->
                com.levviata.integratedntwiki.compat.event.NeoForge.EVENT_BUS.post(
                        new com.levviata.integratedntwiki.compat.event.RenderFrameEvent.Pre()));

        // ScreenEvent.KeyPressed.Pre: before the screen handles the key; cancelling swallows it.
        NeoForge.EVENT_BUS.addListener((ScreenEvent.KeyPressed.Pre event) -> {
            com.levviata.integratedntwiki.compat.event.ScreenEvent.KeyPressed.Pre mine =
                    new com.levviata.integratedntwiki.compat.event.ScreenEvent.KeyPressed.Pre(event.getScreen(),
                            new KeyEvent(event.getKeyCode(), event.getScanCode(), event.getModifiers()));
            com.levviata.integratedntwiki.compat.event.NeoForge.EVENT_BUS.post(mine);
            if (mine.isCanceled()) event.setCanceled(true);
            // Phase 7: the opt-in keyboard simulation of a controller (only active while controllerDiagnostics is on)
            else if (com.levviata.integratedntwiki.client.PadDiagnostics.key(event.getScreen(), event.getKeyCode(), event.getModifiers(), true)) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.KeyReleased.Pre event) -> {
            if (com.levviata.integratedntwiki.client.PadDiagnostics.key(event.getScreen(), event.getKeyCode(), event.getModifiers(), false)) event.setCanceled(true);
        });

        // The Key Binds screen's tooltips: drawn over the screen after it rendered.
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) -> {
            // above everything the screen drew: the 1.20/1.21 GUI orders by depth, so lift the tooltip over items (z 100-300)
            var pose = event.getGuiGraphics().pose();
            pose.pushPose();
            pose.translate(0, 0, 400);
            try {
                var extractor = new com.levviata.integratedntwiki.compat.GuiGraphicsExtractor(event.getGuiGraphics());
                com.levviata.integratedntwiki.client.KeyBindTooltips.render(event.getScreen(), extractor, event.getMouseX(), event.getMouseY());
                com.levviata.integratedntwiki.client.PadDiagnostics.render(event.getScreen(), extractor); // Phase 7 overlay
            } finally { pose.popPose(); }
        });
    }
}
