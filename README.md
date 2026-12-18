# Dutiful Daily Devotional

An offline daily reflection app and widget for U.S. service members of Christian, Jewish, Muslim and Humanist traditions, for iPhone and Android. Neither app contains networking code or requests network access.

- Design: [docs/specs/2026-11-01-dutiful-daily-devotional-design.md](docs/specs/2026-11-01-dutiful-daily-devotional-design.md)
- Android architecture: [docs/specs/android-architecture.md](docs/specs/android-architecture.md)
- Build plan: [docs/plans/2026-11-17-dutiful-daily-devotional-mvp.md](docs/plans/2026-11-17-dutiful-daily-devotional-mvp.md)
- Content review status: [docs/CONTENT_REVIEW.md](docs/CONTENT_REVIEW.md)

## Two apps, one set of content

| | iPhone | Android |
|---|---|---|
| Code | `DutifulDailyDevotional/`, `DutifulDailyDevotionalWidget/`, `Shared/` | `android/` |
| Built with | Swift, SwiftUI, WidgetKit | Kotlin, Jetpack Compose, Material 3 |
| Oldest supported system | iOS 17 | Android 8.0 (API 26) |
| CI | `.github/workflows/ios.yml` | `.github/workflows/android.yml` |

The daily entries and the full source texts exist once, in the iOS folders, and both apps read the same files:

- `Shared/Resources/Devotionals/<tradition>.json`: the daily entries.
- `DutifulDailyDevotional/Resources/Texts/<source>/<work>.json`: the full chapters, surahs and sections for the Study view.

The Android build packages those two folders as app assets (`android/app/build.gradle.kts`), so nothing is copied or kept in step by hand. Both apps use the same rule to pick the day's entry, checked against the same cases in `Shared/TestFixtures/`, so both phones show the same reading on the same date.

## iPhone

The Xcode project is generated from `project.yml`; it is not committed.

**On a Mac** (Xcode 16 or later, iOS 17 SDK):

```bash
brew install xcodegen
xcodegen generate
open DutifulDailyDevotional.xcodeproj
```

**From Windows:** push the branch to GitHub. `.github/workflows/ios.yml` generates the project, refuses any networking code, builds, and runs the tests on a macOS runner.

### App Group and signing

The app and the widget share two settings (`selectedTradition`, `discreetLockScreen`) through the App Group `group.com.example.dutifuldailydevotional`. Before running on a device:

1. Replace `com.example` in `project.yml` with your own bundle ID prefix, in the bundle IDs and both App Group entries.
2. Set your development team in Xcode (Signing & Capabilities) for both targets, then check the App Group is ticked for both.

If the App Group is missing, the app still works but the widget keeps saying "Open the app to choose a tradition."

## Android

The Android app has the same screens as the iPhone app: tradition picker, Today, Study with a private note, Archive, Favorites, Settings, Need to talk?, and Sources & Privacy. It also has:

- **Encrypted private notes.** Notes and favorites are kept in a local SQLite database. Note text is encrypted with AES-256-GCM (bound per entry via AAD) using a key held in the Android Keystore, and deletes use `PRAGMA secure_delete = ON` with WAL checkpoint truncation (plus `VACUUM` and Keystore key deletion on **Clear all private data**). Nothing is backed up or transferred to a new phone.
- **No permissions.** The app requests none, so it cannot reach the network. CI inspects the debug and release APKs and fails if either requests one.
- **Screen privacy.** An optional setting hides the app in Recents and blocks screenshots.
- **Widgets that fit their size.** A small widget shows the theme and reference; a wide one adds the start of the passage. With **Discreet widget** on, every size shows only "Today" and the theme: no passage, reference or tradition. The widget is named "Daily Reflection" in the widget picker, and its picker preview is a fixed sample.
- **A new reading at midnight.** The app and the widget change to the next day's entry when the date changes, without being reopened.
- **Material 3 theme and reading type.** A warm parchment light theme and a slate dark theme, optional wallpaper colors (Android 12 and later), a serif or sans-serif reading font, and four text sizes that add to the system font size.
- **Tablets and foldables.** Wide screens get a navigation rail in place of the bottom bar.
- **Adaptive icon.** A sun rising over an open book, with a single-color version for themed icons (Android 13 and later). It uses no seal, insignia or religious symbol.

