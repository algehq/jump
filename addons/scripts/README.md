# Userscripts

Native service add-on for Jump Browser. The APK provides its own Android UI (no WebView) and
registers a **Scripts** entry in Jump's Settings home page.

- `ScriptsActivity` renders the native list/editor: default userscript template, line numbers,
  live metadata hints, metadata/GM_* help, validation, enable switches, delete and an
  add-metadata-block flow. Its controls and day/night styling match Jump's native screens.
- `ScriptsAddonService` issues single-use UI tokens (`createUiToken`) for its exported
  `ScriptsActivity` (`ui_activity`) and injects matching enabled scripts through
  `getPageScripts(url)` for the `page.scripts` permission.
- Scripts are stored in the add-on's own app-private SharedPreferences; GM_* helpers use
  page-local storage and fetch.

Build and package with:

```bash
scripts/package-addon-repo.sh
```
