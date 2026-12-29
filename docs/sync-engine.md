# Capsa Sync Engine

> **Status:** built for comics on a Capsa Server (title, status, percent, last read, rating, position, read, deletion). The rest is design. The merge rules were tested by simulation (section 9).
> **Goes with:** [server-spec.md](server-spec.md), which describes the server itself.

This document lists every action that can change a library, what sync does with it, and every awkward situation we know of between one server and any number of devices.

## 1. The idea in short

- **Every device has the whole library** and saves changes locally first. The server is the meeting point, and the only place where conflicts are settled. Devices never talk to each other.
- **Only real changes travel.** Each device compares its library with a copy of what it last agreed with the server (the **shadow**) and sends the differences.
- **Small independent pieces are merged, not whole titles.** Rating a book on the phone and reading it on the tablet never conflict.
- **When two devices change the same piece, a fixed rule decides,** depending on what it is. What was replaced stays in the history.
- **A lost connection is normal.** Any request can be repeated without harm.

---

## 2. What is synced

Each record is split into **groups**. A group always travels whole.

| Record | Group | Contents | When two devices changed it |
|---|---|---|---|
| Title | `details` | titles, authors, description, tags, cover, external ids, type | newest wins |
| | `status` | status, started, finished | newest wins, but see 4.4 |
| | `cover` | address on the server | only the server changes it; a cover chosen on a device stays there |
| | `percent` | reading round, furthest percent | furthest wins, see 4.3 |
| | `lastRead` | last read time, current chapter label | newest wins |
| | `rating` | rating | newest wins |
| | `notes` | personal notes | both kept, see 4.2 |
| | `wishlistOrder`, `libraryOrder` | place in the list | newest wins |
| Source | `source` | type, name, format, file hash, server file id | newest wins |
| Part (chapter, volume) | `info` | file, first page, volume, number, title | newest wins |
| | `position` | position, last read time | most recently read wins, see 4.5 |
| | `read` | read or not | newest wins |
| Followed web series | `webPlace` | address, chapter number and label, page, percent | most recently read wins, as a whole |
| Highlight, note, bookmark | `place` | type, position, quote | newest wins |
| | `colour` | colour | newest wins |
| | `text` | the note | both kept, see 4.2 |
| Collection, list | `info` | name, description, kind | newest wins |
| | `parent` | the collection it is in | newest wins, checked for loops, see 4.6 |
| | `order` | place | newest wins |
| Collection entry | `entry` | present or not, rank, tier | newest wins |
| Reading session | `session` | start, end, duration, device | never changes |
| All except entries | `deleted` | yes or no | deleted wins, see 4.1 |

Three choices matter here:

- **`read` is separate from `position`.** Otherwise, opening a chapter on a tablet that does not yet know it was finished would mark it unread everywhere.
- **`webPlace` is a single group.** Merged in pieces, it could combine chapter 12's address with chapter 11's page.
- **`percent` of a series depends on how many parts exist.** When the server finds new ones, it lowers the percent itself, in a new reading round.

**New fields always go in a new group.** An existing group never gains a field, because an older version of Capsa would drop it and appear to have changed the group.

**Never synced:** local paths, `content://` addresses, downloads and pins, which source a device prefers to open, page counts of EPUBs, reader and theme settings, logins, fonts, dictionaries, security results, and web chapters opened without following the series.

---

## 3. One sync, step by step

**The device**

1. Compares the library with the shadow. It sends each group that differs, with the revision it was based on (`baseRev`), its value and the time it was changed (`changedAt`).
2. Also sends any group marked **must send** (step 7).

**The server**, in one transaction

3. Follows merges: a change to a title that was merged is applied to the kept title, and always counts as a conflict.
4. Settles each group:

   | Situation | Result |
   |---|---|
   | Same value as the server's | Kept. If its time is newer, the newer time is recorded **as a new revision**. |
   | The server's value has not changed since `baseRev` | Accepted |
   | The server's value came from this same device, and is not newer | Accepted |
   | Anything else is a conflict | The rule of the group decides (section 2) |

5. Answers **every** group it received with the value that now counts, its time and its revision.
6. Adds a page of everything that changed since the device's cursor. A merge is announced **before** the merged values.

**The device**, in one transaction

7. Applies the answer:
   - A group that has not changed here takes the new value.
   - A group that changed here in the meantime keeps its local value **and its old `baseRev`**, and is marked *must send*, even if the user changes it back.
