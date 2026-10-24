package net.neoforged.neoforge.fluids;

import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Fabric-target compatibility shim (see fabric-26.2/COMPAT.md). The shared {@code WikiTargets} only asks a fluid
 * stack for its fluid, so this carries just that. {@code JeiHover} (Fabric variant) converts JEI's Fabric fluid
 * ingredient into this type; the amount is irrelevant for a wiki lookup.
 */
public final class FluidStack {
    private final Fluid fluid;

    public FluidStack(Fluid fluid) {
        this.fluid = fluid == null ? Fluids.EMPTY : fluid;
    }

    public Fluid getFluid() {
        return fluid;
    }

    public boolean isEmpty() {
        return fluid == Fluids.EMPTY;
    }
}
