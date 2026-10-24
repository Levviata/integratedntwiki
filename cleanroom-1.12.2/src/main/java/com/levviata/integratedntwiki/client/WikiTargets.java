package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.client.jei.JeiHover;
import com.levviata.integratedntwiki.config.WikiConfig;
import java.util.List;
import java.util.Optional;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fml.common.Loader;

/**
 * Works out what the player is pointing at: a hovered stack, or the world object in the crosshair (Cleanroom 1.12.2 version of
 * the shared class; the registries and the ray-casting API are 1.12.2's). Ids are registry names ({@code hbm:...}).
 */
final class WikiTargets {
    private WikiTargets() {}

    static Optional<WikiTarget> hovered(GuiScreen screen) {
        if (screen instanceof GuiContainer container) {
            Slot slot = container.getSlotUnderMouse();
            if (slot != null && slot.getHasStack()) return of(slot.getStack());
        }
        if (!Loader.isModLoaded("jei")) return Optional.empty();
        // JEI hands out ItemStack and FluidStack: the two ingredient types NTM registers.
        return JeiHover.hovered().flatMap(o -> o instanceof ItemStack s ? of(s) : o instanceof FluidStack f ? of(f) : Optional.empty());
    }

    /**
     * What the crosshair points at, within the reach of {@code mode} (its own config value, see {@link WikiConfig#range}). Liquid
     * modes target the fluid; the others prefer an entity, then a block.
     */
    static Optional<WikiTarget> lookedAt(SearchMode mode) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return Optional.empty();
        double range = WikiConfig.range(mode);
        Vec3d eye = mc.player.getPositionEyes(1F);
        Vec3d look = mc.player.getLook(1F);
        Vec3d end = eye.add(look.x * range, look.y * range, look.z * range);
        if (mode.liquid()) {
            RayTraceResult hit = mc.world.rayTraceBlocks(eye, end, true, false, false);
            if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK) {
                IBlockState state = mc.world.getBlockState(hit.getBlockPos());
                Fluid fluid = FluidRegistry.lookupFluidForBlock(state.getBlock());
                if (fluid != null) return of(fluid);
            }
            return Optional.empty();
        }
        RayTraceResult blockHit = mc.world.rayTraceBlocks(eye, end, false, false, true);
        boolean block = blockHit != null && blockHit.typeOfHit == RayTraceResult.Type.BLOCK;
        double blockDistance = block ? blockHit.hitVec.distanceTo(eye) : range;
        Entity entity = entityInSight(mc, eye, end, range, blockDistance);
        if (entity != null) {
            ResourceLocation key = EntityList.getKey(entity);
            if (key != null) return target(key.toString(), entity.getName());
        }
        if (block) {
            IBlockState state = mc.world.getBlockState(blockHit.getBlockPos());
            ResourceLocation key = state.getBlock().getRegistryName();
            if (key != null) {
                ItemStack picked = state.getBlock().getPickBlock(state, blockHit, mc.world, blockHit.getBlockPos(), mc.player);
                return target(key.toString(), picked.isEmpty() ? state.getBlock().getLocalizedName() : picked.getDisplayName());
            }
        }
        return Optional.empty();
    }

    /** Nearest pickable entity along the view ray, closer than {@code maxDistance} (vanilla's crosshair pick, but with our reach). */
    private static Entity entityInSight(Minecraft mc, Vec3d eye, Vec3d end, double range, double maxDistance) {
        var player = mc.player;
        Vec3d reach = end.subtract(eye);
        AxisAlignedBB area = player.getEntityBoundingBox().expand(reach.x, reach.y, reach.z).grow(1.0);
        Entity best = null;
        double bestDistance = maxDistance;
        List<Entity> candidates = mc.world.getEntitiesWithinAABBExcludingEntity(player, area);
        for (Entity e : candidates) {
            if ((e instanceof EntityPlayer p && p.isSpectator()) || !e.canBeCollidedWith() || e == player.getRidingEntity()) continue;
            AxisAlignedBB box = e.getEntityBoundingBox().grow(e.getCollisionBorderSize());
            double d;
            if (box.contains(eye)) d = 0;
            else {
                RayTraceResult hit = box.calculateIntercept(eye, end);
                if (hit == null) continue;
                d = eye.distanceTo(hit.hitVec);
            }
            if (d < bestDistance) { best = e; bestDistance = d; }
        }
        return best;
    }

    private static Optional<WikiTarget> of(ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        ResourceLocation key = stack.getItem().getRegistryName();
        return key == null ? Optional.empty() : target(key.toString(), stack.getDisplayName());
    }

    private static Optional<WikiTarget> of(FluidStack stack) {
        return stack == null || stack.getFluid() == null ? Optional.empty() : of(stack.getFluid());
    }

    /** Forge fluids carry no mod id, so the id is the fluid block's registry name (a fluid without a block is not looked up). */
    private static Optional<WikiTarget> of(Fluid fluid) {
        if (fluid.getBlock() == null || fluid.getBlock().getRegistryName() == null) return Optional.empty();
        String id = fluid.getBlock() instanceof IFluidBlock ? fluid.getBlock().getRegistryName().toString() : "minecraft:" + fluid.getName();
        return target(id, fluid.getLocalizedName(new FluidStack(fluid, 1000)));
    }

    private static Optional<WikiTarget> target(String id, String name) {
        WikiTarget target = new WikiTarget(id, name);
        return target.searchable() ? Optional.of(target) : Optional.empty();
    }
}
