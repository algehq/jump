# AGENTS.md — working agreements for Jump Browser

This file is for future contributors and AI agents working on the Jump Browser repository.

## Project identity

- App: **Jump Browser**, package `dev.alge.jump`, launcher label `Jump`.
- Own version line starting at **0.1.0**. Never reuse another app's version number.
- Source of truth for the version:
  - `app/build.gradle` → `versionName` and `versionCode`
  - `app/src/main/java/dev/alge/jump/JumpApp.java` → `VERSION`
  - `CHANGELOG.md` → entry for every released version
- Versioning policy:
  - Patch bump (`0.1.x`) for fixes and polish.
  - Minor bump (`0.x.0`) for new features or user-visible UI changes.
  - Update `CHANGELOG.md` in the same change set as the version bump.

## Environment

- Working directory: the repository root.
- Build vars: `ANDROID_HOME` and `GRADLE_USER_HOME`; `build.sh` defaults them to
  `$HOME/.local/android/sdk` and `$HOME/.local/android/gradle-home`.
- Device: there is no default address. Pass it when running, either
  `./build.sh --serial HOST:PORT` or `ANDROID_SERIAL=HOST:PORT` for raw `adb` commands.
  With exactly one device attached, `adb` picks it automatically.
- JDK: 17 source/target (system JDK is newer; Gradle handles compilation).
- `Log.d` is suppressed on the test device — use `Log.e`/`Log.w` for diagnostics.
- `.re/` contains research material, pulled reference files, reverse-engineering
  decompilation and live screenshots. It is gitignored. Historical reverse-engineering
  notes are in `docs/REVERSE_ENGINEERING.md`; they are kept for reference only and should not
  be surfaced in `README.md` or user-facing UI.

## Build, install, test

```bash
# Debug build + install + launch + screenshot + crash check (address required)
./build.sh --serial HOST:PORT
ANDROID_SERIAL=HOST:PORT ./build.sh

# Debug build only
./build.sh --no-install

# Add-ons are developed in the separate algehq/jump-addons repository.

# Release build (R8 + resource shrinking)
ANDROID_HOME=$HOME/.local/android/sdk GRADLE_USER_HOME=$HOME/.local/android/gradle-home \
  ./gradlew --no-daemon :app:assembleRelease
```

Useful device helpers (from `.re/live`):

```bash
export ANDROID_SERIAL=HOST:PORT
adb -s "$ANDROID_SERIAL" install -r Jump-debug.apk
adb -s "$ANDROID_SERIAL" shell pm clear dev.alge.jump   # fresh prefs
adb -s "$ANDROID_SERIAL" logcat -d -b crash -t 60
```

Always verify UI changes on the device with screenshots/UI dumps, and verify release builds
separately because R8 can break reflection/bridge paths.

### Manual regression checklist

- Cold start from the app drawer/launcher shows the home page with no tab panel open,
  after the branded splash (Jump mark, "From Alge.dev") over the day/night background for
  at least one second that fades out while the browser loads underneath; recreation,
  resume and in-app navigation do not replay it.
  The launcher alias uses `Theme.Jump.Launch` so the Android 12+ system launch window uses
  the matching background with no default icon, and the branded overlay is the first
  content drawn while the initial WebView loads behind it; the splash title "Jump Browser"
  and "Alge.dev" in the credit use the subset Fraunces Semibold font, while "From" stays
  regular system text and Alge.dev uses the Alge brand green (Bloom `#86C25E` night /
  Frond `#4E862E` day); the splash credit is 12.5sp.
  Opening Jump from another app (links, shares, search, custom tabs or explicit external
  intents) skips both the branded overlay and the system splash/preview: `MainActivity`
  uses `Theme.Jump.NoSplash` and draws the browser chrome directly before initializing the
  external tab.
  Settings → About shows Jump Browser (20sp), the From Alge.dev credit (12sp, smaller than
  the 14sp version line), accurate privacy/terms copy and license notices including
  Fraunces OFL.
