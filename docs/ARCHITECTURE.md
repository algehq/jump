# Jump Browser — Architecture

## Overview

Jump is a single-activity Android browser built on the system WebView. There is no bundled
rendering engine and no native code. The app is designed around four constraints:

1. **Tiny footprint** — release APK stays below 700 KB by keeping dependencies to AndroidX
   primitives + ZXing, minifying with R8, narrowing keep rules and shrinking resources.
2. **Native shell, HTML internals** — tabs, chrome, sheets, dialogs and settings are native
   views; home, bookmarks, history, downloads, saved pages, resources, log, source and error
   pages are compact HTML served from an internal fake origin.
3. **Local-first data** — preferences in a single `SharedPreferences` file, structured data
   in SQLite, files in app-private storage. No telemetry or remote accounts.
4. **Consistent visual language** — one palette, one icon family, one dialog/sheet system.

## Package map

All app code lives in `dev.alge.jump`. Add-on contracts live in the `:addon-api` Android
library module (`dev.alge.jump.addon` AIDL interfaces). Reference add-on implementations are
developed in the separate `algehq/jump-addons` repository, not in this project.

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
| `TabPanel` | Modal tab list confined to the page area above the bottom chrome: 24dp top corners, 12% scrim, 60dp fade/rise animation, "+" row |
| `SearchOverlay` | Native search/URL overlay: full-width 16dp-rounded panel at the status bar, 48dp row, engine picker, optional engine shortcut row, clear/expand/go buttons, live suggestions inside the panel, full-height animated editor |
| `Dialogs` | Dialog and bottom-sheet builder: rounded panel, scrollable capped body, circular toggle indicators, text buttons; independent scrim fade and panel enter/exit transitions |
| `SiteSheets` | Bottom sheets for site configuration, ad blocking and link/image context actions |
| `MenuActions` | Action metadata: ids, labels, icons, checked states for menu and context actions |
| `SettingsActivity` | Settings home with search plus sub-pages (General, Privacy, Advanced, About, Ad blocking, Sites, Night mode, Reader, Toolbars, Long-press actions) with slide transitions |
| `CustomizeActivity` | Live home-page customization preview and editors |
| `QrScanActivity` | Camera2 + ZXing QR scanner with torch and permission handling |
| `Prefs` | Typed preference wrapper over `jump_prefs` |
| `Data` | SQLite store (schema v7): bookmarks/favorites, history, downloads, passwords, sniffed resources, add-on repositories, installed add-ons and per-add-on storage |
| `AdBlock` | ABP-style filter parser/matcher, cosmetic rules, blocked counters |
| `SiteConf` | Per-site overrides (desktop, JS, ad blocking, images, cookies) |
| `Cookies` | Third-party cookie policy, DNT/GPC headers, WebRTC shim, clearing helpers |
| `Downloader` | DownloadManager wrapper, polling, filename resolution, notifications and open-file intents |
| `Engines` / `Urls` / `Ua` | Search engine templates/suggestions, search-query extraction from result URLs (including image/vertical pages), URL normalization/display, user-agent presets |
| `Theme` | Palette tokens for day/night, accent colours, derived colours |
| `Ui` | View/drawing helpers, edge-to-edge, system bar icons, dp/sp conversions, ripples; `Ui.toast`/`toastLong` delegate to `JumpToast` |
| `Brand` | Shared Alge.dev credit (`From Alge.dev` with accent Fraunces Semibold wordmark) used by splash and About; Alge.dev span is clickable in About; `Brand.mark()` loads the 432px icon unscaled |
| `Splash` | Branded cold-launch overlay: Jump mark, Fraunces Semibold "Jump Browser" title, "From Alge.dev" credit (Alge.dev in the same subset Fraunces Semibold), short hold then fade-out |
| `JumpToast` | In-app toast overlay: rounded pill added to the activity content root above the bottom chrome, 180ms fade/rise, 1600/3500ms lifetime, IME-aware bottom margin, single active toast |
| `AddonManifest` | Parses/validates extension/service add-on manifests and match patterns |
| `AddonRepo` | Repository index (`repo.json`) parser, GitHub/raw URL fetch and URL resolution |
| `AddonManager` | Add-on store/install/extract/verify lifecycle, service binding, signer pinning, extension injection, bridge tokens, add-on files |
| `AddonBridge` | Token- and permission-checked host bridge for extension content scripts (storage, tabs, browser control, UI, clipboard, prefs, HTTP) |
| `BrowserControl` / `BrowserControlService` | AIDL browser-control command execution for authorized service add-ons (`browser.control`, plus `browser.automation` for sessions) |
| `Icons` | Maps semantic icon ids to the bundled vector drawables and applies tint |
| `SwitchView` | Custom animated switch used in settings/sheets |

## Add-ons

Add-ons come in two forms with one store (`jump://addons`, Settings -> Add-ons) and one
manifest style; see `ADDONS.md` for the full developer guide.

