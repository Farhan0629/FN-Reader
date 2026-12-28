# FN Reader 1.4 verification

The release APK contains 3,535,574 bytes. Its SHA-256 is `4ada235dc02471ab9631467226dcc8e9f95423c5fc49edd07756dbe0d12b8ffa`.

## Release checks

- Android application ID `app.fnreader.app`, version code 5, minimum API level 26. The APK signature certificate matches the 1.3 APK. The app requests no Android permissions.
- APK v2 and v3 signatures, ZIP integrity and four-byte alignment passed. The old assets match 1.3 byte for byte. The new bundled message file matches the source and contains 400 distinct messages.
- Kotlin host tests passed for mixed files, repeated locations, restoring a partial day, leap day and local date transitions, same-day repeat awards, gaps, personal bests, 400 different messages despite 19 streak breaks, and a run of 1,001 consecutive goal days. The page keys for an EPUB block and the PDF index were checked separately.
- Shelf geometry checks passed 576 cases covering 0 to 5,000 book positions. This is a geometry test, not a performance benchmark.
- The updated device instrumentation sources compiled. No production book records were used in the tests. The previous release’s test results and document previews are retained for reference.

## Device checklist

Install over 1.3 on a test phone, confirm the library, open a PDF, leave three pages visible for more than six seconds each, reopen them and check that the count remains three. Confirm that rapid flips, search, an open toolbar, loss of focus and leaving the app do not advance progress. Finish with seven other pages, including a different book. Check the celebration, progress panel and persistence after Android restarts the app. Repeat with celebrations off, across local midnight and with EPUB sections in landscape.

The actual in-place update, timed interaction on physical hardware, rotation while a card is open, and full installed instrumentation suite have not been verified.

## Android 13 view checks

An offscreen Android 13 test harness loaded the signed 1.4 APK’s Views at 1.5 density using sample reading history. It rendered the daily award and day 15 milestone in their final static states. Home and Library checks passed for empty, small, portrait and landscape layouts and shelves of up to 150 entries. The harness exercised cover and tab callbacks, scrolling and sharing controls. Some small screens scroll vertically. These tests do not cover real-time animation, foreground timers or installation over an existing library.
