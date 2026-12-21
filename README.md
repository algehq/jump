# Jump Browser

Jump is a lightweight, single-activity Android browser built as a faithful clone of the **Via browser**
(`mark.via.gp` 7.6.1) — same interaction model, layout metrics, palette, motion and feature set —
with its own original code, icon set and "Forward Motion" logo.

- Package: `dev.alge.jump`
- App name (launcher): **Jump**
- Version: 7.6.1
- Stack: Java 17, AndroidX (Core, Fragment, RecyclerView, ViewPager2, WebKit) + system WebView,
  ZXing core for QR scanning. `minSdk 26`, `targetSdk 36`, no native libraries.
- Release APK: **~0.68 MB** (R8 minified + resource-shrunk).

## Build & install

The machine's Android SDK and Gradle cache are picked up from `ANDROID_HOME` / `GRADLE_USER_HOME`
(see `.re`-independent `build.sh`). `local.properties` points at `~/.local/android/sdk`.

```bash
# debug build + install on the phone + launch + screenshot
./build.sh

# release build (minified, resource-shrunk)
ANDROID_HOME=$HOME/.local/android/sdk GRADLE_USER_HOME=$HOME/.local/android/gradle-home \
  ./gradlew --no-daemon :app:assembleRelease
# -> app/build/outputs/apk/release/app-release.apk   (~0.68 MB)
```

Release signing uses the debug keystore by default so the APK installs out of the box; supply your
own `keystore.properties` / `signingConfig` for a private key.

## Source layout (`app/src/main/java/dev/alge/jump/`)

| Area | Classes |
|------|---------|
| App / settings | `JumpApp`, `Prefs`, `Theme`, `Ui`, `SwitchView` |
| Browser core | `MainActivity` (chrome, tabs, overlays, bridge), `BrowserTab` (WebView + clients), `Features` (41 menu actions), `SiteSheets` (site info, ad-blocking, link/image menus) |
| Pages | `HomePage` (about:home generator), `InternalPages` (bookmarks/history/downloads/saved/resources/log/source/error), `Js`, `Inject` |
| Overlays | `MenuSheet`, `TabPanel`, `SearchOverlay`, `Dialogs` |
| Data / net | `Data` (SQLite), `AdBlock`, `SiteConf`, `Cookies`, `Downloader`, `Engines`, `Urls`, `Ua` |
| Settings | `SettingsActivity`, `CustomizeActivity`, `QrScanActivity` |
| Icons | `Icons` — 90+ outline icons drawn in code on the reference's 96-unit grid |

## Features

**Browsing**
- Real multi-tab WebView browser with lazy tabs, tab switching/closing/duplicating, close others/top/bottom, session restore (Don't restore / Always restore / Ask first)
- Incognito space: separate tab list, no history recording, cookies cleared on exit, incognito notice
- Toolbar UI modes: Sandwich (default: address bar top, navigation bar bottom), Toolbar at top, Toolbar at bottom, Two-row toolbar; persistent tab bar option
- Address bar: page title, site icon (search on home, lock on https, globe on internal pages), QR scan button; tap title for the native search/URL page
- Native search page: selected engine button, search/URL field with keyboard handling, live suggestions (Google, Bing, DuckDuckGo, Baidu, 360, Sogou, Yandex, Yahoo, Startpage, …), engine toolbar pills, custom search URL
- Home page: Jump logo, pill search bar, favorites grid with site favicons, swipe-down gesture to open native search, search suggestions dropdown, configurable through live customization
- Menu bottom sheet: paged 5×2 grid of 10 actions per page, page dots, exit/collapse buttons, state-aware labels (Day/Night mode, Exit incognito, Edit bookmark, Desktop/Mobile site, Show/Block images, Ad blocking counter)
- Long-press link/image context sheets (open in new tab/background/incognito, copy, share, download, add to homepage, open with, save/copy/search image, mark as ad)
- Find in page bar with match counter and next/previous
- Reader mode (article extraction + clean typography), View source, Save page, Print / Save as PDF, Add to home screen shortcut, Share, Open with, Full-screen, Orientation, Text size, Game mode
- Per-site configuration (desktop site, JavaScript, ad blocking, images, cookies) and site rules reset

**Privacy / power**
- Ad blocking: ABP-style engine (`||domain^`, URL fragments, wildcards, `@@` exceptions, `##` cosmetic rules, `#@#` exceptions, built-in list + user filter list), per-site toggle, blocked counter and saved-bytes estimate, "Mark as ad" element picker that adds a cosmetic rule
- Translation: in-place text-node translation via Google's public translate endpoint, 12 target languages
- Read aloud with system TTS (chunked, speed from preferences)
- User scripts: create/edit/delete scripts with match patterns, injected on matching pages; script storage in SQLite
- Resource sniffer (media/link discovery), Network log, Do Not Track + Global Privacy Control headers/shims, WebRTC disable shim, third-party cookie policy, clear-data dialog (cache, form data, history, web storage, cookies, app cache), HTTPS certificate warnings, ignore-SSL option
- User-agent presets (Android Phone/Tablet, Custom, iPad, iPhone, macOS, Symbian, Windows Chrome/IE11)
- AI prompt shortcut to ChatGPT / DeepSeek / Perplexity / Claude / Grok / Gemini in a new tab

**Design**
- Light/dark palettes from the reference (`#121212` window, `#1c1b1d` panels, `#dedede` text, `#6f8de1` accent, …)
- Code-drawn 24dp outline icons with 5.8/96 round strokes matching reference glyph sizes
- Motion: 220 ms decelerate slide transitions between settings pages, 220/180 ms dialog scale+fade, 220 ms sheet slide-up, search page fade+scale, smooth home page swipe-down
- Edge-to-edge system bars with light/dark icon contrast following Jump's own theme (not the system's)

## Reverse-engineering notes

See [`docs/REVERSE_ENGINEERING.md`](docs/REVERSE_ENGINEERING.md) for the full report: components, key classes,
preference keys and defaults, menu action table, home page CSS metrics, bridge protocol, the list of
deliberate differences, and how the size budget was met.
