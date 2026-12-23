# Userscripts

Reference extension add-on for Jump Browser's v2 add-on API. It provides an add-on page for
creating, editing, enabling and deleting Tampermonkey-style user scripts, plus a content
script that injects matching enabled scripts into http/https pages.

- `options_page` (`ui.html`) opens from Add-ons → Installed → Userscripts → Open add-on and
  from the browser menu's Scripts action.
- Scripts use a `// ==UserScript== ... // ==/UserScript==` metadata block for name, version,
  description, match/include/exclude rules and run-at.
- New scripts start from the standard Tampermonkey template; the editor includes line numbers,
  live metadata hints, a metadata/API help sheet, validation and an "Add metadata block" flow.
- Storage uses the add-on `storage` permission. The content script uses Jump's permission-checked
  add-on bridge; GM_* helpers use per-script storage keys and the add-on's network/clipboard
  permissions.
