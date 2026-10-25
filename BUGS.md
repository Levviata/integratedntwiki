# 26.2 NeoForge (the one and only)
Bugs AND features in the same category.

- [x] Shift+Wheel controls the desktop shell's size (5% per notch, around the window centre, aspect kept). `DesktopShellWindow.wheelResize`. Needs an in-game check.
- [x] CRITICAL: `integratedntwiki-cookies.txt` no longer lives in `config/`. It is stored in the user's own data folder (`%APPDATA%\integratedntwiki`, `~/Library/Application Support/integratedntwiki`, `$XDG_DATA_HOME` or `~/.local/share/integratedntwiki`), owner-only where the OS supports it; an old file in `config/` is moved there on first load. `WikiCookies`.

# 26.2 Fabric
Can't open the desktop browser, tells me I need a headless awt argument

# 26.1.2 NeoForge
(note: desktop browser opens)
Notice: Unexpected clearActionName after getActionName already called in /var/www/html/ntmwiki/w/includes/Context/RequestContext.php on line 320

[1025/102105.947:INFO:CONSOLE(38)] "movePinnableElement: destination container not found  vector-toc-unpinned-container", source: https://nucleartech.wiki/w/load.php?lang=en&modules=skins.vector.js&skin=vector-2022&version=1ai4l (38)
[1025/102129.699:INFO:CONSOLE(38)] "movePinnableElement: destination container not found  vector-toc-unpinned-container", source: https://nucleartech.wiki/w/load.php?lang=en&modules=skins.vector.js&skin=vector-2022&version=1ai4l (38)
[1025/102134.140:INFO:CONSOLE(38)] "movePinnableElement: destination container not found  vector-toc-unpinned-container", source: https://nucleartech.wiki/w/load.php?lang=en&modules=skins.vector.js&skin=vector-2022&version=1ai4l (38)

[10:19:18] [MCEF-Download/WARN] [MCEF/]: Failed to download JCEF hash.

# 26.1.2 Fabric
Can't open the desktop browser, tells me I need a headless awt argument

