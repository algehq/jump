<div align="center">
  <img src="app/src/main/assets/jump_logo.png" alt="Jump Browser" width="420">
  <h1>Jump Browser</h1>
  <p><strong>A small Android browser built on the system WebView.</strong></p>
  <p>
    <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white">
    <img alt="Java 17" src="https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white">
    <img alt="APK under 1 MB" src="https://img.shields.io/badge/APK-%3C%201%20MB-E63B12?style=flat-square">
    <img alt="Version 0.8.0" src="https://img.shields.io/badge/version-0.8.0-111214?style=flat-square">
    <img alt="CI" src="https://github.com/mhs003/jump/actions/workflows/ci.yml/badge.svg?branch=master">
    <img alt="Release" src="https://github.com/mhs003/jump/actions/workflows/release.yml/badge.svg">
  </p>
</div>

Jump Browser is a compact browser with no bundled engine and no telemetry. It wraps the
system WebView in a native shell, keeps browsing data on the device, and ships as a
sub-megabyte APK.

The app is written in Java 17 against AndroidX primitives. The dependency list stays short:
Core, Fragment, RecyclerView, ViewPager2, WebKit, and ZXing core for QR decoding.

## Why Jump

- **Small.** Release builds are R8-minified and resource-shrunk to stay under 1 MB.
  Dependencies have to justify their bytes.
- **No tracking.** No analytics, accounts, ads, crash reporting, or background network
  calls. Page loads, search suggestions, and translation happen only on request.
- **Native UI.** Tabs, toolbars, dialogs, sheets, and settings are native views. Internal
  pages are generated locally and rendered by the same WebView.
- **On-device data.** Preferences live in `SharedPreferences`, structured data in SQLite,
  and bookmarks, history, downloads, saved pages, filters, and scripts stay on the device.
- **Consistent UI.** One palette, one icon family, predictable motion, and matched day/night
  chrome.

## Features

### Browsing

- Multi-tab WebView browser with genuinely lazy tabs (WebViews are created on first
  selection and hidden tabs are paused), session restore for normal and `jump://` internal
  tabs, and an exit cleanup option for tabs.
- Incognito mode converts open tabs to incognito, skips history recording, and prompts to
  keep or close tabs when leaving incognito.
- Four toolbar layouts: sandwich, toolbar on top, toolbar on bottom, and two-row toolbar.
- Context-aware address bar action: QR scan on the homepage, reload on pages, stop while
  loading.
- Native search and URL overlay with search engine picker, live suggestions, fill-in, and
  an expandable multi-line editor.
- Configurable long-press actions for Back, Forward, Home, Tab, and Menu buttons.
- Customizable homepage with logo style, logo text, search bar, background, favorites grid,
  and custom CSS.
- Reader mode (theme and confirmation options), find in page, view source, save page,
  print/PDF, translate, read aloud, full screen, orientation lock, text size, night
  filter, and game mode.
- Downloads manager with live in-place progress updates, search, category filters (All,
  Documents, Archives, APK, Images, Video, Audio, Others), date groups, per-item actions,
  and multi-select edit/delete.
- Per-site controls for desktop mode, JavaScript, ad blocking, images, and cookies.
- Internal pages are generated locally and addressed with `jump://` URLs:
  `jump://bookmarks`, `jump://history`, `jump://downloads`, `jump://saved`,
  `jump://resources`, `jump://log`, and `jump://source`.

### Privacy and tools

- ABP-style ad blocking with host rules (`||domain^`), wildcards, exceptions (`@@`), and
  cosmetic filters (`##`), plus built-in lists, user filters, per-site switches, a blocked
  counter, and a "Mark as ad" element picker.
- Do Not Track / Global Privacy Control signals, WebRTC disable option, third-party cookie
  policy, and HTTPS certificate warnings.
- User scripts with URL match patterns.
- QR scanner built on Camera2 and ZXing, with torch control.
- Clear-data dialog and a clear-data-on-exit checklist: Cache, Form data, History, Web
  storage, Cookies, App cache, and Tabs.

### Interface

- Day and night palettes with a restrained logo-derived orange accent (`#C43E18` light,
  `#E06B47` dark) applied to controls and selection only.
