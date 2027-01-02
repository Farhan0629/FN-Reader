# FN Reader 1.8 verification

## Signed update

The signed APK is 9,506,365 bytes. Its SHA-256 is `7d0bd422dd1d2e9f93fbce846f3683d2a96d388890b6043faa9d3b19b47a3b7f`. The application ID is `app.fnreader.app`, version code 9, minimum SDK 26 and target SDK 34.

- Verified the v2 and v3 signatures on the signed APK, four-byte alignment and ZIP integrity. The public signing certificate matches the original 1.7 APK. No Android permissions were added.
- Compared the manifest with 1.7, normalizing the placement of the SDK declaration. Only the version name and code changed. All 1,184 packaged assets and resources are byte-identical to the previous release.
- Compiled the distributed build directly with Kotlin 2.1.21, Android SDK 35, D8 and the original release signer. Independently built the Gradle release and debug instrumentation APK. Compared every bundled asset in the Gradle release with the signed build, including 1,054 dictionary files.
- Installed the supplied signed 1.7 release in an Android 9 x86_64 emulator. Loaded three synthetic library records with local sample files, a bookmark, a highlight, a partial daily goal, two previous goal days and a saved word. Opened the populated Home view in 1.7 and installed the signed 1.8 APK in place. The package manager retained the app data. After reopening, the three stored preference files compared byte for byte with the originals.

## Regression checks

- The host tests passed for dictionary lookup, 576 shelf geometries, 400 distinct streak notes, daily credit rules and a run of 1,001 days.
- On the signed 1.8 installation, long-pressed The Last Ferry on Home and marked it complete at page 2 of 4. The label showed 50% beside the status. Force-stopped and reopened the app, confirmed the gold seal with the bookmark ribbon, then undid completion from Library. Compared all three entries with the 1.7 records after marking and undoing. Only the completion flag changed. Saved words and reading days stayed byte-identical.
- Three Android 14 Robolectric UI tests passed. They cover marking and undoing from Home, Library and the Night reader, independent PDF and EPUB state, search indicators, activity recreation, and an undo action on a 320 dp screen. The preview combines rendered test screens with the bundled story cover and sample records.
- All 13 installed instrumentation groups passed on the Android 9 emulator. A separate test package used the same app DEX and assets, its own application ID and a disposable test signer. Checks covered completion compatibility, PDF rendering and pagination, EPUB navigation, saved marks, legacy settings, the shelf, sharing, streaks and offline definitions.

## Limits

These tests used sample files and synthetic records. The owner's physical phone and personal books were not accessed. Software emulation was slow enough for the activity launch wait to time out even though the app subsequently displayed and worked. No phone performance measurement was made. On shorter screens, Home retains its existing scroll behavior.
