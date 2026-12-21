# Milestone 1 check: Reader core

Date: 2026-12-20

## Step 1: Automated tests, lint, release assemble

Command: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease`

Result: **BUILD SUCCESSFUL**. Re-run from scratch (`--rerun`) to avoid relying on
cached UP-TO-DATE results, with the following outcome:

- **Unit tests**: 48 tests across 13 test classes, 0 failures, 0 errors, 0 skipped.
  - `AppContainerTest` (1), `ManifestTest` (1), `BookRepositoryTest` (5),
    `BookImporterTest` (10), `CoverGeneratorTest` (1),
    `DocumentFileFolderListerTest` (2), `WatchedFolderTest` (4),
    `LibrarySortTest` (2), `LibraryViewModelTest` (5), `ProgressLabelTest` (3),
    `ReaderSettingsTest` (4), `ReaderViewModelTest` (6), `TapZonesTest` (4).
  - `BookImporterTest` (the class containing the known flaky
    `sweepTempFiles_deletesLeftovers` test) was additionally run 5 times in a
    row with `--rerun`; all 5 runs passed in this environment. The flake did
    not reproduce here, but see "Known outstanding items" below — it is a
    documented ~50%-reproduction flake from earlier work, not something this
    task fixed or can rule out for all environments.
- **Lint** (`lintDebug`): 0 errors, 22 warnings. All warnings are low-severity
  and pre-existing in nature, not new defects introduced by this task:
  - 9 `GradleDependency` / 6 `NewerVersionAvailable` (dependency version
    nudges)
  - 4 `UseKtx` (style suggestions, e.g. `createBitmap`/`toColorInt` KTX
    extensions in `CoverGenerator.kt`, `MetadataExtractor.kt`)
  - 1 `OldTargetApi`, 1 `AndroidGradlePluginVersion`, 1 `DataExtractionRules`
  - No errors; nothing blocking.
- **Release assemble** (`assembleRelease`): succeeded, producing
  `app/build/outputs/apk/release/app-release.apk` (47 MB).
  `app/build.gradle.kts`'s `release` build type was initially found with no
  `signingConfig` at all, which made `assembleRelease` emit a genuinely
  *unsigned* APK (`apksigner verify` → "DOES NOT VERIFY ... Missing
  META-INF/MANIFEST.MF") — failing this task's own acceptance bar of
  "release APK built, debug-signed is fine for sideloading". This has since
  been **fixed**: `release` now sets
  `signingConfig = signingConfigs.getByName("debug")` (this is a personal,
  sideload-only app per the PRD's Distribution NFR, with no release
  keystore planned). After the fix, a clean `assembleRelease` produces
  `app-release.apk` (note the APK dropped the `-unsigned` suffix once
  signed), confirmed properly debug-signed:
  ```
  $ apksigner verify --print-certs app-release.apk
  Signer #1 certificate DN: C=US, O=Android, CN=Android Debug
  Signer #1 certificate SHA-256 digest: e14b8d9...e6dade
  ```
  — the same debug certificate as `app-debug.apk`. The release APK was then
  installed directly onto the real Tab S5e (`adb install -r
  app-release.apk` → `Success`) and launched cleanly
  (`app.paperreader/.MainActivity` resumed, no crash in logcat), confirming
  it is now genuinely installable, not just buildable.

## Step 2: Device walkthrough

**A real Samsung Galaxy Tab S5e (model SM-T725, Android 11, API 30,
1600x2560) was connected via USB and used for this walkthrough** — not the
emulator fallback anticipated going in. Confirmed via
`adb devices -l` (`model:SM_T725`) and `adb shell getprop` (`ro.product.model
SM-T725`, `ro.build.version.release 11`, `wm size` → `1600x2560`). This is
the plan's actual named target device.

Network was disabled for the duration via `adb shell svc wifi disable`
(confirmed with `dumpsys connectivity` → "Active default network: none" and
`ping 8.8.8.8` → "Network is unreachable"). Note: the standard
`settings put global airplane_mode_on 1` +
`am broadcast -a android.intent.action.AIRPLANE_MODE` sequence was also
tried first, but the broadcast was denied
(`SecurityException: Permission Denial: not allowed to send broadcast
android.intent.action.AIRPLANE_MODE`) — a normal adb-shell restriction, not
something fixable from here. Disabling Wi-Fi directly achieved the same
"no network" end state that the milestone cares about (and is what was
actually verified), but it is not literally the same system state as a user
toggling Airplane Mode from the quick-settings panel. Wi-Fi was re-enabled
and reconnected at the end of the session as a courtesy.

The debug APK was installed (`adb install -r app-debug.apk` → `Success`) and
the six fixtures from `app/src/test/resources/fixtures/` were pushed to the
device (`/sdcard/Download/` and `/sdcard/Download/fixtures/`).

### What was actually verified on the real device

- **App launch**: `app.paperreader/.MainActivity` launches cleanly with Wi-Fi
  off. Library screen renders in the Paperwhite style: "Paper Reader" title,
  All/Books/Documents filter row, "Recent ▾" sort, warm off-white background,
  black text, no Material ripples/shadows/FABs — matching the PRD's Library
  sketch. Screenshotted and visually confirmed.
- **F9 filters**: tapping "Books" in the real running app visibly selects it
  (bold) — confirms the app's own Compose tap handling works correctly on
  this hardware.
- **F1 (Add books button / file picker)**: tapping "+ Add books" opens
  Android's real system file picker (`com.google.android.documentsui`),
  correctly filtered to `.epub`/`.pdf` — confirmed two ways: (a) the
  "Recent" tab initially shows "No items" because nothing non-epub/pdf
  matches, and (b) applying the picker's "This week" filter surfaces exactly
  the 6 pushed fixtures (`tiny.pdf`, `corrupt.epub`, `drm.epub`,
  `minimal.epub`, `no-metadata.epub`, `unicode.epub`) and nothing else
  (e.g. not `index.html`, also present in Downloads). This confirms the
  `OpenMultipleDocuments` contract and MIME filter are wired correctly.
- **F2 (watched folder / "Choose folder")**: tapping "Choose folder" opens
  Android's real folder-tree picker (`ACTION_OPEN_DOCUMENT_TREE`), rooted at
  "Galaxy Tab S5e" storage with the expected top-level folders (Download,
  Documents, DCIM, etc.) and a "USE THIS FOLDER" confirmation bar — also
  wired correctly.
- **No crashes**: `adb logcat -d` for the whole session shows zero
  `FATAL EXCEPTION` / `AndroidRuntime` crash entries for `app.paperreader`
  (the only FATAL entries in the log are from the `uiautomator dump` CLI
  tool itself, an unrelated, known-harmless NPE in its own accessibility
  dumper — nothing to do with this app).

### What could not be completed, and why

**Selecting individual files/folders inside the system picker's content list
could not be driven via `adb shell input tap`/`swipe`/`touchscreen tap` on
this device**, despite an extensive, repeated effort with precise
`uiautomator dump`-derived coordinates:

- Tried on three different picker screens: the `OPEN_DOCUMENT` grid view,
  the `OPEN_DOCUMENT` list view, and the `OPEN_DOCUMENT_TREE` quick-access
  grid. In every case, taps/swipes aimed at a specific file or folder row —
  verified against exact bounds pulled from a fresh `uiautomator dump`
  immediately beforehand — produced no visible effect (no selection
  checkmark, no navigation, no highlight).
- This is **not** a general touch-delivery failure: in the same sessions,
  taps on ordinary buttons, dialogs, chips and drawer items all worked
  correctly and were visibly confirmed — the "This week" filter chip toggled,
  "CREATE NEW FOLDER" opened a working dialog whose CANCEL button dismissed
  it, the grid/list view toggle switched layouts, swipe-scrolled the file
  list, and the navigation drawer's "Downloads" item switched the picker's
  displayed folder. Only taps on the RecyclerView/GridView rows that
  represent individual files and folders failed to register as a click.
- This is scoped to `com.google.android.documentsui` (a stock Google/Samsung
  system app), not `app.paperreader` — there is no reason to believe this
  reflects an app bug; it reads as a device/OS-level quirk in how that
  picker's item rows consume synthetic touch events, which is outside this
  task's ability to fix.
- Consequence: no file was actually selected into the library through either
  the "+ Add books" or "Choose folder" flows during this session, so the
  rest of Scenario 1 (covers appearing, duplicate/DRM/corrupt-file messaging
  visible in the running UI) and all of Scenario 2 (which needs a book in the
  library to open) could not be walked through end-to-end on this device
  within this session.

### Scenario verdicts

- **Scenario 1 ("Stock the library")**: **CAVEAT / not completed on-device.**
  The import *entry points* (F1 file picker, F2 folder picker, correct MIME
  filtering) are confirmed wired correctly and reachable on the real target
  hardware. The actual copy-in/metadata/duplicate/DRM-rejection behavior for
  all six fixture types was **not** re-verified end-to-end on this device in
  this session (blocked by the picker-automation issue above) — it remains
  verified only at the unit-test level (`BookImporterTest`'s 10 passing
  tests cover exactly these cases: minimal, no-metadata, unicode, DRM,
  corrupt, duplicate-in-batch, tiny.pdf). A real device confirmation of this
  scenario, including actually tapping through the picker by hand, remains
  outstanding and is the user's to do on their own Tab S5e.
- **Scenario 2 ("Read in bed", minus warmth)**: **Not verified on-device in
  this session** — it depends on a book already being in the library, which
  Scenario 1's blocker prevented. Covered only at the unit-test level
  (`ReaderViewModelTest`'s 6 tests: resume with/without saved position,
  locator-change persists position/progress, missing/deleted-file error
  handling, tap-zone menu toggle; `TapZonesTest`'s 4 tests for the tap-zone
  geometry itself; `ReaderSettingsTest`'s 4 tests for Aa mapping and
  persistence).

**This does not constitute the real milestone verification the plan calls
for** (a hands-on airplane-mode walkthrough of both scenarios on the Tab
S5e, actually tapping through the picker and reading a page). That
verification is still outstanding and needs a human to tap through the
system file/folder picker by hand on the device — something this session's
tooling could drive for every other kind of control, but not for selecting
individual rows in that specific system picker.

## Known outstanding items (carried forward, not fixed in this task)

- **Readium `Publication` lifecycle**: now closed on dispose (fixed in
  Task 9), confirmed by code review. Not confirmed under real repeated
  Library → Reader → Library navigation on a device in this session (no book
  could be opened — see above). Still needs that exercise on real hardware.
- **Font duplication**: fonts are bundled twice, once under
  `app/src/main/assets/fonts/` (5.4 MB) and once under
  `app/src/main/res/font/` (5.4 MB) — confirmed via `du -sh` on both
  directories, ~10.8 MB combined against the PRD's ~5 MB font budget within
  the 80 MB app-size NFR. Tracked follow-up, not fixed in this plan.
- **`BookImporterTest.sweepTempFiles_deletesLeftovers` flake**: a documented,
  pre-existing intermittent failure (reports ~50% reproduction on repeated
  runs even on unmodified code). It did not reproduce across 5 consecutive
  runs in this session, which is consistent with "intermittent" but does not
  clear it — worth a dedicated fix pass, not blocking this milestone.
- ~~**Release APK signing**~~: fixed in this task (see Step 1) —
  `assembleRelease` now produces a debug-signed, directly installable
  `app-release.apk`.

## Overall

Step 1 (automated verification) is clean: all tests pass, lint is clean of
errors, and both debug and release builds assemble. Step 2 (device
walkthrough) ran on the real target hardware for the first time in this
plan, which is valuable, but was only partially completed: the app's own UI
and the import entry points are confirmed working and crash-free on the Tab
S5e with Wi-Fi off, while the full "select a file and see it imported" and
"open and read a book" flows could not be driven to completion by this
session's tooling and remain to be walked through by hand.
