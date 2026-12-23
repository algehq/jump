# Jump Browser Add-on System Plan

## Goal

Give Jump Browser a lightweight add-on platform that stays within the project constraints:

- Host release APK stays under 700 KB.
- Java 17, AndroidX primitives, system WebView, ZXing only.
- No telemetry, accounts, ads, or background network calls.
- User-triggered store refresh and explicit installs only.
- GPL-3.0-or-later host, with add-ons able to live in separate repositories/processes.
- Security and explicit permissions are first-class: add-ons get powerful capabilities only
  through a token-bound, permission-checked host bridge and visible install-time consent.

Add-ons support both browser-side extensions (content scripts/CSS/options UI) and native
Android services (VPN, proxy, Tor, MCP server, and other OS integrations).

## Architecture

### Two add-on types, one store and manifest

#### 1. Extension add-ons (ZIP, no APK install)

A ZIP containing `addon.json`, JavaScript, CSS and optional images. Installed and updated
inside Jump without Android's package installer. Extension add-ons have no web UI; native
UI is provided by service add-ons.

v2 capabilities:

- Content scripts and CSS injected into matching `http`/`https` pages.
- Match patterns: `<all_urls>`, `*://*/*`, `http(s)://host/path`, `*.example.com`.
- `run_at` is parsed; scripts execute when the page finishes loading.
- Permission-checked host bridge (`JumpAddonHost`) available to content scripts:
  per-add-on storage, tabs, browser control, UI toasts, clipboard, preferences, HTTP
  requests and add-on file reading.
- Per-add-on enable/disable and uninstall; uninstalling an extension clears its storage.
- Installed from a repository index; SHA-256 verified before extraction.
- Install/update confirmation lists requested permissions before downloading.

Extension permissions:

| Permission | Grants |
|------------|--------|
| `storage` | Per-add-on key/value storage (`storage.get/set/remove/clear/keys`) |
| `ui` | In-app toast feedback (`ui.toast`) |
| `clipboard` | Read/write the system clipboard |
| `tabs` | List, create, close, activate, navigate and reload tabs |
| `browser.control` | Read page content, evaluate JS, click, type and open pages/settings/internal pages |
| `settings` | Read and change `jump_prefs` browser preferences |
| `network` | Host HTTP requests (`http.fetch`) with timeouts and a 2 MB response cap |

Security rules for extension add-ons:

- Every bridge call passes the add-on id and a per-add-on token derived from Jump's runtime
  secret; the host rejects unknown, disabled, uninstalled or mismatched add-ons.
- Every bridge method checks the manifest permissions stored at install time; denied calls
  return an error.
- Content scripts receive the API as a closure-scoped `jumpAddon` argument rather than a
  page-visible global.
- Add-on storage is keyed by add-on id; uninstalling clears it. Add-on files are read-only
  via `addon.readFile` with path validation.
- Network access is explicit (`network` permission) and only on add-on action; service
  add-ons and extension add-ons never phone home on their own.
- Session restore keys (`last_session`, `last_incognito`) are blocked from the `prefs`
  bridge methods even with `settings` permission.

#### 2. Service add-ons (Android APK, separate process)

A normal APK that declares:

```xml
<service android:name=".MyAddonService" android:exported="true">
  <intent-filter>
    <action android:name="dev.alge.jump.action.ADDON_SERVICE" />
  </intent-filter>
</service>
```

The service implements the AIDL interface `dev.alge.jump.addon.IJumpAddonService`:

```aidl
interface IJumpAddonService {
    String getManifest();
    void start();
    void stop();
    String getState();
    String createUiToken();
    String getPageScripts(String url);
}
```

Manifest JSON returned by `getManifest()`:

```json
{
  "schema": 1,
  "id": "dev.alge.jump.addon.mcp",
  "name": "MCP Server",
  "type": "service",
  "version": "1.0.0",
  "versionCode": 1,
  "apiVersion": 1,
  "minJumpVersion": "0.11.0",
  "permissions": ["browser.control"],
  "icon": "ai",
  "description": "Local MCP server that controls the browser."
}
```

A service add-on with native UI declares `settings_entry` (label shown as a Settings home
row), optional `settings_sub`, optional `icon` (built-in icon name shown on the Settings
row, Add-ons card and detail sheet, e.g. `code`, `tools`, `shield`, `globe`, `folder`),
and `ui_activity` (activity class name, e.g. `.ScriptsActivity`).
The host asks the bound service for a single-use `createUiToken()` and starts the exported
activity with the token and night flag; the activity validates and consumes the token in the
service process, so other apps cannot open it without a host-issued token. Service add-ons
that inject page scripts declare `page.scripts` and implement `getPageScripts(url)` returning
JSON `{"js":[...],"css":[...]}`; the host injects matching entries after page load.

