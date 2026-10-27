import com.levviata.integratedntwiki.shell.FrameProbe;
import java.util.ArrayList;
import java.util.List;

/** FrameProbe: percentiles, per-window report contents, resize counting, input latency and the 2 s staleness rule. */
public class FrameProbeSelfTest {
    static int checks, failures;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { failures++; System.out.println("FAIL: " + what); }
    }

    static final long MS = 1_000_000L;

    public static void main(String[] args) {
        System.setProperty(FrameProbe.PROPERTY, "true"); // before FrameProbe is first used: ON is a static final
        check(FrameProbe.ON, "probe is on when the property is set");

        long[] s = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        check(FrameProbe.percentile(s, 10, .50) == 5, "p50 of 1..10 is 5 (nearest rank)");
        check(FrameProbe.percentile(s, 10, .95) == 10, "p95 of 1..10 is 10");
        check(FrameProbe.percentile(s, 10, .10) == 1, "p10 of 1..10 is 1");
        check(FrameProbe.percentile(s, 0, .5) == 0, "empty series gives 0");
        check(FrameProbe.percentile(s, 1, .99) == 1, "one sample is every percentile");

        List<String> lines = new ArrayList<>();
        FrameProbe.setOutput(lines::add);
        FrameProbe.resetForTest();

        // 6 s of a steady 30 fps desktop browser, 2 ms copies, one resize half way, pump every 16 ms
        long t = 1_000 * MS;
        long frame = 0;
        long nextPaint = t, nextPump = t;
        long end = t + 6_000 * MS;
        while (nextPump < end) {
            if (nextPaint <= nextPump) {
                int w = frame < 90 ? 800 : 1000;
                FrameProbe.paintAt("desktop", nextPaint, nextPaint + 2 * MS, w, 600);
                frame++;
                nextPaint += 33 * MS;
                continue;
            }
            FrameProbe.queue(frame % 10 == 0 ? 7 : 1);
            FrameProbe.pumpAt(nextPump, nextPump + 3 * MS);
            nextPump += 16 * MS;
        }
        String all = String.join("\n", lines);
        check(lines.size() >= 4, "a 5 s window produced a header and the paint, pump and queue lines (" + lines.size() + ")");
        check(all.contains("paint desktop"), "paint line names its tag");
        check(all.contains("fps"), "paint line has a rate");
        check(all.matches("(?s).*desktop\\s+(29|30|31)\\.\\d fps.*"), "30 fps measured as about 30: " + all);
        check(all.contains("gap ms p50=33.0"), "frame gap p50 is 33.0 ms");
        check(all.contains("copy ms p50=2.0"), "copy cost p50 is 2.0 ms");
        check(all.contains("size 1000x600") || all.contains("size 800x600"), "size is reported");
        check(all.contains("resizes 1"), "exactly one resize counted: " + all);
        check(all.contains("pump") && all.contains("cost ms p50=3.0"), "pump cost p50 is 3.0 ms");
        check(all.contains("queue        depth p50=1 p95=7 max=7") || all.contains("depth p50=1"), "queue depth summarised");

        // a second window starts clean: nothing was painted, so no paint line
        lines.clear();
        FrameProbe.resetForTest();
        FrameProbe.pumpAt(10_000 * MS, 10_000 * MS + MS);
        FrameProbe.pumpAt(16_000 * MS, 16_000 * MS + MS);
        all = String.join("\n", lines);
        check(!all.contains("paint"), "no paint line when nothing was painted");
        check(all.contains("pump"), "pump line still reported");

        // input latency: measured to the next frame, only the oldest input counts
        lines.clear();
        FrameProbe.resetForTest();
        long base = 50_000 * MS;
        FrameProbe.inputAt(base);                       // wheel turn
        FrameProbe.inputAt(base + 5 * MS);              // a second one before the frame: ignored (oldest wins)
        FrameProbe.paintAt("mc", base + 40 * MS, base + 42 * MS, 800, 600);
        FrameProbe.inputAt(base + 100 * MS);            // answered by the next frame after 25 ms
        FrameProbe.paintAt("mc", base + 123 * MS, base + 125 * MS, 800, 600);
        FrameProbe.inputAt(base + 200 * MS);            // the page never repaints: stale after 2 s
        FrameProbe.paintAt("mc", base + 3_000 * MS, base + 3_002 * MS, 800, 600);
        FrameProbe.pumpAt(base + 5_000 * MS, base + 5_001 * MS);
        FrameProbe.pumpAt(base + 6_000 * MS, base + 6_001 * MS);
        all = String.join("\n", lines);
        check(all.contains("latency") && all.contains("n=2"), "two latencies recorded, the stale one dropped: " + all);
        // samples are 42 ms (oldest input wins, up to the end of the copy) and 25 ms
        check(all.contains("p50=25.0") && all.contains("max=42.0"), "latencies are 25 and 42 ms: " + all);

        System.out.println("FrameProbeSelfTest: " + checks + " checks, " + failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }
}