- Tab panel is confined to the page area above the bottom chrome, has 24dp top corners and
  8dp top/bottom padding, fades/rises 60dp in 160ms (no slide across the navbar); tapping
  outside/back/the tab button closes it; closing a tab from the panel keeps the sheet open
  while the active tab switches automatically; switching day/night recreates without reopening.
- Bottom menu dims the whole screen by 20% black; its dismissable area closes on tap.
  Opening the menu has no first-frame flash at its final position before it slides up.
- Navbar buttons use the rounded-rectangle (24dp radius) ripple rather than an oval.
- On phones with 3-button navigation the bottom toolbar sits above the system buttons
  (rows are offset by the tappable navigation-bar inset, the page/find bar/Resources
  button stay above the chrome, and the menu sheet, Settings pages, Customization tab
  strip and QR torch stay reachable); gesture navigation phones keep the edge-to-edge
  layout with the bar at the screen edge. The status and navigation bars are transparent
  over the app background in day and night mode (no black contrast scrim), stay transparent
  under gesture navigation, and dim together with the page when the search overlay, a sheet
  or a dialog is open. An open bottom sheet continues its own background behind the
  navigation bar (white in day, the sheet colour in night) so the sheet and the navigation
  buttons read as one surface, while its last row stays above the buttons; a dialog dims
  both bars with the page and keeps the navigation icon contrast.
- Top bar right action: scan on homepage, reload on other pages, stop-while-loading; tapping
  reload/stop works and the icon returns to reload/scan when done.
- Searching from a non-home page: search panel matches the title bar (48dp row, 16sp text,
  22dp icons, full width, 16dp corners, top at status bar), fades in/out in 240ms (no
  fly-in), scrim is #40808080, outside tap cancels even while the field is focused,
  suggestions live inside the panel and fill-in works, expand opens a full-height animated
  editor (220ms expand / 180ms collapse) with collapse icon and multi-line text.
- Long-pressing an image inside a link shows both the link and image context actions in
  the same sheet (Open/Copy/Share/Download link plus image actions).
- Long-press shortcuts include the reference title-bar Copy / Paste / Paste & Go popup
  (rounded capsule below the bar, 220/180ms dialog animation, 1dp gray border instead of a
  shadow in both day/night themes, no outer capsule padding, outer-only corner rounding so
  inner button edges stay square, pressed/hover/focus states with segment ripple per
  button) and site-icon engine picker;
  the bottom toolbar long-press actions are configurable in Settings → Toolbars settings →
  Long-press actions with the reference defaults (back=scroll to top, forward=scroll to
  bottom, home=focus address bar, tab=new tab, menu=reload; keys `keyback`/`keyforward`/
  `keyhome`/`keytab`/`keymenu`). Focus address bar opens the native URL/search overlay with
  the current URL selected on non-home pages; on search engine results pages (including
  image and other verticals) it shows only the searched text instead.
- Day mode renders sites (including Google) light and night mode dark; WebView colour scheme
  follows the app theme rather than the system theme. Night mode does not inject forced
  `color-scheme` CSS; light-only pages are algorithmically darkened only when Settings →
  Night mode → Force dark operation for web contents is enabled (`nightcss`), and pages keep
  readable contrast like the reference (testfile.org). The Night filter setting dims pages
  in night mode (default 77) and is removed in day mode.
- Reader mode applies the selected theme color (Default/Light/Sepia/Dark), text size, and
  custom CSS; enabling "Require confirmation to show reader" asks before replacing a page.
- Advanced → Enable force zoom lets pages with `user-scalable=no` / `maximum-scale=1`
  be pinch-zoomed; turning it off restores the original viewport meta.
- Toolbars settings → Enable search toolbar shows engine shortcut chips under the search
  field; selecting one switches the search engine and refreshes suggestions. The chips
  are only shown on the homepage, on search engine results pages (including image and
  other verticals), or when the address field is empty / contains a non-URL query or a
  search-engine URL; they stay hidden while editing an ordinary website URL.
