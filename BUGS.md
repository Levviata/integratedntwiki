# Bugs — status after the second test round
`[x]` = fixed on branch `fix/bugs-round-2` (CI-built, **not yet tested in game**), `[ ]` = open. Round 1 is merged (PR #4). Original logs are in git history.

# 26.2 NeoForge (the one and only)
Bugs AND features in the same category.

1. [x] Ctrl+Wheel (not Shift+Wheel) controls the desktop shell's size, like the Minecraft browser shell: 1..8 shell units, remembered (`desktopShellScale`). `DesktopShellWindow.changeShellSize`.
2. [x] Cookies were still in `config/` because the move only ran at the first login. It now runs when the mod starts (`WikiCookies.relocateLegacyFile`, called from `WikiEvents.register`): the file ends up in `%APPDATA%\integratedntwiki`; a leftover copy in `config/` is removed.
3. [x] Loader touch points behind a small interface: the two `WikiTargets` text seams (`getSlotUnderMouse`, `getFluidType`) are now `client.LoaderBridge`, implemented by `client.WikiLoader` (NeoForge/Forge) and replaced by the Fabric version. `IntegratedNTWiki` and `WikiKeys` were already per-loader classes (same FQN).
- [x] Broken image in the wiki (round 1): Wikimedia's image host is allowed for images only.

Key bindings, all versions:
4. [x] "Open wiki article" / "(liquid)" / "(long)" read "... (see controls menu)" on Fabric (all four) and Forge 1.7.10, which cannot hold a modifier in the key binding.
5. [x] NeoForge 26.2's rebinding copied into the browser's Controls menu (both the Minecraft-drawn and the desktop shell), for every version: click a key, press the new one with Ctrl/Alt/Shift held (a modifier alone waits), Esc unbinds. NeoForge/Forge/Cleanroom store the modifier in the game's own key binding; Fabric and 1.7.10 keep it in `config/integratedntwiki-keychords.properties` (valid while the game's key is unchanged). `KeyRebind`, `KeyChordStore`, `WikiKeys.rebind` per loader.

# 26.2 Fabric

# 26.1.2 NeoForge

# 26.1.2 Fabric

# 1.21.1 NeoForge

# 1.21.1 Fabric

# 1.20.1 Forge

# 1.20.1 Fabric

# 1.12.2
[x] Page could not be interacted with: java-cef's native code looks up `org.lwjgl.glfw.GLFW` by name and Cleanroom has none. `org.lwjgl.glfw.GLFW` now exists (extends the `compat.GLFW` stand-in), see `common-1.12.2/COMPAT.md`. Needs a retest; if mouse input still fails the log will name the next missing member.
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
[x] HTTP 403 on the checksum download (best guess, host not reachable from CI): the download now sends a `User-Agent` of its own instead of Java 8's `Java/1.8.0_x`, which bot filters commonly refuse (`MCEFDownloader.downloadFile`). The same `org.lwjgl.glfw.GLFW` class as Cleanroom is staged. If the 403 stays, the log line now tells nothing more than the status: tell me and I will look at the response body.
[11:13:18] [MCEF-Download/ERROR] [MCEF]: Failed to obtain the CEF runtime.
java.io.IOException: Failed to download https://mcef-download.cinemamod.com/java-cef-builds/eaeb3d4370aa3526ee237ad1981ad59af3de4dd1/windows_amd64.tar.gz.sha256: HTTP 403
at com.levviata.integratedntwiki.mcef.MCEFDownloader.downloadFile(MCEFDownloader.java:149) ~[MCEFDownloader.class:?]
at com.levviata.integratedntwiki.mcef.MCEFDownloader.downloadJavaCefChecksum(MCEFDownloader.java:91) ~[MCEFDownloader.class:?]
at com.levviata.integratedntwiki.mcef.MCEF.download(MCEF.java:139) ~[MCEF.class:?]
at java.lang.Thread.run(Thread.java:750) [?:1.8.0_472]
Caused by: java.io.IOException: HTTP 403
at com.levviata.integratedntwiki.mcef.MCEFDownloader.downloadFile(MCEFDownloader.java:134) ~[MCEFDownloader.class:?]
... 3 more
