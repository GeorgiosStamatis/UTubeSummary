# Back log: known risks and ideas

Things that can still go wrong or be improved, found while building the History sync, the saved texts and the
0.2.x releases. Every issue has one running number, so it can be named ("do 7 and 21 next"). Code-structure
ideas are in [REFACTORING_BACKLOG.md](REFACTORING_BACKLOG.md); manual test cases are in
[MANUAL_TESTS.md](MANUAL_TESTS.md).

**Likelihood / impact:** low, medium, high (how likely it is to happen to you, and how bad it is when it does).
**Effort:** small (hours), medium (a day or two), large (several days).

## Suggested order

**Done:** 1 to 5 (storage and size: 0.3.1 and 0.4.0), 18 (cut text note) and 23 (the smoke test upgrades the previous
release). Items 1, 2 and 4 keep a "maybe later" idea (a limit, gzip, a streaming merge) that is only worth doing if the
size ever matters.

**Done too (0.4.1):** 6 to 9 (backup off, the new-phone guide, the "access lost" state).

**Next:** 22 (smoke test of the standalone
flavor), 21 (smoke test opens the main screens), 17 (question text too long for the model), 35 (Settings search),
10 (clocks), 29 and 16 (encryption).

## Storage and size

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 1 | **History database growth.** One summary per entry since 0.3.0; deletions leave free pages. **Done:** Storage screen with the size and compaction at start (0.3.1); a plain `searchText` column (lower case, no accents) instead of `LIKE` over the JSON columns (0.4.0). There is still no limit (a decision: keep everything for now) and no full-text index. | low / medium | Later maybe "delete entries older than N months". | medium |
| 2 | **Saved texts have no total limit.** Each text is cut at 300,000 characters (answers from a cut text now say so, 0.3.1) and the files are not compressed. The size is shown in Settings, Storage and Saved texts; **Export saved texts** (0.3.1) makes a ZIP copy. No limit by decision. | medium / low | If the size ever matters: total limit with oldest-first removal, or gzip the files (about 70 % smaller). | small |
| 3 | **Sync files and snapshots are big.** Every device file holds the whole History and is rewritten after a change (not when nothing changed). **Done:** only the 3 newest snapshots are kept (0.3.1); format 2, JSON Lines written and read a line at a time, with a footer that shows a half-written file (0.4.0). Not compressed (readable on purpose). | medium / low | Compress only if the folder grows too much. | small |
| 4 | **The whole History is loaded into memory by the merge** (`getAllSummaries()` in sync, restore and the clean-up). **Done in 0.4.0:** the sync file, snapshots, the copy before a restore and Export history are written a page (200) at a time, and remote files are read line by line. The merge still holds the entries (one summary each). | low / medium | Stream the merge only if the History passes about 20 MB. | large |
| 5 | **The image cache** was capped at 50 MB, shared with favicons, with no way to see or clear it. **Done in 0.3.1:** cap 150 MB, size and **Clear image cache** in Settings, Storage. (One shared loader: favicons are tiny and evicted first anyway, so a second loader was not worth its code.) Thumbnails are not stored as files. | low / low | Nothing now. | small |

