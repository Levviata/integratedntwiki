package com.levviata.integratedntwiki.client.jei;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JEIPlugin;

@JEIPlugin
public class WikiJeiPlugin implements IModPlugin {
    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        JeiHover.runtime = runtime;
    }
}
