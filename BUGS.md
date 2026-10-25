# Bugs — status after the first test round
`[x]` = fixed on branch `fix/bugs-round-1` (CI-built, **not yet tested in game**), `[ ]` = open. Original logs are in git history (`git show 2b3d1e2:BUGS.md`).

# 26.2 NeoForge (the one and only)
Bugs AND features in the same category.

1. [x] Shift+Wheel controls the desktop shell's size (5% per notch around the window centre, aspect kept). `DesktopShellWindow.wheelResize`.
2. [x] CRITICAL: `integratedntwiki-cookies.txt` is no longer in `config/`. It is stored in the user's own data folder (`%APPDATA%\integratedntwiki`, `~/Library/Application Support/integratedntwiki`, `$XDG_DATA_HOME` or `~/.local/share/integratedntwiki`), owner-only where the OS supports it. An old file in `config/` is moved there on first load. `WikiCookies`.
3. [ ] Future cleanup (needs a NeoForge 26.2 change): move the loader touch points (`IntegratedNTWiki`, `WikiKeys`, the two `WikiTargets` seams) behind a small interface.
- [x] Broken image in the wiki (`upload.wikimedia.org/.../Broken_link.png`): the URL policy blocked every image host except the wiki, Liberapay and u-group13. Wikimedia's image host is now allowed for images only (not pages, not scripts). `WikiUrls.IMAGE_ONLY_HOSTS` + self-test.

1. Oops, my error here, I didn't meant to tell you Shift+Wheel to change the desktop shell's size, i meant Ctrl+Wheel (like what the minecraft browser shell has)
2. My cookies are still in config/ and not in appdata.
3. Implement it.

Append onto all Open wiki article keybinds "(see controls menu)", so that all descriptions look like "Open wiki article (see controls menu)" for all version that don't support the modifier in the keybind.
For all version that don't support using a modifier (CTRL, ALT, etc.) in a key binding and all others, copy the rebinding logic of NeoForge 26.2 onto the Controls menu in the browser so that they can use that too.

# 26.2 Fabric

# 26.1.2 NeoForge

# 26.1.2 Fabric

# 1.21.1 NeoForge

# 1.21.1 Fabric

# 1.20.1 Forge

# 1.20.1 Fabric

# 1.12.2
You should check out cleanroom's and Kirino's commit history for more context
Exception in thread "Client thread"
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: java.lang.ClassNotFoundException: org.lwjgl.glfw.GLFW
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at top.outlands.foundation.boot.ActualClassLoader.findClass(ActualClassLoader.java:322)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at top.outlands.foundation.boot.ActualClassLoader.loadClass(ActualClassLoader.java:333)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at java.base/java.lang.ClassLoader.loadClass(ClassLoader.java:490)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at org.cef.browser.CefBrowser_N.N_SendMouseEvent(Native Method)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at org.cef.browser.CefBrowser_N.sendMouseEvent(CefBrowser_N.java:599)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at com.levviata.integratedntwiki.mcef.MCEFBrowser.sendMouseMove(MCEFBrowser.java:315)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at com.levviata.integratedntwiki.mcef.BrowserInput.mouseMoved(BrowserInput.java:116)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at com.levviata.integratedntwiki.mcef.ChromiumProofScreen.mouseMoved(ChromiumProofScreen.java:944)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at com.levviata.integratedntwiki.compat.Screen.func_146274_d(Screen.java:162)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at net.minecraft.client.gui.GuiScreen.func_146269_k(GuiScreen.java:411)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at net.minecraft.client.Minecraft.func_71407_l(Minecraft.java:1552)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at net.minecraft.client.Minecraft.func_71411_J(Minecraft.java:1005)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at net.minecraft.client.Minecraft.func_99999_d(Minecraft.java:411)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at net.minecraft.client.main.Main.main(Main.java:110)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at top.outlands.foundation.LaunchHandler.launch(LaunchHandler.java:125)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at top.outlands.foundation.boot.Foundation.main(Foundation.java:59)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at java.base/jdk.internal.reflect.DirectMethodHandleAccessor.invoke(DirectMethodHandleAccessor.java:104)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at java.base/java.lang.reflect.Method.invoke(Method.java:565)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at org.polymc.impl.OneSixLauncher.invokeMain(OneSixLauncher.java:104)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at org.polymc.impl.OneSixLauncher.launchWithMainClass(OneSixLauncher.java:176)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at org.polymc.impl.OneSixLauncher.launch(OneSixLauncher.java:186)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at org.polymc.EntryPoint.listen(EntryPoint.java:144)
[11:14:43] [Client thread/INFO] [STDERR]: [org.cef.browser.CefBrowser_N:N_SendMouseEvent:-2]: 	at org.polymc.EntryPoint.main(EntryPoint.java:74)
[11:14:43] [Client thread/INFO] [STDERR]: [java.lang.Throwable:printStackTrace:677]: Caused by: java.lang.ClassNotFoundException
[11:14:43] [Client thread/INFO] [STDERR]: [java.lang.Throwable:printStackTrace:677]: 	at top.outlands.foundation.boot.ActualClassLoader.findClass(ActualClassLoader.java:304)
[11:14:43] [Client thread/INFO] [STDERR]: [java.lang.Throwable:printStackTrace:677]: 	... 22 more

# 1.7.10
[11:13:18] [MCEF-Download/ERROR] [MCEF]: Failed to obtain the CEF runtime.
java.io.IOException: Failed to download https://mcef-download.cinemamod.com/java-cef-builds/eaeb3d4370aa3526ee237ad1981ad59af3de4dd1/windows_amd64.tar.gz.sha256: HTTP 403
at com.levviata.integratedntwiki.mcef.MCEFDownloader.downloadFile(MCEFDownloader.java:149) ~[MCEFDownloader.class:?]
at com.levviata.integratedntwiki.mcef.MCEFDownloader.downloadJavaCefChecksum(MCEFDownloader.java:91) ~[MCEFDownloader.class:?]
at com.levviata.integratedntwiki.mcef.MCEF.download(MCEF.java:139) ~[MCEF.class:?]
at java.lang.Thread.run(Thread.java:750) [?:1.8.0_472]
Caused by: java.io.IOException: HTTP 403
at com.levviata.integratedntwiki.mcef.MCEFDownloader.downloadFile(MCEFDownloader.java:134) ~[MCEFDownloader.class:?]
... 3 more
