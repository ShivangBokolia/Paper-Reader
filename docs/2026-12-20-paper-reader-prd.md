# PRD: Offline Paperwhite-style reader for Android tablet

Dec 20, 2026 · @Shivang Bokolia

## Summary

We are building a personal, fully offline ebook reader for an Android tablet that looks and behaves like a Kindle Paperwhite. It stores the owner’s EPUB and PDF books on the device and opens any of them with no internet connection, ever.

The point is the Paperwhite reading experience on a tablet the owner already has: the calm e-ink look, the familiar library and reading screens, and the handful of features they actually use (highlights, dictionary, collections), without depending on Amazon’s app, an account, or a signal.

The app is for one person’s own use. It must not be named “Kindle” or use Amazon’s logos or trade dress assets; it imitates the layout and feel, not the brand. Working name in this document: **Paper Reader**.

## Goals, non-goals and anti-goals

**Goals**

- Read EPUB and PDF books with zero network access, from first launch onward.
- Look and feel as close to a Kindle Paperwhite as an Android tablet allows: layout, typography, menus, gestures and the e-ink look.
- First version includes highlights, an offline English dictionary and collections.
- Getting a book in takes under a minute and is done once.

**Non-goals (first version)**

- Kindle store books or any DRM-protected files (AZW, KFX, Adobe DRM EPUB).
- MOBI/AZW3, CBZ, TXT and other formats; fixed-layout EPUBs. Manga (CBZ/CBR and fixed-layout, right-to-left reading) is planned for version 2.
- A store, accounts, cloud sync, or sync with other devices.
- Notes typed on highlights, X-Ray, Goodreads, Word Wise, audiobooks, text-to-speech.
- Phones and iPad. Phone layouts may work but are not designed for.
- Languages other than English (dictionary and interface).

**Anti-goals (failure even if it technically works)**

- Any screen or feature that asks for an internet connection, a sign-in, or shows a network error.
- A reader that feels like a generic Android app: sliding page-curl animations, colourful Material chrome, floating action buttons.
- Page turns that lag. A tap must turn the page in under 100 ms.
- Losing the reader’s place, highlights or collections.

## User and core scenarios

The only user is the owner: an adult English reader with a library of DRM-free EPUBs and PDFs, reading on one Android tablet, often with no connection (travel, bed, commute).

1. **Stock the library.** They copy 50 EPUBs and PDFs to the tablet, tap Add books, select them, and see covers appear in the library. The original files can then be deleted.
2. **Read in bed.** They open a book, it resumes on the exact page they left, turn warmth up and brightness down, and read for an hour with page taps only.
3. **Look up a word.** They press and hold an unfamiliar word; a definition card appears at the bottom with no network.
4. **Mark a passage.** They select a sentence and tap Highlight. Later they open Notes & Highlights and jump back to it.
5. **Organise.** They make collections like “To read” and “Philosophy”, add books to them, and browse the library by collection.
6. **Read a PDF.** They open a PDF, which fills the screen page by page; they pinch to zoom on small print and tap the edges to turn pages.

## Functional requirements

Every requirement below works with the device in airplane mode. The app declares no INTERNET permission.

### Importing books

- **F1. Add books button.** Opens Android’s system file picker (Storage Access Framework), multi-select, filtered to .epub and .pdf.
- **F2. Watched folder.** On first launch the app asks the user to pick a folder once (suggested: Documents/Paper Reader) through the system folder picker, as Android 11’s storage rules require, and keeps that permission. On every launch and on pull-to-refresh it imports any new EPUB/PDF found there.
- **F3. Copy on import.** Each book is copied into app-private storage. The library never depends on the original file afterwards.
- **F4. Metadata.** Title, author and cover come from the file (EPUB OPF metadata and cover image; PDF document info and a render of page 1). Missing title falls back to the file name; missing cover gets a generated plain cover with title and author set in the serif font.
- **F5. Duplicates.** A file whose content hash matches a book already in the library is skipped, with a one-line notice.
- **F6. Bad files.** DRM-protected or unreadable files are rejected with a plain message naming the file and the reason (“This book is copy-protected and can’t be opened”).
- **F7. Remove from library.** Long-press a cover, then Remove. Deletes the stored copy, its highlights and reading position after a confirm.

