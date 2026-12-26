# Capsa Server — Specification

> **Status:** design, nothing built yet.
> **Scope:** the server, its API, the sync rules, and what Capsa for Android must change to use them. The web dashboard and desktop app are only outlined.

## 1. Purpose

Existing servers (Komga, Kavita, Stump, BookOrbit) are built around files. Capsa Server is built around **titles**: a title exists whether it is an EPUB on the server, a manga followed on a website, or a book you only plan to read. Progress, highlights, ratings, lists and stats belong to the title. The file is optional.

It does two jobs:

1. **Keeps the files.** Heavy comics live on the server, and Capsa streams or downloads them when needed.
2. **Keeps every device in step.** Everything Capsa knows about your reading follows you.

### Principles

1. **Capsa never needs it.** Without a server, or with the server off, Capsa works as it does today. Every change is saved on the device first.
2. **Plain files in plain folders.** Remove the server and the library is still a browsable folder of books.
3. **Your files are never altered.** The server does not write inside a book, and it moves or deletes a file only when asked to.
4. **No silent loss.** A value replaced by sync can be brought back.
5. **One program, one database file.** A Rust binary with SQLite. No Postgres, Redis or message queue.
6. **Clean core.** No scrapers, indexers, torrent clients or preset sources, as in Capsa itself.

### Not planned

DRM removal, AI features, book requests and automatic downloading, public sign-up, and direct exposure to the internet. The server is meant for a home network or a private one such as Tailscale.

---

## 2. Overview

```text
 Capsa (Android)          Web dashboard         Desktop app        KOReader, other apps
 own database + files     (step 3)              (step 4)           (OPDS, KOReader sync)
        │                      │                     │                     │
        └──────────── Capsa API (/api/v1) ───────────┘                     │
                               │                                           │
                     ┌─────────┴───────────────────────────────────────────┘
                     │  capsa-server
                     │    ├── library: scan, covers, pages, uploads
                     │    ├── sync: merge, history
                     │    └── accounts and devices
                     │
          /library   plain files, yours
          /data      capsa.db, uploaded covers, daily database copies
          /cache     thumbnails, unpacked comics; can be deleted at any time
```

**Back up `/library` and `/data`.** `/data/capsa.db` must be on a local disk: SQLite is not safe on a network share. Copy the daily database copies, not the live file.

### Technology

| Part | Choice | Reason |
|---|---|---|
| HTTP | `axum` on `tokio` | Widely used and small |
| Database | SQLite through `rusqlite`, WAL mode | One file, no service to run |
| ZIP, XML | `zip`, `quick-xml` | Maintained, no system dependency |
| CBR, CB7 | libarchive | Capsa already uses it on Android, and it avoids the non-free `unrar` licence |
| Distribution | Docker image and a plain binary, amd64 and arm64 | |

The code lives in its own repository, `capsa-server`, as a Cargo workspace:

- `model`: titles, chapters, positions and the API types.
- `sync`: the merge rules, with no I/O, so they can be tested exhaustively.
- `server`: HTTP, storage and scanning.

The desktop app later reuses `model`.

---

## 3. Data

### 3.1 Shared and personal

| Shared by everyone on the server | Personal to each account |
|---|---|
| Files and their hashes | Library entries (`Work`), status, rating, notes |
| Catalog titles, found by scanning | Reading positions and sessions |
| Covers and page lists | Highlights, notes, bookmarks, glossary |
| | Collections, ranked lists, tier lists |

Every personal row carries an account id from the first version, even while there is only one account. Adding that later would mean migrating everyone's data.

### 3.2 Files and titles

