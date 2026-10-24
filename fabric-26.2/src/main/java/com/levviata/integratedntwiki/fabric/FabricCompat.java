package com.levviata.integratedntwiki.fabric;

import com.levviata.integratedntwiki.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.material.Fluid;

/**
 * The two places where the shared {@code WikiTargets} uses a NeoForge-only addition to a vanilla class. The Fabric
 * build rewrites exactly those two call sites to call these (see {@code stageCommonSources} in build.gradle; the build
 * fails if a call site is not found, so the rewrite cannot silently stop applying).
 */
public final class FabricCompat {
    private FabricCompat() {}

    /** NeoForge: {@code AbstractContainerScreen#getSlotUnderMouse()} (patched in). Vanilla only has the protected field. */
    public static Slot hoveredSlot(AbstractContainerScreen<?> screen) {
        return ((AbstractContainerScreenAccessor) screen).integratedntwiki$hoveredSlot();
    }

    /**
     * NeoForge: {@code fluid.getFluidType().getDescription().getString()}, i.e. the translation of
     * {@code fluid_type.<namespace>.<path>}. Fabric has no fluid types, so that same key is tried first (a mod that
     * ships NeoForge lang keys keeps the same article names), then the conventional block / fluid keys, then the name
     * of the fluid's block (what vanilla water and lava use), then the bare registry path.
     */
    public static String fluidName(Fluid fluid) {
        Identifier id = BuiltInRegistries.FLUID.getKey(fluid);
        Language language = Language.getInstance();
        for (String kind : new String[] {"fluid_type", "block", "fluid"}) {
            String key = kind + "." + id.getNamespace() + "." + id.getPath();
            if (language.has(key)) return Component.translatable(key).getString();
        }
        var legacy = fluid.defaultFluidState().createLegacyBlock();
        if (!legacy.isAir()) return legacy.getBlock().getName().getString();
        return id.getPath();
    }
}
