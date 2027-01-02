# English Look Up for FN Reader

The unchanged 1.7 data is stored as `app/lexicon.zip` in the repository. Gradle runs `unpackLexicon` before building. The APK contains the original individual blocks in `assets/lexicon/`. The app never has to unpack this ZIP on your phone.

The English dictionary is built into the Android release. The packaged data is sufficient to build and run the app. No dictionary download, API key, sign-in, first-run unpacking or connection is required.

## Reading and privacy

Long-press selectable text and release to open the selection sheet. Drag before releasing for a phrase. Tap **Look Up**. Two senses are shown initially and **More meanings** expands the list. Close the sheet to return to the page. **Search → Dictionary · Saved words** opens a manual search or uses the search text already typed. This also works for image-only pages. Search terms can be up to 160 UTF-16 code units. The feature does not perform OCR.

Only words explicitly saved are stored by the dictionary. The app uses private SharedPreferences named saved_dictionary_words, shared by all books, keyed by lowercase headword. Tap **Saved ✓** to remove a word. App removal or clearing storage can delete this list along with reading data. The project and key backup do not contain phone data.

- **Listen** asks Android speech synthesis for an installed English voice marked as offline, preferring US English. The engine receives the headword on request. Accuracy, availability and voice configuration depend on the device.
- **Translate** sends the selected term to Android's translation action, with a read-only process-text chooser as fallback. A compatible translator and any desired offline language packs are separate. Check your chosen app's network settings.
- **Wikipedia** passes the selected term to an external handler for an English Wikipedia search. This needs internet. Neither action sends an entire page or book. The reader itself has no internet permission.

## Coverage and implementation

The release contains 147,398 headwords and phrases with 117,780 shared senses, 35,568 approximate US pronunciation guides and 151,464 index keys including aliases. Several words may share one meaning. Examples and similar terms depend on the entry. The dictionary does not select a sense from the story context. WordNet is a historical lexical database. Modern slang, names, invented terms, dialects and some forms may be absent. Try a shorter phrase or the base form. Automatic root guesses and stress marks can be imperfect.

Reader.kt connects search and selection to Lookup.kt. LeafView.kt maps touch positions through PDF zoom. MainActivity owns the lazy Lexicon. Lookup.kt manages the reading sheet, saved list, speech lifecycle, external actions and stale request checks. Lexicon.kt normalizes punctuation and case, looks up exact forms, exceptions and variants, and resolves shared senses. Files are read on the worker thread. The index points to independently compressed blocks of 256 rows, cached in an LRU of at most 12 blocks. The .bin suffix keeps Android packaging from rewriting gzip names. Never put generated blocks in the test assets alone.

## Regenerating the bundled data

This step is optional for normal app development. Run it from FNReader with Python 3.11 and the standard library in a clean working copy. Preserve notices in NOTICE.txt and app/src/main/assets/licenses. The project contains the processed dictionary and the conversion tool. Obtain these upstream inputs for a fresh conversion.

| Input in a separate directory | Source | SHA-256 used for 1.7 |
| --- | --- | --- |
| full.tgz | https://wordnetcode.princeton.edu/3.0/WordNet-3.0.tar.gz | 640db279c949a88f61f851dd54ebbb22d003f8b90b85267042ef85a3781d3a52 |
| cmu.dict | https://raw.githubusercontent.com/cmusphinx/cmudict/master/cmudict.dict | 81917843c7f44ce2b094ac63873c2c7a4cf802040792c455ba3ca406891c3d22 |
| cmu.LICENSE | https://raw.githubusercontent.com/cmusphinx/cmudict/master/LICENSE | bd4ce8e44170a5f9f481310ca85c51de3c4f851a65e679b40e603b143bd3542a |

Extract WordNet-3.0/dict and WordNet-3.0/LICENSE from full.tgz under the input directory. CMUdict master may change. Compare checksums before rebuilding. The following replaces generated data, so review changes before shipping.

```sh
mkdir -p app/build/rebuilt/licenses
python3 tools/build_dictionary.py /path/to/inputs app/build/rebuilt
cp app/build/rebuilt/licenses/*.txt app/src/main/assets/licenses/
(cd app/build/rebuilt && zip -qX0 ../lexicon.zip lexicon/*)
mv app/build/lexicon.zip app/lexicon.zip
./gradlew :app:unpackLexicon
kotlinc app/src/main/kotlin/app/fnreader/app/Lexicon.kt qa/host/LexiconTest.kt -include-runtime -d /tmp/lexicon-tests.jar
java -jar /tmp/lexicon-tests.jar app/build/generated/dictionaryAssets/lexicon
```

The converter transforms Princeton WordNet 3.0 glosses, examples, synonym groups and inflection data, adds original common vocabulary in tools/common.tsv, and converts CMUdict sounds to broad IPA-style guides. The corresponding licenses are WordNet-3.0.txt and CMUdict.txt in assets/licenses. No Apple dictionary data or proprietary service is used. Check qa/RESULTS.md for tested behavior and open device checks.