8. Stores in the shadow what it reads back from its own database, not what it received. Otherwise rounding, for example of a rating, would look like a new change at every sync.
9. Repeats until nothing is left to send or receive.

**Clocks.** `changedAt` is corrected by the difference between the device's clock and the server's, and can never be in the future. Times only decide real conflicts.

---

## 4. Rules that need explaining

### 4.1 Deleting

- **Deleted stays deleted**, even if another device edits or reads the title afterwards.
- What was read in the meantime is kept with the deleted title, and reading sessions still count in the statistics.
- **Restoring** is an explicit action, on any device or the dashboard, and brings back everything, including what was added after the deletion.
- If one device restores while another deletes again without knowing, deleted wins.
- **Collection entries are different.** Taking a book out of a collection and putting it back uses the same record, so "deleted wins" would make it impossible to ever put it back. For entries, the newest action wins.

**A deletion must never destroy the only copy of a file.** Three separate actions, with separate wording in the app:

| Action | Effect |
|---|---|
| Remove from this device | Frees the space here. Not synced. |
| Delete from library | The title disappears from every device. Each device removes its copy only if the server has a file with the same hash. Otherwise it keeps it in a local trash for 30 days. |
| Delete the file from the server | Moves it to the server's trash. The title and all reading data stay. |

### 4.2 Text you wrote

If two devices changed the same note without knowing about each other, both versions are kept, one under the other, with the device and date. The merged note is stamped by the server as a new change. Whole versions are compared, never pieces of text: a note "art" is not already contained in a note "party".

### 4.3 Percent

Reading backwards never lowers the percent today, and sync keeps that: the furthest value wins. Setting it lower by hand, or starting again, begins a new **reading round**, and a higher round beats any percent of an earlier one.

### 4.4 Status

Opening a planned book moves it to *Reading* automatically. In a conflict, that automatic step loses to a status the user chose, such as *Completed* or *Dropped*.

### 4.5 Position

- The **most recently read** position wins, not the furthest, so going back to re-read works.
- **Opening a book is not reading.** A position is saved only after a page is turned or the text is scrolled. Otherwise a glance at an old tablet would take over from the phone.
- When a position is replaced in a conflict, the other one is offered once: *"Phone was at chapter 12, page 8. Go there?"*
- A position that arrives while the book is open never moves the page. It is offered in the same way.

### 4.6 Collections inside collections

One device moves A into B while another moves B into A. Each move is fine alone, but together they form a loop and both would vanish from the library. The server refuses the second one and answers with the previous place. Until that answer arrives, a device must also be able to display a loop without hanging.

### 4.7 The same title twice

The server merges two titles by itself only if their files have the same hash, or if neither has a file and all their external ids match. The older id is kept.

- Each group is settled with its normal rule, comparing with what the kept title already has.
- Parts are matched by file and first page (comics, PDF) or file and spine index (EPUB). Sources are matched by hash.
- A deleted title is never merged automatically: importing a book again after deleting it starts fresh.
- Several merges in a row are followed to the end.
- A device that applies a merge keeps its own values under the new id and **sends them again**, even if they were already in sync. It never drops them to wait for the server's merged version: if the server were restored at that moment, they would be gone from both sides.
- A device applies a merge only when that title is closed. Otherwise the open reader would go on saving to an id that no longer exists.

---

## 5. Every action

### On a device