- Toolbars settings → Auto-hide toolbars: Always show; Scroll to hide/show hides both bars
  while scrolling down and restores them on scroll up; Press to hide/show toggles them on
  tapping non-interactive page content. Bars return on tab switch, new page, menu, search
  or tab panel; hiding/showing animates both bars and content margins over 260ms while keeping the status bar inset.
- Advanced → Show sniffer button automatically scans DOM media and media network requests
  and shows a floating Resources button over the page; tapping it opens `jump://resources`
  in a new tab, and long-pressing it hides the button for the current page with haptic
  feedback. Sniffed resources are stored in SQLite per source page (schema v4), so the
  Resources page keeps its items after reload or restart, and tapping a resource opens it
  in a new tab while the Resources page stays cached.
- Settings → General → Password manager: "Offer to save passwords" captures submitted
  login forms on HTTP pages (not incognito or never-save sites), prompts Save/Update, and
  stores passwords encrypted with an Android Keystore AES-GCM key in the `passwords` table
  (schema v3). Saved sites inject a "Fill password" chip when a password field is present;
  tapping it fills the username/password via the native bridge. The Passwords list can copy
  or delete entries, and Sites that never save passwords manages host keys.
- Advanced → Disable Custom Tabs ignores Custom Tabs extras and opens links in normal
  tabs. Otherwise a Custom Tabs intent (`*.customtabs.extra.SESSION`) opens in a minimal
  single-tab mode with only the address bar (close button in place of the site icon, no
  bottom navigation); back closes the custom tab. Unless Skip redirect page is enabled it
  first loads `jump://redirect?url=...`, which immediately redirects to the target.
- Tabs create their WebView only on first selection and pause background tabs; restored
  tabs stay lazy. Per-site settings refresh on cross-site navigation/redirects, and
  per-site image and cookie blocking are enforced.
- Going back restores the previous page from WebView's back-forward cache when supported
  (no full reload). Double-back exits after the second press (or opens the exit
  confirmation when enabled); About links to `https://github.com/algehq/jump` and the Alge.dev credit to `https://alge.dev`; both open inside Jump.
- Incognito mode converts every open tab to incognito when enabled (tabs stay open with
  ghost icons and no history recording); exiting prompts Keep tabs / Close tabs / Cancel.
  Keep returns the same tabs to normal mode; Close destroys them, clears cookies and opens a
  fresh home tab; Cancel stays in incognito.
- Dialogs have clean rounded corners (no grey halo), are capped in height, scroll when long,
  and use circular toggle indicators. Their dimmed scrim fades in/out independently while
  the dialog panel keeps its own enter/exit zoom transition, and bottom sheets keep their
  own slide transition over a fading scrim.
- Toasts use the custom in-app `JumpToast` overlay (dark rounded capsule with icon, bottom
  margin above the chrome/IME, animated in/out, single active toast) rather than the
  platform `Toast`. Toasts are kept for errors/validation, permissions/restarts, exit
  confirmation, incognito notice and similar essential feedback; state toggles, progress and
  obvious success messages do not toast. Clipboard writes use `Ui.copy`, which skips the
  toast on Android 13+ because the platform already shows its own "Copied" confirmation
  (avoiding a duplicate); add-on screens follow the same rule.
- Site information and Ad blocking sheets update in place when an option is toggled; no
  duplicate sheet stacks behind the new one.
- Menu, settings, toolbar, tab panel and context sheets use the bundled vector icons.
- Light and dark themes keep consistent chrome, WebView color-scheme, status/nav icon
  contrast and accent colour: restrained logo-derived orange (`#C43E18` light /
  `#E06B47` dark) on controls/selection only, with neutral surfaces unchanged.
