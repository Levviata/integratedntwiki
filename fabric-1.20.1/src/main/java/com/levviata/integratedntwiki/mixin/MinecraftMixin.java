package com.levviata.integratedntwiki.mixin;

import com.levviata.integratedntwiki.compat.event.NeoForge;
import com.levviata.integratedntwiki.compat.event.RenderFrameEvent;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric API has no per-frame client event; the frame event is posted here, at the head of 1.20.1's {@code Minecraft#runTick}. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "runTick(Z)V", at = @At("HEAD"))
    private void integratedntwiki$frame(boolean renderLevel, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderFrameEvent.Pre());
    }
}
