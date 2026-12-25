<div align="center">
  <img src="app/src/main/assets/jump_logo.webp" alt="Jump Browser" width="420">
  <h1>Jump Browser</h1>
  <p><strong>A small Android browser built on the system WebView.</strong></p>
  <p>
    <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white">
    <img alt="Java 17" src="https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white">
    <img alt="APK under 700 KB" src="https://img.shields.io/badge/APK-%3C%20700%20KB-E63B12?style=flat-square">
    <img alt="Version 0.19.0" src="https://img.shields.io/badge/version-0.19.0-111214?style=flat-square">
    <img alt="CI" src="https://github.com/algehq/jump/actions/workflows/ci.yml/badge.svg?branch=master">
    <img alt="Release" src="https://github.com/algehq/jump/actions/workflows/release.yml/badge.svg">
  </p>
</div>

Jump Browser is a compact browser with no bundled engine and no telemetry. It wraps the
system WebView in a native shell, keeps browsing data on the device, and ships as a
sub-700 KB APK.

The app is written in Java 17 against AndroidX primitives. The dependency list stays short:
Core, Activity, RecyclerView, ViewPager2, WebKit, and ZXing core for QR decoding.

## Why Jump

- **Small.** Release builds are R8-minified and resource-shrunk to stay under 700 KB.
  Dependencies have to justify their bytes.
- **No tracking.** No analytics, accounts, ads, crash reporting, or background network
  calls. Page loads, search suggestions, and translation happen only on request.
- **Native UI.** Tabs, toolbars, dialogs, sheets, and settings are native views. Internal
  pages are generated locally and rendered by the same WebView.
- **On-device data.** Preferences live in `SharedPreferences`, structured data in SQLite,
  and bookmarks, history, downloads, saved pages, filters, and add-on data stay on the device.
- **Consistent UI.** One palette, one icon family, predictable motion, and matched day/night
  chrome.

## Features

### Browsing

- Multi-tab WebView browser with genuinely lazy tabs (WebViews are created on first
  selection and hidden tabs are paused), session restore for normal and `jump://` internal
  tabs, and an exit cleanup option for tabs. Tabs opened from another tab remember their
  opener so Back closes the tab and returns to it when there is no page history.
- Incognito mode converts open tabs to incognito, skips history recording, and prompts to
  keep or close tabs when leaving incognito.
- Four toolbar layouts: sandwich, toolbar on top, toolbar on bottom, and two-row toolbar.
- Auto-hide toolbars: always show, hide/show on scroll, or hide/show on page tap.
- Context-aware address bar action: QR scan on the homepage, reload on pages, stop while
  loading.
- Native search and URL overlay with search engine picker, optional engine shortcut row
  shown contextually (home, search results, empty or non-URL input), live suggestions,
  fill-in, and an expandable multi-line editor. Focusing the address bar on a search engine
  results page shows the searched text for quick editing.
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
  `jump://resources`, `jump://log`, and `jump://source`. `jump://addons` opens the native
  Add-ons screen.

### Add-ons

- Native Add-ons screen (Settings -> Add-ons or `jump://addons`) with Installed and Store
  tabs: Installed separates Extensions and Services lists with enable switches and detail
  sheets, while Store groups add-ons by repository/provider. Add GitHub repository URLs or
  direct `repo.json` index URLs, refresh repositories on demand, and
  install/update/enable/disable/uninstall add-ons. Repository and install network calls
  happen only on explicit user actions.