- **Extension add-ons**: a ZIP containing `addon.json` plus JS/CSS assets. The store
  downloads from a `repo.json` index, verifies SHA-256, validates entry paths/sizes, and
  extracts to `files/addons/<id>/`. Enabled extensions are read from SQLite and injected in
  `BrowserTab.onPageReady()` after page load: matching CSS gets one `<style>` element per
  add-on and JS files are combined and wrapped in a try/catch IIFE with a closure-scoped
  `jumpAddon` API. Match patterns support `<all_urls>`, `*://*/*`, scheme/host/path
  wildcards and `*.domain` hosts.
- **Extension host bridge**: `BrowserTab` exposes `JumpAddonHost.invoke(addonId, token,
  method, params)` to every WebView. `AddonBridge` validates that the add-on is an
  installed, enabled extension, checks the per-add-on token derived from Jump's runtime
  secret, and enforces manifest permissions (`storage`, `ui`, `clipboard`, `tabs`,
  `browser.control`, `settings`, `network`) for each call. Storage lives in the
  `addon_storage` table keyed by add-on id; uninstall clears it. Browser methods delegate
  to `BrowserControl`; HTTP requests have timeouts and a 2 MB response cap. Extension
  add-ons have no web UI.
- **Service native UI and settings entries**: service add-on manifests returned by
  `getManifest()` may declare `settings_entry`/`settings_sub`; the host stores the manifest
  on bind and adds a native row to the Settings home page. `createUiToken()` issues a
  single-use token to the host; `AddonManager` starts the add-on's exported `ui_activity`
  with the token and night flag, and the activity finishes unless the token validates in
  the add-on service process. Both the Settings row and the Add-ons detail sheet use this
  path. `getPageScripts(url)` returns
  JSON `{"js":[...],"css":[...]}` for enabled service add-ons with the `page.scripts`
  permission; `BrowserTab.onPageReady()` injects them asynchronously through
  `AddonManager.injectServiceScripts()`.
- **Service add-ons**: APK modules declaring a `dev.alge.jump.action.ADDON_SERVICE` service
  implementing `dev.alge.jump.addon.IJumpAddonService` (`getManifest`, `start`, `stop`,
  `getState`). The store downloads/verifies the APK, opens Android's package installer,
  reconciles the installed package on resume, records the signer fingerprint and binds
  enabled add-ons. Reconcile also queries installed packages exposing the add-on service
  action (and scans leftover `files/addons/<id>/` folders) to register externally installed
  add-ons with `restricted=1`: they are listed as Restricted, disabled by default and are
  not bound, injected, authorized for browser control or exposed in Settings until the user
  explicitly unrestricts them. `AddonManager` calls `start()` on connect and `stop()`/unbinds on disable
  or uninstall. Service add-ons validate that callers are `dev.alge.jump`.
- **Browser control**: the host exports `BrowserControlService` with
  `IJumpBrowserControl.execute(commandJson)`. It authorizes only enabled service add-ons
  with the `browser.control` permission and a matching signer, then executes commands on
  the main thread (session commands additionally require `browser.automation`) (`list_tabs`, `open_url`/`navigate`, `new_tab`, `close_tab`,
  `activate_tab`, `back`, `forward`, `reload`, `get_page`, `click`, `type`, `eval`,
  `open_settings`, `open_addons`, `open_internal`). The reference MCP add-on binds this
  service and serves a localhost-only Streamable HTTP MCP endpoint (`POST /mcp`) with a
  per-start bearer token, exposing browser tools. Extension add-ons reach the same engine
  through `AddonBridge` with `tabs`/`browser.control`. The Userscripts service add-on
  (`services/userscripts` in `algehq/jump-addons`) is a native APK with its own Activity and
  Settings Scripts row; it stores scripts in its own SharedPreferences and injects matching
  scripts via `getPageScripts` with `page.scripts`.
- **Store/UI**: `AddonsActivity` is a native screen opened from Settings -> Add-ons or
  `jump://addons` (the browser internal page was removed). It has Installed and Store tabs:
  Installed separates Extensions and Services in a segmented list with a persistent search
  field, enable switches, restricted flags (with an Unrestrict confirmation), status lines
  and detail bottom sheets. Store has a persistent header with add-on search, type filter
  chips, a repository picker sheet, and compact Add repository / Install file / Refresh
  controls; add-ons are grouped in collapsible provider sections with result counts and a
  remove action per repository. Store has **Install from file** for extension ZIPs picked
  through the system document picker (installed as restricted/disabled) and handles
  `jump://addons/install?repo=...&id=...` by resolving the repository transiently,
  confirming permissions and installing without adding the repository. Repository deep
  links (`jump://addons/repo?url=...`) open the Store and prompt to add the repository
  after confirmation. Install/update opens a confirmation listing requested permissions
  with descriptions. Add repository / Remove repository / Refresh use native `Dialogs.build`
  inputs/confirmations and `AddonManager`. The activity rebuilds through
  `AddonManager.Listener` when state changes. Store cards tolerate pending or freshly
  installed service records whose manifest is not bound/persisted yet (falling back to the
  repository/default icon) and stale install callbacks do not render into a closing screen,
  so installing or cancelling a service never empties the provider list. Network fetches
  happen only on Add repository, Refresh, and Install actions.

