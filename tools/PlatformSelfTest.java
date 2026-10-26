import com.levviata.integratedntwiki.browser.ExternalLaunch;
import com.levviata.integratedntwiki.browser.ExternalLaunch.DesktopSupport;
import com.levviata.integratedntwiki.browser.ExternalLaunch.Kind;
import com.levviata.integratedntwiki.browser.ExternalLaunch.Route;
import com.levviata.integratedntwiki.mcef.ArchiveSupport;
import com.levviata.integratedntwiki.mcef.MCEFPlatform;
import com.levviata.integratedntwiki.wiki.WikiHtml;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Cross-platform regression tests: the operating-system and architecture decisions of the mod, tested by simulating what each JVM reports
 * (os.name / os.arch) so Windows, Linux and macOS behaviour is checked on whichever machine runs this (CI runs it on all three).
 * Simulation is not the real platform: see the compatibility report for what still needs a real Linux / macOS run.
 */
public class PlatformSelfTest {
    static int passed, failed;

    static void check(String what, boolean ok) {
        if (ok) passed++;
        else { failed++; System.out.println("FAIL " + what); }
    }

    static MCEFPlatform detect(String os, String arch) {
        String oldOs = System.getProperty("os.name"), oldArch = System.getProperty("os.arch");
        try {
            System.setProperty("os.name", os);
            System.setProperty("os.arch", arch);
            return MCEFPlatform.getPlatform();
        } catch (RuntimeException e) {
            return null;
        } finally {
            System.setProperty("os.name", oldOs);
            System.setProperty("os.arch", oldArch);
        }
    }