The host:

- Discovers/binds only installed service add-ons recorded by the store.
- Verifies the APK signer fingerprint is stable across updates.
- Calls `start()` when enabled and `stop()`/unbinds when disabled.
- Displays `getState()` (for MCP: endpoint URL and bearer token).
- Authorizes `browser.control` only for enabled service add-ons whose manifest requests it.
- Validates callers against the recorded package, enabled state, signer and permission.

Service add-ons validate that callers are the Jump package (`dev.alge.jump`). Host services
validate callers against installed/enabled add-on records.

#### Browser control API (`IJumpBrowserControl.execute`)

Authorized service add-ons with `browser.control` can execute JSON commands on the main
thread. Extension add-ons with `browser.control`/`tabs` reach the same engine through the
host bridge.

- `list_tabs`
- `open_url` / `navigate`
- `new_tab` (url, background, incognito)
- `close_tab` (optional index)
- `activate_tab` (index)
- `back` / `forward` / `reload`
- `get_page` (text, optional HTML)
- `click` (selector or visible text)
- `type` (selector, text, optional submit)
- `eval` (JavaScript expression)
- `open_settings` (optional page)
- `open_addons`
- `open_internal` (`jump://` URL)

#### Rejected alternatives

- **All add-ons as APKs**: every extension needs a system install/update prompt and cannot
  easily inject page content.
- **In-process DEX loading**: arbitrary code in the browser process, Android dynamic-code
  restrictions, weak security boundary.
- **JS-only WebExtensions**: cannot implement VPN/proxy/Tor/MCP servers or native services.
- **Unrestricted page bridge**: page scripts must never be able to call host actions
  without the add-on token and declared permissions.

## Manifest and repository format

### Repository index (`repo.json`)

Hosted in a GitHub repository root (raw file) or any HTTPS/HTTP URL. Users add either a
GitHub repo URL (`https://github.com/user/repo` -> tries `HEAD`/`main`/`master` `repo.json`)
or a direct `repo.json` URL.

```json
{
  "schema": 1,
  "name": "Jump Add-ons",
  "homepage": "https://github.com/user/repo",
  "addons": [
    {
      "id": "dev.alge.jump.addon.scripts",
      "name": "Userscripts",
      "type": "service",
      "description": "Run user scripts on matching pages.",
      "source": "https://github.com/user/repo/tree/main/addons/scripts",
      "permissions": ["page.scripts"],
      "versions": [
        {
          "version": "1.0.0",
          "versionCode": 1,
          "apiVersion": 2,
          "minJumpVersion": "0.12.0",
          "url": "https://github.com/user/repo/releases/download/v1.0.0/scripts-1.0.0.apk",
          "sha256": "<64 hex chars>",
          "size": 1234,
          "permissions": ["page.scripts"],
          "changelog": "Initial release"
        }
      ]
    },
    {
      "id": "dev.alge.jump.addon.mcp",
      "name": "MCP Server",
      "type": "service",
      "description": "Local MCP server for browser control.",
      "source": "https://github.com/user/mcp-addon",
      "permissions": ["browser.control"],
      "versions": [
        {
          "version": "1.0.0",
          "versionCode": 1,
          "apiVersion": 1,
          "minJumpVersion": "0.11.0",
          "url": "https://github.com/user/repo/releases/download/v1.0.0/mcp-server-1.0.0.apk",
          "sha256": "<64 hex chars>",
          "size": 12345,
          "permissions": ["browser.control"],
          "changelog": "Initial release"
        }
      ]
    }
  ]
}
```

Service add-on `id` must equal its Android package name.

### Extension manifest (`addon.json` inside ZIP)

```json
{
  "schema": 1,
  "id": "dev.alge.sample.pagebadge",
  "name": "Simple Extension",
  "type": "extension",
  "version": "1.0.0",
  "versionCode": 1,
  "apiVersion": 2,
  "minJumpVersion": "0.12.0",
  "description": "Adds a small page badge and info panel.",
  "icon": "page",
  "permissions": [],
  "content_scripts": [
    {
      "matches": ["*://*/*"],
      "run_at": "document_end",
      "js": ["content.js"],
      "css": ["content.css"]
    }
  ]
}
```