- Launcher icon uses pixel-identical lossless WebP versions of the orange squircle
  kangaroo assets (legacy mipmaps + adaptive foreground/background); the homepage default
  logo uses the compressed wide 5:3 `assets/jump_logo.webp` (640×384, ~8 KB) rendered at
  160×96dp as a data URI. The logo
  ignores image hit-testing and its homepage anchor is excluded from long-press menus
  (tapping still opens Bookmarks).
- Bookmarks, History, Downloads, Saved pages and other internal pages (resources, log,
  source) reuse the current tab only when it is the homepage (no URL loaded); from any
  website or another internal page they open in a new foreground tab, leaving the current
  tab's content intact (menu, long-press shortcut, home logo, tools and typed `jump://`
  addresses). They stay generated in-app web pages rather than native screens, addressed
  as `jump://bookmarks`, `jump://history`, `jump://downloads` and `jump://saved` (not the
  synthetic `https://jump.internal/...` origin) in the search overlay, copied/shared links
  and tab context actions.
- Downloads page: running task progress updates in place with no page refresh; search and
  category chips (All, Documents, Archives, APK, Images, Video, Audio, Others) filter by
  MIME/extension; items group by day; item action sheet offers Open, Re-download/Retry,
  Copy link, Share and Delete/Cancel; Edit enters multi-select with Select all, Delete
  (count), Done and an explicit native confirmation that downloaded files are deleted;
  there is no ambiguous top-level Clear button.
- Settings → General has no Sync, Password manager, or Language rows/entries; its
  local-only features stay usable without accounts or cloud services. The link long-press
  context menu has no "Open in incognito" row (Open in new tab, Open in background, Copy
  link, Share link, Download link, Add to homepage, Open with); Settings → General →
  Customize context menu hides/shows those link/image rows. Settings → Advanced only has
  webpage debugging and SSL warnings; Toolbars settings has no auto-hide or search-toolbar
  placeholders. About's GitHub row opens `https://github.com/algehq/jump` inside Jump, and clicking the Alge.dev wordmark opens `https://alge.dev` inside Jump. In-app http/https links (including `intent://` and external-scheme page links) never hand off to a browser chooser.

- Settings → General → Clear data on exit opens the seven-item checklist (Cache,
  Form data, History, Web storage, Cookies, App cache, Tabs) and applies the selected mask
  on browser exit by any path (toolbar/menu exit, double-back, task swipe), without a
  toast. Open normal tabs (including internal `jump://` pages) are restored after app
  closes by default; checking **Tabs** (mask bit 64 in `cleardataonexit2`) clears the saved
  session on exit so tabs are not restored. Incognito tabs are never restored. Android
  Auto Backup and device-to-device transfer are disabled for all app data, so a fresh
  install never inherits `last_session` or other local browser data; it opens one
  homepage tab.
- Typing `https://jump.internal/` (or with no trailing slash) shows the homepage without
  a network error; unknown internal paths show a local 404 page. A failing network page
  shows the error page, and Reload retries the original URL (no unexpected URL opens).
- Opening a link in the browser while Settings, Customization or Add-ons is open clears
  those pages and restores the browser at full size (no leftover shifted/blank transition).
- Back stack: overlays dismiss before page back; if a tab was opened from another tab
  (manual new tab, target=_blank/window.open, internal pages), back from the new tab with
  no page history closes the new tab and returns to the originating tab; otherwise
  double-back exits.
- Swipe-right back gesture works from anywhere on the screen on Settings pages
  (including nested pages and the root back to the browser), Customization and Add-ons:
  the interface follows the finger, reveals the previous page or browser behind it with
  the same shift-and-fade depth transition, and settles back or completes the back
  navigation; browser pages are unaffected. Dialogs close normally on back/outside tap
  without sideways swiping; bottom sheets close by dragging down, outside tap or back.
