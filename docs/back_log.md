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

**Done too:** 6 to 9 (0.4.1: backup off, the new-phone guide, the "access lost" state) and 10 to 16, 42 (0.5.0: sync correctness; 16 decided "not now").

**Also done:** 17, 19 (decided: by design), 20 (0.6.0: questions about entries) and 21, 22, 25 (0.6.1: the smoke test
taps through the main screens and covers both flavors; time limits for summaries); 24 is partly covered by the tour.

**Also done:** 35 and 43 (0.7.0: Settings search entries, export and import of settings), 32, 37, 38 and 40 (0.7.1: logs, changelog, rename).

**Also done:** 27, 39 and 41 (0.8.0: the sync notice on Home, the dependency routine, the smoke test key); 29 and 30 are **dropped** by decision.

**Also done:** 33 in part (0.8.1: every language complete and checked by a test; the review by native speakers stays open).

**Next:** 26 (a complete test run on devices, yours), 28 (YouTube extraction: keep the live check in every release),
33, 34 and 36 (translations, accessibility and screenshots: need people and devices), 45 (very long videos).

## Storage and size

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 1 | **History database growth.** One summary per entry since 0.3.0; deletions leave free pages. **Done:** Storage screen with the size and compaction at start (0.3.1); a plain `searchText` column (lower case, no accents) instead of `LIKE` over the JSON columns (0.4.0). There is still no limit (a decision: keep everything for now) and no full-text index. | low / medium | Later maybe "delete entries older than N months". | medium |
| 2 | **Saved texts have no total limit.** Each text is cut at 1,000,000 characters (0.6.0; was 300,000) (answers from a cut text now say so, 0.3.1) and the files are not compressed. The size is shown in Settings, Storage and Saved texts; **Export saved texts** (0.3.1) makes a ZIP copy. No limit by decision. | medium / low | If the size ever matters: total limit with oldest-first removal, or gzip the files (about 70 % smaller). | small |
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
| 10 | **"Newest wins" uses each device's own clock.** A device whose clock is minutes or days off can win or lose edits unfairly. (Time zones do not matter: all times are absolute.) **Done in 0.5.0:** a sync reports another device whose file was written more than 10 minutes ahead of this clock ("The clock of … is about N minutes ahead"); a clock that is behind cannot be told from an idle device. The user guide says to set date and time to automatic. | low / medium | A logical clock (large) only if this ever causes real trouble. | small |
| 11 | **A device offline for a long time** can bring entries back that were deleted meanwhile. **Done in 0.5.0:** deletions are remembered for a year (was 90 days); the Devices screen says "Last changed" (it showed the time the file last changed, not the last sync). | low / low | A notice after this device's own long pause, if it ever matters. | small |
| 12 | Entries without a link and without text are not synced. **Closed in 0.5.0:** no code can create one any more; only old database rows could be keyless. Reopen if one is ever found. | low / low | Sync them by their id. | small |
| 13 | **Documents and images have a device-local link** (`content://…`), so another device cannot read them again. **Done in 0.5.0:** asking about such an entry on another device says "This file is on another device or is no longer available" and offers the answer from the summary. The text of documents is not put into the sync file (decision: it would send your documents to the cloud). | medium / low | Nothing now. | small |
| 14 | **A restore is destructive everywhere.** **Done in 0.5.0:** the copies before the last 3 restores are kept, with date and time in the name (`snapshot-before-restore-<date>-<time>.json`) and listed newest first. | low / high | Nothing now. | small |
| 15 | **Drive quirks.** **Done in 0.5.0:** a copy of a sync file made by a cloud drive ("(1)", "copy") is reported and not merged, copies of snapshots are deleted, a sync that does not finish in 4 minutes is given up with a message (the lock is freed), and the docs say that only Google Drive was tried (OneDrive and Dropbox untested). | low / low | Try OneDrive and Dropbox once; show a clearer message when the listing is slow. | small |
| 16 | **Sync files and snapshots are not encrypted.** Anyone who can open the cloud account can read the History: summaries of YouTube videos are public, but also summaries of articles, documents and pasted text, and the profile prompts. **Decision (0.5.0): not now.** A passphrase would touch every read and write path (about 1,000 lines with tests and 12 languages) and a lost passphrase would lock the sync files and snapshots. Protect the cloud account (two-step verification). | low / medium | Optional passphrase (PBKDF2 + AES-GCM, no new library), only if the folder moves to a shared or less trusted cloud. | large |
| 42 | **The 0.3.0 clean-up cannot be undone by the app.** At the first start every entry was cut to its newest summary and doubles were joined, without remembering deletions; older summaries exist only in a snapshot made before (or an export). **Done in 0.5.0 (the second part):** saving a summary now finds the entry by the canonical key of every stored link (www, http/https, trailing slash, tracking parameters), not only YouTube ids. | low / low | Make a snapshot-like copy automatically before such a clean-up. | small |
| 43 | **A new phone lost the settings.** **Done in 0.7.0:** *Settings → Data → Export settings / Import settings*: a readable JSON file (format 1) with providers (address, models, selected model), context windows, language, theme, options, prompts and profiles; never API keys, BiliBili login, onboarding or sync/backup state. Import replaces what the file holds after a confirmation (no undo), keeps the keys of the phone and merges profiles (newer edit wins). The file holds server addresses and prompts in plain text. | medium / low | An "Include addresses and prompts?" choice at export; an undo copy before an import. | small |

