# FN Reader 1.6 verification

APK SHA-256 is `f835d09a06ad9ee6619d7fa9b5d88f35fe2d23b99daa17149dfe111308db1573`. Release size is 3,551,958 bytes. Android application ID `app.fnreader.app`, versionCode 7, minimum SDK 26, target SDK 34. The signed APK passed ZIP integrity, four-byte alignment and v2/v3 signing checks. It requests no Android permissions. The signer matches 1.5. Public certificate SHA-256 is `509aab75d6ee3bb5eeacc2def82a2c09497ff39bc924ccd731ed9f487e2c8189`.

## Host document tests

Ran the release Kotlin text extraction logic with PDFBox Android on a JVM with Android geometry and resource substitutes. For all 818 source pages across three supplied editions, the text matched an independent PyMuPDF extraction after normalizing Unicode, whitespace and spaces following hyphens. The 1.5 normalized text for the two previously tested titles was unchanged. No test novel is included.

| Edition | Source pages | Pages with text | Pages eligible for type comparison | Pages with italic runs (excluding bold italic) |
| --- | ---: | ---: | ---: | ---: |
| The Girl with the Dragon Tattoo | 407 | 403 | 402 | 235 |
| Verity | 286 | 282 | 281 | 222 |
| The Alchemist | 125 | 119 | 118 | 24 |

Compared bold and italic classifications on alphabetic characters in 801 pages where type metadata was produced. They agreed with the independent PDF font flags throughout the first and third titles. Two pages of Verity contained 55 letters marked as regular by the comparison tool that FN Reader treated as italic. Inspection of the Cardo-Regular text matrix confirmed a slant applied to the regular face. This check measures classification, not exact font reproduction or visual correctness on every page.

Page 16 of the 407-page upload produced a centred title block, scaled capitals, a bold title and an italic quotation. Page 17 produced two centred heading lines, a bold date, five italic ranges and body indents. The Type.pdf test fixture covers bold, italic, both together, monospace, indentation, size contrast and centred and right-aligned passages. The instrumentation test sources compiled.

## Android layout checks

An offscreen Android 13 emulator harness loaded the signed APK and exercised Book mode on the actual 407-page upload. Pages 16 and 17 passed centred placement, style, forward and reverse pagination, original page index, landscape Night mode and larger text anchor checks. Inspected renders in 691 × 1475 portrait with 19-unit serif text and 840 × 375 landscape with 18-unit justified sans text. The preview uses the first portrait screen of page 16 followed by two consecutive screens of page 17.

Host checks passed 576 shelf geometries covering up to 5,000 positions and the streak regression tests covering 400 distinct rewards, restarts, mixed books, repeated locations, day changes and 1,001 consecutive qualifying days.

Other offscreen checks passed for Verity page 15 with its chapter graphic and italics, The Alchemist artwork and Fit fallback, synthetic Flow.pdf cases, older offsets and settings, Original, Fit, zoom, font changes, contents, and EPUB reflow and navigation.

## Limits

These are extraction comparisons and offscreen Android checks. The full installed instrumentation suite, update over a real user library and performance on a physical phone were not tested. Scans, outlined text, missing font information, mixed columns and unconventional layouts can still require Original or Fit. Typeface matching, weight, skew and alignment are approximations. The original document and its source page numbering remain intact.