- A **file** is identified by the SHA-256 of its bytes. Moving or renaming it changes nothing.
- A **catalog title** is one book or one series, with one or more files.
- **A folder of comics is a series.** `/library/Manga/Berserk/` is one title, and each CBZ in it is a volume or chapter. Comics lying directly in `/library/Manga/` are titles of their own.
- An EPUB or PDF is a title of its own.
- The media type comes from the top folder: `Books`, `Manga` or `Webtoons`. These names can be configured.
- Metadata comes from `ComicInfo.xml`, the EPUB package, then the file name, using the same rules as Capsa's importer.
- A file that disappears from disk is marked **missing**. Its title and all reading data stay.
- A file whose bytes change at the same path stays the same file, with a new hash. The old hash is remembered.

A catalog title becomes part of someone's library when they add it. The server then creates the `Work`, its source, and one chapter per comic file, and these reach every device through sync. An account can choose to have every new title added automatically.

### 3.3 How it maps to Capsa's database

Capsa's tables stay as they are, with these additions:

| Change | Why |
|---|---|
| `SourceType.CAPSA_SERVER`, with the file id in `uriOrRemoteId` | A source that streams or downloads |
| `WorkSource.contentHash`: SHA-256 of the file as received, before any CBR/CB7 conversion | Recognise the same file on two devices |
| `Work.coverHash` | Point to a cover stored on the server |
| A real, random `deviceId` for each installation | It is the constant `android-local` today |

### 3.4 What never leaves the device

Local paths (`localCachePath`, `coverLocalPath`), `content://` addresses, server logins, fonts, dictionaries, reader and theme settings, and the security status. Each device checks files for itself.

A book imported on the phone still syncs as a title, with its file's name, format and hash. Other devices show it as "not on this device" and offer to import it. Uploading it to the server makes it available everywhere.

---

## 4. Reading positions

A position has to mean the same thing on a phone, a tablet and a computer. Today's EPUB position does not: it relies on `currentPage`, which depends on the font size and screen. All devices therefore use this format, stored in `progressLocator`:

| Kind | Position |
|---|---|
| EPUB | `{"v":2,"href":"OEBPS/ch05.xhtml","spineIndex":7,"inChapter":0.42137,"overall":0.18734}` |
| Manga, comics | `{"v":2,"page":14,"pages":190}` |
| Webtoon | `{"v":2,"image":14,"inImage":0.35,"images":60}` |
| PDF | `{"v":2,"page":14,"pages":320}` |

- `inChapter` is the share of the chapter's text before the first visible character, so it survives a change of font.
- Pages and images count from 1.
- `currentPage` and `pageCount` of an EPUB become local values, worked out from the position when the book opens. They are not synced.
- Positions in the old formats are still read, and are rewritten the next time the title is opened.

**Highlights** are found today by searching the chapter for the quoted text, so a phrase that occurs twice is ambiguous. New highlights also store a little text from either side: `{"v":2,"href":…,"spineIndex":7,"before":"…","after":"…"}`. Older ones keep working as they do now.

**When another device is further on:** opening a title uses the most recently read position, not the furthest one. If a newer position arrives while the title is already open, Capsa offers to jump there and never moves the page by itself.

---

## 5. Sync

### 5.1 Groups, not rows

Capsa stamps a whole row with one `updatedAt`. If sync compared whole rows, rating a book on the phone and reading it on the tablet would lose one of the two. Rows are therefore split into **groups** that are merged separately. Fields in one group always travel together.

| Record | Groups |
|---|---|
| Work | `details` (titles, authors, description, tags, cover, external ids, media type) · `status` (status, started, finished) · `progress` (percent, chapter label, last read) · `rating` · `notes` · `wishlistOrder` · `libraryOrder` |
| Source | `source` |
| Chapter | `info` (number, volume, title) · `position` (position, read flag, last read) |
| Annotation | `place` (type, position, quote) · `content` (note, colour) |
| Collection | `info` (name, description, kind) · `placement` (parent, order) |
| Collection entry | `entry` (rank, tier) |
| Reading session | `session`, never changed once written |

Every record also has a `deleted` group.

**Followed web series are an exception.** The site address, chapter number and page only make sense together: merging them separately could put chapter 12's address with chapter 11's page. For a `WEB` source they form a single group, `webPlace`, on the chapter.