## Questions about entries

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 17 | **Every question sends the whole text.** **Done in 0.6.0:** the text is cut to the model's context window (the number you enter next to the model, else the window the app knows; unknown = nothing cut, and a refusal as too long is retried once with half the text); the answer says so. Errors "request too large" (429) and 413 now count as "too long". Texts above 100,000 tokens get a hint and a 5-minute timeout. | medium / medium | Send only the parts that match the question (search in the text). | medium |
| 18 | The cut of a saved text was silent. **Done in 0.3.1:** an answer made from a text that reached the limit says "The saved text was cut at its limit…". | low / low | Nothing now. | small |
| 19 | Conversations are not saved (a decision: session only; confirmed 0.6.0). | high (by design) / low | "Save this answer" into the entry, if you miss it. | medium |
| 20 | An old entry needs the text fetched again; YouTube can refuse. **Done in 0.6.0:** a failed question has a **Try again** button (Home and History). | medium / low | Nothing now. | small |

## Reliability and tests

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 21 | **The smoke test was shallow** (it only checked that the app runs after 30 seconds). **Done in 0.6.1:** `tour-test.sh` leaves the onboarding and opens History, Settings, Sync and Storage by tapping, and fails with the screen texts and the crash log. It finds buttons by their English text, so a changed text breaks it (a one-line fix). It does not open the History detail, Saved texts, Snapshots or Devices (they need data or a sync folder). | medium / high | Add steps for the other screens (needs a seeded database, see the upgrade test). | medium |
| 22 | The **`standalone`** flavor was not smoke-tested. **Done in 0.6.1:** the Release smoke test is a matrix of two jobs (gms, standalone); standalone runs the start check and the tour but not the upgrade test (that compares with the released gms APKs). | medium / medium | Nothing now. | small |
| 23 | There is no Room migration test (the schema export is switched off). **Done in CI:** the Release smoke test now installs the previous release, puts three entries into its database, installs the new APK over it and checks that the app starts, the database is at the new version, `searchText` exists and the entries are kept (`.github/scripts/upgrade-test.sh`, `history_db.py`; `FROM_TAG=v0.2.1` tests a longer upgrade). It does not open the History screen, so the `searchText` backfill and the search itself are not exercised. | low / medium | A Room schema export with migration tests, if migrations become frequent; add a line to `history_db.py check` for each new column. | small |
| 24 | **R8 can hide other classes that are only used by reflection.** The 0.2.0 crash was one case (`WorkDatabase_Impl`); others only show when the code runs. **Partly covered in 0.6.1:** the tour opens the main screens of the release build; screens it does not open (History detail, Snapshots, Devices, the question box) are not covered. | medium / high | Review the keep rules after each library update; more tour steps (see 21). | medium |
| 25 | Summarizing and extracting had **no timeout**. **Done in 0.6.1:** 60 seconds for fetching a video or a web page, 3 minutes for a document or image, 10 minutes for the answer of the model; then "The request took too long. Try again later." (constants in `llm/RequestTimeout.kt`, no setting). A very slow local model can now be cut at 10 minutes. | low / medium | A setting for the limit, if a slow local model needs it. | small |
| 26 | The sync batches 3 to 5 and section 20 of the manual tests (questions on History entries) have **not had a complete run on devices**. | medium / medium | Run the phone test sheet and report; fix what shows up. | small |
| 27 | WorkManager can delay the automatic sync by minutes in battery saver, and a failed sync was only visible on the Sync screen. **Done in 0.8.0:** Home shows a card "Sync is not working" (reason, last success, **Open Sync**, **Dismiss**) after 3 failed syncs in a row, or a failed sync when the last success is a day old; a success removes it, a dismissal lasts until the next failed sync (`domain/sync/SyncProblem.kt`, counters in `UserPreferences`). The delay by battery saver itself is not changed. | medium / low | Nothing now. | small |
| 28 | YouTube extraction can break at any time (client versions are in `YouTubeClient.kt`). | high over time / medium | Keep the manual check in every release; consider a fallback source. | medium |

