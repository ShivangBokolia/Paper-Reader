# Paper Reader: Reader Polish Round 2 Implementation Plan (Plan 7)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix six issues the user found after Plan 6 landed: the reader's top-bar icons still don't match Library's new Material-icon style, the Brightness panel (unlike Aa) doesn't dismiss on an outside tap, the Notes & Highlights title isn't centred, returning from Notes & Highlights fully re-opens the EPUB (a real, not just perceived, slowdown), Wide margins need more vertical space, and the Library screen has no status-bar show/hide toggle the way the reader does.

**Architecture:** Five of the six fixes are same-size, independent changes following patterns Plan 6 already established (`Icon`/`IconButton` from `material-icons-extended`, the scrim-`Box` outside-tap-dismiss pattern, the `Box`-with-`Alignment.Center` title pattern, a `DataStore`-backed boolean settings field). The sixth (Task 4) is a genuine architecture change: Notes & Highlights moves from its own `NavHost` destination to a full-screen overlay hosted inside `ReaderScreen`, the same convention already used for `AaPanel`/`BrightnessWarmthPanel`/`DictionaryCard` — this is what actually eliminates the EPUB re-open, not a cosmetic masking of it.

**Tech Stack:** Kotlin, Jetpack Compose (Material3), Readium `EpubNavigatorFragment`/`Navigator`, AndroidX DataStore Preferences, AndroidX Navigation Compose, JUnit4 + Robolectric + Truth for tests.

**Spec:** This plan has no separate spec document — the six requirements below are the spec, given directly by the user after testing the Plan 6 build on-device, with two open numeric/architectural choices resolved directly with the user (Wide margin: 64dp; Task 4: fix the EPUB-reopen root cause via the overlay conversion, not a smaller band-aid). There is no PRD section to cite; each task states its own acceptance criterion inline.

## Global Constraints

- No accent colour, no ripples, no elevation — every control reads its colour from `LocalAppPalette.current` and renders inside the existing `CompositionLocalProvider(LocalIndication provides NoIndication)` wrapper already present in each screen.
- `material-icons-extended` is already a dependency (added in Plan 6 Task 4) — new icon usages in this plan need no further `libs.versions.toml`/`build.gradle.kts` changes.
- Icon-only buttons must keep a non-null, non-empty `contentDescription` (same accessibility requirement Plan 6 Task 4 established; `lintDebug`'s `ContentDescription` check is the automated half of this).
- This codebase has no Compose UI test harness — every existing test is a Robolectric JVM unit test against pure logic or a pure data/mapping function. Follow this exact pattern: extract any new pure mapping into an `internal fun`/testable class method and unit test *that*; do not attempt to add Compose UI testing infrastructure as part of this plan.
- Persisted settings follow the `ReaderSettingsStore`/`DisplaySettingsStore` pattern exactly: a `DataStore<Preferences>`-backed class, one `*_KEY` constant per field in a `private companion object`, a `Preferences.toX()` mapper with `?: defaults.field` fallback for every field, and a suspend `update(transform)`.
- Verification commands follow the convention used in `docs/plans/2026-12-24-ui-polish.md`: `./gradlew :app:testDebugUnitTest --tests '*SomeTest*'` for a single new test class, `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` as the final full-suite gate.

## Review Focus

- **Task 4's overlay conversion must not change what the Android system back button does.** Today, pressing back while Notes & Highlights is open pops back to the reader (not out of the book); with Highlights becoming a plain boolean overlay state instead of a nav destination, the system back button would otherwise fall through to `NavHost` and exit the book entirely. Task 4 adds an explicit `BackHandler(enabled = highlightsVisible)` that closes the overlay first, and its manual check exercises the system back gesture specifically, not just the on-screen "‹ Back".
- **Task 4 removes `ReaderViewModel`'s `jumpLocatorJson` constructor path entirely** (no nav-args locator is possible anymore, since Highlights never leaves the reader) **and replaces it with a live jump while the navigator is already running.** A stale or unparsable `locatorJson` on a `Highlight` row (e.g. hand-edited DB row, or a future format change) must not crash the already-open reader when tapped — the existing `runCatching { Locator.fromJSON(...) }.getOrNull()` guard is preserved, now at the call site in `ReaderScreen`, and a `null` result is a no-op (don't call `onJumpRequested`), not a crash.
- **BrightnessWarmthPanel's new outside-tap scrim must only ever be mounted while `brightnessPanelVisible` is true**, mirroring Plan 6 Task 2's AaPanel fix exactly. Since `BrightnessWarmthPanel` is drawn after `ReaderMenu` in `ReaderScreen`'s `Box`, its full-size scrim sits above the top bar in z-order while open — Task 2's manual check confirms the same documented trade-off Plan 6 already established for Aa (one tap outside closes the open panel; a second tap then reaches the intended icon), not a new regression.
- **The new Library "Status bar" setting must default to today's behaviour (visible)**, the mirror image of the reader's `showStatusBar` default (hidden) — Library has never hidden its status bar, so an existing user upgrading must see no change until they flip the new switch. Task 6's round-trip test exercises the explicit-`true`/explicit-`false` paths; the implicit-missing-key-defaults-to-visible path is the one that protects existing installs and must use the same `?: defaults.field` fallback pattern as every other field in `DisplaySettingsStore`.
- **Task 1's icon swap must not touch "‹ Library"**, the one text control in `ReaderMenu` that is a back/navigation affordance, not a settings affordance — every other text-based back control in this app (`SettingsScreen`, `NotesHighlightsScreen`, Plan 6's own Task 1) stays plain text, and `ReaderMenu` should keep that same convention rather than becoming inconsistent with the rest of the app in the other direction.

