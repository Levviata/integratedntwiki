package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.client.jei.JeiHover;
import com.levviata.integratedntwiki.client.screen.WikiScreen;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Turns key presses (in-game or inside any screen) into wiki lookups. */
public final class WikiEvents {
    private WikiEvents() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(WikiEvents::onScreenKey);
        NeoForge.EVENT_BUS.addListener(WikiEvents::onTick);
    }

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null) return;
        while (WikiKeys.OPEN_CHROMIUM_TEST.consumeClick()) ChromiumProofScreen.open(mc);
        boolean liquid = false, normal = false;
        while (WikiKeys.OPEN_WIKI_LIQUID.consumeClick()) liquid = true;
        while (WikiKeys.OPEN_WIKI.consumeClick()) normal = true;
        if (liquid || normal) open(null, liquid);
    }

    private static void onScreenKey(ScreenEvent.KeyPressed.Pre event) {
        Screen screen = event.getScreen();
        if (screen instanceof WikiScreen || screen instanceof ChromiumProofScreen || typing(screen)) return;
        WikiKeys.Press press = WikiKeys.press(event.getKeyEvent());
        if (press == WikiKeys.Press.NONE) return;
        event.setCanceled(true);
        open(screen, press == WikiKeys.Press.LIQUID);
    }

    private static boolean typing(Screen screen) {
        if (screen.getFocused() instanceof EditBox box && box.isFocused()) return true;
        return ModList.get().isLoaded("jei") && JeiHover.typing();
    }

    /** Opens the browser on whatever is hovered (in a screen) or in the crosshair (in-game). */
    private static void open(Screen parent, boolean liquid) {
        Optional<WikiTarget> target = parent != null ? WikiTargets.hovered(parent) : WikiTargets.lookedAt(liquid);
        WikiScreen.open(parent, target.orElse(null), liquid ? "Nothing liquid to look up here" : "Nothing to look up here");
    }
}
