# Jump Browser — Architecture

## Overview

Jump is a single-activity Android browser built on the system WebView. There is no bundled
rendering engine and no native code. The app is designed around four constraints:

1. **Tiny footprint** — release APK stays below 1 MB by keeping dependencies to AndroidX
   primitives + ZXing, minifying with R8 and shrinking resources.
2. **Native shell, HTML internals** — tabs, chrome, sheets, dialogs and settings are native
   views; home, bookmarks, history, downloads, saved pages, resources, log, source and error
   pages are compact HTML served from an internal fake origin.
3. **Local-first data** — preferences in a single `SharedPreferences` file, structured data
   in SQLite, files in app-private storage. No telemetry or remote accounts.
4. **Consistent visual language** — one palette, one icon family, one dialog/sheet system.

## Package map

All code lives in `dev.alge.jump`.

| Class | Responsibility |
|-------|----------------|
| `JumpApp` | Application entry point: bridge secret, saved-pages directory, cookie policy, WebView debugging flag, ad-block warm-up, version constant |
| `MainActivity` | Single browser activity: chrome layout, tab session, overlays, intents, activity-result handling, bridge dispatch |
| `BrowserTab` | One WebView per tab: settings, clients, interception, URL handling, context menus, find-in-page, JS injection |
| `Features` | Implementation of all 41 menu actions and related helpers (clear data, translate, reader, share, save/PDF, etc.) |
| `HomePage` | HTML/CSS/JS generator for `about:home` |
| `InternalPages` | HTML generator for bookmarks, history, downloads, saved pages, resources, network log, view source and error pages; handles internal `jump://` commands |
| `HtmlIcons` | Inline SVG versions of the outline icons embedded in generated HTML pages |
| `Inject` / `Js` | Script injection helpers and page-side JS snippets (bridge secret, helpers, reader extraction, etc.) |
| `MenuSheet` | Bottom action sheet: paged 5×2 grid, page dots, exit/collapse row, state-aware labels |
| `TabPanel` | Modal tab list sliding above the bottom chrome with scrim, flat background and "+" row |
| `SearchOverlay` | Native search page: pill field, engine picker, expand toggle, live suggestions |
| `Dialogs` | Dialog and bottom-sheet builder: rounded panel, scrollable capped body, circular toggle indicators, text buttons |
| `SiteSheets` | Bottom sheets for site configuration, ad blocking and link/image context actions |
| `MenuActions` | Action metadata: ids, labels, icons, checked states for menu and context actions |
| `SettingsActivity` | Settings home with search plus sub-pages (General, Privacy, Advanced, Scripts, About, Ad blocking, Sites, Passwords, Night mode, Reader, Toolbars, Language) with slide transitions |
| `CustomizeActivity` | Live home-page customization preview and editors |
| `QrScanActivity` | Camera2 + ZXing QR scanner with torch and permission handling |
| `Prefs` | Typed preference wrapper over `jump_prefs` |
| `Data` | SQLite store: bookmarks/favorites, history, downloads, user scripts, saved pages metadata |
| `AdBlock` | ABP-style filter parser/matcher, cosmetic rules, blocked counters |
| `SiteConf` | Per-site overrides (desktop, JS, ad blocking, images, cookies) |
| `Cookies` | Third-party cookie policy, DNT/GPC headers, WebRTC shim, clearing helpers |
| `Downloader` | DownloadManager wrapper, polling, filename resolution, notifications and open-file intents |
| `Engines` / `Urls` / `Ua` | Search engine templates/suggestions, URL normalization/display, user-agent presets |
| `Theme` | Palette tokens for day/night, accent colours, derived colours |
| `Ui` | View/drawing helpers, edge-to-edge, system bar icons, dp/sp conversions, ripples |
| `Icons` | Maps semantic icon ids to the bundled vector drawables and applies tint |
| `SwitchView` | Custom animated switch used in settings/sheets |

## Activity and chrome

`MainActivity` is a `FragmentActivity`. `attachBaseContext` overrides the configuration's
`uiMode` so WebView colour-scheme queries and `prefers-color-scheme` follow Jump's own
day/night setting rather than the system value.

`buildUi()` creates:

- `webContainer` (FrameLayout) hosting the current tab's WebView.
- `progressBar` (3dp horizontal progress tinted with the accent colour).
- `topBar` (address row): site icon, page title, QR scan button.
- `navBar` (navigation row): back, forward, home, tab count button, menu.
- `fullscreenContainer` for custom video views.
- `findBar` for find-in-page.
- Overlays in z-order: `tabPanel` → `searchOverlay` → `menuSheet` → `dialogs` (separate
  windows).

`layoutChrome()` places the two bar rows according to `Prefs.toolbarMode()`:
0 Sandwich (address top, nav bottom), 1 toolbar at top, 2 toolbar at bottom, 3 two-row
toolbar. It also adjusts the WebView margins for status bar, navigation bar, IME and the
bottom chrome, aligns the find bar and tells `TabPanel` its bottom offset and scrim insets.

`applyTheme()` repaints the chrome/icons for the current palette. If the effective night
mode changes while the activity is paused, `onResume()` recreates the activity so the WebView
and all native views pick up the new palette cleanly.

