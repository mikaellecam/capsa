# Capsa Server — Specification

> **Status:** the scan, the catalog, accounts, covers, pages and downloads are built, with web pages and a command line to set the server up. Capsa can connect, browse and read. Comics on the server can be added to the library, and their progress is synced. Books and everything else in the library are not synced yet.
> **Scope:** the server, its API, the sync rules, and what Capsa for Android must change to use them. The rest of the web dashboard and the desktop app are only outlined.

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

### 3.2 Files, titles and parts

- A **file** is identified by the SHA-256 of its bytes. Moving or renaming it changes nothing.
- A **title** is one book or one series.
- A **part** is a volume or a chapter: a range of pages in a file. Capsa's `Chapter` plays this role.

Files and titles are independent. A title can be spread over many files, and a single file can hold many volumes:

| On disk | In the library |
|---|---|
| `Manga/Berserk/v01.cbz`, `v02.cbz`, … | One title, one part per file |
| `Manga/Berserk/Volume 01/ch001.cbz`, … | One title, chapters grouped by volume |
| `Manga/Berserk Complete.cbz` with 40 volumes inside | One title, 40 parts in one file |
| `Manga/Berserk v01.cbz` next to `Manga/Vagabond v01.cbz` | Two titles |
| `Books/Dune.epub` | One title, with its own table of contents |

**Which title a file belongs to**, first match:

1. The user's choice.
2. The series in `ComicInfo.xml`.
3. A file name that gives both a series and a number, such as `Berserk v01`. This keeps two series in one folder apart.
4. Its folder, when the file name is only a number, such as `v01` or `012 - Dawn`. Folders that are volumes, such as `Volume 01`, give the volume, and the folder above gives the series.

A name ending in a bare number, such as `Berserk 12`, only counts as a series if several files next to it look the same. Otherwise `Fahrenheit 451` would become a series.

**Which parts a file contains**, first match:

1. The user's own cut.
2. Page bookmarks in `ComicInfo.xml`, or the outline of a PDF.
3. Folders inside the archive, such as `Vol 01/` and `Vol 02/`.
4. Volume and chapter numbers in the names of the images.
5. Otherwise, the file is a single part.

A cut is applied automatically only if it covers every page and its numbers go up. If in doubt, the file stays in one piece. In the reader, **Volumes in this file** lets the user mark where each one starts or join it with the previous one, and files can be moved to another title, or titles joined. Choices made by hand are never replaced by a scan. The file itself is never cut.

Capsa applies the same rules to files imported on the device, so a large file behaves the same with or without a server. What happens to progress when the parts change is described in [sync-engine.md](sync-engine.md), section 6.

Also:

- The media type comes from the top folder: `Books`, `Manga` or `Webtoons`. These names can be configured.
- A file that disappears from disk is marked **missing**. Its title and all reading data stay.
- A file whose bytes change at the same path stays the same file, with a new hash. The old hash is remembered.

A title in the catalog becomes part of someone's library when they add it. The server then creates the `Work`, its source and its parts, and these reach every device through sync. An account can choose to have every new title added automatically.

### 3.3 How it maps to Capsa's database

Capsa's tables stay as they are, with these additions:

| Change | Why |
|---|---|
| `SourceType.CAPSA_SERVER`, with the file id in `uriOrRemoteId` | A source that streams or downloads |
| `WorkSource.contentHash` (done): SHA-256 of the file as received, before any CBR/CB7 conversion | Recognise the same file on two devices |
| `Work.coverHash` | Point to a cover stored on the server |
| `Chapter.firstPage` (done) | Several volumes in one file. `currentPage` counts from there, so the page in the file is `firstPage` + `currentPage`. |
| `Chapter.deletedAt` (done) | Joining two parts removes one |
| `Work.readingRound` | Tell a new reading from an older percent |
| A real `deviceId`, given when pairing | It is the constant `android-local` today |

### 3.4 What never leaves the device

Local paths (`localCachePath`, `coverLocalPath`), `content://` addresses, server logins, fonts, dictionaries, reader and theme settings, and the security status. Each device checks files for itself.

A book imported on the phone still syncs as a title, with its file's name, format and hash. Other devices show it as "not on this device" and offer to import it. Uploading it to the server makes it available everywhere.

---

## 4. Reading positions

A position has to mean the same thing on a phone, a tablet and a computer. Today's EPUB position does not: it relies on `currentPage`, which depends on the font size and screen. All devices therefore use this format, stored in `progressLocator`:

