# Jump Browser

Jump is a small, fast, privacy-respecting Android web browser. It is deliberately minimal:
one activity, the system WebView, and a compact set of native AndroidX components — no
bundled browser engine, no telemetry, no bloat.

The idea behind Jump is simple: a browser should load fast, stay out of the way, remember
your habits locally, and fit comfortably in under a megabyte. Everything in the app is built
from scratch: the icon set is a hand-picked original vector family, the interface is generated
from a small palette and a handful of layout primitives, and internal pages are rendered as
lightweight local HTML.

- **Package:** `dev.alge.jump`
- **App name:** Jump
- **Version:** 0.7.0 (see [CHANGELOG.md](CHANGELOG.md))
- **Stack:** Java 17, AndroidX (Core, Fragment, RecyclerView, ViewPager2, WebKit), system
  WebView, ZXing core for QR decoding
- **SDK:** minSdk 26, targetSdk 36
- **Release APK:** under 1 MB (R8 minified, resources shrunk)

## Philosophy and work style

- **Small by construction.** Prefer platform APIs and code-drawn UI over extra libraries.
  Every dependency must justify its bytes.
- **Quiet by default.** No analytics, crash reporting, tracking or account system. Browsing
  data stays in local SQLite databases and preferences on the device.
- **Native where it matters.** Tabs, toolbars, dialogs, sheets, settings and gestures are
  native views; content pages are compact HTML served internally through the WebView.
- **Predictable motion.** Sheets slide, dialogs scale and fade, settings pages slide between
  levels, and the chrome reflects the active day/night theme consistently.
- **Incremental, documented work.** Commits are small and logical. User-visible changes are
  recorded in [CHANGELOG.md](CHANGELOG.md) and released with a version bump in
  `app/build.gradle` and `JumpApp.VERSION`.

## Features

### Browsing
- Multi-tab WebView browser with lazy tabs, tab switching, closing, duplicating, closing
  others/top/bottom, and session restore: open normal tabs (including `jump://` internal
  pages) are restored after the app closes unless **Tabs** is checked under Settings →
  General → Clear data on exit; incognito tabs are never restored.
- Incognito mode converts the currently open tabs to incognito when enabled (no history
  recording); exiting asks whether to keep the tabs in normal mode or close them (closing
  clears cookies and opens a fresh home tab).