| Action | What is sent | Seen on other devices | Watch out for |
|---|---|---|---|
| Import a file | title, source, parts | Title "not on this device", or streamable once uploaded | Same file imported elsewhere: merged by hash |
| Import a folder | many titles | Same | Can take several pages of sync: titles appear progressively |
| Link a file to a title | source, parts | New source | |
| Upload to the server | file, then source | Readable everywhere | Interrupted upload: nothing changes until the hash is verified |
| Add from the server | the server creates the title | Title appears | Added on two devices at once: one title, not two |
| Stream, download, pin, unpin | nothing | Nothing | |
| Turn a page | `position`, `lastRead`, `percent` | Resume point moves | 4.5 |
| Finish a chapter | `read` | Chapter ticked | |
| Mark read or unread | `read`, `percent` | Same | Unread by hand starts a new round |
| Set the percent by hand | `percent`, `status`, `read` of each part | Same | 4.3 |
| Leave the reader | `session` | Statistics | Never lost: added, not merged |
| Delete a session | `deleted` | Removed from statistics | |
| Change status | `status` | Same | 4.4 |
| Rate, clear a rating | `rating` | Same | |
| Write personal notes | `notes` | Same | 4.2 |
| Highlight, recolour | `place`, `colour` | Same | Same words highlighted on two devices: shown once, both removed together |
| Write or edit a note | `text` | Same | 4.2 |
| Remove a highlight | `deleted` | Removed | |
| Glossary term | `place`, `text` | Same | Same term defined twice: both definitions kept |
| Add to Next Reads | title | Same | Same external id on two devices: merged |
| Remove from Next Reads | `deleted`, or `status` if it has a file | Same | "Has a file" must count files on other devices and the server |
| Reorder Next Reads, the library, a list | the rows whose place changed | Same | Reordered on two devices: a mix of both, identical everywhere |
| Create, rename, delete a collection | `info`, `deleted` | Same | Deleting one never deletes its books |
| Put a book in, take it out | `entry` | Same | 4.1 |
| Move a book between collections | two `entry` changes | Same | Moved to two different places: it ends up in both |
| Nest a collection | `parent` | Same | 4.6 |
| Rank, tier | `entry` | Same | |
| Read a web chapter without following | nothing | Nothing | |
| Follow a series | title, `webPlace` | Appears, opens on the website | Followed on two devices: merged by external id |
| Read the next web chapter | `webPlace` | Resumes on that chapter | |
| Delete a title | `deleted` | Disappears | 4.1 |
| Restore a backup | whatever differs | Restored titles come back | Bringing deleted titles back is intended here: it counts as an explicit restore |
| Import a Goodreads or StoryGraph file | many titles | Same | On two devices: similar titles are suggested as duplicates, not merged |

### On the server or dashboard

| Action | Effect on devices | Watch out for |
|---|---|---|
| Scan finds a new file | New title in the catalog, or a new part of a series | A finished series gets new parts: shown as "new chapters", status unchanged |
| File moved or renamed | Nothing: recognised by hash | Moved to another series' folder: its part follows, with its position |
| File replaced by another version | New hash. Downloads are marked outdated. | Positions that no longer fit fall back to the percent |
| File gone from disk | Title stays, marked missing | A disk that is not mounted looks like thousands of missing files. The scan stops, and nothing is marked, if more than a tenth of the files vanish at once. |
| Fix metadata or cover | `details` for everyone who has the title | A title whose details the user edited keeps their version |
| Split a file into volumes, or join files | Parts change | Section 6 |
| Merge titles, or split a wrong merge | See 4.7 | |
| Undo | Normal new changes, never a step back in revisions | |
| Restore a database copy | Every device sends everything again | Section 7 |
| Disconnect a device | It keeps its library and stops syncing | |

---

## 6. When the parts of a title change

One huge file can hold many volumes, and a series can be many small files. How they are cut can change later: a better detection, or a correction by hand. Reading data must survive that.

- A position in a comic or PDF is a **file and a page in that file**, not "page 4 of chapter 3". However the file is cut, the page is still right.
- A part keeps its id as long as its file and first page stay the same.
- After a new cut, a part counts as read if all its pages belonged to parts that were read.
- A cut or a grouping made by hand is stored as such, and a scan never replaces it.
- Only one side decides the cut of a given file: the server for files it holds, the device for files only it has. After an upload, the cut made on the device is kept.
- If two files contain the same volume, for example a collected edition and the single volumes, it is listed once, with a choice of file. Reading either one marks it read.

---

## 7. Situations between the server and N devices

### Connection

| Situation | What happens |
|---|---|
| No server, or offline for months | Everything works. The next sync sends and receives in pages. Deletion marks are kept forever, so an old device cannot bring titles back. |
| Request never arrives | Sent again |
| Request saved, answer lost | Sent again. The server recognises the same values. |
| App killed while applying | The transaction is undone, the cursor has not moved, and the page is received again |
| User edits during a sync | The edit is kept and goes out next (section 3, step 7) |
| Two devices sync at the same moment | The server handles them one after the other |
| More changes than fit in a page | Several rounds. Something may arrive before the title it belongs to: it is stored and shown once the title is there. |
| Metered connection | Sync itself is small. Automatic downloads and uploads wait for Wi-Fi, unless allowed. |

### Devices