- Original vector icon set drawn on a 96-unit grid.
- Rounded dialogs, bottom sheets, and tab panel; circular toggle indicators; custom in-app
  toast overlay.
- Day mode keeps WebView `prefers-color-scheme` light even when the system is dark. Night
  mode uses WebView algorithmic darkening for light-only pages when the force-dark option
  is enabled.

## Project info

| | |
|---|---|
| Package | `dev.alge.jump` |
| Version | `0.8.0` — see [CHANGELOG.md](CHANGELOG.md) |
| SDK | minSdk 26, targetSdk 36 |
| Language | Java 17 |
| Runtime | System WebView |
| Release APK | under 1 MB |

## Build

The Android SDK location is read from `ANDROID_HOME`. Gradle's user home can be overridden
with `GRADLE_USER_HOME`.

```bash
# Debug build + install on the connected device + launch
./build.sh

# Debug APK only
./build.sh --no-install

# Release build (R8 minified, resources shrunk)
ANDROID_HOME=$HOME/.local/android/sdk GRADLE_USER_HOME=$HOME/.local/android/gradle-home \
  ./gradlew --no-daemon :app:assembleRelease
```

The release APK is written to `app/build/outputs/apk/release/app-release.apk`. Release builds
use the debug keystore by default so the APK is installable out of the box. A root
`keystore.properties` file (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) signs
release builds with a private key instead.

## Continuous integration and releases

- **CI** (`.github/workflows/ci.yml`) runs on pushes to `master`, pull requests, and manual
  dispatch. It checks that `app/build.gradle`, `JumpApp.VERSION`, and `CHANGELOG.md` agree,
  requires pushes to `master` to bump `versionCode` (commits starting with `ci(release):` or
  `docs(release):` are exempt), runs unit tests, builds the debug APK, and uploads it as the
  `Jump-debug` artifact.
- **Release** (`.github/workflows/release.yml`) runs on `vX.Y.Z` tags or manual dispatch
  with an existing tag. It verifies the tag matches the app version and changelog, runs
  tests, builds the R8-minified release APK, repacks it with zopfli and re-signs it, then
  publishes a GitHub Release with `Jump-<version>.apk`, `SHA256SUMS.txt`, and the matching
  `CHANGELOG.md` section as release notes.

Cut a release by bumping `versionCode`/`versionName` in `app/build.gradle`,
`JumpApp.VERSION`, and `CHANGELOG.md`, committing, then pushing a matching tag:

```bash
git tag v0.8.0
git push origin v0.8.0
```

Release signing reads four repository secrets: `RELEASE_KEYSTORE_BASE64`,
`RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD`. If
`RELEASE_KEYSTORE_BASE64` is unset the workflow warns and falls back to the debug key.

## Project layout

| Path | Contents |
|---|---|
| `app/src/main/java/dev/alge/jump/MainActivity.java` | Browser shell, chrome, overlays, intents, and bridge dispatch |
| `app/src/main/java/dev/alge/jump/BrowserTab.java` | Per-tab WebView, clients, request interception, and injection |
| `app/src/main/java/dev/alge/jump/HomePage.java` | Generated `about:home` page |
| `app/src/main/java/dev/alge/jump/InternalPages.java` | Generated `jump://` pages and error/404 pages |
| `app/src/main/java/dev/alge/jump/Features.java` | Menu actions and shared feature helpers |
| `app/src/main/java/dev/alge/jump/SettingsActivity.java` | Settings pages and search |
| `app/src/main/java/dev/alge/jump/` | Remaining browser, data, ad-block, and UI classes |
| `app/src/main/res/drawable/ic_*.xml` | Original vector icon set |
| `app/src/main/assets/jump_logo.png` | Compressed homepage banner logo embedded as a data URI |
| `.github/workflows/` | CI (debug APK) and Release (tagged release APK + GitHub Release) workflows |
| `scripts/repack_apk.py` | Zopfli APK repacker used by the release workflow |
| `docs/ARCHITECTURE.md` | Architecture and data-flow reference |
| `CHANGELOG.md` | Release history |
| `AGENTS.md` | Build, testing, and contribution conventions |

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the detailed architecture.