# 1.21.1 NeoForge
[25Oct2026 09:09:45.328] [Render thread/FATAL] [net.neoforged.fml.ModLoader/CORE]: Error during pre-loading phase: File mods\integratedntwiki-neoforge-1.21.1-1.1.0.jar is not a valid mod file
net.neoforged.neoforgespi.locating.InvalidModFileException: Missing ModLoader in file (integratedntwiki-neoforge-1.21.1-1.1.0.jar)
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.ModFileInfo.lambda$new$0(ModFileInfo.java:61) ~[loader-4.0.45.jar%23163!/:4.0]
at java.base/java.util.Optional.orElseThrow(Optional.java:403) ~[?:?]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.ModFileInfo.<init>(ModFileInfo.java:61) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.ModFileParser.modsTomlParser(ModFileParser.java:56) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.ModFileParser.readModList(ModFileParser.java:37) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.ModFile.<init>(ModFile.java:77) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.ModFile.<init>(ModFile.java:66) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.readers.JarModsDotTomlModFileReader.createModFile(JarModsDotTomlModFileReader.java:45) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.readers.JarModsDotTomlModFileReader.read(JarModsDotTomlModFileReader.java:88) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.ModDiscoverer$DiscoveryPipeline.addJarContent(ModDiscoverer.java:223) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.ModDiscoverer$DiscoveryPipeline.addPath(ModDiscoverer.java:200) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.neoforgespi.locating.IDiscoveryPipeline.addPath(IDiscoveryPipeline.java:32) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.locators.ModsFolderLocator.findCandidates(ModsFolderLocator.java:70) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.moddiscovery.ModDiscoverer.discoverMods(ModDiscoverer.java:73) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.FMLLoader.beginModScan(FMLLoader.java:131) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/fml_loader@4.0.45/net.neoforged.fml.loading.FMLServiceProvider.beginScanning(FMLServiceProvider.java:84) ~[loader-4.0.45.jar%23163!/:4.0]
at MC-BOOTSTRAP/cpw.mods.modlauncher@11.0.5/cpw.mods.modlauncher.TransformationServiceDecorator.runScan(TransformationServiceDecorator.java:97) ~[modlauncher-11.0.5.jar%23168!/:?]
at MC-BOOTSTRAP/cpw.mods.modlauncher@11.0.5/cpw.mods.modlauncher.TransformationServicesHandler.lambda$runScanningTransformationServices$7(TransformationServicesHandler.java:94) ~[modlauncher-11.0.5.jar%23168!/:?]
at java.base/java.util.stream.ReferencePipeline$3$1.accept(ReferencePipeline.java:197) ~[?:?]
at java.base/java.util.HashMap$ValueSpliterator.forEachRemaining(HashMap.java:1787) ~[?:?]
at java.base/java.util.stream.AbstractPipeline.copyInto(AbstractPipeline.java:509) ~[?:?]
at java.base/java.util.stream.AbstractPipeline.wrapAndCopyInto(AbstractPipeline.java:499) ~[?:?]
at java.base/java.util.stream.AbstractPipeline.evaluate(AbstractPipeline.java:575) ~[?:?]
at java.base/java.util.stream.AbstractPipeline.evaluateToArrayNode(AbstractPipeline.java:260) ~[?:?]
at java.base/java.util.stream.ReferencePipeline.toArray(ReferencePipeline.java:616) ~[?:?]
at java.base/java.util.stream.ReferencePipeline.toArray(ReferencePipeline.java:622) ~[?:?]
at java.base/java.util.stream.ReferencePipeline.toList(ReferencePipeline.java:627) ~[?:?]
at MC-BOOTSTRAP/cpw.mods.modlauncher@11.0.5/cpw.mods.modlauncher.TransformationServicesHandler.runScanningTransformationServices(TransformationServicesHandler.java:96) ~[modlauncher-11.0.5.jar%23168!/:?]
at MC-BOOTSTRAP/cpw.mods.modlauncher@11.0.5/cpw.mods.modlauncher.TransformationServicesHandler.initializeTransformationServices(TransformationServicesHandler.java:50) ~[modlauncher-11.0.5.jar%23168!/:?]
at MC-BOOTSTRAP/cpw.mods.modlauncher@11.0.5/cpw.mods.modlauncher.Launcher.run(Launcher.java:84) [modlauncher-11.0.5.jar%23168!/:?]
at MC-BOOTSTRAP/cpw.mods.modlauncher@11.0.5/cpw.mods.modlauncher.Launcher.main(Launcher.java:74) [modlauncher-11.0.5.jar%23168!/:?]
at MC-BOOTSTRAP/cpw.mods.modlauncher@11.0.5/cpw.mods.modlauncher.BootstrapLaunchConsumer.accept(BootstrapLaunchConsumer.java:26) [modlauncher-11.0.5.jar%23168!/:?]
at MC-BOOTSTRAP/cpw.mods.modlauncher@11.0.5/cpw.mods.modlauncher.BootstrapLaunchConsumer.accept(BootstrapLaunchConsumer.java:23) [modlauncher-11.0.5.jar%23168!/:?]
at cpw.mods.bootstraplauncher@2.0.2/cpw.mods.bootstraplauncher.BootstrapLauncher.run(BootstrapLauncher.java:210) [bootstraplauncher-2.0.2.jar:?]
at cpw.mods.bootstraplauncher@2.0.2/cpw.mods.bootstraplauncher.BootstrapLauncher.main(BootstrapLauncher.java:69) [bootstraplauncher-2.0.2.jar:?]
at java.base/jdk.internal.reflect.DirectMethodHandleAccessor.invoke(DirectMethodHandleAccessor.java:103) ~[?:?]
at java.base/java.lang.reflect.Method.invoke(Method.java:580) ~[?:?]
at io.github.zekerzhayard.forgewrapper.installer.Main.main(Main.java:67) [ForgeWrapper-mmc7.jar:mmc7]
at java.base/jdk.internal.reflect.DirectMethodHandleAccessor.invoke(DirectMethodHandleAccessor.java:103) ~[?:?]
at java.base/java.lang.reflect.Method.invoke(Method.java:580) ~[?:?]
at org.polymc.impl.OneSixLauncher.invokeMain(OneSixLauncher.java:104) [NewLaunch.jar:?]
at org.polymc.impl.OneSixLauncher.launchWithMainClass(OneSixLauncher.java:176) [NewLaunch.jar:?]
at org.polymc.impl.OneSixLauncher.launch(OneSixLauncher.java:186) [NewLaunch.jar:?]
at org.polymc.EntryPoint.listen(EntryPoint.java:144) [NewLaunch.jar:?]
at org.polymc.EntryPoint.main(EntryPoint.java:74) [NewLaunch.jar:?]

# 1.21.1 Fabric
[10:08:17] [MCEF-Download/ERROR]: Failed to obtain the CEF runtime.
java.io.IOException: jcef_commit is not set in gradle.properties
at knot/com.levviata.integratedntwiki.mcef.MCEF.getJavaCefCommit(MCEF.java:278) ~[integratedntwiki-fabric-1.21.1-1.1.0.jar:?]
at knot/com.levviata.integratedntwiki.mcef.MCEF.download(MCEF.java:133) ~[integratedntwiki-fabric-1.21.1-1.1.0.jar:?]
at java.base/java.lang.Thread.run(Thread.java:1583) [?:?]

# 1.20.1 Forge
Can't open the desktop browser, tells me I need a headless awt argument

# 1.20.1 Fabric
Can't open the desktop browser, tells me I need a headless awt argument

# 1.12.2
- [ ] The browser page can't be clicked or interacted with at all (Cleanroom + Fugue + Scalar, latest). Cause not proven (nothing runs in CI). Two likely causes fixed: GUI scale now derived from the screen's own size (a GUI-scaling mod like Scalar made it disagree with the pointer mapping) and `GLFW_FOCUSED` no longer trusts `Display.isActive()` alone (SDL3 shim). Needs a retest; with `-Dintegratedntwiki.debug=true` the log prints every mouse event (`1.12.2 mouse event: ...`). If still broken, send `latest.log`.

# 1.7.10
- [x] Did not load (`ClassReader.<init>` on `META-INF/versions/21/.../LogPolicy.class`: FML's ASM 5 reads every class entry and cannot read Java 21 bytecode, so the jar was ignored). The multi-release tree and `Multi-Release` manifest flag are now stripped from every built jar (`stripMultiRelease` in `forge-1.7.10/build.gradle`); the Java 8 classes at the root run everywhere.
