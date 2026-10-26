package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import com.levviata.integratedntwiki.shell.PadControl;
import com.levviata.integratedntwiki.shell.PadLog;
import com.levviata.integratedntwiki.shell.PadMapper;
import com.levviata.integratedntwiki.shell.PadService;
import com.levviata.integratedntwiki.shell.PadSnapshot;
import com.levviata.integratedntwiki.shell.PadTarget;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Phase 7: the opt-in controller diagnostics (config option {@code controllerDiagnostics}). While it is on and a browser window is
 * open, the keyboard plays the part of a controller (the layout is {@link com.levviata.integratedntwiki.shell.PadDiagnosticKeys}) and
 * an overlay lists what the pipeline did with each input: profile, control as the platform prints it, raw value, browser operation, outcome.
 * It exercises the same {@link PadService} a real controller uses, so it shows what a controller input WOULD do; it is not hardware evidence.
 */
public final class PadDiagnostics {
    private PadDiagnostics() {}

    /**
     * Loader-neutral, like {@link KeyBindTooltips}: each loader's glue calls these for the open screen (NeoForge:
     * {@code ScreenEvent.KeyPressed.Pre} / {@code KeyReleased.Pre} / {@code Render.Foreground}, registered in the mod entry point).
     *
     * @return true if the key belongs to the simulated controller and must not reach the page
     */
    public static boolean key(Screen screen, int key, int modifiers, boolean pressed) {
        if (!active(screen)) return false;
        if (pressed && (modifiers & 6) != 0) return false; // Ctrl / Alt chords stay the real shortcuts
        return PadRuntime.keys().key(key, pressed);
    }

    private static boolean active(Screen screen) {
        return screen instanceof ChromiumProofScreen && PadRuntime.diagnostics();
    }

    public static void render(Screen screen, GuiGraphicsExtractor g) {
        if (!active(screen)) return;
        PadService service = PadRuntime.service();
        if (service == null) return;
        var font = Minecraft.getInstance().font;
        PadSnapshot snap = service.lastSnapshot();
        PadLog log = PadRuntime.log();
        java.util.ArrayList<String> lines = new java.util.ArrayList<>();
        lines.add("CONTROLLER DIAGNOSTICS - keyboard simulation (typing into the page is off)");
        lines.add("Simulated type: " + service.profile().displayName() + "   [P: next type]   real pad: " + PadRuntime.source().status());
        lines.add("Context: " + PadRuntime.target().context() + (service.target().ready() ? "" : "   (input blocked)"));
        lines.add(String.format(Locale.ROOT, "Left stick %.2f, %.2f   Right stick %.2f, %.2f   LT %.2f   RT %.2f   pointer %s",
                snap.leftX(), snap.leftY(), snap.rightX(), snap.rightY(), snap.leftTrigger(), snap.rightTrigger(), service.dispatcher().fast() ? "FAST" : "normal"));
        StringBuilder held = new StringBuilder("Held: ");
        for (PadControl c : service.mapper().held()) held.append(service.profile().has(c) ? service.profile().cell(c) : c.specName()).append("  ");
        lines.add(held.toString());
        lines.add("Last key: " + PadRuntime.keys().lastNote());
        List<PadLog.Entry> entries = log.entries();
        for (int i = Math.max(0, entries.size() - 7); i < entries.size(); i++) {
            PadLog.Entry e = entries.get(i);
            lines.add(String.format(Locale.ROOT, "%-8s %-22s %-6s %.2f -> %-30s %s %s", e.kind(), e.printed() + " (" + e.control().specName() + ")", e.status() == PadTarget.Outcome.Status.ACCEPTED ? "ok" : e.status().name().toLowerCase(Locale.ROOT),
                    e.raw(), e.operation(), e.status() == PadTarget.Outcome.Status.ACCEPTED ? "" : "!", e.detail()));
        }
        int w = 0;
        for (String l : lines) w = Math.max(w, font.width(l));
        int x = 4, y = 4, h = lines.size() * (font.lineHeight + 1) + 6;
        g.fill(x - 2, y - 2, x + w + 4, y + h, 0xC0000000);
        int yy = y + 1;
        for (String l : lines) { g.text(font, l, x, yy, 0xFFE0E0E0, false); yy += font.lineHeight + 1; }
    }
}