## Activity and chrome

`MainActivity` is a `ComponentActivity`. `attachBaseContext` overrides the configuration's
`uiMode` and `Theme.applyActivityTheme()` selects between `Theme.Jump` (dark) and
`Theme.Jump.Light` (day) before `super.onCreate()` so WebView's `prefers-color-scheme`
(and adaptive sites such as Google) follow Jump's day/night setting rather than the system
theme. `CustomizeActivity` applies the same activity theme for its preview WebView.

Normal launcher/app-drawer starts go through the exported `.LauncherActivity` activity
alias with the `Theme.Jump.Launch` theme (light in `values`, dark in `values-night`), so the
pre-draw starting window and Android 12+ system splash match the system palette; the
platform splash icon is a transparent shape so no default system icon is drawn before the
branded overlay. On a fresh launcher start (`savedInstanceState == null` and
`isLauncherStart()` is true for an `ACTION_MAIN` + `CATEGORY_LAUNCHER` intent without data)
`Splash.show()` adds a full-screen overlay above the browser with the launcher mark, a
`Jump Browser` title and a `From Alge.dev` credit; `Jump Browser` and `Alge.dev` use a
subset of Fraunces Semibold (`res/font/fraunces_semibold.ttf`, OFL in
`assets/licenses/Fraunces-OFL.txt`) while `From` stays in the regular system font, and only
`Alge.dev` uses the Alge brand green (`Theme.algeAccent`: Bloom `#86C25E` night / Frond
`#4E862E` day). Initial tab/WebView setup is deferred until after the first frame so the
overlay is the first visible content. It takes over the Android 12+ system splash exit so
its minimum visibility starts once the system splash is gone, keeps the overlay for at
least 1000 ms and fades it out over 180 ms (or removes it immediately when animators are
disabled). The browser loads underneath; recreations, resumes and `onNewIntent`
transitions do not replay the splash, and `onDestroy` cancels and removes it.

Starts from other apps (links, shares, searches, custom tabs or explicit external intents)
target `MainActivity` directly with the transparent, icon-free `Theme.Jump.NoSplash` theme
(`windowDisablePreview`, transparent `windowBackground`/`windowSplashScreenBackground` and
a transparent splash icon). They do not show the branded overlay; the browser chrome draws
immediately and the first tab is initialized after the first frame. `saveSession()` skips
until the initial tabs are initialized so an early background/exit cannot overwrite the
saved session.

`buildUi()` creates:

- `webContainer` (FrameLayout) hosting the current tab's WebView.
- `progressBar` (3dp horizontal progress tinted with the accent colour).
- `topBar` (address row): site icon (long-press picks the default search engine), page
  title (long-press opens the Copy / Paste / Paste & Go capsule popup), right action button
  (scan QR on homepage, reload on other pages, stop while loading; 48dp touch target with
  13dp padding / 22dp glyph). The popup uses a 24dp-radius `Theme.panel` capsule with a
  1dp `Theme.border` gray foreground outline (no elevation shadow, no outer padding) and
  each 48dp text button has pressed, hover (`state_hovered`) and focus highlight states
  in both themes. Only the outer capsule edges are rounded (first/last button via
  per-corner `Ui.rippleSegmentStates` radii); interior button boundaries stay square. A
  hover listener keeps the hovered state in sync for pointer input.
- `navBar` (navigation row): back, forward, home, tab count button, menu; each has a
  24dp-radius rounded-rectangle ripple and a configurable long-press action. `Prefs` stores
  the reference action ids (`keyback`=2, `keyforward`=3, `keyhome`=4, `keytab`=5,
  `keymenu`=1) and `LongPressActions.run()` dispatches them: focus address bar (opens the
  native search/URL overlay), scroll top/bottom or page up/down (JS scroll), tab
  switching/creation/closing/duplication, toolbar panel, plus mapped `Features.run()`
  actions.
- `fullscreenContainer` for custom video views.
- `findBar` for find-in-page.
- Overlays in z-order: `tabPanel` → `searchOverlay` → `menuSheet` → `dialogs` (separate
  windows).

