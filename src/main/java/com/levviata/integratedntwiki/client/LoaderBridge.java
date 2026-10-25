package com.levviata.integratedntwiki.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.material.Fluid;

/**
 * The only two places where the loaders differ inside the shared target picking ({@link WikiTargets}): members that NeoForge and
 * Forge patch into vanilla classes and Fabric has to reach another way. Each loader supplies its {@link WikiLoader} (same FQN, its
 * own folder); nothing in the shared code is text-patched any more.
 */
public interface LoaderBridge {
    /** The slot under the mouse in a container screen, or null. */
    Slot slotUnderMouse(AbstractContainerScreen<?> screen);

    /** The player-facing name of a fluid (NeoForge: its fluid type's description). */
    String fluidName(Fluid fluid);
}