### Library (home screen)

- **F8. Grid and list views**, toggled from the top bar. Grid shows covers with a progress label under each (“New”, “42%”, “Finished”).
- **F9. Filters** across the top: All, Books (EPUB), Documents (PDF), Collections.
- **F10. Sort:** Recent (default, by last opened), Title, Author, Date added.
- **F11. Search** the library by title and author. (Full-text search inside books is out of scope for version 1.)
- **F12. Paging, not scrolling.** The grid pages like a Paperwhite (“Page 1 of 4” with swipe or arrows), consistent with the e-ink feel. My call; scrolling is the fallback if paging feels wrong on a tablet.

### Reading

- **F13. Resume** at the exact position last read, for every book.
- **F14. Tap zones:** right two-thirds = next page, left third = previous page, top strip (about 15% of height) = show/hide reading menu. Swipe left/right also turns pages.
- **F15. Page turns are instant**: no slide or curl. Optional full-screen flash on page turn (Off / Every page / Every 6 pages), default Off.
- **F16. Reading menu (top):** back to Library, Aa (display settings), Go To, search in book, bookmark toggle, Notes & Highlights. Bottom of menu: page slider with chapter position.
- **F17. Aa display settings (EPUB):** font (at least 4: a Bookerly-like serif such as Literata, a second serif, a sans, a dyslexia-friendly font), 8+ text sizes, line spacing (3 steps), margins (3 steps), alignment (left / justified), orientation lock.
- **F18. Footer** shows one of: location, page in book, time left in chapter, time left in book, or nothing; tap the footer to cycle, like a Paperwhite. Time left is estimated from the reader’s measured pace.
- **F19. Go To:** table of contents, beginning, a page or percentage.
- **F20. Bookmarks:** tap the top-right corner to bookmark the page (dog-ear mark).
- **F21. Search in book:** full-text search within the open book, results listed with context, tap to jump.
- **F22. PDF reading:** one page per screen, fit-to-width or fit-to-page, pinch to zoom and pan, tap edges to turn. Optional contrast boost. No reflow.

### Paperwhite look