`layoutChrome()` places the two bar rows according to `Prefs.toolbarMode()`:
0 Sandwich (address top, nav bottom), 1 toolbar at top, 2 toolbar at bottom, 3 two-row
toolbar. It also adjusts the WebView margins for status bar, navigation bar, IME and the
bottom chrome, aligns the find bar, gives `TabPanel` the page-area top/bottom insets and
gives `SearchOverlay` the status-bar and max(IME, navigation-bar) insets. Bottom-anchored
rows, the page, the find bar and the Resources button are offset by the *tappable* part of
the navigation bar (`WindowInsets.Type.tappableElement()`, exposed as `Ui.navBlockInset`),
so 3-button navigation keeps the toolbar above the system buttons while gesture navigation
keeps the edge-to-edge layout; `MenuSheet` gets the same bottom inset so its
exit/collapse row stays reachable, and `SettingsActivity` pages, `CustomizeActivity` and
`QrScanActivity` pad their bottom edge by the same inset.

`applyTheme()` repaints the chrome/icons for the current palette. If the effective night
mode changes while the activity is paused, `onResume()` recreates the activity so the WebView
and all native views pick up the new palette cleanly.

### Toolbar modes and transitions

- Settings pages push/pop with 220 ms full-width horizontal slides. A shared
  `SwipeBackFrame` adds an interactive swipe-right back gesture from anywhere on the
  screen to Settings pages (including root back to the browser), Customization and
  Add-ons; the underlying page or activity is revealed while dragging and settles on
  release. `PageTransitions` applies the same -30% shift and 0.6 fade to the previous
  activity for separate settings screens and drives the synchronized open animation;
  Android 14+ predictive-back progress feeds the same animation. Dialogs close normally
  on back/outside tap; bottom sheets use `SheetDragFrame` for drag-down dismissal.
- Dialogs and the title-bar capsule popup open with 220 ms fade + 10% rise + 0.9 scale from
  the bottom pivot; close in 180 ms. `Dialogs.D.updateRows()` replaces the row list inside
  an existing dialog, used by the Site information and Ad blocking sheets so toggling an
  option refreshes that same sheet rather than stacking another one.
- Bottom sheets slide up 220 ms and down 180 ms.
- The paged menu sheet slides up over a full-screen 20% black dim; tabs/indicator dots stay
  in sync with `ViewPager2`. Before `root` becomes `VISIBLE`, `show()` cancels running
  animations and translates the sheet fully below the screen (using its measured height or
  screen height), then animates it to `0`; this prevents a first-frame flash at the final
  position. `dismiss()` leaves the sheet off-screen while hidden.

### Tab panel

`TabPanel` is a modal panel confined to the page-area rectangle between the top and bottom
chrome (its root has top/bottom margins, so it cannot draw over the nav bar):

- A translucent 12% black scrim covers only the page area and dismisses on tap.
- Panel background is the theme background at 80% (night) / 92% (day) alpha with 24dp top
  corners, 8dp top/bottom padding and no shadow.
- Rows are 48dp tall: 48dp icon box with 22dp glyph (globe or incognito ghost), 16sp title
  (bold accent when active), 48dp close target with 22dp icon and rounded-rect ripple.
- A separate 48dp centred "+" row sits below a capped list (max list height = page height −
  80dp), so it stays visible with many tabs.
- Opening fades the panel/scrim and rises the panel 60dp in 160ms with a
  `PathInterpolator(0.2, 0, 0, 1)`; closing reverses it (scrim 180ms) and is clipped to the
  page area. The tab button toggles it; outside tap, back, selecting/creating a tab, opening
  the menu or fullscreen dismisses it. Closing a tab from the panel uses `closeTab(index, true)`
  so the sheet stays open and refreshes around the automatically selected adjacent tab.

### Search overlay

`SearchOverlay` is a full-screen overlay with a `#40808080` scrim over the status bar/page
and a full-width panel pinned to the status bar (or bottom when the address bar is in a
bottom toolbar):

- Panel: 16dp rounded corners, theme background, 48dp search row; 16sp text; clear, expand
  and submit buttons are 48dp touch targets with 13dp padding and 22dp glyphs.
- Left: magnifier button opens the search engine chooser. Center: horizontal single-line
  `EditText` ("Search"), `InputType.TYPE_CLASS_TEXT | TYPE_TEXT_FLAG_NO_SUGGESTIONS`,
  `IME_ACTION_SEARCH | FLAG_NO_EXTRACT_UI`; clear button appears only while text is non-empty.
  The optional engine shortcut row is rebuilt on text changes and only shown when
  `MainActivity.shouldShowEngineBar()` allows it (home, search results pages, or non-URL
  input).
- Suggestions (up to 10) render inside the growing panel as 56dp rows (4dp vertical padding,
  48dp 22dp-glyph icon boxes): left magnifier, 14sp text, right fill-URL arrow that fills the
  field, row tap submits. The suggestion scroll height is capped at
  `availableHeight − 72dp − 48dp`; tapping below the panel (anywhere on the root scrim)
  cancels even while the field is focused.
- Opening/closing is a 240ms cross-fade only (no translation/scale), so the panel appears to
  replace the title bar.