| Kind | Position |
|---|---|
| EPUB | `{"v":2,"href":"OEBPS/ch05.xhtml","spineIndex":7,"inChapter":0.42137,"overall":0.18734}` |
| Manga, comics | `{"v":2,"page":14,"pages":190}`, counted in the whole file |
| Webtoon | `{"v":2,"image":14,"inImage":0.35,"images":60}` |
| PDF | `{"v":2,"page":14,"pages":320}` |

- `inChapter` is the share of the chapter's text before the first visible character, so it survives a change of font. Spaces are not counted, and each `img` or `svg` counts as one character, so every device gets the same number.
- An EPUB position changes only when the reader turns a page. A new font size or screen changes the page, not the position. Otherwise it would slip back a little each time.
- `spineIndex` counts from 0, over the readable files of the spine.
- Pages and images count from 1, over the whole file even when it holds several volumes.
- `page` is the last page on screen when two are shown. `inImage` is the share of the image above the top of the screen.
- `currentPage` and `pageCount` of an EPUB become local values, worked out from the position when the book opens. They are not synced.
- Positions in the old formats are still read, and are rewritten the next time the title is opened.

**Highlights** are found today by searching the chapter for the quoted text, so a phrase that occurs twice is ambiguous. New highlights also store a little text from either side: `{"v":2,"href":…,"spineIndex":7,"before":"…","after":"…"}`. Older ones keep working as they do now.

**When another device is further on:** opening a title uses the most recently read position, not the furthest one. If a newer position arrives while the title is already open, Capsa offers to jump there and never moves the page by itself.

---

## 5. Sync

The sync engine has its own document: **[sync-engine.md](sync-engine.md)**. It covers what is synced, the merge rules, every action, and every known situation between the server and any number of devices. In short, devices send only what changed, in small independent pieces, and the server alone settles conflicts.

