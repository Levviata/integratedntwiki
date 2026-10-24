package net.neoforged.neoforge.client.event;

/** Fabric-target compatibility shim (see fabric-26.2/COMPAT.md): fired by the mixin on {@code Minecraft.renderFrame}. */
public abstract class RenderFrameEvent {
    public static class Pre extends RenderFrameEvent {
        public Pre() {}
    }
}