- Expand swaps the single-line input (kept invisible to preserve the row) for a full-height
  multi-line editor below the row, hides suggestions and changes the icon to collapse;
  `ChangeBounds` with the same 0.2/0/0/1 path interpolator runs 220ms expanding and 180ms
  collapsing, while the new editor fades in over 150ms. The expanded panel fills from the
  status bar to the IME/navigation inset.

## Dialogs and sheets

`Dialogs` provides a chainable builder (`title`, `message`, `items`, `checks`, `input`,
`rows`, `header`, `positive/negative/neutral`, `sheet`, `show`).

- Non-sheet dialogs are centered windows whose width is `min(screenW, screenH) - 72dp`
  (capped at 300dp in landscape). The panel has a 24dp radius and no view elevation, avoiding
  halo artifacts at the corners. Background dim is 0.2.
- Sheets attach to the bottom, use 24dp top corners, no elevation and 0.35 dim.
- The full-screen scrim is a separate view inside the transparent dialog window. It fades in
  (220ms) and out (180ms) on its own while the panel keeps its enter/exit transition: dialogs
  fade/translate/scale 0.92–1, sheets fade/slide 6% of the window height. Closing waits for
  the panel animation before dismissing the window; drag-to-dismiss fades the scrim while the
  sheet slides away.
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

`BrowserTab` records the tab that opened it (`opener`) for manual new tabs, WebView
`target=_blank`/`window.open` tabs and internal-page tabs. `MainActivity.onBack()` closes
the current tab and selects the opener tab when the current tab has no page history and
the opener still exists, before the double-back exit handler.

`BrowserTab` wraps a `WebView` with:

- `WebSettings`: JavaScript, DOM storage, database, file access, user agent (global or
  per-site desktop), text zoom, mixed content/cookies policy, image blocking, and WebView
  back-forward cache when `BACK_FORWARD_CACHE` is supported.
- `WebViewClient`: URL loading, `shouldInterceptRequest` for internal origin and ad
  blocking, SSL error handling, error pages, history recording, favicon retrieval. Stale
  `onPageFinished` callbacks from a previous navigation are ignored, and `load()` /
  `reload()` mark `loading` immediately so the top-bar stop/reload icon is accurate.
- `WebChromeClient`: progress, title, favicon, file chooser, custom view (full screen
  video), permission requests, JS dialogs.
- JS bridge `window.jump.postMessage(secret, json)` exposed as `@JavascriptInterface`.
- Injection of the bridge secret, helper scripts, extension add-ons, service page scripts, reader extraction, find
  helpers and cosmetic ad-blocking CSS. Night mode leaves page `color-scheme` untouched;
  `BrowserTab` applies `WebSettingsCompat.setAlgorithmicDarkeningAllowed(night &&
  Prefs.forceDark())`, where `forceDark()` maps to the reference `nightcss` key (legacy
  `force_dark` is migrated), so light-only sites are algorithmically darkened only when
  Settings → Night mode → Force dark operation for web contents is on. The activity
  `uiMode` override still drives `prefers-color-scheme` for sites with their own dark CSS.
- Long-press context handling for links and images (open in new/background/incognito tab,
  copy, share, download, save image, copy image via canvas, search by image, mark as ad).

Tabs are lazy: a tab starts with a pending URL and creates its WebView only on first
selection (`BrowserTab.ensureWeb()`); restored tabs remain WebView-free until shown.
Hidden tabs are paused (`WebView.onPause()`) and resumed when selected so background tabs
do not keep timers/renderers busy. Per-tab network logs and sniffed resources are bounded
to 200 entries and thread-safe; blocked-request counts are batched into one preference
write every 400 ms. Normal and incognito tab lists exist separately, but enabling incognito converts
all open tabs into incognito (`BrowserTab.incognito` is mutable and retagged), so the same
tabs stay open with ghost icons and history recording off. Exiting incognito asks Keep tabs
(moves them back to normal mode) or Close tabs (destroys them, clears cookies and opens a
fresh normal home tab); Cancel stays. Session persistence saves normal tab URLs (including
internal `jump://` pages) to `last_session` and restores them on startup by default;
incognito tabs are never restored. Session and browser data are local-only: the manifest
disables Auto Backup (`allowBackup="false"`, `fullBackupContent="false"`) and
`res/xml/data_extraction_rules.xml` excludes every domain from both cloud backup and
device-to-device transfer, so a fresh install starts with one homepage tab rather than a
restored backup session. The **Tabs** item in Settings → General → Clear data on
exit (`cleardataonexit2` bit 64, `Prefs.clearTabsOnExit()`) clears the saved session and
prevents restore on exit; leaving it unchecked keeps tabs across app closes. When the
activity finishes normally (or is destroyed outside a configuration change / `recreate()`),
`MainActivity.runClearOnExit()` applies the `cleardataonexit2` data mask through
`Features.applyClearData(a, mask, false)` and the Tabs bit before tabs are destroyed;
explicit exits also run it in `performExit()`, guarded so it fires only once.

## Internal pages and bridge

