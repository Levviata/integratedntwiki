package com.levviata.integratedntwiki.mixin;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric API has no per-frame client event; NeoForge's {@code RenderFrameEvent.Pre} is posted here instead. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "renderFrame(Z)V", at = @At("HEAD"))
    private void integratedntwiki$renderFramePre(boolean advanceGameTime, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderFrameEvent.Pre());
    }
}