### 5.2 Finding what changed

Capsa keeps a **shadow**: a copy of each group as it was at the last sync, with the server's revision number. To sync, it compares the current rows with the shadow.

- A group that differs has changed here.
- A shadow entry whose row is gone means the row was deleted here. Collection entries and reading sessions are erased outright today, so this catches them without changing how they are stored.

No screen or repository has to remember to report a change. The shadow lives in the same database as the rows, so the two cannot be restored or wiped separately.

### 5.3 The exchange

One request does everything, in one transaction on the server:

```http
POST /api/v1/sync
```

```json
{
  "epoch": "0198f0c2-…",
  "cursor": 4812,
  "clientNow": 1798320326000,
  "changes": [
    { "kind": "work", "id": "0198…", "group": "rating", "baseRev": 4790,
      "changedAt": 1798320100000, "value": { "personalRating": 8.5 } }
  ]
}
```

```json
{
  "epoch": "0198f0c2-…",
  "cursor": 4815,
  "accepted": [ { "kind": "work", "id": "0198…", "group": "rating", "rev": 4813 } ],
  "changes":  [ { "kind": "chapter", "id": "0198…", "group": "position", "rev": 4815, "value": {} } ],
  "merged":   [ { "kind": "work", "from": "0198…", "to": "0197…" } ],
  "more": false
}
```

- `rev` is a counter that goes up with every accepted change in an account. `cursor` is the last one the device has seen.
- At most 1,000 changes travel each way. `more` tells the device to ask again.
- Sending the same request twice has no further effect.
- Unknown kinds, groups and fields are ignored by devices and kept by the server, so devices can be updated one at a time.

### 5.4 Merge rules

For each incoming group, in this order:

1. **Same value as the server's:** nothing to do.
2. **The server's value has not changed since `baseRev`, or was last written by the same device:** accept it. No clock is involved.
3. **Both changed:** the newer `changedAt` wins. The other value goes to the history.

`changedAt` is `lastReadAt` for positions and progress, and the row's `updatedAt` otherwise. The server corrects it by the difference between `clientNow` and its own clock, so a device with the wrong time cannot win every conflict.

**Deletion wins.** A deleted title stays deleted even if another device edits it later, and its data is kept so it can be restored. Only an explicit restore brings it back.

**Applying the answer.** Capsa applies all changes in one transaction. A group that changed on the device while the request was under way is left alone and goes out with the next sync.

**Known limit:** two devices reordering the same list at the same time end up with a mix of both orders. It is the same mix on every device, with ties settled by id.

### 5.5 Backup restore is not sync

`rowsToRestore` in Capsa brings deleted rows back on purpose, because that is what restoring a backup means. Sync must not use it. A restore on a paired device simply counts as new changes and goes out at the next sync.

### 5.6 The same title on two devices

Two devices that import the same book give it different ids. The server merges two titles **by itself** only when it is certain:

- their files have the same hash; or
- neither has a file, and all their external ids match (two followed or planned series).

Two chapters of the same source are the same if they share a spine index (EPUB) or a volume and number (comics).

The older id is kept, groups are combined with the rules above, and `merged` tells every device to rename its rows. Titles that merely look alike are suggested to the user and never merged automatically.

### 5.7 When it runs

When Capsa opens, on leaving a reader, a few seconds after other changes, on pull-to-refresh, and occasionally in the background. Failures are retried quietly. The profile page shows the time of the last successful sync and any error. Instant updates between open devices can be added later without changing the format.

---

## 6. Protection against losing data