Internal pages are served from the synthetic origin `https://jump.internal/<page>` through
`shouldInterceptRequest`, so they behave like normal web pages while staying local. Their
public, user-facing URLs are clean `jump://` addresses (`jump://bookmarks`,
`jump://history`, `jump://downloads`, `jump://saved`, `jump://resources`, `jump://log`,
`jump://source`, plus `about:home` for the homepage). `BrowserTab.load`,
`InternalPages.toPublicUrl`/`toInternalUrl`, `onPageStarted`/`onPageFinished` and
`doUpdateVisitedHistory` translate between the public `jump://` form stored in
`BrowserTab.url` and the synthetic origin loaded by the WebView. `jump://` links are
handled by `InternalPages.handleSpecial`; legacy `jump://downloader`, `jump://offline`,
`jump://favorites` and `jump://res` aliases normalise to the canonical names, and
`https://jump.internal/...` URLs typed directly are accepted as internal aliases; the
bare origin maps to `about:home` and unknown internal paths serve a local 404 page.
`shouldInterceptRequest` never returns null for an internal URL. If a real network load
fails, `BrowserTab.onReceivedError` sets `errorPage`/`failedUrl`, keeps the original URL
in `BrowserTab.url` and loads the inline error page with a null base; `reload()` and the
error page's `jump://reload` link both call `load(failedUrl)` to retry the original URL.
The Downloads page is a dynamic generated web page: `InternalPages.downloadsJson()`
serialises each task (title, category, status, size, percent, path, URL) and
`window.__jumpUpdateDownloads(...)` re-renders the list in place, preserving search,
category filter and edit selection while progress updates without reloading the WebView.
Its category chips mirror the reference order (All, Documents, Archives, APK, Images,
Video, Audio, Others) with `InternalPages.downloadCategory()` classifying by MIME type and
extension; items are grouped by day. The page supports search, `New` URL download dialog,
per-item actions (Open, Re-download/Retry, Copy link, Share, Delete/Cancel), and Edit mode
with multi-select plus Select all / Delete(count) / Done and explicit native delete
confirmations. Bridge action `203` handles these via `Features.onInternalAction()`
(`new-download`, `redownload-download`, `copy-download-link`, `share-download`,
`delete-download`, `delete-downloads`); `Downloader.deleteAll()` removes tasks/files and
notifies once.
Internal pages (bookmarks/favorites, history, downloads, saved pages, resources, network
log, view source) all follow one opening rule via `MainActivity.openInternalFrom(tab, url)`
and the `BrowserTab.Host.openInternalPage` callback: if the current tab is the homepage
(`BrowserTab.isHome()`, i.e. no real URL loaded) the page replaces that empty tab;
otherwise the page opens in a new foreground tab (respecting incognito). This applies to
the main menu, long-press actions, the home logo, internal links, resources/network-log
results, view source and typed `jump://` page addresses.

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
- Styling uses CSS variables for day/night text, hints and borders; the default Jump logo
  is the compressed 640×384 wide 5:3 orange kangaroo banner at `assets/jump_logo.webp`,
  embedded as a base64 data URI and displayed at 160×96dp with `pointer-events:none`.
  The homepage logo anchor (`jump://bookmarks`) is suppressed from long-press menus, and
  context-menu sheets shorten/avoid full `data:` URLs in titles and headers.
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
- Accent: restrained orange drawn from the logo `#E63B12` — `#C43E18` light / `#E06B47` dark; used for switches, checks, dialog action buttons, progress, active labels, selection and reader links only, leaving neutral surfaces unchanged.
- Field background: `#2D2D2D` dark / `#EFEFEF` light.

Activity themes: `Theme.Jump` parents `Theme.Material.NoActionBar` and `Theme.Jump.Light`
parents `Theme.Material.Light.NoActionBar`; `Theme.applyActivityTheme(Activity)` picks one
from `Theme.isNight()` before `super.onCreate()` (used by `MainActivity` and
`CustomizeActivity`) so WebView `prefers-color-scheme` matches Jump's theme.
`Ui.edgeToEdge` keeps the status and navigation bars transparent and disables the platform
navigation-bar contrast scrim (API 29+), so the app's own background — and any overlay dim
drawn over it — shows through instead of Android's black scrim. The bar icon appearance is
applied again from a posted callback because `WindowInsetsController` only accepts it once the
window is attached; without that Settings, Customization and Add-ons drew the platform's
contrast scrim with light icons over the navigation bar.

`Dialogs` windows (`FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`, transparent bar colours,
a transparent window background with an in-window scrim view and no `FLAG_DIM_BEHIND`) span
the whole display, so their scrim also covers the strip behind the system bars. That keeps the bars dimmed together
with the page while the navigation button icons keep their contrast — the platform dim layer
stops at the bars and fades the icons — and lets a bottom sheet continue its own surface
behind the navigation bar, padded by `Ui.navBlockInset` (minimum 8dp) for the buttons. Dialog
panels add `Ui.imeBottom` so the keyboard never covers them.

