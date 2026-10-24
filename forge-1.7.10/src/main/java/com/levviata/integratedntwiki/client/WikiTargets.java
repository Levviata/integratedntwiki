package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.config.WikiConfig;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.relauncher.ReflectionHelper;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

/**
 * Works out what the player is pointing at: a hovered stack, or the world object in the crosshair (Forge 1.7.10 version of the shared
 * class; the registries and the ray-casting API are 1.7.10's). Ids are registry names ({@code hbm:...}). The hovered stack comes from
 * NotEnoughItems when it is loaded (its item panel, bookmarks and recipe screens are not container slots), else from the container slot.
 */
final class WikiTargets {
    private WikiTargets() {}

    static Optional<WikiTarget> hovered(GuiScreen screen) {
        if (screen instanceof GuiContainer container) {
            ItemStack nei = neiStackUnderMouse(container);
            if (nei != null) return of(nei);
            Slot slot = slotUnderMouse(container);
            if (slot != null && slot.getHasStack()) return of(slot.getStack());
        }
        return Optional.empty();
    }

    /** True while the player types in NEI's search field (so H must not open the wiki). */
    static boolean neiTyping() {
        if (!Loader.isModLoaded("NotEnoughItems")) return false;
        try {
            Object field = Class.forName("codechicken.nei.LayoutManager").getField("searchField").get(null);
            return field != null && Boolean.TRUE.equals(field.getClass().getMethod("focused").invoke(field));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static ItemStack neiStackUnderMouse(GuiContainer container) {
        if (!Loader.isModLoaded("NotEnoughItems")) return null;
        try {
            Method m = Class.forName("codechicken.nei.guihook.GuiContainerManager").getMethod("getStackMouseOver", GuiContainer.class);
            return (ItemStack) m.invoke(null, container);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** {@code GuiContainer#getSlotAtPosition} is protected in 1.7.10: reached through FML's reflection helper (MCP and SRG names). */
    private static Slot slotUnderMouse(GuiContainer container) {
        try {
            Method m = ReflectionHelper.findMethod(GuiContainer.class, container, new String[] {"getSlotAtPosition", "func_146975_c"}, int.class, int.class);
            Minecraft mc = Minecraft.getMinecraft();
            int x = org.lwjgl.input.Mouse.getX() * container.width / mc.displayWidth;
            int y = container.height - org.lwjgl.input.Mouse.getY() * container.height / mc.displayHeight - 1;
            return (Slot) m.invoke(container, x, y);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * What the crosshair points at, within the reach of {@code mode} (its own config value, see {@link WikiConfig#range}). Liquid
     * modes target the fluid; the others prefer an entity, then a block.
     */
    static Optional<WikiTarget> lookedAt(SearchMode mode) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) return Optional.empty();
        double range = WikiConfig.range(mode);
        Vec3 eye = mc.thePlayer.getPosition(1F);
        Vec3 look = mc.thePlayer.getLook(1F);
        Vec3 end = eye.addVector(look.xCoord * range, look.yCoord * range, look.zCoord * range);
        if (mode.liquid()) {
            MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(eye, end, true);
            if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                Block block = mc.theWorld.getBlock(hit.blockX, hit.blockY, hit.blockZ);
                Fluid fluid = FluidRegistry.lookupFluidForBlock(block);
                if (fluid != null) return of(fluid);
            }
            return Optional.empty();
        }
        MovingObjectPosition blockHit = mc.theWorld.rayTraceBlocks(eye, end, false);
        boolean block = blockHit != null && blockHit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK;
        double blockDistance = block ? blockHit.hitVec.distanceTo(eye) : range;
        Entity entity = entityInSight(mc, eye, end, blockDistance);
        if (entity != null) {
            String name = EntityList.getEntityString(entity);
            if (name != null) {
                EntityRegistry.EntityRegistration reg = EntityRegistry.instance().lookupModSpawn(entity.getClass(), true);
                String id = (reg != null ? reg.getContainer().getModId() : "minecraft") + ":" + name;
                return target(id, entity.getCommandSenderName());
            }
        }
        if (block) {
            Block found = mc.theWorld.getBlock(blockHit.blockX, blockHit.blockY, blockHit.blockZ);
            String id = Block.blockRegistry.getNameForObject(found);
            if (id != null) {
                ItemStack picked = found.getPickBlock(blockHit, mc.theWorld, blockHit.blockX, blockHit.blockY, blockHit.blockZ);
                return target(id, picked != null ? picked.getDisplayName() : found.getLocalizedName());
            }
        }
        return Optional.empty();
    }

    /** Nearest pickable entity along the view ray, closer than {@code maxDistance} (vanilla's crosshair pick, but with our reach). */
    private static Entity entityInSight(Minecraft mc, Vec3 eye, Vec3 end, double maxDistance) {
        EntityPlayer player = mc.thePlayer;
        AxisAlignedBB area = player.boundingBox.addCoord(end.xCoord - eye.xCoord, end.yCoord - eye.yCoord, end.zCoord - eye.zCoord).expand(1.0, 1.0, 1.0);
        Entity best = null;
        double bestDistance = maxDistance;
        @SuppressWarnings("unchecked")
        List<Entity> candidates = mc.theWorld.getEntitiesWithinAABBExcludingEntity(player, area);
        for (Entity e : candidates) {
            if (!e.canBeCollidedWith() || e == player.ridingEntity) continue;
            float border = e.getCollisionBorderSize();
            AxisAlignedBB box = e.boundingBox.expand(border, border, border);
            double d;
            if (box.isVecInside(eye)) d = 0;
            else {
                MovingObjectPosition hit = box.calculateIntercept(eye, end);
                if (hit == null) continue;
                d = eye.distanceTo(hit.hitVec);
            }
            if (d < bestDistance) { best = e; bestDistance = d; }
        }
        return best;
    }

    private static Optional<WikiTarget> of(ItemStack stack) {
        Item item = stack.getItem();
        String id = item == null ? null : Item.itemRegistry.getNameForObject(item);
        return id == null ? Optional.empty() : target(id, stack.getDisplayName());
    }

    /** Forge fluids carry no mod id, so the id is the fluid block's registry name (a fluid without a block is not looked up). */
    private static Optional<WikiTarget> of(Fluid fluid) {
        Block block = fluid.getBlock();
        String id = block == null ? null : Block.blockRegistry.getNameForObject(block);
        return id == null ? Optional.empty() : target(id, fluid.getLocalizedName());
    }

    private static Optional<WikiTarget> target(String id, String name) {
        WikiTarget target = new WikiTarget(id, name);
        return target.searchable() ? Optional.of(target) : Optional.empty();
    }
}
