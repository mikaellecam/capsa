# Capsa — Product & Technical Specification

> **Name:** **Capsa** *(Latin for the portable Roman case used to carry scrolls on the go)*
> **Target Platform (Phase 1):** Native Android (Kotlin + Jetpack Compose)
> **Future Native Clients:** iOS (Swift/SwiftUI), Desktop (Rust + GPUI) — sharing the same open data schemas, sync protocol, and JS plugin spec rather than a cross-platform UI framework.
> **License & Distribution:** 100% FOSS — GitHub Releases, Obtainium, IzzyOnDroid, and official F-Droid (Reproducible Builds).

---

## 1. Vision & Product Principles

Capsa is a fast, lightweight, local-first reading application that unifies **Books (EPUB/PDF)**, **Manga**, and **Webtoons** (with **Audiobooks** planned later) into one cohesive, high-craft experience.

### Guiding Principles
1. **Native Speed, Zero Bloat:** Built natively per platform for instant cold starts, 120Hz scrolling, and low RAM overhead.
2. **Three First-Class Reading Experiences:** Never compromise one medium for another. Books feel like Google Play Books; Manga feels like Mihon/Mangafox; Webtoons feel like the native Webtoon app.
3. **100% Clean Core (Bring-Your-Own-Source):** The core repository ships with **zero** hardcoded third-party scrapers, scan sites, or shadow libraries. All external sources are user-configured (local folders, OPDS URLs, self-hosted servers, or user-added JS plugins).
4. **Security-First by Default:** Every downloaded or imported file passes through an automated **Pre-Import Security Gate** with clear user feedback—protecting against disguised files, malicious EPUB scripts, trackers, zip bombs, and shady websites.
5. **Local-First & Sync-Ready:** Zero backend required to run. Every database record uses sync-ready metadata (`UUIDv7`, `updatedAt`, soft deletes) so future Desktop/iOS/Web sync plugs in cleanly.
6. **Open Building Blocks, Zero Lock-In:** Leverage battle-tested open-source engines (e.g., Readium, Coil) behind clean internal interfaces so any component can be forked, patched, or replaced freely.

---

## 2. Core Reading Experiences

