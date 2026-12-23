# Jump Browser Add-on System Plan

## Goal

Give Jump Browser a lightweight add-on platform that stays within the project constraints:

- Host release APK stays under 1 MB.
- Java 17, AndroidX primitives, system WebView, ZXing only.
- No telemetry, accounts, ads, or background network calls.
- User-triggered store refresh and explicit installs only.
- GPL-3.0-or-later host, with add-ons able to live in separate repositories/processes.

Add-ons should support both browser-side extensions (content scripts/CSS/actions) and
native Android services (VPN, proxy, Tor, MCP server, and other OS integrations).

## Architecture

### Two add-on types, one store and manifest

#### 1. Extension add-ons (ZIP, no APK install)

A ZIP containing `addon.json`, JavaScript, CSS, and optional assets. Installed and updated
inside Jump without Android's package installer.

v1 capabilities:

- Content scripts and CSS injected into matching `http`/`https` pages.
- Match patterns: `<all_urls>`, `*://*/*`, `http(s)://host/path`, `*.example.com`.
- `run_at` is parsed; v1 executes scripts when the page finishes loading (`document_end`).
- Per-add-on enable/disable and uninstall.
- Installed from a repository index; SHA-256 verified before extraction.

Future capabilities:

- Background pages / message bridge and host-mediated `fetch` with declared domains.
- Request block/redirect rules wired into `BrowserTab.shouldInterceptRequest`.
- Toolbar/menu actions and settings schema.
- Isolated-world execution where WebView support allows it; main-world injection otherwise
  with a narrow, permission-checked host bridge.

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
  "description": "Local MCP server that controls the browser."
}
```

The host:

- Discovers/binds only installed service add-ons recorded by the store.
- Verifies the APK signer fingerprint is stable across updates.
- Calls `start()` when enabled and `stop()`/unbinds when disabled.
- Displays `getState()` (for MCP: endpoint URL and bearer token).
- Authorizes `browser.control` only for enabled service add-ons whose manifest requests it.

Service add-ons validate that callers are the Jump package (`dev.alge.jump`). Host services
validate callers against installed/enabled add-on records.

#### Rejected alternatives

- **All add-ons as APKs**: every extension needs a system install/update prompt and cannot
  easily inject page content.
- **In-process DEX loading**: arbitrary code in the browser process, Android dynamic-code
  restrictions, weak security boundary.
- **JS-only WebExtensions**: cannot implement VPN/proxy/Tor/MCP servers or native services.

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
      "id": "com.example.extension",
      "name": "Example Extension",
      "type": "extension",
      "description": "Adds a page badge.",
      "source": "https://github.com/user/example-extension",
      "permissions": [],
      "versions": [
        {
          "version": "1.0.0",
          "versionCode": 1,
          "apiVersion": 1,
          "minJumpVersion": "0.11.0",
          "url": "https://github.com/user/repo/releases/download/v1.0.0/example-1.0.0.zip",
          "sha256": "<64 hex chars>",
          "size": 1234,
          "permissions": [],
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
  "apiVersion": 1,
  "minJumpVersion": "0.11.0",
  "description": "Adds a small page badge and info panel.",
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

Validation:

- `id` matches `[A-Za-z0-9._-]+`.
- ZIP entries cannot be absolute or contain `..`.
- Limits: max 500 files, max 10 MB total uncompressed, max 5 MB per file.
- Every referenced content script/CSS file must exist.
- Download must match the repo index `sha256`.
- Extension updates replace the extracted directory only after verification succeeds.

## Store and management UI

- Settings -> **Add-ons** and `jump://addons` open the native `AddonsActivity` screen
  (no WebView page).
- The screen has Installed and Store tabs:
  - **Installed** separates **Extensions** and **Services** in a segmented list with
    enable/disable switches, status lines and native detail sheets (endpoint/token copy,
    update, uninstall).
  - **Store** groups available add-ons by repository/provider with Install/Update actions;
    repositories can be added, refreshed and removed from native dialogs.
- Store fetches happen only on user action (Add repository, Refresh, Install). No periodic
  or background polling.
