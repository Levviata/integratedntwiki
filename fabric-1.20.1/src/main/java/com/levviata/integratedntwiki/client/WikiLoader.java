package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.fabric.FabricCompat;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.material.Fluid;

/** The Fabric {@link LoaderBridge}: the hovered slot comes from an accessor mixin, the fluid name from the lang keys (no fluid types). */
final class WikiLoader {
    static final LoaderBridge BRIDGE = new LoaderBridge() {
        @Override public Slot slotUnderMouse(AbstractContainerScreen<?> screen) { return FabricCompat.hoveredSlot(screen); }
        @Override public String fluidName(Fluid fluid) { return FabricCompat.fluidName(fluid); }
    };

    private WikiLoader() {}
}
