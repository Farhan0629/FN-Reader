# FN Reader 1.5 verification

The Android release is 3,543,766 bytes. SHA-256 of the signed APK is `ea276620dd05a007e3daca4a2d6ada8d077c7e95471422376c8b83939caa7dbb`.

## Package and upgrades

- Application ID `app.fnreader.app`, version code 6, minimum API 26, target API 34. No Android permissions requested.
- APK v2 and v3 signatures, ZIP integrity, asset comparisons and four-byte alignment passed. The public certificate SHA-256 matches 1.4 (`509aab75d6ee3bb5eeacc2def82a2c09497ff39bc924ccd731ed9f487e2c8189`). Install as an update, leaving existing app data in place.
- Local test books and signing credentials are excluded. The bundled four-page demo, fonts, cabinet and 400 streak letters remain available offline.

## PDF checks

- Compared output of the Kotlin text extractor running in a host harness against PyMuPDF page by page. After Unicode normalization, whitespace normalization and joining spaces after hyphens, the text matched on all 125 pages of The Alchemist (42,678 words) and 286 pages of Verity (86,728 words), including blank pages. This checks word boundaries against a second extractor. It does not establish the accuracy of the embedded text itself.
- The artwork check used source image locations and rendered page pixels. Across The Alchemist, 76 of 85 image occurrences were covered by inline crops. The remaining nine belonged to pages 1, 2, 12, 13, 42, 122, 123 and 124, which kept the page layout in Fit. Nearby images can share a crop.
- The Android 13 offscreen harness loaded the signed APK. On page 15 of The Alchemist the separator and illustration appeared in order on two portrait screens or four landscape screens. The page index remained 15. Other checks included plain text, multiple figures, artwork overlapping text, a chapter graphic in Verity, and converting older text offsets.
- The included Flow.pdf test covers a thin rule, vector art, a raster image after prose, individually positioned words and multi-column fallback. See make_flow.py to regenerate it. The device instrumentation sources compiled.

## Regression checks

- Host tests passed 576 shelf layouts from 0 to 5,000 entries. This measures geometry only.
- Streak checks passed for mixed books, duplicate locations, day changes, restart, milestones, 400 distinct rewards across 19 breaks and 1,001 consecutive goal days.
- Eleven Android 13 offscreen UI cases passed. The four-cover Library and single-book Home were pixel-identical before and after three redraws. Checks included empty and populated shelves, portrait and landscape, scrolling to the final entry in a 150-book library, opening a cover, management, tab and share callbacks.
- Android 13 reading checks passed for Original, Fit and Book, tall pages, scans, zoom, font changes, source page anchors, previous settings and EPUB chapter order, navigation and reflow.

## Limits

The Android checks used the release code in a test process with sample records. An in-place upgrade on physical hardware, the full installed instrumentation suite, and performance on a phone were not verified. Keep the old installation and choose Update. If a device asks for removal, cancel. Check an older bookmark, the current PDF page and reading history after installing.

Complex artwork, broken font encodings, scans without a text layer and unconventional layouts can still require Fit or Original. There is no OCR. The source ZIP excludes the private signing key. Use your existing signing setup for future updates.
