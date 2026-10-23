import com.levviata.integratedntwiki.shell.Marker;
import com.levviata.integratedntwiki.shell.MarkerCodec;
import com.levviata.integratedntwiki.shell.MarkerScripts;
import java.util.Map;

/**
 * Bridge for tools/marker_scripts_test.js: prints the exact page scripts the mod ships, so the browser-level test runs
 * the real text. Usage:
 *   capture <true|false>        -> the capture body
 *   restore <capture answer>    -> the restore body for the position in a capture answer (parsed with the real codec)
 *   hook                        -> the context-menu hook
 *   canon <capture answer>      -> the marker address and position after the real codec cleaned it (one field per line)
 */
public class MarkerScriptsDump {
    public static void main(String[] args) {
        switch (args[0]) {
            case "capture" -> System.out.print(MarkerScripts.captureBody(Boolean.parseBoolean(args[1])));
            case "hook" -> System.out.print(MarkerScripts.CONTEXT_HOOK);
            case "restore" -> {
                Map<String, String> f = MarkerCodec.parseFields(args[1]);
                System.out.print(MarkerScripts.restoreBody(MarkerCodec.position(f)));
            }
            case "canon" -> {
                Map<String, String> f = MarkerCodec.parseFields(args[1]);
                Marker.Position p = MarkerCodec.position(f);
                System.out.println("url=" + MarkerCodec.canonicalUrl(f.get("u")));
                System.out.println(p);
            }
            default -> throw new IllegalArgumentException(args[0]);
        }
    }
}
