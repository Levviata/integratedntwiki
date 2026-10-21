# Phase 2: wiki-only navigation boundary (status: VERIFIED in game (latest.log: all 8 hostile URLs blocked, external link opened in own browser))

## Policy (`browser/WikiUrls.java`, pure Java)
- Top-level: `https`, host exactly `nucleartech.wiki`, port default/443, no credentials. Parsed with `java.net.URI`; no substring checks.
- Fail closed: backslashes, whitespace, control or non-ASCII characters, opaque/unparseable URLs, trailing-dot hosts, IP literals.
- Subresources: wiki origin, plus `liberapay.com` for **images only** (the real Main Page embeds its donate button; every other
  external host in the saved wiki is a plain link). `data:` for non-frame resources, `blob:` only from the wiki, `about:blank` only for iframes.
- External open: http(s) to a public domain name only (no IP literals in any notation, no single-label or .local/.lan/.internal hosts).

## Enforcement (`browser/WikiBrowserSecurity.java`, installed in `MCEF.initialize` before any browser exists)
1. `onBeforeBrowse`: every navigation and redirect, main frame and iframes.
2. Resource request handler: every request by resource type, subresource redirects, OS protocol handlers (`mailto:`, `steam:` ...) denied.
3. Life-span handler: popups / `target=_blank` never create a window; allowed ones load in the same browser (tabs arrive in Phase 8).
4. `MCEF.createBrowser` refuses a non-wiki start URL.
A blocked link the user *clicked* goes to their own browser (`ExternalBrowser`); scripts and redirects never do.
Config `externalBrowserPath`: defaults to Edge if installed in its standard place (Windows), else the system default browser.

## Verify
Unit: `javac -d out src/main/java/com/levviata/integratedntwiki/browser/WikiUrls.java tools/WikiUrlsSelfTest.java && java -cp out WikiUrlsSelfTest` (105 checks).
In game (F9 screen), Ctrl+Shift+F1 .. F9 load: 1 wiki page (must load), 2 example.com, 3 file://, 4 localhost, 5 nucleartech.wiki.example.com,
6 example.com/nucleartech.wiki, 7 nucleartech.wiki@example.com, 8 ftp://, 9 data: (2-9 must be blocked; latest.log shows "Blocked navigation: ...").
Then click a GitHub/Discord link on the Main Page: it must open in your own browser and the page must stay put.