Extension manifests may also declare an optional built-in `icon` name; otherwise the
extension icon is used. Extension manifests describe content scripts/CSS and permissions
only. Add-on UI must be
provided by a native service add-on Activity, not an HTML page in a WebView.

Validation:

- `id` matches `[A-Za-z0-9._-]+`.
- ZIP entries cannot be absolute or contain `..`.
- Limits: max 500 files, max 10 MB total uncompressed, max 5 MB per file.
- Every referenced content script/CSS file must exist.
- Download must match the repo index `sha256`.
- Extension updates replace the extracted directory only after verification succeeds;
  add-on storage survives updates.

## Host bridge API (extension add-ons)

Content scripts receive a `jumpAddon` API object backed by the Java
`JumpAddonHost.invoke(addonId, token, method, paramsJson)` interface.

- `app.info()` — id, name, version, Jump version, night flag and theme colors.
- `storage.get/set/getJSON/setJSON/remove/clear/keys` — isolated per-add-on storage.
- `addon.readFile(path)` — read a file from the add-on's own directory.
- `ui.toast(message)` — in-app feedback.
- `clipboard.write(text)` / `clipboard.read()`.
- `tabs.list/active/create/close/activate/navigate/reload/back/forward`.
- `browser.open/navigate/getPage/eval/click/type/back/forward/reload/openSettings/openInternal`.
- `prefs.get/set/remove` — raw `jump_prefs` values with type preservation.
- `http.request({url, method, headers, body})` — HTTP(S) request with timeout and size cap.

Methods throw on denied permissions or host errors so add-on code can handle them with
try/catch. Service add-ons expose native UI through `createUiToken` + `ui_activity` and
page injection through `getPageScripts`; both are validated against the add-on package,
signer, enabled state and permissions.

## Store and management UI

- Settings -> **Add-ons** and `jump://addons` open the native `AddonsActivity` screen
  (no WebView page).
- The screen has Installed and Store tabs:
  - **Installed** separates **Extensions** and **Services** in a segmented list with
    enable/disable switches, status lines and native detail sheets (endpoint/token copy,
    update, uninstall, Open add-on for service add-ons with native UI).
  - **Store** groups available add-ons by repository/provider with Install/Update actions;
    repositories can be added, refreshed and removed from native dialogs.
- Install/update opens a native confirmation listing requested permissions before
  downloading.
- Store fetches happen only on user action (Add repository, Refresh, Install). No periodic
  or background polling.
- Service add-on installation downloads and verifies the APK, then opens Android's package
  installer. After returning, the Add-ons screen reconciles installed packages, verifies
  the signer, marks the add-on installed/enabled, and binds the service.
- Extension installation extracts and registers the add-on; the installed list updates
  through the `AddonManager` listener. Service manifests are stored when bound; a
  `settings_entry` adds a native Settings home row (e.g. Scripts) that launches the service
  add-on's native UI activity with a host-issued single-use token.

## Reference add-ons

1. **Sample extension** (`addons/sample-extension/`): adds a small floating page badge and
   a click-to-open info panel (title, URL, word count).
2. **Userscripts** (`addons/scripts/`): native service APK (`dev.alge.jump.addon.scripts`)
   with its own `ScriptsActivity` (no WebView). It declares `settings_entry: "Scripts"` and
   `icon: "source"` so
   Settings home gets a native Scripts row, and exposes `getPageScripts(url)` for the
   `page.scripts` permission. The native UI provides:
   - Default userscript template for new scripts; native controls, ripples, switches and
     dialogs match Jump's theme and metrics.
   - Monospace editor with line numbers, Tab/Enter indentation, live metadata summary and
     missing-metadata warning with an Add metadata button.
   - Help dialog documenting metadata keys, matching examples and supported GM_* APIs.
   - Save validation (metadata block required; offers to add default block; requires at
     least one @match/@include), enable switches, delete confirmation.
   - `@name`, `@namespace`, `@version`, `@description`, `@author`, `@match`, `@include`,
     `@exclude-match`, `@exclude`, `@noframes`, `@run-at`, `@grant`, `@require`,
     `@resource`, `@icon`, `@license`, `@homepageURL`, `@supportURL`, `@downloadURL`,
     `@updateURL`.
   - GM_* helpers: `GM_getValue/setValue/deleteValue/listValues`, `GM_addStyle`,
     `GM_addElement`, `GM_setClipboard`, `GM_xmlhttpRequest`, `GM_download`, `GM_info`,
     `unsafeWindow` (values use page-local storage; requests use fetch).
   - Scripts are stored in the add-on's own app-private SharedPreferences.