- Settings -> Add-ons and `jump://addons` open the native Add-ons screen (no WebView page)
  using Jump's flat Via-style lists (no card boxes; header/rows/detail sheets match Settings).
  Store cards for pending or freshly installed service add-ons without a bound manifest
  still render with the repository/default icon, so the provider list stays intact on
  install/resume. It has Installed and Store tabs; Installed splits Extensions and Services
  with accent text filters, a search field, switches/status lines and detail sheets; Store
  has a persistent compact toolbar (search, All/Extensions/Services filter chips, repository
  picker, Add repository, Install file, Refresh), collapsible provider groups with counts
  and per-repository remove, and supports install/update/uninstall; detail sheets copy
  service endpoint/token. Adding a `repo.json`
  repository lists add-ons. Service add-ons already present on the device (leftover packages
  or separate installs) and leftover extension folders are discovered and flagged
  **Restricted** (disabled, not bound/injected/authorized); the user must explicitly
  Unrestrict them before use, and installing/updating the same id from a repository clears
  the restriction. Direct `jump://addons/install?repo=...&id=...` links install add-ons
  without saving the repository, and Store → Install from file installs a picked extension
  ZIP as restricted/disabled. `jump://addons/repo?url=...` opens the Store and adds the
  repository after a confirmation dialog.
- Simple extension (`extensions/simple-extension` in `algehq/jump-addons`) injects its
  floating badge/CSS on matching pages, toggling it off stops injection on reload, and
  uninstalling removes its files.
- Extension add-ons are content scripts/CSS only (no web UI); their `JumpAddonHost` bridge
  rejects missing/wrong tokens, disabled/uninstalled add-ons and methods whose manifest
  permissions are missing; add-on storage is isolated per add-on and cleared on uninstall.
  Install/update confirmation lists requested permissions.
- Service add-ons provide their own native Android UI. A service manifest may declare
  `settings_entry`/`settings_sub`, adding a native row to the Settings home page with an
  optional manifest `icon` built-in name; the
  installed detail sheet shows "Open add-on", and both launch the add-on's native activity
  (`ui_activity`) with a single-use token from `createUiToken()`. The `page.scripts`
  permission gates service-provided page script injection (`getPageScripts`).
