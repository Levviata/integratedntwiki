package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.client.jei.JeiHover;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;

/** Works out what the player is pointing at: a hovered stack, or the world object in the crosshair. */
final class WikiTargets {
    private WikiTargets() {}

    static Optional<WikiTarget> hovered(Screen screen) {
        if (screen instanceof AbstractContainerScreen<?> container) {
            Slot slot = container.getSlotUnderMouse();
            if (slot != null && slot.hasItem()) return of(slot.getItem());
        }
        if (!ModList.get().isLoaded("jei")) return Optional.empty();
        return JeiHover.hovered().flatMap(o -> o instanceof ItemStack s ? of(s) : o instanceof FluidStack f ? of(f) : Optional.empty());
    }

    /** Liquid mode targets the fluid in the crosshair; normal mode prefers entities, then blocks. */
    static Optional<WikiTarget> lookedAt(boolean liquid) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return Optional.empty();
        if (liquid) {
            HitResult hit = mc.player.pick(mc.player.blockInteractionRange(), 1F, true);
            if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK)
                return of(mc.level.getFluidState(block.getBlockPos()).getType());
            return Optional.empty();
        }
        Entity entity = mc.crosshairPickEntity;
        if (entity != null)
            return target(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(), entity.getType().getDescription().getString());
        if (mc.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK) {
            var state = mc.level.getBlockState(block.getBlockPos());
            return target(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), state.getBlock().getName().getString());
        }
        return Optional.empty();
    }

    private static Optional<WikiTarget> of(ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        return target(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getHoverName().getString());
    }

    private static Optional<WikiTarget> of(FluidStack stack) {
        return stack.isEmpty() ? Optional.empty() : of(stack.getFluid());
    }

    private static Optional<WikiTarget> of(Fluid fluid) {
        if (fluid == Fluids.EMPTY) return Optional.empty();
        Fluid source = fluid instanceof net.minecraft.world.level.material.FlowingFluid flowing ? flowing.getSource() : fluid;
        return target(BuiltInRegistries.FLUID.getKey(source).toString(), source.getFluidType().getDescription().getString());
    }

    private static Optional<WikiTarget> target(String id, String name) {
        WikiTarget target = new WikiTarget(id, name);
        return target.searchable() ? Optional.of(target) : Optional.empty();
    }
}