## File Structure

- Modify `app/src/main/java/app/paperreader/reader/ReaderMenu.kt` — replace the "☀"/"Aa"/"Highlights" `Text` glyphs with `IconButton`/`Icon` (Task 1).
- Modify `app/src/main/java/app/paperreader/display/BrightnessWarmthPanel.kt` — add the outside-tap scrim and `onDismiss` callback (Task 2).
- Modify `app/src/main/java/app/paperreader/reader/NotesHighlightsScreen.kt` — centre the header title (Task 3).
- Modify `app/src/main/java/app/paperreader/reader/ReaderViewModel.kt` — drop `jumpLocatorJson`; add `jumpRequests`/`onJumpRequested` (Task 4).
- Modify `app/src/main/java/app/paperreader/reader/ReaderScreen.kt` — update the `BrightnessWarmthPanel` call site (Task 2); host `NotesHighlightsScreen` as a full-screen overlay, own its export/delete/jump wiring, add the back-handler (Task 4); bump `Margins.WIDE.verticalPadding()` (Task 5).
- Modify `app/src/main/java/app/paperreader/MainActivity.kt` — remove the `"highlights/{bookId}"` route and the `"reader/{bookId}?locator=…"` query arg, collapsing the reader route back to `"reader/{bookId}"` (Task 4).
- Modify `app/src/main/java/app/paperreader/display/DisplaySettings.kt` — add `showStatusBar: Boolean = true` and its `DisplaySettingsStore` persistence (Task 6).
- Modify `app/src/main/java/app/paperreader/library/LibraryScreen.kt` — add a `StatusBarVisibility` effect driven by the new setting (Task 6).
- Modify `app/src/main/java/app/paperreader/settings/SettingsScreen.kt` — add the "Status bar" switch row (Task 6).
- Modify `app/src/test/java/app/paperreader/reader/ReaderViewModelTest.kt` — remove the two `jumpLocatorJson` tests, add `jumpRequests` coverage (Task 4).
- Modify `app/src/test/java/app/paperreader/reader/ReaderScreen.kt`'s test-adjacent `MarginsVerticalPaddingTest.kt` — update the Wide expectation to 64dp (Task 5).
- Modify `app/src/test/java/app/paperreader/display/DisplaySettingsTest.kt` — extend the round-trip test and defaults test to cover `showStatusBar` (Task 6).

---

### Task 1: Match the reader's top-bar icons to Library's icon style

**Files:**
- Modify: `app/src/main/java/app/paperreader/reader/ReaderMenu.kt`

**Interfaces:**
- Consumes: nothing new — `ReaderMenu`'s signature is unchanged (`visible`, `title`, `onBack`, `onBrightnessClick`, `onAaClick`, `onHighlightsClick`).
- Produces: nothing other tasks depend on.

`ReaderMenu`'s "☀", "Aa", and "Highlights" are plain `Text` glyphs with no explicit size, while `LibraryTopBar` (Plan 6 Task 4) now uses `IconButton`-wrapped, 24dp, `palette.text`-tinted `Icon`s for its equivalent controls. Bring the reader's three icon-only controls in line, leaving "‹ Library" as plain text (see Review Focus).

- [ ] **Step 1: Add imports.**

