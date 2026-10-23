# Phase 9: NTM integration and search (status: implemented; NOT built with Gradle, NOT run in game)

## Environment limits (explicit)
No Gradle, Minecraft/NeoForge jars, network or Chromium here. Done: `Phase9SelfTest` (21 checks) and the existing
`WikiUrlsSelfTest` (108) pass; every changed file parses, and the only unresolved symbols are Minecraft/NeoForge/GLFW
types. Anything involving the game is marked **G** (confirm in game). Run `gradlew build` first.
Run the test: `java -m jdk.compiler/com.sun.tools.javac.Main -d out src/main/java/com/levviata/integratedntwiki/client/SearchMode.java src/main/java/com/levviata/integratedntwiki/browser/{UrlInput,WikiUrls}.java tools/Phase9SelfTest.java && java -cp out Phase9SelfTest`

## Reconnaissance (state before Phase 9)
| Question | Answer |
|---|---|
| Where is H registered | `client/WikiKeys` (`OPEN_WIKI` = H, `OPEN_WIKI_LIQUID` = Ctrl+H), via `RegisterKeyMappingsEvent` in `IntegratedNTWiki`. |
| Where is H input handled | `client/WikiEvents`: `onTick` (in-game, `consumeClick`) and `onScreenKey` (`ScreenEvent.KeyPressed.Pre`, skipped inside our own screens and while typing in an EditBox / JEI search box). |
| What H opened | **The legacy native `WikiScreen`** (MediaWiki API + `WikiHtml`), **not JCEF**. `ChromiumProofScreen`'s own comment says the legacy screen serves H "until the NTM integration phase". So the brief's flow `WikiScreen -> JCEF` did not exist. |
| Target resolution | `client/WikiTargets` (hovered slot / JEI ingredient / crosshair) -> `WikiTarget(id, name)`; `candidates()` = display name, then the `mappedObjects` article; `searchable()` = id starts with `hbm:` or is mapped. |
| Block/entity/liquid search | `WikiTargets.lookedAt(liquid)`: liquid = `player.pick(blockInteractionRange)` + fluid state; normal = `mc.crosshairPickEntity` then `mc.hitResult` (**vanilla reach**: block ~4.5, entity ~3). |
| Search ranges | **None of the four settings existed.** There was no `rangeSearch`, `liquidRangeSearch`, `longRangeSearch` or `liquidLongRangeSearch` anywhere (config, code, docs). |
| Long-range keys | **Did not exist.** |
| Where the wiki URL is built | `browser/UrlInput.SEARCH_URL` (Special:Search, `go=Go`) for typed text; articles are `https://nucleartech.wiki/wiki/<Title>`. Legacy path used `WikiSession.load(candidates)`. |

## JEI findings
- Dependency: `jei-26.2-common-api:30.39.0.233` (compile only). `NeoForgeTypes` is in the *neoforge* API artifact and is **not** on the compile classpath.
- NTM (`neoforge/.../integration/jei/NTMJeiPlugin`, `JeiPageCategory`) registers **no custom `IIngredientType`**. It uses exactly two: `VanillaTypes.ITEM_STACK` and the platform fluid type from `IPlatformFluidHelper.getFluidIngredientType()` (`FluidStack` on NeoForge). Fluid-identifier items are plain `ItemStack`s (`hbm:fluid_identifier`, subtype data only). NTM's namespace is `hbm`, its fluids are in `BuiltInRegistries.FLUID` under `hbm:`.
- **Root cause of "Nothing to look up here"** (`JeiHover.hovered`): the recipe-screen branch was
  `Optional.of(jei.getRecipesGui().getIngredientUnderMouse(VanillaTypes.ITEM_STACK))`. `getIngredientUnderMouse(type)` already returns an `Optional<T>`, so this was an `Optional<Optional<ItemStack>>`: it was always "present" (so it also masked every later fallback), and `WikiTargets` then tested `instanceof ItemStack` on the inner `Optional`, which never matched. Hovering an ingredient inside JEI's recipe screen therefore always produced the message. It also only ever asked for `ITEM_STACK`, so recipe-screen fluids were impossible.
- Ingredient list and bookmark overlays were already correct (they return `ITypedIngredient`, `getIngredient()` is the real object).
- The message in the brief reads "Nothing too look up here"; the code's text is "Nothing to look up here" (typo in the brief, same message).

