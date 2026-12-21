# Changelog

All notable changes to Jump Browser are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and Jump uses
its own semantic-ish version line starting from `0.1.0` (independent of any other app's
versioning).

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
