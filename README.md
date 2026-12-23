# Interlude: Offline Dictionary

A calm, fully offline English dictionary for Android, built with Jetpack Compose
and Material 3 Expressive. No account, no ads, no tracking, and no network needed
to look a word up.

## Screenshots

| Home | A definition | Search | Lists | A book's word list | Define from any app |
|---|---|---|---|---|---|
| <img src="docs/screenshots/light/home.png" alt="Home (light theme)" width="140"> | <img src="docs/screenshots/light/definition.png" alt="A definition (light theme)" width="140"> | <img src="docs/screenshots/light/search.png" alt="Search (light theme)" width="140"> | <img src="docs/screenshots/light/lists.png" alt="Lists (light theme)" width="140"> | <img src="docs/screenshots/light/book-list.png" alt="A book's word list (light theme)" width="140"> | <img src="docs/screenshots/light/define-anywhere.png" alt="Define from any app (light theme)" width="140"> |
| <img src="docs/screenshots/dark/home.png" alt="Home (dark theme)" width="140"> | <img src="docs/screenshots/dark/definition.png" alt="A definition (dark theme)" width="140"> | <img src="docs/screenshots/dark/search.png" alt="Search (dark theme)" width="140"> | <img src="docs/screenshots/dark/lists.png" alt="Lists (dark theme)" width="140"> | <img src="docs/screenshots/dark/book-list.png" alt="A book's word list (dark theme)" width="140"> | <img src="docs/screenshots/dark/define-anywhere.png" alt="Define from any app (dark theme)" width="140"> |

On unfolded foldables and tablets, a word opens beside your search and lists:

<img src="docs/screenshots/light/foldable.png" alt="Two panes on an unfolded foldable (light theme)" width="420"> <img src="docs/screenshots/dark/foldable.png" alt="Two panes on an unfolded foldable (dark theme)" width="420">

Interlude takes its colours from your wallpaper (Material You). These screenshots use Android's Vibrant style with a blue seed colour.

## Features

- **Over 150,000 entries** from Open English WordNet, stored on the device.
- **Forgiving search:** "went" finds *go*, "mice" finds *mouse*, and a misspelling
  gets a few "Did you mean" suggestions.
- **Pronunciation guides** (approximate US respellings from CMUdict) and spoken
  pronunciation through the phone's own text-to-speech engine.
- **Thesaurus:** synonyms and antonyms under each meaning, each one a tap away.
- **Tappable definitions:** tap any word in a definition to look it up, and long
  press Back to jump along the trail of words you followed.
- **Define from any app:** select text anywhere and choose *Define*, or share text
  to Interlude, to see its meaning in a sheet over the app you're in.
- **Saved words and lists:** keep a list for each book you're reading, with its
  title and author, and give every list its own colour theme. Sort a list by newest,
  oldest or A to Z, and filter a long one.
- **Review:** words you save come back as quick recall cards, spaced out over
  days, then weeks, then months, so they stick. A Review tile appears on the Lists page when
  words are due.
- **Back up and restore:** Settings (the cog) exports your lists, saved
  words and review progress to a file, and imports them on another install or phone. Importing only
  adds: it merges into lists you already have and never removes anything.
- **Reading mode** for looking up words one after another while you read.

The only network use is an optional button that opens a web search for a word in
your browser. It appears only while the phone is online.

## Installing

Download the APK from the [latest release](https://github.com/farisalhi/interlude/releases/latest)
and open it on your phone (Android 8.0 or newer). You may need to allow installs
from your browser or file manager.

Every release is signed with the same key. To check that an APK really comes from
this project, compare its signing certificate with this SHA-256 fingerprint:

```
79:F9:87:AE:FF:C1:8F:48:54:51:C9:80:0C:3A:A7:C1:6C:BD:F8:3E:05:69:62:C2:C8:A5:06:B5:FC:0E:3A:A8
```

For example, with the Android SDK's `apksigner verify --print-certs interlude-1.0.0.apk`,
or `keytool -printcert -jarfile interlude-1.0.0.apk`.

## Building

Requirements:

- Android Studio (or the Android SDK command-line tools) with JDK 17 or newer
- Python 3 on your `PATH`. The build uses it to generate the dictionary database.
  Set the `PYTHON` environment variable to use a different interpreter.

```bash
./gradlew assembleDebug
```

Debug builds install as **Interlude Debug** (`com.farisalhi.interlude.debug`), next to
the released app and with their own data, so you can test without touching your
real lists. `./gradlew installLocalRelease` installs a minified build of the same
test app.

The dictionary database (`dictionary.db`, about 65 MB) isn't stored in the
repository. The `buildDictionary` Gradle task builds it from the source data in
[`data/`](data) using [`tools/build_dictionary.py`](tools/build_dictionary.py),
and it reruns only when that data or the scripts change.

### Release builds

`./gradlew bundleRelease` produces a minified Android App Bundle. To sign it, copy
[`keystore.properties.example`](keystore.properties.example) to
`keystore.properties` and fill in your own upload key, or set the
`UPLOAD_STORE_FILE`, `UPLOAD_STORE_PASSWORD`, `UPLOAD_KEY_ALIAS` and
`UPLOAD_KEY_PASSWORD` environment variables. Without either, release builds are
left unsigned.

## Dictionary data

- **Open English WordNet 2025+**, derived from Princeton WordNet, licensed under
  [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
  Source: <https://en-word.net/>
- **CMUdict** (Carnegie Mellon University Pronouncing Dictionary), under a BSD-style
  license. Source: <https://github.com/cmusphinx/cmudict>

The full notices are in [`app/src/main/assets`](app/src/main/assets) and inside the
app under *Licenses and attribution*. Interlude is an independent project and is
not affiliated with Princeton University, the Open English WordNet community or
Carnegie Mellon University.

## Privacy

Interlude collects no data. Your searches, saved words and lists stay on your
device, and nothing is sent anywhere.

## License

Interlude is free software, licensed under the
[GNU General Public License v3.0 or later](LICENSE). You may use, study, change
and share it, and any version you distribute must also be released under the GPL
with its full source code.

### Name and icon

The GPL covers the code, not the Interlude name or app icon. If you publish a
modified version, give it a different name and icon so people don't mistake it
for the official app. Forks for personal use, or ones you contribute back here,
don't need to change anything.
