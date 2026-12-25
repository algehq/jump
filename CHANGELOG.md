# Changelog

All notable changes to Jump Browser are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and Jump uses
its own semantic-ish version line starting from `0.1.0` (independent of any other app's
versioning).

## [0.20.2] — 2026-12-25

### Changed
- The Add-ons detail sheet no longer repeats service endpoints and tokens or adds copy
  buttons for them; service add-ons with a native screen show that information there. The
  installed list status is simply "Running" again.

## [0.20.1] — 2026-12-25

### Fixed
- Clipboard actions on Android 13 and newer no longer show Jump's toast on top of the
  system's own "Copied" confirmation. Jump's in-app toast still confirms copies on older
  Android releases.
- The Add-ons detail sheet shows the MCP server's network endpoint (the address reachable
  from the device's local network) alongside the localhost endpoint, with a copy action.

## [0.20.0] — 2026-12-25

### Added
- The `toast` browser-control command lets authorized service add-ons show Jump's in-app
  toast (the same capsule as the extension bridge's `ui.toast`) while the browser is
  visible. The MCP Server add-on exposes it as `browser_toast`, and its own screen now draws
  the same capsule instead of the platform toast and disables actions that are not available.

## [0.19.0] — 2026-12-25

### Added
- Automation sessions for authorized service add-ons. The new `browser.automation`
  permission gates `automation_start`, `automation_stop` and `automation_status`; a visible
  session focuses the real Jump tab while a background session keeps the same tab alive
  without pausing background tabs. The MCP Server add-on gains a native control screen and
  visible/background session tools.

### Changed
- Add-on sources and catalog tooling moved to the separate
  [algehq/jump-addons](https://github.com/algehq/jump-addons) repository. This repository
  keeps the host runtime, the `addon-api` contracts and the developer guide, and no longer
  builds the reference add-ons.

## [0.18.6] — 2026-12-24

### Changed
- Reduced the release APK footprint again. R8 now only pins manifest entry points by
  class name and constructor instead of keeping every field and method on the activities,
  and the bundled launcher icons and homepage logo are stored as pixel-identical lossless
  WebP images instead of PNG.

## [0.18.5] — 2026-12-24

### Changed
- Restored the branded launch splash and matching system launch window for normal
  app-drawer/launcher starts. Opening Jump from another app (links, shares, search, custom
  tabs or explicit external intents) now uses a transparent icon-free no-splash theme and
  skips the branded overlay entirely.

## [0.18.4] — 2026-12-24

### Changed
- Reorganized the Add-ons screen for large catalogs. Store now has a persistent compact
  toolbar with add-on search, All/Extensions/Services filter chips, a repository picker
  sheet, and compact Add repository / Install file / Refresh controls. Provider groups are
  collapsible with result counts and keep a per-repository remove action. Installed also
  gains search for finding extensions and services quickly.

## [0.18.3] — 2026-12-24

### Changed
- Removed the branded in-app launch splash and the system launch preview/splash window.
  Jump Browser now opens directly to the browser with no Jump mark, title, credit, system
  launcher icon, or delayed tab setup on cold start.

## [0.18.2] — 2026-12-24

### Added
- Repository links can open Jump directly (`jump://addons/repo?url=<repo.json URL>`, or
  `jump://addons?repo=<URL>`). Jump opens the Store and asks for confirmation before adding
  the repository; already-added repositories just open the Store.

## [0.18.1] — 2026-12-24

### Added
- Direct add-on install links (`jump://addons/install?repo=<repo>&id=<id>`) fetch the
  repository transiently, verify the add-on and show the normal permission confirmation
  without adding the repository to the Store.
- Store → **Install from file** lets users pick an extension ZIP from device storage. The
  extension is validated and installed as a restricted, disabled add-on until the user
  reviews it and chooses Unrestrict.

## [0.18.0] — 2026-12-24

### Added
- Jump now discovers service add-ons that are already installed on the device (leftover
  packages or separate APK installs) and extension folders left without a database record.
  Externally installed add-ons are listed as **Restricted** and stay disabled and
  unauthorized until the user explicitly unrestricts and trusts them.

## [0.17.3] — 2026-12-24

### Fixed
- The add-on store no longer blanks a provider's list or crashes when installing a service
  add-on. Pending and freshly installed service records without a persisted manifest now
  fall back to the repository icon instead of throwing a `NullPointerException` while
  rebuilding the store list, and install callbacks no longer render into a closing screen.

## [0.17.2] — 2026-12-24

### Fixed
- Dialogs and bottom sheets now fade only their dimmed background scrim while the panel
  keeps its own enter/exit transition, instead of scaling or sliding the scrim along with
  it. Closing waits for both transitions and presents a final transparent frame before
  removing the window, so dismissal stays smooth without flicker.

## [0.17.1] — 2026-12-24

### Fixed
- A fresh install no longer restores tabs from Android Auto Backup. Jump disables app
  data backup and device-to-device transfer (including session preferences), so a clean
  install always opens a single homepage tab instead of a previous session's tabs.

## [0.17.0] — 2026-12-24

### Added
- The "Alge.dev" wordmark on Settings → About is now clickable and opens
  `https://alge.dev` in a new Jump tab.
- In-app web links (About → GitHub, `intent://` and external http/https links handled by
  internal pages) now open inside Jump instead of handing off to a browser chooser.

### Fixed
- The launcher mark in the splash and Settings → About now loads the full-resolution
  432px artwork without density-bucket downscaling, so it renders sharp instead of
  pixelated.

## [0.16.4] — 2026-12-24

### Changed
- Settings → About now shows "Jump Browser" slightly larger and the "From Alge.dev"
  credit smaller than the version line.

## [0.16.3] — 2026-12-24

### Changed
- Slightly reduced the splash credit size.
- Updated Settings → About with the Jump Browser name, "From Alge.dev" branding, version
  label, accurate privacy/terms copy, and the Fraunces font OFL notice.

## [0.16.2] — 2026-12-24

### Changed
- The splash credit's "Alge.dev" text now uses the Alge.dev palette: Bloom (`#86C25E`)
  in night mode and Frond (`#4E862E`) in day mode for contrast.

## [0.16.1] — 2026-12-24

### Changed
- The splash title "Jump Browser" now uses the same Fraunces Semibold font as the
  "Alge.dev" credit; the subset now covers both labels.

## [0.16.0] — 2026-12-24

### Changed
- The splash screen now shows the app name as "Jump Browser" in a regular system font,
  with "From " in muted regular text and "Alge.dev" in the theme accent using Fraunces
  Semibold (subset embedded as a ~6 KB font resource; OFL notice included).

## [0.15.2] — 2026-12-24

### Changed
- The system launch screen no longer paints the default launcher icon; it shows only the
  matching day/night background and hands off directly to the branded splash.
- The branded splash is now the first frame: initial tab/WebView setup and WebView provider
  initialization run after the first draw behind the splash, so startup feels faster and the
  custom splash replaces the default system splash visually.
- "From Alge.dev" on the splash uses the app accent colour (orange in day/night) and a
  semibold typeface.

## [0.15.1] — 2026-12-24

### Changed
- The branded launch splash now enforces a standard one-second (1000 ms) minimum visible
  duration after the Android 12+ system splash exits before fading into the browser, so the
  Jump mark and "From Alge.dev" line are readable on fast cold starts.
- The system launch screen keeps the standard launcher icon on the matching day/night
  background instead of showing a blank window while the browser starts.

## [0.15.0] — 2026-12-24

### Added
- Branded launch splash screen with the Jump mark, title and "From Alge.dev" line over
  the day/night background. It appears briefly on fresh launches and fades into the
  browser while the app loads underneath.
- Android 12+ launch themes now use the matching day/night splash background with the
  platform's default icon hidden, so startup flows cleanly into the in-app splash.

## [0.14.6] — 2026-12-23

### Fixed
- A bottom sheet now continues its own surface behind the navigation bar, so the sheet and
  the navigation buttons read as one panel in day (white) and night (sheet background) mode
  instead of showing the dimmed page underneath.
- Dialog and sheet windows span the whole display and paint their own scrim, so the status
  and navigation bars dim with the page and the navigation button icons keep their normal
  contrast; the platform dim no longer leaves the strips bright or fades the icons.
- Settings, Customization and Add-ons no longer draw Android's contrast scrim over the
  navigation bar with light icons in day mode; the bar appearance is applied once the
  window is attached.

## [0.14.5] — 2026-12-23

### Fixed
- The status and navigation bars now dim together with the rest of the screen when the
  search overlay, a bottom sheet or a dialog is open. A dialog window painted those strips
  opaque because it lacked the system-bar background flag, which left them bright while
  the content dimmed; they now use the dimmed app background with matching icon contrast.

## [0.14.4] — 2026-12-23

### Changed
- The system navigation bar now follows the app theme instead of Android's dark contrast
  scrim: with 3-button navigation it is painted with the app background in both day and
  night mode, while gesture navigation keeps a transparent bar so pages still draw behind
  it. The Settings, Customization and Add-ons screens use the same treatment.

## [0.14.3] — 2026-12-23

### Fixed
- The bottom toolbar no longer sits underneath the system navigation bar on phones that
  use 3-button navigation. The address and navigation rows, the page, find bar and
  Resources button are offset by the tappable part of the navigation bar, and the menu
  sheet, Settings pages, Customization tab strip and QR torch button stay reachable above
  it. Gesture-navigation phones keep the edge-to-edge layout.

## [0.14.2] — 2026-12-23

### Changed
- Updated project repository links, About → GitHub and add-on repository metadata to
  the new `algehq/jump` organization.

## [0.14.1] — 2026-12-23

### Fixed
- Long-pressing an image that is also a link now opens a combined context sheet with
  both the link actions and the image actions instead of only the image menu.

## [0.14.0] — 2026-12-23

### Added
- Add-on manifests accept an optional `icon` name (e.g. `code`, `tools`, `shield`,
  `globe`, `folder`) used for Settings rows, Add-ons list cards and detail sheet headers.
  The Userscripts add-on declares `source`, and the Add-ons Settings row uses `tools` so
  the two entries no longer share the same icon. Userscripts add-on version 1.0.3.

## [0.13.3] — 2026-12-23

### Changed
- Matched the Userscripts add-on UI to Jump's theme and controls: rounded-rectangle and
  circular ripples, 44dp pill actions, 24dp dialogs with Jump's animation and button
  metrics, 40×22dp animated switches, app-style empty state and list rows, and day/night
  window styling. Userscripts add-on version 1.0.2.

## [0.13.2] — 2026-12-23

### Changed
- Simplified the Userscripts add-on interface copy, removed third-party branding and
  trimmed the default script template and help text. Userscripts add-on version 1.0.1.

## [0.13.1] — 2026-12-23

### Fixed
- Opening a link in the browser while Settings, Customization or Add-ons is open no
  longer leaves the browser page shifted left with a blank strip on the right; the
  previous-page transition state resets whenever the browser is resumed directly.

## [0.13.0] — 2026-12-23

### Changed
- Removed the WebView-based add-on page (`AddonPageActivity` and `options_page`); add-on
  UI is now native.
- Service add-ons can expose their own native Android UI through `ui_activity` and
  `createUiToken()` (a single-use launch token), and declare a `settings_entry`/`settings_sub`
  that adds a native row to the Settings home page.
- Added `getPageScripts(url)` to the add-on service AIDL, gated by the new `page.scripts`
  permission, so service add-ons can inject matching scripts into pages.
- Converted Userscripts (`addons/scripts`) into a native service APK with its own Android
  list/editor UI, line numbers, metadata help, validation, app-private storage and GM_*
  helpers; it adds a **Scripts** row to Settings and opens from Add-ons → Userscripts.

## [0.12.0] — 2026-12-23

### Added
- Add-on API v2: extension add-ons can declare an `options_page` HTML/JS UI opened in a
  native Add-on page activity with swipe-back, local asset serving and blocked external
  subresources.
- Permission-checked add-on host bridge (`JumpAddonHost`) with per-add-on tokens, isolated
  storage, tabs, browser control, UI toasts, clipboard, preferences, HTTP requests and
  add-on file reading. Install/update dialogs list requested permissions before confirming.
- Userscripts add-on (`addons/scripts`): script list and editor with
  default template, line numbers, live metadata hints, metadata/API help sheet, validation,
  enable switches, delete, match/exclude rules, GM_* helpers and storage.
- Expanded browser-control commands for authorized service add-ons: `new_tab`,
  `close_tab`, `activate_tab`, `open_settings`, `open_addons` and `open_internal`.

### Changed
- User scripts moved out of the core browser into the Userscripts add-on; the Settings
  Scripts page and built-in script storage/injection were removed. The browser menu's
  Scripts action (when enabled in Customize menu) opens the add-on page (or Add-ons when
  it is not installed).
- Data schema v6 adds per-add-on storage; uninstalling an extension clears its storage.

## [0.11.2] — 2026-12-23

### Changed
- Reduced the release APK by removing unused AndroidX Fragment code, narrowing R8 keep
  rules for ZXing and AndroidX WebKit, decoding QR codes with ZXing's QR reader only, and
  excluding unused Kotlin metadata resources. The size budget is now under 700 KB.

## [0.11.1] — 2026-12-23

### Fixed
- Opening Settings, Customization and Add-ons now animates the page from the right while
  the previous page shifts and fades left in sync, matching nested Settings page
  transitions instead of applying a separate window push.
- Dialogs no longer slide sideways when swiping or pressing back; back and manual close
  dismiss them normally, and tapping outside dismisses both dialogs and sheets again.
- Bottom sheets dismiss by dragging down instead of sideways; outside tap and back close
  them normally.

## [0.11.0] — 2026-12-23

### Added
- Interactive swipe-right back gesture from anywhere on the screen on Settings pages,
  Customization, Add-ons and dialogs/sheets: the page or dialog follows the finger,
  reveals the previous page or browser behind it with the same shift-and-fade depth
  transition as nested Settings pages, snaps back when released early, and completes the
  back navigation when dragged past the threshold.
- Add-on platform foundation with a native Add-ons screen (Settings → Add-ons or
  `jump://addons`) matching Jump's flat Via-style lists: Installed and Store tabs,
  separate Extensions and Services lists, provider-grouped store sections, detail sheets
  with endpoint/token copy actions, and add GitHub or direct repository index URLs,
  refresh repositories, and install/update/enable/disable/uninstall add-ons. Rows and
  typography follow the Settings list metrics, with restrained neutral status lines.
- Extension add-ons: ZIP packages with an `addon.json` manifest, content
  scripts and CSS injected into matching pages, SHA-256 verification and safe ZIP
  extraction.
- Service add-ons: APK packages bound over AIDL, with signer pinning, a
  `browser.control` permission and lifecycle state shown in the Add-ons screen.
- Sample browser extension (`addons/sample-extension`) that adds a small floating page
  badge with a page-info panel.
- MCP Server service add-on (`addons/mcp-server`) that exposes a localhost-only Streamable
  HTTP MCP endpoint with bearer-token auth and browser control tools (tabs, navigation,
  page text/HTML, click, type, evaluate).
- Add-on architecture and repository format documentation (now `ADDONS.md`).

### Fixed
- Enabling extension or service add-ons from the Add-ons screen now persists instead of
  leaving them disabled.
- Bound service add-ons stay responsive while Jump is open on OEM builds that freeze
  background processes.
- Add-ons refresh and repository actions show progress, failed repository entries keep
  their URL for retry, lists keep their scroll position without jumping, extension
  switches animate in place, pending service installs can be checked or removed,
  service add-on uninstall opens Android's uninstaller reliably, and
  cancelled/uninstalled service packages reconcile cleanly instead of leaving stale
  records.

## [0.10.0] — 2026-12-22

### Fixed
- Going back now restores the previous page from WebView's back-forward cache
  without reloading it when the system WebView supports it.
- Focusing the address bar on a search engine results page (including image, video,
  news and other search verticals, and custom engines) shows only the searched text
  instead of the full results URL.
- The search-engine shortcut pills under the search field are only shown on the homepage,
  on search engine results pages, or while the address bar is empty or contains a
  non-URL search query (known search-engine URL formats are allowed); they stay hidden
  while editing an ordinary website URL.
- The Resources page opens sniffed items in a new tab, keeping the resources list in its
  original tab. Sniffed items are persisted in SQLite per source page, so reloading the
  page or restarting the browser keeps them available.
- Going back from a tab that was opened from another tab (manually, via `target="_blank"`,
  `window.open`, or internal pages) closes that tab and returns to the originating tab
  instead of prompting to exit the browser when the new tab has no page history.
- Closing a tab from the tab panel keeps the tab sheet open while the current tab switches
  to the adjacent tab automatically.

## [0.9.0] — 2026-12-22

### Added
- Advanced → Enable force zoom overrides viewport `user-scalable=no` / maximum-scale
  restrictions so pages can be pinch-zoomed; the original viewport is restored when the
  option is turned off.
- Toolbars settings → Enable search toolbar shows a scrollable row of search-engine
  shortcuts under the search field; tapping a shortcut switches the engine and refreshes
  suggestions.
- Toolbars settings → Auto-hide toolbars works: Always show, Scroll to hide/show (hides
  the address and navigation bars while scrolling down and restores them on scroll up), and
  Press to hide/show (tapping non-interactive page content toggles the bars). The bars and
  page margins animate over 260ms while the status bar stays visible and content stays below
  it.
- Advanced → Show sniffer button automatically scans page media and network media requests
  and shows a floating Resources button when something is found; tapping it opens the
  resource list.
- Advanced → Disable Custom Tabs and Skip redirect page when third-party apps open links
  via Custom Tabs are functional: Custom Tabs intents open in a single-tab minimal chrome
  (close button in the address bar, no bottom navigation) unless disabled, and optionally
  pass through a short internal redirect page unless skipped.

- Password manager: General → Password manager offers to save login credentials submitted
  on web forms, stores passwords encrypted with an Android Keystore AES-GCM key, lists and
  deletes saved passwords, copies passwords, and manages sites that never save passwords.
  Saved sites show an in-page "Fill password" chip on login forms; tapping it fills the
  matching username and password.

### Fixed
- The floating automatic resource-sniffer button no longer draws above the bottom menu
  sheet or other overlays.
- Long-pressing the floating resource-sniffer button hides it for the current page with
  haptic feedback.
- Upgrading an existing 0.8.x database to the password-manager schema no longer crashes on
  startup (the password table is created before its index).

## [0.8.1] — 2026-12-22

### Changed
- Licensed Jump Browser under the GNU General Public License v3.0 or later, added the full
  `LICENSE` file (also attached to future releases), and removed the README project layout.
- Settings → About → Open source licenses now shows Jump's GPL notice alongside the
  dependency licenses.

## [0.8.0] — 2026-12-22

### Changed
- Lazy tabs now really defer WebView creation until they are first shown, and hidden tabs
  are paused while another tab is foreground so many open tabs no longer keep renderer
  processes and timers busy. Removed per-tab favicon bitmap retention and unused
  blocked-URL lists to keep memory flat as tabs and pages accumulate.
- Removed placeholder and non-functional settings: Password manager, Language, filter
  subscriptions, Report abuse, Enable force zoom, automatic sniffer button, Custom Tabs
  toggles, auto-hide toolbars, search toolbar, Help us translate, and the static
  follow-system row. Search engine now lives directly in Settings → General.
- Remaining settings now take effect: Night filter dims pages in night mode, Reader mode
  honours its theme color and confirmation option, Full-screen and Orientation apply on
  startup/return from Settings, Customize context menu filters the link/image sheets, and
  the custom search URL is its own search-engine choice.
- Home customization fixes: removed the unsupported Picture logo style, search-bar corner
  radius no longer rewrites custom CSS, favorites icon size updates both width and height,
  background URLs are validated/escaped, the preview WebView is released on exit, and the
  home tab refreshes after customization changes.

### Fixed
- Long-running tabs stay responsive: per-tab network logs are bounded and thread-safe,
  blocked-request counters are batched into one preference write, per-site rules and user
  scripts are cached, history is indexed/pruned, built-in cosmetic ad filters are applied,
  stale suggestion requests are cancelled, source pages are capped in an LRU cache, and
  download polling only pushes UI updates when progress actually changes.
- Per-site settings (desktop, JavaScript, images, ad blocking, cookies) are refreshed when
  navigating between sites, including redirects; per-site image blocking and cookie
  blocking now apply.
- QR scanner reuses its ZXing reader and releases the camera when paused.
- Read-aloud clears its speaking state when playback finishes.
- Double-back now exits reliably instead of repeating the "Press one more time to exit"
  toast (the timestamp was truncated to an int); About links to the Jump repository.

## [0.7.0] — 2026-12-21

### Changed
- Homepage default logo now uses the wide 5:3 orange kangaroo banner instead of the
  square squircle logo. The source 2560×1536 PNG was resized to 640×384 and
  palette-compressed from ~204 KB to ~11 KB (`assets/jump_logo.png`), then rendered at
  160×96dp as a data URI with `pointer-events:none` so it keeps its brand orange/white
  colours under algorithmic darkening.

### Fixed
- Long-pressing the homepage logo no longer opens a context menu. The old `<img>` inside
  the bookmarks anchor exposed its base64 data URI to the WebView hit test, which the
  long-press handler treated as a link; the huge data URI made the sheet slow to open.
  The homepage logo now ignores image hit-testing and its `jump://bookmarks` anchor is
  excluded from long-press menus on the homepage (tapping still opens Bookmarks).
- Image links on other pages now open the image context menu instead of mislabelling
  the image URL as a link, and `data:` URLs are shown as "Embedded image/data" in
  sheet headers instead of rendering the full base64 string.

## [0.6.1] — 2026-12-21

### Changed
- Adopted a restrained accent drawn from the logo's orange `#E63B12`, without
  recolouring neutral surfaces or adding bold fills: burnt orange `#C43E18` on light
  surfaces and warm orange `#E06B47` on dark surfaces. The token now colours switches,
  toggles/checks, dialog action buttons, the progress bar, active tab/settings labels,
  home suggestion hover, text selection and reader links/blockquotes; the old blue
  accent values and hardcoded blue accents were removed.

## [0.6.0] — 2026-12-21

### Changed
- Replaced the launcher icon with the new orange squircle kangaroo artwork: legacy
  `mipmap-*/ic_launcher.png` densities (48–192 px) and `drawable-xxxhdpi`
  adaptive foreground/background PNGs replace the old blue vector drawable layers.
- Replaced the home page's default blue inline SVG logo with the orange squircle
  kangaroo PNG (`assets/jump_logo.png`, 256 px) embedded as a base64 data URI and
  rendered as a 96dp square; the old logo SVG and its logo-specific CSS variables were
  removed from the generated home page.

## [0.5.1] — 2026-12-21

### Fixed
- Night mode no longer injects `html{color-scheme:dark !important}` into web pages.
  That rule overrode page colour schemes and made WebView's algorithmic darkening
  produce unreadable dark-on-dark text on some sites (for example testfile.org's
  headings); WebView now handles dark rendering like the reference browser, keeping
  contrast and link colours consistent with Via on light-only pages.
- Settings → Night mode → **Force dark operation for web contents** now actually
  controls algorithmic darkening. The toggle persists to the reference `nightcss`
  preference (migrating from the old `force_dark` key) and enables WebView's
  `setAlgorithmicDarkeningAllowed` only when night mode and force dark are both on, so
  light-only pages stay light in night mode when the toggle is disabled while pages
  with their own dark styles still follow the app theme.

## [0.5.0] — 2026-12-21

### Added
- **Tabs** is now an item in Settings → General → **Clear data on exit**. Checking it
  removes the saved tab session on browser exit (toolbar/menu exit, double-back, task swipe
  or normal destruction) so open tabs are not restored next launch; leaving it unchecked
  keeps open tabs across app closes. Internal `jump://` tabs are preserved too, while
  incognito tabs are never restored.

### Changed
- Tab session persistence no longer depends on the hidden reference
  `restoreclosedtabs` preference: normal tabs (including internal pages) are saved and
  restored by default, and the Clear data on exit **Tabs** option (mask bit 64 in
  `cleardataonexit2`) controls whether they are removed on exit.
- The exit confirmation dialog only warns that tabs will be deleted when **Tabs** is
  selected in Clear data on exit; otherwise it notes that open tabs will be restored.

## [0.4.0] — 2026-12-21

### Removed
- The placeholder **Sync** row and its search entry were removed from Settings while
  Jump has no sync service.
- The **Open in incognito** row was removed from the link long-press context menu.

### Fixed
- Browsing to `https://jump.internal/` (with or without a trailing slash) now opens the
  homepage instead of failing with a network error; unknown internal paths serve a
  local 404 page rather than hitting the network.
- Error-page **Reload** now retries the original failed URL instead of reloading the
  inline error page/base origin and navigating to an unexpected URL. The tab keeps the
  failed URL while the error page is displayed, and `failedUrl` is tracked until a retry.
  `jump://reload` reuses the same retry path.

### Changed
- Toast usage was pruned to meaningful feedback only: validation/error messages,
  clipboard confirmations, permission/restart notices, exit confirmation and the
  incognito notice remain. Noisy state/success/progress toasts were removed (desktop
  site/images/incognito/fullscreen/reader/menu/scripts/language toggles, tab close or
  background-tab notices, page reloaded, reload/start/progress/success download events,
  history cleared, deleted rows, bookmark filter added/reset, text size/user-agent
  selection, start/stop reading, translation progress/completion, etc.).
- Native toasts now use Jump's own in-app toast overlay modelled on the reference
  browser instead of the platform `Toast`: a rounded translucent dark pill
  (`#CC1E1E1E`, 30dp radius) with a 22dp icon and 14sp near-white message added to the
  activity content root 120dp above the bottom edge (32dp above the IME when open),
  fading/rising 20px in 180ms, staying 1600ms (3500ms for long notices) and fading out
  in 180ms. A new toast replaces the previous one cleanly, and they work from activities
  and from app-context calls while an activity is resumed.
- Internal pages (bookmarks, favorites, history, downloads, saved pages, resources,
  network log and view source) now follow one opening rule: when the current tab is just
  the homepage they load in that same tab, while from any loaded website or another
  internal page they open in a new foreground tab. This applies to menu actions,
  long-press shortcuts, the home logo, internal links, tools results and typed
  `jump://` addresses.
- Internal pages are now addressed publicly with the **`jump://`** scheme
  (`jump://bookmarks`, `jump://history`, `jump://downloads`, `jump://saved`,
  `jump://resources`, `jump://log`, `jump://source`) instead of exposing the synthetic
  `https://jump.internal/...` origin in the address/search overlay, copied links and
  shared URLs. `https://jump.internal/...` remains accepted as an internal alias, legacy
  `jump://downloader`, `jump://offline`, `jump://favorites` and `jump://res` aliases
  normalise to the canonical names, and homepage remains `about:home`.

### Added
- Settings → General now includes **Clear data on exit**: choose any of Cache,
  Form data, History, Web storage, Cookies (Login status) and App cache to clear when
  the browser exits (toolbar/menu exit, double-back, task swipe or normal destruction).
  The checklist uses the reference `cleardataonexit2` preference mask and is applied
  once on exit before tabs are destroyed without showing a toast or reloading pages.

## [0.3.1] — 2026-12-21

### Fixed
- Title-bar Copy / Paste / Paste & Go capsule now removes the blank padding before and
  after the button group, and buttons are rounded only at the capsule's outer edges
  while interior button boundaries stay square. The 1dp gray border is drawn as a
  foreground outline so it remains crisp above pressed/hover highlights.
- Site information and Ad blocking bottom sheets now update their rows in place when
  an option is toggled instead of reopening a second sheet on top of the previous one.
  `Dialogs.D.updateRows(...)` replaces the row list inside the existing dialog.
- The Downloads page no longer reloads continuously while a download is running:
  progress bars, percentages and status labels are pushed into the page and updated in
  place through `window.__jumpUpdateDownloads(...)`.

### Changed
- Opening Bookmarks, History, Downloads or Saved pages now opens the internal page in
  a new tab instead of replacing the current tab, while keeping them as generated web
  pages. This applies from the main menu, long-press shortcuts, the home logo and
  internal links, and respects the current incognito mode.

### Added
- Downloads page rebuilt as an advanced manager while remaining a generated in-app web
  page: search field, horizontally scrollable category chips (All, Documents, Archives,
  APK, Images, Video, Audio, Others), Today/Yesterday/date groups, category-specific
  monochrome icons, empty states, per-item action sheet (Open, Re-download/Retry, Copy
  link, Share, Delete/Cancel download), New download URL dialog, and an Edit mode with
  circled selection, Select all/Deselect all, Delete (count) and Done.
- Download deletion confirmations explicitly name the action and the file impact; the
  ambiguous top-level Clear button is removed. Multi-delete removes selected tasks and
  their files after one confirmation.

### Docs
- Updated `AGENTS.md`, `README.md` and `docs/ARCHITECTURE.md` for the in-place site
  sheets, new-tab hub pages, in-place download progress and advanced Downloads manager.

## [0.3.0] — 2026-12-21

### Added
- Configurable long-press actions under Settings → Toolbars settings → Long-press
  actions for the Back, Forward, Home, Tab and Menu buttons. Each button can be assigned
  one of the reference actions: None, Focus address bar, Reload, New tab, Close tab,
  Close all tabs, Previous/Next tab, Go back/forward, Show tabs panel, Duplicate tab,
  Scroll to top/bottom, Page up/down, Find in page, Translate, Save page, View source,
  Add bookmark, Open bookmarks, Open history, Open settings, Open downloads, Read aloud,
  Reader mode or Open AI panel.
- Focus address bar action (opens the native URL/search overlay with the current URL
  selected on non-home pages), set as the default long-press Home action like the
  reference browser.

### Changed
- Long-press preference values now use the reference action table, with the same
  defaults: `keyback`=2 (scroll to top), `keyforward`=3 (scroll to bottom),
  `keyhome`=4 (focus address bar), `keytab`=5 (new tab), `keymenu`=1 (reload).
- Incognito mode now converts all currently open tabs into incognito tabs instead of
  hiding them and opening a separate empty space. Exiting incognito asks whether to keep
  the current tabs (they return to normal mode) or close them (they are destroyed,
  cookies are cleared and a fresh home tab opens); Cancel stays in incognito.
- Bottom menu no longer flashes at its final position for a frame when opening: the
  sheet is translated below the screen before it becomes visible, then animates up, and
  running show/dismiss animations are cancelled first.
- Title-bar Copy / Paste / Paste & Go capsule replaces its elevation shadow with a 1dp
  gray rounded border in both day and night themes, and each button now has pressed,
  hover and focus highlight states with a rounded ripple.

### Docs
- Updated `AGENTS.md`, `README.md` and `docs/ARCHITECTURE.md` for configurable
  long-press actions, the incognito tab-conversion/exit prompt and the menu fix.

## [0.2.0] — 2026-12-21

### Added
- Long-press shortcuts on the bottom toolbar: back → bookmarks, forward → history,
  home → downloads, tab → incognito mode, menu → night mode (preference keys `keyback`,
  `keyforward`, `keyhome`, `keytab`, `keymenu`).
- Long-press title bar opens the reference capsule popup (Copy / Paste / Paste & Go) with
  the dialog scale/fade animation; long-press the site icon opens the default search engine
  picker.
- Full-height multi-line search editor toggled from the expand button with a ChangeBounds
  transition (220ms expand, 180ms collapse), collapse icon and clear button.
- Top-bar right action now shows a reload button on non-home pages and a stop button while
  a page is loading (scan QR remains on the homepage).
- Light `Theme.Jump.Light` activity theme so WebView's `prefers-color-scheme` follows Jump's
  day/night setting (Google and other adaptive sites render light in day mode).

### Changed
- Tab panel is now confined to the page area between the top and bottom chrome, has 24dp
  top corners, 8dp top/bottom padding and a 12% page scrim, and animates with the reference
  160ms fade + 60dp rise clipped above the bottom toolbar (no longer slides across it).
- Search overlay matches the title bar metrics: full-width panel at the status bar with 16dp
  corners, 48dp row, 16sp text, 22dp icons, clear button, monochrome suggestion rows inside
  the growing panel, #40808080 scrim and 240ms fade in/out (no fly-in); outside taps dismiss
  even while the input is focused.
- Bottom menu now dims the screen by 20% black and animates the sheet without fading the
  scrim away; bottom exit/collapse buttons use the rounded-rectangle ripple.
- Bottom-nav, tab-button, tab-panel and menu-button ripples use the reference 24dp rounded
  rectangle mask instead of an oval.
- Title bar and search bar icons use 22dp content in 48dp touch targets; tab count text 11sp.
- BrowserTab marks loading at navigation start/reload and guards stale `onPageFinished`
  callbacks so stop/reload state stays accurate.

### Docs
- Updated `AGENTS.md` with mandatory per-issue commit and version/docs/changelog discipline.
- Updated `docs/ARCHITECTURE.md` and `README.md` for the new chrome, search, tab-panel,
  theme and shortcut behaviour.

## [0.1.0] — 2026-12-21

Initial ground-up release of Jump Browser (`dev.alge.jump`), versioned independently from
`0.1.0` onwards.

### Added
- Single-activity WebView browser with lazy multi-tab management, incognito space, session
  restore options and four toolbar layouts.
- Bottom paged 5×2 menu sheet with 41 actions and state-aware labels.
- Generated home page (logo, pill search bar, favorites grid, swipe-down search,
  suggestions bridge).
- Native search overlay with engine picker, expandable field, live suggestions and
  cancel-on-outside-tap.
- Settings tree with search and slid sub-pages; live home customization screen.
- Bookmarks/favorites, history, downloads (DownloadManager), saved pages, resources,
  network log, view source and error pages rendered as monochrome internal HTML pages.
- ABP-style ad blocking, per-site settings, reader mode, page translation, read-aloud
  (system TTS), user scripts, find-in-page, save/print/PDF, share/open-with, intents and a
  Camera2 + ZXing QR scanner.
- Original outline vector icon set, day/night palettes, dialog/sheet transitions and
  settings slide transitions.

### Changed
- Tab list panel is a flat modal panel above the bottom chrome with a subtle scrim; it is
  toggled by the tab button or dismissed by tapping outside/back, never auto-opened.
- Dialogs use the final rounded panel styling (no corner halo), a capped and scrollable
  body for long content, circular toggle indicators and accent text buttons.
- Search overlay and internal pages use the monochrome palette without brand-coloured
  badges or tiles; favorite fallbacks use muted deterministic pastel colours.
- About page links only to the project's GitHub (`github.com/algehq`); third-party contact
  rows removed and licenses updated.
- Added `README.md`, `docs/ARCHITECTURE.md`, `AGENTS.md` and this changelog.