### 2.1 Book Reader (EPUB 2/3, PDF)
* **Goal:** Match or beat Google Play Books for comfort, typography, and smoothness.
* **Engine:** [Readium Kotlin Toolkit](https://github.com/readium/kotlin-toolkit) wrapped behind an internal `BookReaderEngine` interface.
* **Features:**
  * Reflowable layout with custom fonts (bundled FOSS fonts like Literata, Atkinson Hyperlegible, Inter, OpenDyslexic + user-imported `.ttf`/`.otf`).
  * Adjustable font size, line height, paragraph spacing, margins, and alignment.
  * Themes: Light, Sepia, Dark, True AMOLED Black, plus custom background/text colors.
  * Smooth **Google Play Books-style 3D page-curl** / slide / fade page transitions + volume-key page turning.
  * Highlights (multi-color), text notes, bookmarks, **built-in instant Dictionary** (offline FOSS StarDict/Wiktionary + optional online lookup), in-book full-text search, and interactive Table of Contents.
  * Precise position persistence using Readium **Locator JSON** (survives font/screen-size changes across devices).

### 2.2 Manga Reader (CBZ, CBR, CB7, PDF, Streamed Images)
* **Goal:** Crisp, responsive paged reading tailored for Japanese/Western comics.
* **Engine:** Native Jetpack Compose `HorizontalPager` + `Coil 3` + `telephoto` (subsampling zoomable image).
* **Features:**
  * Reading modes: **Right-to-Left (Manga)**, **Left-to-Right (Comics)**, and **Double-Page Spread** (auto-detect wide landscape spreads, configurable for tablets/landscape).
  * Pinch-to-zoom, double-tap smart zoom, and pan across zoomed pages.
  * Automatic white/black margin cropping (optional toggle).
  * Aggressive background prefetching (prefetch next 3–5 pages + next chapter metadata) so page turns feel instantaneous.
  * Volume-key navigation, tap-zone customization, and brightness/blue-light overlay.

### 2.3 Webtoon Reader (CBZ, Streamed Vertical Strips)
* **Goal:** Seamless, butter-smooth infinite scrolling for long-strip manhwa/webtoons.
* **Engine:** Native Jetpack Compose `LazyColumn` with zero spacing between slices + tiled subsampling decoding.
* **Critical Technical Detail:** Webtoon images can exceed Android's GPU maximum texture height (e.g., >8192px). The decoder must automatically tile/slice ultra-tall images (`BitmapRegionDecoder` / `telephoto`) to prevent blank textures or OOM crashes.
* **Features:**
  * Gapless vertical scrolling with optional horizontal side-padding control (for wide screens/tablets).
  * Smooth seamless transition to the next chapter (pull-up or continuous feed).
  * Tap-to-scroll (one screen down) and configurable auto-scroll speed.
  * Exact pixel/percentage scroll-offset persistence per chapter.

### 2.4 Audiobooks (Reserved for Future — v1.0+)
* Data model reserves `MediaType.AUDIOBOOK` and chapter/timestamp locators (`positionMs`).
* Future engine: Android **Media3 (ExoPlayer)** + Readium Audiobook Manifest + Audiobookshelf API.

### 2.5 Visual Direction & Motion Craft
* **Aesthetic:** Ultra-minimal monochrome UI where book, manga, and webtoon artwork provides the primary color (bright, true-to-original full-color covers with zero dark dimming overlays).
* **Linear / Zen-Style Accent Theme Engine (Onboarding & Settings):** Users start with **Pure Monochrome** (Dark / Light / True AMOLED) or pick **1–2 subtle accent/tint colors** (presets like Warm Amber, Linear Indigo, Roman Crimson, Sage, custom color picker, or Android **Material You** wallpaper sync). The global chrome remains restrained and monochrome, using the chosen accent sparingly for active indicators, progress bars, focus states, and the stepped reading activity heatmap.
* **Floating Liquid Glass Navigation:** Translucent floating bottom pill capsule (`Library`, `Discover`, `Rankings`, `Profile`) with frosted blur and subtle specular top rim highlight.
* **Thoughtful Micro-Animations:** Tactile spring physics, shared-element cover-to-reader transitions, subtle HUD fade/blur, and Play Books-style page-curl animations—never flashy or sluggish.
* **Mangafox-Level Customization (100% Free):** Every reading layout, tap-zone, crop, filter, and direction setting unlocked with zero paywalls.

---

## 3. Sourcing Architecture

All content flows through a single internal `SourceProvider` contract (`search`, `getWorkDetails`, `getChapters`, `fetchContent`), keeping the UI completely decoupled from *where* a book or chapter came from.

### Layer 1: Local Storage (v0.1 — Day 1)
* **Formats:** `.epub`, `.cbz`, `.cbr`, `.cb7`, `.pdf`, and loose image folders.
* **Import Methods:**
  * Android **Storage Access Framework (SAF)** folder watching (auto-scan user-selected directories without requiring broad storage permissions).
  * Single-file import & Android "Open with Capsa" / Share Sheet intent handling.
* **Metadata Extraction:**
  * EPUB: OPF metadata (title, author, series, description, cover, ISBN).
  * CBZ/CBR: Embedded `ComicInfo.xml` metadata + smart filename parsing (`Series - Vol. 01 Ch. 005.cbz`) + first-page cover extraction.

### Layer 2: In-App Smart Browser (v0.2)
* A lightweight, hardened Android WebView tab built into the app.
* **One-Tap Direct Import:** Intercepts clicks/downloads for `.epub`, `.cbz`, `.cbr`, `.cb7`, and `.pdf` URLs, runs them through the **Pre-Import Security Gate**, and imports them straight into Capsa's library—eliminating the external browser + Downloads folder workflow.
* **Web Reader Fallback (Optional):** Allows extracting chapter images from an open webpage into Capsa's native Manga/Webtoon reader overlay (useful for sites behind Cloudflare Turnstile or one-off websites without a plugin).

### Layer 3: Pluggable JS Extension Engine (v0.2)
* **Why JS Plugins:** One tiny, language-agnostic `.js` plugin contract handles **online EPUB search**, **Manga streaming**, and **Webtoon streaming**—and will work identically on future Swift iOS (JavaScriptCore) and Rust Desktop (QuickJS/Boa) clients.
* **Android Runtime:** Embedded **QuickJS** (FOSS, lightweight, sandboxed) exposing only safe bridge functions (`http.get`, `http.post`, `html.parse` / CSS selectors, `json`).
* **Clean Core Guarantee:** Capsa ships with **zero** preinstalled plugins or hardcoded plugin repository URLs. Users explicitly import a `.js` file or add a third-party JSON plugin index URL in Settings.
* **Plugin Capabilities:**
  * `EPUB_SEARCH`: `search(query)` -> returns metadata + direct download URLs (downloaded through the Security Gate into local library).
  * `MANGA_STREAM` / `WEBTOON_STREAM`: `search(query)`, `getDetails(id)`, `getChapters(id)`, `getPages(chapterId)` -> streams directly with optional offline chapter caching (`.cbz` or cached image directory).

### Layer 4: Self-Hosted Servers & Open Catalogs (v0.3)
* **OPDS 1.2 & OPDS 2.0 Client:** Instantly connects to Calibre-Web, Kavita, Komga, Ubooquity, Stump, Standard Ebooks, and Project Gutenberg via a single URL.
* **Capsa Server:** Our own optional server for files, page streaming and sync. See [docs/server-spec.md](docs/server-spec.md).
* **Native Server Adapters:** A direct client for **Suwayomi** (giving access to the full Mihon/Tachiyomi extension ecosystem for users who run it), and later **Audiobookshelf**. Kavita and Komga are supported through OPDS.

---

## 4. Data Model (Local-First & Sync-Ready)

Stored locally in **Room (SQLite)**. Designed from Commit #1 so a `Work` can exist in your library, history, and rankings **even if zero files are downloaded**.

### Core Entities

```text
Work (Abstract Title — Book / Manga / Webtoon / Audiobook)
├── id: UUIDv7 (Primary Key)
├── mediaType: BOOK | MANGA | WEBTOON | AUDIOBOOK
├── title, sortTitle, originalTitle, authors[], description, tags[]
├── coverLocalPath, coverRemoteUrl
├── status: UNTRACKED | PLAN_TO_READ | READING | COMPLETED | ON_HOLD | DROPPED
├── personalRating: Float? (0.0 – 10.0, supports half-stars or 10-point scale)
├── personalNotes: String?
├── startedAt, finishedAt, updatedAt, deletedAt (Epoch ms UTC)
└── externalIds: Map<TrackerType, String> (ISBN, AniList, MAL, Hardcover, OpenLibrary, MangaUpdates)

WorkSource (0..N readable sources linked to a Work)
├── id: UUIDv7
├── workId -> Work.id
├── sourceType: LOCAL_FILE | OPDS | KAVITA | KOMGA | SUWAYOMI | JS_PLUGIN
├── uriOrRemoteId: String
├── format: EPUB | CBZ | CBR | PDF | STREAM
├── localCachePath: String? (null if streamed or remote-only)
├── contentHash: String? (SHA-256 of the file as received, before any CBR/CB7 conversion)
├── securityStatus: VERIFIED | SANITIZED | UNVERIFIED
└── updatedAt, deletedAt

Chapter (Chapters/Volumes for Manga/Webtoon, or single/multi-file parts for Books)
├── id: UUIDv7
├── workId -> Work.id
├── sourceId -> WorkSource.id
├── number: Float?, volume: Float?, title: String
├── isRead: Boolean, isDownloaded: Boolean
├── progressLocator: String? (JSON, the same for every device: docs/server-spec.md, section 4)
└── lastReadAt, updatedAt

Annotation (Highlights & Bookmarks)
├── id: UUIDv7
├── workId -> Work.id
├── chapterId -> Chapter.id?
├── type: BOOKMARK | HIGHLIGHT | NOTE
├── locatorJson: String (exact position/range)
├── quoteText: String?, noteText: String?, colorHex: String?
└── createdAt, updatedAt, deletedAt

Collection (Shelves, Custom Lists & Ranked Tier Lists)
├── id: UUIDv7
├── name: String, description: String?
├── kind: SHELF | RANKED_LIST | TIER_LIST
└── updatedAt, deletedAt

CollectionEntry
├── collectionId -> Collection.id
├── workId -> Work.id
├── rankPosition: Int (drag-to-reorder ranking)
├── tierLabel: String? (e.g., "S", "A", "B", "C")
└── updatedAt

ReadingSession (Stats & Streaks)
├── id: UUIDv7
├── workId -> Work.id
├── startedAt, endedAt, durationSeconds
├── pagesOrPercentDelta: Float
└── deviceId: UUID
```

### Future Multi-Device Sync Strategy (Desktop & iOS Ready)
Capsa works fully without a backend. Sync between devices is provided by **Capsa Server**, an optional self-hosted server that also keeps the files. It replaces the earlier plan for serverless WebDAV / S3 sync. The server is described in [docs/server-spec.md](docs/server-spec.md) and the merge rules in [docs/sync-engine.md](docs/sync-engine.md).

---

## 5. Rankings, Tracking & Import/Export

### Personal Rankings, Next Reads Wishlist & Stats (Built-In, Offline-First)
* **Next Reads Wishlist (Zero-Download Queue):** Search universal public metadata databases (**Open Library** & **Hardcover** for Books; **AniList** & **MangaUpdates** for Manga/Webtoons — acting like an IMDb for reading) to bookmark any title with cover, synopsis, and metadata without downloading a file (`Work` with `status = PLAN_TO_READ` and 0 `WorkSource` entries). Supports drag-to-reorder priority ordering ("Up Next" queue), personal "why I want to read this" notes, and one-tap **Find in Sources / Import File** when you're ready to start reading.
* **Flexible Scoring:** Switchable between 5-star (half-star), 10-point, or 100-point scale (stored normalized 0–100 internally).
* **Custom Ranked Lists & Tier Lists:** Create ranked collections (e.g., *"Top Sci-Fi Novels"*, *"2026 Manga Tier List"*) with drag-and-drop ordering.
* **Reading Analytics:** Weekly, Monthly, and Yearly stats view with a **GitHub-style stepped reading heatmap** driven by the user's active theme accent (e.g., stepped monochrome luminance or subtle chosen accent shade—never clashing), daily streak, time spent per format, books/chapters completed per year, and genre breakdown.

### Importers (One-Way Bulk Import)
* **Goodreads CSV** (books, shelves, star ratings, read dates)
* **StoryGraph CSV**
* **MyAnimeList XML**
* **Tachiyomi / Mihon Backup** (`.tachibk` / `.proto.gz` — maps titles, categories, and read chapter numbers into `Work` entries)
* **Capsa Portable Backup (`.capsa.zip`):** Open, documented JSON export of your entire database + highlights + covers so your data is never trapped.

### Two-Way External Trackers (OAuth / API)
* **Manga & Webtoons:** AniList (GraphQL), MyAnimeList (REST), MangaUpdates.
* **Books:** Hardcover (GraphQL), Open Library (metadata + cover enrichment).
* **Conflict Resolution:** Match works by external ID first, then fuzzy title+author matching with a manual "Link/Confirm" UI so imports never create messy duplicates.

---

## 6. Security Gate, Sanitization & Hardened Browsing

Because users may import files from untrusted sites or browse third-party websites, Capsa builds defense-in-depth directly into its ingestion, rendering, and browsing pipelines.

### 6.1 Pre-Import Security Gate (`core:security`)
Every file entering Capsa—whether via Local Import, Smart Browser download, OPDS, or JS Plugin—passes through an automatic millisecond-fast verification pipeline before being indexed or opened:

1. **Magic-Byte Verification:** Inspects real binary headers (e.g., ZIP `50 4B 03 04` + EPUB `mimetype`, PDF `%PDF-`, RAR/7z signatures) rather than trusting file extensions. Immediately rejects disguised `.apk`, `.dex`, `.exe`, or HTML error pages.
2. **Archive Safety Limits (EPUB / CBZ / CBR / CB7):**
   * **Zip Slip protection:** Validates every archive entry path against canonical root traversal (`..` / absolute paths).
   * **Zip Bomb protection:** Enforces configurable caps on total uncompressed size, compression ratio, and file entry count before reading.
   * **Strict Allowlist for Comic Archives:** Only reads verified image files (by magic bytes: JPEG, PNG, WebP, AVIF, GIF) and `ComicInfo.xml`; ignores any unexpected files inside archives.
   * **Image Decompression Bomb protection:** Reads bounds via `inJustDecodeBounds` and enforces maximum pixel-count thresholds before decoding into memory.
3. **EPUB & XML Sanitization:**
   * Disables DTD & XML External Entities (XXE) on all XML parsers (`container.xml`, `.opf`, `.ncx`, `ComicInfo.xml`).
   * Scans EPUB XHTML documents for embedded `<script>` tags, inline JS event handlers (`onload`, `onerror`, `onclick`), `<iframe>`/`<object>` tags, and external `http(s)://` resource links (tracking pixels / remote CSS).
   * Stores the original file unmodified; active content is stripped from each chapter in memory when the reader displays it.
   * Enforces a **strict network-isolated WebView CSP** (`default-src 'self'`) inside the EPUB reader so books can never phone home or execute untrusted scripts.
4. **Static PDF Rendering:** Renders PDFs strictly as static pages with embedded PDF JavaScript and auto-launch actions disabled; prompts the user before opening any external link.

### 6.2 Transparent User Notifications (Trust UX)
Users always see the Security Gate working when downloading or importing a source:
* **In Progress:** Compact banner/notification step: *"Checking file integrity & safety…"*
* **Clean Pass (`VERIFIED`):** Subtle confirmation toast/badge: *"Verified clean · Ready to read"*.
* **Auto-Sanitized (`SANITIZED`):** Informative notice with expandable details (e.g., *"Imported safely — blocks 3 external trackers and 1 embedded script while reading"*).
* **Blocked (`REJECTED`):** Clear quarantine alert explaining why the file was rejected (e.g., *"Blocked: file is a disguised Android APK, not an EPUB"* or *"Blocked: archive exceeds safety limits"*), deleting the temp file automatically.

### 6.3 Hardened In-App Browser
* **Built-In Ad & Tracker Blocker:** Intercepts `shouldInterceptRequest` against lightweight FOSS filter lists (EasyList / EasyPrivacy host & cosmetic rules) to eliminate malvertising and pop-under redirects.
* **Strict Download & Navigation Policy:**
  * Hard-blocks `.apk` downloads, popup windows (`setSupportMultipleWindows(false)`), clipboard hijacking, and `intent://` app-launch redirects.
  * Only allows downloads matching supported reading formats (verified by the Security Gate).
  * `setAllowFileAccess(false)` and isolated/one-tap-clearable browser cookies & cache.

### 6.4 Sandboxed JS Plugin Runtime (QuickJS)
* Zero filesystem access and zero Android SDK/API exposure.
* **Per-Plugin Domain Allowlist:** Every plugin manifest declares `allowedDomains`; the Kotlin `http` bridge rejects requests to any undeclared domain and **always blocks private LAN/loopback IPs** (`127.0.0.0/8`, `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `169.254.0.0/16`) to prevent SSRF attacks on the user's home network.
* Hard memory limits and per-call execution timeouts to prevent CPU hangs or crypto-mining scripts.

---

## 7. F-Droid & Parallel Distribution Compliance

To distribute simultaneously on **GitHub Releases**, **Obtainium**, **IzzyOnDroid**, and **official F-Droid** with seamless cross-updates:

1. **100% FOSS Dependencies Only:**
   * **Forbidden:** Google Play Services (`com.google.android.gms:*`), Firebase, Crashlytics, proprietary analytics, closed-source SDKs, non-free fonts.
   * **Allowed:** AndroidX, Jetpack Compose, Readium Kotlin Toolkit, Coil 3, Room, OkHttp, Kotlinx Serialization, Koin, QuickJS, Telephoto, Apache/MIT/BSD/GPL/MPL libraries.
2. **Reproducible Builds (Shared Signing Key):**
   * Configure deterministic Gradle release builds (`includeInApk = false` for dependency metadata block, deterministic ordering).
   * Publish signed release APKs on GitHub Releases so F-Droid verifies bytecode reproducibility and ships **your exact signature**—allowing users to update interchangeably from GitHub, Obtainium, IzzyOnDroid, or F-Droid without uninstalling.
3. **Clean Shell Policy:**
   * Zero hardcoded pirate/scan URLs, zero bundled plugin repositories, zero auto-downloaded executable binaries.

---

## 8. Android Tech Stack & Project Structure

### Libraries
* **Language / UI:** Kotlin, Jetpack Compose (Material 3), Navigation Compose
* **DI:** Koin *(fast compile times, pure Kotlin, zero kapt overhead)*
* **Database:** Room (SQLite) + DataStore (user preferences)
* **Networking:** OkHttp + Kotlinx Serialization
* **EPUB / PDF:** Readium Kotlin Toolkit (`readium-shared`, `readium-streamer`, `readium-navigator`)
* **Images / Manga / Webtoon:** Coil 3 + Telephoto (`zoomable-image-coil3`) + FOSS archive libraries for `.cbz`/`.cbr`/`.cb7`
* **JS Plugin Engine:** QuickJS-kt (embedded FOSS JS engine)

### Modular Repository Layout
```text
capsa/
├── SPEC.md
├── app/                     # Android app shell, Compose navigation, theme, DI wiring
├── core/
│   ├── model/               # Pure Kotlin domain models (Work, Chapter, Locator, SecurityReport)
│   ├── database/            # Room entities, DAOs, migrations, backup export/import
│   ├── security/            # Pre-Import Security Gate, magic-byte check, zip/EPUB sanitizer
│   ├── designsystem/        # Reusable Compose UI components, themes, typography
│   └── network/             # Shared OkHttp client, cookie jar, SSRF guard, ad-block filters
├── feature/
│   ├── library/             # Unified library grid/list, filters, shelves, search
│   ├── reader-book/         # Readium EPUB/PDF reader UI, highlights, typography controls
│   ├── reader-image/        # Native Manga (paged) & Webtoon (vertical strip) reader UI
│   ├── browser/             # Hardened in-app browser with ad-block & direct file interception
│   ├── discover/            # Plugin catalog browser + OPDS/server browse UI
│   └── rankings/            # Personal ratings, tier lists, reading stats, tracker sync UI
├── source/
│   ├── local/               # SAF folder scanner, EPUB/ComicInfo.xml metadata extractor
│   ├── server/              # Capsa Server client, and the rules for reaching a server at home
│   ├── opds/                # OPDS 1.2 & 2.0 parser/client
│   ├── plugins/             # Sandboxed QuickJS runtime + JS plugin contract & loader
│   └── trackers/            # AniList, Hardcover, MAL, Open Library, CSV/XML importers
└── docs/
    ├── plugin-spec.md       # Cross-platform JS plugin specification (Android/iOS/Desktop)
    ├── server-spec.md       # Capsa Server: data model & API
    └── sync-engine.md       # What is synced, merge rules, every known conflict
```

---

## 9. Phased Roadmap

### Milestone 1 — v0.1: Daily-Driver Local Reader (MVP)
* **Goal:** An app you genuinely enjoy using every day for local Books, Manga, and Webtoons.
* **Deliverables:**
  * Unified Library UI (filter by Books / Manga / Webtoons, status tabs, search, cover grid).
  * Local SAF folder import + single-file import (`.epub`, `.cbz`, `.pdf`) with automatic cover & metadata extraction.
  * **Pre-Import Security Gate v1** (magic bytes, Zip Slip/Bomb checks, EPUB script/tracker detection + live verification notification UI).
  * Book Reader (Readium): themes, fonts, highlights, bookmarks, TOC, persistent reading position, strict network isolation.
  * Manga & Webtoon Reader: RTL/LTR paged mode, double-page spread, gapless Webtoon vertical scroll with tall-image tiling, zoom, margin crop.
  * Personal Ratings (0–10 / half-star), Reading Status, Shelves, and Basic Reading Stats.
  * F-Droid-compliant Reproducible Build GitHub Release (installable via Obtainium).

### Milestone 2 — v0.2: Frictionless Online Sourcing
* **Goal:** Eliminate leaving the app to find EPUBs or read Manga/Webtoons online—safely.
* **Deliverables:**
  * Hardened Smart In-App Browser with ad/tracker blocking + automatic `.epub`/`.cbz` download interception routed through the Security Gate with live status notifications.
  * Cross-platform JS Plugin Spec (`docs/plugin-spec.md`) + sandboxed QuickJS engine (`allowedDomains` + LAN SSRF blocking) supporting `EPUB_SEARCH`, `MANGA_STREAM`, and `WEBTOON_STREAM` plugins.
  * Offline chapter download/caching for streamed Manga & Webtoons.
  * Portable `.capsa.zip` backup/restore + Custom Ranked Lists & Tier Lists.

### Milestone 3 — v0.3: Capsa Server
* **Goal:** Keep heavy files off the device, and keep every device in step.
* **Deliverables:**
  * Optional self-hosted server: file storage, page streaming, full sync with history, web dashboard ([docs/server-spec.md](docs/server-spec.md)).

### Milestone 4 — v0.4: Trackers, Importers & Other Servers
* **Goal:** Connect your entire reading life.
* **Deliverables:**
  * OPDS 1.2 / 2.0 client + native Suwayomi connector.
  * Bulk importers: Goodreads CSV, StoryGraph CSV, MAL XML, Mihon/Tachiyomi backup.
  * Two-way tracker sync: AniList, Hardcover, MyAnimeList + Open Library metadata enrichment.
  * Submission to IzzyOnDroid and official F-Droid repository.

### Milestone 5 — v1.0+: Desktop, iOS & Audiobooks
* **Deliverables:**
  * Desktop (Rust + GPUI) and iOS (Swift) apps, synced through Capsa Server.
  * Audiobook player (`Media3` + Readium Audiobook + Audiobookshelf connector).
  * Optional social/community layer (shareable ranked lists & reviews).