## Privacy and security

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 29 | **Nothing is encrypted at rest:** the database, the saved texts, the sync files and the snapshots are plain files. Root access or a device-level extraction can read them. **Dropped (owner decision, 0.8.0).** | low / medium | Reopen if the threat model changes: encrypt the saved texts with a Keystore key (database encryption with SQLCipher is large). | large |
| 30 | **Profile prompts travel into Drive** with the History files (the prompts may contain private instructions). **Dropped (owner decision, 0.8.0):** profiles keep syncing always. | low / low | Reopen: a "Sync profiles" switch (off = this device neither writes nor reads profiles). | small |
| 31 | The CI debug APK is signed with a public key and installs next to the release (separate data). Anyone can sign an APK with the same key. | low / low | Keep it for tests only; do not use it for real data. | small |
| 32 | Logs may contain technical details of errors (links, file names). **Done in 0.7.1:** release builds log through `AppLog`, which keeps only the host of a link, hides paths, file names, tokens and key parameters and cuts long bodies (`util/LogRedaction.kt`, `RedactForLogTest`); debug builds and the CI debug APK log everything. Best effort: a file name with spaces keeps its first words; check a log before you share it. | low / low | Nothing now. | small |

## Product and usability

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 33 | The 11 other languages are **machine translations**; the long privacy and sync texts are not reviewed by a person. **Since 0.8.1 all 12 languages are complete:** Arabic, Czech, Japanese, Ukrainian, Turkish and Chinese had 69 to 105 untranslated strings (560 in total, older ones such as "AI Provider", "Select Model", the question box, import and error texts) that showed in English; `StringResourcesTest` now fails the Build when a language lacks a string or uses other placeholders than English. The review by native speakers is still open. | high / low | Review the most visible screens with native speakers (Home, Settings, errors, sync). | medium |
| 34 | **No accessibility check** of the new screens (TalkBack labels, contrast, large fonts). | medium / medium | Run the accessibility scanner and fix the findings. | medium |
| 35 | Settings search did not list Snapshots, Other devices and Backup folder. **Done in 0.7.0:** they are in the search, with Export history and the two new settings-file rows. | high / low | Nothing now. | small |
| 36 | The user guide has **no screenshots** of the new screens (Sync, Snapshots, Other devices, Saved texts). | high / low | Take the screenshots on a phone and a tablet. | small |

## Release and maintenance

