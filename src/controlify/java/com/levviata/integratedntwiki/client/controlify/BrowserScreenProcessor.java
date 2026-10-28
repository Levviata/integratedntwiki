package com.levviata.integratedntwiki.client.controlify;

import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import dev.isxander.controlify.InputMode;
import dev.isxander.controlify.controller.ControllerEntity;
import dev.isxander.controlify.screenop.ScreenProcessor;
import dev.isxander.controlify.virtualmouse.VirtualMouseBehaviour;

/**
 * Controlify's handler for the browser window ({@link ChromiumProofScreen}). Without it Controlify would treat the window like a
 * plain widget screen while this mod reads the same controller: A would also send Enter to the page, B would close the window, and the
 * virtual-mouse toggle would add a second pointer.
 *
 * <p>While this mod drives the window ({@link ControlifyIntegration#thisModDrives()}), every per-tick callback is a no-op (the same
 * thing Controlify's own key-binding screen does to keep itself out) and the virtual mouse is unavailable. Otherwise Controlify's normal
 * behaviour runs with its virtual mouse switched on, which is the only Controlify mode that can work a web page.
 */
final class BrowserScreenProcessor extends ScreenProcessor<ChromiumProofScreen> {
    BrowserScreenProcessor(ChromiumProofScreen screen) {
        super(screen);
    }

    @Override
    public void onControllerUpdate(ControllerEntity controller) {
        if (ControlifyIntegration.thisModDrives()) return;
        super.onControllerUpdate(controller);
    }

    @Override
    public void onInputModeChanged(InputMode mode) {
        if (ControlifyIntegration.thisModDrives()) return; // the default clears or sets the focus of vanilla widgets: not this window's model
        super.onInputModeChanged(mode);
    }

    @Override
    public VirtualMouseBehaviour virtualMouseBehaviour() {
        return ControlifyIntegration.thisModDrives() ? VirtualMouseBehaviour.DISABLED : VirtualMouseBehaviour.ENABLED;
    }
}