| Situation | What happens |
|---|---|
| New, empty device | Receives everything. An empty library with no shadow is never read as "everything was deleted". |
| Device with an existing library | Both libraries are combined, and exact duplicates merged. The user sees the counts first. |
| App data cleared, or reinstalled | Library and shadow vanish together: a new device |
| Phone copied to a new phone | The login cannot be copied, so the copy must be paired again and gets its own identity. Two devices must never share one. |
| Wrong clock | Corrected at each sync |
| Old version of Capsa | Ignores what it does not know and never sends it back damaged. After an update, it fetches everything again, to receive what it used to ignore. |
| Server older than the app | The app sends only what the server says it supports, and keeps the rest marked as unsent |
| Device disconnected, then paired again | Its unsent changes go out then |
| Switching to another server or account | The shadow belongs to one account on one server. Capsa asks whether to combine or to keep the libraries apart, and never combines by itself. |
| A faulty device wants to delete much of the library | Refused above 20 titles until confirmed on that device |
| Several accounts | Reading data is never shared. Deleting a shared file requires the right to do so, and affects only the file. |

### An open book

| Situation | What happens |
|---|---|
| Deleted on another device | The reader stays open and keeps working. On closing: "Deleted on Phone. Restore?" |
| Its file disappears from the server while streaming | Loaded pages stay readable, then a clear message |
| New position or highlight arrives | Highlights appear at the next page change. A position is offered (4.5). |
| Merged with another title | Applied after closing (4.7) |

### Server restored from an older copy

The server announces a new **epoch**. Each device then sends **everything**, not only its changes, along with the merges it knows about.

- For titles that were already in sync, the newest value wins, also for `deleted`.
- Notes are combined rather than replaced, so an old version of a note may reappear. Nothing you wrote disappears.
- Nothing missing on either side is read as a deletion.

---

## 8. What Capsa must change first

Found in the code before sync. Each of these would cause wrong results once sync runs for the whole library.

**Done for the comic readers and titles on a server:** the first, third and fifth rows. A title deleted elsewhere stays, unsynced, on a device that has its own file for it.

| Today | Problem | Change |
|---|---|---|
| Readers keep the furthest percent in memory (`highWaterProgress`), and it can only go up | If the title is restarted on another device, an open book reader writes the old percent back, and an open comic reader stops saving it | Tie it to the reading round, and reset it when the round changes |
| Some screens save a whole `Work` or `Chapter` they loaded earlier | Puts old values back over synced ones | Update only the fields that changed |
| `LibraryFiles.purgeRemoved` deletes the files of all deleted titles | A deletion coming from another device would erase the only copy | Check the hash with the server, otherwise use a local trash (4.1) |
| `setPrimarySource` works by refreshing `updatedAt` | The preferred source would change with each sync | Store the choice on the device |
| Repositories stamp every save with the current time | Synced changes would look new, and lists sorted by date would jump | A separate way to save synced rows with their own time |
| `rowsToRestore` brings deleted rows back | Right for a backup, wrong for sync | Do not reuse it for sync |
| `deviceId` is always `android-local` | Sessions cannot be told apart | Given by the server when pairing |
| Opening a PDF saves a position at once. The other readers need checking. | 4.5 | Save after the first page turn or scroll |
| EPUB titles and page counts are completed automatically when a book opens | Each device writes to the same rows | Fill in only what is missing. Page counts stay local. |
| The library shows a book at the top level if no collection holds it | An entry of a deleted collection would hide the book | Ignore entries of deleted collections |

---

## 9. How the rules were tested

[sync-simulation.py](sync-simulation.py) imitates a server and two to five devices. They edit, delete, restore, re-order, nest collections and write notes, mostly offline, with wrong clocks, lost answers, edits during a sync, duplicate titles being merged, and servers restored from old copies. At the end, all devices must agree, and no newest change, note, furthest percent or deletion may be lost.

| Rules | Runs | Wrong results |
|---|---|---|
| As first written in the server specification | 5,012 | 3,793 |
| This document, server never restored | 125,556 | 0 |
| This document, with server restores in 3 runs out of 10 | 300,870 | 2 |

Each rule was also removed on its own, and errors came back every time, so the simulation can detect a mistake in any of them. The script lists these rules.

**Known limit.** In the 2 remaining cases, an old copy of the server is restored just after two duplicates were merged, and the server forgets the merge. Nothing is lost, but the two titles are separate again, and one shows a value of the other, such as its position. Merging them again by hand fixes it.

**Not simulated:** the status rule (4.4), web series, sessions, changing the parts of a title, files, the 20-title guard, and old app versions. These need their own tests when they are built. The simulation checks the rules, not the future code: the Rust implementation needs the same kind of test, as planned in the server specification.

```bash
python3 docs/sync-simulation.py 1 20 fixed             # with server restores
python3 docs/sync-simulation.py 1 20 fixed norestore
python3 docs/sync-simulation.py 1 20 v1                # the rules as first written
```