| No. | Issue | Likelihood / impact | Idea to fix | Effort |
|-----|-------|---------------------|-------------|--------|
| 37 | The CHANGELOG had headings of the original app with the same version numbers as ours. **Done in 0.7.1:** every section before 0.6.0 was removed (no device has an older version; the git history and the GitHub releases keep them) and `ChangelogRulesTest` keeps each version heading unique. | high / low | Nothing now. | small |
| 38 | Nothing checked that a CHANGELOG section is within 500 characters. **Done in 0.7.1:** `ChangelogRulesTest` (runs in the Build) needs a section for the version in `app/build.gradle.kts`, not empty and at most 500 characters. Older sections are not checked. | medium / low | Check every section, if an old one ever grows. | small |
| 39 | Dependencies need a routine (WorkManager 2.10.0, the Material 3 beta, Kotlin 2.4, Koog). **Done in 0.8.0:** Dependabot groups its weekly pull requests (`.github/dependabot.yml`) and [RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md) says what to read and check before each release. The versions are still reviewed by you at each release. | high over time / medium | Nothing now. | small |
| 40 | The name `HistoryChangeListener` was also used for profile changes. **Done in 0.7.1:** renamed to `SyncChangeListener` (and `NoSyncChangeListener`). | low / low | Nothing now. | small |
| 41 | The smoke test used the release signing secrets in every job on every push to `main`. **Reduced in 0.8.0:** the standalone job signs with a key made for the run; the gms job still uses the real key, because the upgrade test installs the new APK over the real previous release and Android refuses an update signed with another key. Fine for a private repository; review it before the repository becomes public. | low / medium | A throw-away key for gms too, if the upgrade test is changed to start from an APK built in the same run. | small |
| 44 | **The Release smoke test fails when GitHub's Gradle cache is inconsistent.** The cache entry with the Gradle state is restored but the entry with the downloaded jars is gone (evicted), so the build stops within 5 seconds with "Could not find hilt-android-gradle-plugin-2.60.1.jar". It happened on the push to `main` after the 0.4.1 merge and on every run of 0.5.0 that restored that state; the Build workflow (own cache) was not affected. | medium / low | Delete the cache entries `gradle-home-v2…smoke…` in GitHub (Actions → Caches); or copy the updated template workflow (a changed workflow file gets a new cache key); or set `cache-disabled: true` for the smoke job (it builds a fresh release anyway). | small |
| 45 | **Summaries of very long videos are not cut or split.** A transcript longer than the model's window fails with "too long for the selected model" (decision 0.6.0: a clear error, no cut). | medium / medium | Split the text, summarize the parts, then summarize the summaries (map-reduce). | large |
| 46 | **The upgrade step of the smoke test fetched the release list without a token** (the live `.github/workflows/release-smoke-test.yml` was an older copy of the template without `env: GITHUB_TOKEN`), so on the push to `main` after 0.6.0 GitHub answered 403 (anonymous rate limit) and "The list of releases could not be fetched" failed the run, although the app started fine. **0.6.0:** `upgrade-test.sh` tries three times and prints the HTTP status and the answer; copy the template over the live workflow (it cannot be pushed) so the token is passed. | medium / low | Keep the template and the live workflow identical (a check in CI could compare them). | small |
| 47 | **Chrome add-on sync.** The sync protocol (format 2) is written down for the add-on of the owner in [SYNC_PROTOCOL.md](SYNC_PROTOCOL.md): files, every field, entry keys, merge rules, checksum, a Chrome (File System Access, Google Drive for desktop) section, reference JavaScript and test vectors (run against the app's own test expectations). Decided with the owner: two-way, all entry types and profiles, format 2 unchanged, no Google OAuth (the full Drive scope would expose the whole Drive). **Not tested:** Chrome's folder permission after restarts and Drive for desktop behaviour (stream mode, "(1)" copies); the Kotlin app was not run against the JavaScript. Instructions for the add-on's AI agent (milestones, rules, report format): [ADDON_AGENT_BRIEF.md](ADDON_AGENT_BRIEF.md). Any change of the sync format must update the spec and its vectors. | medium / medium | Test the add-on against a phone with the checklist in section 14.2; add a JavaScript test run to CI if the add-on is built in this repository. | medium |