`androidx.compose.material.icons.Icons`, `androidx.compose.material.icons.filled.WbSunny`, `androidx.compose.material.icons.filled.TextFields`, `androidx.compose.material.icons.filled.Bookmark`, `androidx.compose.material3.Icon`, `androidx.compose.material3.IconButton`, `androidx.compose.foundation.layout.size`.

- [ ] **Step 2: Replace the three `Text` controls inside the trailing `Row`.**

```kotlin
IconButton(onClick = onBrightnessClick) {
    Icon(
        imageVector = Icons.Filled.WbSunny,
        contentDescription = "Brightness and warmth",
        tint = palette.text,
        modifier = Modifier.size(24.dp),
    )
}
IconButton(onClick = onAaClick) {
    Icon(
        imageVector = Icons.Filled.TextFields,
        contentDescription = "Text and display settings",
        tint = palette.text,
        modifier = Modifier.size(24.dp),
    )
}
IconButton(onClick = onHighlightsClick) {
    Icon(
        imageVector = Icons.Filled.Bookmark,
        contentDescription = "Highlights",
        tint = palette.text,
        modifier = Modifier.size(24.dp),
    )
}
```

`Icons.Filled.WbSunny` is the exact same icon `LibraryTopBar` uses for its brightness control — this is the one-to-one "matches the home page" case. `Row`'s existing `Arrangement.spacedBy(16.dp)` needs no change; `IconButton` has its own internal padding/min-touch-target, so the row may look very slightly wider than before — that's expected and matches `LibraryTopBar`'s own spacing.

- [ ] **Step 3: Build.**

Run: `./gradlew :app:compileDebugKotlin :app:lintDebug`
Expected: PASS — `lintDebug`'s `ContentDescription` check confirms all three new `Icon`s have one.

- [ ] **Step 4: Manual check.**

Open a book, open the top bar. Confirm the brightness icon is pixel-identical in style/size/tint to Library's brightness icon when placed side by side (back out to Library to compare). Confirm all three icons still work (open Brightness, open Aa, open Highlights) and "‹ Library" is unchanged.

- [ ] **Step 5: Commit.**

```bash
git add app/src/main/java/app/paperreader/reader/ReaderMenu.kt
git commit -m "replace reader top-bar text glyphs with sized, tinted Material icons matching Library"
```

---

### Task 2: Dismiss the Brightness panel on an outside tap

**Files:**
- Modify: `app/src/main/java/app/paperreader/display/BrightnessWarmthPanel.kt`
- Modify: `app/src/main/java/app/paperreader/reader/ReaderScreen.kt` (the `BrightnessWarmthPanel` call site, currently lines 206-211)

**Interfaces:**
- Consumes: nothing new.
- Produces: `BrightnessWarmthPanel`'s new signature —
  `fun BrightnessWarmthPanel(visible: Boolean, settings: DisplaySettings, onSettingsChange: (DisplaySettings) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier)`.

Exact same fix as Plan 6 Task 2 applied to `AaPanel`, applied here to `BrightnessWarmthPanel`: wrap the existing `Column` in a full-size `Box` with a transparent scrim `Box` beneath it that calls `onDismiss` on tap.

- [ ] **Step 1: Add `onDismiss` and the scrim wrapper.**

```kotlin
@Composable
fun BrightnessWarmthPanel(
    visible: Boolean,
    settings: DisplaySettings,
    onSettingsChange: (DisplaySettings) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val palette = LocalAppPalette.current
    val noRipple = RippleConfiguration(
        color = palette.text,
        rippleAlpha = RippleAlpha(draggedAlpha = 0f, focusedAlpha = 0f, hoveredAlpha = 0f, pressedAlpha = 0f),
    )

    CompositionLocalProvider(
        LocalIndication provides NoIndication,
        LocalRippleConfiguration provides noRipple,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onDismiss),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(palette.pageBackground)
                    .border(width = 1.dp, color = palette.text)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // ...unchanged BrightnessWarmthSlider/Row content...
            }
        }
    }
}
```

Only the wrapping changes — the existing `BrightnessWarmthSlider` calls and the "Schedule warmth" `Row` stay exactly as-is, re-indented one level. Add imports `androidx.compose.foundation.clickable`, `androidx.compose.foundation.layout.Box`, `androidx.compose.foundation.layout.fillMaxSize`.

- [ ] **Step 2: Update the call site in `ReaderScreen.kt`.**

Change (current lines 206-211):

