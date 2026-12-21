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

- Working directory: `/home/void/JumpBrowser`
- Build vars: `ANDROID_HOME=$HOME/.local/android/sdk`,
  `GRADLE_USER_HOME=$HOME/.local/android/gradle-home`
- Device: `adb -s 192.168.68.102:5555`
- JDK: 17 source/target (system JDK is newer; Gradle handles compilation).
- `Log.d` is suppressed on the test device — use `Log.e`/`Log.w` for diagnostics.
- `.re/` contains research material, pulled reference files, reverse-engineering
  decompilation and live screenshots. It is gitignored. Historical reverse-engineering
  notes are in `docs/REVERSE_ENGINEERING.md`; they are kept for reference only and should not
  be surfaced in `README.md` or user-facing UI.

## Build, install, test

```bash
# Debug build + install + launch + screenshot + crash check
./build.sh

# Debug build only
./build.sh --no-install

# Release build (R8 + resource shrinking)
ANDROID_HOME=$HOME/.local/android/sdk GRADLE_USER_HOME=$HOME/.local/android/gradle-home \
  ./gradlew --no-daemon :app:assembleRelease
```

Useful device helpers (from `.re/live`):

```bash
adb -s 192.168.68.102:5555 install -r Jump-debug.apk
adb -s 192.168.68.102:5555 shell pm clear dev.alge.jump   # fresh prefs
adb -s 192.168.68.102:5555 logcat -d -b crash -t 60
```

Always verify UI changes on the device with screenshots/UI dumps, and verify release builds
separately because R8 can break reflection/bridge paths.

### Manual regression checklist

- Cold start shows the home page with no tab panel open.
- Tab button opens the flat modal tab panel; tapping outside closes it; tapping the tab
  button again closes it; switching day/night recreates the activity without reopening it.
- Dialogs have clean rounded corners (no grey halo), are capped in height, scroll when long,
  and use circular toggle indicators.
- Menu, settings, toolbar, tab panel and context sheets use the bundled vector icons.
- Light and dark themes keep consistent chrome, WEBVIEW color-scheme, status/nav icon
  contrast and accent colour.
- Search overlay pill, suggestions, engine picker and cancel-on-outside-tap work.
- Back stack: overlays dismiss before page back; double-back exits.
- Release APK installs, launches and bridge actions still work.

## Engineering constraints

- **Size budget:** release APK must stay **under 1 MB** (R8 minify + shrinkResources).
  Avoid adding dependencies unless unavoidable; prefer platform APIs and code-drawn UI.
- **No telemetry:** no analytics, crash reporting, ads, accounts, or background network
  calls beyond user-triggered actions (search suggestions, page loads, explicit translate).
- **Stack:** Java 17 + AndroidX primitives + system WebView + ZXing core. Do not introduce
  Kotlin, Compose, bundled engines or native libraries without a strong reason.
- **Design:** keep Jump's palette (`Theme`), 48dp bar/row metrics, 24dp icon size, 24dp
  dialog/sheet radius and 96-unit vector icon grid. Icons live as `ic_*.xml` vector drawables
  exposed through `Icons`; generated HTML icons live in `HtmlIcons`.
- **No invented bright colours:** use semantic `Theme` tokens; fallback tiles use the muted
  deterministic pastel helper; generated internal pages stay monochrome.
- **User-facing copy:** English, concise, no third-party credits or contact links. About
  links to `https://github.com/mhs003` only.
- **Release signing:** debug keystore by default; keep `keystore.properties` optional and
  out of git.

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
  `HtmlIcons`.
- Keep `@JavascriptInterface` methods and manifest entry points covered by
  `app/proguard-rules.pro` keep rules.
- Use `Ui.dp/sp` helpers; respect insets via `applyInsets`/`applyWindowInsets` listeners.
- Inject page scripts through `Inject`/`Js` so the bridge secret is always defined.

## Git workflow

- Commit incrementally in small logical commits; don't mix unrelated refactors with fixes.
- Author identity is configured globally:
  `Monzurul Hasan <monzurulhasan1001@gmail.com>`.
- Do not commit `*.apk`, `build/`, `.gradle/`, `.kotlin/`, `local.properties`, or `.re/`.
- Commit message format: `type(scope): summary` (e.g. `fix(tabs): ...`,
  `feat(icons): ...`, `fix(dialogs): ...`).
- Housekeeping changes (docs, metadata, version bumps) do not need to be called out in the
  commit message; keep messages focused on the functional change.
- Before finishing a task, run a debug build and, when UI/release-sensitive, a release build
  and device smoke test; report the tested evidence and final release size.