## Search findings (after Phase 9)
`SearchMode` (new, pure): NORMAL / LIQUID / LONG / LONG_LIQUID. `WikiTargets.lookedAt(mode)` reads `WikiConfig.range(mode)`:
liquid modes use `player.pick(range, 1, true)` -> fluid state; block/entity modes use `player.pick(range, 1, false)` for the block and a small view-ray test (`entityInSight`, same idea as vanilla's crosshair pick, with our reach) for entities; an entity wins only if it is nearer than the block hit. Hovered stacks/ingredients (screens) do not depend on range.

## Configuration findings
| Setting | Defined | Consumed | Default |
|---|---|---|---|
| `rangeSearch` | `WikiConfig.RANGE_SEARCH` | `WikiConfig.range(NORMAL)` -> `WikiTargets.lookedAt` (H) | 4.5 |
| `liquidRangeSearch` | `LIQUID_RANGE_SEARCH` | `range(LIQUID)` (Ctrl+H) | 4.5 |
| `longRangeSearch` | `LONG_RANGE_SEARCH` | `range(LONG)` (Alt+H) | 64 |
| `liquidLongRangeSearch` | `LIQUID_LONG_RANGE_SEARCH` | `range(LONG_LIQUID)` (Ctrl+Alt+H) | 32 |
Four separate `defineInRange` entries (0.5..512); `range()` is a switch with one entry per mode; nothing is shared. Unit-tested: four distinct config keys, correct mode per modifier combination.

## Changes made
1. `client/SearchMode` (new) and `config/WikiConfig`: the four independent range settings + `range(mode)`.
2. `client/WikiKeys`: new mapping `OPEN_WIKI_LONG` (Alt+H, rebindable). Ctrl+Alt+H = that key + Ctrl. In screens, long chords are tested first (otherwise Ctrl+Alt+H would match the Ctrl+H chord, whose check only requires Ctrl to be held). In-game, `consumeInGame()` takes the mode from the mapping that fired plus the physical Ctrl/Alt state, because NeoForge may deliver Ctrl+Alt+H as the Ctrl+H or the Alt+H mapping.
3. `client/WikiTargets`: `lookedAt(SearchMode)` uses the mode's own range (see above).
4. `client/jei/JeiHover`: fixed the nested Optional; the recipe screen is now asked for `ITEM_STACK` and the platform fluid type (the two types NTM uses). No speculative types added.
5. **H now opens the JCEF browser** (`WikiEvents.open`): the article name is still resolved with `WikiSession.load(candidates)` (keeps display-name -> mapped-article fallback), then `ChromiumProofScreen.open(mc, parent, url, message)` shows `https://nucleartech.wiki/wiki/<Title>` (`UrlInput.encodeTitle`). If nothing resolves, the Special:Search page for the display name is shown. With no target the browser opens on the Main Page with a status line. `BrowserSession.showAddress` queues a new active tab (reuses the active tab at the tab limit) and `ensureFirstTab` no longer opens a Home tab when one is already queued. If Chromium failed to start (`MCEF.State.FAILED`), the legacy `WikiScreen` is used as before.
6. `en_us.json`: key names and messages. `tools/Phase9SelfTest.java`.

## Already implemented (no change needed)
Hovered slot lookup; JEI ingredient-list and bookmark hover; `ItemStack`/`FluidStack` -> `WikiTarget` conversion; `hbm:` searchability and `mappedObjects`; typing guard for EditBox and JEI search; entity -> block priority; liquid targeting; all Phase 8 browser behaviour (untouched: `WikiUrls`, `WikiBrowserSecurity`, rendering, input, tab/menu code).

## Behaviour changes to be aware of
- H/Ctrl+H/Alt+H/Ctrl+Alt+H open the **JCEF** window (new tab per lookup) instead of the legacy screen. The legacy `WikiScreen` stays in the code as the fallback.
- Normal entity reach was vanilla 3 blocks; it is now `rangeSearch` (4.5) like blocks. Set `rangeSearch=3` to get the old entity reach back.
- Resolving the name costs one API request (and fetches the article HTML, which is discarded).

## Acceptance
| Criterion | Result |
|---|---|
| Existing H search / behaviour preserved | PARTIAL: same target logic, candidates and fallback; destination changed to JCEF by design (see above). **G** |
| JEI item search (list, bookmarks) | Already worked; unchanged. **G** |
| JEI recipe-screen ingredient (item, fluid) | Fixed by code reading (root cause above). **G** |
| NTM-specific ingredients | Only item and fluid exist; both handled. |
| "Nothing to look up" gone for supported ingredients | Expected; **G** |
| Normal block / entity / liquid | Implemented with `rangeSearch` / `liquidRangeSearch`. **G** |
| Alt+H long block/entity; Ctrl+Alt+H long liquid | Mode mapping unit-tested; key delivery in game **G** (see Remaining). |
| Four ranges independent | PASS by code + test (separate entries, separate switch arms). Changing one in the config screen only affects its mode. |

## Remaining issues
- Nothing was built or run. The entity ray test uses `getEntities`, `getPickRadius`, `AABB.clip` and `Entity.pick(double, float, boolean)`; the latter was already used, the others are long-standing Minecraft APIs but unchecked against 26.2.
- Ctrl+Alt+H in-game depends on NeoForge firing at least one of the three H mappings with Ctrl+Alt held; I could not check NeoForge's modifier resolution here. If it does nothing in game, send me the log and I will switch the in-game path to the raw key event.
- Rebinding `OPEN_WIKI_LONG` to a Ctrl-modified chord would make it always long-liquid.
- Fluid-identifier items search by item name, not by the fluid they hold (existing behaviour, not changed).