### The request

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
  "results": [ { "kind": "work", "id": "0198…", "group": "rating", "rev": 4813,
                 "changedAt": 1798320100000, "value": { "personalRating": 8.5 } } ],
  "changes": [ { "kind": "chapter", "id": "0198…", "group": "position", "rev": 4815,
                 "changedAt": 1798320200000, "value": {} } ],
  "merged":  [ { "kind": "work", "from": "0198…", "to": "0197…", "rev": 4814 } ],
  "more": false
}
```

- `rev` goes up with every accepted change in an account. `cursor` is the last one the device has received.
- `results` answers every change that was sent, with the value that now counts, whether or not it was accepted.
- At most 1,000 changes travel each way. `more` tells the device to ask again.
- `changes` and `merged` are applied in the order of `rev`.
- `startOver: true` means that the cursor is not from this server, or is from after the copy that was restored. Nothing was applied. With the same `epoch`, the device sends everything again; with another one, it forgets what was agreed on.
- Not built yet: `merged`, the history, and `resend`. When the scan joins two titles, the server hands the progress over to the one that stays.
- After a server restore, `resend: true` marks values that were already in sync, and the device also sends the merges it knows about.
- Unknown kinds and groups are ignored by devices. The server gives no result for them, so a device keeps them as unsent.

### When it runs

When Capsa opens, on leaving a reader, a few seconds after other changes, on pull-to-refresh, and occasionally in the background. Failures are retried quietly. The profile page shows the time of the last successful sync and any error. Instant updates between open devices can be added later without changing the format.

---

## 6. Protection against losing data

| Risk | Protection |
|---|---|
| A bug or mistake overwrites good data | Replaced values stay in the history for 90 days. Deleted titles are kept until removed for good. |
| A faulty device deletes the library | A sync that deletes more than 20 titles is refused until the user confirms it on that device. |
| The database is damaged | A copy is made every day with `VACUUM INTO`: 7 daily and 4 weekly ones are kept. |
| The server is restored from an old copy | Restoring creates a new `epoch`. Each device then sends everything again, and nothing missing is treated as deleted. |
| The server is lost for good | Every device still has its own library. Pairing with a new server fills it again, except for files that were only on the server. |
| An update breaks the database | The database is copied before each migration. |
| A deletion on one device erases the only copy of a file | Another device removes its copy only if the server has the same file. Otherwise it keeps it in a local trash for 30 days. |
| A disk is not mounted | A scan that would lose more than a tenth of the files stops and marks nothing. |
| A file is deleted by mistake | Deleting through the server moves it to `/library/.trash` for 30 days. |

From step 2, the history can undo a single change, or everything one device did since a given time.

---

## 7. Files and streaming

### 7.1 Scanning

A scan runs at start, on request and on a schedule. It hashes only files whose size or modification time changed. A half-copied file is left alone until it has not been written to for 10 seconds, and did not change while it was read.

When too many files are gone at once (section 6), `capsa-server scan --accept-missing` confirms that they were removed on purpose. Two files with the same content count as one: the second is ignored, and takes over if the first goes. Links are not followed. Files outside the `Books`, `Manga` and `Webtoons` folders are reported and skipped.

### 7.2 Comics

- Pages are sent from the archive exactly as stored, so nothing is re-encoded by default. A smaller version can be requested for a slow connection.
- CBR and CB7 are slow to read page by page. The server unpacks them once into `/cache` and leaves the original untouched. Above 10 GB, those not read for longest are removed.
- Page lists give each page's width and height, so the webtoon reader can lay out the strip before the images arrive.
- Capsa loads the next few pages ahead, then the start of the next chapter near the end of the current one.

### 7.3 EPUB and PDF

Capsa downloads the whole file on first opening, then reads it like any local book. These files are small, and the readers already work this way.

### 7.4 On the device

- Streamed pages go to a cache of 500 MB, those not read for longest removed first.
- **Keep on this device** downloads the file of a volume or chapter, or every file of a title, and protects it from that limit. The Security Gate checks it like any other file. When the server gets another version of the file, the copy is dropped and the title is streamed again.
- Without a connection, whatever is on the device opens normally and progress syncs later.

### 7.5 Covers

Covers of EPUBs and comics are extracted by the server. For a PDF, or for a cover that exists only on a device, Capsa uploads the image.

---

## 8. API

All addresses start with `/api/v1`. Errors have a stable `code` and a readable `message`.

| Method and path | Purpose | Step |
|---|---|---|
| `GET /server` | Name, version, epoch, supported features. No login needed. | 1 |
| `POST /login` | Exchange a username and password for a device token. A temporary password needs `newPassword` too | 1 |
| `POST /pair` | Exchange the code of a QR code for a device token | 1 |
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
| `POST /titles/merge`, `POST /titles/{id}/split` | Join titles, or move files to another one | 2 |
| `PUT /files/{id}/parts` | Set by hand where each volume starts | 1 |
| `POST /scan` | Scan now | 1 |

Page and cover addresses change when their content does, so devices can cache them forever.

**For other apps:** an OPDS 1.2 catalog, and KOReader's progress sync, which identifies a book by a partial MD5 of the file and exchanges a percentage. Both come in step 3.

---

## 9. Security

- **Accounts:** a username and a password, hashed with Argon2id. The first visitor of a new server creates the admin, on the web page or with `capsa-server account add <name> --admin`.
- **Admins** add people, reset passwords and look after the library. They are readers too, and cannot see what others read. The server always keeps at least one.
- **A password from an admin** is temporary: it only lets its owner choose their own. Giving one out disconnects all devices of that account.
- **Connecting Capsa:** address, username and password, or a QR code from the web page. The QR code holds a one-time code, valid for 10 minutes, and leads to `capsa://connect`. Capsa asks before it connects.
- **Command line:** does everything the web pages do, for scripts and AI agents: `--json`, no questions, fixed error codes, passwords from standard input.
- **Tokens:** each device has its own random 256-bit token. The server stores only its hash, and Capsa keeps it encrypted with the Android Keystore, as it does for OPDS logins.
- **Browsers** get a token like any device, in a cookie that scripts cannot read, and it only works on the web pages. Forms sent by other websites are refused. OpenID Connect comes later.
- **OPDS and KOReader** use separate passwords, because KOReader sends an MD5 of its password.
- **Connection:** HTTPS, or `http://` on the user's own network only. These are the rules Capsa already applies to OPDS servers. An address typed without `http://` or `https://` means a server at home, on port 7272.
- **Uploads** go through the same checks as Capsa's Pre-Import Security Gate: real file type, path traversal, archive size and count limits.
- **Capsa does not trust the server.** Downloaded files pass through `PreImportSecurityGate` as usual. Each streamed page must be a real image, by magic bytes, and within the pixel limit before it is decoded.
- Paths from requests are never used on disk: files are looked up by id. Pairing and login attempts are limited for each address, so nobody can keep others from signing in. Behind a proxy all clients share one address.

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

- [x] EPUB positions that do not depend on the screen (section 4), including reading the old ones
- [x] The same format for comics, webtoons and PDF
- [x] Series made of several files: import, linking by hand, and reading from one file to the next
- [x] Several volumes in one file: detection, and splitting by hand
- [ ] Join titles imported separately, move a file to another title, and read the outline of a PDF
- [x] `contentHash` on sources, filled in for books already imported. A comic converted from CBR or CB7 before this has none until its file is imported again.
- [ ] Text around new highlights

### Step 1 — Manga on the server

