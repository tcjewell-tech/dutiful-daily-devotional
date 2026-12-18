# Android architecture

Technical reference for the Android app in `android/`. The product design, content model and privacy goals are in [2026-11-01-dutiful-daily-devotional-design.md](2026-11-01-dutiful-daily-devotional-design.md); this document covers how the Android app meets them.

## 1. Principles

- **Offline by construction.** The app requests no permissions, so the system gives it no network access. There is no networking code, WebView or third-party SDK to remove.
- **Private data stays on the device.** Favorites and notes are never backed up, transferred, or shown outside the app. Note text is encrypted at rest.
- **Nothing faith-identifying by default outside the app.** The launcher icon, app label, widget name, widget picker preview and the discreet widget carry no tradition, passage or reference.
- **One copy of the content.** The Android app reads the same JSON files as the iPhone app.
- **Small dependency set.** Jetpack Compose, Material 3, AndroidX core, lifecycle and coroutines. No database, image, navigation or dependency-injection library.

## 2. Project layout

```
android/
  settings.gradle.kts, build.gradle.kts     one Gradle module, :app
  app/build.gradle.kts                      SDK levels, dependencies, release shrinking, content assets
  app/proguard-rules.pro                    R8 rules for the release build
  app/src/main/AndroidManifest.xml          no <uses-permission>; activity and widget receiver
  app/src/main/java/com/example/dutifuldailydevotional/
  app/src/main/res/                         icon, themes, strings, colors, widget layouts
  app/src/test/                             unit tests (run on the build machine)
  app/src/androidTest/                      device tests (compiled in CI)
scripts/android-build.ps1, android-build.sh local build with the CI checks
.github/workflows/android.yml               CI
```

| Setting | Value |
|---|---|
| Application ID and namespace | `com.example.dutifuldailydevotional` (placeholder, see section 9) |
| `minSdk` | 26 (Android 8.0) |
| `compileSdk` / `targetSdk` | 37 |
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| Build | Gradle wrapper, Android Gradle Plugin with built-in Kotlin; needs Java 17 to 25 |

### Shared content

`app/build.gradle.kts` adds two folders from the iOS side as asset directories:

| Folder in the repository | Path inside the app's assets | Holds |
|---|---|---|
| `Shared/Resources` | `Devotionals/<tradition>.json` | daily entries |
| `DutifulDailyDevotional/Resources/Texts` | `<source>/<work>.json` | full chapters, surahs and sections |

Nothing is copied. An entry edited for iOS is in the next Android build. The rule that picks the day's entry is tested on both platforms against `Shared/TestFixtures/day_selection_cases.json`, so both apps show the same entry on the same date.

## 3. Packages

All code is under `com.example.dutifuldailydevotional`.

| Package | Responsibility |
|---|---|
| `model` | Plain data: `Tradition`, `Devotional`, `FavoriteRecord`, source references and text models, `AppPreferences` (tradition, discreet widget, theme mode, dynamic color, reading font, text size, screen privacy), deep links. No Android framework types. |
| `data.content` | Reads and parses the bundled JSON, caches parsed catalogs and a bounded division LRU cache, and selects the entry for a date. |
| `data.storage` | Private data. An encrypted SQLite database (`user_data.db`) for favorites and notes, `AndroidKeyStore` AES-GCM cipher, and the preferences store. |
| `data.time` | Lifecycle-aware observer watching for local midnight, clock changes, and time zone changes while the app is visible. |
| `widget` | Pure JVM-testable widget state mapper (`WidgetContentMapper`) deciding layout and discreet redaction. |
| `ui` | `AppViewModel` and `AppDependencies` coordinating repositories, debounced note saves, and widget updates. |
| `ui.navigation` | Type-safe pushed routes saved across rotation and process death, deep link handling, and adaptive bottom bar / navigation rail shell. |
| `ui.screens` | Compose screens: Onboarding, Today, Devotional Detail, Study, Archive, Favorites, Settings, Need to talk?, and Sources & Privacy. |
| `ui.theme` | `DutifulTheme`, color schemes, and reading typography (section 5). |
| root package | `MainActivity` and `DevotionalWidget` (kept in the root package so launcher widgets survive app updates). |

Dependencies point one way: `ui` and `widget` depend on `data` and `model`; `data` depends on `model`; `model` depends on nothing. `ui.theme` reads `ThemeMode`, `ReadingFont`, and `ReadingTextSize` from `model` so `MainActivity` passes the preferences directly.

## 4. Offline and OPSEC model