| Risk | Protection |
|---|---|
| A bug or mistake overwrites good data | Replaced values stay in the history for 90 days. Deleted titles are kept until removed for good. |
| A faulty device deletes the library | A sync that deletes more than 20 titles is refused until the user confirms it on that device. |
| The database is damaged | A copy is made every day with `VACUUM INTO`: 7 daily and 4 weekly ones are kept. |
| The server is restored from an old copy | Restoring creates a new `epoch`. A device that sees an unknown epoch resets its shadow and sends everything again. Nothing is treated as deleted during that exchange. |
| The server is lost for good | Every device still has its own library. Pairing with a new server fills it again, except for files that were only on the server. |
| An update breaks the database | The database is copied before each migration. |
| A file is deleted by mistake | Deleting through the server moves it to `/library/.trash` for 30 days. |

From step 2, the history can undo a single change, or everything one device did since a given time.

---

## 7. Files and streaming

### 7.1 Scanning

A scan runs at start, on request and on a schedule. It hashes only files whose size or modification time changed. A half-copied file is left alone until its size stops changing.

### 7.2 Comics

- Pages are sent from the archive exactly as stored, so nothing is re-encoded by default. A smaller version can be requested for a slow connection.
- CBR and CB7 are slow to read page by page. The server unpacks them once into `/cache` and leaves the original untouched.
- Page lists give each page's width and height, so the webtoon reader can lay out the strip before the images arrive.
- Capsa loads the next few pages ahead, then the start of the next chapter near the end of the current one.

### 7.3 EPUB and PDF

Capsa downloads the whole file on first opening, then reads it like any local book. These files are small, and the readers already work this way.

### 7.4 On the device

- Streamed pages go to a cache with a size limit, oldest removed first.
- **Keep on this device** downloads a chapter, a volume or a whole title, and protects it from that limit.
- Without a connection, whatever is on the device opens normally and progress syncs later.

### 7.5 Covers

Covers of EPUBs and comics are extracted by the server. For a PDF, or for a cover that exists only on a device, Capsa uploads the image.

---

## 8. API

All addresses start with `/api/v1`. Errors have a stable `code` and a readable `message`.

| Method and path | Purpose | Step |
|---|---|---|
| `GET /server` | Name, version, epoch, supported features. No login needed. | 1 |
| `POST /pair` | Exchange a pairing code for a device token | 1 |
| `GET /devices`, `DELETE /devices/{id}` | List and disconnect devices | 1 |
| `POST /sync` | See section 5 | 1 |
| `GET /titles`, `GET /titles/{id}` | Browse and search the catalog | 1 |
| `POST /titles/{id}/add` | Add a title to my library | 1 |
| `GET /files/{id}` | Download, with range support | 1 |
| `GET /files/{id}/pages` | Page list with dimensions | 1 |
| `GET /files/{id}/pages/{n}?width=` | One page | 1 |
| `GET /titles/{id}/cover?width=`, `GET /covers/{hash}` | Covers | 1 |
| `HEAD /files/by-hash/{sha256}` | Is this file already there? | 2 |
| `POST /files` | Upload a file, optionally for an existing title | 2 |
| `PUT /covers/{sha256}` | Upload a cover | 2 |
| `GET /history`, `POST /history/undo` | See and undo changes | 2 |
| `POST /titles/merge` | Merge two titles the user says are the same | 2 |
| `POST /scan` | Scan now | 1 |

Page and cover addresses change when their content does, so devices can cache them forever.

**For other apps:** an OPDS 1.2 catalog, and KOReader's progress sync, which identifies a book by a partial MD5 of the file and exchanges a percentage. Both come in step 3.

---

## 9. Security

- **Pairing:** the server prints a one-time code, valid for 10 minutes. In step 1 this is a command, `capsa-server pair`; later the dashboard shows a QR code.
- **Tokens:** each device has its own random 256-bit token. The server stores only its hash, and Capsa keeps it encrypted with the Android Keystore, as it does for OPDS logins.
- **Dashboard:** password login first, then OpenID Connect.
- **OPDS and KOReader** use separate passwords, because KOReader sends an MD5 of its password.
- **Connection:** HTTPS, or `http://` on the user's own network only. These are the rules Capsa already applies to OPDS servers.
- **Uploads** go through the same checks as Capsa's Pre-Import Security Gate: real file type, path traversal, archive size and count limits.
- **Capsa does not trust the server.** Downloaded files pass through `PreImportSecurityGate` as usual. Each streamed page must be a real image, by magic bytes, and within the pixel limit before it is decoded.
- Paths from requests are never used on disk: files are looked up by id. Pairing and login attempts are limited.