- [x] Scan, covers, page streaming, downloads, pairing
- [x] `POST /titles/{id}/add`
- [x] A Docker image
- [ ] `PUT /files/{id}/parts`, and a test with a real CBR
- [x] Capsa: connect and browse
- [x] Capsa: stream comics, download EPUB and PDF
- [x] Capsa: add a comic to the library
- [x] Capsa: keep comics on this device
- [x] Sync limited to comics on the server: what the server creates comes down; position, read, percent, status, rating, details and deletion go both ways
- [ ] The same for books on the server

**Done when** a series that exists only on the server can be read on the phone, away from home and back, and resumes on the right page.

### Step 2 — Everything in sync

- [ ] All records and groups, the shadow, merging of duplicates, first pairing of an existing library
- [ ] First, the changes to Capsa listed in [sync-engine.md](sync-engine.md), section 8
- [ ] History, undo, deletion guard, daily copies, epoch
- [ ] Uploads from Capsa
- [ ] Replace the "Serverless sync" rows on the profile page (WebDAV, S3, Syncthing), which are not built

**Done when** two devices have been used on the same library for a week without a difference, and a restore from a daily copy has been carried out.

### Step 3 — Web dashboard

- [ ] Upload, organise, fix metadata and covers, resolve suggested duplicates
- [x] Accounts, devices, scan status
- [ ] Stats, history and undo
- [ ] OPDS catalog and KOReader sync

Reading in the browser is a separate decision, to be made after this step.

### Step 4 — Desktop app

Rust and GPUI, as planned in [SPEC.md](../SPEC.md), with its own local database and the same sync. Its own specification comes first.

### Later

Audiobooks, instant updates between open devices, an iOS app.

---

## 12. Testing

- **Merge rules:** property tests in the `sync` crate, starting from [sync-simulation.py](sync-simulation.py), which already tests the rules themselves. They must also cover what it leaves out: status, web series, sessions, and changing parts.
- **Shared examples:** sync requests and positions are stored as JSON files that both the Rust and Kotlin tests read, so the two sides cannot drift apart.
- **Interruptions:** the connection is cut before and after the server saves, and the server is stopped in the middle of a sync, a scan and an upload.
- **Restore:** an automated test restores an old copy and checks that a device puts back what is missing.
- **Hostile files:** the malicious archives used to test Capsa's Security Gate are also run against uploads.

---

## 13. Decisions

**Confirmed**

- Files and titles are independent: a folder can be one series, and one file can hold many volumes.
- A deleted title stays deleted, even if another device edits or reads it afterwards. It can be restored.
- Several accounts are possible from the start.
- Capsa works fully without an account, and asks for no name, email or other personal detail until the user chooses to create one. Someone who has used Capsa alone for years and someone who starts with an account end up with the same thing: creating an account sends the existing library to it, and nothing on the device is lost or reset.
- Joining an account that already has data combines both libraries, after showing the counts. Signing out or deleting the account leaves the library on the device.
- A self-hosted account needs only a username and a password. A hosted one also needs an email address, to recover the account.
- Self-hosting and a free hosted version come first. Paid plans are decided later.
- Licence: AGPL-3.0-or-later for the server. Capsa stays GPL-3.0-or-later.
- The server has its own repository.
- Name: Capsa Server. It can get a name of its own if it becomes useful well beyond Capsa.

---

## 14. Free hosted version: questions for later

Noted on 2026-12-29. Nothing here is decided, and none of it blocks the self-hosted server. The rest of this document covers self-hosting only: section 1 rules out public sign-up and exposure to the internet, and a hosted version needs both.

| Question | Suggestion |
|---|---|
| Does it store files? | Without them, another device must get the file from its original source or import it by hand. Launch with sync only, then add a small private allowance per account, such as 1 GB. |
| How do self-hosted, free and paid differ? | Same program, with one setting: the storage allowance per account. Unlimited by default when self-hosted. |
| What happens when the allowance is full? | Progress keeps syncing. Only new uploads stop. |
| What about abandoned accounts? | Warn by email, then delete the files after a long inactivity |
| Can the host see users' files? | Technically yes, because the server makes covers and streams pages. Say so clearly. |
| Can users share files with each other? | No: it sharply raises the legal risk |
| Who is legally responsible? | Probably a company rather than a person. Ask a lawyer. |
| What does the law require? | To check with a lawyer before launch: reports and takedowns, repeat infringers, private copying, and GDPR, including export and deletion |
| Can users move between hosted and self-hosted? | Yes, in both directions, with everything they have |
| Can closed features be added later? | Only if outside contributors have signed an agreement. Decide before accepting outside code. |