### 4.1 No permissions, checked three ways

1. **Manifest.** `AndroidManifest.xml` has no `<uses-permission>`. Without `INTERNET` the system refuses every socket the process tries to open.
2. **Source guard.** CI and the local scripts search `.kt`, `.java` and `.xml` under `android/app/src/main` for `java.net`, `javax.net`, `Http(s)URLConnection`, `okhttp`, `retrofit`, `ktor`, `volley`, `WebView`, `android.webkit`, `Socket`, `DatagramChannel`, `DownloadManager`, `ConnectivityManager`, `HttpEngine`, `Cronet`, `androidx.browser`, `CustomTabs`, and any `http://` or `https://` address. The only exemption is exact `xmlns:` declarations for standard Android XML schemas (`http://schemas.android.com/apk/res/android`, `apk/res-auto`, `tools`, `aapt`). The search ignores case.
3. **Built-app guard.** After the build, `aapt2 dump permissions` runs on the debug APK and the release APK. Any `uses-permission` or `uses-implied-permission` fails the build, `INTERNET` and `ACCESS_NETWORK_STATE` included. This catches a permission merged in from a library's manifest, which the source guard cannot see. One entry is allowed: `<applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` scoped strictly to the APK's own package name, a private permission AndroidX defines for the app's own broadcast receivers. It grants access to nothing.

Consequences for the code: links to phone numbers use the dialer (`ACTION_DIAL`, which needs no permission, and the user places the call); sharing uses the system share sheet; alarms, if used, must be inexact, because exact alarms need a permission.

### 4.2 Private data at rest

| Data | Where | Protection |
|---|---|---|
| Note text | SQLite database in app-private storage | AES-256-GCM, a fresh IV for each save, key in the Android Keystore |
| Favorites (entry ids and dates) | Same database | App-private storage; not encrypted |
| Settings, including the chosen tradition | App-private preferences | App-private storage; not encrypted |

- **Key.** A 256-bit AES key is generated inside the `AndroidKeyStore` provider on first use and never leaves it; the app can ask the Keystore to encrypt and decrypt, but cannot read the key. On devices with hardware-backed keys, neither can someone with a copy of the app's files.
- **Cipher.** `AES/GCM/NoPadding` with a 128-bit tag and the entry's `devotionalId` bound as Additional Authenticated Data (AAD), so a note that was altered or moved between rows fails to decrypt instead of showing changed text.
- **Deletion.** The database turns on `PRAGMA secure_delete = ON`, runs `PRAGMA wal_checkpoint(TRUNCATE)` after individual deletes so zeroed pages are flushed out of WAL frames, and **Clear all private data** additionally runs `VACUUM`, re-checkpoints/truncates the WAL, and deletes the Android Keystore key alias so any flash remnants become cryptographically unreadable.
- **Resilience.** Durable deletes (`setFavorite(..., false)`, `setNote(..., "")`) are always attempted against SQLite even if an earlier error triggered `isUsingInMemoryFallback`, and favorites continue persisting to SQLite even if the Keystore is unavailable. Any edits made during a transient outage stay tracked as dirty until flushed durably on a subsequent successful write or cleared via **Clear all private data**, so the fallback warning never hides unpersisted edits. A single corrupted note row fails closed as empty without disabling persistence for the session.
- **Backup and transfer.** `android:allowBackup="false"` and `res/xml/data_extraction_rules.xml` exclude every storage domain from cloud backup and device-to-device transfer. A Keystore key cannot be restored on another device in any case, so a backed-up note could never be read there.

What this does not protect against: someone using the unlocked phone, or a rooted device running code as the app. Favorites and the chosen tradition are readable to anyone who can read the app's private files; on a non-rooted phone nobody else can.

### 4.3 On screen

- **Screen privacy** (off by default) sets `FLAG_SECURE` on the activity window: the Recents card is blank, and screenshots and screen recording are blocked.
- **Discreet widget** (on by default) limits every widget to "Today" and the theme (section 6).
- The widget never shows notes or favorites. The widget provider reads only the chosen tradition and the discreet setting.
- The launcher label is "Dutiful Devotional", the widget is named "Daily Reflection", and the widget picker preview is a fixed sample.

## 5. Theme and reading typography

`ui/theme` holds three files.

**`Color.kt`** defines two Material 3 color schemes:

| | Light: warm parchment | Dark: calm night |
|---|---|---|
| Surface | cream `#FBF6EC` | slate-charcoal `#171A1D` |
| Text | warm charcoal `#2B2722` | warm ivory `#EDE6D8` |
| Primary | brass `#6B4F1D` | soft amber `#E2C481` |
| Secondary | slate `#4B5B66` | sage `#A9C7B1` |
| Tertiary | sage `#466050` | slate blue `#B4C7D6` |

Every text color has at least 4.5:1 contrast on every surface tone of its scheme (WCAG AA), and outlines have at least 3:1. All the surface-container tones are set, so bars and cards stay in the parchment or slate family instead of falling back to Material's purple baseline. If a color changes, recheck its contrast.

**`Type.kt`** has `dutifulTypography(serifReading, textScale)`. The reading styles (`headline*`, `title*` and `bodyLarge`) take the chosen font family (system serif or sans-serif) and are multiplied by `textScale`. Labels and the smaller body styles stay sans-serif at their normal size, so navigation bars and buttons keep their layout at the largest reading size. Sizes stay in `sp`, so the system font size setting multiplies on top of the in-app text size. `textScale` is clamped to 0.85–1.5; the four in-app sizes are 0.9, 1.0, 1.15 and 1.3.

**`Theme.kt`** has `DutifulTheme(themeMode, useDynamicColor, readingFont, readingTextSize)`:

- `themeMode` is `ThemeMode.SYSTEM`, `LIGHT` or `DARK`.
- With `useDynamicColor` on and Android 12 or later, the scheme comes from the wallpaper (`dynamicLightColorScheme` / `dynamicDarkColorScheme`), memoized across recompositions. Otherwise, and always on Android 8 to 11, the app's own scheme is used.

**Window themes** (`res/values/themes.xml`, `res/values-night/themes.xml`): `Theme.DutifulDailyDevotional` gives the launch window the same background as the Compose surface, with transparent system bars for edge-to-edge drawing. `Theme.DutifulDailyDevotional.Splash` inherits `Theme.SplashScreen.IconBackground`, uses a dark icon backdrop in light mode for high foreground contrast, and hands off to `Theme.DutifulDailyDevotional`. The XML colors in `res/values/colors.xml` and `res/values-night/colors.xml` repeat the surface colors from `Color.kt`; keep the two in step, or the first frame flashes.

## 6. Widget

One widget provider, three layouts, chosen by the widget's size and the discreet setting:

| Layout | When | Shows |
|---|---|---|
| `widget_devotional_small` | about 2x2 cells | "Today", theme, reference |
| `widget_devotional_medium` | 4x2 cells and larger | "Today", theme, the start of the passage, reference |
| `widget_devotional_discreet` | any size, when **Discreet widget** is on | "Today" and the theme only |
| `widget_devotional_preview` | widget picker, Android 12+ | a fixed sample in the discreet style |

- **View ids are a contract.** Every layout uses `widget_root` (tap target that opens the app) and `widget_theme`; `widget_reference` and `widget_passage` exist only in the layouts that show them. The discreet layout has no reference or passage view at all, so a mistake in the provider cannot make it show them.
- **Sizes.** `res/xml/devotional_widget_info.xml` sets a 2x2 target size, lets the user resize both ways up to 530dp x 300dp, and allows the lock screen (`keyguard`) on devices that support lock screen widgets.
- **Before a tradition is chosen**, wide widgets show a neutral title plus "Open the app to choose a tradition.", while compact widgets omit the title so the prompt fits cleanly in the discreet layout.
- **Refresh.** Widget broadcasts (`onUpdate`, `onAppWidgetOptionsChanged`, and time/date actions) offload via `goAsync()` onto `Dispatchers.IO`, reuse the process-wide cached `AssetContentRepository`, and schedule an inexact non-waking `AlarmManager.set(AlarmManager.RTC, ...)` explicit broadcast (`<packageName>.action.MIDNIGHT_REFRESH`) cancelled cleanly in `onDisabled`. The 30-minute `updatePeriodMillis` remains as a fallback.
- **Colors.** `drawable/widget_background.xml` and the `widget_*` colors have night variants, so the widget follows the system light or dark mode. It does not follow the in-app theme mode, because a widget is drawn by the launcher.

## 7. Launcher icon

An adaptive icon (`res/mipmap/ic_launcher.xml` and `ic_launcher_round.xml`) made of three vector drawables:

- `ic_launcher_background`: a slate sky before dawn with a soft glow at the horizon.
- `ic_launcher_foreground`: a sun rising over an open book, with rays laid out like compass points.
- `ic_launcher_monochrome`: the same shapes in one color, which Android 13 and later tint for themed icons.

