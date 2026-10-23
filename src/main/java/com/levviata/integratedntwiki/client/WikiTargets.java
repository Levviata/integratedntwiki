package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.client.jei.JeiHover;
import com.levviata.integratedntwiki.config.WikiConfig;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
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
        // JEI hands out ItemStack and (platform) FluidStack: the two ingredient types NTM registers.
        return JeiHover.hovered().flatMap(o -> o instanceof ItemStack s ? of(s) : o instanceof FluidStack f ? of(f) : Optional.empty());
    }

    /**
     * What the crosshair points at, within the reach of {@code mode} (its own config value, see
     * {@link WikiConfig#range}). Liquid modes target the fluid; the others prefer an entity, then a block.
     */
    static Optional<WikiTarget> lookedAt(SearchMode mode) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return Optional.empty();
        double range = WikiConfig.range(mode);
        if (mode.liquid()) {
            HitResult hit = mc.player.pick(range, 1F, true);
            if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK)
                return of(mc.level.getFluidState(block.getBlockPos()).getType());
            return Optional.empty();
        }
        HitResult blockHit = mc.player.pick(range, 1F, false);
        Vec3 eye = mc.player.getEyePosition(1F);
        double blockDistance = blockHit.getType() == HitResult.Type.BLOCK ? blockHit.getLocation().distanceTo(eye) : range;
        Entity entity = entityInSight(mc, eye, range, blockDistance);
        if (entity != null)
            return target(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(), entity.getType().getDescription().getString());
        if (blockHit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK) {
            var state = mc.level.getBlockState(block.getBlockPos());
            return target(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), state.getBlock().getName().getString());
        }
        return Optional.empty();
    }

    /** Nearest pickable entity along the view ray, closer than {@code maxDistance} (vanilla's crosshair pick, but with our reach). */
    private static Entity entityInSight(Minecraft mc, Vec3 eye, double range, double maxDistance) {
        var player = mc.player;
        Vec3 reach = player.getViewVector(1F).scale(range);
        Vec3 end = eye.add(reach);
        AABB area = player.getBoundingBox().expandTowards(reach).inflate(1.0);
        Entity best = null;
        double bestDistance = maxDistance;
        for (Entity e : mc.level.getEntities(player, area, x -> !x.isSpectator() && x.isPickable() && x != player.getVehicle())) {
            AABB box = e.getBoundingBox().inflate(e.getPickRadius());
            double d;
            if (box.contains(eye)) d = 0;
            else {
                Optional<Vec3> hit = box.clip(eye, end);
                if (hit.isEmpty()) continue;
                d = eye.distanceTo(hit.get());
            }
            if (d < bestDistance) { best = e; bestDistance = d; }
        }
        return best;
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
