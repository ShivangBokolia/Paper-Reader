# Paper Reader: Paperwhite Look Implementation Plan (Plan 2 of 5)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the app look and behave like a Kindle Paperwhite: greyscale everywhere (with a colour-covers opt-out), brightness and warmth sliders, dark mode, an optional page-turn flash, a cycling reader footer with pace-based time estimates, a library status line, and library paging.

**Architecture:** A new `display` package owns the cross-cutting settings (colour covers, dark mode, brightness, warmth, flash) and the shared light/dark colour tokens every screen already built in Plan 1 reads instead of hardcoding its own `Color(0xFF...)` values. A new `settings` package adds the Settings screen the PRD names but Plan 1 never built. Reader-only additions (footer modes, reading pace, flash) stay in `reader/`; the library-only addition (paging, status line) stays in `library/`.

**Tech Stack:** Same as Plan 1 (Kotlin, Jetpack Compose, Room, DataStore, Readium Kotlin Toolkit). No new Gradle dependencies: `androidx.compose.material3.Slider` and `androidx.compose.foundation.pager.HorizontalPager` are already reachable transitively (material3/foundation are already resolved dependencies — `LibraryScreen.kt` already uses `androidx.compose.foundation.lazy.*`).

**Spec:** `docs/2026-12-20-paper-reader-prd.md`. Requirement ids F12, F15, F18, F23–F28 below refer to it. This plan is written against the code Plan 1 produced (`docs/plans/2026-12-20-reader-core.md`, merged to `main`) — read both before starting; file/interface references below are to the real, current `app/src/main/java/app/paperreader/` sources, not approximations.

## Global Constraints

- Palette stays black-on-cream in light mode (`#F7F5EF` background, `#000000` text, no accent colour, no ripples, no elevation — same discipline as Plan 1). Dark mode (F27) flips this to white-on-black (`#FFFFFF` text, `#000000` background) app-wide, not just in the reader.
- Brightness slider: 0–24, independent of system brightness (F25).
- Warmth slider: 0–24, amber tint from none to deep amber, plus a schedule option that is warm from sunset to sunrise using device-local time only — no location, no network (F26). No `android.permission.INTERNET` anywhere in this plan either; the schedule is a fixed local-time window, not a geolocation or NTP lookup.
- Flash on page turn: Off / Every page / Every 6 pages, default Off (F15).
- Colour covers switch: default Off, i.e. covers and in-book images are grey by default (F23, F24).
- Page turns stay instant: nothing in this plan may reintroduce an animation or block the main thread on a tap. Greyscale is applied via a CSS filter inside the EPUB WebView, not a view-level `ColorMatrix`, to keep page turns fast (this is the PRD's own stated reason, not this plan's invention).
- No Kindle/Amazon naming anywhere, consistent with Plan 1.

## Review Focus