- Service add-on installation downloads and verifies the APK, then opens Android's package
  installer. After returning, the Add-ons screen reconciles installed packages, verifies
  the signer, marks the add-on installed/enabled, and binds the service.
- Extension installation extracts and registers the add-on; the installed list updates
  through the `AddonManager` listener.

## v1: Simple browser extension + MCP server add-on

v1 implements the shared foundation plus these two concrete add-ons:

1. **Extension add-on support**
   - ZIP install/verify/extract.
   - Content script/CSS injection on matching pages.
   - Enable/disable/uninstall.
   - Sample extension under `addons/sample-extension/`: adds a small floating page badge and
     a click-to-open info panel (title, URL, word count).

2. **MCP server add-on**
   - Separate APK module under `addons/mcp-server/` (`dev.alge.jump.addon.mcp`).
   - Bound service with AIDL manifest/start/stop/state.
   - Optional no-UI `InitActivity` in the addon package; the host starts it before binding
     to work around OEM auto-start limits on freshly installed packages.
   - While Jump is in the foreground, the host polls bound service add-on state over local
     Binder so OEM power managers do not freeze the add-on process.
   - Localhost-only Streamable HTTP MCP endpoint (`POST /mcp`) with bearer-token auth.
   - Tools:
     - `browser_list_tabs`
     - `browser_open_url`
     - `browser_back`
     - `browser_forward`
     - `browser_reload`
     - `browser_get_page` (URL, title, text, optional HTML)
     - `browser_click` (CSS selector or visible text)
     - `browser_type` (CSS selector, text, optional submit)
     - `browser_eval` (JavaScript expression)
   - Host `BrowserControlService` (AIDL `IJumpBrowserControl.execute(commandJson)`) protected
     by the `browser.control` permission and enabled add-on record.
   - Host Add-ons detail sheet displays endpoint URL and token with Copy actions.
   - MCP server binds loopback only and stays active while the add-on is enabled and Jump
     is running; disabling/unbinding stops the server.

Not in v1 (planned next):

- Proxy/VPN/Tor add-ons and WebView `ProxyController` routing / fail-closed downloads.
- Extension background pages, host `fetch`, storage/settings UI, request blocking.
- Repo/add-on cryptographic signatures (v1 uses HTTPS + SHA-256 + APK signer pinning).
- Remote repository auto-update checks.

## Security and privacy rules

- No telemetry; store/network requests only from explicit user actions.
- Repo downloads require SHA-256 verification; service APK signer fingerprints are recorded
  on first install and must match on update/bind.
- Add-on service validates caller package is `dev.alge.jump`.
- Host `BrowserControlService` checks caller UID/package against an enabled service add-on
  with `browser.control` permission.
- MCP binds `127.0.0.1` only and requires `Authorization: Bearer <token>`; token is generated
  per add-on start and shown only in the Add-ons page.
- Extension files stay in app-private storage; no native code.
- Uninstall stops/unbinds service add-ons and removes extracted extension files.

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
- `scripts/package-addon-repo.sh` to build a local repo from the sample extension and MCP
  add-on APK.

### Phase 2 — Reference add-ons (v1)
- `addons/sample-extension/`.
- `addons/mcp-server/` with loopback MCP server and host control binding.
- Host `BrowserControlService` and browser command execution.

### Phase 3 — Next
- Proxy/VPN/Tor service add-on support, `ProxyController` and network routing/fail-closed.
- Extension background APIs, request rules, actions/settings.
- Repository/add-on signatures and update checks.

## Verification checklist

- Debug and release builds pass; release APK stays under 1 MB.
- `jump://addons` opens from Settings; repo add/refresh lists add-ons.
- Sample extension installs, injects badge/panel on matching pages, toggles off and
  uninstalls cleanly.
- MCP add-on installs via store/installer, binds/starts, shows endpoint/token.
- MCP `initialize`, `tools/list`, `tools/call` work over loopback with token; calls without
  token fail.
- Browser control tools navigate/read/click/type/evaluate and back/reload work.
- Disabling/uninstalling MCP add-on stops the server and unauthorized callers are rejected.
- Crash buffer clean; working tree clean.
