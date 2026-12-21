# Changelog

All notable changes to Jump Browser are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and Jump uses
its own semantic-ish version line starting from `0.1.0` (independent of any other app's
versioning).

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
- About page links only to the project's GitHub (`github.com/mhs003`); third-party contact
  rows removed and licenses updated.
- Added `README.md`, `docs/ARCHITECTURE.md`, `AGENTS.md` and this changelog.
