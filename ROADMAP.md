# Capsa Roadmap & Task Tracker

Local-first living checklist of completed work and upcoming tasks. See [SPEC.md](SPEC.md) for the full architecture and product specification.

---

## Waiting on the maintainer
Things only a person can decide or check. Noted on 2026-12-27.

**On the phone**
- [ ] Before updating: export a backup (profile settings → Data, Trackers & Backup), and note the page you are on in the EPUB you are reading
- [ ] Connect the phone and install the current debug build (EPUB positions + series)
- [ ] Reopen that EPUB: same page? Change the font size and back: still the same page?
- [ ] Import a real manga folder: one title per series, volumes in the right order, and reading moves from one volume to the next
- [ ] Import one big file with several volumes: split correctly, or easy to fix with "Volumes in this file"?
- [ ] Reopen a real webtoon halfway through an episode: same spot?

**Decisions, before any server code** (section 13 of [the server spec](docs/server-spec.md))
- [x] Several accounts from the start: yes. Capsa itself never needs one, and asks for nothing personal until the user creates one.
- [x] AGPL-3.0-or-later for the server: yes
- [x] In its own repository: yes
- [x] Named "Capsa Server". A name of its own can wait until it is useful to other apps.
- [x] Self-hosting and a free hosted version come first. Paid plans are decided later.

**Can go on without these:** reading from the server (Step 1 of Milestone 3), and joining titles imported separately (Step 0).

---

## Milestone 1 — v0.1: Daily-Driver Local Reader

### Library & Organization
- [x] Unified 3-column Library home grid combining root Collections and uncollected works
- [x] Nested Collections (collections inside collections, e.g., `Sci-Fi › Red Rising`) with 2×2 cover mosaics and breadcrumb navigation
- [x] Hold-to-drag organization for both books and collections (animated cover-sized drop placeholder, live grid shifting, drop-into-collection, book-on-book grouping, collection nesting, move-out dock)
- [x] Local SAF single-file & watched-folder import (`.epub`, `.cbz`, `.pdf`) with cover and metadata extraction
- [x] Editable completion percentage + smart `Completed` prompt syncing chapter states
- [x] Fullscreen shared-bounds cover zoom viewer on Work Details (pinch-to-zoom, pan, double-tap, grow/shrink animation)
- [x] Clean core with zero hardcoded sample books, fake stats, or demo entries

### EPUB & PDF Book Reader
- [x] Strict network-isolated paginated WebView EPUB reader (`https://capsa.local/` synthetic origin + CSP nonce)
- [x] Offline EPUB embedded image streaming (covers, maps, illustrations) with two-finger pinch-to-zoom & pan
- [x] Collapsible Table of Contents Parts with chevrons (Reader TOC & Work Details) and accurate page counts
- [x] Draggable native word & sentence selection with Google Play Books-style floating action menu (Highlight + 4 colors, Note, Define [single-word only], in-app Translate, Copy, Search in Book)
- [x] In-app floating translation popover (bilingual dictionaries first for single words, then online services Lingva / SimplyTranslate / MyMemory after a one-time notice, persistent offline cache, source language read from the EPUB, pickers for both languages, one-tap download of the missing dictionary, one-tap Save as Note)
- [x] In-app floating Define popover (own definitions, dictionary entries, spelling suggestions), with dictionary management kept in the settings page
- [x] Pure-Kotlin offline StarDict dictionary engine (`.ifo`/`.idx`/`.dict`/`.dict.dz`), one-tap FOSS pack catalog (WordNet 3.1, GCIDE, WikDict bilingual packs), per-book custom glossary, and external dictionary app fallback
- [x] Static PDF reader with pinch-zoom, pan, and page controls
- [x] Light / Sepia / Dark / AMOLED themes, font size, line height, and side margin live reflow
- [x] Persist & re-render multi-color highlights across sessions (active color indicator in selection popover, live recolor, tap active color to remove)
- [x] Tappable inline note highlights inside chapters (dashed cue, floating note popover on tap with Edit & Delete)
- [x] Volume-key page turning, page-turn animations (Slide / 3D Turn / Fade / None), HUD zoomed-out 3-page overview, customizable Left/Center/Right bottom reading status bar, and shared Ebook Reading settings section