1. **Dark mode toggled mid-session** — the open book's EPUB content and the whole app chrome (library, reader menu, Aa/Settings panels) must flip colours together without a restart; a stale light-mode page rendered on a dark background (or vice versa) is the failure mode the PRD's "look like a Paperwhite" goal cannot tolerate.
2. **Warmth schedule crossing its sunset/sunrise boundary during an open reading session** — warmth must update as time passes without the user touching anything, and a manual warmth-slider drag while the schedule is on must have one defined, non-surprising effect (this plan pins: the schedule overrides the manual value whenever it's on; dragging the slider while the schedule is on has no effect until the schedule is turned off).
3. **The page-turn flash counter across a killed/reopened reader** — the counter is cosmetic session state, not reading progress; it must reset to zero each time the reader screen is (re)opened, not persist or crash on a stale value.
4. **A reading-pace time estimate requested right after opening a book (or after a Go To jump)** — with too little data to estimate a rate, the footer must show a plain "Estimating…" placeholder, never a crash, a negative number, or an infinite/absurd value.
5. **A book removed from the library while the grid is paged past page 1** — removing a book from the current page (or any earlier page) can push the current page index past the new last page; the grid must clamp to the new last valid page, not crash on an out-of-range `HorizontalPager` state.

---

## File Structure

```
app/src/main/java/app/paperreader/
  display/
    DisplaySettings.kt      colourCovers/darkMode/brightness/warmth/schedule/flash model + DataStore store
    AppPalette.kt            light/dark colour tokens + CompositionLocal
    BrightnessWarmthPanel.kt the "☀" panel: two sliders + schedule toggle
    BrightnessWarmthOverlay.kt applies window brightness + renders the amber overlay, mounted once at the NavHost root
  settings/
    SettingsScreen.kt        new "settings" route: colour covers switch, dark mode switch, flash-on-page-turn control
  reader/
    ReaderFooter.kt          FooterMode enum, cycling, text builder (replaces the hardcoded footer text in ReaderScreen.kt)
    ReadingPaceTracker.kt    session-scoped reading-rate estimate from locator samples
    FlashOverlay.kt          full-screen flash effect driven by DisplaySettings.flashMode and a page-turn counter
    (ReaderScreen.kt, ReaderMenu.kt, AaPanel.kt, ReaderSettings.kt — modified)
  library/
    LibraryStatusLine.kt     time + battery status row above the existing top bar
    (LibraryScreen.kt, LibraryViewModel.kt — modified for paging + the "☀"/"Settings" entries)
  (MainActivity.kt, AppContainer.kt — modified)
app/src/test/java/app/paperreader/...   mirrors main
```

---

### Task 1: Display settings model and store

**Files:**
- Create: `display/DisplaySettings.kt`
- Test: `display/DisplaySettingsTest.kt`
- Modify: `AppContainer.kt` (add `val display: DisplaySettingsStore`, backed by its own top-level `preferencesDataStore(name = "display_settings")`, same pattern as `readerSettingsPrefs`)

**Interfaces:**
- Produces:
  - `enum class FlashMode { OFF, EVERY_PAGE, EVERY_SIX_PAGES }`
  - `data class DisplaySettings(val colourCovers: Boolean = false, val darkMode: Boolean = false, val brightnessStep: Int = 24 /* 0..24 */, val warmthStep: Int = 0 /* 0..24 */, val warmthSchedule: Boolean = false, val flashMode: FlashMode = FlashMode.OFF)`
  - `fun DisplaySettings.effectiveWarmthStep(now: java.time.LocalTime = java.time.LocalTime.now()): Int` — returns `warmthStep` unchanged when `warmthSchedule` is false; when true, returns `24` for `now >= 18:00 || now < 06:00`, else `0` (fixed local-time window, no location, per Global Constraints).
  - `fun Int.brightnessFraction(): Float` — `(this / 24f).coerceIn(0.02f, 1f)` (the `0.02f` floor keeps the screen from going fully black at step 0).
  - `fun Int.warmthAlpha(): Float` — `(this / 24f).coerceIn(0f, 1f) * 0.45f`.
  - `class DisplaySettingsStore(dataStore: DataStore<Preferences>)` with `val settings: Flow<DisplaySettings>`, `suspend fun update(transform: (DisplaySettings) -> DisplaySettings)` — same shape as `ReaderSettingsStore` in `reader/ReaderSettings.kt`; unknown/missing keys fall back to `DisplaySettings()` defaults.

- [ ] **Step 1: Write failing tests**
  - `defaults_areColourCoversOffDarkModeOffBrightnessMaxWarmthNoneFlashOff`
  - `effectiveWarmthStep_scheduleOff_returnsRawWarmthStep` — `warmthSchedule = false, warmthStep = 10` at any time → `10`
  - `effectiveWarmthStep_scheduleOn_isFullAtTwentyAndZeroAtNoon` — `warmthSchedule = true` at `20:00` → `24`; at `12:00` → `0`
  - `effectiveWarmthStep_scheduleOn_boundaryAtEighteenHundred` — exactly `18:00` → `24`; exactly `06:00` → `0`
  - `brightnessFraction_zeroStepHasFloor` — `0.brightnessFraction()` → `0.02f`; `24.brightnessFraction()` → `1f`
  - `warmthAlpha_maxStepIsPointFourFive` — `24.warmthAlpha()` → `0.45f`; `0.warmthAlpha()` → `0f`
  - `store_roundTripsSettings` — update to `colourCovers=true, darkMode=true, brightnessStep=5, warmthStep=12, warmthSchedule=true, flashMode=EVERY_SIX_PAGES`, read back equal
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*DisplaySettingsTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement `DisplaySettings.kt`, wire `AppContainer.display`.**
- [ ] **Step 4: Run the same command.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add display settings model and store"`

---

### Task 2: Shared app palette and dark mode

**Files:**
- Create: `display/AppPalette.kt`
- Test: `display/AppPaletteTest.kt`
- Modify: `MainActivity.kt` (provide the palette at the NavHost root, replace its hardcoded `PageBackground`), `library/LibraryScreen.kt` (replace its hardcoded `TextBlack`/`SubtleGrey`/`CoverPlaceholderGrey`/`CardBackground` with palette reads), `reader/ReaderMenu.kt` (replace `MenuBarBackground`/`TextBlack`), `reader/ReaderScreen.kt` (replace `PageBackground`/`TextBlack`/`FooterGrey`; thread the palette into `toEpubPreferences`), `reader/AaPanel.kt` (replace `PanelBackground`/`TextBlack`/`LabelGrey`), `reader/ReaderSettings.kt` (`toEpubPreferences` signature change, see Interfaces)

**Interfaces:**
- Consumes: `DisplaySettingsStore.settings` (Task 1, for `darkMode`)
- Produces:
  - `data class AppPalette(val pageBackground: Color, val text: Color, val subtleText: Color, val cardBackground: Color, val footerText: Color, val coverPlaceholder: Color)`
  - `val LightPalette = AppPalette(pageBackground = Color(0xFFF7F5EF), text = Color(0xFF000000), subtleText = Color(0xFF777777), cardBackground = Color(0xFFEDEAE0), footerText = Color(0xFF999999), coverPlaceholder = Color(0xFFCCCCCC))`
  - `val DarkPalette = AppPalette(pageBackground = Color(0xFF000000), text = Color(0xFFFFFFFF), subtleText = Color(0xFFAAAAAA), cardBackground = Color(0xFF1A1A1A), footerText = Color(0xFF888888), coverPlaceholder = Color(0xFF333333))`
  - `val LocalAppPalette = staticCompositionLocalOf { LightPalette }`
  - `fun AppPalette.forDarkMode(darkMode: Boolean): AppPalette` — returns `DarkPalette` if `darkMode` else `LightPalette` (trivial helper so callers don't repeat the `if`)
- **Breaking change to Plan 1's interface:** `reader/ReaderSettings.kt`'s `fun ReaderSettings.toEpubPreferences(): EpubPreferences` becomes `fun ReaderSettings.toEpubPreferences(palette: AppPalette): EpubPreferences`, using `palette.pageBackground`/`palette.text` in place of the hardcoded `Color(0xFFF7F5EF.toInt())`/`Color(0xFF000000.toInt())`. `ReaderScreen.kt`'s `EpubNavigatorHost` (both call sites: `createFragmentFactory`'s `initialPreferences` and the `LaunchedEffect` calling `submitPreferences`) passes the palette resolved from `LocalAppPalette.current`.

- [ ] **Step 1: Write failing tests**
  - `forDarkMode_false_returnsLightPalette`
  - `forDarkMode_true_returnsDarkPalette`
  - `lightPalette_matchesPlan1Colours` — pins `LightPalette.pageBackground == Color(0xFFF7F5EF)` and `.text == Color(0xFF000000)`, so this task cannot silently drift Plan 1's existing light-mode colours
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*AppPaletteTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement `AppPalette.kt`.** Then thread it through every modified file: `MainActivity.kt` collects `container.display.settings` once at the NavHost root and provides `LocalAppPalette provides LightPalette.forDarkMode(darkMode)` around the whole `NavHost`; every other modified file replaces its private `Color(0xFF...)` vals with `LocalAppPalette.current.<field>` reads inside its composables (not at file scope, since `LocalAppPalette.current` is only readable inside composition).
- [ ] **Step 4: Run** `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, and confirm by reading the diff that no file still has a private hardcoded `Color(0xFF...)` for anything `AppPalette` now covers.
- [ ] **Step 5: Commit** `git commit -m "add shared app palette and wire dark mode through every screen"`

---

### Task 3: Brightness and warmth

**Files:**
- Create: `display/BrightnessWarmthPanel.kt`, `display/BrightnessWarmthOverlay.kt`
- Test: `display/BrightnessWarmthOverlayTest.kt` (the pure mapping logic only; the panel and the window-brightness side effect are UI, verified manually per Task 10)
- Modify: `MainActivity.kt` (mount `BrightnessWarmthOverlay` once around the `NavHost`), `library/LibraryScreen.kt` (add a "☀" button to `LibraryTopBar` toggling the panel), `reader/ReaderMenu.kt` (add a "☀" button alongside "Aa")

**Interfaces:**
- Consumes: `DisplaySettingsStore` (Task 1), `AppPalette`/`LocalAppPalette` (Task 2)
- Produces:
  - `@Composable fun BrightnessWarmthOverlay(settings: DisplaySettings, content: @Composable () -> Unit)` — sets the host `Activity`'s `window.attributes.screenBrightness = settings.brightnessStep.brightnessFraction()` as a `SideEffect` (cheap, idempotent, same pattern as `ReaderScreen.kt`'s `OrientationLockEffect`), renders `content()`, then draws a full-size amber `Box` on top with `Color(0xFFFF9500).copy(alpha = settings.effectiveWarmthStep().warmthAlpha())`, `Modifier.fillMaxSize()`, and no pointer input (taps must pass through to `content()` — use `Modifier.pointerInput(Unit) {}`-free approach: a plain non-clickable `Box` already doesn't consume touch input in Compose, so no special handling is needed beyond not adding a `clickable`).
  - `@Composable fun BrightnessWarmthPanel(visible: Boolean, settings: DisplaySettings, onSettingsChange: (DisplaySettings) -> Unit, modifier: Modifier = Modifier)` — bottom-anchored, instant show/hide (same convention as `AaPanel`): a `Slider` labelled "Brightness" bound to `settings.brightnessStep` (0–24, integer steps), a `Slider` labelled "Warmth" bound to `settings.warmthStep` (0–24, integer steps, disabled/non-interactive while `settings.warmthSchedule` is true per Review Focus #2), and a "Schedule warmth" switch bound to `settings.warmthSchedule`. Every change calls `onSettingsChange` with the updated `DisplaySettings` copy.
  - Material3's default `Slider`/`Switch` carry their own thumb elevation and ripple, which the Global Constraints forbid. Pass `colors = SliderDefaults.colors(...)`/`SwitchDefaults.colors(...)` with every colour pinned to black/grey/page-background (no default `MaterialTheme` tonal colours), and wrap both controls' composition in the same `CompositionLocalProvider(LocalIndication provides NoIndication)` the screen already provides — confirm by reading `Slider`'s/`Switch`'s real default implementation whether thumb elevation is a separate `tonalElevation`/`shadowElevation` parameter that needs its own explicit `0.dp` override, the same way Plan 1 had to investigate real Compose/Readium defaults rather than assuming.

- [ ] **Step 1: Write failing test** `BrightnessWarmthOverlayTest.windowBrightness_matchesStepFraction` — a Robolectric test constructing the composable in an `Activity` and asserting `activity.window.attributes.screenBrightness` equals `step.brightnessFraction()` after composition, for `step = 0` and `step = 24`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*BrightnessWarmthOverlayTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement both composables.** Wire `MainActivity.kt`: `BrightnessWarmthOverlay(settings = displaySettings) { NavHost(...) }`. Wire a `☀` toggle button into `LibraryTopBar` (next to the grid/list toggle) and into `ReaderMenu` (next to "Aa"), each toggling a local `panelVisible` state and rendering `BrightnessWarmthPanel`.
- [ ] **Step 4: Run tests.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add brightness and warmth controls"`

---

### Task 4: Settings screen

**Files:**
- Create: `settings/SettingsScreen.kt`
- Test: `settings/SettingsScreenTest.kt` — none planned beyond what Task 1 already covers (this screen is thin UI over `DisplaySettingsStore`); if any pure logic emerges while implementing, test it, otherwise this file may stay empty and that is acceptable.
- Modify: `MainActivity.kt` (add route `"settings"`), `library/LibraryScreen.kt` (add a "Settings" entry to the existing `⋮` `DropdownMenu`, alongside "Books folder…"/"Refresh")

**Interfaces:**
- Consumes: `DisplaySettingsStore` (Task 1)
- Produces: `@Composable fun SettingsScreen(settings: DisplaySettingsStore, onBack: () -> Unit)` — collects `settings.settings`, renders three rows: a "Colour covers" switch bound to `colourCovers`, a "Dark mode" switch bound to `darkMode`, and a "Flash on page turn" three-way `OptionChip`-style control (reuse the chip look from `AaPanel.kt`'s `OptionChip` — either extract it to a small shared composable, or duplicate the ~15-line private composable; given it's this small, duplication here is acceptable and simpler than extracting a cross-package shared UI component for one reuse) bound to `flashMode`'s three values. Every change calls `settings.update { ... }` directly (this screen is simple enough that it does not need its own `ViewModel` — it reads and writes `DisplaySettingsStore` straight from the composable, the same way `ReaderScreen.kt`'s `AaPanel` wiring calls `settings.update` from a `scope.launch` inline rather than through an intermediate view model).