---

## 10. Speed targets

These are goals to measure, not results. The reference is a small home server with hard drives.

| What | Target |
|---|---|
| Memory when idle | under 50 MB |
| First comic page, on the home network | under 100 ms after the disk has woken up |
| Sync with nothing new | under 50 ms on the server |
| Rescan of 10,000 unchanged files | under 10 s |
| Start-up | under 1 s |

---

## 11. Build order

Each step is finished when it has been **used for real reading for a week**, not when its tests pass.

### Step 0 — Prepare Capsa

Useful even without a server.

- [ ] Positions that do not depend on the screen (section 4), including reading the old ones
- [ ] Series made of several files: the comic readers open only a title's first file today, and linking a second file to a title adds no chapter
- [ ] Real device id, and `contentHash` on sources, filled in for books already imported
- [ ] Text around new highlights

### Step 1 — Manga on the server

- [ ] Scan, covers, page streaming, downloads, pairing
- [ ] Capsa: connect, browse, add, stream, keep on this device
- [ ] Sync limited to titles on the server, using the final `/sync` request: what the server creates comes down, `position` and `progress` go both ways

**Done when** a series that exists only on the server can be read on the phone, away from home and back, and resumes on the right page.

### Step 2 — Everything in sync

- [ ] All records and groups, the shadow, merging of duplicates, first pairing of an existing library
- [ ] Screens that save a whole `Work` or `Chapter` they loaded earlier must update only the fields they change. Otherwise they put old values back over synced ones.
- [ ] History, undo, deletion guard, daily copies, epoch
- [ ] Uploads from Capsa
- [ ] Replace the "Serverless sync" rows on the profile page (WebDAV, S3, Syncthing), which are not built

**Done when** two devices have been used on the same library for a week without a difference, and a restore from a daily copy has been carried out.

### Step 3 — Web dashboard

- [ ] Upload, organise, fix metadata and covers, resolve suggested duplicates
- [ ] Stats, history and undo, devices, accounts, scan status
- [ ] OPDS catalog and KOReader sync

Reading in the browser is a separate decision, to be made after this step.

### Step 4 — Desktop app

Rust and GPUI, as planned in [SPEC.md](../SPEC.md), with its own local database and the same sync. Its own specification comes first.

### Later

Audiobooks, instant updates between open devices, an iOS app.

---

## 12. Testing

- **Merge rules:** property tests in the `sync` crate. Several simulated devices make random changes, go offline, repeat requests and sync in random order. Afterwards all must hold the same data, and nothing may be deleted that no device deleted.
- **Shared examples:** sync requests and positions are stored as JSON files that both the Rust and Kotlin tests read, so the two sides cannot drift apart.
- **Interruptions:** the connection is cut before and after the server saves, and the server is stopped in the middle of a sync, a scan and an upload.
- **Restore:** an automated test restores an old copy and checks that a device puts back what is missing.
- **Hostile files:** the malicious archives used to test Capsa's Security Gate are also run against uploads.

---

## 13. Decisions to confirm

The spec assumes the first column. The first two are expensive to change later.

| Assumed | Alternative |
|---|---|
| A folder of comics is one series with many files | Each file is its own title, as Capsa's folder import does now |
| Deleting beats editing | A later edit brings the title back |
| Several accounts are possible from the start, with one in use | A single account for good |
| Licence: AGPL-3.0-or-later for the server, so hosted versions stay open. Capsa stays GPL-3.0-or-later. | GPL-3.0-or-later for both |
| Name: Capsa Server, in its own repository | A folder in the Capsa repository |
