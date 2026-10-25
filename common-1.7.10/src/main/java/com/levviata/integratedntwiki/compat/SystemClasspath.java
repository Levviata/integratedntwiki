package com.levviata.integratedntwiki.compat;

import java.io.File;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;

/**
 * Puts this mod's jar on the system class path (Java 8: the system class loader is a URLClassLoader). Needed because java-cef's
 * native code looks {@code org.lwjgl.glfw.GLFW} up from the system class loader's side: LaunchWrapper excludes {@code org.lwjgl.*} from
 * the class loader mods are loaded by, so a class of that name inside the mod jar is only found this way.
 */
public final class SystemClasspath {
    private SystemClasspath() {}

    public static void addModJar() {
        try {
            File jar = jarOf(SystemClasspath.class);
            if (jar == null || !jar.isFile()) return;
            ClassLoader system = ClassLoader.getSystemClassLoader();
            if (!(system instanceof URLClassLoader)) return;
            URL url = jar.toURI().toURL();
            for (URL existing : ((URLClassLoader) system).getURLs()) if (existing.equals(url)) return;
            Method add = URLClassLoader.class.getDeclaredMethod("addURL", URL.class);
            add.setAccessible(true);
            add.invoke(system, url);
        } catch (ReflectiveOperationException | java.net.URISyntaxException | java.io.IOException | RuntimeException e) {
            com.levviata.integratedntwiki.WikiLog.warn("Could not add the mod jar to the system class path ({}): the browser page will not take mouse input", e.toString());
        }
    }

    /** The jar (or folder) a class was loaded from, or null. */
    private static File jarOf(Class<?> type) throws java.net.URISyntaxException, java.io.IOException {
        java.security.CodeSource source = type.getProtectionDomain().getCodeSource();
        URL location = source == null ? null : source.getLocation();
        if (location == null) {
            URL resource = type.getResource(type.getSimpleName() + ".class");
            if (resource == null) return null;
            String text = resource.toString(); // jar:file:/path/mod.jar!/com/...
            int bang = text.indexOf("!/");
            if (!text.startsWith("jar:") || bang < 0) return null;
            location = new URL(null, text.substring(4, bang));
        }
        String text = location.toString();
        if (text.startsWith("jar:")) text = text.substring(4, text.indexOf("!/") < 0 ? text.length() : text.indexOf("!/"));
        return new File(java.net.URI.create(text));
    }
}