### Toolbar modes and transitions

- Settings pages push/pop with 220 ms full-width horizontal slides (`slide_in_right`,
  `slide_out_left`, etc.).
- Dialogs open with 220 ms fade + 10% rise + 0.9 scale from the bottom pivot; close in
  180 ms.
- Bottom sheets slide up 220 ms and down 180 ms.
- The paged menu sheet slides up over a dimmed scrim; tabs/indicator dots stay in sync with
  `ViewPager2`.

### Tab panel

`TabPanel` is a modal panel (not persistent, not rounded, no shadow):

- A translucent scrim covers only the page area (between top and bottom chrome) and dismisses
  on tap.
- Rows are 48dp tall: 24dp icon (globe or incognito ghost), 16sp title (accent when active),
  48dp close target.
- A 48dp "+" row is appended; the panel has 8dp bottom padding and aligns directly above the
  bottom chrome.
- The tab button toggles it on a single tap; the back key, selecting a tab, creating a tab,
  opening the menu or going full-screen dismiss it.

### Search overlay

`SearchOverlay` is a full-screen translucent scrim (`#33999999`) showing the previous page
dimmed behind a rounded search pill:

- Left 48dp button: current search engine icon; opens the engine chooser dialog.
- Center: single-line `EditText` ("Search") that expands to multiple lines via the
  expand-corners button.
- Right: chevron submit button.
- Below: monochrome suggestion rows (magnifier icon + text) fetched from the selected
  engine's suggestion endpoint.
- Tapping outside the pill cancels; back cancels; submitting hides the overlay and asks
  `MainActivity.onSearch()` to navigate or search.

## Dialogs and sheets

`Dialogs` provides a chainable builder (`title`, `message`, `items`, `checks`, `input`,
`rows`, `header`, `positive/negative/neutral`, `sheet`, `show`).

- Non-sheet dialogs are centered windows whose width is `min(screenW, screenH) - 72dp`
  (capped at 300dp in landscape). The panel has a 24dp radius and no view elevation, avoiding
  halo artifacts at the corners. Background dim is 0.2.
- Sheets attach to the bottom, use 24dp top corners, no elevation and 0.35 dim.
- The body is wrapped in a `MaxHeightScrollView` capped at 4/7 of the screen height, so long
  option lists, messages and checkbox lists scroll instead of clipping.
- Title is 16sp bold; message is 14sp with 4dp extra line spacing.
- `checks` (multi-select) and `items` (single-choice) use a 16dp `CircleCheck` indicator:
  a 2dp outline ring when off and a solid accent disc when on. Multi-select dialogs default
  to Cancel / OK; single-choice dialogs close on selection.
- All action buttons use the accent text colour, 14sp, 56dp minimum width, 16dp padding and
  rounded ripples.
- Sheets with `rows` show icon + label + optional subtitle and optional checked circle;
  `header(sub, icon)` renders the sheet header.

## WebView tabs

`BrowserTab` wraps a `WebView` with:

- `WebSettings`: JavaScript, DOM storage, database, file access, user agent (global or
  per-site desktop), text zoom, mixed content/cookies policy, image blocking.
- `WebViewClient`: URL loading, `shouldInterceptRequest` for internal origin and ad
  blocking, SSL error handling, error pages, history recording, favicon retrieval.
- `WebChromeClient`: progress, title, favicon, file chooser, custom view (full screen
  video), permission requests, JS dialogs.
- JS bridge `window.jump.postMessage(secret, json)` exposed as `@JavascriptInterface`.
- Injection of the bridge secret, helper scripts, user scripts, reader extraction, find
  helpers and cosmetic ad-blocking CSS.
- Long-press context handling for links and images (open in new/background/incognito tab,
  copy, share, download, save image, copy image via canvas, search by image, mark as ad).

Tabs are lazy: a tab starts with a pending URL and creates/loads its WebView on first
selection. Normal and incognito tab lists are kept separately; session persistence stores
normal tab URLs when enabled.

## Internal pages and bridge

Internal pages are served from the synthetic origin `https://jump.internal/<page>` through
`shouldInterceptRequest`, so they behave like normal web pages while staying local.
`jump://` links are translated to that origin and handled by `InternalPages.handleSpecial`.

Bridge actions:

| Action | Purpose |
|--------|---------|
| `106` | Suggestion query from home page |
| `201` / `202` / `203` | Internal page mutations (delete/edit/clear/add bookmark, history, downloads, saved pages, filters, etc.) |
| `301` | Resource sniffer results |
| `302` | Element selector result for "Mark as ad" |
| `350` | Reader mode extraction result |
| `501` | Blob/data download payload (base64) |
| `601` | Copy image payload |
| `701` | Translated text chunks |

Home page highlights:

- Structure and metrics: `#content` absolute with responsive top offsets, `.search_part`
  (90% width, max 600px), 46px search input with overlay trigger, swipe-down gesture
  threshold 88.2px, favorites grid with configurable icon size/radius.
- Styling uses CSS variables for day/night text, hints, borders and logo tones; Jump's logo
  is an inline SVG gradient.