- Four toolbar layouts (Sandwich, toolbar at top, toolbar at bottom, two-row toolbar).
- Address bar with page title, security/site icon and a context-aware right action: QR
  scan on the homepage, reload on other pages, stop while loading. Tapping the title opens
  the native search/URL overlay; long-pressing it opens the Copy / Paste / Paste & Go
  capsule popup (gray rounded outline drawn over the edges, no outer spacing, rounded
  only at the capsule's outer ends, and pressed/hover states in day and night themes), and
  long-pressing the site icon picks the default search engine.
- Configurable long-press actions for the bottom toolbar Back, Forward, Home, Tab and Menu
  buttons (Settings → Toolbars settings → Long-press actions), including Focus address bar
  (the default for Home), Reload, New tab, Close/duplicate tab, tab switching, scrolling,
  bookmarks/history/downloads, settings, reader, translate, find, view source and more.
  Defaults follow the reference action table (`keyback`=scroll to top, `keyforward`=scroll
  to bottom, `keyhome`=focus address bar, `keytab`=new tab, `keymenu`=reload).
- Native search overlay that replaces the address bar (48dp row, 16sp text, 22dp icons,
  full-width 16dp-rounded panel, #40808080 scrim, 240ms fade), with live monochrome
  suggestions inside the panel, fill-in button, clear button, engine picker (Google, Bing,
  DuckDuckGo, Baidu, 360, Sogou, Yandex, Yahoo, Startpage and more), custom search URL and a
  full-height multi-line editor animated on expand/collapse. Tapping outside dismisses even
  while the input is focused.
- Home page with the wide orange kangaroo banner logo, pill search bar, favorites grid, swipe-down search gesture
  and inline suggestions.
- Downloads manager page with live in-place progress updates, search, category chips (All,
  Documents, Archives, APK, Images, Video, Audio, Others), date groups, per-item actions
  (open, re-download, copy link, share, delete) and an Edit mode for multi-select
  deletion with explicit confirmations instead of an ambiguous Clear button.
- Paged 5×2 action menu sheet with page dots, exit and collapse buttons, and state-aware
  labels. Bookmarks, History, Downloads, Saved pages and the other internal pages are
  generated in-app pages: they reuse the current tab only when it is still the homepage,
  and otherwise open in a new foreground tab so loaded pages stay intact.
- Link/image context actions, find in page, reader mode, view source, save page, print/PDF,
  add to home screen, share, open with, full-screen, orientation, text size and game mode.
- Per-site settings for desktop mode, JavaScript, ad blocking, images and cookies.

### Privacy and power tools
- Ad blocking with an ABP-style engine (`||domain^`, wildcards, `@@` exceptions, `##`
  cosmetic rules), built-in filters, user rules, per-site toggles, a blocked counter and a
  "Mark as ad" picker.
- In-place page translation and read-aloud through the platform TextToSpeech engine.
- User scripts with match patterns, stored locally and injected on matching pages.
- Resource sniffer, network log, Do Not Track / Global Privacy Control signals, WebRTC
  disable option, third-party cookie policy, clear-data dialog, clear-data-on-exit
  checklist (Cache, Form data, History, Web storage, Cookies, App cache, Tabs), HTTPS
  certificate warnings.
- User-agent presets and custom user-agent.
- QR code scanner built on Camera2 + ZXing, with torch control.

### Look and feel
- Light and dark palettes with a restrained logo-derived orange accent (`#C43E18` light,
  `#E06B47` dark) on controls and selection only, and the same row heights, icon sizes and
  dialog metrics throughout. Day mode uses a light activity theme so WebView
  `prefers-color-scheme` and adaptive sites (e.g. Google) stay light even when the system is
  in dark mode; night mode uses WebView algorithmic darkening for light-only pages when
  Settings → Night mode → Force dark operation for web contents is enabled, leaving pages
  with their own dark styles (and contrast) intact.
- Tab panel confined to the page area above the bottom toolbar with 24dp top corners, a
  12% scrim and a 160ms fade/60dp rise; bottom menu dims the screen by 20% black and is
  pre-positioned below the screen before becoming visible (no opening flicker); navbar
  buttons use rounded-rectangle ripples.
- Flat modal tab panel and bottom sheets, circular toggle indicators, scrollable dialogs
  capped to a safe height.
- In-app toast pills (rounded translucent dark capsule with an icon and message, animated
  in/out above the bottom chrome) instead of the system toast.
- Live customization screen for logo style/text, search bar, background, favorites grid and
  custom CSS.

## Build and install

The Android SDK location is read from `ANDROID_HOME` (the local `local.properties` points at
`~/.local/android/sdk`). Gradle's user home can be overridden with `GRADLE_USER_HOME`.

```bash
# Debug build + install on the connected device + launch
./build.sh

# Debug build only
./build.sh --no-install

# Release build (R8 minified, resources shrunk)
ANDROID_HOME=$HOME/.local/android/sdk GRADLE_USER_HOME=$HOME/.local/android/gradle-home \
  ./gradlew --no-daemon :app:assembleRelease
# -> app/build/outputs/apk/release/app-release.apk
```

Release builds use the debug keystore by default so the APK can be installed directly.
Supply your own `keystore.properties` and signing configuration for a private release key.

## Project layout

| Path | Contents |
|------|----------|
| `app/src/main/java/dev/alge/jump/` | Application source (Java) |
| `app/src/main/res/drawable/ic_*.xml` | Original 96-unit outline vector icons |
| `app/src/main/assets/jump_logo.png` | Compressed homepage banner logo embedded as a data URI |
| `app/src/main/res/anim/` | Dialog, sheet and page transitions |
| `app/src/main/java/dev/alge/jump/HomePage.java` | Generated `about:home` page |
| `app/src/main/java/dev/alge/jump/InternalPages.java` | Generated bookmarks/history/downloads/saved/resources/log/source/error pages |
| `app/src/main/java/dev/alge/jump/MainActivity.java` | Browser shell, chrome, overlays, bridge and intents |
| `app/src/main/java/dev/alge/jump/BrowserTab.java` | Per-tab WebView, clients, interceptors, find-in-page |
| `app/src/main/java/dev/alge/jump/Features.java` | Implementation of the menu actions |
| `app/src/main/java/dev/alge/jump/SettingsActivity.java` | Settings tree and sub-pages |
| `docs/ARCHITECTURE.md` | Architecture and data-flow reference |
| `AGENTS.md` | Working agreements for future contributors and agents |
| `CHANGELOG.md` | Version history |

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the detailed architecture and
[AGENTS.md](AGENTS.md) for build, testing and contribution conventions.