```kotlin
BrightnessWarmthPanel(
    visible = brightnessPanelVisible,
    settings = currentDisplaySettings,
    onSettingsChange = { next -> scope.launch { displaySettings.update { next } } },
    onDismiss = { brightnessPanelVisible = false },
    modifier = Modifier.fillMaxSize(),
)
```

(`modifier` no longer carries `Alignment.BottomCenter` — that alignment now happens *inside* `BrightnessWarmthPanel`, same change Plan 6 Task 2 made for `AaPanel`.)

- [ ] **Step 3: Build.**

Run: `./gradlew :app:compileDebugKotlin`
Expected: PASS.

- [ ] **Step 4: Manual check.**

Open the reader, tap the brightness icon to open the panel, then tap anywhere above the panel (the page, or the top bar). Confirm the panel closes. Confirm dragging a slider or toggling "Schedule warmth" *inside* the panel still works and does not close it. Per Review Focus: with Brightness open, a single tap on the "Aa" icon only closes Brightness (does not open Aa); a second tap then opens Aa — this is the expected trade-off, same as Plan 6 established for Aa vs. Brightness.

- [ ] **Step 5: Commit.**

```bash
git add app/src/main/java/app/paperreader/display/BrightnessWarmthPanel.kt app/src/main/java/app/paperreader/reader/ReaderScreen.kt
git commit -m "dismiss the Brightness panel on an outside tap"
```

---

### Task 3: Centre the Notes & Highlights title

**Files:**
- Modify: `app/src/main/java/app/paperreader/reader/NotesHighlightsScreen.kt:72-104`

**Interfaces:**
- Consumes: nothing new — `NotesHighlightsScreen`'s signature is unchanged.
- Produces: nothing other tasks depend on.

The header is currently a `Row` with "‹ Back", a `weight(1f)`-boxed title, and "Export" — the title centres only within whatever space is left after "‹ Back" and "Export", not on the whole bar, so it visibly drifts toward "Export" since the two side labels aren't the same width. Same fix as Plan 6 Task 1 (`SettingsScreen`'s "Settings" title) and `ReaderMenu`'s own existing pattern: a `Box` with each control aligned independently.

- [ ] **Step 1: Replace the header `Row` with a `Box`.**

```kotlin
Box(
    modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
) {
    Text(
        text = "‹ Back",
        color = palette.text,
        modifier = Modifier
            .align(Alignment.CenterStart)
            .clickable(onClick = onBack),
    )
    Text(
        text = bookTitle,
        color = palette.text,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.align(Alignment.Center),
    )
    Text(
        text = "Export",
        color = palette.text,
        modifier = Modifier.align(Alignment.CenterEnd).clickable(onClick = {
            dismissedExportError = null
            onExport()
        }),
    )
}
```

This replaces the existing `Row` (with its `.padding(16.dp)` and `verticalAlignment = Alignment.CenterVertically`) entirely — the padding moves onto the new `Box`; `Box` doesn't have a vertical-alignment concept to carry over since each child aligns independently now. `Box` needs importing (`androidx.compose.foundation.layout.Box` is already imported in this file, used by the empty-state `Box`).

- [ ] **Step 2: Build.**

Run: `./gradlew :app:compileDebugKotlin`
Expected: PASS.

- [ ] **Step 3: Manual check.**

Open a book with at least one highlight, tap the Highlights icon. Confirm the book title sits centred on the header regardless of "‹ Back"/"Export"'s widths. Confirm "‹ Back" and "Export" still work.

- [ ] **Step 4: Commit.**

```bash
git add app/src/main/java/app/paperreader/reader/NotesHighlightsScreen.kt
git commit -m "center the Notes & Highlights title independently of Back and Export"
```

---

### Task 4: Keep the reader alive across Notes & Highlights (fixes the slow reload)

**Files:**
- Modify: `app/src/main/java/app/paperreader/reader/ReaderViewModel.kt`
- Modify: `app/src/main/java/app/paperreader/reader/ReaderScreen.kt`
- Modify: `app/src/main/java/app/paperreader/MainActivity.kt`
- Modify: `app/src/test/java/app/paperreader/reader/ReaderViewModelTest.kt`

**Interfaces:**
- Consumes: `NotesHighlightsScreen`'s existing signature (unchanged by Task 3) — `(bookTitle, highlights, onJump, onDelete, onExport, onBack, exportError)`.
- Produces: `ReaderViewModel.jumpRequests: SharedFlow<Locator>` and `ReaderViewModel.onJumpRequested(locator: Locator)`, consumed inside `EpubNavigatorHost`.

