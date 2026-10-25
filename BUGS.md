# Bugs — status after the third test round
`[x]` = fixed on branch `fix/bugs-round-3` (CI-built, **not yet tested in game**), `[ ]` = open. Rounds 1 and 2 are merged. Original logs are in git history.

# 26.2 NeoForge (the one and only)
Bugs AND features in the same category.

[x] Login the user automatically by using the cookie file stored if it exists: the cached cookies (`%APPDATA%\integratedntwiki\integratedntwiki-cookies.txt`, when cookie caching is on) are now put into Chromium's cookie store when Chromium starts (`MCEF.restoreLoginCookies`), and the article reader asks the wiki who they belong to (`WikiSession.restoreUser`). Not tested: an expired cookie just leaves you logged out.

# 26.2 Fabric

# 26.1.2 NeoForge

# 26.1.2 Fabric

# 1.21.1 NeoForge
same as 1.20.1 Forge

# 1.21.1 Fabric
same as 1.20.1 Forge

# 1.20.1 Forge
[x] Key Binds tooltip drawn with elements over or under it: on 1.20.1 and 1.21.1 (Forge, NeoForge, both Fabrics) it is now drawn by the game's own tooltip renderer (`common-1.20.1/.../KeyBindTooltips`), which orders itself above the screen. If it still looks wrong, tell me which element covers it (item, button, list edge).

# 1.20.1 Fabric

# 1.12.2

# 1.7.10
[x] "See video attached": the shell is drawn over and over, the old frames stay under it. Over the title screen nothing paints a background on 1.7.10 (and 1.12.2), so each frame was drawn on top of the last. The legacy `Screen` now draws the game's default background (`compat.Screen.extractBackground`). Needs a retest on 1.7.10 and 1.12.2.