- Extension add-ons are ZIP packages with an `addon.json` manifest, content scripts and CSS
  injected into matching pages; downloads are SHA-256 verified and ZIP extraction is
  path/size limited. Content scripts get a permission-checked host bridge (storage, tabs,
  browser control, UI toasts, clipboard, preferences, HTTP and add-on files); every bridge
  call is bound to the add-on's token and declared permissions. Reference extension:
  [`extensions/simple-extension`](https://github.com/algehq/jump-addons/tree/main/extensions/simple-extension).
- Service add-ons are native APK modules with optional native UI. Their manifest can
  declare a `settings_entry` and optional built-in `icon`, adding a native row to Settings home, and expose their own
  native activity guarded by a single-use launch token from the bound service. Service
  add-ons can request
  `browser.control` and `page.scripts` (host page injection).
  [`services/mcp-server`](https://github.com/algehq/jump-addons/tree/main/services/mcp-server)
  is a reference MCP add-on that exposes a localhost-only Streamable HTTP MCP endpoint with
  bearer-token auth and browser tools; its detail sheet shows the endpoint and token.
- Userscripts
  ([`services/userscripts`](https://github.com/algehq/jump-addons/tree/main/services/userscripts))
  is the native script-manager service add-on: a script
  list and editor with a default template, live metadata hints, metadata/API help,
  match/exclude rules, enable switches, GM_* helpers and add-on-local storage. It adds a
  **Scripts** entry to Settings and can also be opened from Add-ons → Userscripts → Open
  add-on or the Scripts action in the browser menu (when enabled in Customize menu).
- The official catalog is <https://algehq.github.io/jump-addons/repo.json>; add-on sources
  and release tooling live in
  [algehq/jump-addons](https://github.com/algehq/jump-addons).
- Service add-ons with `browser.automation` can start visible or background automation
  sessions over the real browser; the MCP Server add-on uses this for agent control.
- See [ADDONS.md](ADDONS.md) for the complete add-on development guide: architecture,
  extension and service APIs, manifest and repository formats, permission model, security,
  testing and troubleshooting.

### Privacy and tools

- ABP-style ad blocking with host rules (`||domain^`), wildcards, exceptions (`@@`), and
  cosmetic filters (`##`), plus built-in lists, user filters, per-site switches, a blocked
  counter, and a "Mark as ad" element picker.
- Do Not Track / Global Privacy Control signals, WebRTC disable option, third-party cookie
  policy, and HTTPS certificate warnings.
- User scripts are provided by the native Userscripts service add-on (Settings → Scripts) with userscript metadata, URL match patterns and GM_* helpers.
- Optional automatic resource sniffer with a floating Resources button when page or network
  media is detected; sniffed resources are saved per page and open in new tabs while the
  Resources page stays intact across reloads and restarts.
- Android Custom Tabs intent handling with a minimal single-tab UI, optional disable switch
  and optional redirect-page skip.
- Local password manager with Keystore-encrypted storage, save prompts, an in-page fill chip
  on saved login forms, password copy/delete, and a never-save site list.
- QR scanner built on Camera2 and ZXing, with torch control.
- Clear-data dialog and a clear-data-on-exit checklist: Cache, Form data, History, Web
  storage, Cookies, App cache, and Tabs.

### Interface

- Fast branded startup splash with the Jump mark, "Jump Browser" title and "From Alge.dev"
  credit that fades into the browser on fresh launcher/app-drawer starts. Opening Jump from
  another app (links, shares, search or custom tabs) skips both the branded and system splash.
- Day and night palettes with a restrained logo-derived orange accent (`#C43E18` light,
  `#E06B47` dark) applied to controls and selection only.
- Original vector icon set drawn on a 96-unit grid.
- Rounded dialogs, bottom sheets, and tab panel (stays open while closing tabs and switching
  automatically); circular toggle indicators; custom in-app toast overlay.
- Day mode keeps WebView `prefers-color-scheme` light even when the system is dark. Night
  mode uses WebView algorithmic darkening for light-only pages when the force-dark option
  is enabled.

## Project info

| | |
|---|---|
| Package | `dev.alge.jump` |
| Version | `0.19.0` — see [CHANGELOG.md](CHANGELOG.md) |
| License | [GNU GPL v3.0 or later](LICENSE) |
| SDK | minSdk 26, targetSdk 36 |
| Language | Java 17 |
| Runtime | System WebView |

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

To build add-ons or a local catalog, clone
[algehq/jump-addons](https://github.com/algehq/jump-addons) and follow its README; add-on
sources and release tooling are not part of this repository.

The release APK is written to `app/build/outputs/apk/release/app-release.apk`. Release builds
use the debug keystore by default so the APK is installable out of the box. A root
`keystore.properties` file (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) signs
release builds with a private key instead.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the detailed architecture.

## License

Jump Browser is licensed under the [GNU General Public License v3.0 or later](LICENSE).