Today, tapping "Highlights" navigates to a separate `"highlights/{bookId}"` destination; `ReaderScreen` (and the `ReaderViewModel`/`Publication`/`EpubNavigatorFragment` it owns) leaves composition entirely and is destroyed. Coming back re-creates `ReaderViewModel` from scratch, which re-opens and re-parses the EPUB file via `ReadiumPublicationOpener.open` (asset retrieval + full publication parse) — a real, measurable reopen, not a rendering delay. Converting Notes & Highlights into a full-screen overlay hosted inside `ReaderScreen` (same convention as `AaPanel`/`BrightnessWarmthPanel`/`DictionaryCard`, all of which already live inside `ReaderScreen`'s own `Box` without tearing anything down) means the reader's state never leaves composition while Highlights is shown.

- [ ] **Step 1: Remove `jumpLocatorJson` from `ReaderViewModel`; add a live jump mechanism.**

In `ReaderViewModel.kt`:
- Remove the `jumpLocatorJson: String? = null` constructor parameter.
- In `load()`, remove the `jumpLocatorJson?.let { ... } ?:` branch — `initialLocator` is now just `repo.position(bookId)?.let { json -> runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull() }`.
- Add:

```kotlin
private val _jumpRequests = MutableSharedFlow<Locator>(extraBufferCapacity = 1)
val jumpRequests: SharedFlow<Locator> = _jumpRequests.asSharedFlow()

fun onJumpRequested(locator: Locator) {
    _jumpRequests.tryEmit(locator)
}
```

- [ ] **Step 2: Update `ReaderViewModelTest.kt`.**

Delete `load_withJumpLocatorJson_prefersItOverSavedPosition` and `load_withNullJumpLocatorJson_fallsBackToSavedPosition` (the `jumpLocatorJson` parameter they exercise no longer exists). Add:

```kotlin
@Test
fun onJumpRequested_emitsOnJumpRequests() = runTest {
    val book = insertEpubBook("book-for-jump")
    val publication = opener(File(book.filePath)).getOrThrow()
    val link = publication.readingOrder.first()
    val locator = requireNotNull(publication.locatorFromLink(link))
    val viewModel = ReaderViewModel(book.id, repo, opener, scope = backgroundScope, flashMode = MutableStateFlow(FlashMode.OFF))

    viewModel.jumpRequests.test {
        viewModel.onJumpRequested(locator)
        assertThat(awaitItem()).isEqualTo(locator)
        cancelAndIgnoreRemainingEvents()
    }
}
```

- [ ] **Step 3: Run the test file to verify it passes.**

Run: `./gradlew :app:testDebugUnitTest --tests '*ReaderViewModelTest*'`
Expected: PASS.

- [ ] **Step 4: Collect `jumpRequests` inside `EpubNavigatorHost` and call `Navigator.go`.**

In `ReaderScreen.kt`'s `EpubNavigatorHost`, add (alongside the existing `LaunchedEffect(fragment) { ... pageTurns.collect ... }`):

```kotlin
LaunchedEffect(fragment) {
    val navigator = fragment ?: return@LaunchedEffect
    viewModel.jumpRequests.collect { locator ->
        navigator.go(locator, animated = false)
    }
}
```

`Navigator.go(locator: Locator, animated: Boolean = false): Boolean` is the same Readium API `goForward`/`goBackward` already use for instant (non-animated) navigation elsewhere in this file.

- [ ] **Step 5: Move Notes & Highlights into `ReaderScreen` as a full-screen overlay.**

In `ReaderScreen.kt`:
- Remove the `onHighlightsClick: () -> Unit` and `jumpLocatorJson: String? = null` parameters from `ReaderScreen`'s own signature.
- Add imports: `android.content.Intent`, `androidx.activity.compose.BackHandler`, `app.paperreader.reader.NotesHighlightsScreen`, `app.paperreader.reader.buildExportMarkdown`, `app.paperreader.reader.exportIntentOrNull`, `org.json.JSONObject`, `org.readium.r2.shared.publication.Locator`.
- Add state alongside the existing `aaPanelVisible`/`brightnessPanelVisible`/`dictionaryQuery`:

```kotlin
var highlightsVisible by remember { mutableStateOf(false) }
var exportError by remember { mutableStateOf<String?>(null) }
val context = LocalContext.current
val highlightsList by remember(bookId) { highlights.observeForBook(bookId) }.collectAsState(initial = emptyList())
```

- Change `ReaderMenu`'s `onHighlightsClick` argument from the old `onHighlightsClick` passthrough to:

```kotlin
onHighlightsClick = {
    highlightsVisible = true
    aaPanelVisible = false
    brightnessPanelVisible = false
    dictionaryQuery = null
},
```

(Same "only one bottom/overlay slot open at a time" convention the other three callbacks already follow.)

- After the `dictionaryQuery?.let { ... }` block (still inside the outer `Box`), add:

```kotlin
if (highlightsVisible) {
    NotesHighlightsScreen(
        bookTitle = (state as? ReaderState.Ready)?.title.orEmpty(),
        highlights = highlightsList,
        onJump = { highlight ->
            val locator = runCatching { Locator.fromJSON(JSONObject(highlight.locatorJson)) }.getOrNull()
            if (locator != null) {
                viewModel.onJumpRequested(locator)
            }
            highlightsVisible = false
        },
        onDelete = { highlight -> scope.launch { highlights.remove(highlight.id) } },
        onExport = {
            val markdown = buildExportMarkdown((state as? ReaderState.Ready)?.title.orEmpty(), highlightsList)
            val intent = exportIntentOrNull(context, (state as? ReaderState.Ready)?.title.orEmpty(), markdown)
            if (intent != null) {
                exportError = null
                context.startActivity(Intent.createChooser(intent, "Export highlights"))
            } else {
                exportError = "Couldn't export highlights"
            }
        },
        onBack = { highlightsVisible = false },
        exportError = exportError,
    )
}

BackHandler(enabled = highlightsVisible) { highlightsVisible = false }
```

Per Review Focus, a `null` `locator` from `onJump` is a deliberate no-op (the overlay still closes, but no jump is requested) — it must not crash.

- [ ] **Step 6: Simplify `MainActivity.kt`'s navigation graph.**

- Remove the `"highlights/{bookId}"` `composable(...)` block entirely, and its now-unused imports (`NotesHighlightsScreen`, `buildExportMarkdown`, `exportIntentOrNull`, `Intent`). `android.net.Uri.decode`/`android.net.Uri.encode` are called fully-qualified in this file (no separate `import android.net.Uri` line exists to clean up) — both call sites disappear along with the removed route and its `onJump`/`locatorJson` handling.
- Change the reader route from `"reader/{bookId}?locator={locatorJson}"` (with its `locatorJson` nav argument) back to plain `"reader/{bookId}"` with just the `bookId` argument.
- Update the `ReaderScreen(...)` call site to drop `jumpLocatorJson` and `onHighlightsClick`:

```kotlin
ReaderScreen(
    bookId = bookId,
    repo = container.books,
    opener = container.publicationOpener::open,
    settings = container.settings,
    displaySettings = container.display,
    highlights = container.highlights,
    dictionary = container.dictionary,
    onBack = { navController.popBackStack() },
)
```

- [ ] **Step 7: Build and run the full suite.**

Run: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`
Expected: PASS, no regressions. (`NotesHighlightsScreenTest` only tests the pure `highlightLocationLabel` function, so it is unaffected by this task's call-site move.)

- [ ] **Step 8: Manual check.**

Open a book, add a highlight, tap the Highlights icon. Confirm the list shows it, jumping to it lands on the right page, deleting it works, and Export still produces a share sheet. Tap "‹ Back" — confirm it returns to the reader **instantly**, not through a visible re-load. Re-open Highlights and press the **system/gesture back button** (not the on-screen "‹ Back") — confirm it also returns to the reader, not out to Library (per Review Focus's `BackHandler` check). Finally, confirm pressing back from the *reader itself* (no overlay open) still exits to Library as before.

- [ ] **Step 9: Commit.**

```bash
git add app/src/main/java/app/paperreader/reader/ReaderViewModel.kt app/src/main/java/app/paperreader/reader/ReaderScreen.kt app/src/main/java/app/paperreader/MainActivity.kt app/src/test/java/app/paperreader/reader/ReaderViewModelTest.kt
git commit -m "host Notes & Highlights as an in-reader overlay instead of a nav destination, so returning from it no longer re-opens the EPUB"
```

---

### Task 5: Increase the Wide margin's vertical padding to 64dp

**Files:**
- Modify: `app/src/main/java/app/paperreader/reader/ReaderScreen.kt:321-325` (post-Task-4 line numbers may shift slightly; the function is `Margins.verticalPadding()`)
- Test: Modify `app/src/test/java/app/paperreader/reader/MarginsVerticalPaddingTest.kt`

**Interfaces:**
- Consumes: `Margins.verticalPadding(): Dp`, produced in Plan 6 Task 3.
- Produces: nothing other tasks depend on.

- [ ] **Step 1: Update the failing assertion.**

In `MarginsVerticalPaddingTest.kt`, change:

```kotlin
@Test
fun wide_has64dpVerticalPadding() {
    assertThat(Margins.WIDE.verticalPadding()).isEqualTo(64.dp)
}
```

(Rename from `wide_has32dpVerticalPadding`.)

- [ ] **Step 2: Run test to verify it fails.**

Run: `./gradlew :app:testDebugUnitTest --tests '*MarginsVerticalPaddingTest*'`
Expected: FAIL — actual value is still `32.dp`.

- [ ] **Step 3: Update `Margins.verticalPadding()`.**

```kotlin
internal fun Margins.verticalPadding(): Dp = when (this) {
    Margins.NARROW -> 0.dp
    Margins.NORMAL -> 0.dp
    Margins.WIDE -> 64.dp
}
```

- [ ] **Step 4: Run test to verify it passes.**

Run: `./gradlew :app:testDebugUnitTest --tests '*MarginsVerticalPaddingTest*'`
Expected: PASS.

- [ ] **Step 5: Manual check.**

Open a book, open Aa, set Margins to Wide. Confirm the top/bottom blank space is visibly larger than Plan 6's 32dp was (roughly double). Switch to Normal/Narrow and confirm they're unaffected.

- [ ] **Step 6: Commit.**

```bash
git add app/src/main/java/app/paperreader/reader/ReaderScreen.kt app/src/test/java/app/paperreader/reader/MarginsVerticalPaddingTest.kt
git commit -m "increase Wide margins' vertical padding from 32dp to 64dp"
```

---

### Task 6: Add a status-bar show/hide toggle for the Library screen

**Files:**
- Modify: `app/src/main/java/app/paperreader/display/DisplaySettings.kt`
- Modify: `app/src/main/java/app/paperreader/library/LibraryScreen.kt`
- Modify: `app/src/main/java/app/paperreader/settings/SettingsScreen.kt`
- Modify: `app/src/test/java/app/paperreader/display/DisplaySettingsTest.kt`

**Interfaces:**
- Consumes: nothing new.
- Produces: `DisplaySettings.showStatusBar: Boolean` (default `true`), consumed by a new `StatusBarVisibility(visible: Boolean)` effect in `LibraryScreen.kt`.

The reader has a persisted "Status bar" toggle (Plan 6 Task 5, `ReaderSettings.showStatusBar`, default `false` — hidden, since the reader has always been immersive). Library has never hidden its status bar and has no such toggle; add an equivalent one, defaulting to `true` (visible) so existing installs see no change until the user opts in. This setting lives in the global `DisplaySettingsStore`/`SettingsScreen` (not `ReaderSettings`/`AaPanel`), since Library has no Aa-panel equivalent and `SettingsScreen` is already the place for display-wide toggles (Colour covers, Dark mode).

- [ ] **Step 1: Write the failing test.**

In `DisplaySettingsTest.kt`, add `showStatusBar = true` to `store_roundTripsSettings`'s `updated` instance:

```kotlin
val updated = DisplaySettings(
    colourCovers = true,
    darkMode = true,
    brightnessStep = 5,
    warmthStep = 12,
    warmthSchedule = true,
    flashMode = FlashMode.EVERY_SIX_PAGES,
    showStatusBar = false,
)
```

Also extend `defaults_areColourCoversOffDarkModeOffBrightnessMaxWarmthNoneFlashOff` with `assertThat(defaults.showStatusBar).isTrue()`.

- [ ] **Step 2: Run tests to verify they fail.**

Run: `./gradlew :app:testDebugUnitTest --tests '*DisplaySettingsTest*'`
Expected: FAIL — `defaults.showStatusBar` doesn't exist yet (compile error), which also blocks the round-trip test from running.

- [ ] **Step 3: Add the field to `DisplaySettings` and wire its persistence.**

In `DisplaySettings.kt`:

```kotlin
data class DisplaySettings(
    val colourCovers: Boolean = false,
    val darkMode: Boolean = false,
    val brightnessStep: Int = 24,
    val warmthStep: Int = 0,
    val warmthSchedule: Boolean = false,
    val flashMode: FlashMode = FlashMode.OFF,
    val showStatusBar: Boolean = true,
)
```

In `DisplaySettingsStore`: add `prefs[SHOW_STATUS_BAR_KEY] = next.showStatusBar` to `update`'s `dataStore.edit` block, `showStatusBar = this[SHOW_STATUS_BAR_KEY] ?: defaults.showStatusBar,` to `Preferences.toDisplaySettings()`, and `val SHOW_STATUS_BAR_KEY = booleanPreferencesKey("display_show_status_bar")` to the `private companion object`.

- [ ] **Step 4: Run tests to verify they pass.**

Run: `./gradlew :app:testDebugUnitTest --tests '*DisplaySettingsTest*'`
Expected: PASS.

- [ ] **Step 5: Add the `StatusBarVisibility` effect to `LibraryScreen.kt`.**

Add imports: `android.app.Activity`, `androidx.compose.runtime.DisposableEffect`, `androidx.compose.ui.platform.LocalView`, `androidx.core.view.WindowInsetsCompat`, `androidx.core.view.WindowInsetsControllerCompat`. Add, near the top of `LibraryScreen.kt` (module-level, alongside `LibraryTopBar`):

```kotlin
/**
 * Shows or hides just the status bar while the Library screen is composed; restores it on exit.
 * Unlike the reader's ImmersiveMode, this never touches the navigation bar — Library has never
 * hidden it, and this setting is scoped to "time and battery" only, per the user's request.
 */
@Composable
private fun StatusBarVisibility(visible: Boolean) {
    val view = LocalView.current
    DisposableEffect(visible) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller?.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.statusBars()) }
    }
}
```

Call it from inside the `LibraryScreen` composable body, right after the existing `val currentDisplaySettings by displaySettings.settings.collectAsState(initial = DisplaySettings())` line: `StatusBarVisibility(visible = currentDisplaySettings.showStatusBar)`.

- [ ] **Step 6: Add the "Status bar" switch row to `SettingsScreen.kt`.**

After the existing "Dark mode switch" `Row` (and before "Flash on page turn"):

```kotlin
// Status bar switch
Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(text = "Status bar", color = palette.text)
    Switch(
        checked = displaySettings.showStatusBar,
        onCheckedChange = { checked ->
            scope.launch { settings.update { it.copy(showStatusBar = checked) } }
        },
        colors = settingsSwitchColors(palette),
    )
}
```

- [ ] **Step 7: Build and run the full suite.**

Run: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`
Expected: PASS, no regressions.

