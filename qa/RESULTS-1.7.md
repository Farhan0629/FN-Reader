# FN Reader 1.7 verification

The Android release is 9,522,855 bytes. SHA-256 is `0f069aaeb3c96b56eadddc33722239632f2e4481abd431e1c20dcd1498aa544f`. Package app.fnreader.app, versionCode 8, min SDK 26, target SDK 34. The signed build passed ZIP integrity, four-byte alignment, v2 and v3 signature checks. The public certificate SHA-256 matches 1.6 at `509aab75d6ee3bb5eeacc2def82a2c09497ff39bc924ccd731ed9f487e2c8189`. No permissions are requested. The speech service query allows discovery.

## Completed checks

- Compared every packaged main asset with the source bytes, including notices, dictionary blocks, fonts, art and reading rewards. Verified the bundled sample is the only PDF/EPUB in the APK. No signing keystore is included.
- Decompressed all generated blocks. Checked sort order, index boundaries, four fields per record, nonempty definitions and valid sense and exception references for 151,464 keys, 147,398 distinct entries and 117,780 senses. This is structural validation, not a review of every definition.
- Ran LexiconTest.kt on the host for punctuation, approximate pronunciation, similar words, inflections, phrases, examples, limits, cache reuse and missing keys. The shelf tests passed 576 layouts with up to 5,000 books. Streak tests passed 400 distinct rewards across breaks, a 1,001-day run, rollover, persistence, duplicate prevention and mixed books.
- Compiled and packaged the updated Android instrumentation including the offline dictionary test. This release was built with local Android SDK tools and Kotlin. A full installed instrumentation run remains open.
- Used Android 13 x86_64 with the signed APK loaded directly in an offscreen harness. Queried incentive, dusk, verdict, went, children, quiet, ice cream, didn’t, with and irretrievably. Also checked a missing word. Rendered the actual DefinitionCard in parchment and night at 380 dp, a missing word at 310 dp and multiple senses at 560 dp. Exercised save, unsave, Listen, Translate and Wikipedia callbacks with isolated handlers. The preview shows these views in a test wrapper with the reader's sheet decorations. Press animations and the surrounding reader are omitted.

## To verify on a phone

Use an existing test installation of 1.6 containing sample books, highlights, reading days and bookmarks. Choose Update and check these records. Use airplane mode, long-press and drag in EPUB, Book, Fit and Original at several zoom levels. Try a slow first selection, switch pages, rotate the phone and dismiss the panel. Confirm that position and PDF count stay unchanged. Try manual lookup on a scan and confirm a saved term after restarting the process. Exercise actual speech playback with and without a downloaded English voice, installed translator behavior and external Wikipedia navigation separately. These end-to-end interactions, device-specific services and a physical in-place upgrade were not verified here.

Earlier results in RESULTS-1.6.md and older notes apply to those releases.