[docs/specs/android-architecture.md](docs/specs/android-architecture.md) explains how each of these is built.

### Building

Install [Android Studio](https://developer.android.com/studio); it brings the Java runtime and the Android SDK that the build needs. Then, from the repository folder, on Windows:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\android-build.ps1
```

On macOS or Linux:

```bash
scripts/android-build.sh
```

Either script finds Android Studio's Java (or any Java 17 to 25) and the Android SDK, then runs the same checks as CI:

1. `texts`: every devotional reference matches the bundled texts (skipped if Python is not installed).
2. `guard`: no networking code or web addresses in `android/app/src/main`.
3. `build`: unit tests, lint, and the debug and release APKs.
4. `permissions`: neither APK requests a permission.

A good run ends with `Neither APK requests a permission.` The debug app is then at `android/app/build/outputs/apk/debug/app-debug.apk`. To run only some steps, add their names to the end of the command, for example `guard permissions`.

You can also open the `android` folder in Android Studio and press Run.

### Before a Play Store release

- Replace the placeholder app ID `com.example.dutifuldailydevotional` (`namespace` and `applicationId` in `android/app/build.gradle.kts`, and the Kotlin package). It cannot be changed after the first upload.
- Add release signing. The release APK that CI builds is unsigned; keep the keystore and its passwords out of the repository.
- Raise `versionCode` for every upload.
- Finish the content review in [docs/CONTENT_REVIEW.md](docs/CONTENT_REVIEW.md).

The full checklist, including the Play Console forms, is in [docs/specs/android-architecture.md](docs/specs/android-architecture.md#9-play-store-release-checklist).

## Editing daily entries

Entries live in `Shared/Resources/Devotionals/<tradition>.json` (format in spec section 4.2). Rules:

- `day` runs 1…N with no gaps, and the same day has the same `theme` in all four files.
- `passageText` must be copied exactly from the source text, never retyped. The content tests check this against the bundled full texts once those exist.
- Every new or changed entry is listed in `docs/CONTENT_REVIEW.md` and stays draft until a reviewer from that tradition signs off.

## Full source texts

The Study view shows the whole chapter, surah or section from `DutifulDailyDevotional/Resources/Texts/<source>/<work>.json` (spec section 4.3). These files are generated once, on a computer with Python 3 and internet access, and committed; the app itself never downloads anything.

```
python -I scripts/build_texts.py      # downloads into scripts/downloads/, writes Texts/
python -I scripts/check_texts.py      # every devotional reference must match the texts
```

Sources: World English Bible from eBible.org (`eng-web` VPL, 66 books, no deuterocanon); JPS 1917 from Sefaria (Hebrew verse numbering; `I Samuel` is saved as `1 Samuel`, `Song of Songs` keeps that name); Pickthall from Tanzil, cross-checked word for word against a second copy; Long's Marcus Aurelius and Epictetus from Project Gutenberg (#15877, #10661, via the gutenberg.pglaf.org mirror); Gummere's Seneca from Wikisource, with its section numbers as verses. Run `check_texts.py` again after adding entries: a reference that does not resolve, or a `passageText` that differs from the source, fails it.

## Known limits

- iPhone and Android: if the private data store cannot open (for example, the device is full), or on Android if the Keystore is unavailable for notes, the app keeps running with a temporary in-memory store, and favorites or notes made in that fallback state are lost when the app quits.
- iPhone: there is no app icon yet.
- Android: lock screen widgets exist only on some devices (Android 16 tablets, and phones as makers add them). Where the lock screen can show the widget, turn on **Discreet widget**.
- Android: the widget picker preview needs Android 12 or later; older versions show the app icon there.
