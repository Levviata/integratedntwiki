package com.levviata.integratedntwiki.compat.event;

/** Posted by each 1.20.1 loader once per rendered frame (Forge: RenderTickEvent START; Fabric: mixin on Minecraft#runTick). */
public abstract class RenderFrameEvent {
    public static class Pre extends RenderFrameEvent {
        public Pre() {}
    }
}
