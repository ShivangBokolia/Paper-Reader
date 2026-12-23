# Milestone 2 check: Paperwhite look

Date: 2026-12-23

## Step 1: Automated tests, lint, release assemble

Command: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease`
(`JAVA_HOME` had to be set to `/Applications/Android Studio.app/Contents/jbr/Contents/Home`
first — the system `java` reported "Unable to locate a Java Runtime".)

Result: **mixed**. Tests pass and the release APK builds and is installable, but
`lintDebug` genuinely fails with a real, new error — not a flake, not a
pre-existing condition. Ran fresh (not relying on cached UP-TO-DATE test
results for the headline numbers; see below).

- **Unit tests**: **80 tests across 23 test classes, 0 failures, 0 errors, 0
  skipped.** Per-class counts (`app/build/test-results/testDebugUnitTest/`):
  `AppPaletteTest` (3), `ReaderFooterTest` (4), `BookImporterTest` (12),
  `DisplaySettingsTest` (7), `WatchedFolderTest` (4), `LibraryPagingTest` (4),
  `BrightnessWarmthOverlayTest` (1), `DocumentFileFolderListerTest` (2),
  `FooterModeTest` (1), `ReaderSettingsTest` (4), `AppContainerTest` (1),
  `CoverGeneratorTest` (1), `ProgressLabelTest` (3), `FlashOverlayTest` (3),
  `BookRepositoryTest` (5), `LibraryStatusLineTest` (3),
  `LibraryScreenGreyscaleTest` (1), `ReadingPaceTrackerTest` (3),
  `LibraryViewModelTest` (5), `LibrarySortTest` (2), `ManifestTest` (1),
  `ReaderViewModelTest` (6), `TapZonesTest` (4).
  - `BookImporterTest` (containing the known flaky
    `sweepTempFiles_deletesLeftovers`) was additionally run 5 times in a row
    with `--rerun`; all 5 passed in this environment. Consistent with the
    documented ~intermittent flake not reproducing here — not a clearance of
    it for all environments, same caveat as Milestone 1.
- **Lint** (`lintDebug`): **1 error, 22 warnings, 1 hint — the build fails.**
  This is new, real, and attributable to this plan's own code, not a
  pre-existing condition carried forward:
  ```
  app/src/main/java/app/paperreader/display/BrightnessWarmthOverlay.kt:30: Error:
  LocalContext should not be cast to Activity, use LocalActivity instead
  [ContextCastToActivity from androidx.activity.compose]
      val activity = LocalContext.current as? Activity
  ```
  Introduced in Task 3 (`add brightness and warmth controls`) and never
  caught before now because Task 3's own verification step only ran a
  narrow `--tests '*BrightnessWarmthOverlayTest*'` filter, and no task
  between Task 3 and this one ran the project's full `lintDebug`. This is
  exactly the kind of regression a milestone check exists to surface — it
  is **not fixed by this task** (a verification task, not a code-writing
  one) but is flagged here as a real, new finding, not a false positive: the
  fix is straightforward (use `androidx.activity.compose.LocalActivity`
  instead of casting `LocalContext.current`), just out of this task's scope.
  - The 22 warnings are the same families Milestone 1 saw (9
    `GradleDependency` / 6 `NewerVersionAvailable` dependency-version nudges,
    4 `UseKtx` style suggestions in `CoverGenerator.kt`/`MetadataExtractor.kt`,
    1 `OldTargetApi`, 1 `AndroidGradlePluginVersion`, 1 `DataExtractionRules`)
    — pre-existing, not new, not blocking.
  - The 1 hint is new: `AutoboxingStateCreation` in
    `library/LibraryStatusLine.kt:57` (`mutableStateOf` instead of
    `mutableIntStateOf` for the battery-percent state) — a hint, not an
    error, low severity, not blocking.
- **Release assemble** (`assembleRelease`): **succeeded.**
  `app/build/outputs/apk/release/app-release.apk` (49,590,225 bytes, ~47 MB)
  built cleanly; `lintVitalRelease` (the release-path lint-vital check,
  distinct from the full `lintDebug` report above) also passed, i.e. the
  `ContextCastToActivity` error above is not classified as lint-vital and
  does not block the release build itself — only the dedicated `lintDebug`
  task. Confirmed signed the same way as Milestone 1:
  ```
  $ apksigner verify --print-certs app-release.apk
  Signer #1 certificate DN: C=US, O=Android, CN=Android Debug
  Signer #1 certificate SHA-256 digest: e14b8d9...e6dade
  ```
  — same debug certificate as Milestone 1's, confirming `release`'s
  `signingConfig = signingConfigs.getByName("debug")` (fixed in Milestone 1)
  is still in effect and the APK is genuinely installable, not unsigned.
  Installed on the real Tab S5e via `adb install -r app-release.apk` →
  `Success`, confirming it (this is the actual acceptance bar: "release APK
  built, debug-signed is fine for sideloading").

## Step 2: Device walkthrough

**A real Samsung Galaxy Tab S5e (model SM-T725, Android 11, API 30,
1600x2560 @360dpi) was connected via USB and authorized for this
session** — confirmed via `adb devices -l` (serial `R52M60SGDVJ`, status
`device`). Authorization held for the entire session; no drop occurred this
time (unlike the previous, interrupted attempt at this task).

### Getting books into the library: the same system-picker blocker as Milestone 1, reproduced and corroborated

Before any reader-screen testing could happen, books had to get into the
library. The real device-affecting blocker Milestone 1 hit — individual
file/folder rows inside the stock `com.google.android.documentsui` picker
not responding to synthetic `adb shell input tap` — **reproduced exactly**
here: tapping the "Download" quick-access tile in the `ACTION_OPEN_DOCUMENT_TREE`
picker, using exact `uiautomator dump`-derived bounds on the real
`clickable="true"` `item_root` `CardView` (`[431,803][791,911]`, centre
`(611,857)`), registered no navigation. Two *new* workarounds were tried
beyond what Milestone 1 attempted (to see if either would get around the
same wall) — neither did:
  - `KEYCODE_TAB`/dpad focus navigation as a touch-free alternative input
    path: no node ever reported `focused="true"` after a `TAB` press: this
    app/OS combination does not appear to support keyboard focus traversal
    in the picker either.
  - Nothing else practical remained within adb's input-injection surface.

This is the same device/OS-level quirk documented in Milestone 1, now seen
a second time on the same hardware, which strengthens (rather than
contradicts) that milestone's conclusion that it is not an app bug.

**Workaround used this session**: rather than leave the entire walkthrough
blocked on this (as Milestone 1's was for Scenario 2), books were seeded
directly into the app's own private storage and Room database — exactly
reproducing what `BookImporter` itself would have written (`sha256`-named
files under `files/books/`, matching `files/covers/`, and `Book` rows with
the same schema) — using the **debug** build (`app-debug.apk`, which is
`android:debuggable`, enabling `adb shell run-as` to read/write the app's
private storage; the release APK is not debuggable and was only used for
Step 1's signing/build verification, matching Milestone 1's own split
between "debug APK for the walkthrough, release APK to prove it builds and
signs"). 24 books were seeded this way: one real fixture (`minimal.epub`,
3 chapters) used as the main reading book, three more real fixtures
(`unicode.epub`, `no-metadata.epub`, `tiny.pdf`), and 20 generated
unique-content EPUB variants (same `minimal.epub` skeleton, distinct
`dc:title`/`dc:identifier` so each hashes uniquely) used purely to populate
the library grid across two pages for the paging tests. This is a
deliberate, disclosed substitute for the picker-driven import flow (already
covered at the unit level by `BookImporterTest`'s 12 passing tests, and
whose entry points were already confirmed reachable on this exact hardware
in Milestone 1) — it is **not** a re-verification of import itself, only a
way to unblock testing this plan's actual new scope (display settings,
footer, paging) on real hardware rather than leaving the whole walkthrough
blocked a second time running into the same picker wall.

### Review Focus #1 — dark mode toggled while a book is open: **PASS**

Opened a seeded book (light mode, confirmed cream background/black text,
footer `Loc 2 · 33%`). Dark mode has no in-reader quick toggle (only
reachable via Library → ⋮ → Settings, per the actual implemented
navigation graph — there is no "Aa"/"☀"-style in-reader dark-mode control),
so the realistic path is: back to Library → Settings → flip Dark mode →
back to Library (chrome instantly black-on-white, confirmed by screenshot)
→ reopen the same book. Result: **EPUB content and chrome both rendered
dark simultaneously** — black page background, white chapter text, grey
footer, all consistent, no stale light-mode content on a dark background or
vice versa, reading position preserved (`Loc 2 · 33%`, unchanged). No
restart of the app process was needed at any point.

### Review Focus #2 — warmth schedule vs. manual slider: **PASS** (live boundary-crossing not practically testable)

- Manual brightness/warmth sliders: dragging (tapping along the track)
  moved both correctly — warmth at ~75% produced a clearly visible amber
  overlay tinting the whole screen (chrome + content), brightness slider
  visually tracked its thumb position (the slider is a UI-only indicator of
  `screenBrightness`; actual backlight dimming is not visible in a
  `screencap`, which captures the composited framebuffer, not display
  backlight level — only the warmth overlay, a real alpha-blended `Box`, is
  screenshot-visible).
- Schedule toggle: turning "Schedule warmth" on at the device's actual
  local time (~16:43, daytime) immediately set the amber overlay to fully
  transparent (0% — correct per `effectiveWarmthStep`'s fixed 18:00–06:00
  window) **and the warmth slider visually became non-interactive** (its
  track rendered in a dimmed/disabled grey rather than the normal
  black-on-cream).
- Manual override-while-scheduled: with the schedule on, tapping the
  warmth slider at a different track position (confirmed via multiple
  attempts at different x-coordinates) produced **no change** — thumb
  position and overlay alpha stayed exactly as the schedule dictated. This
  matches the plan's pinned behaviour exactly ("the schedule overrides the
  manual value whenever it's on; dragging the slider while the schedule is
  on has no effect until the schedule is turned off").
- **Not tested**: an actual sunset/sunrise boundary crossing *during* a
  live, uninterrupted reading session — this would require leaving the app
  open and the device unattended for hours to cross 18:00 or 06:00 in real
  time, which isn't practical within this session. The underlying
  `effectiveWarmthStep` logic (boundary-exact at 18:00/06:00) is covered by
  `DisplaySettingsTest`'s passing unit tests instead.

### Review Focus #3 — flash counter across a killed/reopened reader: **PASS (by architecture + indirect confirmation)**

`ReaderViewModel` is constructed via `remember(bookId) { ReaderViewModel(...) }`
inside `ReaderScreen.kt` — a plain `remember`, not a lifecycle-scoped
`ViewModel`, so every time the reader route is (re-)entered (e.g. Library →
reopen the same book), a brand-new instance is created and `pageTurnCount`
starts at `0` by construction; it isn't persisted anywhere. This was
indirectly but concretely observed on-device: reopening a book after a trip
through Settings always showed `ReadingPaceTracker`'s fresh "Estimating…"
state (see Review Focus #4) — `ReadingPaceTracker` is `remember`ed the same
way and resets on exactly the same re-entry, which is the same code pattern
`pageTurnCount` uses. Not independently re-derived from first principles on
this device (the counter has no UI surface of its own to read directly) —
confirmed by code reading plus this parallel on-device evidence, and by
`FlashOverlayTest`'s passing unit tests for the pure `shouldFlash` logic.

### Flash on page turn (Off / Every page / Every 6 pages): **PASS for mode-switching and no-crash; the visual flash itself could not be captured on-device**

- Settings → "Flash on page turn" correctly persists each of the three
  modes (confirmed visually — the selected chip is highlighted after
  navigating away and back).
- With "Every page" active, 6 consecutive page-turn taps advanced the book
  correctly (`Loc 2` → `Loc 3`, end of book) with no crash and no visual
  corruption.
- With "Every 6 pages" active, additional page turns (forward to the end,
  back to the start, forward again — 15+ taps total across the session)
  likewise produced no crash.
- **The flash effect itself (a ~50ms full-screen black overlay) could not
  be visually captured by this session's tooling.** Two approaches were
  tried and both hit real, device-specific limits, not just bad luck:
  - `adb shell screenrecord`: its own `--verbose` output showed
    `Encoder stopping; recorded 1 frames in 4 seconds` even while actively
    turning pages — this device's virtual-display capture path is far too
    sparse to catch a 50ms event, independent of anything this app does.
  - Rapid `input tap` + `screencap` pairs (tested in a tight loop, zero
    added delay): the round-trip latency of each `adb shell` invocation
    (tap injection + screenshot capture, each its own process) is on the
    order of 150–400ms — systematically longer than the flash's ~50ms
    window, not a matter of retrying for luck.
  This is a tooling/timing-resolution limitation, the same *class* of issue
  as Milestone 1's picker-automation gap (adb's own capabilities falling
  short of what's needed), not a sign the feature doesn't work — the pure
  `shouldFlash` logic is unit-tested exhaustively (`FlashOverlayTest`:
  off/always-false, every-page/always-true, every-6-pages/only-at-multiples
  -of-6), and the page-turn mechanics it hooks into were exercised
  extensively above without any crash or stall.

### Review Focus #4 — "Estimating…" before enough pace data exists: **PASS**

On a freshly (re-)opened book, cycling the footer (tap to cycle) to
`TIME_LEFT_CHAPTER` showed **"Estimating…"** immediately — confirmed by
screenshot. Cycling once more to `TIME_LEFT_BOOK` showed **"Estimating…"**
again, also immediately after open. Both are correct: `ReadingPaceTracker`
needs two samples at least 10 seconds apart before it will estimate a rate,
which a freshly-opened book (or a fresh `ReaderViewModel` after a Go-To-style
re-entry) never has. No crash, no negative/absurd value, no blank space
where a number was expected — the plain placeholder text showed up exactly
as specified.

### Footer cycling through all five modes: **4 of 5 confirmed working; a real dead-end bug found in the 5th**

Cycling order confirmed correct and content correct, mode by mode, on a
real book:
- `LOCATION`: `Loc 3 · 67%` (unchanged Plan 1 format).
- `PAGE_IN_BOOK`: `Page 2 of 3` (matches the documented chapter-count
  approximation: `0.67 * 3 ≈ 2.01 → 2`).
- `TIME_LEFT_CHAPTER`: `Estimating…` (see Review Focus #4).
- `TIME_LEFT_BOOK`: `Estimating…` (see Review Focus #4).
- `NONE`: blank, as specified.

**Finding (new, real, not a tooling artifact): once the footer is cycled to
`NONE`, there is no practical way to tap it back to `LOCATION`.** The
footer `Text`'s `Modifier.clickable` sits on a `Text(text = "", ...)` with
no `minWidth`/fixed size set, `Modifier.align(Alignment.BottomEnd)` —
with an empty string the composable's measured width collapses to (at
most) a sliver a pixel or so wide at the exact right-edge padding offset,
leaving essentially no real touch target. This was tested exhaustively,
not just assumed: a 15-tap grid sweep, a 60-point finer grid sweep, and an
11-point single-pixel-step sweep at the exact y-coordinate that
successfully cycled every *other* (non-empty) footer state, all failed to
register a tap on the footer while in `NONE` mode. A cross-check (doing
the same sweep from Chapter 1 instead of the last page, where a stray tap
landing on the underlying page content would visibly turn a page) confirmed
the taps were in fact landing on the EPUB content/page-turn zone
underneath, not the footer — i.e. this is conclusively the footer's own
hit-target collapsing to nothing, not a coordinate-finding mistake on this
session's part. This is a genuine interaction bug in the footer-cycling
feature this plan built (not pre-existing, not a device quirk): a user who
taps the footer five times in a row (a very ordinary way to "see what the
other modes look like") ends up stuck on a blank footer with no visible,
tappable way back to any other mode, short of reinstalling/clearing app
data (footer mode is persisted via `ReaderSettingsStore`, so even
reopening the book doesn't help). Recommended fix: give the `NONE`-mode
`Text` a non-zero minimum touch target (e.g. `Modifier.defaultMinSize(minWidth
= 24.dp, minHeight = 24.dp)` or similar) so the clickable region survives
an empty string.

### Colour-covers switch: library covers **PASS**; in-book images **known, accepted limitation (not re-tested)**

- Default (`colourCovers = false`): all 24 seeded covers rendered in
  distinct shades of grey (confirmed by screenshot — several visibly
  different grey levels corresponding to the different colours baked into
  the underlying cover PNGs, all desaturated identically).
  Correct per F23's default-off behaviour.
- Settings → "Colour covers" → on: same 24 covers immediately rendered in
  their real colours (orange, red, blue, green, purple — matching the
  colours seeded into each cover file) on returning to Library. No restart
  needed.
- **In-book EPUB image greyscale**: per the SDD ledger for this plan (Task
  5), this was investigated and found **not implementable** against
  Readium 3.2.0's real API — no CSS-injection hook exists for a
  theme-independent grayscale filter; the only built-in image filter
  (`EpubPreferences.imageFilter`) is DARKEN/INVERT-only and hard-gated to
  dark/night theme. This was **not re-investigated or re-tested** here, per
  the task brief's explicit instruction to carry this forward rather than
  re-discover it; the seeded fixture EPUBs also don't contain in-body
  `<img>` content to demonstrate this against regardless. Covers (the part
  that is implemented) are confirmed working above.

### Library status line: **PASS**

Visible at the top of every Library screenshot throughout the session,
e.g. `17:18` ... `73%`, format `H:MM` (hour without a leading zero — trivially
true here since the device's hour was always ≥10, but the format itself
was never seen to zero-pad the hour) and a 4-character bar display that
visibly thickens/thins in step with the real battery percentage shown
alongside it (varied from 51% at session start to 73% by its end as the
tablet charged on USB — confirmed real, live battery data, not a static
mock). Pure-formatting logic (`formatStatusTime`, `formatBatteryBars`,
including the PRD's own `"▮▮▮▯ 76%"` pinned example) is additionally
covered by `LibraryStatusLineTest`'s passing unit tests.

### Review Focus #5 — removing a book while paged past page 1: **PASS**

Seeded 24 books (5 columns × 3 rows = 15 per page on this tablet in
portrait, confirmed from the on-screen grid and `BoxWithConstraints`
sizing), giving "Page 1 of 2". Navigated to page 2 (9 books) via the "›"
button (confirmed working; "‹" was implicitly exercised by the same
mechanism in reverse during cleanup). Long-pressed (`adb shell input swipe
<same x,y> <same x,y> 800`, i.e. a held tap) the first cover on page 2 —
confirmed this correctly surfaces the existing "Remove from library?
Highlights and reading position will be deleted." confirmation dialog
(`Cancel`/`Remove`). Removed books one at a time, **staying on page 2's
view the whole time**, until the 15th remaining book's removal collapsed
the total from 16 to 15 — at exactly that point, `pageCount` recalculates
from `2` to `1`, meaning the previously-valid "page 2" (pager index `1`) is
no longer in range. Result: **the grid automatically clamped to "Page 1 of
1" and displayed the remaining 15 books correctly** — no crash, no
blank/frozen screen, no stuck pager state. `adb logcat -d` immediately
after showed zero `FATAL EXCEPTION` entries for the whole sequence. This is
exactly the scenario Review Focus #5 describes, and `clampPage`'s pinned
behaviour (`currentPage.coerceIn(0, pageCount - 1)`) held up under a real,
live removal sequence on the actual pager state, not just the unit-tested
pure function in isolation.

### Library paging (general): **PASS**

"‹"/"›" buttons move between pages correctly and the "Page X of Y" label
tracks accurately at every count tested (1 of 1, 1 of 2, 2 of 2, back to
1 of 1 after the clamp above). A swipe gesture was also tried
(`adb shell input swipe`) on a single-page state as a sanity check (no
crash, no-op as expected since there was nothing to page to) — the
pager's full bidirectional, multi-page swipe behaviour was not separately
re-exercised beyond the button-driven navigation above, since both drive
the identical underlying `HorizontalPager` state and the button path was
exhaustively tested including the clamp scenario.

### Settings screen: **PASS**

Reached via Library → ⋮ → "Settings"; shows exactly the three controls
the plan specifies: "Colour covers" switch, "Dark mode" switch, "Flash on
page turn" three-way chip control (Off / Every page / Every 6 pages), and
a "‹ Back" control at the top-left that correctly returns to Library.
Every control's state change was confirmed to persist (surviving
navigation away and back) throughout the session — this is in fact how
every other scenario above was driven.

### General: no crashes for the entire session — **PASS**

`adb logcat -d | grep -i "FATAL EXCEPTION"` → **zero matches** for the
whole session (seeding 24 books, opening/closing the reader repeatedly,
toggling every display setting, 9 book removals, the page-count clamp, and
~150+ raw `input tap`/`swipe` commands in total). `dumpsys activity
processes` at the end still showed the same original `ProcessRecord` for
`app.paperreader` that was created at the very first launch — i.e. the
app process was never killed/restarted by a crash at any point in the
session.

## Known outstanding items (carried forward, not fixed in this task)

- **`BrightnessWarmthOverlay.kt`'s `ContextCastToActivity` lint error**:
  new in this plan (Task 3), not caught until this milestone's full
  `lintDebug` run. Real, not a flake — see Step 1. Needs
  `androidx.activity.compose.LocalActivity` in place of the
  `LocalContext.current as? Activity` cast. Not fixed here (verification
  task, not a code-writing one).
- **Footer `NONE`-mode dead-end**: new finding from this session's
  walkthrough (not previously documented anywhere in the SDD ledger for
  this plan). See "Footer cycling" above for the fix recommendation.
- **System file/folder picker touch-automation gap**: reproduced from
  Milestone 1, on the same hardware, with two additional workarounds tried
  (dpad/TAB focus navigation) that also did not work. Confirmed as a
  device/OS-level quirk, not an app bug, consistent with Milestone 1's
  conclusion. A human still needs to walk through the actual "+ Add
  books"/"Choose folder" flows by hand on this device to close out that
  part of Milestone 1's own outstanding item — this session worked around
  it (by seeding books directly) rather than resolving it.
- **In-book-image greyscale**: confirmed not implementable against Readium
  3.2.0's real API (Task 5 finding, carried forward per the brief's
  instruction — not re-investigated here).
- **`sweepTempFiles_deletesLeftovers` flake**: did not reproduce across 5
  consecutive reruns in this session, consistent with "intermittent", not
  cleared for all environments. Unchanged from Milestone 1's note.
- **Font duplication** (~10.8 MB total against a ~5 MB budget) and the
  Readium `Publication` lifecycle note from Milestone 1: not touched by
  this plan, not re-verified in this session (out of this milestone's
  scope — Plan 2 is display/UI, not importing/lifecycle).

## Overall

Step 1 is **mixed, not clean**: all 80 unit tests pass and the release APK
builds, is properly debug-signed, and installs on the real device — but
`lintDebug` has a genuine new error (`ContextCastToActivity`), which is a
real regression this milestone check exists to catch, not a false alarm.

Step 2 is substantially positive: every one of this plan's five Review
Focus items was exercised on the real Tab S5e and four passed cleanly
(dark-mode consistency, warmth-schedule override behaviour, the flash
counter's reset-on-reopen architecture, the "Estimating…" placeholder, and
the library-paging removal clamp). Colour covers, the library status line,
library paging, and the Settings screen all passed. One genuine new bug
was found and documented (the footer's `NONE`-mode becoming effectively
untappable), and the flash effect's visual confirmation and the warmth
schedule's live boundary-crossing could not be verified within this
session's tooling/time constraints (both explained precisely above, not
silently skipped). The system-picker touch-automation gap from Milestone 1
reproduced again here and was worked around (not resolved) by seeding
books directly into the app's own storage, which is disclosed above rather
than presented as a real import-flow re-verification.

Given the lint regression and the footer dead-end bug, this milestone
check's status is **DONE_WITH_CONCERNS**, not a clean pass — both findings
are small, concrete, and actionable, not open questions.