- [ ] **Step 1: No new tests are mandated by this task; implement directly (see Interfaces above for why).**
- [ ] **Step 2: Implement `SettingsScreen.kt`.** Wire the route in `MainActivity.kt` and the "Settings" `DropdownMenuItem` in `LibraryScreen.kt`'s `LibraryTopBar`, navigating to `"settings"`.
- [ ] **Step 3: Run** `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS (no regressions).
- [ ] **Step 4: Commit** `git commit -m "add settings screen"`

---

### Task 5: Greyscale for covers and in-book images

**Files:**
- Modify: `library/LibraryScreen.kt` (`BookCover`'s `Image` call), `reader/ReaderScreen.kt` (`epubFontConfiguration`/navigator configuration, or wherever the implementer finds Readium's real custom-CSS injection point — see note below)
- Test: `library/LibraryScreenGreyscaleTest.kt` — a pure-function test only (see Interfaces); the EPUB-side CSS injection has no unit-testable surface and is verified manually per Task 10.

**Interfaces:**
- Consumes: `DisplaySettings.colourCovers` (Task 1)
- Produces:
  - `fun greyscaleColorFilter(): androidx.compose.ui.graphics.ColorFilter` — a `ColorFilter.colorMatrix` with a standard saturation-0 `ColorMatrix` (`setToSaturation(0f)`), applied to `BookCover`'s `Image(colorFilter = if (colourCovers) null else greyscaleColorFilter(), ...)`. This is a per-image Compose render-time filter, not a view-hierarchy-wide one, so it carries no page-turn-latency cost (covers aren't on the page-turn hot path at all).
  - For in-book images: investigate Readium's real EPUB navigator configuration for a CSS-injection point (the brief's best guess, to verify against the actual 3.2.0 API the same way Plan 1's Task 3/8/9 verified Readium internals: either `EpubNavigatorFragment.Configuration` accepts additional raw CSS, or there's a `ReadingProgression`/stylesheet override hook). If a clean injection point exists, add a scoped rule equivalent to `img, svg, image { filter: grayscale(1); }` gated on `!colourCovers`, applied the same way `epubFontConfiguration()` is already applied today. If no such hook exists in the real API after a real investigation, report that back (DONE_WITH_CONCERNS is the right status, not a silent skip) rather than guessing at an API that isn't there — in-book image greyscale is real scope, but it is gated by what Readium 3.2.0 actually exposes, which this plan cannot verify without the implementer reading the real jars/source as Plan 1 repeatedly did.

- [ ] **Step 1: Write failing test** `greyscaleColorFilter_isNotNull` (a trivial smoke test that the filter constructs without throwing — the real assertion that covers actually render differently is a visual check, out of reach for a unit test).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*LibraryScreenGreyscaleTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement the cover filter and investigate/implement the in-book-image CSS hook.**
- [ ] **Step 4: Run** `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add greyscale for covers and in-book images"`

