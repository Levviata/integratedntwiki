package com.levviata.integratedntwiki.client.jei;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.Identifier;

@JeiPlugin
public class WikiJeiPlugin implements IModPlugin {
    @Override
    public Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath(IntegratedNTWiki.MODID, "jei");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        JeiHover.runtime = runtime;
    }

    @Override
    public void onRuntimeUnavailable() {
        JeiHover.runtime = null;
    }
}