All artwork is inside the 66dp safe circle of the 108dp canvas, so no launcher mask crops it. The icon uses no military seal, insignia or branch logo, and no symbol of any one faith. Because `minSdk` is 26, no bitmap fallback icons are needed.

## 8. Build variants, R8 and CI

- **Debug** is unshrunk and debuggable. CI uploads it as an artifact and, on `main`, to Appetize when the `APPETIZE_API_TOKEN` secret is set (`APPETIZE_ANDROID_PUBLIC_KEY` keeps the link stable).
- **Release** runs R8 with code shrinking, optimization and resource shrinking. Catalog JSON is parsed field by field with `org.json`, and full source texts are streamed with `android.util.JsonReader` (skipping non-matching divisions so large works like `Letters.json` parse with minimal allocation), not by reflection, so no keep rules are needed for the app's classes; add one to `proguard-rules.pro` only if reflection is introduced. The release APK built without a signing configuration is `app-release-unsigned.apk`.
- R8 changes what is in the APK, so CI builds the release variant and runs the permission check on it, not only on debug.

`.github/workflows/android.yml`:

1. `changes`: on a pull request, the build runs only if the PR touches `android/`, `scripts/`, `Shared/Resources/`, `Shared/TestFixtures/`, `DutifulDailyDevotional/Resources/Texts/` or the workflow file. Pushes to `main` and manual runs always build. A newer run on the same PR cancels the older one.
2. `build-and-test`: text check (`scripts/check_texts.py`), source guard, Java 21 with the Gradle cache, then `./gradlew testDebugUnitTest compileDebugAndroidTestKotlin lintDebug assembleDebug assembleRelease`, then the built-app guard on both APKs.

The two guards are the `guard` and `permissions` steps of `scripts/android-build.sh`, so CI and a local build apply the same rules. `scripts/android-build.ps1` is the Windows version; a change to a guard has to be made in both files.

Device tests in `app/src/androidTest` are compiled in CI but not run there. Run them from Android Studio or with `./gradlew connectedDebugAndroidTest` and a device or emulator attached.

## 9. Play Store release checklist

Identity and signing:

- [ ] Replace `com.example.dutifuldailydevotional` in `namespace`, `applicationId` and the Kotlin package. The application ID is permanent once uploaded.
- [ ] Create an upload key and enroll in Play App Signing. Keep the keystore and its passwords out of the repository (`*.jks` and `*.keystore` are already ignored); supply them to the build from the environment or a local, untracked properties file.
- [ ] Add a release `signingConfig` and build an app bundle: `./gradlew bundleRelease`.
- [ ] Raise `versionCode` for every upload; set `versionName`.

Verification on the release build:

- [ ] `scripts/android-build.ps1` or `scripts/android-build.sh` ends with `Neither APK requests a permission.`
- [ ] Install the release build on a phone in airplane mode: first launch, tradition picker, Today, Study, a note saved and read back, Archive search, Favorites, the widget in each size and in discreet mode.
- [ ] Device tests pass (`connectedDebugAndroidTest`).
- [ ] Light, dark and wallpaper colors; the largest text size with the largest system font size; TalkBack on the main screens.
- [ ] A phone, a tablet or foldable, and Android 8 if a device or emulator is available.

Content and store listing:

- [ ] Every entry is signed off in [`docs/CONTENT_REVIEW.md`](../CONTENT_REVIEW.md).
- [ ] Public-domain status of each source text is confirmed for every country the app is offered in.
- [ ] Data safety form: no data collected, no data shared. This is true only while the permission check passes.
- [ ] Content rating questionnaire, target audience (adults), and a privacy policy URL. The policy can state that the app has no network access and collects nothing.
- [ ] Store listing, screenshots and feature graphic use no military seal, insignia or branch logo.
- [ ] The **Need to talk?** screen names the Military/Veterans Crisis Line (988, then 1; text 838255). Recheck the numbers before each release.

## 10. Differences from the iPhone app

| | iPhone | Android |
|---|---|---|
| Lock screen | Lock screen widget with a discreet setting | Lock screen widgets only on devices that support them; the same widget is used, and **Discreet widget** applies to it |
| Note storage | SwiftData in the app container | SQLite, note text encrypted with a Keystore key |
| Settings shared with the widget | App Group | Same process and storage; no extra setup |
| Screen privacy | Not offered | Optional `FLAG_SECURE` |
| Colors | System light and dark | Light, dark or system; optional wallpaper colors |
