# FN Reader 1.4.1 (versionCode 6) verification

## Changes
- Library covers without a bookmark were drawn with a leftover paint alpha and looked dim.
- PDF Book view: tab-as-space PDFs showed joined words; paragraphs are detected again.
- PDF Book view: drawings between or below lines of text are shown inline. In Night they sit
  on a parchment panel; very thin ornaments are tinted gilt instead.

## Checked
- Host test qa/host/PageTextTest.kt passed.
- A 125-page tab-spaced PDF kept the same extracted text length on every page, so saved
  character offsets still line up.
- GitHub Actions emulator (API 33): 10 of 10 instrumentation checks passed (debug build).
- Rendered screens for Paper, White and Night at four text sizes were inspected (synthetic fixture).
- Release APK against 1.4: same app ID, no permissions, identical assets, no classes missing.
  Signed with the original certificate (v2 and v3) and zipaligned.

## Not checked
- Installing over 1.4 and behaviour on a physical phone.
- The signed release APK itself has not been run; the emulator ran the debug build of the same source.

## Known limits
- Drawings with text wrapped around them are not found. No OCR.
- A page with more than six drawing regions shows none.
- Bookmark "saved" state is tied to the exact screen start, so a text size or mode change can allow a duplicate.
- If one page fails to render in Book view, the whole book switches to Fit.
- Library covers look plain after a cache clear until the book is reopened.