- **F23. Greyscale everywhere** by default: all UI, text and covers rendered in grey on a warm off-white background (about #F7F5EF). Images inside books are shown in greyscale too.
- **F24. Colour covers switch** in Settings shows covers in colour. Off by default.
- **F25. Brightness slider** (0-24 like a Paperwhite) controlling the app window’s brightness independently of the system.
- **F26. Warm light slider** (0-24) that tints the page amber, from none to a deep amber, plus a schedule option (warm from sunset to sunrise using device time, no location).
- **F27. Dark mode** (white text on black), as on a Paperwhite.
- **F28. No Android system bars** while reading (immersive mode); a slim status line in the library shows time and battery like the Paperwhite top bar.

### Highlights

- **F29. Select text** by press-and-hold then drag handles. A popup offers Highlight, Copy, Dictionary.
- **F30. Highlights** render as a grey underlay and persist per book.
- **F31. Notes & Highlights** list per book: each highlight’s text, chapter and location; tap to jump; long-press to delete.
- **F32. PDFs:** highlighting works where the page has a text layer. Scanned PDFs without text show “This page has no selectable text”. PDF highlights use androidx.pdf’s highlighter, which is marked experimental; if it proves unreliable, PDF highlights move to version 2 and PDFs keep copy and dictionary.
- **F33. Export** a book’s highlights to a plain text or Markdown file via Android’s share/save dialog (works offline).

### Dictionary

- **F34. Press and hold a single word** opens a definition card at the bottom third of the screen: headword, part of speech, definitions. A “More” button expands it to a full panel.
- **F35. Offline English dictionary** bundled in the app (WordNet 3.x or Open English WordNet, both freely licensed). Lookups handle inflections (“running” finds “run”).
- **F36. No dictionary result** shows “No definition found”, never a network prompt.

### Collections

- **F37. Create, rename, delete** collections from the Collections tab.
- **F38. Add to collection** from a book’s long-press menu, multi-select. A book can be in any number of collections.
- **F39. Collection tile** in the library looks like a Paperwhite collection: a stacked cover tile with the name and book count.
- **F40. Deleting a collection** never deletes books.

## Screens

Five screens make up the app: Library, Reader, Reader menu with Aa panel, Dictionary card, and Settings. Sketches are layout guides, not pixel specs; the builder should match a Paperwhite (11th/12th gen) screen for spacing and type.

**Library**

```
┌───────────────────────────────────────────────┐
│ 10:42                                 ▮▮▮▯ 76% │
│ Paper Reader            🔍   ☀   ⊞/≡   ⋮       │
│ All   Books   Documents   Collections   Sort ▾ │
│ ┌─────┐  ┌─────┐  ┌─────┐  ┌─────┐  ┌─────┐   │
│ │cover│  │cover│  │cover│  │▤▤▤▤ │  │cover│   │
│ │     │  │     │  │     │  │To   │  │     │   │
│ └─────┘  └─────┘  └─────┘  └read─┘  └─────┘   │
│   42%      New     Finished   7 books   12%    │
│                 Page 1 of 4   ‹  ›             │
│                                  [+ Add books] │
└───────────────────────────────────────────────┘
```

**Reader (menu hidden)**

```
┌───────────────────────────────────────────────┐
│                                          ◣    │  ← bookmark corner
│   Chapter 3                                    │
│                                                │
│   It was a bright cold day in April, and the   │
│   clocks were striking thirteen. Text set in   │
│   a serif face, justified or left-aligned...   │
│                                                │
│ Learning reading speed            Loc 412 · 9% │
└───────────────────────────────────────────────┘
  left third: back  │  right two-thirds: next  │  top strip: menu
```

**Reader menu and Aa panel**

```
┌───────────────────────────────────────────────┐
│ ‹ Library     Book Title       Aa  ☀  🔖  ⋮   │
│ Go To   Search   Notes & Highlights            │
├───────────────────────────────────────────────┤
│  (page shows through, dimmed)                  │
├───────────────────────────────────────────────┤
│ Font  [Literata] [Serif 2] [Sans] [Dyslexic]   │
│ Size  Aa Aa Aa Aa Aa Aa Aa Aa                   │
│ Spacing ▭ ▭ ▭   Margins ▭ ▭ ▭   Align ≡ ☰      │
│ ━━━━━━━━━━●━━━━━━━━━━━  Page 84 of 312          │
└───────────────────────────────────────────────┘
```

**Brightness panel (☀)**: two sliders, Brightness 0-24 and Warmth 0-24, with a Schedule warmth toggle.

**Dictionary card**

```
├───────────────────────────────────────────────┤
│ ephemeral  (adjective)                  More › │
│ lasting a very short time                      │
│ "fashions are ephemeral"                      │
└───────────────────────────────────────────────┘
```

**Visual rules**

- Palette: black #000, greys only, page background warm off-white (about #F7F5EF). No accent colour.
- Type: UI in a clean sans (close to the Paperwhite’s Amazon Ember feel; use an open-licence font such as Inter or Noto Sans); book text default Literata.
- Thin 1 px black rules and outlined icons; no shadows, no ripples, no elevation.
- Menus appear and disappear instantly (no fade or slide).

## Non-functional requirements and constraints

| Area | Requirement |
| --- | --- |
| Offline | No INTERNET permission in the manifest. No analytics, crash reporting, fonts or dictionary fetched at runtime. |
| Platform | Target device: Samsung Galaxy Tab S5e (10.5 inch 2560x1600 AMOLED, Snapdragon 670, Android 11 is its last update). Min SDK Android 10 (API 29), target the current SDK; portrait and landscape. The AMOLED screen gives a true-black dark mode, and the amber warmth overlay is the right approach (not an e-ink device). |
| Page turn | Under 100 ms from tap to new page on the Tab S5e. Greyscale for book text and images is applied with CSS filters inside the EPUB view rather than a view-level colour matrix, to keep page turns fast on its 2019 chip. |
| Opening a book | Under 1.5 s to the last-read page for a 5 MB EPUB; under 2 s for a 50 MB PDF. |
| Library size | Smooth with 2,000 books. Import runs in the background with progress. |
| Durability | Position saved on every page turn; highlights and collections saved immediately. Nothing lost if the app is killed. |
| Backup | One-tap export of the library database (positions, highlights, collections) to a file, and import of that file. Books themselves are not in the backup. |
| App size | Under 80 MB installed, before books (dictionary about 30 MB, fonts about 5 MB). |
| Privacy | All data stays in app-private storage; nothing leaves the device unless the user exports it. |
| Legal | Only DRM-free files. No Amazon names, logos or proprietary fonts (Bookerly and Amazon Ember are Amazon’s; use open-licence lookalikes). |
| Distribution | Sideloaded APK for personal use. Play Store release is not planned. |

## Approaches and chosen stack

Shiv chose a native Android app in Kotlin built on the Readium Kotlin Toolkit, because it is the most direct route to a fast, offline, Paperwhite-like reader on one Android tablet.

| Approach | Trade-off | Decision |
| --- | --- | --- |
| Native Kotlin + Readium Kotlin Toolkit | Fastest page turns; Readium already handles EPUB/PDF parsing, pagination, text selection, highlights (decorations) and locators. Android only. | **Chosen** |
| Flutter + reader plugins | One codebase for iPad later, but thinner reading plugins and a less proven PDF path, so more of the reader is hand-built. | Rejected |
| Web reader in an app shell (epub.js, pdf.js) | Easiest to restyle, but slower page turns and heavy custom work for PDF highlights; fights the snappy e-ink feel. | Rejected |

**Stack (builder may adjust minor pieces)**

- Kotlin, Jetpack Compose for the library, menus and settings; Readium’s EPUB navigator for EPUBs; Google’s free Jetpack PDF library (androidx.pdf) for PDFs.
- [Readium Kotlin Toolkit](https://readium.org/kotlin-toolkit/3.2.0/guides/getting-started/) 3.x ([3.2 release notes](https://blog.readium.org/release-note-kotlin-toolkit-version-3-2-0/)): `readium-shared`, `readium-streamer` and `readium-navigator` for EPUB. Readium’s free PDF adapter (Pdfium) renders pages but offers no text selection, and its full-featured adapter needs the paid PSPDFKit/Nutrient SDK. PDFs therefore use [androidx.pdf](https://developer.android.com/jetpack/androidx/releases/pdf) 1.0 (beta, min Android 9): free, with text selection, search and an experimental highlighter. Highlights from both engines live in one Room table.
- Room (SQLite) for books, positions (Readium Locators), highlights, bookmarks, collections and settings.
- Dictionary: Open English WordNet or WordNet 3.1 preprocessed at build time into a bundled SQLite file, with a small lemmatiser for inflections.
- Greyscale and warmth: a colour-matrix filter on the reader and cover images (greyscale), plus an amber overlay layer whose alpha follows the Warmth slider; EPUB CSS overrides through Readium user preferences for fonts, sizes and theme.
- Fonts bundled under open licences: Literata, Source Serif or Charis, Inter or Noto Sans, OpenDyslexic.

## Success criteria

- Shiv imports their real library and reads a full book in airplane mode without once reaching for another app.
- Side by side with a Paperwhite photo, the Library and Reader screens are recognisably the same layout.
- Every scenario in “User and core scenarios” passes on the target tablet with Wi-Fi off.
- No lost positions, highlights or collections across 30 days of use.

## Milestones

1. **Reader core:** import (F1-F7), library grid, EPUB reading with tap zones, resume, Aa settings.
2. **Paperwhite look:** greyscale, warmth, brightness, flash option, footer, menus, library paging.
3. **PDF:** PDF reading, zoom and pan, thumbnails and covers.
4. **Highlights and dictionary:** selection, highlights, Notes & Highlights, export, offline dictionary.
5. **Collections, search and polish:** collections, in-book search, bookmarks, backup, performance pass on the target tablet.

## Calls made in this PRD (for Shiv to check)

- Added Paperwhite basics not discussed: bookmarks, search inside a book, dark mode, a page-turn flash option, highlight export and a settings backup.
- Library pages instead of scrolling, to match the e-ink feel.
- Import via file picker plus a watched folder; books copied into app storage.
- Literata as the default font, standing in for Bookerly.
- Working name “Paper Reader”.
- Highlights have no typed notes in version 1.

## Open items

- Version 2 scope for manga: formats, right-to-left page order, two-page spreads in landscape.
- A final app name.