### Typography & Fonts (Book Reader + App UI)
- [x] Zero-bloat on-demand open-source font catalog (~1,600+ Fontsource/OFL fonts cached offline in app storage)
- [x] Live subset font previews (~5 KB `&text=` glyph subsets) on every row + interactive book-page / UI-card preview before downloading
- [x] Custom local font file import (`.ttf`, `.otf`, `.woff2`) for both Book Reader and App UI
- [x] Dynamic App UI typography in Theme Studio (`CapsaTheme`)

### Manga & Webtoon Readers
- [x] Native paged Manga reader (RTL / LTR, single & double-page spread, zoom/pan, margin crop)
- [x] Native vertical long-strip Webtoon reader (side padding, auto-scroll speed)
- [x] CBR / CB7 comics, converted to CBZ on import (password-protected ones are refused)
- [x] Tall-image tiled subsampling for ultra-tall Webtoon strips (`> 8192px`)

### Security, Stats, Rankings & Distribution
- [x] Pre-Import Security Gate v1 (magic bytes, Zip Slip/Bomb protection, EPUB script/tracker sanitization, live verification banner)
- [x] Archive size cap scales with file size, so large comics import while zip bombs are still blocked
- [x] Non-destructive EPUB sanitization (original file kept byte for byte; active content stripped in memory at display time) & crash-safe imports
- [x] Duplicate-import detection and "Delete from Library" (removing a book or source also frees its stored files)
- [x] Theme Studio (Dark / AMOLED / Light, monochrome & calibrated accents, custom hue, surface tint)
- [x] Personal ratings (0–10), Next Reads wishlist, Reading Activity stats & heatmap, Ranked Lists / Tier Lists
- [x] Volume and chapter badges on comic covers, so volumes of one series can be told apart
- [x] Delete a reading session, and tap a heatmap day to list its sessions
- [x] Reading time counts only while the reader is on screen, and is saved as soon as you leave it
- [x] Portable JSON backup export/import
- [x] Backup restore merges by newest change, brings back deleted books, and flags books whose file must be re-imported
- [x] Importing a file again after a restore gives it back to its book, with progress, rating and highlights kept
- [x] Smart Browser downloads send each site only its own cookies, including across redirects
- [x] Library loads with a single query, with decoding and shelf building off the UI thread
- [x] GitHub Actions CI + automated signed Staging APK pre-releases (`app.capsa.staging`) for Obtainium OTA updates
- [x] Release workflow (`v*.*.*`) + IzzyOnDroid / F-Droid Fastlane metadata (`fastlane/metadata/android/en-US/`)
- [x] Root FOSS `LICENSE` file (GPL-3.0-or-later)
- [x] `staging-release.yml` tags in semver prerelease format (`0.1.0-<N>.staging`) for zero-config Obtainium version detection
- [ ] Tag and publish `v0.1.0` stable release & submit to IzzyOnDroid

---

## Milestone 2 — v0.2: Frictionless Online Sourcing
- [ ] Hardened Smart In-App Browser with ad/tracker blocking & automatic `.epub`/`.cbz` download interception through Security Gate
- [x] Read a chapter from any web page: the browser finds its comic pages and opens them in the manga or webtoon reader (temporary copy, never in the library)
- [x] Discover split into Books and Manga, each with its own catalog search, sources and default site (the Library stays mixed)
- [x] "Use this site for manga?" after reading a web chapter: Capsa learns how the site is searched, and opens titles there from then on
- [x] Follow a web series: one tap in the reader saves it to the library with its AniList cover and details, then every chapter read moves it along (only the current chapter is cached)
- [ ] Open the next chapter of a followed series from the end of the current one
- [ ] Cross-platform JS Plugin Spec (`docs/plugin-spec.md`)
- [ ] Sandboxed QuickJS plugin runtime (`allowedDomains` + LAN SSRF blocking) for `EPUB_SEARCH`, `MANGA_STREAM`, and `WEBTOON_STREAM`
- [ ] Offline chapter download/caching for streamed Manga & Webtoons
- [ ] Full `.capsa.zip` portable archive backup (metadata + covers + fonts/glossaries)

