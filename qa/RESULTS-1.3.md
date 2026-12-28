# FN Reader 1.3 verification

## Release package

The signed APK is 3,510,934 bytes and has SHA-256 `25e243686210e5b3be79934d9017924a33e1dbbd9d5735b5e98ba76b84361c34`. The application ID is `app.fnreader.app` and the version code is 4. The minimum Android API level is 26.

- APK v2 and v3 verification, ZIP integrity and four-byte alignment passed.
- The app ID and signing certificate match the distributed 1.2 package. The compiled manifest requests no permissions.
- The artwork in the app is an empty cabinet. The sample story is optional. The reference image and its twelve covers are excluded from the APK.
- The instrumentation APK compiled separately. Its source is included under `qa/instrument`. The page images in `qa/previews` were rendered by the 1.3 APK with local test files.

## Shelf geometry

The host test passed 576 combinations of 18 collection sizes, eight screen sizes and four densities. Cases include empty shelves, partial rows, 5, 10, 12, 15, 100, 1,000 and 5,000 positions. The test checks that every slot can become fully visible, covers do not overlap, scrolling is bounded, the saved scroll position round-trips and the number of bound items stays proportional to the viewport.

These checks exercise layout and indexing. They do not measure the cost of opening large files, retained document grants or the phone's available storage.

## Android 13 view tests

A separate test harness ran the compiled 1.3 APK's Views in an Android 13 emulator at 1.5 density. It used a temporary context with sample records and the supplied artwork as test covers. Offscreen rendering omitted animated touch ripples and used default gesture thresholds. The harness invoked click and long-click handlers directly. It did not send any files.

All eleven cases passed. They covered the 12-book cabinet, Home for the same collection, libraries of 5, 10, 15 and 150 items, both empty tabs, both landscape tabs, and a small phone. The two largest cases scrolled to the bottom before selecting the last cover. The 150-item case bound 15 views at the end. Home exposed one cover even with 15 entries. The tab and Share callbacks ran with local targets.

The portrait previews show test covers from the reference, with example progress. A real PDF uses its first page, and an EPUB uses the cover available inside that book.

## Reading tests

All five groups in the standalone Android 13 document checks passed against the release APK. The PDF sample's second source page occupied three screens at the test font size and kept its original counter. Tests also covered returning to the previous text anchor, scanned-page fallback, a centred graphic at the chapter opening, landscape Fit widths and compatibility with 1.0 style settings. The two-section EPUB retained its order, headings, emphasis and position across changes to font size and layout.

The tests used synthetic files and the bundled sample. File-picker permissions, multi-select support and sharing to another app depend on the Android device and provider. These interactions have not been tested on a physical phone.

The emulator package manager was unavailable during the final checks. The in-place update and the complete installed instrumentation suite remain unverified. Signature, manifest and archive checks were run against the final APK independently.