    public static void main(String[] args) throws Exception {
        // ---- platform detection: the strings real JVMs report
        check("Windows 11 x64", detect("Windows 11", "amd64") == MCEFPlatform.WINDOWS_AMD64);
        check("Windows 10 x64", detect("Windows 10", "amd64") == MCEFPlatform.WINDOWS_AMD64);
        check("Windows on ARM64 (native JVM)", detect("Windows 11", "aarch64") == MCEFPlatform.WINDOWS_ARM64);
        check("Linux x64", detect("Linux", "amd64") == MCEFPlatform.LINUX_AMD64);
        check("Linux ARM64", detect("Linux", "aarch64") == MCEFPlatform.LINUX_ARM64);
        check("macOS Intel", detect("Mac OS X", "x86_64") == MCEFPlatform.MACOS_AMD64);
        check("macOS Apple Silicon", detect("Mac OS X", "aarch64") == MCEFPlatform.MACOS_ARM64);
        check("macOS Intel via amd64 spelling is not guessed (JVMs report x86_64)", detect("Mac OS X", "amd64") == null);
        check("unsupported architecture is refused, not guessed", detect("Linux", "riscv64") == null && detect("Linux", "ppc64le") == null);
        check("unsupported OS is refused", detect("FreeBSD", "amd64") == null && detect("SunOS", "amd64") == null);
        check("a Turkish default locale does not change detection", withLocale(new Locale("tr", "TR"), () -> detect("Windows 11", "amd64") == MCEFPlatform.WINDOWS_AMD64));

        // archive names the downloader asks the host for, one per platform
        for (MCEFPlatform p : MCEFPlatform.values()) {
            String n = p.getNormalizedName();
            check("normalised name is lower case and has the OS and the architecture: " + n,
                    n.equals(n.toLowerCase(Locale.ROOT)) && (p.isLinux() ? n.startsWith("linux_") : p.isWindows() ? n.startsWith("windows_") : n.startsWith("macos_")));
            check("exactly one OS flag: " + n, (p.isLinux() ? 1 : 0) + (p.isWindows() ? 1 : 0) + (p.isMacOS() ? 1 : 0) == 1);
        }
        // The published linux_arm64 / windows_arm64 archives hold x86-64 programs (verified with `file` on the downloaded archives)
        check("Linux ARM64 is flagged as having no matching natives", !MCEFPlatform.LINUX_ARM64.hasMatchingNatives());
        check("Windows ARM64 is flagged as having no matching natives", !MCEFPlatform.WINDOWS_ARM64.hasMatchingNatives());
        check("every other platform is allowed", MCEFPlatform.LINUX_AMD64.hasMatchingNatives() && MCEFPlatform.WINDOWS_AMD64.hasMatchingNatives()
                && MCEFPlatform.MACOS_AMD64.hasMatchingNatives() && MCEFPlatform.MACOS_ARM64.hasMatchingNatives());
        System.setProperty("integratedntwiki.allowUnverifiedNatives", "true");
        check("the override allows the ARM64 download", MCEFPlatform.LINUX_ARM64.hasMatchingNatives() && MCEFPlatform.WINDOWS_ARM64.hasMatchingNatives());
        System.clearProperty("integratedntwiki.allowUnverifiedNatives");

        // ---- archive extraction: where files may go and what permissions they get
        Path root = Files.createTempDirectory("ntwiki-archive-test");
        try {
            check("a normal entry resolves under the root", ArchiveSupport.resolveInside(root, "linux_amd64/libcef.so").equals(root.toAbsolutePath().normalize().resolve("linux_amd64/libcef.so")));
            check("a name with spaces and parentheses (macOS helpers) resolves", ArchiveSupport.resolveInside(root, "macos_arm64/jcef Helper (GPU).app/Contents/MacOS/jcef Helper (GPU)").startsWith(root.toAbsolutePath().normalize()));
            check("an inner .. that stays inside is fine", ArchiveSupport.resolveInside(root, "a/../b/c.txt").endsWith(Path.of("b", "c.txt")));
            for (String evil : List.of("../evil", "a/../../evil", "../../etc/passwd", "/etc/passwd", "a/b/../../../x", ".", "", "..")) {
                check("entry is refused: '" + evil + "'", throwsIo(root, evil));
            }
            if (isWindows()) {
                check("a drive-letter entry is refused on Windows", throwsIo(root, "C:\\Windows\\evil.dll") || throwsIo(root, "C:/Windows/evil.dll"));
                check("a backslash traversal is refused on Windows", throwsIo(root, "..\\..\\evil"));
            }

            check("0755 -> owner rwx, group r-x, others r-x", ArchiveSupport.permissionsFor(0755).equals(Set.of(
                    PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE,
                    PosixFilePermission.GROUP_READ, PosixFilePermission.GROUP_EXECUTE, PosixFilePermission.OTHERS_READ, PosixFilePermission.OTHERS_EXECUTE)));
            check("0644 -> not executable", !ArchiveSupport.permissionsFor(0644).contains(PosixFilePermission.OWNER_EXECUTE));
            check("0000 still leaves the owner able to read and write the file", ArchiveSupport.permissionsFor(0).containsAll(Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)));
            check("setuid / setgid / sticky bits are never restored", ArchiveSupport.permissionsFor(06755).equals(ArchiveSupport.permissionsFor(0755)));

            Path exe = Files.writeString(root.resolve("jcef_helper"), "x"), plain = Files.writeString(root.resolve("libcef.so"), "x");
            ArchiveSupport.applyMode(exe, 0755);
            ArchiveSupport.applyMode(plain, 0644);
            if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
                check("[posix] the helper is executable after extraction", Files.isExecutable(exe));
                check("[posix] an ordinary library is not", !Files.isExecutable(plain));
            } else {
                check("[no posix] applying a mode is a harmless no-op", Files.exists(exe) && Files.exists(plain));
            }
        } finally {
            deleteTree(root);
        }

        // ---- external links: what is started on each OS when java.awt.Desktop cannot help (headless JVM / macOS first-thread JVM)
        String url = "https://nucleartech.wiki/w/Main_Page";
        check("Linux without Desktop -> xdg-open", ExternalLaunch.plan(Kind.WEB, url, Optional.empty(), DesktopSupport.NONE, "Linux").command().equals(List.of("xdg-open", url)));
        check("macOS without Desktop -> open", ExternalLaunch.plan(Kind.WEB, url, Optional.empty(), DesktopSupport.NONE, "Mac OS X").command().equals(List.of("open", url)));
        check("Windows without Desktop -> rundll32", ExternalLaunch.plan(Kind.WEB, url, Optional.empty(), DesktopSupport.NONE, "Windows 11").command().get(0).equals("rundll32"));
        check("unknown OS falls back to xdg-open", ExternalLaunch.osCommand(url, "FreeBSD").equals(List.of("xdg-open", url)) && ExternalLaunch.osCommand(url, null).equals(List.of("xdg-open", url)));
        check("Desktop.browse wins when supported", ExternalLaunch.plan(Kind.WEB, url, Optional.empty(), new DesktopSupport(true, true), "Linux").route() == Route.DESKTOP_BROWSE);
        check("a configured Linux/macOS browser path is passed as one argument (spaces survive, no shell)",
                ExternalLaunch.plan(Kind.WEB, url, Optional.of("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"), DesktopSupport.NONE, "Mac OS X")
                        .command().equals(List.of("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", url)));
        check("a configured path with quotes (pasted from a file manager) is accepted on every OS",
                ExternalLaunch.configuredBrowser("\"/usr/bin/firefox\"", p -> p.equals("/usr/bin/firefox")).equals(Optional.of("/usr/bin/firefox")));
        check("a Windows path is kept as it is", ExternalLaunch.configuredBrowser("C:\\Program Files\\Mozilla Firefox\\firefox.exe", p -> true).isPresent());

        // ---- locale: HTML tag names must not depend on the user's language (Turkish lower-cases I to a dotless i)
        check("headings parse under a Turkish default locale", withLocale(new Locale("tr", "TR"), () -> {
            // "DIV" and "LI" are the tags whose lower case differs under Turkish rules ("dıv", "lı")
            List<WikiHtml.Block> divs = WikiHtml.parse("<DIV>one</DIV><DIV>two</DIV>");
            List<WikiHtml.Block> items = WikiHtml.parse("<UL><LI>item</LI></UL>");
            return divs.size() == 2 && items.stream().anyMatch(b -> b.spans().stream().anyMatch(s -> s.text().startsWith("•")));
        }));

        System.out.println("PlatformSelfTest on " + System.getProperty("os.name") + " " + System.getProperty("os.arch") + ": " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    static boolean throwsIo(Path root, String name) {
        try {
            ArchiveSupport.resolveInside(root, name);
            return false;
        } catch (IOException | RuntimeException e) {
            return true;
        }
    }

    static boolean withLocale(Locale l, java.util.function.BooleanSupplier body) {
        Locale old = Locale.getDefault();
        try {
            Locale.setDefault(l);
            return body.getAsBoolean();
        } finally {
            Locale.setDefault(old);
        }
    }

    static void deleteTree(Path root) throws IOException {
        try (var walk = Files.walk(root)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }
}
