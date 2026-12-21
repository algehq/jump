# Reverse-engineering report — Via 7.6.1 → Jump 7.6.1

Target: `mark.via.gp`, versionName **7.6.1**, versionCode 20261210, minSdk 21, targetSdk 37, pulled
from the connected phone (`/data/app/.../base.apk`, 4,339,007 bytes). One `classes.dex` (5.3 MB),
resigned/obfuscated resources, no native `.so` — the whole app is Java/Kotlin on the system WebView.

Tools used: `jadx` (full decompile, 2,682 classes, 3,315 in the obfuscated `defpackage`),
`aapt2 dump badging/permissions/resources/xmltree`, live UI captures via `uiautomator` + screenshots,
and runtime checks on the phone (Android 14, 720×1600 @ 320 dpi = 360×800 dp).

---

## 1. Technology of the original

- **No bundled engine**: pages render in the system Android WebView. Reference libraries (from
  `META-INF/*.version`): AndroidX activity 1.8.1, fragment 1.7.0, recyclerview 1.2.1, viewpager2 1.0.0,
  webkit 1.16.0, core 1.8.0, core-ktx, browser, customview, documentfile, dynamicanimation,
  loader, localbroadcastmanager, print, profileinstaller, savedstate, startup, tracing,
  versionedparcelable, viewpager, lifecycle; kotlinx-coroutines, Dagger, RxJava/autodispose,
  OkHttp/Okio, commonmark (markdown), com.tuyafeng support/dialog/wormhole, LaunchDarkly,
  Aho-Corasick, Firebase Analytics/Crashlytics + Play Services measurement (the paid app's telemetry).
- **Base activity**: `defpackage.ba1` extends `androidx.activity.ComponentActivity` (not AppCompat).
  They roll their own theme attributes and `ContextThemeWrapper`.
- **One Activity** (`mark.via.Shell`) hosting a browser fragment per tab (`mark.via.browser.d`,
  7.6k decompiled lines) and small programmatic view classes.
- **Obfuscation**: R8 with a single-letter package `defpackage` and renamed resources (`a`, `b`, …).
  The `R` ids are split across several classes (`fh2` ids, `oh2` strings, `vg2` dimens, `xg2` drawables,
  `ms`…); layout/string names are single letters in `resources.arsc`.

### Manifest components (all reproduced in Jump, minus telemetry)

| Component | Role |
|---|---|
| `mark.via.Shell` | launcher, `APP_BROWSER`; `singleTask`-like entry, handles all browser chrome |
| `mark.via.Trampoline` | exported VIEW handler for http/https/via + text/html, SEND text, NDEF |
| `mark.via.Search` | `PROCESS_TEXT` and `WEB_SEARCH` handlers |
| `mark.via.CustomTab` + `CustomTabsConnectionService` | Custom Tabs provider |
| `DownloadService`, `DownloadReceiver` | background downloads |
| `ReadAloudService`, `ReadAloudReceiver` | TTS playback service |
| `SearchWidgetProvider`, `TransparentSearchWidgetProvider` | app widgets |
| `FileProvider` (`mark.via.gp.provider`) | sharing downloaded/saved files |

Permissions: INTERNET, network/wifi state, local-network (Android 16), wake lock, location,
install packages, foreground service (+ data sync, media playback), notifications, record audio,
camera, biometrics/fingerprint, credential-manager origin, launcher shortcut, `QUERY_ALL_PACKAGES`,
Play/Firebase permissions. Queries include Chinese OEM permission managers and download managers.

---

## 2. Key classes recovered from the compiled code

| Obfuscated | Role | What we lifted |
|---|---|---|
| `mark.via.browser.d` | browser fragment per tab (animations, menus, WebView, `ArgbEvaluator`, print, file chooser, JS bridge) | architecture, toolbar behaviour |
| `defpackage.zr` | root `FrameLayout`: window background, WebView container (`og`), progress bar, black fullscreen overlay, top toolbar container (`p`), bottom bar container (`q`) | layout hierarchy |
| `defpackage.vd2` (+ `yd2`) | the preference store (getters/defaults for every key) | full pref schema below |
| `defpackage.gi1` | generator of `homepage.html` (CSS in code) + favorite tile markup | home HTML/CSS/JS, gesture threshold, suggestions |
| `defpackage.zh1` | home design state (logo choice/size, search bar, background, icon grid) | defaults: 48 px icons, radius 24, logo 100 %, etc. |
| `defpackage.ls` | menu action table: 41 actions → drawable + label resource | menu action ids, icons, labels |
| `defpackage.bw` | horizontal tab bar (RecyclerView, drag reorder, close, tab menu) | tab bar design |
| `defpackage.zv3` | helper for internal-page HTML (log/resources/error pages) | internal page CSS |
| `defpackage.ux2`, `yy2`, `gy2` | search engines, query templates, suggestion endpoints and parsers | engine ids/URLs/parsers |
| `defpackage.tx2` (search bar), `f41` (favorites), `bv1` (logo) | packed bit-field design info structs | bit layouts decoded below |
| `mark.via.gp.R`-like holders `fh2/oh2/vg2/xg2/qg2/tg2/og2` | obfuscated resource ids | layout/anim/dimen values |

### 2.1 Preference keys and defaults (`vd2`)

| key | default | meaning |
|---|---|---|
| `search2` | −1 (Google) | selected engine id |
| `searchurl` | `https://www.google.com/search?q=` | custom search URL (replaces template) |
| `searchsuggestion` | 31 | suggestion flags (0 = off) |
| `searchshortcuts`, `searchtoolbarorder`, `searchtoolbardisabled` | `""`, `""`, `"-1,-10"` on small screens | suggestion shortcuts / engine toolbar |
| `home` | `about:home` | homepage |
| `textsize` | 100 (or step 1–5 → 130/115/100/85/70) | WebView text zoom % |
| `uachoice` / `uastring` | 0 / — | UA preset ids 0–8 (Android Phone, Android Tablet, Custom, iPad, iPhone, macOS, Symbian, Windows Chrome, IE11) |
| `duachoice` / `duastring`, `dua*` | 0 / — | desktop UA per site |
| `nightmode2` | follow system | 0/1 = day/night (out of sync), 2/3 = follow-system day/night |
| `nightcss`, `nightfilter` | —, 77 in night | force dark / brightness filter |
| `urlbox` | 0 | 0 Sandwich, 1 Toolbar at top, 2 Toolbar at bottom, 3 Two-row toolbar |
| `appui2` | −1/0 | toolbar auto-hide |
| `screenOrientation` | 1 | System / Auto / Portrait / Landscape |
| `keyback` `keyforward` `keyhome` `keytab` `keymenu` | 2, 3, 4, 5, 1 | function-key actions |
| `gesturetoolbarleft/right` | 10 / 11 | swipe-toolbar actions |
| `fab`, `fableftaction`, `fabrightaction`, `fabupaction`, `fabdownaction` | 80, 12, 13, 23, 1 | floating button |
| `cleardata2` / `cleardataonexit2` | 7 / 0 | clear-data mask (Cache=1, Form=2, History=4, WebStorage=8, Cookies=16, AppCache=32) |
| `restoreclosedtabs` | 0 | Don't restore / Always restore / Ask first |
| `adblockedtimes` | 0 | blocked counter |
| `hiddenmenus` / `displayedmenus` / `hiddenctxmenus` | `[]` / 30-id order / `6,29,39` (`6,29` small) | menu customisation |
| `favinfo` | 1638448 | favorites grid bit-field |
| `searchinfo` | 2490468 | search bar bit-field |
| `logoinfo2` | 193766400 | logo bit-field |
| `downloaddir`, `dlmanager`, `readertextsize` (17), `readerthemecolor` (0), `readaloudspeed` (100), `ignoredsslwarning` (0), `bookmarksorder` (0), `bookmarksviewmode` (0), `language` (null), `skins` (`skin` key), `bghome`, `taghome`, `csstheme`, `uifont` | as listed | misc |

Decoded bit-fields:
- `favinfo`: `width = v & 127`, `height = (v>>7) & 127` (0 → width), `radius = (v>>14) & 127` used as `min(w,h)*r/200`, bit 21 = icons disabled, bit 22 = icon-first.
- `searchinfo`: `radiusRaw = v & 127` → `min(w,h)*r/200`, `strokeWidth = (v>>21) & 7`, bit 24 = underline, other bits opacity/stroke opacity.
- `logoinfo2`: opacity/width/height/line flags.

### 2.2 Menu actions (`ls.a(context, id) → as(id, icon, title, label)`)

Default `displayedmenus` order (small screens replace index 28 `29` with `41`):

```
1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,25,34,33,39,30,28,23,29,31,35
```

| id | label | icon | id | label | icon |
|---|---|---|---|---|---|
|1|Night mode / Day mode|sun/moon|20|Network log|list|
|2|Bookmarks|star|23|Mark as ad|mark|
|3|History|clock|24|Reload|reload|
|4|Downloads|download|25|Scan QR code|qr|
|5|Incognito mode / Exit incognito|ghost|26|Site configuration|globe-check|
|6|Share|share|27|Scripts|code-file|
|7|Add bookmark / Edit bookmark|star+|28|Ad blocking|shield|
|8|Desktop site / Mobile site|monitor|29|Text size|Aa|
|9|Tools|sliders|30|Orientation|rotate|
|10|Settings|hex nut|31|Clear data|trash|
|11|Find in page|magnifier|32|Print/PDF|printer|
|12|Save|bookmark ribbon|33|Read aloud|speaker|
|13|Saved pages|page|34|Add to home screen|phone+|
|14|Translate|A/文|35|Customize menu|grid/pencil|
|15|View source|`</>`|36|Reader mode|book|
|16|Full-screen|corners|37|Open with|open-out|
|17|Show/Block images|image|38|Game mode|gamepad|
|18|Resource sniffer|broadcast|39|AI|sparkle bubble|
|19|User-agent|phone|40|Add favorite / Edit favorite|heart|
| | | |41|Report abuse|flag|

`g62` separately maps action codes 0–30 for gesture / floating-button / function-key actions
(0 last tab, 1 reload, 4 input URL, 5 new tab, 6 add bookmark, 7/30 history, 9 close tab, 10/11 prev/next tab,
12/13 back/forward, 14 find, 15 JavaScript, 16 close all, 20 view source, 23 …).

### 2.3 Home page (`gi1.a` / `gi1.b` / `gi1.c`)

Structure: `#content` (absolute, `top:25%`, media queries at min-height 250/350/450/650/850 px → 62/87/135/195/255 px, `transition .14s`)
→ `.search_part` (`display:table; width:90%; max-width:600px; margin:0 auto 20px`) → `a.logo[href=via://bookmarks]` (inline SVG/base64 or custom logo)
→ `.search_bar_wrapper` (margin-top 15 px) → form `.search_bar` with `#search_submit` (56 px, float right, hidden) + `#search_input`
(height 46 px, padding 0 12 px, font 15 px) + `#search_bar_trigger` (absolute overlay, opens native search)
→ `#bookmark_part > #box_container` grid (`repeat(auto-fill, 48px)`, `column-gap:18px`) with `.box` tiles
(`.title` 48×48, radius 24, line-height 48, 15 px; `.overlay` favicon `background-size:cover`; `.url` 10 px under it)
→ inline scripts: `search()` → `location.href='via://search?q=…'`, `showButton/hideButton`, `initSearchBarTrigger()`,
`initGesture()` (swipe down > **88.2 px** at scrollTop 0 → translateY + opacity fade → native search),
`OpenSuggestion` (creates `.opSug_wpr` table, `td` padding 10px 17px / 14 px font, posts
`{action:106,text}` to `window.via.postMessage(secret, json)`).
Theme aware via `prefers-color-scheme` (text `#1b1b1b`/`#dedede`, borders `rgba(0,0,0,.1)`/`rgba(255,255,255,.1)`).
`c(ai1)` tile markup = title, overlay, url, link.

Jump keeps this structure and all numeric metrics; differences: own SVG logo, `window.jump` bridge,
favorites grid shows favorites (fav=1) instead of Via's favorites list, no drag-sort.

### 2.4 Colours, dimens, styles (`values/*.xml`, `styles.xml` themes `t` light / `u` dark)

- Window `#ffffff` / `#121212`; panels/rounded window `@drawable/u|v` radius 24 dp, `#1c1b1d` dark; toolbar bg white / `#1c1b1d`.
- Text `#232323` / `#dedede`; icons `#bcbcbc` dark; hints `#727272` / `#aaaaaa`; subtext `#9e9e9e`.
- Accent `#6f8de1`, pressed `#617ac1`, disabled `#48598b`; ripple `#30808080` (exit fade 300 ms); blocked `#cc0000`.
- Rows 48 dp (toolbar, buttons), two-row 54 dp, icons 24 dp, pills 48 dp, icon grid 36–48 dp.
- Dialog styles: `Anim.Dialog` = alpha 0→1 + translateY 10%→0 + scale .9→1 pivot bottom (220 ms, path interpolator `M0,0 C.05,0 .133,.06 .166,.4 C.208,.82 .25,1 1,1`), exit 180 ms reverse; sheet variants without translate; dim 0.2 (dialogs) / 0.35 (sheets).
- Window animations `o/p/q/r`: fade + ±120 px slide, 160 ms; page slide `j/k/l/m`: translate 100% ↔ −30%, 220 ms, accelerate-decelerate.
- Icons: vector viewport 96×96, stroke width `?attr/a7` = 5.923 or 6.417, round caps/joins, glyphs inside ≈9–87 units.

Live pixel sampling (720×1600, density 2) confirmed: window/toolbar `#121212`, sheet `#1c1b1d`, settings field `#2d2d2d`, title text `#dedede`, home search border `#464646`; glyph boxes: top icons 36×35 px,
bottom bar back/forward 17×36, home 36×36, tab 36×36, menu 34×32, title "Homepage" 153×30 px (16 sp).

### 2.5 Internal pages and bridge

Original schemes: `via://`/`v://` for `home`, `bookmarks`, `history`, `downloader`, `offline`, `search`, `scanner`, `readaloud`, `skins`, `log`;
pages are local HTML files (`homepage.html`, `log.html`, `res.html`, `images.html`) generated by `zv3` helpers — CSS
`body{width:600px;margin:auto;text-align:center}`, `.box`, `.tag` chips (`#cd8282` JS/CSS, `#5c91cb` resources), `.hint{padding:50px 5px}`.
Suggestion protocol: `OpenSuggestion.pushSuggestions([...])` called from native after `{action:106,text}` posts.

Jump reproduces this as `https://jump.internal/<page>` intercepted by `shouldInterceptRequest`, using a
`window.jump.postMessage(secret, json)` bridge with actions:
106 suggestions, 201/202/203 internal page actions (delete/edit/clear/add), 301 sniffer results, 302 mark-as-ad selector,
350 reader result, 501 blob download (base64), 601 copy image, 701 translate text.

### 2.6 Search engines (`ux2`)

ids: −1 Google `https://www.google.com/search?q=`, −2 Baidu `https://m.baidu.com/s?word=`, −3 Bing `www.bing.com/search?q=`,
−4 Shenma `https://yz.m.sm.cn/s?q=`, −5 360 `https://m.so.com/s?q=`, −6 Sogou `https://wap.sogou.com/web/sl?keyword=`,
−7 Yandex `https://yandex.com/search/touch/?text=`, −8 Yahoo `search.yahoo.com/search?p=`, −9 Startpage, −10 DuckDuckGo,
−11 Toutiao, −12 Metaso; suggestion feeds for Google (`clients1.google.com/complete/search?hl=..&output=chrome&q=` or
`suggestqueries.google.com`), Bing (`api.bing.com/qsonhs.aspx?...`), Baidu, 360, Sogou, Yandex, Yahoo (JSONP).
Ordering depends on country/language (Baidu first in CN; Yandex added for RU; Yahoo/Startpage outside CN).

---

## 3. What Jump replicates vs. deliberate differences

**Replicated (verified on device)**: home screen (structure, metrics, swipe-down search, suggestions), sandwich/bottom/top/two-row
toolbar layouts, tab panel + persistent tab bar, 41-action menu sheet with paging/dots/exit row, native search page with
live suggestions and engine pills, settings tree with search and slide transitions, customization live preview,
bookmarks/favorites, history (grouped, searchable), downloads (DownloadManager, progress, open, delete), saved pages,
incognito space, ad blocking (ABP subset, cosmetics, counter, per-site, mark as ad), reader mode, in-place translation,
read aloud, view source, save page/PDF, shortcuts, find bar, UA presets, text size, orientation, clear data, night mode
with recreated activity, site configuration sheet, link/image context sheets, QR scanner (Camera2 + ZXing), user scripts,
AI provider shortcut, report abuse, share/open-with, LAUNCHER/VIEW/SEND/WEB_SEARCH/PROCESS_TEXT intents.

**Simplified or not implemented (documented differences)**
- No telemetry, analytics, crash reporting, update pings or accounts (Firebase etc. removed).
- Sync/WebDAV is UI + local timestamp only; password manager is a preference page without autofill database; filter/script
  "UPDATE" and "subscriptions" do not fetch remote lists (manual rules and scripts only).
- AI: opens the chosen provider's site with the prompt instead of storing API keys for direct API calls.
- Read aloud uses the platform TextToSpeech engine rather than a bundled service; resource sniffer lists media/link
  candidates found by DOM scan rather than hooking the network stack for media manifests.
- No Custom Tabs provider, home-screen widgets, skins/web fonts, video-player gesture controls, floating button,
  drag-to-reorder tab bar / favorites, or UI languages other than English.
- Default menu order is the reference's factory order (the live device had a user-customised order).
- Own icon set and logo (same grid/stroke language and palette, drawn from scratch in code).

---

## 4. Build-size engineering

Reference APK: 4.34 MB (dex 7.7 MB uncompressed, Firebase/Play/RxJava/Kotlin/Firebase included).
Jump debug APK: 3.3 MB (3 dex files, no shrinking). Jump release APK with R8 full mode + resource shrinking,
Kotlin stdlib alignment (`kotlin-stdlib*` forced to 1.8.22), `resourceConfigurations=["en"]`, and no unused
`dynamicanimation` dependency: **695,745 bytes (0.66 MB)** — 67 entries, single `classes.dex` 1.27 MB uncompressed.
Keeping `com.google.zxing.**` intact costs roughly 0.4 MB of dex; trimming it further would require narrowing the
decode formats or replacing ZXing with a minimal QR decoder, at the cost of scanner robustness.
