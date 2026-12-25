# Jump Browser add-ons

Developer documentation for the Jump Browser add-on system, end to end.

This guide describes **add-on API version 2** (`AddonManifest.API_VERSION = 2`), the
**schema 1** manifest and repository formats, and the behaviour of Jump 0.18.x. It replaced
the old `ADDON_PLAN.md` and is the reference to keep in sync with the code.

- Host source: `app/src/main/java/dev/alge/jump/Addon*.java`, `BrowserControl*.java`
- AIDL contracts: `addon-api/src/main/aidl/dev/alge/jump/addon/`
- Official add-on source: [algehq/jump-addons](https://github.com/algehq/jump-addons)
  (`extensions/` for extension ZIPs, `services/` for service APKs)
- Official catalog: <https://algehq.github.io/jump-addons/repo.json>

## Contents

1. [Architecture at a glance](#1-architecture-at-a-glance)
2. [The two kinds of add-ons](#2-the-two-kinds-of-add-ons)
3. [Extension add-ons](#3-extension-add-ons)
4. [Service add-ons](#4-service-add-ons)
5. [Repository format](#5-repository-format)
6. [Store and management UI](#6-store-and-management-ui)
7. [Versioning and compatibility](#7-versioning-and-compatibility)
8. [Data, storage and privacy](#8-data-storage-and-privacy)
9. [Security model](#9-security-model)
10. [Building, testing and troubleshooting](#10-building-testing-and-troubleshooting)
11. [Reference add-ons](#11-reference-add-ons)
12. [API quick reference](#12-api-quick-reference)
13. [Not implemented yet](#13-not-implemented-yet)

---

## 1. Architecture at a glance

Jump deliberately keeps all add-on code outside the host APK so the release APK stays under
the 700 KB budget. The host only ships the contracts, the store, the permission-checked
bridge and the browser-control engine.

```text
                      repo.json (HTTP/HTTPS)
                             │
                    AddonManager (fetch, verify)
                             │
                  SQLite jump.db (cache + state)
                             │
        ┌────────────────────┴────────────────────┐
        │                                         │
  EXTENSION (ZIP)                          SERVICE (APK)
  files/addons/<id>/                       separate app + process
        │                                         │
  BrowserTab.onPageReady()                 bind: dev.alge.jump.action.ADDON_SERVICE
  inject CSS + wrapped JS                  AIDL: IJumpAddonService
        │                                         │
  page calls jumpAddon.*                   getManifest / start / stop / getState
        │                                  createUiToken / getPageScripts
  JumpAddonHost.invoke(id, token, …)             │
        │                                  optional: bind BrowserControlService
  AddonBridge (permissions)                optional: native Activity (token handshake)
        │                                         │
  Data + BrowserControl                    BrowserControl.execute(JSON)
```

### Host components

| Component | Responsibility |
|---|---|
| `AddonManifest` | Parses and validates `addon.json` and service manifest JSON; match patterns; path checks. |
| `AddonRepo` | Fetches/parses `repo.json`, resolves version URLs, validates SHA-256 entries. |
| `AddonManager` | Store operations, download + verification, ZIP extraction, APK install/reconcile, service binding, signer pinning, extension/service injection, bridge tokens. |
| `AddonBridge` | The `JumpAddonHost` JavaScript interface and every permission-checked extension method. |
| `BrowserControl` | Executes browser command JSON on the main thread (tabs, navigation, page access, click/type/eval, internal pages). |
| `BrowserControlService` | Exported AIDL service that authorizes service add-ons before calling `BrowserControl`. |
| `AddonManager.openServiceUi` | Issues a single-use token and launches a service add-on's exported native Activity. |
| `AddonsActivity` | Native Installed/Store screen, detail sheets, install confirmations, repository dialogs. |
| `SettingsActivity` | Adds a Settings home row for enabled service add-ons that declare `settings_entry`. |
| `Data` | SQLite persistence: `addon_repos`, `addons` (with `restricted` flag), `addon_storage` (database schema 7). |

### Constants

| Constant | Value | Meaning |
|---|---|---|
| Manifest/repository `schema` | `1` | Format version; the repository root must be exactly `1`. |
| Host `apiVersion` | `2` | Highest add-on API the host accepts. |
| Database schema | `6` | `jump.db`; add-on tables were added in 5 and storage in 6. |
| `minSdk` | `26` | Same as the host. |
| Service action | `dev.alge.jump.action.ADDON_SERVICE` | Intent filter on an add-on service. |
| Browser-control action | `dev.alge.jump.action.BROWSER_CONTROL` | Host service an add-on binds for browser commands. |
| Host package | `dev.alge.jump` | Must be validated by every service add-on. |

---

## 2. The two kinds of add-ons

There are exactly **two kinds** of add-ons. Everything else is a capability profile built on
top of them.

### What an add-on can do

An **extension** add-on can:

- inject CSS and JavaScript into matching `http`/`https` pages and change their DOM;
- read page content, the current URL and the active tab from its script;
- keep private key/value data on the device;
- show Jump toasts, use the clipboard and open/close/switch tabs (with permissions);
- read page text/HTML, evaluate JavaScript, click, type and open pages (with
  `browser.control`);
- read and change Jump preferences and make HTTP requests (with permissions).

A **service** add-on can:

- run native Android code in its own app/process while bound: servers, VPN/proxy clients,
  file or media integrations;
- ship an optional native Activity for configuration or management;
- receive a per-page callback and inject JavaScript/CSS into matching pages with
  `page.scripts`;
- drive tabs and pages through `browser.control`;
- expose endpoint/token state in the Add-ons detail sheet.

Neither kind can add host UI (menu rows, settings pages, toolbars) beyond the documented
Settings entry/native Activity and the `browser.control` surfaces. Extensions have no
background page and no web UI.

| | Extension add-on | Service add-on |
|---|---|---|
| Package | ZIP with `addon.json` + JS/CSS | Android APK (`applicationId` = add-on id) |
| Installation | Extracted by Jump, no system prompt | Android package installer |
| Runtime | Injected into matching web pages | Separate Android app/process |
| Language | JavaScript/CSS | Java/Kotlin + Android APIs |
| UI | None (no web UI, no options page) | Optional native Activity |
| Host access | `jumpAddon` bridge (token + permissions) | AIDL service + `BrowserControlService` |
| Permissions | `storage`, `ui`, `clipboard`, `tabs`, `browser.control`, `settings`, `network` | `page.scripts`, `browser.control`, `browser.automation` |
| Update trust | SHA-256 from the repository | SHA-256 + pinned APK signer |
| Best for | Page tweaks, readers, site enhancements, DOM automation | VPN/proxy, servers, OS integration, native managers |

### Capability profiles

1. **Pure content extension** — no permissions, injects CSS/JS, reads the page. Example:
   [`extensions/simple-extension`](https://github.com/algehq/jump-addons/tree/main/extensions/simple-extension).
2. **Bridge extension** — content script plus host permissions (storage, tabs, clipboard,
   network, preferences, browser control). Example: a page tool that opens tabs and saves
   settings.
3. **Headless service** — no Activity; exposes state and/or `page.scripts`. Example:
   [`services/mcp-server`](https://github.com/algehq/jump-addons/tree/main/services/mcp-server)
   (`browser.control`, localhost MCP endpoint).
4. **Service with native UI** — `settings_entry` + `ui_activity`; its Activity is launched
   with a host-issued single-use token. Example:
   [`services/userscripts`](https://github.com/algehq/jump-addons/tree/main/services/userscripts).
5. **Hybrid service** — native UI, page scripts and browser control together. Build it by
   combining 3 and 4.

### Which kind should I write?

- Page-only change (CSS, DOM, reading the page, small in-page UI): **extension**.
- Needs background work, a server/socket, a system API, or a real Android screen: **service**.
- Needs to drive tabs/pages but has no UI: **service** with `browser.control`.
- Needs to run JS on every page and be configurable natively: **service** with
  `page.scripts` + a native UI.
- Needs host storage/clipboard/tabs from page code with no app install: **extension** with
  the matching permissions.

---

## 3. Extension add-ons

### 3.1 Package layout

```text
my-extension.zip
├── addon.json          # required, at the archive root
├── content.js
├── content.css
└── assets/…            # optional; paths are relative to the archive root
```

The ZIP is extracted to `files/addons/<safe-id>/`. `addon.json` must be at the root, not
inside a folder. Text files are read as UTF-8; binary files may be shipped but the bridge
only exposes `addon.readFile()` (text). There is no HTML/options page: extension add-ons have
no web UI.

### 3.2 `addon.json` reference

```json
{
  "schema": 1,
  "id": "dev.example.pagebadge",
  "name": "Page badge",
  "type": "extension",
  "version": "1.0.0",
  "versionCode": 1,
  "apiVersion": 2,
  "minJumpVersion": "0.18.0",
  "description": "Adds a small badge and an info panel to pages.",
  "icon": "page",
  "permissions": ["storage", "ui"],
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

| Field | Required | Type | Default | Notes |
|---|---|---|---|---|
| `schema` | no | integer | `1` | Informational here; keep `1`. |
| `id` | **yes** | string | — | `[A-Za-z0-9._-]{1,128}`. Must equal the repository id. |
| `name` | no | string | `id` | Shown in the store and Installed list. |
| `type` | **yes** | string | — | Must be `"extension"`. |
| `version` | no | string | `"0.0.0"` | Human-readable version. |
| `versionCode` | no | integer | `1` | Keep increasing; used for update comparison. |
| `apiVersion` | no | integer | `2` | Must be ≤ host API (`2`); higher is rejected. |
| `minJumpVersion` | no | string | `""` | Compatibility metadata; see [versioning](#7-versioning-and-compatibility). |
| `description` | no | string | `""` | Store/detail text. |
| `icon` | no | string | `""` | Built-in icon name (see [icon names](#icon-names)). |
| `permissions` | no | string[] | `[]` | Host capabilities; see [permissions](#36-permissions). |
| `content_scripts` | no | object[] | `[]` | Injection rules. An extension with no scripts is valid but does nothing. |

Unknown fields are ignored (forward compatibility). Invalid values fail installation.

Validation performed at install time:

- `id` matches `[A-Za-z0-9._-]{1,128}`.
- `type` is `extension` or `service`; the manifest type must match the repository type.
- Every `js`/`css` path is relative: no leading `/`, no `..`, no drive letter.
- Every referenced `js`/`css` file must exist inside the extracted directory.
- The downloaded ZIP matches the repository `sha256`.
- `apiVersion` is not greater than the host API version.
- The manifest `id` equals the repository `id`.

ZIP safety limits: at most **500 files**, at most **5 MB per file**, at most **10 MB
uncompressed** in total. Absolute paths and `..` entries are rejected. The download itself is
capped at **20 MB**.

### 3.3 `content_scripts` reference

| Field | Default | Meaning |
|---|---|---|
| `matches` | `["*://*/*"]` | URL patterns that select this rule. |
| `js` | `[]` | Script files, relative to the add-on root. Executed in order. |
| `css` | `[]` | Stylesheet files, relative to the add-on root. |
| `run_at` | `"document_end"` | Accepted and preserved, but injection currently always happens **after the page finishes loading**. Other values are not implemented yet. |

A rule with no `js` and no `css` is ignored and not stored.

#### Match patterns

Patterns are implemented by `AddonManifest.matchesUrl`:

| Pattern | Matches |
|---|---|
| `*`, `<all_urls>`, `*://*/*`, `*://*` | Every `http`/`https` URL. |
| `https://example.com/*` | Exact host, any path, HTTPS only. |
| `*://example.com/*` | Exact host over HTTP or HTTPS. |
| `https://*.example.com/*` | `example.com` **and** all subdomains. |
| `https://example.com/docs/*` | Path prefix under `/docs/`. |
| `https://example.com/` | Only the root path `/`. |
| `https://example.com` | Any path (a missing path becomes `/*`). |

Rules:

- Only `http` and `https` schemes are supported. Any other scheme pattern never matches.
- The host is case-insensitive. `*.example.com` includes the bare domain.
- Ports are ignored in both the pattern and the URL.
- Matching uses the URL **path only**: query strings and fragments are ignored.
- `*` matches any run of characters; `?` matches exactly one character. Everything else is
  literal.
- There are no exclude patterns in the manifest. Check `location.href` in the script if you
  need exceptions.

#### Behaviour to rely on

- Injection happens on `BrowserTab.onPageReady()` (after `onPageFinished`) for `http`/`https`
  pages that are not internal Jump pages and did not fail.
- Only the **main frame** is injected. There is no `all_frames`.
- All `js` files of one `content_scripts` entry are concatenated and wrapped once in a
  try/catch IIFE (separated by `;`). Multiple entries are injected separately.
- Each extension add-on owns **one style element**. If you list several CSS files, the last
  one replaces the earlier ones because they share the same element id. Put all CSS in a
  single file.
- Scripts are evaluated by the WebView, not inserted as `<script>` elements, so page CSP does
  not block them.
- The script body runs inside `(function (jumpAddon) { … })(…);`. `jumpAddon` is a closure
  argument, **not** a global. Do not expect `window.jumpAddon`.
- Add a mount guard (`if (window.__myAddon) return;`) because a page can finish loading more
  than once, and the script runs on every matching navigation.
- Enabling/disabling/updating takes effect on the next page load. Reload to test.
- Content scripts also run in incognito tabs. Incognito does not sandbox add-ons.

### 3.4 The `jumpAddon` API

Every extension content script receives the API object as its argument. Calls are
**synchronous**: they cross the JavaScript interface, may hop to the main thread, and can
block page JavaScript while a browser command runs (up to the command timeout). Wrap calls in
`try/catch`; a denied permission or host error throws an `Error`.

The underlying interface is:

```text
JumpAddonHost.invoke(addonId, token, method, paramsJson) → JSON string
```

You should never call that directly. The wrapper builds it for you.

#### `app`

| Member | Permission | Returns |
|---|---|---|
| `jumpAddon.id` | — | The add-on id. |
| `jumpAddon.app.version()` | — | Jump's version string (for example `0.18.6`). |
| `jumpAddon.app.info()` | — | Object (see below). |

`app.info()` fields:

```json
{
  "ok": true,
  "id": "dev.example.pagebadge",
  "name": "Page badge",
  "version": "1.0.0",
  "apiVersion": 2,
  "jumpVersion": "0.18.6",
  "night": false,
  "bg": "rgba(255,255,255,1.000)",
  "chrome": "…",
  "panel": "…",
  "card": "…",
  "text": "…",
  "icon": "…",
  "hint": "…",
  "subText": "…",
  "divider": "…",
  "border": "…",
  "accent": "…",
  "fieldBg": "…",
  "red": "…"
}
```

The colour fields are `rgba(...)` strings for Jump's current theme. Use them in injected UI
so day/night matches the browser.

#### `storage` — permission `storage`

| Call | Returns |
|---|---|
| `storage.get(key, default?)` | Stored string, `default` (or `null`) when absent. |
| `storage.set(key, value)` | `true`; `value` is stored as a string (`null` becomes `""`). |
| `storage.getJSON(key, default?)` | Parsed JSON value or `default`. |
| `storage.setJSON(key, value)` | `true`; serializes with `JSON.stringify`. |
| `storage.remove(key)` | `true`. |
| `storage.clear()` | `true`. |
| `storage.keys()` | Array of key strings. |

Limits: keys ≤ 256 characters, values ≤ 2 MB. Storage lives in the host's `addon_storage`
table keyed by add-on id, is isolated between add-ons, survives updates, and is deleted on
uninstall.

#### `addon`

| Call | Permission | Returns |
|---|---|---|
| `addon.readFile(path)` | — | UTF-8 text of a file in the add-on's own directory. |

`path` is relative and must stay inside the add-on directory (no absolute paths, no `..`).
Files are capped at 2 MB. Symbolic-link escapes are not possible because the archive is
extracted as regular files.

#### `ui` — permission `ui`

```js
jumpAddon.ui.toast('Saved');
```

Shows Jump's in-app toast. No-op for empty text.

#### `clipboard` — permission `clipboard`

| Call | Returns |
|---|---|
| `clipboard.write(text)` | `true`. |
| `clipboard.read()` | Current clipboard text (plain text). |

#### `tabs` — permission `tabs`

| Call | Returns |
|---|---|
| `tabs.list()` | `{ tabs: [{ index, active, url, title, loading }], activeIndex }` |
| `tabs.active()` | The active tab object or `null`. |
| `tabs.create({ url?, background?, incognito? })` | `{ ok, url, index, background }` |
| `tabs.close(index?)` | `{ ok, closed, activeIndex }` (current tab when omitted). |
| `tabs.activate(index)` | `{ ok, activeIndex }` |
| `tabs.navigate(index, url)` | `{ ok, url, newTab: false }` |
| `tabs.reload()` | `{ ok }` for the active tab. |
| `tabs.back()` / `tabs.forward()` | `{ ok, moved }`. |

`tabs.create` accepts `about:home`, `about:blank`, `jump://…` and web URLs. Omitted URLs open
the homepage.

#### `browser` — permission `browser.control`

| Call | Returns |
|---|---|
| `browser.open(url, { newTab? })` | `{ ok, url, newTab }` |
| `browser.navigate(url, index?)` | `{ ok, url, newTab: false }` |
| `browser.getPage({ includeHtml? })` | `{ ok, url, title, text, textTruncated, html?, htmlTruncated? }` |
| `browser.eval(expression)` | The expression's value (may be any JSON value). |
| `browser.click({ selector?, text? })` | `{ ok, tag }`; throws when nothing is found. |
| `browser.type(selector, text, submit?)` | `{ ok }`. |
| `browser.back()` / `browser.forward()` | `{ ok, moved }`. |
| `browser.reload()` | `{ ok }`. |
| `browser.openSettings(page?)` | `{ ok }`. |
| `browser.openInternal(url)` | `{ ok, url }`; the URL must start with `jump://`. |

Notes:

- These operate on the active tab unless an index is given to `navigate`.
- `getPage` reads the page at call time; text is capped at 120,000 characters and HTML at
  200,000 (the `*Truncated` flags report cuts).
- `eval` runs in the page's main world via `(0, eval)(expression)`.
- `click` uses a CSS selector when given, otherwise searches visible text on links, buttons,
  submit inputs and `[onclick]` elements, then leaf elements.
- `type` sets the value through the native setter, dispatches `input`/`change`, and optionally
  submits the form or presses Enter.
- `openSettings(page)` accepts the Settings page key (for example `general`, `privacy`,
  `advanced`, `about`); an empty value opens the Settings home.
- A call made while Jump has no foreground activity fails with “Jump browser is not open”.

#### `prefs` — permission `settings`

| Call | Returns |
|---|---|
| `prefs.get(key, default?)` | Raw `jump_prefs` value with its type preserved. |
| `prefs.set(key, value)` | `true`; writes using the existing value's type where possible. |
| `prefs.remove(key)` | `true`. |

The session keys `last_session` and `last_incognito` are blocked even with permission.
Changing preferences does not notify the UI; some values are read at startup, so a restart or
page reload may be required. Treat this as a power-user permission.

#### `http` — permission `network`

```js
const res = jumpAddon.http.request({
  url: 'https://api.example.com/items',
  method: 'GET',
  headers: { Accept: 'application/json' }
});
if (res.status === 200) {
  const data = JSON.parse(res.body);
}
```

| Option | Default | Notes |
|---|---|---|
| `url` | — | Must start with `http://` or `https://`. |
| `method` | `GET` | Any HTTP method. |
| `headers` | `{}` | Object of request headers. |
| `body` | none | UTF-8 request body; enables output. |

Returns `{ ok, status, body, url }` (the final URL after redirects). Connect timeout 15 s,
read timeout 20 s, response cap 2 MB. The request uses `HttpURLConnection`: it has no access
to the WebView's cookies, is not subject to page CORS, and sends
`User-Agent: JumpBrowser/<version>`. Only use it after an explicit user action in your UI.

### 3.5 A complete content script

`content.js`:

```js
(function () {
  if (window.__pageBadgeMounted) return;
  window.__pageBadgeMounted = true;

  function mount() {
    if (!document.body) return;
    var info = jumpAddon.app.info();
    var root = document.createElement('div');
    root.style.cssText =
      'position:fixed;right:12px;bottom:80px;z-index:2147483647;' +
      'font:13px/1.4 sans-serif;color:' + info.text + ';background:' + info.card +
      ';border:1px solid ' + info.border + ';border-radius:12px;padding:8px 10px;';

    var button = document.createElement('button');
    button.type = 'button';
    button.textContent = 'Page info';
    button.addEventListener('click', function () {
      var views = jumpAddon.storage.get('count', '0');
      jumpAddon.storage.set('count', String(Number(views) + 1));
      jumpAddon.ui.toast('Opened ' + (Number(views) + 1) + ' times');
      var page = jumpAddon.browser.getPage();
      jumpAddon.clipboard.write(page.title + '\n' + page.url);
      console.log('Page text length:', page.text.length);
    });

    root.appendChild(button);
    document.body.appendChild(root);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', mount, { once: true });
  } else {
    mount();
  }
})();
```

See [`content.js`](https://github.com/algehq/jump-addons/blob/main/extensions/simple-extension/content.js)
in the reference extension for the permission-free version.

### 3.6 Permissions

| Permission | Grants | Host enforcement |
|---|---|---|
| `storage` | `storage.*` | Bridge rejects the call without it. |
| `ui` | `ui.toast` | Bridge rejects the call without it. |
| `clipboard` | `clipboard.read/write` | Bridge rejects the call without it. |
| `tabs` | `tabs.*` | Bridge rejects the call without it. |
| `browser.control` | `browser.*` | Bridge rejects the call without it; the browser engine re-checks that Jump is open. |
| `browser.automation` | `automation_*` commands | Stricter gate for starting and stopping automation sessions. |
| `settings` | `prefs.*` | Bridge rejects the call without it; session keys stay blocked. |
| `network` | `http.request` | Bridge rejects the call without it. |

Important: these permissions only gate the **host bridge**. A content script already runs in
the page's JavaScript world with full DOM access, and it can call the page's own `fetch()`
without the `network` permission. Permissions are a capability declaration for host features,
not a JavaScript sandbox.

The permission list shown in the install confirmation and stored with the add-on comes from
the manifest inside the downloaded package (per repository verification). To add a permission,
publish a new version and install the update; the confirmation appears again.

### 3.7 Install, update, enable, uninstall

1. The user adds a repository and taps **Install** in the Store.
2. Jump shows a confirmation listing the requested permissions.
3. The ZIP is downloaded, checked against the repository `sha256`, extracted into a temporary
   directory, validated, then renamed to `files/addons/<safe-id>/`.
4. A record is written to the `addons` table. A new extension is **enabled by default**.
5. Injection starts on the next page load.

Updates replace the files only after verification; the add-on id must match, and add-on
storage survives. The enabled/disabled state is preserved. Uninstalling deletes the extracted
directory, clears `addon_storage` for that id, and removes the record.

There is no automatic update check. The user refreshes the repository and installs updates.

### 3.8 Extension limits and gotchas

- Main frame only; no background/sidebar pages, no request interception.
- `run_at` is currently ignored; scripts always run after load.
- One CSS style element per add-on: use a single CSS file.
- No options page or web UI. Put configuration in the page itself, or ship a service add-on
  with a native Activity.
- No `exclude_matches`; test `location.href`.
- A content script cannot see which tab id it is; use `tabs.active()`.
- Host calls are synchronous and block page JavaScript while a browser command runs.
- Incognito pages are not isolated from add-ons.
- Binary assets are not readable through `addon.readFile` (it decodes UTF-8 text).

---

## 4. Service add-ons

A service add-on is a normal Android APK with its own `applicationId`, process, permissions
and storage. Jump installs it through Android's package installer, binds its exported service
over AIDL, and brokers browser capabilities only when the manifest declares the matching
permission.

Because the APK is a full app, **installing it grants whatever Android permissions it
declares**. The host's permission list covers host-brokered capabilities; it is not a sandbox
for the APK. Review the source/repository before installing.

### 4.1 Project setup

```groovy
// build.gradle (add-on app module)
plugins { id 'com.android.application' }

android {
    namespace 'dev.example.myaddon'
    compileSdk 36

    defaultConfig {
        applicationId "dev.example.myaddon"   // must equal the add-on id
        minSdk 26
        targetSdk 36
        versionCode 1
        versionName "1.0.0"
    }

    compileOptions {
        sourceCompatibility JavaVersion.VERSION_17
        targetCompatibility JavaVersion.VERSION_17
    }

    buildFeatures { aidl true }
}

dependencies {
    // No host dependency is needed: copy the two AIDL files into src/main/aidl as shown
    // below. Projects built inside the Jump Gradle build may depend on `:addon-api`
    // instead with implementation project(':addon-api').
}
```

The AIDL package is `dev.alge.jump.addon`, so the files live at:

```text
src/main/aidl/dev/alge/jump/addon/IJumpAddonService.aidl
src/main/aidl/dev/alge/jump/addon/IJumpBrowserControl.aidl
```

`IJumpAddonService.aidl`:

```aidl
package dev.alge.jump.addon;

interface IJumpAddonService {
    String getManifest();
    void start();
    void stop();
    String getState();
    String createUiToken();
    String getPageScripts(String url);
}
```

`IJumpBrowserControl.aidl`:

```aidl
package dev.alge.jump.addon;

interface IJumpBrowserControl {
    String execute(String command);
}
```

The generated Java interfaces are `dev.alge.jump.addon.IJumpAddonService` and
`dev.alge.jump.addon.IJumpBrowserControl`.

If you do not want to depend on the Jump Gradle project, copy the two small AIDL files into
your module; no other host code is required to implement an add-on.

Add-on modules in the official
[`jump-addons`](https://github.com/algehq/jump-addons) Gradle build follow the host's Java 17
rule. An external add-on is a separate APK project and may use Kotlin if it prefers; only
the AIDL package and the manifest contract matter to the host.

### 4.2 AndroidManifest requirements

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <!-- Only if your add-on makes its own network requests. -->
    <uses-permission android:name="android.permission.INTERNET" />

    <!-- Required on Android 11+ so you can bind Jump's browser-control service. -->
    <queries>
        <package android:name="dev.alge.jump" />
        <intent>
            <action android:name="dev.alge.jump.action.BROWSER_CONTROL" />
        </intent>
    </queries>

    <application android:label="My add-on" android:allowBackup="false">
        <!-- Recommended: host launches this before binding on OEMs that block a fresh
             package's service until the app has been started once. Finish immediately. -->
        <activity
            android:name=".InitActivity"
            android:exported="true"
            android:theme="@android:style/Theme.NoDisplay" />

        <!-- Required: the bound add-on service. -->
        <service
            android:name=".MyAddonService"
            android:exported="true">
            <intent-filter>
                <action android:name="dev.alge.jump.action.ADDON_SERVICE" />
            </intent-filter>
        </service>

        <!-- Optional: native UI. Exported because Jump is a different app. -->
        <activity
            android:name=".MyAddonActivity"
            android:exported="true"
            android:configChanges="orientation|screenSize|keyboardHidden|uiMode"
            android:windowSoftInputMode="adjustResize" />
    </application>
</manifest>
```

`InitActivity` is optional in the manifest, but the host always tries to start
`<package>.InitActivity` before binding (failures are ignored) and then binds after ~350 ms.
The service must be exported and listen for exactly the action
`dev.alge.jump.action.ADDON_SERVICE`; the host binds with an explicit package.

### 4.3 The service manifest JSON

`getManifest()` returns a JSON string. The host stores it and uses `settings_entry`,
`settings_sub`, `ui_activity` and `icon` from it. Keep it in sync with the repository entry.

```json
{
  "schema": 1,
  "id": "dev.example.myaddon",
  "name": "My add-on",
  "type": "service",
  "version": "1.0.0",
  "versionCode": 1,
  "apiVersion": 2,
  "minJumpVersion": "0.18.0",
  "description": "What this add-on does.",
  "permissions": ["page.scripts"],
  "settings_entry": "My add-on",
  "settings_sub": "Open the native screen",
  "ui_activity": ".MyAddonActivity",
  "icon": "tools"
}
```

| Field | Required | Meaning |
|---|---|---|
| `schema` | no | `1`. |
| `id` | **yes** | Must equal the bound package name and the repository id. |
| `name` | no | Display name. |
| `type` | **yes** | `"service"`. |
| `version`, `versionCode` | no | Keep equal to the APK and repository values. |
| `apiVersion` | no | Declare the API you target; the install gate uses the repository entry. |
| `minJumpVersion` | no | Compatibility metadata. |
| `permissions` | no | `page.scripts`, `browser.control`, `browser.automation` (host capabilities). |
| `description` | no | Store/detail text. |
| `settings_entry` | no | Adds a Settings home row with this label and enables **Open add-on** in the detail sheet. |
| `settings_sub` | no | Subtitle under the Settings row. |
| `ui_activity` | no | Activity class, relative if it starts with `.`. Required for the token handshake. |
| `icon` | no | Built-in icon name shown on the Settings row and detail sheet. |

`content_scripts` in a service manifest is parsed but **not** used; service page scripts go
through `getPageScripts(url)`.

The manifest is read when the host binds the service. If its `id` does not match the
installed record, the manifest is ignored (the add-on still binds). A native UI is only
reachable through `settings_entry`; if you want an **Open add-on** action, declare a
`settings_entry` (which also adds the Settings row).

### 4.4 The AIDL contract

| Method | Called when | Expected result |
|---|---|---|
| `getManifest()` | On bind (and reconnect) | Manifest JSON string. Empty is allowed but means no Settings row/native UI. |
| `start()` | Immediately after a successful bind | Start servers/timers. Return quickly. |
| `stop()` | Disable, uninstall, rebind | Stop servers/timers and release resources. |
| `getState()` | On bind, every ~2 s while Jump is foreground, and when opening the detail sheet | State JSON (convention below). Keep it cheap. |
| `createUiToken()` | User opens the add-on's native UI | A fresh single-use token, or `null` if no UI. |
| `getPageScripts(url)` | After each `http`/`https` page load, for enabled add-ons with `page.scripts` | JSON `{"js":[...],"css":[...]}` or an empty string. |

State JSON convention (what `AddonsActivity` reads):

```json
{
  "running": true,
  "url": "http://127.0.0.1:8765/mcp",
  "token": "per-start bearer token",
  "error": ""
}
```

- `running` — shows `Running`; with a `url` it also shows the host (`Running · 127.0.0.1:8765`).
- `url`, `token` — optional; shown and copied in the detail sheet.
- `error` — shown as `Error: …` when the service is not running.

If nothing is reported, the status stays `Starting…`.

Threading: binder calls run on binder threads, but `getState()` is also requested from the
UI, and `BrowserControl` marshals to the main thread. Do not block for long in any method;
offload work to your own threads.

#### Caller validation is mandatory

Every method must verify that the caller is Jump. Do not rely on `onBind()` alone: on some
versions `onBind` runs under the system's binder identity while method calls carry the real
caller UID.

```java
private boolean callerIsJump() {
    try {
        int uid = Binder.getCallingUid();
        String[] pkgs = getPackageManager().getPackagesForUid(uid);
        if (pkgs != null) {
            for (String pkg : pkgs) {
                if ("dev.alge.jump".equals(pkg)) return true;
            }
        }
    } catch (Throwable ignored) {
    }
    return false;
}
```

Return `""`/`null`/no-op when the caller is not Jump.

### 4.5 Lifecycle

```text
Store Install
  → download APK, verify sha256
  → check package name, versionCode, signer
  → write record (installed=false, enabled=false)
  → Android package installer
  → user returns to Jump (resume / Add-ons screen / "Check installation")
  → reconcileServices():
        package present? signer matches?
        → installed=true, enabled=true, bind
  → host starts <package>.InitActivity (best effort)
  → bind ACTION_ADDON_SERVICE (package-scoped) after ~350 ms
  → onServiceConnected: getManifest, start(), getState()
  → heartbeat getState() every 2 s while the browser is foreground
  → disable/uninstall: stop(), unbindService()
```

Binding has a ~2.5 s connect timeout; a service that does not connect reports
`Service did not start`. If the package disappears (uninstalled or installer cancelled), the
record is removed on the next reconcile. A signer mismatch disables the add-on and reports
`Signature mismatch`.

### 4.6 Native UI token handshake

Native Activities must be exported so Jump can launch them, which also makes them reachable
by other apps. The host therefore never launches one without a fresh token:

1. Host calls `createUiToken()` on the bound service.
2. Host starts the Activity named by `ui_activity` with extras:
   - `token` — the token string,
   - `night` — a boolean for the current theme.
3. The Activity validates and **consumes** the token in the add-on process, then shows UI. If
   validation fails, finish immediately.

Reference implementation ([`services/userscripts`](https://github.com/algehq/jump-addons/tree/main/services/userscripts),
same process):

```java
static String createUiToken() {
    String token = UUID.randomUUID().toString().replace("-", "");
    sUiToken = token;
    sUiTokenTime = System.currentTimeMillis();
    return token;
}

static boolean consumeUiToken(String token) {
    if (token == null || sUiToken == null || !sUiToken.equals(token)) return false;
    if (System.currentTimeMillis() - sUiTokenTime > 60_000L) return false;
    sUiToken = null;        // single use
    return true;
}
```

`onCreate` of the Activity:

```java
@Override
protected void onCreate(Bundle state) {
    boolean night = getIntent().getBooleanExtra("night", false);
    setTheme(night ? R.style.Theme_MyAddon_Dark : R.style.Theme_MyAddon_Light);
    super.onCreate(state);

    String token = getIntent().getStringExtra("token");
    if (!MyAddonService.consumeUiToken(token)) {
        finish();
        return;
    }
    // build the native UI
}
```

Tokens are your responsibility: make them unguessable, single-use and short-lived. The
reference add-ons use 60 seconds.

### 4.7 Page script injection (`page.scripts`)

An enabled, bound service add-on with the `page.scripts` permission is asked for scripts after
every successful `http`/`https` page load:

```java
@Override
public String getPageScripts(String url) {
    if (!callerIsJump()) return "";
    if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return "";

    JSONArray js = new JSONArray();
    JSONArray css = new JSONArray();
    for (Script script : myEnabledScripts()) {
        if (!script.matches(url)) continue;
        js.put(script.wrappedCode());
        if (!script.css.isEmpty()) css.put(script.css);
    }
    JSONObject out = new JSONObject();
    out.put("js", js);
    out.put("css", css);
    return out.toString();
}
```

Host behaviour:

- Called for each bound service add-on, off the main thread, after the page is ready.
- `js` entries are evaluated as-is in the page (wrap them in your own IIFE).
- `css` entries each get their own `<style>` element.
- Main frame only; no injection into internal/error pages.
- At most **50 JS and 50 CSS entries in total** across service add-ons per page.
- The return value must be valid JSON. Malformed or empty values are ignored.
- Injection is skipped if the tab navigated in the meantime.
- Incognito tabs are included.

Return quickly; a slow binder call delays page-script injection. The service may not use the
extension `jumpAddon` bridge from injected code; if it needs host actions, expose them through
`browser.control` and the native UI, or implement the logic in the page script itself.

### 4.8 Browser control (`browser.control`)

The host exports `BrowserControlService` with action
`dev.alge.jump.action.BROWSER_CONTROL` and interface `IJumpBrowserControl`. A service add-on
binds it and calls `execute(commandJson)`.

Authorization happens on every call: the calling UID's packages are resolved and one of them
must be an installed, enabled service add-on with `browser.control` in the permissions stored
at install time, with a matching signer. The browser must also be open.

```java
Intent intent = new Intent("dev.alge.jump.action.BROWSER_CONTROL")
        .setPackage("dev.alge.jump");
bindService(intent, connection, Context.BIND_AUTO_CREATE);

// onServiceConnected:
IJumpBrowserControl control = IJumpBrowserControl.Stub.asInterface(binder);
String raw = control.execute("{\"cmd\":\"list_tabs\"}");
JSONObject result = new JSONObject(raw);
if (result.optBoolean("ok")) {
    JSONArray tabs = result.optJSONArray("tabs");
}
```

Commands (all are JSON objects with a `cmd` field):

| `cmd` | Arguments | Result fields |
|---|---|---|
| `list_tabs` | — | `tabs[]` (`index`, `active`, `url`, `title`, `loading`), `activeIndex` |
| `open_url` | `url`, `newTab?` | `url`, `newTab` |
| `navigate` | `url`, `index?` | `url`, `newTab` |
| `new_tab` | `url?`, `background?`, `incognito?` | `url`, `index`, `background` |
| `close_tab` | `index?` (active tab when omitted) | `closed`, `activeIndex` |
| `activate_tab` | `index` | `activeIndex` |
| `back` / `forward` | — | `moved` |
| `reload` | — | — |
| `get_page` | `includeHtml?` | `url`, `title`, `text`, `textTruncated`, `html?`, `htmlTruncated?` |
| `click` | `selector?` or `text?` | `tag` |
| `type` | `selector`, `text`, `submit?` | — |
| `eval` | `expression` | `value` (any JSON value) |
| `open_settings` | `page?` | — |
| `open_addons` | — | — |
| `open_internal` | `url` (must start with `jump://`) | `url` |
| `toast` | `text` | — (shows Jump's in-app toast while the browser is visible) |
| `automation_start` | `mode` (`visible` or `background`), `url?` | `active`, `mode`, `index`, `url`, `title` |
| `automation_stop` | — | `active` |
| `automation_status` | — | `active`, `mode`, `index`, `url`, `title` |

Every result is `{"ok":true,...}` or `{"ok":false,"error":"…"}`. Commands run on the main
thread with a **20 s** timeout. `get_page` caps text at 120,000 characters and HTML at
200,000. URLs without a scheme are prefixed with `https://`; `about:` and `jump://` are kept.

`toast` is the service-add-on counterpart of the extension bridge's `ui.toast`: it shows
Jump's own `JumpToast` capsule (dark rounded pill, icon, 180ms in/out) inside the browser
window. Use it when Jump is on screen; a native add-on screen that covers Jump should draw
the same capsule itself (the MCP add-on's `AddonToast` is the reference implementation)
instead of using the platform `Toast`. Do not toast after a clipboard write on Android 13 or
newer: the platform shows its own "Copied" confirmation and a second toast duplicates it
(the host's `Ui.copy` follows this rule).

Automation commands require `browser.automation` instead of `browser.control`. A visible
session drives the real Jump tab on screen; a background session keeps the same tab alive
while Jump is not visible. While a session is active the host stops pausing background tabs,
so timers and page work continue. Starting a session does not create a separate WebView or
profile.

`browser.control` is the only host IPC a service add-on gets. It is not a general-purpose
command bus; add your own AIDL/service if you need something else.

### 4.9 A minimal service add-on

`MyAddonService.java`:

```java
package dev.example.myaddon;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import dev.alge.jump.addon.IJumpAddonService;

public class MyAddonService extends Service {
    private static final String MANIFEST =
        "{\"schema\":1,\"id\":\"dev.example.myaddon\","
        + "\"name\":\"My add-on\",\"type\":\"service\",\"version\":\"1.0.0\","
        + "\"versionCode\":1,\"apiVersion\":2,\"minJumpVersion\":\"0.18.0\","
        + "\"permissions\":[],\"description\":\"Example add-on.\"}";

    private volatile boolean running;

    private static String sToken;
    private static long sTokenTime;

    static String issueToken() {
        String t = java.util.UUID.randomUUID().toString().replace("-", "");
        sToken = t;
        sTokenTime = System.currentTimeMillis();
        return t;
    }

    static boolean consumeToken(String t) {
        if (t == null || sToken == null || !sToken.equals(t)) return false;
        if (System.currentTimeMillis() - sTokenTime > 60_000L) return false;
        sToken = null;
        return true;
    }

    private boolean callerIsJump() {
        try {
            int uid = Binder.getCallingUid();
            String[] pkgs = getPackageManager().getPackagesForUid(uid);
            if (pkgs != null) {
                for (String pkg : pkgs) if ("dev.alge.jump".equals(pkg)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private final IJumpAddonService.Stub stub = new IJumpAddonService.Stub() {
        @Override public String getManifest() {
            return callerIsJump() ? MANIFEST : "";
        }
        @Override public void start() {
            if (callerIsJump()) running = true;
        }
        @Override public void stop() {
            if (callerIsJump()) running = false;
        }
        @Override public String getState() {
            return callerIsJump()
                    ? "{\"running\":" + running + "}"
                    : "{}";
        }
        @Override public String createUiToken() {
            return callerIsJump() ? issueToken() : null;
        }
        @Override public String getPageScripts(String url) {
            return "";
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        if (intent == null
                || !"dev.alge.jump.action.ADDON_SERVICE".equals(intent.getAction())) {
            return null;
        }
        return stub;
    }
}
```

Add `settings_entry`, `settings_sub` and `ui_activity` to the manifest only if you ship a
native Activity, and validate the token as shown above.

### 4.10 Service install, update and trust

- The APK package name must equal the add-on id.
- The APK `versionCode` must equal the repository version's `versionCode`.
- The APK must be signed; the SHA-256 fingerprint of its signer is recorded on first install.
- Updates must use the same signing key. A different signer is rejected at install and
  disables an installed add-on at reconcile.
- Jump downloads the APK (60 MB cap), verifies the repository SHA-256, writes a pending
  record, then opens Android's installer. The user must allow Jump to install unknown apps.
- Until the package is actually installed, the add-on shows **Install pending** with a
  **Check** action. Cancelling the installer removes the pending record on the next
  reconcile when no package exists; if an older version is still installed, install the update
  again to finish it.
- Enabled service add-ons are rebound on app resume; disabling calls `stop()` and unbinds.
- Uninstall opens Android's uninstaller, then the record is removed when the package is gone.

### 4.11 Service security checklist

- Validate `Binder.getCallingUid()` in **every** AIDL method.
- Validate and consume UI tokens in the Activity; finish on failure.
- Keep `stop()` complete: close servers, sockets, timers and notifications.
- Bind `127.0.0.1`, never `0.0.0.0`, for local servers; require a per-start bearer token
  (see [`services/mcp-server`](https://github.com/algehq/jump-addons/tree/main/services/mcp-server)).
- Do not run background network calls without a user action.
- Do not trust command/URL JSON; validate before opening files or URLs.
- Keep `getState()` free of unrelated secrets; endpoint and token are shown on purpose.

---

## 5. Repository format

A repository is a static `repo.json` served over HTTP(S). Jump caches the parsed index in
SQLite and refreshes it only when the user asks.

### 5.1 `repo.json`

```json
{
  "schema": 1,
  "name": "Example add-ons",
  "homepage": "https://github.com/example/jump-addons",
  "addons": [
    {
      "id": "dev.example.pagebadge",
      "name": "Page badge",
      "type": "extension",
      "description": "Adds a small badge to pages.",
      "source": "https://github.com/example/jump-addons/tree/main/pagebadge",
      "icon": "page",
      "permissions": ["storage", "ui"],
      "versions": [
        {
          "version": "1.0.0",
          "versionCode": 1,
          "apiVersion": 2,
          "minJumpVersion": "0.18.0",
          "url": "pagebadge-1.0.0.zip",
          "sha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
          "size": 12345,
          "permissions": ["storage", "ui"],
          "changelog": "Initial release"
        }
      ]
    },
    {
      "id": "dev.example.myaddon",
      "name": "My add-on",
      "type": "service",
      "description": "Native service add-on.",
      "source": "https://github.com/example/jump-addons/tree/main/myaddon",
      "permissions": ["browser.control"],
      "versions": [
        {
          "version": "1.0.0",
          "versionCode": 1,
          "apiVersion": 2,
          "minJumpVersion": "0.18.0",
          "url": "https://github.com/example/jump-addons/releases/download/v1.0.0/myaddon-1.0.0.apk",
          "sha256": "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
          "size": 123456,
          "permissions": ["browser.control"],
          "changelog": "Initial release"
        }
      ]
    }
  ]
}
```

### 5.2 Field reference

Root:

| Field | Required | Notes |
|---|---|---|
| `schema` | **yes** | Must be exactly `1`. |
| `name` | no | Repository name; defaults to “Add-on repository”. |
| `homepage` | no | Informational. |
| `addons` | **yes** | Array of add-on entries. |

Add-on entry:

| Field | Required | Notes |
|---|---|---|
| `id` | **yes** | `[A-Za-z0-9._-]{1,128}`; must match the manifest/APK. |
| `name` | no | Defaults to `id`. |
| `type` | **yes** | `extension` or `service`. |
| `description` | no | Store/detail text. |
| `source` | no | Project/source link; shown and copyable. |
| `icon` | no | Built-in icon name used before installation. |
| `permissions` | no | Fallback when a version omits `permissions`. |
| `versions` | **yes** | Non-empty. An add-on with no versions is ignored. |

Version entry:

| Field | Required | Notes |
|---|---|---|
| `version` | **yes** | Human-readable string. |
| `versionCode` | no | Defaults to `1`; drives update comparison. |
| `apiVersion` | no | Defaults to host API. Greater than `2` is rejected at install. |
| `minJumpVersion` | no | Metadata; see [versioning](#7-versioning-and-compatibility). |
| `url` | **yes** | Absolute or relative; resolved against the repo index URL. Must be HTTP(S). |
| `sha256` | **yes** | 64 hex characters, checked after download. |
| `size` | no | Bytes; display only. |
| `permissions` | no | Falls back to the add-on entry's list. |
| `changelog` | no | Shown in the store detail sheet. |

`latest()` returns the version with the **highest `versionCode`**, not the last array item.

### 5.3 Hosting

- **GitHub shorthand:** `https://github.com/user/repo` (optional `.git`, optional trailing
  slash) makes Jump try, in order,
  `https://raw.githubusercontent.com/user/repo/HEAD/repo.json`, then `main`, then `master`.
  A `/tree/...` URL is not a valid repository URL.
- **Direct URL:** any `http://` or `https://` URL pointing at a `repo.json`.
- Relative version URLs are resolved against the fetched index URL, so a `repo.json` in
  `raw.githubusercontent.com/...` can use relative asset links on the same host. For assets
  elsewhere, use absolute URLs or the `ADDON_BASE_URL` helper in the packaging script.
- The index download has 12 s connect/read timeouts, follows redirects, sends
  `User-Agent: JumpBrowser/<version>`, and is capped at **512 KB**.
- Plain HTTP is allowed (the host manifest sets `usesCleartextTraffic="true"`), which is
  convenient for LAN testing; use HTTPS for anything public.

### 5.4 Updates

- The store shows **Installed** when the installed `versionCode` is at least the repository's.
- Otherwise it offers **Install** or **Update**.
- Every install/update shows the requested permissions again.
- There is no background update check, no push, and no silent install.
- Extension updates replace files and keep storage/enabled state.
- Service updates go through Android's installer and re-enable the add-on after reconcile.
- Keep `versionCode` strictly increasing and never reuse it for different content.

---

## 6. Store and management UI

Entry points:

- Settings → **Add-ons**
- `jump://addons` typed in the address bar

`AddonsActivity` is a native screen (no WebView page) with two tabs:

### Installed

- Persistent search field across installed extensions/services.
- Segmented **Extensions** / **Services** filter.
- Each row: icon, name, `v<version> · Extension|Service`, description, status, switch.
- Add-ons present on the device without a repository install are discovered on reconcile
  (service packages advertising `ADDON_SERVICE`, or leftover extension folders) and shown
  as **Restricted** with an **Unrestrict** action. Restricted add-ons stay disabled, are not
  bound, injected or authorized, and ask for explicit confirmation before being trusted.
- Extension switch toggles injection in place; its status is `Enabled` or `Disabled`.
- Service switch binds/unbinds; status values are `Install pending`, `Disabled`,
  `Starting…`, `Running · <host>` and `Error: …`.
- Detail sheet: description, id, permission descriptions, status, endpoint/token for running
  services, **Open add-on** (service add-ons with `settings_entry`), **Check installation**,
  enable/disable, **Update to vX** when available, **Uninstall**.
- Uninstalling an extension removes its files and storage immediately. Uninstalling a service
  opens Android's uninstaller.

### Store

- Persistent compact toolbar: search field, **All / Extensions / Services** filter chips,
  a **repository picker** sheet (all repositories or one provider), and compact
  **Add repository** / **Install file** / **Refresh repositories** actions.
- **Add repository** dialog: GitHub repo URL or a direct `repo.json` URL.
- **Install from file** opens the system document picker for an extension ZIP; the archive
  is validated normally and installed as restricted/disabled until the user chooses
  Unrestrict.
- **Direct install links**: `jump://addons/install?repo=<repo.json URL>&id=<add-on id>`
  resolves the repository transiently, verifies the artifact and shows the permission
  confirmation without saving the repository to the Store.
- **Repository links**: `jump://addons/repo?url=<repo.json URL>` (or
  `jump://addons?repo=<URL>`) opens the Store and asks before adding the repository.
- **Refresh repositories** re-fetches all indexes; failures keep their cached URL.
- Add-ons are grouped in collapsible repository/provider sections with matching/total
  counts, a result summary, and a remove button per repository.
- Each row shows icon, name, version/type, description, and Install/Update/Installed.
- Detail sheet: description, repository name, version, permission descriptions, size,
  changelog, install/update, manage, copy source link, remove repository.

### Install confirmation

Before any download, Jump shows the add-on's requested permissions with the same descriptions
used in the detail sheets:

| Permission | Shown as |
|---|---|
| `storage` | Store add-on data on this device |
| `ui` | Show in-app toasts and add-on UI |
| `clipboard` | Read and write the clipboard |
| `tabs` | List, open, close and switch tabs |
| `browser.control` | Read and control browser tabs and pages |
| `browser.automation` | Run visible or background automation sessions |
| `settings` | Read and change browser preferences |
| `network` | Make network requests |
| `page.scripts` | Inject scripts into matching web pages |
| other | Add-on capability |

### Settings entries and the Scripts action

An installed, enabled service add-on whose stored manifest has a non-empty `settings_entry`
appears as a row on the Settings home page (icon from `icon`, fallback Scripts icon), and the
Settings search matches that label. The row, the detail sheet's **Open add-on**, and the
manifest's `ui_activity` all use the same token handshake.

The browser menu can expose a **Scripts** action for the Userscripts add-on
(`dev.alge.jump.addon.scripts`) when enabled in Customize → menu; that is a host special case,
not a generic add-on menu API.

---

## 7. Versioning and compatibility

| Value | Where | Enforced? | Use |
|---|---|---|---|
| `schema` | `repo.json` root | Yes: must equal `1`. | Format changes. |
| `schema` | manifests | No (parsed only). | Keep `1`. |
| `apiVersion` | repository version | Yes: `> 2` is rejected at install. | Hard compatibility gate. |
| `apiVersion` | manifest | Yes for extensions after download (`> 2` rejected). Service manifests are informational. | Declare what you target. |
| `minJumpVersion` | repository/manifest | **No.** Purely informational today. | Human compatibility hint. |
| `version` | manifest/repo | No. | Display and changelog. |
| `versionCode` | repo + APK for services | Yes: APK must equal the repository value. | Updates; must increase. |
| `versionCode` | extension | No direct check against files. | Update comparison uses the installed record. |

Practical rules:

- New add-ons should declare `"schema": 1`, `"apiVersion": 2`.
- Bump `versionCode` for every published build; never change an already-published file without
  bumping it.
- Use `version` for humans (`1.4.0`) and keep it in sync across the manifest, APK
  `versionName`, and `repo.json`.
- `minJumpVersion` is advisory. If your add-on needs a host feature, feature-detect it at
  runtime (for example try a bridge method and catch the error) or require a recent Jump in
  your own README.
- Changing manifest/repository fields or the AIDL contract requires a host change and an
  update to this document.

---

## 8. Data, storage and privacy

### Database (`jump.db`, schema 6)

```sql
addon_repos(url TEXT PRIMARY KEY, name TEXT, index_json TEXT, added INTEGER, fetched INTEGER)
addons(id TEXT PRIMARY KEY, type TEXT, name TEXT, version TEXT, version_code INTEGER,
       package_name TEXT, path TEXT, enabled INTEGER, permissions TEXT, repo_url TEXT,
       signer TEXT, manifest TEXT, installed INTEGER, updated INTEGER)
addon_storage(addon_id TEXT, key TEXT, value TEXT, updated INTEGER,
              PRIMARY KEY(addon_id, key))
```

### Files

| Path | Contents |
|---|---|
| `files/addons/<safe-id>/` | Extracted extension files. |
| `files/addons/<safe-id>.tmp/` | Temporary extraction directory (removed on failure). |
| `cache/addon_<safe-id>.zip` | Temporary extension download (deleted after install). |
| `cache/addon_<safe-id>.apk` | Service APK handed to Android's installer. |
| `shared_prefs/jump_rt.xml` | Runtime secret used to derive per-add-on bridge tokens. |

`safe-id` replaces anything outside `[A-Za-z0-9._-]` with `_`.

### Storage rules

- Bridge storage is per add-on, keyed by `(addon_id, key)`.
- Extension uninstall clears storage immediately.
- Service add-on records are removed when the package disappears; its own app data is removed
  by Android's uninstaller.
- Extension storage survives updates; enabled state survives updates.

### Privacy

- No telemetry, analytics, crash reporting or accounts.
- Network requests happen only on user action: repository add/refresh, install/update, an
  add-on's own explicit request, page loads, search suggestions.
- `prefs` cannot read or write `last_session` or `last_incognito`.
- `http.request` does not share WebView cookies, so it is not a session-hijacking shortcut.
- Content scripts and service page scripts run in **incognito** tabs too; there is no
  incognito sandbox for add-ons.
- A service add-on is a full Android app. Its own Android permissions (network, storage,
  foreground service, etc.) are outside Jump's permission model.

---

## 9. Security model

| Threat | Mitigation |
|---|---|
| A web page calling host methods | Every bridge call carries an add-on id and a token derived from Jump's runtime secret; only installed, enabled, unrestricted extensions with the right token pass. |
| A content script using capabilities it did not declare | Every bridge method checks the permissions stored at install time. |
| Path traversal in a ZIP | Entries with absolute paths, drive letters or `..` are rejected; extraction is checked against the canonical destination; referenced script paths are re-checked. |
| ZIP bombs / huge archives | 500 files, 5 MB per file, 10 MB total, 20 MB download cap, 2 MB per-page file read. |
| Tampered downloads | SHA-256 from the repository is required and verified before extraction/installer launch. |
| Repo/asset replacement | HTTPS for public repositories; SHA-256 in the index. There is no cryptographic repository signature yet. |
| A swapped service APK | Signer SHA-256 fingerprint is pinned on first install and checked on update/bind/reconcile. |
| Externally installed / leftover add-ons | Packages exposing the add-on service action and extension folders without repository installs are recorded with `restricted=1`, disabled and never bound/injected/authorized until the user explicitly unrestricts them. |
| Unauthorized browser control | `BrowserControlService` resolves the calling UID's packages and requires an installed, enabled, unrestricted, signer-matching service add-on with `browser.control`. |
| Another app launching the add-on's native UI | The UI Activity is exported but requires a host-issued single-use token from `createUiToken()`; it finishes without one. |
| Another app binding the add-on service | Every AIDL method validates that the caller is `dev.alge.jump`. |
| Page-script injection by an unprivileged app | `getPageScripts` is only called for enabled, bound, signer-matching services with `page.scripts`. |
| Cross-add-on storage access | Storage is keyed by add-on id; there is no API to read another add-on's data. |
| Reading session state | `prefs` blocks the tab-session keys. |

Boundaries worth understanding:

- Extension content scripts share the page's JavaScript world. The `jumpAddon` object is
  passed in a closure, but the page can still observe DOM changes and any globals you create.
  Do not assume the page is trusted.
- The host bridge validates identity and permissions server-side; a page cannot grant itself a
  permission by calling the interface.
- Service add-ons are separate apps. Jump controls only the host capabilities it brokers; it
  cannot restrict what the APK does with its own Android permissions.
- Repository metadata is not signed. HTTPS plus the SHA-256 in the index protects against
  tampering in transit, but a compromised repository can serve a different add-on.

---

## 10. Building, testing and troubleshooting

### Host build

The project uses JDK 17 for compilation and a per-user SDK/Gradle home:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
export ANDROID_HOME=$HOME/.local/android/sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
export GRADLE_USER_HOME=$HOME/.local/android/gradle-home

./gradlew --no-daemon :app:assembleDebug
./gradlew --no-daemon :app:assembleRelease
```

On a device:

```bash
export ANDROID_SERIAL=HOST:PORT
adb -s "$ANDROID_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$ANDROID_SERIAL" shell am force-stop dev.alge.jump
adb -s "$ANDROID_SERIAL" shell am start -n dev.alge.jump/.MainActivity
adb -s "$ANDROID_SERIAL" logcat -d -b crash -t 60
```

`Log.d` is suppressed on the project test device; use `Log.e`/`Log.w` for diagnostics.

### Build a local catalog

Add-on sources live in the separate
[algehq/jump-addons](https://github.com/algehq/jump-addons) repository. Clone it next to this
project and use its tooling:

```bash
git clone https://github.com/algehq/jump-addons.git
cd jump-addons
python3 tools/jump_addons.py validate
python3 tools/jump_addons.py build --skip-services \
  --repo-dir build/repo --artifacts-dir build/artifacts
```

`build` validates `extensions/<slug>/` and `services/<slug>/`, packages changed add-ons,
computes SHA-256/size for every asset, and writes a schema-1 `repo.json` plus per-add-on
manifests into `--repo-dir`. Service add-ons need the signing environment described in that
repository's `docs/SIGNING.md`; `--skip-services` is enough for extension-only work. The
official index is generated by the repository's protected `Publish add-ons` workflow, which
uploads immutable release assets and pushes the generated snapshot to its `repo` branch.

### Local end-to-end test

On the development machine:

```bash
python3 -m http.server 8000 --directory build/repo
```

On the phone, either use the machine's LAN address:

```text
http://192.168.1.50:8000/repo.json
```

or, with USB/adb, avoid the LAN entirely:

```bash
adb reverse tcp:8000 tcp:8000
# then add http://127.0.0.1:8000/repo.json in Jump
```

Then: Add repository → Store → Install. For extensions, open a matching page and reload.
For services, finish Android's installer, return to Jump, and use **Check** if the status is
still `Install pending`.

### Developing an extension quickly

1. Zip the directory (the `addon.json` must be at the root).
2. Run the add-ons repository's `tools/jump_addons.py build` to compute SHA-256/size and
   rewrite `repo.json`.
3. Refresh the repository, update the add-on, reload the test page.
4. Use WebView remote debugging (`chrome://inspect`) when webpage debugging is enabled in
   Advanced, or use `console.log` output from the page.

### Developing a service add-on

From the [`jump-addons`](https://github.com/algehq/jump-addons) checkout:

```bash
./gradlew :services:myaddon:assembleDebug
```

Copy the APK into the repo output, update `repo.json`, install through Jump, then:

```bash
adb logcat | grep -iE "myaddon|Jump"
```

Test disable/enable, app resume after process death, uninstall through Jump, and update with a
different signing key (it must be rejected).

### Troubleshooting

| Symptom | Likely cause / fix |
|---|---|
| Extension never injects | URL is not `http(s)`, add-on disabled, match pattern too narrow, page finished before install, or files missing. Reload the page; check the detail sheet status. |
| `Permission denied: …` | The permission is missing from the manifest stored at install. Add it and publish/install an update. |
| `Not authorized` | Wrong/stale bridge token (reinstalled add-on) or the add-on is disabled. Reload the page. |
| `Unknown method` | Typo in the bridge method name; check the [API reference](#34-the-jumpaddon-api). |
| `Add-on is not ready yet` | Service is not bound (disabled, pending install, crashed, or never started). Check the Add-ons status/error and use **Check**. |
| Service status `Service did not start` | Missing/incorrect service action, not exported, wrong package/id, or the service crashes on bind. Add the recommended `InitActivity`. |
| `Signature mismatch` | The update APK is signed with a different key. Uninstall and reinstall (data is lost), or sign with the original key. |
| `Install failed: SHA-256 mismatch` | `repo.json` is stale after rebuilding the asset. Regenerate the checksum. |
| `APK version does not match repository` | The APK `versionCode` differs from the repository entry. |
| `Manifest id does not match repository id` | The manifest/APK id differs from the `repo.json` id. |
| Store shows no add-ons | Repository has no valid `versions`; `schema` is not `1`; URL is not reachable; refresh. |
| Native UI opens and closes immediately | Token missing, expired, already consumed, or validation failed. Check the `token` extra handling. |
| Native UI is not offered | The service is not enabled/installed, or the manifest has no `settings_entry`/`ui_activity`. The host only exposes native UI through `settings_entry`. |
| Browser commands return `Not authorized` | Add-on is disabled, `browser.control` is missing from the stored permissions, or the signer changed. |
| Browser commands return `Jump browser is not open` | Jump has no foreground activity. Bring the browser to the front. |
| `page.scripts` not injected | Service not bound/enabled, permission missing, `getPageScripts` returned `""`/invalid JSON, or the URL is not `http(s)`. |
| Settings row missing | Service not enabled/installed or the manifest was never read (bind failed). Re-enable and check the status. |

---

## 11. Reference add-ons

The reference implementations live in the separate
[algehq/jump-addons](https://github.com/algehq/jump-addons) repository. Extension sources are
under `extensions/`; native service add-ons are under `services/`.

### `extensions/simple-extension/` ([source](https://github.com/algehq/jump-addons/tree/main/extensions/simple-extension))

- `addon.json` — extension manifest with one content script and no permissions.
- `content.js` — floating “Jump addon” button that shows title, URL and word count.
- `content.css` — the panel styling.
- `README.md` — build/serve instructions.

Best starting point for a content-only extension.

### `services/userscripts/` ([source](https://github.com/algehq/jump-addons/tree/main/services/userscripts)) — Userscripts, `dev.alge.jump.addon.scripts`

- Native service APK with its own `ScriptsActivity` (no WebView).
- Declares `settings_entry: "Scripts"`, `settings_sub`, `ui_activity: ".ScriptsActivity"`,
  `icon: "source"` and `permissions: ["page.scripts"]`.
- `ScriptsAddonService` issues single-use UI tokens (60 s) and injects matching enabled user
  scripts through `getPageScripts(url)`.
- Script storage is the add-on's own app-private `SharedPreferences`.
- Userscript metadata: `@name`, `@namespace`, `@version`, `@description`, `@author`,
  `@match`, `@include`, `@exclude-match`, `@exclude`, `@noframes`, `@run-at`, `@grant`,
  `@require`, `@resource`, `@icon`, `@license`, `@homepageURL`, `@supportURL`,
  `@downloadURL`, `@updateURL`. `@require`/`@resource` are parsed but not fetched, and
  `@run-at` is informational because the host injects after page load.
- GM helpers: `GM_getValue/setValue/deleteValue/listValues`, `GM_addStyle`,
  `GM_addElement`, `GM_setClipboard`, `GM_xmlhttpRequest`, `GM_download`, `GM_info`,
  `unsafeWindow` (page-local storage and `fetch`).

Best example of native UI + token handshake + page scripts. Note that GM_* helpers are
implemented by this add-on, not by the Jump host.

### `services/mcp-server/` ([source](https://github.com/algehq/jump-addons/tree/main/services/mcp-server)) — MCP Server, `dev.alge.jump.addon.mcp`

- Service add-on with a native `McpActivity` (`settings_entry: "MCP Server"`,
  `settings_sub: "Browser automation"`, `ui_activity: ".McpActivity"`,
  `permissions: ["browser.control", "browser.automation"]`).
- `McpAddonService` binds `BrowserControlService` and starts a Streamable HTTP MCP server on
  every interface, path `POST /mcp`, with `Authorization: Bearer <token>`. It is reachable on
  `127.0.0.1` and on the device's LAN address, and reports both `url` and `lanUrl`.
- Implements MCP `initialize`, `tools/list`, `tools/call` with browser tools, including
  `browser_start_automation` / `browser_stop_automation` / `browser_automation_status` and
  `browser_toast` (Jump's in-app toast while the browser is visible).
- The native screen follows Jump's own layout (56dp header, flat rows and dividers, accent
  text buttons). It controls the server, shows and copies the localhost and network
  endpoints (plus the bearer token), selects **Visible in Jump** or **Background**,
  starts/stops sessions, and shows recent tool calls.
  Its own toasts use the same Jump capsule (see `AddonToast`); actions that are not
  available are really disabled, not just dimmed.
- Background mode runs the add-on as a foreground service with an ongoing notification and a
  partial wake lock; the host keeps the same real Jump tab alive. Some OEMs (TECNO, Infinix,
  itel) freeze background apps anyway and require Auto-start/Recents-lock exemptions.
- `getState()` reports `running`, the endpoints `url` and `lanUrl`, the bearer `token`, the
  selected mode and the recent activity log. The Add-ons detail sheet only shows the
  status, permissions and the "Open add-on" action; endpoints and the token are shown and
  copied in the native screen, so they are not repeated there. Because the server answers
  on the local network, keep the bearer token secret and stop the server when it is not
  needed.
- Manifest declares `browser.control` + `browser.automation` and includes the `<queries>`
  entries needed to bind Jump's service on Android 11+.

Best example of browser control and a headless service.

---

## 12. API quick reference

### Extension bridge methods

```text
app.info()                                  → object
app.version()                               → string

storage.get(key, default?)                  → string|null
storage.set(key, value)                     → true
storage.getJSON(key, default?)              → any
storage.setJSON(key, value)                 → true
storage.remove(key)                         → true
storage.clear()                             → true
storage.keys()                              → string[]

addon.readFile(path)                        → string

ui.toast(message)                           → void
clipboard.write(text)                       → true
clipboard.read()                            → string

tabs.list()                                 → {tabs, activeIndex}
tabs.active()                               → tab|null
tabs.create({url, background, incognito})   → {url, index, background}
tabs.close(index?)                          → {closed, activeIndex}
tabs.activate(index)                        → {activeIndex}
tabs.navigate(index, url)                   → {url}
tabs.reload() / back() / forward()          → {moved?}

browser.open(url, {newTab?})                → {url, newTab}
browser.navigate(url, index?)               → {url}
browser.getPage({includeHtml?})             → {url, title, text, html?}
browser.eval(expression)                    → value
browser.click({selector?, text?})           → {tag}
browser.type(selector, text, submit?)       → {ok}
browser.back() / forward() / reload()       → {moved?}
browser.openSettings(page?)                 → {ok}
browser.openInternal(url)                   → {url}

prefs.get(key, default?)                    → any
prefs.set(key, value)                       → true
prefs.remove(key)                           → true

http.request({url, method, headers, body})  → {status, body, url}
```

### Service AIDL

```text
IJumpAddonService:
  String getManifest()
  void start()
  void stop()
  String getState()
  String createUiToken()
  String getPageScripts(String url)

IJumpBrowserControl:
  String execute(String commandJson)
```

### Manifest fields at a glance

```text
repo.json root:  schema, name, homepage, addons[]
repo add-on:     id, name, type, description, source, icon, permissions, versions[]
repo version:    version, versionCode, apiVersion, minJumpVersion, url, sha256,
                 size, permissions, changelog
extension:       schema, id, name, type, version, versionCode, apiVersion,
                 minJumpVersion, description, icon, permissions, content_scripts[]
content script:  matches, run_at, js, css
service:         schema, id, name, type, version, versionCode, apiVersion,
                 minJumpVersion, description, permissions, settings_entry,
                 settings_sub, ui_activity, icon
```

### Limits

| Limit | Value |
|---|---|
| Repository index size | 512 KB |
| Extension download | 20 MB |
| Extension files | 500 |
| Extension file size | 5 MB |
| Extension uncompressed total | 10 MB |
| Service APK download | 60 MB |
| `addon.readFile` | 2 MB |
| Storage key | 256 characters |
| Storage value | 2 MB |
| `http.request` | 15 s connect / 20 s read / 2 MB response |
| Browser command | 20 s |
| `get_page` text / HTML | 120,000 / 200,000 characters |
| Service page scripts | 50 JS + 50 CSS per page across add-ons |
| Service heartbeat | 2 s while Jump is foreground |
| Service bind timeout | ~2.5 s after a ~350 ms delay |
| UI token lifetime (reference) | 60 s, single use |
| `id` | 128 characters |
| `ui_activity` | 200 characters |
| `icon` | 40 characters |

### Icon names

Built-in names accepted by `icon` (`Icons.byName`), all rendered in Jump's theme colour:

```text
search scan globe close plus menu back forward home dots sun moon star clock
download incognito share desktop tools sliders settings find save page translate
code scripts source image resource netlog reload qr shield text trash speaker
customize reader gamepad ai favorite wrench palette info copy edit external folder
lock eye eye_off power tab sync mic camera bell list picture play pause stop link
send speed open_tab sort tune
```

An unknown name falls back to the Scripts icon (extension) or Wrench (service); the Settings
row falls back to Scripts.

---

## 13. Not implemented yet

These are known gaps, not promises. Do not rely on them:

- Extension background pages/events, alarms, declarative rules or request blocking.
- `run_at` values other than the current after-load behaviour; `document_start` is not
  supported.
- Iframe/all-frame injection.
- Extension options pages or any add-on web UI (native service Activities only).
- Proxy/VPN/Tor integration and network routing in the host.
- Cryptographic repository signatures and automatic update checks.
- Multiple Settings entries or browser-menu actions per service add-on.
- Per-add-on permission re-consent outside install/update.
- Incognito isolation for add-ons.
- A general service-add-on command bus beyond `browser.control`.

If you need one of these, propose it in the repository and update the AIDL/manifest formats,
`AddonManager`, `AddonBridge`, the Add-ons UI and this document together.
