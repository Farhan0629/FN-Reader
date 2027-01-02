# FN Reader 1.8

[Download the signed 1.8 APK](https://github.com/Farhan0629/FN-Reader/raw/refs/heads/main/releases/FN-Reader-1.8.apk) (9.51 MB). Open it on your phone and choose **Update**. If Android asks you to uninstall, cancel to protect your library. The release uses the same app ID and signing identity as 1.7. Keep your existing installation and its data. Signing credentials are held separately from this repository.

A small, offline Android reader for unprotected PDF and EPUB books. Kotlin, Android Views and Canvas. Android 8.0 or higher. No account, ads, analytics, network permission or broad storage access.

## Mark a book as completed

Long-press a cover on **Home** or **Library** and choose **Mark as completed**. While reading, tap the centre of any page and open **Contents** for the same option. To undo it, choose **Mark as incomplete**.

A green and gold check appears on the cover and in library search results. Home shows **Completed** alongside your actual reading percentage. The red ribbon still means a bookmark. Resume returns to your saved position, even if you marked a book complete before the last page.

You decide when a book is finished. Reaching the last page does not change the status. Marking a book leaves its place, bookmarks, highlights, settings, recent order and streak credit alone. Existing PDF and EPUB records start unmarked. Status is stored on this device with the book and is removed with its library entry.

![Home and Library completion seals, the cover menu and Night mode Contents](qa/previews/Completion-1.8.jpg)

## Changes in 1.7

- Long-press a word and release, then tap **Look Up**. Drag before releasing for a phrase. The English dictionary comes with the app and works in airplane mode from the first launch. Lookups use available text in PDF Book, Fit and Original, including zoomed pages, and EPUB. Scanned pages without text need manual input.
- Tap the middle of the page and choose **Search → Dictionary · Saved words** to type a term or review words. Tap **Save word** to keep an entry across books, or **Saved ✓** to remove it. Dismiss the panel to resume reading.
- Definitions can include similar words, examples and American pronunciation guides. **Listen** requires an installed offline English voice. **Translate** hands the term to compatible software and depends on its language packs. **Wikipedia** opens an external online search. Use either only if you want to share the term with another app.
- The signed Android APK is about 9.52 MB. No new permissions or book migrations. Read DICTIONARY.md for coverage, limitations, local storage, source data, credits and rebuild instructions.

## Changes in 1.6

- Book mode preserves bold, italic and combined emphasis from PDF font names, descriptors and text matrices. It applies them to the selected reading face. Where the source mixes identifiable families, it can switch to a contrasting serif, sans or monospace face.
- The reader uses relative font sizes, including reduced capitals, and page geometry to recognise centred titles, right-aligned lines and first-line indents. Short centred title pages get extra space above the text. The body still follows the left or justified reading preference.
- Book mode reflows to your phone. It approximates the original typography without installing or launching fonts from the document. Use Original or Fit for exact typefaces, unsupported layouts or decorative text drawn as shapes. A scan with no usable text layer keeps its page image.
- No new stored settings or migration. Visual breaks, margins and space between paragraphs leave the searchable text and original PDF page number intact. EPUB continues to use its own markup. The new synthetic Type.pdf fixture in the test assets can be regenerated with Python and ReportLab using `python qa/make_type.py app/src/androidTest/assets`.

## Changes in 1.5

- Home and Library now draw cover thumbnails at full opacity. The translucent trim and red ribbon have their own paint. A repeated redraw of the same book should preserve its colours with or without bookmarks.
- Book mode normalizes word spacing in PDFs, including embedded tab characters, nonbreaking spaces and gaps inferred from glyph positions. It uses physical line starts and indents to join wrapped prose. Text search uses the same corrected words.
- A PDF drawing can appear before, between or after paragraphs. Book mode looks at image placements and checks the spaces between physical lines for paths and separators. It renders the visible crop directly from the page. Night mode shows the original ink on a small parchment background. Pages with inline illustrations use one column, including landscape.
- A page falls back to Fit when the reader detects unsupported layout, image overlap, a scan or too little reliable text. The next readable page can resume Book mode. Highly complex typography, unusual font encodings and graphics interleaved with text can still need manual Fit or Original.
- An illustration reserves space with a neighbouring text line. It adds no placeholder to the searchable PDF text and never changes the source page number or adds a streak credit. Version 1.4 and earlier PDF locations and marks are converted when the corresponding page is read. Source files and reading-day history are unchanged.

## Reading streak

Tap the ten gold diamonds on Home or tap the centre of a book and choose the streak counter. The panel shows today’s count, the last seven days, your best streak, total goal days and the next milestone. Tap **Celebrate while reading** to silence the cards. Progress and each day’s message remain available in the panel.

- Read ten distinct pages across any number of books on one local calendar day. A page counts once after six uninterrupted seconds with the reader visible, focused and the controls closed. Waiting on the last page counts. The six seconds measure screen time and cannot verify comprehension. Previews, search results and skipped pages do not count.
- A PDF page uses its original page index, even if it fills several screens or you change modes. For EPUB, the position at the top of the screen determines a block of 1,500 UTF-16 units within the current section. Section starts count separately. This is an approximation. The visible section number stays the same.
- The streak increases once per day. It stays active until the next local day ends. Missing a full day restarts the count, while the best streak and previous qualifying dates remain. If the phone clock goes backwards, new credit waits until the most recent recorded date. Reading before installing version 1.4 cannot be reconstructed.
- Each goal unlocks one of 400 original notes. The sequence continues across missed days and cycles after goal 400. Milestones add a gilt seal, a short reveal and a special heading. Tap **Keep reading** to dismiss it. Other notes disappear automatically after 5.5 seconds.
- Only daily file-reference fingerprints and page keys, completed dates and the celebration preference are kept in private app storage. Separate copies or different file addresses can count separately. No notification, account, connection or permission is needed. Clearing application data removes the history.

## Start reading

Tap **+** or **Choose a book** or use Android’s **Open with** or **Share** action. The optional four-page sample lets you try each mode. A file stays where it is when the provider grants persistent access. FN Reader asks before making a private copy if necessary. Long-press a cover to manage it.

### Home and Library

- **Home** shows one book. Tap the cover or **Resume reading** to open it at its saved position. If there are no books yet, add a file or try the sample.
- **Library** shows every book, including the one on Home. Tap a cover to start reading it immediately. That book becomes the one on Home once it opens successfully. Each book keeps its own place, settings and marks.
- The cabinet has three slots per row on a portrait phone. Swipe up for more shelves. Wider windows fit more books across. The frame and the two tabs stay in place. Long-press a cover to resume, share or remove the book.
- **+** opens the Android document picker. Selecting a single PDF or EPUB opens it. For a larger import, long-press a file and select more if your file manager supports multiple selections. A batch opens the Library and preserves your current book. With an empty shelf, the first readable selection goes on Home.
- A multi-file selection skips existing file addresses and files that cannot be linked for later use. Try an unlinked book on its own to get the private-copy option. There is no app-imposed book count limit. Android storage, access grants and your file provider still apply.
- Tap the magnifying glass to find a title or author, see the book count, or switch between recent and alphabetical order. A red ribbon indicates at least one saved bookmark. A cloth cover with a title stands in when no thumbnail is available.
- The app stores your library records locally. Only the visible shelves and a buffer above and below them bind book covers. The decoded thumbnail cache has a 4 MiB budget and the disk cache has a 32 MiB budget. Losing a cached image leaves the book and its progress intact.

### Sharing a book

Tap the three connected dots beside **Resume reading**, tap Share in the reading toolbar, or hold any cover and choose **Share book**. Pick a destination in Android’s share sheet. FN Reader sends the book file with a temporary read grant. Other apps may retain their own copy. Share books you have permission to distribute.

For linked files Android hands the chosen app the original content URI. For offline copies FN Reader uses a non-exported read-only provider. Only exact registered book URIs are eligible. FN Reader's position, preferences and marks stay separate. Any information already embedded in the original PDF or EPUB travels with that file.

### Reading controls


- Tap the centre to show or hide the controls. The house takes you to Home and the books icon returns to Library. Tap left or right, or drag horizontally to turn. Drag back and release to cancel a turn. Select **Style → Instant** to turn without animation.
- **Original** preserves a full PDF page. **Fit** trims blank margins and advances down long pages with a little overlap. Adjust the trim in **Style**. In Fit, use **Auto** for a comfortable landscape width, **Full page** for the whole trimmed page or **Width** for maximum text width. Pinch in or out and release, or tap **− / +**. Each book remembers separate Fit settings for portrait and landscape. When enlarged beyond the screen, drag to pan and double-tap to reset the extra magnification.
- **Book** lays out readable PDF prose at your preferred size. Check the source with **Original** if the reading order looks wrong. Image-only pages fall back to Fit. There is no OCR. Graphics that can be separated from the text are placed in reading order. If a detail seems missing, compare it with Fit or Original.
- **EPUB and PDF Book** support pinching the text to change its size. Tap the centre and press **A− / A+** for precise steps. Tap **Text size** or **Style** for fonts, margins, spacing, alignment, colours, brightness and page turns. Text-only sections can use two columns in wide landscape. Choose **One column** under **Landscape layout** to disable this. Picture-heavy sections and very large fonts stay in a single column.
- EPUB chapters, search, bookmarks, highlights and progress use the book’s own section order. Resizing reflows text around a saved character position. Common headings, bold and italic emphasis are preserved.
- Each PDF counter uses the file's one-based page position and the PDF’s own total. Covers and front matter count, so printed numbers may differ. One PDF page can span several screens without incrementing the counter. In EPUBs the counter identifies a spine section.
- Tap the counter to jump to a page. Contents lists chapters, bookmarks and highlights. Long-press a word, drag and release to look up a short selection, highlight a passage or copy it. Search reads available text and lists up to 100 matches. After a jump, Back returns to the previous position.
- Book choices, bookmarks and highlights stay in the app’s local data. Uninstalling or clearing app data removes these and any privately saved copies. Linked original files are never edited.

## Build from source

Open this directory in Android Studio with JDK 17 and Android SDK 35. The Gradle wrapper downloads its tools and dependencies on first use. From a terminal run `./gradlew :app:assembleDebug` or `gradlew.bat :app:assembleDebug` on Windows. The development APK is under `app/build/outputs/apk/debug/`.

The distributed APK was compiled directly using Kotlin 2.1.21, the SDK 35 platform, Android build tools 35 and D8. It carries a private signing certificate. No signing key or passwords are in this archive. For updates use the existing private release keystore, held separately by the owner. Keep it out of public source builds. Android requires matching signing keys for an in-place update. For testing alongside the distributed app, add an applicationIdSuffix to the debug build type or use a separate emulator. Keep any private book copies before uninstalling.

## Completion tests

Run `./gradlew :app:testDebugUnitTest` with JDK 17 to exercise completion from the shelf and the reader, including undo, activity recreation, search and a compact phone. The tests use Robolectric and synthetic records. For optional PNG previews, set `FN_TEST_PREVIEWS` to an absolute output directory. To use a custom cover in the test, set `FN_TEST_COVER` to the absolute path to a JPEG.

For the signed release checks and limitations, see [1.8 verification](qa/RESULTS.md).

## Device tests

The debug build and test APK must share a signing identity. Use a fresh emulator to avoid disturbing your library. Run `./gradlew :app:installDebug :app:installDebugAndroidTest`, then `adb shell am instrument -w app.fnreader.app.test/app.fnreader.checks.DeviceChecks`. The custom instrumentation runner reports PASS or FAIL lines in its stream. The `qa` directory contains the runner, an alternative manifest for direct SDK builds and a Python fixture generator. Test assets are excluded from the main application.

The tests use the original sample story, a tall PDF with an image-only first page, a PDF with a vector chapter numeral plus a control page, and a two-section EPUB. The UI checks render sample libraries and invoke the cover and share buttons with local callbacks. The sharing checks exercise a temporary book in the read-only provider. No book is sent externally. The test app writes previews of the synthetic pages in its external cache when available. They check page anchoring after text resizing, backward and forward navigation, search text extraction, fallback, contents, EPUB metadata and local persistence. Manual checks should cover your phone’s file provider, gesture navigation, rotation, backgrounding, battery consumption and real-world page-turn timing.

### Mixed PDF tests

The additional generated fixture in app/src/androidTest/assets/Flow.pdf covers a vector separator, vector illustration, offset trailing raster, individually placed words and two columns. To regenerate that test file, run `python3 qa/make_flow.py app/src/androidTest/assets` from the project root with reportlab and Pillow available. Tests in qa/instrument cover reading, navigation, cover redraws and legacy position conversion. The release excludes test fixtures and personal books.

### Streak tests

Run these from the project root with Kotlin and a JDK installed.

```sh
kotlinc app/src/main/kotlin/app/fnreader/app/ReadingDays.kt qa/host/ReadingDaysTest.kt -include-runtime -d streak-test.jar
java -jar streak-test.jar app/src/main/assets/letters.txt
```

### Shelf layout tests

With Kotlin on your path, run the following commands in the project root.

```sh
kotlinc app/src/main/kotlin/app/fnreader/app/ShelfGrid.kt qa/host/GridTest.kt -include-runtime -d grid-test.jar
java -jar grid-test.jar
```

This test traverses the entire collection at several viewport sizes and pixel densities, checks scroll restoration and verifies that no two covers overlap. Its largest case contains 5,000 positions. It does not open 5,000 documents.

## Supported content

This release prioritises text and standard images. Complex columns, unusual font encodings, decorative headers and mathematical notation can affect PDF extraction. EPUB support follows the reading order, with simplified formatting and common bitmap images. Scripts, remote resources, fixed-layout fidelity, encrypted books, audio and interactive content are outside this release. No book file is uploaded by the app.

## Components

- MainActivity coordinates file selection and reading. Widgets provides shared controls. Bookcase builds the Home and Library tabs and caches covers. Cabinet keeps the frame fixed around the scrollable shelves. ShelfGrid calculates cover and row positions. Binding draws the engraved ornament, textured panels and gilded buttons.
- Model stores source-page anchors and book preferences. PdfSource uses Android PdfRenderer and PdfBox-Android for selectable text. EpubSource reads archive entries and parses local markup with jsoup.
- PdfArt identifies figure positions, unsafe layouts and safe crop boundaries. Pages handles layout, trimming and rasterisation. LeafView draws the paper fold and handles touch. Reader manages navigation, neighbour preparation and tools.
- Font and library licences are in app/src/main/assets/licenses. The sample title and author are fictional. The empty cabinet artwork was generated from the supplied visual reference and encoded as a local WebP. The app fills it from your imported books.