Launcher icons use pixel-identical lossless WebP versions of the orange squircle kangaroo
artwork: legacy `mipmap-*/ic_launcher.webp` (48–192 px) and adaptive layers in
`drawable-xxxhdpi/ic_launcher_foreground.webp` / `ic_launcher_background.webp` referenced
by `mipmap-anydpi-v26/ic_launcher.xml`.

Icons are vector XML files in `app/src/main/res/drawable/ic_*.xml` on a 96×96 viewport with
a 5.923-unit round stroke (the forward chevron and down chevron are rotated variants of the
back chevron). `Icons.get(context, id, color, size)` loads the matching resource, mutates it
and applies a tint; bar/search icons are laid out as 48dp touch targets with 13dp padding and
`FIT_CENTER` so the visible glyph is 22dp. `HtmlIcons` provides inline SVG equivalents for
generated HTML. `ic_collapse` (`an.xml`) and `ic_fill_url` (`bk.xml`) were added for the
expanded search state and suggestion fill-in button.

## Data layer

- `Prefs` wraps `SharedPreferences("jump_prefs")` with typed accessors. Defaults and key
  names cover search, home/appearance, toolbar layout, night mode, reader, downloads,
  privacy, per-site rules, menu customisation, long-press actions (`keyback`=2 scroll to
  top, `keyforward`=3 scroll to bottom, `keyhome`=4 focus address bar, `keytab`=5 new tab,
  `keymenu`=1 reload) and counters.
- `Data` uses SQLite (`jump.db`, schema version 6) with tables for bookmarks/favorites,
  history, downloads, per-site rules, encrypted passwords, persisted sniffed resources,
  add-on repositories, installed add-ons and per-add-on storage (`addon_storage`, keyed by
  add-on id and key); URL/time indexes accelerate history lookups, history is pruned to the
  latest 5000 entries, sniffed resources are keyed by source page (latest 30 pages, 200
  items each), and site flags/site UA are cached in memory and invalidated on writes.
- `Passwords` encrypts stored passwords with an Android Keystore AES-GCM key, captures
  submitted login forms via injected JS (action 800), and fills saved credentials on chip
  tap (action 801) through `BrowserTab.applyPasswordTools()`. Never-save hosts live in
  `Prefs`; Settings → General → Password manager lists/copies/deletes entries.
- `AdBlock` parses rules into host/pattern matchers and cosmetic selectors (including
  built-in cosmetic selectors when built-in filters are on), tracks blocked count and saved
  bytes, and persists user filters. Per-request matching uses in-memory snapshots and a
  tab-cached per-site flag instead of touching SQLite or the filesystem.
- `SiteConf` stores per-site overrides keyed by host (desktop, JavaScript, ad blocking,
  images, cookies) and supports resetting rules; per-site cookie blocking clears cookies for
  the site and disables `document.cookie`.
- `Cookies` applies third-party cookie policy, Do Not Track / Global Privacy Control request
  headers and shims, per-site cookie clearing, and clears data by mask (cache, form data,
  history, web storage, cookies, app cache).
- `Downloader` starts downloads via `DownloadManager`, polls progress into `Data` (only
  notifying the UI when progress/status changes), resolves filenames/MIME types, handles
  blob/data URLs, and opens files through a FileProvider-safe intent.
- `SearchOverlay` cancels stale suggestion connections when the query changes or the panel
  closes and releases its executor with the activity.
- `QrScanActivity` reuses a single ZXing reader/hints/byte buffer and releases the camera
  on pause.
- `Engines` lists built-in search engines (ordered by locale), query templates, suggestion
  URLs and response parsers; custom search URL overrides the template.
- `Ua` maps user-agent presets (Android phone/tablet, custom, iPad, iPhone, macOS, Symbian,
  Windows Chrome, IE11) to UA strings.

## Settings, customization and extras

- `BrowserTab` applies the optional force-zoom viewport override on page load and when
  returning from Settings, restoring the original meta content when disabled. It also
  reports WebView scroll deltas and non-link page taps to `MainActivity` for auto-hide
  toolbars.
- `MainActivity` supports three auto-hide modes (`Prefs.autoHide()`): always show, scroll
  hide/show and tap hide/show; hiding animates both bars off-screen while scaling the
  WebView margins over 260ms, and navigation resets them to visible. When the auto-sniffer
  setting is on, a floating Resources button appears over the page once `BrowserTab` has
  sniffed DOM or network media URLs; long-pressing it sets `sniffDismissed` for the page
  with haptic feedback. Sniffed items are persisted per page URL in `Data`, and the
  `jump://resources?src=...` page opens each item in a new tab (`&new=1`) so the resources
  page and its list survive navigation, reload and session restore. Custom Tabs intents are detected via the
  `android.support.customtabs` / `androidx.browser.customtabs` `extra.SESSION` extras;
  unless disabled they open a single-tab minimal chrome mode (close button replaces the
  site icon, bottom navigation hidden) and optionally pass through `jump://redirect`.
