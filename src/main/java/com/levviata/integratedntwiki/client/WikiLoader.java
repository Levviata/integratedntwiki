package com.levviata.integratedntwiki.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.material.Fluid;

/** The NeoForge / Forge {@link LoaderBridge} (the members exist in the loader's own patched vanilla classes). Fabric replaces this class. */
final class WikiLoader {
    static final LoaderBridge BRIDGE = new LoaderBridge() {
        @Override public Slot slotUnderMouse(AbstractContainerScreen<?> screen) { return screen.getSlotUnderMouse(); }
        @Override public String fluidName(Fluid fluid) { return fluid.getFluidType().getDescription().getString(); }
    };

    private WikiLoader() {}
}