- Userscripts add-on (`services/userscripts` in `algehq/jump-addons`, native service APK)
  installs from the repo, appears
  as a **Scripts** entry in Settings home (and can be opened from the installed detail sheet
  and the browser menu's Scripts action when enabled in Customize menu). Its native activity
  lists scripts with enable switches, creates new scripts from the default userscript template,
  shows live metadata hints and the metadata/GM_* help dialog, prompts to add a default
  metadata block when missing, validates @match/@include rules, saves/edits/deletes scripts
  in its own app-private storage, and injects matching enabled scripts into http/https pages.
  Its native UI follows Jump's theme tokens, 48dp header/row metrics, circular/rounded
  ripples, 40×22dp switches and 24dp dialogs with the same animations; GM_* helpers work
  and disabling a script stops injection on reload.
- MCP add-on (`services/mcp-server` in `algehq/jump-addons`) installs through the
  store/Android installer, has a native control screen (Settings → MCP Server / Open
  add-on) with the localhost and network endpoints, bearer token, Visible/Background mode,
  session buttons and recent activity (the Add-ons detail sheet stays a plain status
  sheet), rejects unauthenticated requests, and supports MCP
  initialize/tools/list/tools/call with browser tools; disabling/uninstalling stops it.
  Its **Start session** uses `browser.automation`: visible mode focuses the real Jump tab,
  background mode starts the add-on foreground service/notification and keeps the same tab
  alive. Authorized service add-ons can use the expanded browser-control commands
  (`new_tab`, `close_tab`, `activate_tab`, `open_settings`, `open_addons`, `open_internal`,
  `toast`).
- Release APK installs, launches and bridge actions still work.

## Engineering constraints

- **Size budget:** release APK must stay **under 700 KB** (R8 minify + shrinkResources).
  Avoid adding dependencies unless unavoidable; prefer platform APIs and code-drawn UI.
- **No telemetry:** no analytics, crash reporting, ads, accounts, or background network
  calls beyond user-triggered actions (search suggestions, page loads, explicit translate,
  add-on repository refresh/install).
- **Stack:** Java 17 + AndroidX primitives (Core, Activity, RecyclerView, ViewPager2,
  WebKit) + system WebView + ZXing core (QR reader only). Do not introduce Kotlin, Compose,
  bundled engines or native libraries without a strong reason. Keep R8 keep rules narrow;
  avoid broad package-wide keeps and unused AndroidX modules.
- **Add-ons:** extension add-ons are ZIPs with `addon.json` (content scripts/CSS only,
  SHA-256 verified, safe ZIP extraction) stored under app-private files;
  service add-ons are separate APK modules bound via the `addon-api` AIDL interfaces
  (`IJumpAddonService`, `IJumpBrowserControl`). Host code must keep add-on code out of the
  APK size budget and require explicit user action for repo/install network calls.
  Security is mandatory: every extension bridge call must validate the installed/enabled
  add-on, per-add-on token and manifest permissions (`storage`, `ui`, `clipboard`, `tabs`,
  `browser.control`, `browser.automation`, `settings`, `network`); storage is isolated per add-on and cleared on
  uninstall; install/update confirmations list permissions. Service add-ons validate the
  `dev.alge.jump` caller; native UI activities are exported but require a single-use token
  issued by the bound service (`createUiToken`) to the Jump host; `getPageScripts` requires
  the `page.scripts` permission;
  `BrowserControlService` authorizes only enabled service add-ons with `browser.control`,
  and requires `browser.automation` for `automation_*` session commands.
  Add-ons have native UI (service APK activities) — do not render add-on UI in WebViews.
  MCP add-on binds loopback only with bearer-token auth. Add-on source, catalog tooling and
  reference implementations live in
  [algehq/jump-addons](https://github.com/algehq/jump-addons); the official catalog is
  `https://algehq.github.io/jump-addons/repo.json`. Keep `ADDONS.md` in sync when changing
  manifests, repository/API formats, permissions or add-on behaviour; it is the end-to-end
  developer guide for both add-on types.
- **Design:** keep Jump's palette (`Theme`), 48dp bar/row metrics, 22dp toolbar/search icon
  content (48dp touch target with 13dp padding, 24dp touch icons elsewhere), 24dp
  dialog/sheet radius and 96-unit vector icon grid. Icons live as `ic_*.xml` vector drawables
  exposed through `Icons`; generated HTML icons live in `HtmlIcons`. Raster launcher and
  homepage logo assets use lossless WebP.
- **No invented bright colours:** use semantic `Theme` tokens; fallback tiles use the muted
  deterministic pastel helper; generated internal pages stay monochrome.
- **License:** Jump Browser is licensed under GPL-3.0-or-later (`LICENSE`). Keep README,
  the About license notice, and release assets consistent with that license.
- **User-facing copy:** English, concise, no third-party credits or contact links. About
  links only to `https://github.com/algehq/jump` and the Alge.dev credit to
  `https://alge.dev`; both open inside Jump.
- **Release signing:** debug keystore by default; keep `keystore.properties` optional and
  out of git (`app/build.gradle` loads it when present). The release workflow reads
  `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and
  `RELEASE_KEY_PASSWORD` from repository secrets and falls back to the debug key with a
  warning when `RELEASE_KEYSTORE_BASE64` is unset.
- **CI and releases:** `.github/workflows/ci.yml` validates version/changelog agreement,
  requires a `versionCode` bump on pushes to `master` (commits titled `ci(release): ...` or
  `docs(release): ...` are exempt), runs unit tests and uploads the debug APK.
  `.github/workflows/release.yml` runs on `vX.Y.Z` tags (or manual dispatch with an existing
  tag), checks the tag against `app/build.gradle`/`JumpApp.VERSION`/`CHANGELOG.md`, builds
  the release APK, repacks it with zopfli and re-signs it, and publishes a GitHub Release
  with `Jump-<version>.apk`, `LICENSE`, and `SHA256SUMS.txt`. Version helpers live in
  `.github/version.sh` and `.github/release-notes.sh`.

## Code conventions

- One activity (`MainActivity`) with native overlays; tabs are `BrowserTab` (one WebView per
  tab, lazily created).
- New menu actions: add id/label/icon in `MenuActions` + handler in `Features`; keep the
  menu id table stable.
- New settings rows: add to the relevant builder in `SettingsActivity`; if searchable, add an
  `INDEX` entry.
- New dialogs/sheets: use `Dialogs.build(...)` API so metrics, scrolling and toggles stay
  consistent. Do not use platform `AlertDialog` or custom nested ScrollViews.
- New internal pages: add a `serve()` case and handle bridge actions in `MainActivity`
  (`handleBridge`) and `InternalPages.handleSpecial`; use the shared `page()` stylesheet and
  `HtmlIcons`. Add-on management lives in the native `AddonsActivity` (no WebView page);
  use `AddonManager` and `Dialogs.build` for inputs, confirmations and detail sheets.
- Add-on changes: update the extension/service manifest/repo parser (`AddonManifest`,
  `AddonRepo`), `AddonManager` lifecycle/security checks, `AddonBridge` permissions/token
  checks and the `addon-api` AIDL contracts together. Add-on source code, repository
  indexing and release tooling live in the separate
  [algehq/jump-addons](https://github.com/algehq/jump-addons) repository; keep `ADDONS.md`
  in sync with both. User scripts live in the Userscripts native service add-on, not in
  `SettingsActivity` or `BrowserTab`.
- Keep `@JavascriptInterface` methods and manifest entry points covered by
  `app/proguard-rules.pro` keep rules.
- Use `Ui.dp/sp` helpers; respect insets via `applyInsets`/`applyWindowInsets` listeners.
- Inject page scripts through `Inject`/`Js` so the bridge secret is always defined.

## Git workflow and change discipline (mandatory)

- **Read this file at the start of every task and again before finishing it.**
- **One issue = one checklist item = one logical commit.** When a message lists several
  issues, fix, verify, update docs/version/changelog and commit each item before moving to
  the next one. Never leave multiple completed issues uncommitted and never commit a batch
  of unrelated fixes in one commit at the end.
- **Do not defer bookkeeping.** At the start of a user-visible change:
  1. Bump the version in `app/build.gradle` (`versionName` + `versionCode`) and
     `JumpApp.VERSION`.
  2. Add/update the `CHANGELOG.md` entry for that version.
  3. Update the affected sections of `docs/ARCHITECTURE.md`, `README.md` and this file
     (metrics, behaviours, regression checklist, conventions) in the same commit series.
  Include the docs/version/changelog update with the functional commit (or a housekeeping
  commit immediately before it), not in a catch-up commit long after the code.
- Commit incrementally in small logical commits; don't mix unrelated refactors with fixes.
- Author identity is configured globally:
  `Monzurul Hasan <monzurulhasan1001@gmail.com>`.
- Do not commit `*.apk`, `build/`, `.gradle/`, `.kotlin/`, `local.properties`, or `.re/`.
- Commit message format: `type(scope): summary` (e.g. `fix(tabs): ...`,
  `feat(icons): ...`, `fix(dialogs): ...`).
- Housekeeping changes (docs, metadata, version bumps) do not need to be called out in the
  commit message; keep messages focused on the functional change.
- Before each commit: compile/build the debug APK; for UI changes verify on the device and
  check `adb logcat -d -b crash`. After the last commit run a release build, install it on
  the device, smoke-test the changed flows, and report the tested evidence and final release
  size. Do not claim completion with a dirty working tree (`git status` must be clean).