---

## Milestone 3 — v0.3: Capsa Server
Our own optional, self-hosted server: it keeps the files and syncs everything between devices. Design in [docs/server-spec.md](docs/server-spec.md). Each step is used for real reading for a week before the next one starts.

- [x] Server specification: data model, API, build order
- [x] Sync engine design: every action and conflict mapped, merge rules tested by simulation ([docs/sync-engine.md](docs/sync-engine.md))
- [x] Confirm the open decisions (listed at the top of this file)

**Step 0 — Prepare Capsa**
- [x] EPUB positions that do not depend on the screen or font size
- [x] The shared position format for comics, webtoons and PDF; webtoons reopen at the exact spot inside a strip
- [x] Series made of several files: a folder import groups them, and the comic readers move from one file to the next
- [x] Several volumes in one file: detected automatically, or split by hand in the reader
- [ ] Join titles that were imported separately, and move a file to another title
- [ ] Volumes of a comic PDF, from its outline
- [x] A content hash on every imported file, filled in for books already in the library
- [ ] Store the text around new highlights, so a repeated phrase is not ambiguous

**Step 1 — Manga on the server**
- [x] Server: folder scan, covers, page streaming, downloads, device pairing (in the `capsa-server` repository, private for now)
- [x] Server: Docker image and compose file, built from the source (amd64 tested)
- [ ] Server: check a real CBR
- [ ] Server: set by hand where each volume of a file starts
- [x] Server: accounts with an admin, and web pages for the first setup, sign-in, devices, users and library scans
- [x] Server: a command line that can do the same, with JSON for scripts and AI agents
- [x] Capsa: sign in with username and password, or scan the QR code of the server; browse and search the server's titles
- [x] Capsa: stream pages in the manga and webtoon readers; download EPUB and PDF through the Security Gate
- [x] Capsa: add a comic on the server to the library
- [x] Progress sync for comics on the server: position, percent, status and rating, with an offer to go where another device stopped
- [x] Capsa: "Keep on this device" for a volume or a whole comic, also with the screen off, checked by the Security Gate
- [ ] Progress sync for books on the server, which are only downloaded so far

**Step 2 — Everything in sync**
- [ ] Make Capsa ready for changes coming from other devices ([docs/sync-engine.md](docs/sync-engine.md), section 8)
- [ ] Library, web series, highlights, ratings, lists and stats on every device, including the first pairing of an existing library
- [ ] History with undo, mass-deletion guard, daily database copies
- [ ] Uploads from Capsa
- [ ] Replace the "Serverless sync" rows on the profile page (WebDAV, S3, Syncthing), which are not built

**Step 3 — Web dashboard**
- [ ] Upload, organise, metadata and cover editing, duplicates, stats
- [ ] Sign in with OpenID Connect
- [ ] OPDS catalog and KOReader progress sync, for other apps and e-readers

**Later — Free hosted version**
- [ ] Answer the open questions in [the server spec](docs/server-spec.md), section 14, including legal advice

---

## Milestone 4 — v0.4: Trackers, Importers & Other Servers
- [x] OPDS 1.2 catalog browser, search & downloader over HTTPS (logins encrypted with an Android Keystore key and kept out of backups)
- [x] Library results in the main Discover search, sent only when the reader asks
- [x] Unencrypted `http://` OPDS servers, on the user's own network only; every other connection stays HTTPS
- [ ] OPDS 2.0 (JSON) catalogs
- [ ] Native Suwayomi connector (Kavita and Komga stay available through OPDS; Capsa Server replaces their planned connectors)
- [ ] Bulk importers: Goodreads CSV, StoryGraph CSV, MAL XML, Mihon/Tachiyomi backup
- [ ] Two-way tracker sync: AniList, Hardcover, MyAnimeList + Open Library metadata enrichment
- [ ] Official F-Droid repository submission (reproducible builds)

---

## Milestone 5 — v1.0+: Desktop, iOS & Audiobooks
- [ ] Audiobook player (`Media3` + Audiobookshelf connector)
- [ ] Desktop app (Rust + GPUI), synced through Capsa Server
- [ ] iOS app sharing the same sync and plugin spec