- [ ] **Step 8: Manual check.**

Open Library — confirm the status bar (time/battery) shows, same as before this plan. Go to Library's ⋮ → Settings, switch "Status bar" off — confirm it hides immediately without leaving Library. Navigate into a book and back to Library — confirm Library's choice (hidden) persisted and re-applies, and that it's independent of the reader's own "Status bar" setting (set the reader's to a different value and confirm neither screen's choice leaks into the other).

- [ ] **Step 9: Commit.**

```bash
git add app/src/main/java/app/paperreader/display/DisplaySettings.kt app/src/main/java/app/paperreader/library/LibraryScreen.kt app/src/main/java/app/paperreader/settings/SettingsScreen.kt app/src/test/java/app/paperreader/display/DisplaySettingsTest.kt
git commit -m "add a status bar show/hide toggle for the Library screen"
```

---

### Task 7: Full-suite and cross-feature manual verification

**Files:** none (verification only).

**Interfaces:** none.

- [ ] **Step 1: Run the full test suite, lint, and both build variants.**

Run: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`
Expected: PASS — all unit tests green (including the new/changed ones from Tasks 4, 5, 6), no lint errors, both APKs build.

- [ ] **Step 2: Install the debug build and re-walk all six fixes in one session.**

If an emulator/device is available (check with `adb devices`), install with `./gradlew :app:installDebug` and manually re-verify, in order: (1) reader top-bar icons match Library's; (2) Brightness panel dismisses on outside tap, its own controls still work; (3) Highlights title is centred; (4) Highlights opens and closes (both via "‹ Back" and system back) with no visible re-load, jump/delete/export all still work; (5) Wide margins are visibly larger than Plan 6's; (6) Library's Status bar toggle works and is independent of the reader's. If no device/emulator is reachable, state that explicitly rather than claiming visual confirmation.

- [ ] **Step 3: Report results.**

No commit for this task — it is a gate, not a code change. If Step 2 surfaces a regression in any of the six fixes, open a new task (not a silent fix folded into an earlier commit) to address it.