3. **MCP server** (`addons/mcp-server/`): separate APK module
   (`dev.alge.jump.addon.mcp`), bound service with AIDL manifest/start/stop/state,
   localhost-only Streamable HTTP MCP endpoint with bearer-token auth and browser control
   tools. Host `AddonsActivity` displays endpoint/token with copy actions.

## Security and privacy rules

- No telemetry; store/network requests only from explicit user actions.
- Repo downloads require SHA-256 verification; service APK signer fingerprints are recorded
  on first install and must match on update/bind.
- Add-on bridge calls are bound to installed, enabled add-ons and per-add-on tokens;
  manifest permissions are checked on every call.
- Add-on storage is isolated per add-on and cleared on uninstall.
- Service add-on validates caller package is `dev.alge.jump`.
- Service native UI activities are exported but require a single-use token issued by the
  bound service to the Jump host (`createUiToken`); other callers are rejected.
- `getPageScripts` is called only for enabled, signed service add-ons with `page.scripts`.
- Host `BrowserControlService` checks caller UID/package against an enabled service add-on
  with `browser.control` permission.
- MCP binds `127.0.0.1` only and requires `Authorization: Bearer <token>`; token is generated
  per add-on start and shown only in the Add-ons page.
- Extension files stay in app-private storage; no native code.
- Uninstall stops/unbinds service add-ons and removes extracted extension files and storage.

## Implementation phases

### Phase 0 — Foundation (v1)
- `addon-api` Android library module with AIDL contracts.
- `ADDON_PLAN.md`, version/changelog/docs updates.
- Data schema v5: `addon_repos`, `addons`.
- `AddonManifest`, `AddonRepo`, `AddonManager` (repo fetch, SHA-256, ZIP validation,
  extension extraction, service APK install/reconcile, binding, extension injection).

### Phase 1 — Store UI (v1)
- Native `AddonsActivity` screen (Installed/Store tabs, Extensions/Services lists,
  provider-grouped store), Settings row and `jump://addons` routing.
- Repo add/refresh/remove, install/update/toggle/uninstall, service state display/copy.
- `scripts/package-addon-repo.sh` to build a local repo from reference extensions and the
  MCP add-on APK.

### Phase 2 — Reference add-ons (v1)
- `addons/sample-extension/`.
- `addons/mcp-server/` with loopback MCP server and host control binding.
- Host `BrowserControlService` and browser command execution.

### Phase 3 — Add-on API v2 and Userscripts add-on (v2, 0.13.0)
- Token-bound, permission-checked `AddonBridge` host API and add-on storage (schema v6).
- Expanded browser-control commands for service add-ons.
- Install/update permission confirmation and permission descriptions.
- Service add-on native UI via `ui_activity` + `createUiToken()` and `settings_entry` rows
  on the Settings home page; page injection API (`getPageScripts`) with `page.scripts`.
- `addons/scripts/` Userscripts native service APK with native script editor,
  app-private storage and GM_* helpers.
- Built-in Settings Scripts page and core script storage/injection removed.
- Add-on web UI (`options_page`/`AddonPageActivity`) rejected and removed.

### Phase 4 — Next
- Proxy/VPN/Tor service add-on support, `ProxyController` and network routing/fail-closed.
- Extension background pages/events and request blocking rules.
- Repository/add-on cryptographic signatures and optional update checks.
- Multiple native settings entries or add-on actions per service add-on.

## Verification checklist

- Debug and release builds pass; release APK stays under 700 KB.
- `jump://addons` opens from Settings; repo add/refresh lists add-ons; install confirmation
  shows requested permissions.
- Sample extension installs, injects badge/panel on matching pages, toggles off and
  uninstalls cleanly.
- Userscripts native service add-on installs, adds a Scripts row to Settings home, opens its
  native editor from Settings / the detail sheet / browser menu Scripts action (when enabled
  in Customize menu), creates/edits/saves/deletes scripts, shows metadata help, and injects
  matching enabled scripts into pages; disabling a script stops injection; GM_* helpers work.
- Extension bridge rejects missing/wrong tokens and missing permissions; storage is isolated
  per add-on and cleared on uninstall. Service UI requires a host-issued single-use token;
  page scripts require `page.scripts`.
- MCP add-on installs via store/installer, binds/starts, shows endpoint/token.
- MCP `initialize`, `tools/list`, `tools/call` work over loopback with token; calls without
  token fail; new browser-control commands work for authorized service add-ons.
- Disabling/uninstalling MCP add-on stops the server and unauthorized callers are rejected.
- Crash buffer clean; working tree clean.