- Favorites fall back to a muted pastel tile colour derived deterministically from the URL
  hash when a favicon fails to load.
- Suggestions are rendered in `.opSug_wpr` and request updates through the bridge.

Internal pages (`InternalPages`) share a compact monochrome stylesheet: a title row with
plain text actions, optional pill search field, 48dp list rows with favicon/star/clock/
download/page/globe icons, and small icon buttons for edit/delete. No bright fallback
colours are used; empty states are plain text. Error pages are a centered hint block with a
Reload link.

## Theme and icons

`Theme` exposes semantic colours:

- Window: `#121212` dark / `#FFFFFF` light.
- Panel/toolbar area: `#1C1B1D` dark / `#FFFFFF` light.
- Text: `#DEDEDE` dark / `#232323` light.
- Icons: `#BCBCBC` dark / `#232323` light.
- Hints/subtext: `#AAAAAA` dark / `#8A8A8A` light.
- Accent: `#617AC1` dark / `#6F8DE1` light; dialog action buttons use fixed `#6F8DE1`.
- Field background: `#2D2D2D` dark / `#EFEFEF` light.

Icons are vector XML files in `app/src/main/res/drawable/ic_*.xml` on a 96×96 viewport with
a 5.923-unit round stroke (the forward chevron and down chevron are rotated variants of the
back chevron). `Icons.get(context, id, color)` loads the matching resource, mutates it and
applies a tint. `HtmlIcons` provides inline SVG equivalents for generated HTML.

## Data layer

- `Prefs` wraps `SharedPreferences("jump_prefs")` with typed accessors. Defaults and key
  names cover search, home/appearance, toolbar layout, night mode, reader, downloads,
  privacy, per-site rules, menu customisation and counters.
- `Data` uses SQLite (`jump.db`) with tables for bookmarks/favorites, history, downloads and
  user scripts.
- `AdBlock` parses rules into host/pattern matchers and cosmetic selectors, tracks blocked
  count and saved bytes, and persists user filters.
- `SiteConf` stores per-site overrides keyed by host (desktop, JavaScript, ad blocking,
  images, cookies) and supports resetting rules.
- `Cookies` applies third-party cookie policy, Do Not Track / Global Privacy Control request
  headers and shims, and clears data by mask (cache, form data, history, web storage,
  cookies, app cache).
- `Downloader` starts downloads via `DownloadManager`, polls progress into `Data`, resolves
  filenames/MIME types, handles blob/data URLs, and opens files through a FileProvider-safe
  intent.
- `Engines` lists built-in search engines (ordered by locale), query templates, suggestion
  URLs and response parsers; custom search URL overrides the template.
- `Ua` maps user-agent presets (Android phone/tablet, custom, iPad, iPhone, macOS, Symbian,
  Windows Chrome, IE11) to UA strings.

## Settings, customization and extras

- `SettingsActivity` builds its pages programmatically. The home page has a search field and
  six categories; sub-pages support text rows, toggles, choice dialogs, input dialogs,
  checkbox masks and destructive confirmations. Search indexes every settings row and opens
  the matching page. Navigation uses a page stack so back pops one level with slide
  animations.
- `CustomizeActivity` shows a live preview of the home page inside a WebView and offers four
  tab groups (Logo, Search bar, Background, Favorites) plus Advanced custom CSS. Changes are
  applied immediately to preferences and the preview.
- `QrScanActivity` handles camera permission, opens Camera2, decodes QR frames with ZXing
  and supports torch toggling on the active capture session. Results are opened in the
  browser or shown/copied if text.
- Intents handled by `MainActivity`: launcher, `VIEW` http/https/text/html, `SEND` text,
  `WEB_SEARCH`, `PROCESS_TEXT`, plus internal `jump://` URLs.

## Build and size engineering

- `app/build.gradle`: Java 17, AGP 8.13.2, compile/target 36, minSdk 26, dependency set
  limited to AndroidX Core, Fragment, RecyclerView, ViewPager2, WebKit and
  `com.google.zxing:core:3.5.3`. Kotlin stdlib transitive versions are aligned to 1.8.22.
- Release build: `minifyEnabled true`, `shrinkResources true`,
  `proguard-android-optimize.txt` + `app/proguard-rules.pro`. Keep rules preserve
  `@JavascriptInterface` methods, AndroidX WebKit/Fragment classes, app entry points and
  ZXing internals.
- `packaging.resources.excludes` removes `META-INF/*.version`, license and notice files.
- `resourceConfigurations += ["en"]` keeps only English resources.
- Optional `keystore.properties` overrides the default debug signing config; without it the
  release APK is signed with the debug keystore for local installs.

## Versioning and changelog

Jump has its own version line starting at `0.1.0`:

- `versionCode` / `versionName` in `app/build.gradle`.
- `JumpApp.VERSION` used by Settings → About and debugging info.
- `CHANGELOG.md` records user-visible changes per version.

For each user-visible change, bump the version (patch for fixes, minor for features) and add
a changelog entry under the new version. Release APK artifacts are named
`Jump-<version>-release.apk` (gitignored).
