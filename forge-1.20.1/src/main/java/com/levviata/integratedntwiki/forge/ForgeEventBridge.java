package com.levviata.integratedntwiki.forge;

import com.levviata.integratedntwiki.compat.KeyEvent;
import com.levviata.integratedntwiki.compat.event.ClientTickEvent;
import com.levviata.integratedntwiki.compat.event.NeoForge;
import com.levviata.integratedntwiki.compat.event.RenderFrameEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

/**
 * Feeds Forge 1.20.1's events into the small event bus the shared {@code WikiEvents} subscribes to (see COMPAT.md).
 * Forge events in, same events as NeoForge 26.2 out.
 */
public final class ForgeEventBridge {
    private ForgeEventBridge() {}

    public static void install() {
        // NeoForge ClientTickEvent.Post: after Minecraft.tick()
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) NeoForge.EVENT_BUS.post(new ClientTickEvent.Post());
        });

        // NeoForge RenderFrameEvent.Pre: once per frame, before the frame is rendered
        MinecraftForge.EVENT_BUS.addListener((TickEvent.RenderTickEvent event) -> {
            if (event.phase == TickEvent.Phase.START) NeoForge.EVENT_BUS.post(new RenderFrameEvent.Pre());
        });

        // NeoForge ScreenEvent.KeyPressed.Pre: before the screen handles the key; cancelling swallows it.
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre event) -> {
            com.levviata.integratedntwiki.compat.event.ScreenEvent.KeyPressed.Pre mine =
                    new com.levviata.integratedntwiki.compat.event.ScreenEvent.KeyPressed.Pre(event.getScreen(),
                            new KeyEvent(event.getKeyCode(), event.getScanCode(), event.getModifiers()));
            NeoForge.EVENT_BUS.post(mine);
            if (mine.isCanceled()) event.setCanceled(true);
            // Phase 7: the opt-in keyboard simulation of a controller (only active while controllerDiagnostics is on)
            else if (com.levviata.integratedntwiki.client.PadDiagnostics.key(event.getScreen(), event.getKeyCode(), event.getModifiers(), true)) event.setCanceled(true);
        });
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ScreenEvent.KeyReleased.Pre event) -> {
            if (com.levviata.integratedntwiki.client.PadDiagnostics.key(event.getScreen(), event.getKeyCode(), event.getModifiers(), false)) event.setCanceled(true);
        });

        // The Key Binds screen's tooltips: drawn over the screen after it rendered.
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ScreenEvent.Render.Post event) -> {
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
