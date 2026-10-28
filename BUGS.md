# 26.2 NeoForge (the one and only)

# 26.2 Fabric

# 26.1.2 NeoForge

# 26.1.2 Fabric

# 1.21.1 NeoForge

# 1.21.1 Fabric

# 1.20.1 Forge

# 1.20.1 Fabric

# 1.12.2

# 1.7.10
wontfix: sometimes when starting the browser (F9) in the main screen the first time, the browser doesn't start up, making it a need to press F9 again. It might be a key press issue or a render issue. ANYWAY, no one will use the browser in the main menu, and if they do, they should use the desktop browser.

# Fixed
- Not logged in after restarting the game (session cookies were dropped on exit): fixed by persisting Chromium session cookies (commit 24ee22c). Confirmed 2026-10-28: the login survives restarts in the same instance.