## Android backup and a new phone

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 6 | **Android's automatic backup was on and had no rules** (the History database, the settings, the profiles, the sync folder address and the sync device id could go into the Google backup). **Done in 0.4.1:** `android:allowBackup="false"` (and a unit test that keeps it). Old Google backups stay in the Google account until the user deletes them; Android does not restore them into this app. | low / low | Nothing now. | small |
| 7 | **A restored backup copied the sync device id** (two installs writing the same `history-<id>.json`). **Closed in 0.4.1 by the backup being off.** Revisit it if the backup is ever switched on again (then keep the id in `noBackupFilesDir` or detect a restore). | low / high | See above. | small |
| 8 | API keys cannot be read after a restore or a secure-storage reset (they are encrypted with the phone's Keystore). The app says "can't be read anymore" on the first failed summary and in the provider dialog. **Done in 0.4.1:** the user guide has a "A new phone" section (8.11). No banner (decision). | low / low | Nothing now. | small |
| 9 | The permission for the sync folder is held by Android, not by the app, so a restore, a revoke or a removed cloud app loses it. **Done in 0.4.1:** the Sync screen asks Android (`persistedUriPermissions`) and shows "Access lost: tap to choose the folder again" on the Folder and Backup folder rows; the error text says "Choose the folder again". Background syncs still fail quietly (see 27). | low / low | See 27. | small |

## Sync correctness

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 10 | **"Newest wins" uses each device's own clock.** A device whose clock is minutes or days off can win or lose edits unfairly. | low / medium | Warn when the clocks differ more than a few minutes (compare with the file times in Drive); or use a logical clock. | medium |
| 11 | **A device offline for more than 90 days** can bring entries back that were deleted meanwhile (deletions are remembered for 90 days). | low / low | Longer memory (file size grows slowly); or show a notice after a long pause. | small |
| 12 | Entries without a link and without text are not synced. | low / low | Rare (old imports); sync them by their id. | small |
| 13 | **Documents and images have a device-local link** (`content://…`), so another device cannot read them again or ask about them (it shows the error and offers the summary). | medium / low | Hide the question box for them on other devices, or keep their text in the sync file. | small |
| 14 | **A restore is destructive everywhere.** Only the last "before the last restore" copy is kept; restoring twice loses the first. | low / high | Keep the last three copies with their dates. | small |
| 15 | **Drive quirks:** duplicate "(1)" files, slow listing of big folders, OneDrive and Dropbox untested; a file can appear on another device with a delay. | medium / low | Test OneDrive and Dropbox; show a clearer message when the file listing is slow. | medium |
| 16 | **Sync files and snapshots are not encrypted.** Anyone who can open the cloud account can read the History, the saved summaries and the profile prompts. | low / high | Optional passphrase (encrypt the files with a key derived from it). | large |
| 42 | **The 0.3.0 clean-up cannot be undone by the app.** At the first start every entry is cut to its newest summary and doubles are joined, without remembering deletions; older summaries exist only in a snapshot made before (or an export). On the local add path other pages are still matched by the exact link (YouTube is matched by video id); the sync joins the rest at the next run. | medium / medium | Make a snapshot-like copy (`Export history` file) automatically before the clean-up; look up web pages by their canonical key too. | small |
| 43 | **A new phone loses the settings** (provider, models, language, theme, Home options): only the History and the profiles come back through the sync, the API keys never move. | medium / low | "Export settings" and "Import settings" without the API keys and the BiliBili login (a readable file), next to Export history. | medium |

## Questions about entries

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 17 | **Every question sends the whole text.** It costs tokens, and 300 KB (about 75,000 tokens) can be more than a small model accepts; the question then fails with a "too long" error. | medium / medium | Cut the text to what the model accepts and say so; or send only the parts that match the question (search in the text). | medium |
| 18 | The 300 KB cut of a saved text was silent. **Done in 0.3.1:** an answer made from a text that reached the limit says "The saved text was cut at its limit…". | low / low | Nothing now. | small |
| 19 | Conversations are not saved (a decision: session only). | high (by design) / low | "Save this answer" into the entry, if you miss it. | medium |
| 20 | An old entry needs the text fetched again; YouTube can refuse, and there is no retry button other than asking again. | medium / low | Add a "Try again" button next to "Answer from the summary instead". | small |

## Reliability and tests

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 21 | **The smoke test is shallow.** It installs the release APK and checks that it still runs after 30 seconds; it does not open History, Settings or Sync, and does not tap anything. A crash on the first screen change would pass. (Since 0.4.0 it also upgrades the previous release, see 23.) | medium / high | Add UI Automator or Compose tests that open the main screens on the emulator; run them in the same job. | medium |
| 22 | The **`standalone`** flavor (bundled ML Kit model) is not smoke-tested; only `gms` is. | medium / medium | A second emulator step with `assembleStandaloneRelease` and the package `io.github.utubesummary.standalone`. | small |
| 23 | There is no Room migration test (the schema export is switched off). **Done in CI:** the Release smoke test now installs the previous release, puts three entries into its database, installs the new APK over it and checks that the app starts, the database is at the new version, `searchText` exists and the entries are kept (`.github/scripts/upgrade-test.sh`, `history_db.py`; `FROM_TAG=v0.2.1` tests a longer upgrade). It does not open the History screen, so the `searchText` backfill and the search itself are not exercised. | low / medium | A Room schema export with migration tests, if migrations become frequent; add a line to `history_db.py check` for each new column. | small |
| 24 | **R8 can hide other classes that are only used by reflection.** The 0.2.0 crash was one case (`WorkDatabase_Impl`); others only show when the code runs (see 21). | medium / high | Smoke tests over all screens; review the keep rules after each library update. | medium |
| 25 | Summarizing and extracting have **no timeout** (only the questions about History entries have). A stalled network can leave the app waiting. | low / medium | One timeout for the extraction and one for the provider call, with a clear message. | small |
| 26 | The sync batches 3 to 5 and section 20 of the manual tests (questions on History entries) have **not had a complete run on devices**. | medium / medium | Run the phone test sheet and report; fix what shows up. | small |
| 27 | WorkManager can delay the automatic sync by minutes in battery saver; a failed sync is only visible on the Sync screen. | medium / low | A small notice on the Home screen after repeated failures. | small |
| 28 | YouTube extraction can break at any time (client versions are in `YouTubeClient.kt`). | high over time / medium | Keep the manual check in every release; consider a fallback source. | medium |

## Privacy and security

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 29 | **Nothing is encrypted at rest:** the database, the saved texts, the sync files and the snapshots are plain files. Root access or a device-level extraction can read them. | low / medium | Encrypt the saved texts with a Keystore key; database encryption (SQLCipher) is large. | large |
| 30 | **Profile prompts travel into Drive** with the History files (the prompts may contain private instructions). | low / low | Option "do not sync profiles". | small |
| 31 | The CI debug APK is signed with a public key and installs next to the release (separate data). Anyone can sign an APK with the same key. | low / low | Keep it for tests only; do not use it for real data. | small |
| 32 | Logs may contain technical details of errors; check them before you share a log. | low / low | Review what is logged; hide links and file names. | small |

## Product and usability

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 33 | The 11 other languages are **machine translations**; the long privacy and sync texts are not reviewed by a person. | high / low | Review the most visible screens with native speakers. | medium |
| 34 | **No accessibility check** of the new screens (TalkBack labels, contrast, large fonts). | medium / medium | Run the accessibility scanner and fix the findings. | medium |
| 35 | Settings search does not list Snapshots, Other devices and Backup folder. | high / low | Add them to the search entries. | small |
| 36 | The user guide has **no screenshots** of the new screens (Sync, Snapshots, Other devices, Saved texts). | high / low | Take the screenshots on a phone and a tablet. | small |

## Release and maintenance

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 37 | **The CHANGELOG has upstream headings with the same version numbers as ours** (`[0.2.1] - 2025-08-09`, from the original app), which confuses readers and the release-notes script. | high / low | Rename the upstream headings (for example "upstream 0.2.1"). | small |
| 38 | Nothing checks in CI that a CHANGELOG section is within 500 characters. | medium / low | A small script step in the Build workflow. | small |
| 39 | Dependencies need a routine: WorkManager 2.10.0, the Material 3 alpha and beta versions, Kotlin 2.4. | high over time / medium | Check the versions before each release; enable automatic update proposals. | small |
| 40 | The name `HistoryChangeListener` is also used for profile changes. | low / low | Rename to `SyncChangeListener`. | small |
| 41 | The smoke test uses the release signing secrets on every push to `main`. Fine for a private repository; review it before the repository becomes public. | low / medium | Sign with a throw-away key for the test instead. | small |