- `SettingsActivity` builds its pages programmatically. The home page has a search field and
  category rows (General, Customization, Privacy, Advanced, Add-ons, About); sub-pages support text rows, toggles, choice dialogs, input dialogs,
  checkbox masks and destructive confirmations. Search indexes every settings row and opens
  the matching page. Navigation uses a page stack so back pops one level with slide
  animations. User scripts are provided by the native Userscripts service add-on
  (`services/userscripts` in `algehq/jump-addons`), whose `settings_entry` adds a Scripts row
  to Settings home. Placeholder pages/rows (Password manager, Language, subscriptions, Report
  abuse, Custom Tabs, auto-hide/search toolbar, force zoom, auto sniffer) are not shown;
  Night filter, reader theme/confirmation, full-screen, orientation, custom context menus
  and the custom search URL are wired to real behaviour, and double-back exits after the
  second press. About shows Jump Browser, the From Alge.dev credit (the Alge.dev wordmark
  opens `https://alge.dev` in a new Jump tab), version, accurate terms/privacy copy and the
  GPL-3.0-or-later plus dependency/font (Fraunces OFL) license notices. About's GitHub row
  and internal-page `intent://` / `external:` http(s) links open inside Jump, not in
  another browser.
- Toolbars settings includes "Long-press actions": five rows (Back, Forward, Home, Tab,
  Menu buttons) showing the current action label; each opens a scrollable single-choice
  dialog listing `LongPressActions` labels and persists the chosen id through `Prefs` before
  rebuilding the page.
- `CustomizeActivity` shows a live preview of the home page inside a WebView and offers four
  tab groups (Logo, Search bar, Background, Favorites) plus Advanced custom CSS. Changes are
  applied immediately to preferences and the preview, and the preview WebView is paused /
  destroyed with the activity.
- `QrScanActivity` handles camera permission, opens Camera2, decodes QR frames with ZXing
  and supports torch toggling on the active capture session. Results are opened in the
  browser or shown/copied if text.
- Intents handled by `MainActivity`: launcher, `VIEW` http/https/text/html, `SEND` text,
  `WEB_SEARCH`, `PROCESS_TEXT`, plus internal `jump://` URLs.

## Build and size engineering

- `app/build.gradle`: Java 17, AGP 8.13.2, compile/target 36, minSdk 26, dependency set
  limited to AndroidX Core, Activity, RecyclerView, ViewPager2, WebKit and
  `com.google.zxing:core:3.5.3`. Kotlin stdlib transitive versions are aligned to 1.8.22;
  unused Kotlin metadata resources are excluded from packaging.
- Release build: `minifyEnabled true`, `shrinkResources true`,
  `proguard-android-optimize.txt` + `app/proguard-rules.pro`. Keep rules preserve
  `@JavascriptInterface` methods, manifest entry points by class name/constructor, and
  AIDL interfaces, without pinning activity fields or methods. R8 keep rules stay narrow
  (no package-wide ZXing or WebKit keeps); the QR scanner uses ZXing's QR reader directly
  so unused barcode formats are stripped.
- Bundled raster assets (launcher icons and homepage logo) are pixel-identical lossless
  WebP files; `resources.arsc` and the baseline profile stay stored as Android requires.
- `packaging.resources.excludes` removes `META-INF/*.version`, license and notice files.
- `resourceConfigurations += ["en"]` keeps only English resources.
- Optional `keystore.properties` in the repo root (`storeFile`, `storePassword`, `keyAlias`,
  `keyPassword`) replaces the default debug signing config; without it the release APK is
  signed with the debug keystore for local installs.
- `.github/workflows/ci.yml` validates version sources and `CHANGELOG.md`, enforces a
  `versionCode` bump on pushes to `master` (except `ci(release):`/`docs(release):`
  commits), runs unit tests and uploads the debug APK.
- `.github/workflows/release.yml` runs on `vX.Y.Z` tags or manual dispatch with an existing
  tag: validates the tag against `app/build.gradle`, `JumpApp.VERSION` and `CHANGELOG.md`,
  builds the release APK, repacks it with `scripts/repack_apk.py` (zopfli), re-signs it with
  the configured signing key, and publishes a GitHub Release containing
  `Jump-<version>.apk`, `SHA256SUMS.txt` and the changelog section. Signed with the debug key
  with a warning if the four `RELEASE_*` signing secrets are not configured.

## Versioning and changelog

Jump has its own version line starting at `0.1.0`:

- `versionCode` / `versionName` in `app/build.gradle`.
- `JumpApp.VERSION` used by Settings → About and debugging info.
- `CHANGELOG.md` records user-visible changes per version.

For each user-visible change, bump the version (patch for fixes, minor for features) and add
a changelog entry under the new version. Release APK artifacts are named
`Jump-<version>-release.apk` (gitignored).
