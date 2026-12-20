# Paper Reader: Reader Core Implementation Plan (Plan 1 of 5)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A sideloadable Android app that imports DRM-free EPUB/PDF files, shows them in a library grid, and opens EPUBs in a fully offline reader with tap-zone page turns, resume, and Aa display settings.

**Architecture:** Single-module Android app. Jetpack Compose draws the library, menus and settings; Readium's `EpubNavigatorFragment` draws the EPUB page and is hosted inside Compose. Room stores books and reading positions; DataStore stores reader settings. Import is a plain Kotlin pipeline (hash, copy to app storage, extract metadata) behind small interfaces so it can be unit-tested with Robolectric.

**Tech Stack:** Android Studio Rabbit 3 (2026.2.3), AGP 9.5 with built-in Kotlin (Kotlin 2.2+), Gradle 9.6, JDK 17+, Jetpack Compose (latest stable BOM), Room (latest stable), DataStore Preferences (latest stable), Readium Kotlin Toolkit 3.2 (`org.readium.kotlin-toolkit:readium-shared`, `readium-streamer`, `readium-navigator`), kotlinx-coroutines 1.9, JUnit 4, Robolectric (latest, with SDK 36 support), Turbine, Truth.

**Spec:** `docs/2026-12-20-paper-reader-prd.md` (live copy: https://claude.ai/artifact/EP73Wn8RxmDtn18ppssF75). Requirement ids F1–F40 below refer to it.

**This plan covers PRD milestone 1.** Plans 2–5 (Paperwhite look, PDF, highlights and dictionary, collections/search/polish) are written after this one ships, against the code it produces.

## Global Constraints

- Package `app.paperreader`; app name "Paper Reader". No "Kindle", Amazon names, logos, Bookerly or Amazon Ember anywhere.
- `minSdk 29` (Android 10), `targetSdk 36`, `compileSdk 36`. SDK Build Tools 36.0.0. Target device: Samsung Galaxy Tab S5e, Android 11, 2560x1600.
- No `android.permission.INTERNET` in the merged manifest. Strip any a dependency adds with `<uses-permission android:name="android.permission.INTERNET" tools:node="remove"/>`. No analytics, crash reporting or runtime downloads.
- Accepted imports: `.epub`, `.pdf` only. DRM-protected files are rejected.
- Books are copied into `context.filesDir/books/<sha256>.<ext>`; the library never reads the original file again.
- Reading position saved on every page change; nothing lost if the process is killed.
- Page turns are instant: no slide or curl animation (`animatedTransition = false` / scroll off).
- Fonts bundled under open licences: Literata (default), Source Serif 4, Inter, OpenDyslexic. UI font: Inter.
- Palette for this plan: black text, greys, page background `#F7F5EF`. No accent colour, no ripples, no elevation. (Full greyscale/warmth system is Plan 2.)
- Copy: DRM rejection reads exactly `This book is copy-protected and can't be opened`; unreadable file reads `This file couldn't be opened`; duplicate reads `Already in your library`.

## Review Focus

1. **Process killed mid-import** — no half-copied file or orphan row is left; next launch shows the library as if that import never started. (Task 3: write to `books/.tmp/` then atomic rename, row inserted after rename; startup sweep deletes `.tmp/`.)
2. **Same book imported twice under different file names, or in one batch** — imported once; second reported as duplicate. (Task 3 test `importSameContentTwiceInOneBatch_importsOnce`.)
3. **Watched folder deleted or its permission revoked** — no crash; library still opens; a one-line notice offers to pick the folder again. (Task 5 test `scanWithRevokedPermission_returnsFolderUnavailable`.)
4. **EPUB with no title, no author, no cover, or non-ASCII metadata** — title falls back to file name without extension, author "Unknown author", generated cover; sorting by title is case- and accent-insensitive. (Task 3 and Task 6 tests.)
5. **Book removed while a saved position or open reader refers to it** — deleting cascades positions; reader for a missing book returns to the library with `This file couldn't be opened`. (Task 2 cascade test, Task 8 test `openMissingBook_emitsError`.)

---

## File Structure

```
PaperReader/
  settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml
  app/build.gradle.kts
  app/src/main/AndroidManifest.xml
  app/src/main/res/font/                      literata_*.ttf, source_serif_4_*.ttf, inter_*.ttf, opendyslexic_*.otf
  app/src/main/java/app/paperreader/
    PaperReaderApp.kt                         Application; builds AppContainer
    AppContainer.kt                           manual DI: db, repositories, importer, settings store
    MainActivity.kt                           single activity, Compose NavHost (library, reader/{bookId})
    data/
      Book.kt                                 Room entity + BookFormat enum
      ReadingPosition.kt                      Room entity
      BookDao.kt, PositionDao.kt
      PaperDatabase.kt
      BookRepository.kt                       library queries, remove, progress
    importing/
      BookImporter.kt                         import pipeline (F1, F3–F6)
      MetadataExtractor.kt                    interface + ReadiumMetadataExtractor
      CoverGenerator.kt                       plain title/author cover (F4)
      ImportResult.kt
      WatchedFolder.kt                        SAF tree URI persistence + scan (F2)
    library/
      LibraryViewModel.kt
      LibraryScreen.kt                        grid/list, filters, sort, add, remove (F7–F10)
      ProgressLabel.kt                        "New" / "42%" / "Finished"
      LibrarySort.kt
    reader/
      ReaderViewModel.kt
      ReaderScreen.kt                         hosts EpubNavigatorFragment, tap zones, menu
      TapZones.kt                             tap -> action mapping (F14)
      ReaderMenu.kt                           top menu: back, Aa (rest arrive in later plans)
      AaPanel.kt                              display settings UI (F17)
      ReaderSettings.kt                       settings model + DataStore + mapping to EpubPreferences
  app/src/test/java/app/paperreader/...       mirrors main
  app/src/test/resources/fixtures/            minimal.epub, no-metadata.epub, unicode.epub, drm.epub, corrupt.epub, tiny.pdf
```

---

### Task 1: Project scaffold with offline guarantee

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `PaperReaderApp.kt`, `MainActivity.kt` (empty Compose screen reading "Paper Reader")
- Test: `app/src/test/java/app/paperreader/ManifestTest.kt`

**Interfaces:**
- Produces: buildable app; `testOptions.unitTests.isIncludeAndroidResources = true` so Robolectric sees the merged manifest.

- [ ] **Step 1: Write the failing test**

```kotlin
@RunWith(RobolectricTestRunner::class)
class ManifestTest {
    @Test fun mergedManifest_requestsNoInternetPermission() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        assertThat(info.requestedPermissions.orEmpty().toList())
            .doesNotContain(Manifest.permission.INTERNET)
    }
}
```

- [ ] **Step 2: Add Readium dependencies, then run** `./gradlew :app:testDebugUnitTest --tests '*ManifestTest*'`. Expected: FAIL if any dependency contributes INTERNET (if it already passes, keep the test as a guard and continue).
- [ ] **Step 3: Add the `tools:node="remove"` INTERNET entry to `AndroidManifest.xml`.** Activity: `MainActivity`, `screenOrientation` unspecified, theme `Theme.Material3.Light.NoActionBar` with window background `#F7F5EF`.
- [ ] **Step 4: Run** `./gradlew :app:testDebugUnitTest --tests '*ManifestTest*' :app:assembleDebug`. Expected: PASS and `app-debug.apk` built.
- [ ] **Step 5: Commit** `git commit -m "scaffold Paper Reader app with no-internet manifest guard"`

---

### Task 2: Library database

**Files:**
- Create: `data/Book.kt`, `data/ReadingPosition.kt`, `data/BookDao.kt`, `data/PositionDao.kt`, `data/PaperDatabase.kt`, `data/BookRepository.kt`
- Test: `data/BookRepositoryTest.kt` (Robolectric, in-memory Room)

**Interfaces:**
- Produces:
  - `enum class BookFormat { EPUB, PDF }`
  - `@Entity data class Book(@PrimaryKey val id: String /* sha256 hex */, val title: String, val author: String, val format: BookFormat, val filePath: String, val coverPath: String?, val addedAt: Long, val lastOpenedAt: Long?, val progress: Float /* 0f..1f */, val finished: Boolean)`
  - `@Entity(foreignKeys = [ForeignKey(Book::class, ["id"], ["bookId"], onDelete = CASCADE)]) data class ReadingPosition(@PrimaryKey val bookId: String, val locatorJson: String, val updatedAt: Long)`
  - `class BookRepository(db: PaperDatabase)` with `fun observeBooks(): Flow<List<Book>>`, `suspend fun get(id: String): Book?`, `suspend fun exists(id: String): Boolean`, `suspend fun insert(book: Book)`, `suspend fun remove(id: String)` (deletes row; caller deletes files), `suspend fun savePosition(bookId: String, locatorJson: String, progress: Float)` (also sets `lastOpenedAt` and `finished = progress >= 0.99f`), `suspend fun position(bookId: String): String?`

- [ ] **Step 1: Write failing tests**
  - `insertThenObserve_emitsBook`
  - `savePosition_updatesProgressAndLastOpened` — progress 0.42f stored; `lastOpenedAt` not null
  - `savePositionAt99Percent_marksFinished` — 0.99f → `finished == true`
  - `removeBook_cascadesPosition` — after `remove`, `position(id)` is null
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*BookRepositoryTest*'`. Expected: FAIL (classes missing).
- [ ] **Step 3: Implement entities, DAOs, `PaperDatabase` (version 1, `exportSchema = true`, schemas in `app/schemas`), `BookRepository`.**
- [ ] **Step 4: Run the same command.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add Room library database"`

---

### Task 3: Import pipeline

**Files:**
- Create: `importing/ImportResult.kt`, `importing/MetadataExtractor.kt`, `importing/CoverGenerator.kt`, `importing/BookImporter.kt`
- Create fixtures in `app/src/test/resources/fixtures/`: `minimal.epub` (title "Minimal Book", author "Ada Writer", 3 chapters, cover image), `no-metadata.epub` (no title/author/cover), `unicode.epub` (title "Émile et les Garçons"), `drm.epub` (`META-INF/encryption.xml` encrypting a content document, not just fonts), `corrupt.epub` (truncated zip), `tiny.pdf` (2 pages)
- Test: `importing/BookImporterTest.kt`, `importing/CoverGeneratorTest.kt`

**Interfaces:**
- Consumes: `BookRepository` (Task 2)
- Produces:
  - `sealed interface ImportResult { data class Imported(val book: Book): ImportResult; data class Duplicate(val fileName: String): ImportResult; data class Rejected(val fileName: String, val message: String): ImportResult }`
  - `data class ExtractedMetadata(val title: String?, val author: String?, val coverBitmap: Bitmap?)`
  - `interface MetadataExtractor { suspend fun extract(file: File, format: BookFormat): Result<ExtractedMetadata> }` — failure carries `DrmProtectedException` or `UnreadableBookException`
  - `class ReadiumMetadataExtractor(context: Context) : MetadataExtractor` — EPUB via Readium `AssetRetriever` + `PublicationOpener(DefaultPublicationParser)`; a publication whose `isProtected` is true or whose open fails with a protection error → `DrmProtectedException`. PDF: title null (file name fallback; real PDF metadata comes in Plan 3), cover = page 1 rendered with `android.graphics.pdf.PdfRenderer` at 600 px tall.
  - `class CoverGenerator { fun generate(title: String, author: String, widthPx: Int = 600, heightPx: Int = 900): Bitmap }` — `#F7F5EF` background, 1 px black inset border, title centred in Literata, author below in Inter.
  - `class BookImporter(context: Context, repo: BookRepository, extractor: MetadataExtractor, covers: CoverGenerator, clock: () -> Long)` with `suspend fun import(uris: List<Uri>): List<ImportResult>` and `fun sweepTempFiles()`

- [ ] **Step 1: Write failing tests**
  - `importMinimalEpub_storesCopyAndMetadata` — result `Imported`, title "Minimal Book", author "Ada Writer", `filePath` under `filesDir/books/` named `<sha256>.epub`, cover file exists
  - `importNoMetadataEpub_fallsBackToFileNameAndGeneratedCover` — title "no-metadata", author "Unknown author", cover not null
  - `importUnicodeEpub_keepsTitle` — title "Émile et les Garçons"
  - `importDrmEpub_rejectedWithCopyProtectedMessage` — `Rejected(message = "This book is copy-protected and can't be opened")`, no row, no file left in `books/`
  - `importCorruptEpub_rejectedAsUnreadable` — message `This file couldn't be opened`
  - `importTxtFile_rejectedAsUnreadable`
  - `importSameFileTwice_secondIsDuplicate`
  - `importSameContentTwiceInOneBatch_importsOnce` — same bytes under two names in one call → one `Imported`, one `Duplicate`
  - `importTinyPdf_usesFileNameAndRendersCover`
  - `sweepTempFiles_deletesLeftovers` — a file planted in `books/.tmp/` is gone after `sweepTempFiles()`
  - `CoverGeneratorTest.generate_returnsRequestedSize` — 600x900
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*importing*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Order per file: stream from `ContentResolver` into `books/.tmp/<random>` while computing SHA-256 → if `repo.exists(hash)` or hash already seen in this batch, delete temp and return `Duplicate` → extract metadata from temp → on failure delete temp, return `Rejected` → rename temp to `books/<hash>.<ext>`, write cover PNG to `covers/<hash>.png` → `repo.insert`. Format from extension, else MIME type. Process files sequentially.
- [ ] **Step 4: Run the same command.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add book import pipeline with duplicate and DRM handling"`

---

### Task 4: Wiring and app startup

**Files:**
- Create: `AppContainer.kt`; Modify: `PaperReaderApp.kt`, `MainActivity.kt`
- Test: `AppContainerTest.kt`

**Interfaces:**
- Produces: `class AppContainer(context: Context)` exposing `val db: PaperDatabase`, `val books: BookRepository`, `val importer: BookImporter`, `val watchedFolder: WatchedFolder` (Task 5), `val settings: ReaderSettingsStore` (Task 9); `PaperReaderApp.container`. `MainActivity` NavHost routes `library` (start) and `reader/{bookId}`.

- [ ] **Step 1: Write failing test** `appStart_sweepsImportTempDir` — plant `filesDir/books/.tmp/x`, create `AppContainer`, call `container.onAppStart()`, file is gone.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*AppContainerTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement `AppContainer` and `suspend fun onAppStart()` (sweep temp files, then `watchedFolder.scanAndImport()` once Task 5 exists; leave the call out until then).**
- [ ] **Step 4: Run.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "wire app container and navigation"`

---

### Task 5: Watched folder

**Files:**
- Create: `importing/WatchedFolder.kt`; Modify: `AppContainer.kt` (call scan in `onAppStart`)
- Test: `importing/WatchedFolderTest.kt`

**Interfaces:**
- Consumes: `BookImporter.import(uris)`
- Produces:
  - `interface FolderLister { fun list(treeUri: Uri): List<Pair<Uri, String /* name */>>? }` — null means the folder is gone or permission revoked. Real impl uses `DocumentFile.fromTreeUri(...).listFiles()`, checking `contentResolver.persistedUriPermissions`.
  - `class WatchedFolder(prefs: DataStore<Preferences>, lister: FolderLister, importer: BookImporter, contentResolver: ContentResolver)` with `suspend fun setFolder(treeUri: Uri)` (calls `takePersistableUriPermission` read flag, stores URI), `fun folder(): Flow<Uri?>`, `suspend fun scanAndImport(): ScanResult`
  - `sealed interface ScanResult { object NoFolder; object FolderUnavailable; data class Scanned(val results: List<ImportResult>) }`
- Only names ending `.epub`/`.pdf` (case-insensitive) are passed to the importer. Already-imported files come back as `Duplicate` and are not shown to the user from a scan.

- [ ] **Step 1: Write failing tests**
  - `scanWithNoFolder_returnsNoFolder`
  - `scanImportsOnlyEpubAndPdf` — lister returns `a.epub`, `b.PDF`, `c.txt` → importer receives 2 URIs
  - `scanWithRevokedPermission_returnsFolderUnavailable` — lister returns null
  - `setFolder_persistsUri` — `folder().first()` equals the URI
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*WatchedFolderTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Fakes for `FolderLister` and a recording `BookImporter` subclass or interface in tests (extract `interface Importer { suspend fun import(uris: List<Uri>): List<ImportResult> }` implemented by `BookImporter` if needed).
- [ ] **Step 4: Run.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add watched folder import"`

---

### Task 6: Library screen

**Files:**
- Create: `library/ProgressLabel.kt`, `library/LibrarySort.kt`, `library/LibraryViewModel.kt`, `library/LibraryScreen.kt`
- Test: `library/ProgressLabelTest.kt`, `library/LibrarySortTest.kt`, `library/LibraryViewModelTest.kt`

**Interfaces:**
- Consumes: `BookRepository`, `BookImporter`, `WatchedFolder`
- Produces:
  - `fun progressLabel(book: Book): String` — `"New"` when `lastOpenedAt == null`; `"Finished"` when `finished`; else `"${(progress * 100).roundToInt()}%"`
  - `enum class LibraryFilter { ALL, BOOKS, DOCUMENTS }` (Collections tab arrives in Plan 5); `enum class LibrarySort { RECENT, TITLE, AUTHOR, DATE_ADDED }`
  - `fun List<Book>.sortedFor(sort: LibrarySort): List<Book>` — RECENT: `lastOpenedAt` desc, never-opened after opened, ties by `addedAt` desc; TITLE/AUTHOR: `java.text.Collator` (PRIMARY strength, default locale); DATE_ADDED: `addedAt` desc
  - `data class LibraryUiState(val books: List<Book>, val filter: LibraryFilter, val sort: LibrarySort, val grid: Boolean, val notice: String?)`
  - `class LibraryViewModel(...)` with `fun setFilter(f)`, `fun setSort(s)`, `fun toggleGrid()`, `fun addBooks(uris: List<Uri>)`, `fun remove(bookId: String)` (deletes book file and cover file too), `fun pickFolder(treeUri: Uri)`, `fun refresh()`, `val state: StateFlow<LibraryUiState>`
  - Notice text after import: `"Added N books"`, plus `"; M already in your library"` and/or `"; K couldn't be added"`; for a single rejection, the rejection message with the file name, e.g. `"secret.epub: This book is copy-protected and can't be opened"`. `FolderUnavailable` → `"Can't reach your books folder. Pick it again in ⋮ > Books folder."`

- [ ] **Step 1: Write failing tests**
  - `ProgressLabelTest`: `neverOpened_isNew`, `opened42Percent_is42`, `finished_isFinished`
  - `LibrarySortTest`: `recent_putsNeverOpenedLast`, `title_ignoresCaseAndAccents` — ["émile", "Apple", "zebra"] → ["Apple", "émile", "zebra"]
  - `LibraryViewModelTest`: `filterDocuments_showsOnlyPdfs`, `addBooks_mixedResults_buildsNotice` — 2 imported, 1 duplicate → `"Added 2 books; 1 already in your library"`, `remove_deletesFiles`
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*library*'`. Expected: FAIL.
- [ ] **Step 3: Implement logic, then `LibraryScreen`.** Layout per PRD "Screens > Library": top bar "Paper Reader" with grid/list toggle and ⋮ menu (Books folder…, Refresh); filter row All · Books · Documents, Sort ▾ on the right; grid of covers 5 columns in landscape / 4 in portrait on the Tab S5e (adaptive `GridCells.Adaptive(140.dp)`), progress label under each; list view rows: small cover, title, author, label. Bottom-right outlined "+ Add books" button launching `ActivityResultContracts.OpenMultipleDocuments` with `arrayOf("application/epub+zip", "application/pdf")`. Long-press a cover → menu with Remove → `AlertDialog` "Remove from library? Highlights and reading position will be deleted." Remove / Cancel. Notice shown as a plain one-line bar, not a Material Snackbar style. Tap a book → `reader/{bookId}` (PDFs show "PDF reading arrives soon" notice until Plan 3). Pull-to-refresh calls `refresh()`. First launch with no folder: one-time card "Pick a folder to watch for new books" with Choose folder / Not now.
- [ ] **Step 4: Run tests.** Expected: PASS. Then `./gradlew :app:installDebug` on the Tab S5e over USB (or a 2560x1600 API 30 emulator) and check: import the six fixtures via Add books → 4 imported (minimal, no-metadata, unicode, tiny.pdf), DRM and corrupt rejected with the right copy.
- [ ] **Step 5: Commit** `git commit -m "add library screen with filters, sort, add and remove"`

---

### Task 7: Tap zones

**Files:**
- Create: `reader/TapZones.kt`
- Test: `reader/TapZonesTest.kt`

**Interfaces:**
- Produces: `enum class TapAction { PREVIOUS, NEXT, TOGGLE_MENU }`; `fun tapAction(x: Float, y: Float, width: Float, height: Float): TapAction` — `y < 0.15 * height` → TOGGLE_MENU; else `x < width / 3` → PREVIOUS; else NEXT.

- [ ] **Step 1: Write failing tests** `topStrip_togglesMenu` (x=0.5w, y=0.1h), `leftThird_previous` (x=0.2w, y=0.5h), `rightTwoThirds_next` (x=0.5w, y=0.5h), `boundaryAtOneThird_isNext` (x=w/3).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*TapZonesTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run.** Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "add reader tap zones"`

---

### Task 8: EPUB reader with resume

**Files:**
- Create: `reader/ReaderViewModel.kt`, `reader/ReaderScreen.kt`, `reader/ReaderMenu.kt`
- Test: `reader/ReaderViewModelTest.kt`

**Interfaces:**
- Consumes: `BookRepository.get/position/savePosition`, `tapAction`, `ReaderSettingsStore` (Task 9; use defaults until then)
- Produces:
  - `sealed interface ReaderState { object Loading; data class Ready(val publication: Publication, val initialLocator: Locator?, val title: String); data class Error(val message: String) }`
  - `class ReaderViewModel(bookId: String, repo: BookRepository, opener: suspend (File) -> Result<Publication>)` with `val state: StateFlow<ReaderState>`, `fun onLocatorChanged(locator: Locator)` (saves `locator.toJSON().toString()` and `locator.locations.totalProgression ?: 0.0`), `val menuVisible: StateFlow<Boolean>`, `fun onTap(action: TapAction)` emitting `PREVIOUS`/`NEXT` to a `SharedFlow<TapAction>` and toggling menu for TOGGLE_MENU.
- `ReaderScreen` hosts `EpubNavigatorFragment` via `AndroidFragment` (`androidx.fragment:fragment-compose`), created with `EpubNavigatorFactory(publication).createFragmentFactory(initialLocator, initialPreferences = settings.toEpubPreferences(), configuration = EpubNavigatorFragment.Configuration { … })`. Page turns: `navigator.goForward(animated = false)` / `goBackward(animated = false)`; preferences `scroll = false`. Taps: implement `InputListener` on the navigator (`addInputListener`) and map `TapEvent.point` through `tapAction`. Collect `navigator.currentLocator` → `onLocatorChanged`. Immersive mode while reading (`WindowInsetsControllerCompat.hide(systemBars())`, `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`). Footer: "Loc X · N%" bottom-right in Inter 12 sp grey (cycling footer modes is Plan 2).
- `ReaderMenu`: top bar shown only when `menuVisible`, appears/disappears with no animation: "‹ Library", book title centred, "Aa" button. Tapping outside the bar hides it.

- [ ] **Step 1: Write failing tests** (fake opener returning a Readium `Publication` built from `minimal.epub` via the real streamer under Robolectric)
  - `openBookWithSavedPosition_readyWithThatLocator`
  - `openBookWithoutPosition_readyWithNullLocator`
  - `onLocatorChanged_savesPositionAndProgress` — locator with `totalProgression = 0.42` → repo progress 0.42f
  - `openMissingBook_emitsError` — unknown id → `Error("This file couldn't be opened")`
  - `openBookWhoseFileWasDeleted_emitsError`
  - `tapTopStrip_togglesMenu`
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*ReaderViewModelTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement ViewModel, then `ReaderScreen` and `ReaderMenu`.**
- [ ] **Step 4: Run tests.** Expected: PASS. On device: open "Minimal Book", tap right → next page with no animation; tap left → back; tap top → menu; go to chapter 2, force-stop the app (`adb shell am force-stop app.paperreader`), reopen the book → same page. Measure page turn with `adb shell dumpsys gfxinfo app.paperreader` or a stopwatch video: under 100 ms.
- [ ] **Step 5: Commit** `git commit -m "add EPUB reader with tap zones and resume"`

---

### Task 9: Aa display settings

**Files:**
- Create: `reader/ReaderSettings.kt`, `reader/AaPanel.kt`; add font files to `res/font/` and `assets/fonts/` (Readium serves EPUB fonts from assets); Modify: `ReaderScreen.kt`, `ReaderMenu.kt`, `AppContainer.kt`
- Test: `reader/ReaderSettingsTest.kt`

**Interfaces:**
- Produces:
  - `enum class ReaderFont(val label: String, val family: String) { LITERATA("Literata", "Literata"), SOURCE_SERIF("Source Serif", "Source Serif 4"), INTER("Inter", "Inter"), OPEN_DYSLEXIC("OpenDyslexic", "OpenDyslexic") }`
  - `enum class Spacing { TIGHT, NORMAL, LOOSE }`, `enum class Margins { NARROW, NORMAL, WIDE }`, `enum class Align { LEFT, JUSTIFIED }`, `enum class OrientationLock { AUTO, PORTRAIT, LANDSCAPE }`
  - `data class ReaderSettings(val font: ReaderFont = LITERATA, val sizeStep: Int = 3 /* 0..7 */, val spacing: Spacing = NORMAL, val margins: Margins = NORMAL, val align: Align = LEFT, val orientation: OrientationLock = AUTO)`
  - `fun ReaderSettings.toEpubPreferences(): EpubPreferences` — fixed tables: font size steps `[0.8, 0.9, 1.0, 1.15, 1.3, 1.5, 1.75, 2.0]`; line height TIGHT 1.2 / NORMAL 1.4 / LOOSE 1.7; page margins NARROW 0.5 / NORMAL 1.0 / WIDE 1.5; `textAlign` LEFT → `TextAlign.START`, JUSTIFIED → `TextAlign.JUSTIFY`; `fontFamily = FontFamily(font.family)`; `publisherStyles = false`; `scroll = false`; `backgroundColor = Color(0xFFF7F5EF)`; `textColor = Color(0xFF000000)`
  - `class ReaderSettingsStore(dataStore: DataStore<Preferences>)` with `val settings: Flow<ReaderSettings>`, `suspend fun update(transform: (ReaderSettings) -> ReaderSettings)`
- Fonts registered on the navigator config: `servedAssets = listOf("fonts/.*")` and `addFontFamilyDeclaration(FontFamily("Literata")) { addFontFace { addSource("fonts/Literata-Regular.ttf"); … } }` for each font (regular, italic, bold).

- [ ] **Step 1: Write failing tests**
  - `defaults_mapToLiterataStep3Normal` — `fontSize == 1.15`, `lineHeight == 1.4`, `fontFamily == FontFamily("Literata")`, `publisherStyles == false`
  - `sizeStepOutOfRange_isClamped` — step 9 → 2.0, step -1 → 0.8
  - `justified_mapsToJustify`
  - `store_roundTripsSettings` — update to INTER/step 6/LOOSE/WIDE/JUSTIFIED/LANDSCAPE, read back equal
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*ReaderSettingsTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement mapping and store, then `AaPanel`.** Panel slides in from the bottom with no animation when "Aa" is tapped. Rows per PRD sketch: Font (four outlined chips, selected one filled black with white text), Size (eight "Aa" samples growing in size), Spacing and Margins (three outlined segments each), Align (left / justified icons), Orientation (Auto / Portrait / Landscape). Each change calls `store.update` and `navigator.submitPreferences(settings.toEpubPreferences())` immediately. Orientation applies `activity.requestedOrientation` while the reader is open and resets on exit.
- [ ] **Step 4: Run tests.** Expected: PASS. On device: change each setting and see the page reflow at once; reopen the app and confirm settings persist.
- [ ] **Step 5: Commit** `git commit -m "add Aa display settings"`

---

### Task 10: Milestone check

- [ ] **Step 1: Run** `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease`. Expected: all tests pass, no lint errors, release APK built (debug-signed is fine for sideloading).
- [ ] **Step 2: Airplane-mode walkthrough on the Tab S5e** of PRD scenarios 1 and 2 (stock the library; read in bed, minus warmth which is Plan 2). Record the result in `docs/milestone-1-check.md`: each scenario pass/fail with a note.
- [ ] **Step 3: Commit** `git commit -m "milestone 1 check"`
