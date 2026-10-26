package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.shell.PadIdentity;
import com.levviata.integratedntwiki.shell.PadSnapshot;

/**
 * Phase 7 (Forge 1.7.10 version of the NeoForge 26.2 class of the same name): there is no controller reader. 1.7.10 ships LWJGL 2
 * whose {@code Controllers} API reports raw buttons and axes with no standard layout and no device identity, so no honest mapping to
 * the PlayStation / Xbox / Switch 2 controls exists without per-device tables this project has no hardware to build or check.
 * The pure controller core and the opt-in keyboard diagnostics still run, so the whole pipeline can be exercised here.
 */
final class GlfwPadSource {
    PadIdentity.Result identity() { return null; }

    String status() { return "no controller reader on Minecraft 1.7.10 (LWJGL 2 has no standard gamepad layout); keyboard diagnostics only"; }

    String deviceName() { return ""; }

    boolean connected() { return false; }

    PadSnapshot poll(boolean swapNintendoFace) { return null; }
}