---

### Task 6: Flash on page turn

**Files:**
- Create: `reader/FlashOverlay.kt`
- Test: `reader/FlashOverlayTest.kt`
- Modify: `reader/ReaderViewModel.kt` (page-turn counting), `reader/ReaderScreen.kt` (mount `FlashOverlay`)

**Interfaces:**
- Consumes: `DisplaySettings.flashMode` (Task 1), `ReaderViewModel.pageTurns` (existing, Plan 1)
- Produces:
  - `fun shouldFlash(flashMode: FlashMode, pageTurnCount: Int): Boolean` — pure function: `false` for `OFF`; `true` for every `pageTurnCount` under `EVERY_PAGE`; `true` only when `pageTurnCount % 6 == 0` under `EVERY_SIX_PAGES` (and `pageTurnCount` starts at `1` for the first page turn, so the 6th, 12th, … turns flash, matching "every 6 pages" literally).
  - `ReaderViewModel` gains a `private var pageTurnCount = 0` (reset to `0` in `init`, i.e. every time a `ReaderViewModel` is constructed — per Review Focus #3, this is session-scoped, never persisted) and a `val flashRequests: SharedFlow<Unit>` that `onTap` emits to via `tryEmit` whenever `shouldFlash(currentFlashMode, ++pageTurnCount)` is true for a `PREVIOUS`/`NEXT` tap that actually results in a page turn (i.e. the menu is not visible) — `ReaderViewModel` needs the current `FlashMode` passed in somehow; simplest: add a `flashMode: StateFlow<FlashMode>` constructor parameter (production passes `container.display.settings.map { it.flashMode }.stateIn(...)`; tests pass a plain `MutableStateFlow(FlashMode.OFF)` or whatever value the test needs).
  - **This is a breaking constructor change to a Plan 1 class.** `ReaderViewModel`'s constructor goes from `(bookId, repo, opener, scope)` to `(bookId, repo, opener, scope, flashMode)`. Every existing call site must be updated, not just new ones: `ReaderScreen.kt`'s `remember(bookId) { ReaderViewModel(bookId, repo, opener, scope) }`, and every construction in the existing `reader/ReaderViewModelTest.kt` (six call sites, one per test — add a trailing `flashMode = MutableStateFlow(FlashMode.OFF)` argument to each, since none of Plan 1's six tests exercise flash behaviour and `OFF` keeps them unaffected).
  - `@Composable fun FlashOverlay(trigger: SharedFlow<Unit>)` — on each emission, briefly shows a solid black `Box` (`Modifier.fillMaxSize().background(Color.Black)`) for ~100ms total (fade or hard-cut, implementer's choice since the PRD doesn't specify the transition style, only that page turns elsewhere stay instant — a hard cut at 50ms-on/50ms-off via `LaunchedEffect(Unit) { trigger.collect { visible = true; delay(50); visible = false } }` is the simplest compliant choice) then disappears.

- [ ] **Step 1: Write failing tests**
  - `shouldFlash_off_isAlwaysFalse`
  - `shouldFlash_everyPage_isTrueForEveryCount`
  - `shouldFlash_everySixPages_isTrueOnlyAtMultiplesOfSix` — count `1..5` → false, `6` → true, `7..11` → false, `12` → true
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*FlashOverlayTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement `shouldFlash`, the `ReaderViewModel` additions, and `FlashOverlay`.** Mount `FlashOverlay(viewModel.flashRequests)` inside `ReaderScreen.kt`'s existing `CompositionLocalProvider(LocalIndication provides NoIndication) { Box { ... } }`, as a sibling after `AaPanel` so it renders on top.
- [ ] **Step 4: Run tests.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add page-turn flash option"`

---

### Task 7: Footer modes and reading-pace time estimates

**Files:**
- Create: `reader/ReaderFooter.kt`, `reader/ReadingPaceTracker.kt`
- Test: `reader/ReaderFooterTest.kt`, `reader/ReadingPaceTrackerTest.kt`
- Modify: `reader/ReaderScreen.kt` (replace the hardcoded `footerText` function and its `Text` call with `ReaderFooter`'s cycling logic), `reader/ReaderSettings.kt` or `AppContainer.kt` (persist the chosen `FooterMode` — reuse `ReaderSettingsStore`: add `footerMode: FooterMode = FooterMode.LOCATION` as a seventh field, same pattern as its six existing fields)

**Interfaces:**
- Consumes: `Locator` (existing, Plan 1), `ReaderSettingsStore` (existing, Plan 1, extended)
- Produces:
  - `enum class FooterMode { LOCATION, PAGE_IN_BOOK, TIME_LEFT_CHAPTER, TIME_LEFT_BOOK, NONE }`
  - `fun FooterMode.next(): FooterMode` — cycles in declaration order, wrapping `NONE -> LOCATION`.
  - `class ReadingPaceTracker` with `fun record(totalProgression: Double, atMillis: Long = System.currentTimeMillis())` and `fun estimateMinutesPerUnitProgression(): Double?` — keeps the earliest and latest recorded sample; returns `null` until at least two samples at least 10_000ms apart exist (Review Focus #4), else `(latest.atMillis - earliest.atMillis) / 60_000.0 / (latest.totalProgression - earliest.totalProgression).coerceAtLeast(1e-6)`.
  - `fun footerText(mode: FooterMode, locator: Locator, pace: ReadingPaceTracker, chapterCount: Int): String` —
    - `LOCATION`: unchanged from Plan 1, `"Loc $location · $percent%"`.
    - `PAGE_IN_BOOK`: `"Page ${(locator.locations.totalProgression ?: 0.0).let { (it * chapterCount).roundToInt().coerceAtLeast(1) }} of $chapterCount"` (an approximation using chapter count as a page-count stand-in — the PRD's real "page in book" concept needs a page model this plan does not build; pin this explicitly as the approximation used until a real pagination model exists).
    - `TIME_LEFT_CHAPTER`: `minutesPerUnit = pace.estimateMinutesPerUnitProgression()`; if `null`, `"Estimating…"`; else `remainingInChapter = (1.0 - (locator.locations.progression ?: 0.0)) / chapterCount.coerceAtLeast(1)`, format `"${(remainingInChapter * minutesPerUnit).roundToInt()} min left in chapter"` (this treats every chapter as an equal fraction of the book — a pinned, documented approximation, not a precise per-resource-length calculation, since Plan 1 doesn't expose resource lengths).
    - `TIME_LEFT_BOOK`: same `minutesPerUnit`-or-`"Estimating…"` structure; `"${(((1.0 - (locator.locations.totalProgression ?: 0.0)) * minutesPerUnit).roundToInt())} min left in book"`.
    - `NONE`: `""`.
  - `ReaderSettings` gains `val footerMode: FooterMode = FooterMode.LOCATION`; `ReaderSettingsStore` persists it via a seventh `Preferences` key, same pattern as its existing six.

- [ ] **Step 1: Write failing tests**
  - `FooterModeTest.next_cyclesInOrderAndWraps`
  - `ReadingPaceTrackerTest.estimate_withOneSample_isNull`
  - `ReadingPaceTrackerTest.estimate_withTwoSamplesUnderTenSeconds_isNull`
  - `ReadingPaceTrackerTest.estimate_withTwoSamplesTenMinutesApart_returnsExpectedRate` — pin exact input progression/time values and the expected minutes-per-unit result
  - `ReaderFooterTest.location_matchesPlan1Format`
  - `ReaderFooterTest.timeLeftBook_withNoEstimate_showsEstimating`
  - `ReaderFooterTest.timeLeftBook_withEstimate_computesExpectedMinutes` — pin exact `totalProgression`, `minutesPerUnit`, and expected output string
  - `ReaderFooterTest.none_isBlank`
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*ReaderFooter*' --tests '*ReadingPaceTracker*'`. Expected: FAIL.
- [ ] **Step 3: Implement both files and the `ReaderSettings`/`ReaderSettingsStore` extension.** In `ReaderScreen.kt`'s `EpubNavigatorHost`, record every locator into a remembered `ReadingPaceTracker` alongside the existing `footerLocator` update, and make the footer `Text`'s `Modifier` `.clickable(onClick = { onSettingsChange(readerSettings.copy(footerMode = readerSettings.footerMode.next())) })` (reuse the `onSettingsChange` plumbing `AaPanel` already uses).
- [ ] **Step 4: Run tests.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add footer modes and reading pace estimates"`

---

### Task 8: Library status line

**Files:**
- Create: `library/LibraryStatusLine.kt`
- Test: `library/LibraryStatusLineTest.kt` (pure formatting only; the live battery/time reads are verified manually per Task 10)

**Interfaces:**
- Produces:
  - `fun formatStatusTime(hour: Int, minute: Int): String` — `"H:MM"` with no leading zero on the hour, zero-padded minute (e.g. `hour=10, minute=42` → `"10:42"`; `hour=9, minute=5` → `"9:05"`).
  - `fun formatBatteryBars(percent: Int): String` — four characters, each `▮` (filled) or `▯` (empty), proportional to `percent` out of 100 (`(percent / 25.0).roundToInt().coerceIn(0, 4)` filled bars), followed by `" $percent%"` — matching the PRD sketch `"▮▮▮▯ 76%"`.
  - `@Composable fun LibraryStatusLine(modifier: Modifier = Modifier)` — reads the current time (`java.time.LocalTime.now()`) and battery percentage (`context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))`'s `EXTRA_LEVEL`/`EXTRA_SCALE`) once per composition and every 30 seconds thereafter via a `LaunchedEffect(Unit) { while (true) { ...; delay(30_000) } }` loop, rendering `"${formatStatusTime(...)}          ${formatBatteryBars(...)}"` left/right-aligned in a `Row`.

- [ ] **Step 1: Write failing tests**
  - `formatStatusTime_noLeadingZeroOnHour_zeroPaddedMinute`
  - `formatBatteryBars_fullAndEmpty` — `100` → `"▮▮▮▮ 100%"`, `0` → `"▯▯▯▯ 0%"`
  - `formatBatteryBars_seventySixPercent_matchesPrdSketch` — `76` → `"▮▮▮▯ 76%"` (pins the PRD's own example exactly)
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*LibraryStatusLineTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Mount `LibraryStatusLine()` in `LibraryScreen.kt` as the first row, above the existing `LibraryTopBar`.
- [ ] **Step 4: Run tests.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add library status line"`

---

### Task 9: Library paging

**Files:**
- Modify: `library/LibraryScreen.kt` (`LibraryGrid` only — `LibraryList` stays a scrolling `LazyColumn`, since F12 names "the grid" specifically), `library/LibraryViewModel.kt` (add a remembered/clamped current-page index if state needs to survive a book-list change)

**Interfaces:**
- Consumes: `LibraryUiState.books` (existing, Plan 1)
- Produces:
  - `fun pageCount(bookCount: Int, columns: Int, rows: Int): Int` — `ceil(bookCount / (columns * rows).toDouble()).toInt().coerceAtLeast(1)`.
  - `fun clampPage(currentPage: Int, pageCount: Int): Int` — `currentPage.coerceIn(0, pageCount - 1)` (Review Focus #5: a book removed out from under the current page must not leave the pager on an invalid index).
  - `LibraryGrid` is rewritten around `androidx.compose.foundation.pager.HorizontalPager`: measure the available width/height with `BoxWithConstraints`, compute `columns = (maxWidth / 140.dp).toInt().coerceAtLeast(1)` and `rows = (maxHeight / 220.dp).toInt().coerceAtLeast(1)` (`220.dp` is a pinned constant covering the existing `aspectRatio(0.7f)` cover plus its progress-label row), chunk `books.chunked(columns * rows)` into pages, and render a `HorizontalPager(state = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) }))` with a "Page X of Y" label and "‹"/"›" buttons below it that call the pager state's `animateScrollToPage`/jump (instant, no animation, consistent with Global Constraints — use a direct scroll, not `animateScrollToPage`, if a non-animated jump is available on the API in use; if only an animated API exists, that is an acceptable, narrow exception to the no-animation rule since it is page-to-page library navigation, not the reader's page-turn tap).

- [ ] **Step 1: Write failing tests**
  - `pageCount_exactMultiple_hasNoEmptyTrailingPage` — `bookCount=12, columns=4, rows=3` → `1`; `bookCount=13` → `2`
  - `pageCount_zeroBooks_isOnePage` — `bookCount=0` → `1` (an empty library still shows one, empty, page rather than a "page 0 of 0" state)
  - `clampPage_pastEnd_clampsToLastPage` — `currentPage=3, pageCount=2` → `1`
  - `clampPage_withinRange_isUnchanged`
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*LibraryGrid*'` (name the test file/class to match wherever `pageCount`/`clampPage` end up — `library/LibraryPagingTest.kt` is a reasonable choice). Expected: FAIL.
- [ ] **Step 3: Implement `pageCount`/`clampPage`, rewrite `LibraryGrid`.**
- [ ] **Step 4: Run tests.** Expected: PASS. On device (Task 10 covers this formally): confirm swiping and the ‹/› buttons page correctly, and that removing a book from a later page while viewing it doesn't crash.
- [ ] **Step 5: Commit** `git commit -m "add library paging"`

---

### Task 10: Milestone check

- [ ] **Step 1: Run** `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease`. Expected: all tests pass, no lint errors, release APK built and installable (Plan 1 already wired `signingConfig = signingConfigs.getByName("debug")` onto `release`).
- [ ] **Step 2: Airplane-mode walkthrough on the Tab S5e** (or the real device, if still connected) covering: dark mode toggled while a book is open (Review Focus #1); brightness and warmth sliders, including the schedule toggle disabling manual warmth control; colour-covers switch affecting both library covers and in-book images; flash-on-page-turn in both modes; footer cycling through all five modes, including a fresh book open showing "Estimating…" before enough pace data exists; the library status line's time/battery; library paging, including removing a book while on a later page. Record each as pass/fail/note in `docs/milestone-2-check.md` (same format as `docs/milestone-1-check.md`).
- [ ] **Step 3: Commit** `git commit -m "milestone 2 check"`
