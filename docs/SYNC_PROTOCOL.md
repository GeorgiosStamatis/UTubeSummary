# UTubeSummary sync protocol (format 2)

**For:** the developer (or AI agent) of another application that wants to share its summaries with the
UTubeSummary Android app through a shared cloud folder, here the Chrome add-on.
**Describes:** sync file format **2** as written by UTubeSummary **0.13.0** (format 2 exists since 0.4.0; every phone
with 0.4.0 or newer reads it; the **question** lines of section 4.8 and 4.9 exist since 0.13.0 and are skipped by
older readers, see 4.7). This document is the contract. It was written from the app's source and every example,
test vector and the reference code in it was run (see section 14).
**How to build it:** see `ADDON_AGENT_BRIEF.md` (milestones, rules, report format); hand both files to the agent.
**Words:** MUST / MUST NOT / SHOULD / MAY have their usual meaning. "The phone" is the Android app, "a device" is any
participant (a phone, the add-on in one browser profile).

---

## 1. The idea in one page

- A **folder** (here a Google Drive folder) holds one file per device: `history-<deviceId>.json`.
- **Every device writes only its own file and never changes another device's file.** Each file holds the whole History
  of that device (after it merged everything it knows), plus tombstones ("deletion records"), the summary profiles and
  the **questions** the user asked about the entries (with their answers).
- To sync, a device **reads the other devices' files**, **merges** them with its own History using fixed rules,
  keeps the result locally and **rewrites its own file** if (and only if) the content changed.
- The merge is a **union**: an entry that is missing in some file is **not** a deletion. Things are removed only by an
  explicit **tombstone** with a time. A summary made later than a tombstone survives it.
- The newest summary wins. An entry is **one video / page / text and keeps one summary**: the newest of all copies.
- There is no server and no lock. Two devices can sync at the same time; the next sync repairs any race, because the
  merge gives the same result on every device whatever the order (see section 8).
- Everything is plain UTF-8 text: JSON Lines. A last line (footer) with counts and a SHA-256 checksum shows that a file
  is complete; a file without a matching footer is ignored by the readers and read again at the next sync.

What a phone shows: the add-on appears in the phone's *Settings → Sync between devices → Other devices* list with the
**device name** from the header and the time of the last change; the user can "Forget" it there (the phone then deletes
the add-on's file after merging it).

## 2. Decisions that are fixed for the add-on

These were decided with the owner; the add-on MUST follow them.

1. **Two-way sync**, all entry types (`VIDEO`, `ARTICLE`, `DOCUMENT` (documents and images), `TEXT`; see 5.3), the
   summary profiles and the **questions** kept with the entries (4.8, 4.9; specification: `SAVED_QUESTIONS.md`).
2. The add-on is **one device per browser profile**: its own random id, made once and kept (section 3).
3. **Format 2 exactly as described here.** The add-on MUST NOT invent a format 3 or change the header `app`.
4. **Transport:** the local folder of **Google Drive for desktop**, opened with Chrome's **File System Access API**
   (section 10). No Google OAuth, no Drive API.
5. Entries the add-on cannot create or edit (documents, images, pasted text, ...) are **kept, shown read-only and
   written back unchanged** (never dropped from its file).
6. Because the phones keep **one summary per entry**, the add-on writes **one result per entry**: the newest.
   Older summaries of the same video stay in the add-on's own local history, not in the file.
7. Sync **triggers**: browser start, about 60 s after a local change, every 15 minutes while folder access is granted,
   and a "Sync now" button.
8. Deletions are **tombstones** kept 365 days; a newer summary revives a deleted entry.
9. **Questions** are kept with their entry, are never edited, are deleted one by one by id (`questionDeletion`) and
   disappear with their entry (8, "Merging questions"). An add-on that does not implement questions MAY ignore the
   `question` and `questionDeletion` lines it reads and write none (like profiles, 4.5): the phones keep theirs.


## 3. The folder and the files

All files are **directly in one folder** (no sub-folders are read). Names are case-sensitive.

| File | Who writes it | What the add-on does with it |
|---|---|---|
| `history-<deviceId>.json` | the device whose id it is | **Own file:** write. **Other devices' files:** read, never write, never delete. |
| `snapshot-YYYY-MM-DD.json`, `snapshot-before-restore-YYYY-MM-DD-HHmmss.json` (also `snapshot-before-restore.json`) | the phones (a daily backup copy of the History, and a copy made before a restore) | **Ignore completely.** Do not read, write or delete them. |
| anything else, e.g. `utubesummary-check.txt`, `history-abc (1).json`, `history-abc copy.json` | cloud-drive copies, the phone's folder test | **Ignore.** A file whose name is not exactly `history-<id>.json` is a copy that must not be merged. |

**Device file name** (exact regex, the whole name must match): `history-([A-Za-z0-9]+)\.json`.
The captured text is the **device id**. The header of the file MUST contain the same `deviceId`; a reader that finds
a different id in the header treats the file as a copy and skips it.

**Device id of the add-on:** 12 lowercase hexadecimal characters, created **once** per browser profile and stored in
the add-on's storage (the phone makes it the same way, from a random UUID). Do not derive it from anything
the user or the account has in common between browsers: **two devices with the same id overwrite each other's file
and nothing detects it.** A reinstalled add-on gets a new id; the old file remains until the user forgets that
device on the phone. Example JS: `[...crypto.getRandomValues(new Uint8Array(6))].map(b => b.toString(16).padStart(2,"0")).join("")`.

**Device name:** free text shown on the phones (for example `Chrome add-on (work laptop)`). It is part of the checksum,
so changing it makes the next sync rewrite the file (this is intended).

## 4. File format 2 (JSON Lines)

The file is UTF-8 text. **One JSON object per line**, lines end with `\n` (a reader also accepts `\r\n`). Each line is an
object with **exactly one key** that tells its kind. The order is: `header`, then `entry` lines, `deletion` lines,
`profile` lines, `profileDeletion` lines, `question` lines, `questionDeletion` lines, then the footer `end`. (A reader accepts the body kinds in any order; write
them in this order.) Blank lines are ignored. Numbers are **integers**; all times are **milliseconds since 1970-01-01
UTC** (`Date.now()`). Unknown extra keys inside an object are ignored by readers, so a writer SHOULD NOT add any.

### 4.1 `header` (first line)

```json
{"header":{"app":"utubesummary","format":2,"deviceId":"a1b2c3d4e5f6","deviceName":"Phone","writtenAt":1780000000000}}
```

| Field | Type | Meaning |
|---|---|---|
| `app` | string, MUST be `"utubesummary"` | Identifies the format family. A file with another value is invalid. |
| `format` | integer, MUST be `2` | A reader skips files with a **higher** number ("update the app"), so never write a higher one. |
| `deviceId` | string | Equal to the id in the file name. |
| `deviceName` | string | Shown to the user. |
| `writtenAt` | integer ms | When this file was written. A phone shows a warning if it is more than 10 minutes in its future (a wrong clock), so use the real time. It is **not** part of the checksum. |

### 4.2 `entry` (one per video / page / text)

```json
{"entry":{"title":"…","author":"…","createdOn":1779990000000,"type":"VIDEO","subtype":"YOUTUBE","sourceLink":"https://youtu.be/dQw4w9WgXcQ","sourceText":null,"length":"SHORT","pinned":false,"pinnedAt":0,"results":[ … ]}}
```

| Field | Type | Required | Meaning |
|---|---|---|---|
| `title` | string | **yes** | Title of the video / page; may be `""`. |
| `author` | string | no (`""`) | Channel or author; may be `""`. |
| `createdOn` | integer ms | no (`0`) | When the entry was first created (informational; merged as the maximum). |
| `type` | string | **yes** | `VIDEO`, `ARTICLE`, `DOCUMENT` or `TEXT` (exact upper case). Any other value: the phone **skips this entry** (not the file). |
| `subtype` | string or `null` | no (`null`) | For `VIDEO`: `YOUTUBE` or `BILIBILI`. An unknown value is read as `null`. |
| `sourceLink` | string or `null` | no (`null`) | The link the summary was made from (web address). For a document it is a device-local address (`content://…`) that no other device can open. `null` for pasted text. |
| `sourceText` | string or `null` | no (`null`) | For `TEXT` entries (pasted text): the text itself. `null` otherwise. |
| `length` | string | **yes** | The length of the summary shown: `SHORT`, `MEDIUM`, `LONG` or `NONE` (no length option was used). Equals the `length` of the newest result. |
| `pinned` | boolean | no (`false`) | Pinned to the top. |
| `pinnedAt` | integer ms | no (`0`) | When the pin was last changed (pinned **or unpinned**); the latest change wins on merge. |
| `results` | array of result objects | **yes, at least one** | The summaries of this entry (4.3). **An entry with an empty list is skipped.** |

Entries are **identified by a key computed from `sourceLink` or `sourceText`** (section 6), not by an id. An entry with
neither a link nor a text has no key and MUST NOT be written (readers drop it).

### 4.3 `result` (inside `results`)

```json
{"length":"SHORT","summary":"…","provider":"OPENAI","model":"gpt-x","overview":null,"keyPoints":["one","two"],"tags":["music"],"profileId":null,"profileName":null,"language":"content","createdOn":1779990000000,"sourceFingerprint":"ba7816bf8f01cfea"}
```

| Field | Type | Required | Meaning |
|---|---|---|---|
| `length` | string | **yes** | `SHORT`, `MEDIUM`, `LONG`, `NONE`. An unknown value makes the phone skip the whole entry. |
| `summary` | string | **yes** | The summary text. The phone renders it as **Markdown** (headings, lists, bold). Plain text is fine. |
| `provider` | string or `null` | no | Which AI service made it (display only). The phone uses the names `OPENAI`, `GEMINI`, `CLAUDE`, `DEEPSEEK`, `MISTRAL`, `QWEN`, `OLLAMA`, `LM_STUDIO`, `OPEN_ROUTER`, `KIMI`, `MINIMAX`, `ZHIPU`, `NVIDIA`, `CUSTOM`; the add-on SHOULD use the same names for the same vendors, any other text is shown as it is. |
| `model` | string or `null` | no | Model id (display only). |
| `overview` | string or `null` | no | A one-paragraph overview, if the summary has one. |
| `keyPoints` | array of strings | no (`[]`) | Key points. **Use `[]`, never `null`.** |
| `tags` | array of strings | no (`[]`) | Tags. **Use `[]`, never `null`.** |
| `profileId` | string or `null` | no | Id of the summary profile (section 5.5) used; `null` means the default profile. |
| `profileName` | string or `null` | no | Name of the profile at that time (display). |
| `language` | string or `null` | no | The language setting of the summary: `"content"` (the language of the video), `"app"` (the language of the app) or a language tag such as `"fr"`, `"pt-BR"`; `null` if unknown. It is part of the variant key (6.5). |
| `createdOn` | integer ms | no (`0`) | **When this summary was made. This is the field that decides which summary is the newest.** |
| `sourceFingerprint` | string or `null` | no | First 16 hex characters of the SHA-256 of the extracted source text (6.4). Lets a device see that the source changed. `null` is fine. |

### 4.4 `deletion` (tombstone of an entry or of one summary)

```json
{"deletion":{"entryKey":"video:yt:dQw4w9WgXcQ","variantKey":"","deletedAt":1779999000000}}
```

| Field | Type | Required | Meaning |
|---|---|---|---|
| `entryKey` | string | **yes** | The entry key (section 6) of the deleted entry. |
| `variantKey` | string | no (`""`) | `""` = the whole entry; otherwise the variant key (6.5) of a single deleted summary. |
| `deletedAt` | integer ms | **yes** | When it was deleted. Everything of that entry (or variant) made **at or before** this time is removed; a summary with a **later** `createdOn` survives and revives the entry. |

Tombstones are kept for **365 days** (`365 * 24 * 60 * 60 * 1000` ms) and then dropped by the device that holds them.

### 4.5 `profile` and `profileDeletion` (summary profiles = prompts)

```json
{"profile":{"id":"quick_brief","name":"Quick brief","basePrompt":"Be brief.","structuredOutput":false,"updatedAt":1779998000000}}
{"profileDeletion":{"id":"old_profile","deletedAt":1779997000000}}
```

| Field | Type | Required | Meaning |
|---|---|---|---|
| `profile.id` | string | **yes** | Stable id. The phone's built-in profiles have the ids `technical_analysis`, `critical_analyst`, `curious_learner`, `technical_content_evaluator`, `quick_brief`; they travel only when the user **edited** them. `"default"` is **never** synced. User-made profiles get any unique id. |
| `profile.name` | string | no (`""`) | Display name. |
| `profile.basePrompt` | string | no (`""`) | The system prompt of the profile. It may contain the placeholders `[Language instructions]` and `[Length instructions]` that the app replaces when it summarizes; an implementation that uses profiles keeps the text unchanged. |
| `profile.structuredOutput` | boolean | no (`false`) | Whether the profile expects the structured JSON answer (title, overview, key points, tags, body) instead of free text. |
| `profile.updatedAt` | integer ms | no (`0`) | Time of the last edit; the newest edit wins. |
| `profileDeletion.id` | string | **yes** | Id of the deleted profile. |
| `profileDeletion.deletedAt` | integer ms | **yes** | When. A profile whose `updatedAt` is **not later** than this is removed; a later edit revives it. |

If the add-on does not support summary profiles it MAY ignore the `profile` and `profileDeletion` lines it reads and write
none: a profile that is missing in a file is **not** a deletion, the phones keep theirs.

### 4.6 `end` (the footer, last line)

```json
{"end":{"entries":1,"deletions":1,"profiles":1,"profileDeletions":1,"questions":1,"questionDeletions":1,"digest":"644c5157…"}}
```

`entries`, `deletions`, `profiles`, `profileDeletions`, `questions`, `questionDeletions` are the **numbers of lines of each kind** in the file
(`questions` and `questionDeletions` exist since 0.13.0; a footer without them counts as 0, and a reader that does not know them ignores them);
`digest` is the checksum of section 7. The footer is **required**: a file without it, with wrong counts or with a wrong
digest is "invalid": every reader skips it and tries again at the next sync (nothing is lost).

### 4.7 Strictness: what makes a whole file invalid (writers MUST avoid)

A phone reads each line with a strict JSON decoder. **One line that breaks these rules makes the entire file unreadable
for that phone** (it shows "unreadable file" and ignores all of the add-on's changes until the file is fixed):

- a **required field is missing** or a field has the **wrong JSON type** (a number where a string is required, a
  string where a number is required, `null` where `null` is not allowed, an object instead of an array);
- a **non-integer number** (`1.5`, `1e3`, `NaN`) in a field that is an integer; always use integers for times;
- a **question** line without `id`, `entryKey`, `question`, `answer` or `askedAt`, with a `null` or non-boolean flag
  (`fromSummary`, `shortened`, `textCut`), or a `questionDeletion` line without `id`, `entryKey` or `deletedAt` (4.8, 4.9);
- a line that is not a JSON object, or text after the footer;
- a missing or wrong footer or checksum.

Not fatal: an unknown **kind** of line (skipped, but still counted in the checksum), unknown extra keys, an unknown
`type`/`length` in an entry (that entry is skipped), an unknown `subtype` (read as none).

**The reference code in section 12 refuses to write data that would break these rules; keep that behaviour.**

**Old readers and the question lines (verified).** The phone before 0.13.0 and the previous reference code read a file with
`question` and `questionDeletion` lines as follows: the lines are of an unknown kind, so they are skipped but are part of the
digest (section 7); the four counts they check (`entries`, `deletions`, `profiles`, `profileDeletions`) are right; the two new
footer keys are ignored. So such a file is read completely except for the questions, and no error is shown.

### 4.8 `question` (one per kept question, since 0.13.0)

```json
{"question":{"id":"0f3a9c2b7d1e4a65","entryKey":"video:yt:dQw4w9WgXcQ","question":"What is the chorus about?","answer":"It promises …","askedAt":1780000200000,"provider":"OPENAI","model":"gpt-x","fromSummary":false,"shortened":false,"textCut":false}}
```

| Field | Type | Required | Meaning |
|---|---|---|---|
| `id` | string | **yes** | 16 lowercase hexadecimal characters, made once by the device that asked (random); never changes. |
| `entryKey` | string | **yes** | The entry (section 6) the question belongs to. A reader re-computes it with `canonicalEntryKey` (6.6). |
| `question` | string | **yes** | The question as asked (trimmed). |
| `answer` | string | **yes** | The answer, Markdown. |
| `askedAt` | integer ms | **yes** | When the answer arrived. Orders the conversation (oldest first) and is compared with entry tombstones (8). |
| `provider`, `model` | string or `null` | no (`null`) | Who answered; display only. |
| `fromSummary` | boolean | no (`false`) | Answered from the stored summaries only. |
| `shortened` | boolean | no (`false`) | The text was shortened to fit the model's context window. |
| `textCut` | boolean | no (`false`) | The saved text had reached its size limit. |

A question is **never edited** after it was written. Only answered questions exist: a question that failed or was cancelled is not kept.

### 4.9 `questionDeletion` (one per question the user deleted, since 0.13.0)

```json
{"questionDeletion":{"id":"0f3a9c2b7d1e4a65","entryKey":"video:yt:dQw4w9WgXcQ","deletedAt":1780000300000}}
```

| Field | Type | Required | Meaning |
|---|---|---|---|
| `id` | string | **yes** | The deleted question. |
| `entryKey` | string | **yes** | Its entry, as in 4.8. |
| `deletedAt` | integer ms | **yes** | When. Kept for **365 days**, like tombstones (4.4). A deleted question never comes back, whatever its `askedAt`. |

Deleting a whole entry writes **no** question deletions: the entry tombstone (4.4) removes the questions asked before it (8).


## 5. Creating and changing entries in the add-on

### 5.1 One entry per source

An entry is **one source**: one YouTube video, one web page, one pasted text. Whatever the number of summaries the add-on
makes of it (other length, other prompt, other language), the file carries **one `entry` with one `result`: the newest**.
(The phones do the same: when they merge, every entry is cut to its newest summary. Writing more results is harmless
but they are dropped at the next merge.)

### 5.2 What to put in each field when the add-on makes a summary

| Source | `type` | `subtype` | `sourceLink` | `sourceText` |
|---|---|---|---|---|
| YouTube video | `VIDEO` | `YOUTUBE` | the video link as the user has it (any form; see 6.2) | `null` |
| BiliBili video | `VIDEO` | `BILIBILI` | the video link | `null` |
| Web article | `ARTICLE` | `null` | the page link | `null` |
| Pasted text | `TEXT` | `null` | `null` | the text |

- `title`, `author`: video title and channel, page title and author; `""` if unknown. They are display data only and
  do not identify the entry.
- `createdOn` of the entry: the time the entry was first made. `pinned`/`pinnedAt`: `false`/`0` until the user pins.
- `length` (entry and result): the length option of that summary (`SHORT`, `MEDIUM`, `LONG`); `NONE` when the add-on has
  no length choice. They MUST be equal for the entry and its one result.
- result `createdOn`: **the real time (`Date.now()`) at which the summary was made.** Never "now" for old data (see 11.3).
- result `language`: `"content"` if the summary follows the language of the video, `"app"` for the language of the add-on,
  or the language tag the add-on asked the model for; `null` if it does not know.
- result `profileId`: `null` if the add-on has no profiles (the phones read `null` as the default profile).

### 5.3 Entries the add-on does not create (read-only)

The phones also create `DOCUMENT` entries (a PDF, a Word file or a photo; `sourceLink` is an address like
`content://…` on that phone, which nobody else can open) and `TEXT` entries (pasted text). Images are `DOCUMENT` entries.
The add-on keeps every such entry it reads, shows it (title, author, summary, tags, type label), lets the user pin,
copy or delete it, and **writes it back unchanged** in its own file. It cannot re-summarize it (the source is not available).
A phone entry of a type the add-on does not know at all (a later version of the app) is skipped by the reader code
and is simply absent from the add-on's file; that is safe, see section 8.

### 5.4 User actions and what they write

| Action | What changes locally | What the next sync publishes |
|---|---|---|
| Summarize / re-summarize a source | New result with `createdOn = now`; the old result is replaced in the file entry | the entry with the new result: it **wins** on every device |
| Delete an entry | Remove it; add a tombstone `{entryKey, variantKey:"", deletedAt: now}` | the tombstone; the other devices remove the entry (everything made at or before `deletedAt`) |
| Delete one summary variant | Remove it; tombstone with its `variantKey` (6.5) | the tombstone; newer summaries survive |
| Ask a question about an entry and get an answer | Keep `{id, entryKey, question, answer, askedAt: now, …}` (4.8); only answered questions are kept | the `question` line |
| Delete one question | Remove it; add `{id, entryKey, deletedAt: now}` (4.9) | the `questionDeletion` line; the question disappears on every device and never comes back |
| Delete an entry | (as above) also remove its questions, **without** question deletions | the entry tombstone only: every device removes the questions of that entry asked at or before `deletedAt` |
| Pin / unpin | `pinned`, `pinnedAt = now` | the latest `pinnedAt` wins, on a tie a pin wins |
| Change a title or author by hand | **Not synced as such**: titles come from the copy that holds the newest result. To propagate, make a new result (a new summary) | – |
| Edit a summary text | Same: a changed text only travels with a **newer `createdOn`** (the phone cannot see an edit, it compares times) | the edited result with `createdOn = now` |

### 5.5 Profiles

A profile is a named prompt (`basePrompt`) with a flag `structuredOutput`. If the add-on supports profiles it MUST store
`id`, `name`, `basePrompt`, `structuredOutput` and `updatedAt` per profile, set `updatedAt = Date.now()` on every edit,
write a `profileDeletion` when the user deletes one, and never sync the profile with id `default`.
The built-in profile ids listed in 4.5 may be present in files without being defined by the add-on: show them by name
and prompt as read, and keep them when the add-on writes its own file (otherwise the add-on would simply not publish them,
which is also allowed).

## 6. Entry identity: the key

Two entries (of two devices) are **the same entry** if and only if their **keys** are equal. The key is computed from
the link or the text with exactly these rules. A different result only creates a duplicate entry (visible, harmless,
the user can delete one), but the rules should be followed exactly.

### 6.1 `historyEntryKey(sourceLink, sourceText)`

1. `link = trim(sourceLink)`. If it is not empty: the key is `canonicalLinkKey(link)` (6.2); `sourceText` is ignored.
2. Otherwise `text = trim(sourceText)`. If it is not empty: the key is `"text:" + first 32 hex characters of SHA-256(UTF-8(text))`.
3. Otherwise there is **no key**: the entry is not synced (never write it).

`trim` removes white space at both ends.

### 6.2 `canonicalLinkKey(link)`

1. If `youtubeVideoId(link)` (6.3) is not null: the key is `"video:yt:" + id`.
2. Otherwise `"link:" + normalizedWebLink(link)` (below).

**`normalizedWebLink(link)`**

1. If the link (lower-cased) does not start with `http://` or `https://`, return it **unchanged** (case kept).
   Example: `content://docs/Report.PDF` stays.
2. Parse it as a URI (RFC 3986; the phone uses `java.net.URI`). If it cannot be parsed or has no host, return it unchanged.
3. Build `"https://" + host + port + path + query`:
   - `host`: lower-cased; remove a leading `www.`, then a leading `m.`;
   - `port`: `":" + number` if the link has one (kept as written, even `:443`), else nothing;
   - `path`: the **raw** path (no decoding, case kept) with all trailing `/` removed;
   - `query`: the raw query split at `&`; drop empty pieces and every parameter whose name (text before the first `=`,
     lower-cased) starts with `utm_` or is one of `si`, `fbclid`, `gclid`, `feature`, `igshid`; join the rest with `&`
     in the original order; if nothing is left, no `?` at all;
   - the fragment (`#…`) and any user info are dropped.

BiliBili has no special rule: `https://www.bilibili.com/video/BV1xx?p=2` becomes `link:https://bilibili.com/video/BV1xx?p=2`
(note: `b23.tv` short links are different keys from full links).

### 6.3 `youtubeVideoId(link)`

1. Trim; if empty → null. If the text does not contain `://`, put `https://` in front.
2. Parse as a URI; if it fails or has no host → null. `host` = lower-case host. `segments` = the **decoded** path split at `/`, empty pieces removed.
3. If `host == "youtu.be"`: the candidate is `segments[0]`.
4. If `host == "youtube.com"` or the host ends with `.youtube.com` (`www.`, `m.`, `music.`):
   - `segments[0] == "watch"`: the value of the **first** query parameter that starts with `v=` (case-sensitive, raw);
   - `segments[0]` is `shorts`, `embed`, `live` or `v`: `segments[1]`.
5. The candidate must match `^[A-Za-z0-9_-]{11}$`, otherwise null.

### 6.4 Content fingerprint (optional field)

`sourceFingerprint` = the first 16 hexadecimal characters of `SHA-256(UTF-8(text))` of the **extracted source text**
(the transcript, the article text), **not trimmed**. It is only a hint that the source changed. `null` is allowed.
Example: the fingerprint of `abc` is `ba7816bf8f01cfea`.

### 6.5 Variant key (identifies one summary of an entry, used by single-summary tombstones)

`variantKey(result) = (profileId ?? "default") + "|" + (language ?? "") + "|" + length`,
for example `quick_brief|fr|SHORT` or `default||MEDIUM`.

### 6.6 Old tombstone keys

A tombstone written by an old phone may name an entry as `link:<the link as it was>`. Before using a tombstone key
**recompute** it: if it starts with `link:`, the key is `canonicalLinkKey(rest of the key)`; otherwise it is unchanged.
(`canonicalEntryKey` in the reference code.)

### 6.7 Where JavaScript and Java differ (read this)

The phone uses `java.net.URI`; the reference code re-implements the parts that matter with the RFC 3986 grammar
(`parseUri`). **Do not use `new URL(...)` to normalize**: it percent-encodes and rewrites paths (dot segments, spaces,
non-ASCII), lower-cases differently and would give other keys than the phone. Known differences that remain for
exotic input, and what happens: a link with a space, a quote, a backslash or an unusual percent sequence is rejected
by `java.net.URI`: the phone then keeps the link **unchanged**; the reference does the same (`parseUri` returns null). A host with non-ASCII letters or
an underscore is not a valid "server" host for `java.net.URI`: the phone keeps the link unchanged; the reference too.
Lone UTF-16 surrogates are encoded differently by `TextEncoder` (U+FFFD) and Java (`?`): only the key of a text
with broken surrogates differs. In all such cases the worst outcome is **two entries for one page**.
`trim` also differs slightly (JavaScript trims the byte order mark U+FEFF, Java does not).


## 7. The checksum (`end.digest`)

`digest` = lowercase hexadecimal **SHA-256** of the UTF-8 bytes of the following text:

```
<deviceId> "\n" <deviceName> "\n"
then, for every body line in file order (every line between the header and the footer):
<the exact text of the line> "\n"
```

- The header line, `writtenAt` and the footer line are **not** covered. Because `writtenAt` is not covered, a file whose content
  has not changed keeps the same footer: this is how a device finds out that it **does not have to rewrite its file**
  (section 9, step 8).
- The digest covers the **exact text** of each line as written (the phone digests the lines as it reads them). So the writer
  can serialize JSON any way it likes (`JSON.stringify` is fine) as long as it digests exactly the strings it writes.
- Every non-blank line between header and footer counts, including lines of a kind the reader does not know.
- Readers split lines at `\n`, `\r\n` or `\r` and re-add `\n` for the digest, so a file that went through CRLF conversion still verifies.
- An **empty** digest (`""`) is accepted by the phone and skips the check, but the counts are still checked. Always write the real digest.
- Because the digest depends on the line **order**, writers MUST emit the lines in a **deterministic order**: entries sorted
  by entry key, tombstones sorted by (`entryKey`, `variantKey`), profiles and profile tombstones sorted by `id` (UTF-16 order).
  Otherwise an unchanged History produces a different footer at every sync and the file is rewritten (and uploaded) each time.
  Questions come after the profile tombstones: `question` lines sorted by (`entryKey`, `askedAt`, `id`), then `questionDeletion` lines sorted by `id`.

## 8. Merging

Let **local** be the entries of this device, **remotes** the entries read from the other devices' files (entries the
reader could not understand are dropped first), and **tombstones** the deletions of this device plus all deletions read from
the other files. **Local must hold at most one record per key** (fold duplicates first, 11.5). Every entry has a **key** (section 6); entries without a key are ignored by the merge (they stay on the
device that has them and are not written to any file).

1. **Tombstone cut-offs.** Re-compute every tombstone's `entryKey` with `canonicalEntryKey` (6.6). For `variantKey == ""`
   the cut-off is per entry, otherwise per (entry, variant). If several tombstones have the same target keep the **largest `deletedAt`**.
2. **Group** local and remote entries by key. Process the keys in sorted order (the order does not change the outcome).
3. For one key, take **all results of all copies** (local copies first). A result **survives** if
   `result.createdOn > max(entry cut-off, variant cut-off)` (cut-offs missing = minus infinity). That is the whole deletion rule:
   a tombstone removes what was made **at or before** it; a newer summary survives and brings the entry back.
4. **No survivor:** the entry is removed from this device (if it had it) and counted as "removed".
5. **Newest survivor** = the maximum of the survivors by this **ordered list of keys** (the first difference decides):
   1. `createdOn` (larger is newer);
   2. has `model` (non-null beats null);
   3. has `profileId`;
   4. has `provider`;
   5. `summary` text (string comparison by UTF-16 code units);
   6. `provider` (`null` counts as `""`);
   7. `model`;
   8. `overview`;
   9. `keyPoints` joined with the character U+0000 between items;
   10. `tags` joined the same way;
   11. `profileName`;
   12. `sourceFingerprint`.
   If two results are equal in all twelve, the **first one in the order local copies, then remotes in file-name order** is taken
   (the difference between such results is only their `length`/`language`; it does not matter which one).
6. **The merged entry has exactly one result: that newest survivor.** Its other fields:
   - `length` = the newest result's `length`;
   - `createdOn` = the **largest** `createdOn` of all copies;
   - `type`, `subtype`, `sourceLink`, `sourceText` and `title`, `author` come from the **copy that holds the newest result**
     (the local copy if both hold it); a blank `title` or `author` is filled from any other copy that has one;
   - **pin:** take the copy with the largest `pinnedAt`; on equal `pinnedAt` a pinned copy wins over an unpinned one;
     `pinned` and `pinnedAt` come from that copy.
7. **Added** = a merged entry for which this device had no copy.

Properties you can rely on (and the tests check): the outcome does **not** depend on the order of the remote files, and merging
the result again with the same inputs changes nothing. Three devices that exchange their files in any order end with the same History.

**Profiles** (`mergeProfiles` in the reference code):
1. A deletion counts only if it is **at most 365 days old**; per profile id keep the largest `deletedAt`.
2. Per profile id (ignoring the id `default`), the **winner** is the copy with the larger `updatedAt`; ties are decided by
   `name`, then `basePrompt`, then `structuredOutput` (false < true) so that every device chooses the same one.
3. A winner is removed if there is a deletion with `deletedAt >= winner.updatedAt`; a later edit keeps it.
4. Profiles already on this device keep their place; new ones come after, ordered by `updatedAt`, then `id`.
5. A deletion record is kept only while no later edit has overtaken it.

**Merging questions** (`mergeQuestions` in the reference code). Run it **after** `mergeHistory`, with the same tombstones and the set of
entry keys the device has after that merge:
1. **Union by `id`** of the local questions and all questions read from the other files (re-compute every `entryKey` with `canonicalEntryKey`).
   If two copies of one id differ (they should not), the one with the larger `askedAt` wins, then the larger `answer` (UTF-16 order), then the
   remaining fields in the order of `compareQuestions`, so that every device picks the same copy.
2. **Question deletions:** union of this device's and all files' `questionDeletion` lines; per `id` keep the largest `deletedAt`; forget those older than
   365 days. A question that has a deletion is removed, whatever its `askedAt`: a question cannot be edited, so a deletion is final.
3. **Entry tombstones** (`variantKey ""`, section 8 step 1) also remove every question of that `entryKey` whose `askedAt` is **at or before** the
   cut-off; a question asked later survives, like a newer summary. Tombstones with a `variantKey` do not touch questions.
4. A question whose entry this device does not have (and no tombstone removed it) is **kept and written, but not shown**: its entry may arrive
   later. It is dropped when it is older than 365 days (by `askedAt`) and its entry still has not arrived.
5. The outcome does not depend on the order of the remote files, and merging it again changes nothing.
The device writes **every question it holds** (its own and those it read) and every question deletion of the last 365 days, so the questions of a
device survive when that device is forgotten. A device that wants to forget its questions deletes them one by one (4.9), or deletes the entry (8).

**Restore (phones only).** When the user restores a snapshot, the phone deletes all its current questions with question deletions at the restore
time and writes the snapshot's questions again with **new ids** and an `askedAt` after the restore time (in their old order), together with the entry
tombstones the restore already writes. A new id means an older deletion of the old id cannot remove a restored question. An add-on does not write
snapshots and needs nothing special: it reads these lines like any others.

**Tombstones the add-on stores.** The add-on SHOULD keep every tombstone it reads (union, largest `deletedAt` per target,
dropping those older than 365 days) and write all of them in its own file. The phones write only their own tombstones, but
their merge also uses the ones it reads, so repeating them is harmless and it keeps a deletion alive when the device that made
it is forgotten and its file is deleted.

## 9. The sync cycle (what the add-on does, step by step)

Run it at browser start, 60 seconds after a local change (debounce: a new change restarts the timer), every 15 minutes, and
on "Sync now". **Run at most one sync at a time** (a second request waits or is dropped). Give up a sync that has not finished
after 4 minutes (the phone does the same) and show the error.

1. **Folder access.** Get the saved folder handle; if `queryPermission({mode:"readwrite"}) !== "granted"` stop and show
   "Allow folder access" (section 10). Do not change anything.
2. **List** the files of the folder (only files, not sub-folders). Keep the names that match `history-.+\.json`.
3. **Read** every one except your own file name, in name order:
   - name must match `history-([A-Za-z0-9]+)\.json` exactly, else it is a **copy**: skip, remember a notice;
   - read the text, `decodeSyncFile(text)`: `invalid` → skip, notice "unreadable file" (it is probably half-written; the next sync reads it again);
     `tooNew` → skip, notice "update the add-on"; `ok` → check that `file.deviceId` equals the id in the file name, else skip as a copy;
   - if `file.writtenAt` is more than 10 minutes after `Date.now()`, remember a notice "the clock of <deviceName> is ahead" (do not reject the file);
   - collect its entries (drop those marked `unreadable`), tombstones, profiles, questions and question deletions. Compute `key` for every entry (`historyEntryKey`).
   - If **reading fails** (an I/O error, permission lost): **stop, change nothing**, report the error.
   - Reading a file that Google Drive for desktop has not downloaded yet may take a while; show progress, honor the 4-minute limit.
4. **Tombstones:** union of the stored tombstones and the ones just read; drop stored ones older than 365 days.
5. **Consolidate, then merge** (entries, then questions). First fold local records that share one key (11.5, `consolidateLocalDuplicates`; `mergeHistory` would silently drop the local-only data of all but the first), then `mergeHistory(oneRecordPerKey, remoteEntryLists, tombstones)` (section 8).
6. **Apply** the merged entries to the local store in **one transaction** (replace the entries of the affected keys, delete removed ones),
   and the merged profiles. The add-on's own older local summaries (5.1) are not touched. Then merge the questions with `mergeQuestions`
   (section 8) using the merged entry keys, and store the result (replace the questions, record the question deletions).
7. **Build own file:** all entries that have a key (merged, including the read-only types, 5.3), all tombstones, all profiles, all questions and the
   question deletions of the last 365 days.
   Lines in the deterministic order of section 7. `deviceId`/`deviceName` from the device settings, `writtenAt = Date.now()`.
8. **Rewrite only when needed:** read the footer of your current file (`readFooter`); if the new footer (counts and digest) is
   identical, **do not write** (a sync without changes writes nothing and uploads nothing). Otherwise write the whole file in
   one go (section 10.4).
9. Store the result (time, counts, notices, error) for the UI. After an error keep trying at the next trigger; after 3 failures in a
   row or a day without success tell the user (the phone does).

**Never** (also not "to repair" something): write or delete another device's file, write or delete snapshot files, delete any file,
write into another folder, or change a file name.

## 10. Reaching the folder from a Chrome extension (Manifest V3)

The choice made with the owner: no Google account permission, the add-on works with a **local folder** that Google Drive for
desktop keeps in sync (Windows `G:\My Drive\…`, macOS `~/Library/CloudStorage/GoogleDrive-<account>/My Drive/…`).

### 10.1 Choosing the folder (once)
- The user opens the add-on's **options page** (or another extension page) and presses "Choose sync folder"; the page calls
  `window.showDirectoryPicker({ id: "utubesummary-sync", mode: "readwrite" })`. This needs a **user click**, and it cannot be
  done from the service worker.
- The user MUST pick **the same Drive folder that the phone syncs with** (the folder the phone chose as its sync folder).
  The add-on SHOULD show the first files it finds (`history-*.json`) so the user can see that it is the right one, and warn if the folder
  contains none and the user did not expect it.
- Save the returned `FileSystemDirectoryHandle` in **IndexedDB** (handles can be stored there; `chrome.storage` cannot hold them).

### 10.2 Permission after a restart
- On every start: `handle.queryPermission({mode:"readwrite"})`. If it is `"granted"` sync normally. If `"prompt"` the add-on MUST
  show a clear **"Allow folder access"** button; its click handler calls `handle.requestPermission({mode:"readwrite"})`
  (needs a user click). In recent Chrome versions (122 and later) the prompt offers "Allow on every visit", which keeps the permission
  across restarts; tell the user to choose it.
- While the permission is not granted the add-on does not sync, keeps working locally, and keeps the "Allow folder access" state visible
  (badge or banner). It must not fail silently.
- If the folder no longer exists or the handle throws `NotFoundError`/`NotAllowedError`: show "Choose the sync folder again".

### 10.3 Where the sync code runs and when
- Triggers: `chrome.runtime.onStartup` and `onInstalled`; `chrome.alarms` for the 15-minute period (`periodInMinutes: 15`) and for the
  60-second debounce (`delayInMinutes: 1`; the minimum is 30 seconds); a button on the options page / popup.
- A service worker can read a stored handle and, **if the permission is already granted**, read and write files; it cannot show a
  permission prompt. This must be **tested on the target Chrome version** (it is not verified in this document). If the service worker
  cannot access the files, run the sync in an extension page (the options page while it is open) or in an offscreen document
  (`chrome.offscreen`), and say so in the UI ("sync runs while the add-on page is open").
- The sync code must be re-entrant after the worker is stopped in the middle: it holds nothing between steps except the local store
  (steps 5 and 6 are one transaction; the file is written last).

### 10.4 Reading and writing files
```js
// read
const handle = await dir.getFileHandle(name);           // dir = the FileSystemDirectoryHandle
const text = await (await handle.getFile()).text();     // UTF-8
// write the own file (create it if missing)
const out = await (await dir.getFileHandle(ownName, { create: true })).createWritable({ keepExistingData: false });
await out.write(text);
await out.close();                                       // Chrome swaps the new content in when the stream is closed
```
`createWritable()` writes into a temporary file and replaces the target when `close()` succeeds; if the page closes or the write
fails before `close()` the old file stays. So the phones never see a half-written file from the add-on. (If an exception happens,
call `out.abort()`.) Write **once** per sync, never in small appends.

### 10.5 Google Drive for desktop: things to know
- **Stream** mode (the default) lists all files but downloads a file when it is first read: the first read can be slow or fail while
  offline; **Mirror** mode keeps everything on disk. Either works; show "waiting for Drive" instead of an error when a read takes long.
- A change made on the phone appears on the PC after the upload and the download, usually within seconds to a few minutes. A change
  made by the add-on is uploaded by Drive for desktop in the background; the user's other devices see it later. That is normal; do not poll faster than every 15 minutes except the 60-second debounce.
- When two devices write the same file name at the same time, Drive may create `history-<id> (1).json`: it is a copy by the
  name rule of section 3 and is ignored. Do not rename or delete such files.
- Do not move the sync folder or rename files. Do not put other files in it.
- Any program on the PC can read this local folder; the file contains summaries and profile prompts in plain text (also summaries of
  articles, documents and pasted text made on the phones). The add-on gets no Google permission at all.

## 11. Storing the add-on's own data

The add-on has no JSON format today and stores its summaries only in browser local storage. To comply with this protocol it MUST be
able to **hold records in the sync shape**. This is a requirement on the content of the data, not on the technology; this section is a
recommendation that fits the rules above.

### 11.1 Recommended stores (IndexedDB; add the `unlimitedStorage` permission, `chrome.storage.local` has a 10 MB limit)

| Store | Key | Value |
|---|---|---|
| `entries` | `key` (the entry key, 6.1) | the entry exactly in the shape of 4.2 (with its one result), plus local fields: `localId`, `dirty`, and optionally `localResults` (older summaries kept only on this device), `readOnly` |
| `tombstones` | `[entryKey, variantKey]` | `{entryKey, variantKey, deletedAt}` (largest `deletedAt` wins) |
| `profiles` | `id` | `{id, name, basePrompt, structuredOutput, updatedAt}` |
| `profileTombstones` | `id` | `{id, deletedAt}` |
| `questions` | `id` | the question exactly in the shape of 4.8; **non-unique index on `entryKey`** (to show an entry's conversation) |
| `questionTombstones` | `id` | `{id, entryKey, deletedAt}` (largest `deletedAt` wins) |
| `meta` | name | `deviceId`, `deviceName`, `folderHandle`, `lastFooter` (counts + digest of the file as last written), `lastSync` (time, error, notices), `failures` |

The add-on MAY keep its own extra fields (they stay out of the file; the writer builds each line from the known fields only).

**Separate stores are a recommendation, not a rule.** The add-on MAY instead **extend its existing History records** with the sync fields, provided that: the change is **additive** (no existing field is renamed, retyped or dropped, so a rollback still works); the storage version is raised only after the backup export and the dry run (brief, milestone 1); there is a **non-unique index on the key** (the key is derived data: computed from `sourceLink`/`sourceText`, recomputed whenever either changes and re-verified for all records at start; the existing local id stays the identity of a record); and tombstones, profiles, profile tombstones and the device `meta` get **their own stores** (they do not belong to an entry).

### 11.2 Rules for records
- A record **must have a key** to be synced: the add-on needs a source link (page or video link) or the text itself. Records without
  either stay local and are not shown as "synced".
- `createdOn` and result `createdOn` are integer milliseconds; `type`/`length` are the exact upper-case names; arrays are arrays.
- When the user changes something that should travel (a new summary, a pin, a delete), write the change **and** the tombstone or `pinnedAt`
  in the same transaction, then schedule a sync in 60 seconds.

### 11.3 Migrating the summaries that exist today (browser local storage)
Do this **once**, in a transaction, before the first sync, and keep the old data until the user confirms it works:
1. For each stored summary find or build: `sourceLink` (the page or video address), `title`, `author` (channel; `""` if unknown), the summary text,
   the creation time. A summary **without a link** needs the original text (use `type: "TEXT"` with `sourceText`); a summary with neither
   cannot be synced and stays local.
2. `type`: `VIDEO` with `subtype` `YOUTUBE` if the link is a YouTube link (6.3 returns an id), `BILIBILI` for BiliBili; `ARTICLE` for other web pages; `TEXT` for pasted text.
3. `length`: the stored length option if it has one, otherwise `NONE`. `language`: the stored one or `null`. `provider`/`model`: the stored ones or `null`.
4. `createdOn`: **the real time the summary was made.** If it is not known use `0` ("unknown, old"); **never use the time of the migration**,
   because newer wins: a migration stamp would make an old summary beat a newer summary written by a phone.
5. If several summaries exist for one source, the entry gets the **newest**; keep the others in `localResults`.
6. Compute the key (6.1) for every record; two old summaries with the same key become one entry (the newest).

### 11.4 What the interface must show
- A type label (video, article, document, text) and the read-only state of document and image entries (5.3); pinned entries first.
- The sync state: folder chosen / "Allow folder access", last sync time, the last error, notices (an unreadable file, a copy, a clock ahead).
- A "Sync now" button and a way to choose the folder again. No setting that writes into the folder other than its own file.


### 11.5 Several local records with one key (fold them, lose nothing)

The protocol knows **one entry per key** (5.1, 8). An add-on that kept several records for one video or page (two summaries, two
link forms of one video) MUST fold them into one record **before every merge**; `mergeHistory` expects at most one local record per key and
silently loses the local-only data of all but the first (checked). `consolidateLocalDuplicates` in the reference code does it:

1. Group the local records by key. Records without a key are never grouped.
2. The **survivor** is the record that holds the **newest result** (`compareResults`); on a tie the one created first, then the smaller local id.
3. The survivor keeps that result as its shown (and synced) result. **Every other result of every record** (also the ones in `localResults`) becomes an **older
   version** in the survivor's `localResults`: kept on this device only, never written to the file, newest first, no duplicates.
4. The pin follows the protocol rule (latest `pinnedAt`, a pin wins a tie); a blank title or author is filled from another record; fields only the add-on
   knows are copied where the survivor has none; `createdOn` is the largest.
5. The absorbed records are deleted **in the same transaction**; the survivor keeps their ids in `mergedFrom` and the function returns `{from, into}` aliases,
   so anything that still holds an old local id can be resolved.
6. **No tombstone** for an absorbed record: folding is not deleting. A tombstone is written only when the **user** deletes; deleting the folded entry deletes all
   its older versions too (the interface must say so).
7. Fold at three places: in the **migration** (show the counts in the dry run and let the owner confirm), when the user makes a **new summary** (a link whose key
   already exists updates that entry instead of creating a second record), and defensively before **every sync**. The function is idempotent.

## 12. Reference code (JavaScript)

Plain ES module, no dependencies, works in a browser, a service worker and Node 20+ (Web Crypto). It implements:
`sha256Hex`, `contentFingerprint`, `parseUri`, `youtubeVideoId`, `canonicalLinkKey`, `historyEntryKey`, `canonicalEntryKey`, `variantKey`,
`toSyncEntry`/`toSyncResult`/`toSyncQuestion`/`toSyncQuestionDeletion` (strict writer-side validation), `encodeSyncFile` (deterministic order, footer, checksum),
`readFooter`, `decodeSyncFile` (every rule of 4.7, also the legacy format 1), `compareResults`, `consolidateLocalDuplicates` (11.5), `mergeHistory`, `mergeProfiles`,
`compareQuestions` and `mergeQuestions`.
It is the file that was run against all vectors of section 13. Copy it as it is into the add-on (for example `sync/utubesummary-sync.mjs`).

How the pieces fit (the entries passed to `mergeHistory` need a `key`):

```js
import * as S from "./utubesummary-sync.mjs";

// local entries: add the key once when the record is stored
entry.key = await S.historyEntryKey(entry.sourceLink, entry.sourceText);

// reading another device's file
const r = await S.decodeSyncFile(text);
if (r.status === "ok") {
  const entries = [];
  for (const e of r.file.entries.filter((e) => !e.unreadable)) entries.push({ ...e, key: await S.historyEntryKey(e.sourceLink, e.sourceText) });
  // r.file.deletions, r.file.profiles, r.file.profileDeletions, r.file.questions, r.file.questionDeletions, r.file.deviceId, r.file.writtenAt ...
}

// merging: first make sure there is at most one local record per key (11.5), then merge
const { entries: oneEach, aliases } = S.consolidateLocalDuplicates(localEntries);
const { entries: merged, added, removed } = S.mergeHistory(oneEach, remoteEntryLists, allTombstones);
// then the questions, with the keys of the merged entries
const presentKeys = new Set(merged.filter((e) => e.key).map((e) => e.key));
const { questions, deletions: questionDeletions } = S.mergeQuestions(localQuestions, remoteQuestionLists, allQuestionDeletions, allTombstones, presentKeys, Date.now());

// writing the own file (entries sorted by key, only those with a key)
const { text: fileText, footer } = await S.encodeSyncFile({
  deviceId, deviceName, writtenAt: Date.now(),
  entries: merged.filter((e) => e.key).sort((a, b) => (a.key < b.key ? -1 : a.key > b.key ? 1 : 0)),
  deletions: tombstones, profiles, profileDeletions, questions, questionDeletions,
});
// write only if the footer differs from S.readFooter(currentOwnFileText)
```

```js
// utubesummary-sync.mjs: reference implementation of sync format 2 (plain ES module, no dependencies).
// Needs a browser or Node 20+ (Web Crypto: globalThis.crypto.subtle, TextEncoder).

export const FORMAT = 2;
export const APP = "utubesummary";
export const DEFAULT_PROFILE_ID = "default";
export const TOMBSTONE_RETENTION_MS = 365 * 24 * 60 * 60 * 1000;
export const TYPES = ["VIDEO", "ARTICLE", "DOCUMENT", "TEXT"];
export const SUBTYPES = ["YOUTUBE", "BILIBILI"];
export const LENGTHS = ["SHORT", "MEDIUM", "LONG", "NONE"];

// ---------------------------------------------------------------------------------------------
// Hashing
// ---------------------------------------------------------------------------------------------

/** Lowercase hex SHA-256 of the UTF-8 bytes of `text`. */
export async function sha256Hex(text) {
  const bytes = new TextEncoder().encode(text);
  const hash = new Uint8Array(await crypto.subtle.digest("SHA-256", bytes));
  return Array.from(hash, (b) => b.toString(16).padStart(2, "0")).join("");
}

/** First 16 hex characters of the SHA-256 of an extracted text (NOT trimmed). Stored as `sourceFingerprint`. */
export async function contentFingerprint(text) {
  return (await sha256Hex(text)).slice(0, 16);
}

// ---------------------------------------------------------------------------------------------
// Links: the same rules as java.net.URI in the phone app (see the spec, section 6)
// ---------------------------------------------------------------------------------------------

// RFC 3986, appendix B.
const URI_PARTS = /^(?:([^:/?#]+):)?(?:\/\/([^/?#]*))?([^?#]*)(?:\?([^#]*))?(?:#(.*))?$/s;
const HOSTNAME = /^(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)*\.?$/;
const IPV6 = /^\[[0-9A-Fa-f:.]+\]$/;
const SERVER_AUTHORITY = /^(?:[^@]*@)?(\[[^\]]*\]|[^:@]*)(?::(\d*))?$/;

/**
 * Parses `text` like java.net.URI and returns { scheme, host, port, rawPath, path, rawQuery } or null where
 * java.net.URI would throw. `host` is null when the authority is not a valid server (java returns null too).
 * Best effort for exotic input (see the spec): a mismatch can only create a duplicate entry.
 */
export function parseUri(text) {
  // Characters that java.net.URI rejects: controls, space, " < > \ ^ ` { | }, and a % that is not %XX.
  if (/[\u0000- \u007f"<>\\^`{|}]/.test(text)) return null;
  if (/%(?![0-9A-Fa-f]{2})/.test(text)) return null;
  const m = URI_PARTS.exec(text);
  if (!m) return null;
  const [, scheme, authority, rawPath, rawQuery] = m;
  if (/[\[\]]/.test(text.replace(/^[^/?#]*:\/\/[^/?#]*/, ""))) return null; // [ ] only inside the host
  let host = null;
  let port = -1;
  if (authority !== undefined && authority !== "") {
    const server = SERVER_AUTHORITY.exec(authority);
    if (server && (HOSTNAME.test(server[1]) || IPV6.test(server[1]))) {
      host = server[1];
      if (server[2]) port = Number(server[2]);
    }
  }
  let path = rawPath;
  try {
    path = decodeURIComponent(rawPath);
  } catch {
    /* keep raw */
  }
  return { scheme, host, port, rawPath, path, rawQuery: rawQuery ?? "" };
}

const VIDEO_ID = /^[A-Za-z0-9_-]{11}$/;

/** The 11-character YouTube video id of a link, or null. */
export function youtubeVideoId(link) {
  const raw = (link ?? "").trim();
  if (raw === "") return null;
  const uri = parseUri(raw.includes("://") ? raw : "https://" + raw);
  if (!uri || uri.host === null) return null;
  const host = uri.host.toLowerCase();
  const segments = uri.path.split("/").filter((s) => s !== "");
  let candidate = null;
  if (host === "youtu.be") {
    candidate = segments[0] ?? null;
  } else if (host === "youtube.com" || host.endsWith(".youtube.com")) {
    if (segments[0] === "watch") {
      const v = uri.rawQuery.split("&").find((p) => p.startsWith("v="));
      candidate = v === undefined ? null : v.slice(2);
    } else if (["shorts", "embed", "live", "v"].includes(segments[0])) {
      candidate = segments[1] ?? null;
    }
  }
  return candidate !== null && VIDEO_ID.test(candidate) ? candidate : null;
}

const TRACKING_PARAMETERS = new Set(["si", "fbclid", "gclid", "feature", "igshid"]);

function normalizedWebLink(link) {
  const lower = link.toLowerCase();
  if (!lower.startsWith("http://") && !lower.startsWith("https://")) return link;
  const uri = parseUri(link);
  if (!uri || uri.host === null) return link;
  let host = uri.host.toLowerCase();
  if (host.startsWith("www.")) host = host.slice(4);
  if (host.startsWith("m.")) host = host.slice(2);
  const port = uri.port !== -1 ? ":" + uri.port : "";
  const path = uri.rawPath.replace(/\/+$/, "");
  const query = uri.rawQuery
    .split("&")
    .filter((p) => p !== "")
    .filter((p) => {
      const name = p.split("=")[0].toLowerCase();
      return !(name.startsWith("utm_") || TRACKING_PARAMETERS.has(name));
    })
    .join("&");
  return "https://" + host + port + path + (query !== "" ? "?" + query : "");
}

/** `video:yt:<id>` for a YouTube link, otherwise `link:<normalized link>`. */
export function canonicalLinkKey(link) {
  const id = youtubeVideoId(link);
  return id !== null ? "video:yt:" + id : "link:" + normalizedWebLink(link);
}

/** The key that identifies an entry on every device, or null (the entry is never synced). */
export async function historyEntryKey(sourceLink, sourceText) {
  const link = (sourceLink ?? "").trim();
  if (link !== "") return canonicalLinkKey(link);
  const text = (sourceText ?? "").trim();
  if (text !== "") return "text:" + (await sha256Hex(text)).slice(0, 32);
  return null;
}

/** A tombstone written by an older app names the entry by its link as it was: read it as it is today. */
export function canonicalEntryKey(key) {
  return key.startsWith("link:") ? canonicalLinkKey(key.slice(5)) : key;
}

/** Identifies one summary of an entry: profile, language, length. */
export function variantKey(result) {
  return `${result.profileId ?? DEFAULT_PROFILE_ID}|${result.language ?? ""}|${result.length}`;
}

// ---------------------------------------------------------------------------------------------
// Writing and reading a file (format 2, JSON Lines)
// ---------------------------------------------------------------------------------------------

const isInt = (v) => Number.isSafeInteger(v);
const isStr = (v) => typeof v === "string";
const isStrOrNull = (v) => v === null || isStr(v);
const isStrList = (v) => Array.isArray(v) && v.every(isStr);

function fail(what) {
  throw new Error("Invalid sync data: " + what);
}

/** Builds the exact object the phone expects for an entry; throws when something would make the file unreadable. */
export function toSyncEntry(e) {
  const out = {
    title: e.title,
    author: e.author ?? "",
    createdOn: e.createdOn ?? 0,
    type: e.type,
    subtype: e.subtype ?? null,
    sourceLink: e.sourceLink ?? null,
    sourceText: e.sourceText ?? null,
    length: e.length,
    pinned: e.pinned ?? false,
    pinnedAt: e.pinnedAt ?? 0,
    results: (e.results ?? []).map(toSyncResult),
  };
  if (!isStr(out.title) || !isStr(out.author)) fail("title and author must be strings");
  if (!isInt(out.createdOn) || !isInt(out.pinnedAt)) fail("times must be integers (milliseconds)");
  if (!TYPES.includes(out.type)) fail("type " + out.type);
  if (out.subtype !== null && !SUBTYPES.includes(out.subtype)) fail("subtype " + out.subtype);
  if (!isStrOrNull(out.sourceLink) || !isStrOrNull(out.sourceText)) fail("sourceLink/sourceText");
  if (!LENGTHS.includes(out.length)) fail("length " + out.length);
  if (typeof out.pinned !== "boolean") fail("pinned must be boolean");
  if (out.results.length === 0) fail("an entry needs at least one result");
  return out;
}

export function toSyncResult(r) {
  const out = {
    length: r.length,
    summary: r.summary,
    provider: r.provider ?? null,
    model: r.model ?? null,
    overview: r.overview ?? null,
    keyPoints: r.keyPoints ?? [],
    tags: r.tags ?? [],
    profileId: r.profileId ?? null,
    profileName: r.profileName ?? null,
    language: r.language ?? null,
    createdOn: r.createdOn ?? 0,
    sourceFingerprint: r.sourceFingerprint ?? null,
  };
  if (!LENGTHS.includes(out.length)) fail("result length " + out.length);
  if (!isStr(out.summary)) fail("summary must be a string");
  for (const k of ["provider", "model", "overview", "profileId", "profileName", "language", "sourceFingerprint"]) {
    if (!isStrOrNull(out[k])) fail("result." + k);
  }
  if (!isStrList(out.keyPoints) || !isStrList(out.tags)) fail("keyPoints/tags must be string arrays");
  if (!isInt(out.createdOn)) fail("result.createdOn must be an integer");
  return out;
}

const toSyncDeletion = (d) => ({ entryKey: d.entryKey, variantKey: d.variantKey ?? "", deletedAt: d.deletedAt });
const toSyncProfile = (p) => ({
  id: p.id,
  name: p.name ?? "",
  basePrompt: p.basePrompt ?? "",
  structuredOutput: p.structuredOutput ?? false,
  updatedAt: p.updatedAt ?? 0,
});
const toSyncProfileDeletion = (d) => ({ id: d.id, deletedAt: d.deletedAt });

/** The exact object for a kept question (4.8); throws when something would make the file unreadable. */
export function toSyncQuestion(q) {
  const out = {
    id: q.id,
    entryKey: q.entryKey,
    question: q.question,
    answer: q.answer,
    askedAt: q.askedAt,
    provider: q.provider ?? null,
    model: q.model ?? null,
    fromSummary: q.fromSummary ?? false,
    shortened: q.shortened ?? false,
    textCut: q.textCut ?? false,
  };
  if (!isStr(out.id) || !isStr(out.entryKey) || !isStr(out.question) || !isStr(out.answer)) fail("question: id, entryKey, question and answer must be strings");
  if (!isInt(out.askedAt)) fail("question.askedAt must be an integer (milliseconds)");
  if (!isStrOrNull(out.provider) || !isStrOrNull(out.model)) fail("question.provider/model");
  if (typeof out.fromSummary !== "boolean" || typeof out.shortened !== "boolean" || typeof out.textCut !== "boolean") fail("question flags must be boolean");
  return out;
}

/** The exact object for a deleted question (4.9). */
export function toSyncQuestionDeletion(d) {
  const out = { id: d.id, entryKey: d.entryKey, deletedAt: d.deletedAt };
  if (!isStr(out.id) || !isStr(out.entryKey) || !isInt(out.deletedAt)) fail("questionDeletion: id and entryKey must be strings, deletedAt an integer");
  return out;
}

const byText = (f) => (a, b) => (f(a) < f(b) ? -1 : f(a) > f(b) ? 1 : 0);

/**
 * The whole file as text. `entries` must be sorted by entry key and must all have a key (see the spec);
 * deletions are sorted by (entryKey, variantKey), profiles and profile deletions by id, so that unchanged data
 * gives an unchanged footer. Returns { text, footer }.
 */
export async function encodeSyncFile({ deviceId, deviceName, writtenAt, entries = [], deletions = [], profiles = [], profileDeletions = [], questions = [], questionDeletions = [] }) {
  if (!/^[A-Za-z0-9]+$/.test(deviceId)) fail("device id");
  if (!isStr(deviceName) || !isInt(writtenAt)) fail("device name / writtenAt");
  const header = { app: APP, format: FORMAT, deviceId, deviceName, writtenAt };
  const body = [];
  for (const e of entries) body.push(JSON.stringify({ entry: toSyncEntry(e) }));
  for (const d of [...deletions].sort((a, b) => byText((x) => x.entryKey + "\u0000" + (x.variantKey ?? ""))(a, b))) {
    body.push(JSON.stringify({ deletion: toSyncDeletion(d) }));
  }
  for (const p of [...profiles].sort(byText((x) => x.id))) body.push(JSON.stringify({ profile: toSyncProfile(p) }));
  for (const d of [...profileDeletions].sort(byText((x) => x.id))) {
    body.push(JSON.stringify({ profileDeletion: toSyncProfileDeletion(d) }));
  }
  // Questions: by entry key, then time, then id; deletions by id (7.1, 7.2 of the order rules).
  const questionOrder = (a, b) => byText((x) => x.entryKey)(a, b) || a.askedAt - b.askedAt || byText((x) => x.id)(a, b);
  for (const q of [...questions].sort(questionOrder)) body.push(JSON.stringify({ question: toSyncQuestion(q) }));
  for (const d of [...questionDeletions].sort(byText((x) => x.id))) body.push(JSON.stringify({ questionDeletion: toSyncQuestionDeletion(d) }));
  const digest = await sha256Hex(`${deviceId}\n${deviceName}\n` + body.map((line) => line + "\n").join(""));
  const footer = {
    entries: entries.length, deletions: deletions.length, profiles: profiles.length, profileDeletions: profileDeletions.length,
    questions: questions.length, questionDeletions: questionDeletions.length, digest,
  };
  const lines = [JSON.stringify({ header }), ...body, JSON.stringify({ end: footer })];
  return { text: lines.join("\n") + "\n", footer };
}

/** The footer (last non-blank line) of a file's text, or null; used to skip rewriting an unchanged file. */
export function readFooter(text) {
  const lines = text.split(/\r\n|\n|\r/).filter((l) => l.trim() !== "");
  try {
    const last = JSON.parse(lines[lines.length - 1]);
    return last && last.end ? last.end : null;
  } catch {
    return null;
  }
}

/**
 * Reads another device's file. Returns { status: "ok", file } | { status: "tooNew", version, deviceName } |
 * { status: "invalid", reason }. Mirrors the phone: any malformed line, a missing footer or a wrong count/digest
 * makes the whole file invalid (skip it, do not merge, try again at the next sync).
 */
export async function decodeSyncFile(text) {
  const lines = text.split(/\r\n|\n|\r/);
  const nonBlank = lines.filter((l) => l.trim() !== "");
  const bad = (reason) => ({ status: "invalid", reason });
  if (nonBlank.length === 0) return bad("empty");
  let first;
  try {
    first = JSON.parse(nonBlank[0]);
  } catch {
    return decodeFormat1(text);
  }
  if (first === null || typeof first !== "object" || Array.isArray(first)) return bad("first line");
  if (!("header" in first)) return decodeFormat1(text);
  const header = first.header;
  if (!header || header.app !== APP || !isInt(header.format ?? FORMAT) || !isStr(header.deviceId) || !isStr(header.deviceName) || !isInt(header.writtenAt)) {
    return bad("header");
  }
  const format = header.format ?? FORMAT;
  if (format > FORMAT) return { status: "tooNew", version: format, deviceName: header.deviceName };

  const file = { deviceId: header.deviceId, deviceName: header.deviceName, writtenAt: header.writtenAt, entries: [], deletions: [], profiles: [], profileDeletions: [], questions: [], questionDeletions: [] };
  let digestInput = `${header.deviceId}\n${header.deviceName}\n`;
  let footer = null;
  for (const line of nonBlank.slice(1)) {
    if (footer !== null) return bad("line after the footer");
    let obj;
    try {
      obj = JSON.parse(line);
    } catch {
      return bad("line is not JSON");
    }
    if (obj === null || typeof obj !== "object" || Array.isArray(obj)) return bad("line is not an object");
    if ("end" in obj) {
      footer = obj.end;
      if (!footer || ![footer.entries, footer.deletions, footer.profiles, footer.profileDeletions, footer.questions, footer.questionDeletions].every((n) => n === undefined || isInt(n))) return bad("footer");
      continue;
    }
    digestInput += line + "\n";
    try {
      if ("entry" in obj) file.entries.push(checkEntry(obj.entry));
      if ("deletion" in obj) file.deletions.push(checkDeletion(obj.deletion));
      if ("profile" in obj) file.profiles.push(checkProfile(obj.profile));
      if ("profileDeletion" in obj) file.profileDeletions.push(checkProfileDeletion(obj.profileDeletion));
      if ("question" in obj) file.questions.push(checkQuestion(obj.question));
      if ("questionDeletion" in obj) file.questionDeletions.push(checkQuestionDeletion(obj.questionDeletion));
    } catch (e) {
      return bad(e.message);
    }
  }
  if (footer === null) return bad("no footer (a half-written file)");
  const counts = [file.entries.length, file.deletions.length, file.profiles.length, file.profileDeletions.length, file.questions.length, file.questionDeletions.length];
  const said = [footer.entries ?? 0, footer.deletions ?? 0, footer.profiles ?? 0, footer.profileDeletions ?? 0, footer.questions ?? 0, footer.questionDeletions ?? 0];
  if (counts.some((n, i) => n !== said[i])) return bad("counts differ from the footer");
  // An empty digest means "not checked" (the phone accepts it); the app itself always writes one.
  if ((footer.digest ?? "") !== "" && footer.digest !== (await sha256Hex(digestInput))) return bad("digest differs");
  return { status: "ok", file };
}

function decodeFormat1(text) {
  let obj;
  try {
    obj = JSON.parse(text);
  } catch {
    return { status: "invalid", reason: "not JSON" };
  }
  if (!obj || obj.app !== APP || !isInt(obj.format)) return { status: "invalid", reason: "format 1 header" };
  if (obj.format > FORMAT) return { status: "tooNew", version: obj.format, deviceName: obj.deviceName ?? null };
  try {
    return {
      status: "ok",
      file: {
        deviceId: obj.deviceId, deviceName: obj.deviceName, writtenAt: obj.writtenAt,
        entries: (obj.entries ?? []).map(checkEntry), deletions: (obj.deletions ?? []).map(checkDeletion),
        profiles: (obj.profiles ?? []).map(checkProfile), profileDeletions: (obj.profileDeletions ?? []).map(checkProfileDeletion),
        questions: [], questionDeletions: [],
      },
    };
  } catch (e) {
    return { status: "invalid", reason: e.message };
  }
}

// Reader-side checks: the phone fails the whole file when a required field is missing or has the wrong JSON type.
function need(cond, what) {
  if (!cond) throw new Error(what);
}
function checkEntry(e) {
  need(e && isStr(e.title) && isStr(e.type) && isStr(e.length) && Array.isArray(e.results ?? []), "entry");
  need((e.author === undefined || isStr(e.author)) && (e.createdOn === undefined || isInt(e.createdOn)), "entry fields");
  need((e.subtype ?? null) === null || isStr(e.subtype), "entry.subtype");
  need(isStrOrNull(e.sourceLink ?? null) && isStrOrNull(e.sourceText ?? null), "entry source");
  need((e.pinned === undefined || typeof e.pinned === "boolean") && (e.pinnedAt === undefined || isInt(e.pinnedAt)), "entry pin");
  const results = (e.results ?? []).map((r) => {
    need(r && isStr(r.length) && isStr(r.summary), "result");
    for (const k of ["provider", "model", "overview", "profileId", "profileName", "language", "sourceFingerprint"]) need(isStrOrNull(r[k] ?? null), "result." + k);
    need((r.keyPoints === undefined || isStrList(r.keyPoints)) && (r.tags === undefined || isStrList(r.tags)), "result lists");
    need(r.createdOn === undefined || isInt(r.createdOn), "result.createdOn");
    return {
      length: r.length, summary: r.summary, provider: r.provider ?? null, model: r.model ?? null, overview: r.overview ?? null,
      keyPoints: r.keyPoints ?? [], tags: r.tags ?? [], profileId: r.profileId ?? null, profileName: r.profileName ?? null,
      language: r.language ?? null, createdOn: r.createdOn ?? 0, sourceFingerprint: r.sourceFingerprint ?? null,
    };
  });
  // Unknown type/length: the phone skips this entry (not the file). Do the same.
  const known = TYPES.includes(e.type) && LENGTHS.includes(e.length) && results.length > 0 && results.every((r) => LENGTHS.includes(r.length));
  return {
    title: e.title, author: e.author ?? "", createdOn: e.createdOn ?? 0, type: e.type,
    subtype: SUBTYPES.includes(e.subtype) ? e.subtype : null, sourceLink: e.sourceLink ?? null, sourceText: e.sourceText ?? null,
    length: e.length, pinned: e.pinned ?? false, pinnedAt: e.pinnedAt ?? 0, results, unreadable: !known,
  };
}
function checkDeletion(d) {
  need(d && isStr(d.entryKey) && isInt(d.deletedAt) && (d.variantKey === undefined || isStr(d.variantKey)), "deletion");
  return { entryKey: d.entryKey, variantKey: d.variantKey ?? "", deletedAt: d.deletedAt };
}
function checkProfile(p) {
  need(p && isStr(p.id) && (p.name === undefined || isStr(p.name)) && (p.basePrompt === undefined || isStr(p.basePrompt)), "profile");
  need((p.structuredOutput === undefined || typeof p.structuredOutput === "boolean") && (p.updatedAt === undefined || isInt(p.updatedAt)), "profile fields");
  return toSyncProfile(p);
}
function checkProfileDeletion(d) {
  need(d && isStr(d.id) && isInt(d.deletedAt), "profileDeletion");
  return { id: d.id, deletedAt: d.deletedAt };
}
function checkQuestion(q) {
  need(q && isStr(q.id) && isStr(q.entryKey) && isStr(q.question) && isStr(q.answer) && isInt(q.askedAt), "question");
  need(isStrOrNull(q.provider ?? null) && isStrOrNull(q.model ?? null), "question.provider/model");
  for (const k of ["fromSummary", "shortened", "textCut"]) need(q[k] === undefined || typeof q[k] === "boolean", "question." + k);
  return toSyncQuestion(q);
}
function checkQuestionDeletion(d) {
  need(d && isStr(d.id) && isStr(d.entryKey) && isInt(d.deletedAt), "questionDeletion");
  return { id: d.id, entryKey: d.entryKey, deletedAt: d.deletedAt };
}

// ---------------------------------------------------------------------------------------------
// Merging
// ---------------------------------------------------------------------------------------------

const flag = (v) => (v !== null && v !== undefined ? 1 : 0);
const joined = (list) => list.join("\u0000");

/** Which of two results is newer: later time first, then the richer one, then the content (12 keys, in this order). */
export function compareResults(a, b) {
  const keys = [
    (r) => r.createdOn, (r) => flag(r.model), (r) => flag(r.profileId), (r) => flag(r.provider), (r) => r.summary,
    (r) => r.provider ?? "", (r) => r.model ?? "", (r) => r.overview ?? "", (r) => joined(r.keyPoints), (r) => joined(r.tags),
    (r) => r.profileName ?? "", (r) => r.sourceFingerprint ?? "",
  ];
  for (const key of keys) {
    const x = key(a);
    const y = key(b);
    if (x < y) return -1;
    if (x > y) return 1;
  }
  return 0;
}

const sameResult = (a, b) => JSON.stringify(toSyncResult(a)) === JSON.stringify(toSyncResult(b));

/** Result order inside one entry: oldest first (by time, then by length) as the phone lists them. */
function resultsOldestFirst(entry) {
  return [...entry.results].sort((a, b) => a.createdOn - b.createdOn || LENGTHS.indexOf(a.length) - LENGTHS.indexOf(b.length));
}

/**
 * Merges this device's entries with the entries read from the other devices' files.
 *   local:     entries of this device, each with `key` (see historyEntryKey) set; entries without a key are not synced
 *   remotes:   arrays of entries read from other devices' files (entries with `unreadable` true are dropped), each with `key`
 *   deletions: tombstones of this device plus those read from the other files: { entryKey, variantKey, deletedAt }
 * Returns { entries: the new list of this device (merged entries, plus untouched keyless ones), added, removed }.
 * Expects AT MOST ONE local record per key: call consolidateLocalDuplicates first (it is lossless; mergeHistory is not).
 * The outcome does not depend on the order of `remotes`; merging the result again changes nothing.
 */
export function mergeHistory(local, remotes, deletions) {
  const entryCut = new Map();
  const variantCut = new Map();
  for (const d of deletions) {
    const key = canonicalEntryKey(d.entryKey);
    const target = d.variantKey === "" || d.variantKey === undefined ? entryCut : variantCut;
    const k = target === entryCut ? key : key + "\u0000" + d.variantKey;
    target.set(k, Math.max(target.get(k) ?? -Infinity, d.deletedAt));
  }
  const group = (list) => {
    const map = new Map();
    for (const e of list) if (e.key) map.set(e.key, [...(map.get(e.key) ?? []), e]);
    return map;
  };
  const localBy = group(local);
  const remoteBy = group(remotes.flat());
  const out = local.filter((e) => !e.key);
  let added = 0;
  let removed = 0;
  for (const key of [...new Set([...localBy.keys(), ...remoteBy.keys()])].sort()) {
    const localEntries = localBy.get(key) ?? [];
    const every = [...localEntries, ...(remoteBy.get(key) ?? [])];
    const survivors = every.flatMap(resultsOldestFirst).filter((r) => {
      const cut = Math.max(entryCut.get(key) ?? -Infinity, variantCut.get(key + "\u0000" + variantKey(r)) ?? -Infinity);
      return r.createdOn > cut;
    });
    if (survivors.length === 0) {
      if (localEntries.length > 0) removed++;
      continue;
    }
    // maxWith keeps the first of equal results (local first).
    const newest = survivors.reduce((best, r) => (compareResults(best, r) < 0 ? r : best));
    const base = localEntries[0];
    const holders = every.filter((e) => e.results.some((r) => sameResult(r, newest)));
    const source = holders.find((e) => e === base) ?? holders[0] ?? base ?? every[0];
    const title = source.title.trim() !== "" ? source.title : every.find((e) => e.title.trim() !== "")?.title ?? "";
    const author = source.author.trim() !== "" ? source.author : every.find((e) => e.author.trim() !== "")?.author ?? "";
    // The latest pin change wins; with the same time a pin wins over an unpin.
    const pin = every.reduce((best, e) => (e.pinnedAt > best.pinnedAt || (e.pinnedAt === best.pinnedAt && e.pinned && !best.pinned) ? e : best));
    out.push({
      ...(base ?? source), key, title, author, createdOn: Math.max(...every.map((e) => e.createdOn)), length: newest.length,
      type: source.type, subtype: source.subtype, sourceLink: source.sourceLink, sourceText: source.sourceText,
      results: [newest], pinned: pin.pinned, pinnedAt: pin.pinnedAt,
    });
    if (!base) added++;
  }
  return { entries: out, added, removed };
}

const resultSignature = (r) =>
  JSON.stringify([r.length, r.summary, r.provider ?? null, r.model ?? null, r.overview ?? null, r.keyPoints ?? [], r.tags ?? [], r.profileId ?? null, r.profileName ?? null, r.language ?? null, r.createdOn ?? 0, r.sourceFingerprint ?? null]);
const newestResult = (entry) => entry.results.reduce((best, r) => (compareResults(best, r) < 0 ? r : best));
const BOOKKEEPING = new Set(["id", "results", "localResults", "mergedFrom"]);

/**
 * Folds local records that share one key into ONE record, without losing anything (protocol 11.5). Call it before
 * `mergeHistory`, which expects at most one local record per key and would drop the local-only data of the others.
 *   entries: local records, each with `key` (records without a key are left alone), `results` (the shown result) and
 *            optionally `localResults` (older results kept only on this device, same shape as results) and `id`.
 * The survivor is the record that holds the newest result (ties: created first, then the smaller id). Every other result of
 * every record becomes an older version in the survivor's `localResults` (newest first, no duplicates); the pin follows the
 * protocol rule; blank title/author are filled; fields only the add-on knows are copied where the survivor has none.
 * Returns { entries, aliases: [{ from, into }] }: the entries with one record per key, and which old ids now mean which record.
 */
export function consolidateLocalDuplicates(entries) {
  const groups = new Map();
  for (const e of entries) if (e.key) groups.set(e.key, [...(groups.get(e.key) ?? []), e]);
  const replacement = new Map();
  const absorbed = new Set();
  const aliases = [];
  for (const group of groups.values()) {
    if (group.length < 2) continue;
    const ordered = [...group].sort(
      (a, b) => compareResults(newestResult(b), newestResult(a)) || a.createdOn - b.createdOn || (String(a.id) < String(b.id) ? -1 : String(a.id) > String(b.id) ? 1 : 0),
    );
    const [survivor, ...others] = ordered;
    const shown = newestResult(survivor);
    const seen = new Set([resultSignature(shown)]);
    const older = [];
    for (const e of ordered) {
      for (const r of [...e.results, ...(e.localResults ?? [])]) {
        const signature = resultSignature(r);
        if (!seen.has(signature)) {
          seen.add(signature);
          older.push(r);
        }
      }
    }
    older.sort((a, b) => compareResults(b, a));
    const pin = group.reduce((best, e) => (e.pinnedAt > best.pinnedAt || (e.pinnedAt === best.pinnedAt && e.pinned && !best.pinned) ? e : best));
    const merged = { ...survivor, results: [shown], localResults: older, length: shown.length, pinned: pin.pinned, pinnedAt: pin.pinnedAt, createdOn: Math.max(...group.map((e) => e.createdOn)) };
    if (merged.title.trim() === "") merged.title = group.find((e) => e.title.trim() !== "")?.title ?? "";
    if (merged.author.trim() === "") merged.author = group.find((e) => e.author.trim() !== "")?.author ?? "";
    for (const e of others) {
      for (const [field, value] of Object.entries(e)) if (!BOOKKEEPING.has(field) && merged[field] === undefined) merged[field] = value;
    }
    merged.mergedFrom = [...new Set([...(survivor.mergedFrom ?? []), ...others.flatMap((e) => [e.id, ...(e.mergedFrom ?? [])])])];
    replacement.set(survivor, merged);
    for (const e of others) {
      absorbed.add(e);
      aliases.push({ from: e.id, into: survivor.id });
    }
  }
  return { entries: entries.filter((e) => !absorbed.has(e)).map((e) => replacement.get(e) ?? e), aliases };
}

const profileOrder = (a, b) =>
  a.updatedAt - b.updatedAt || (a.name < b.name ? -1 : a.name > b.name ? 1 : 0) ||
  (a.basePrompt < b.basePrompt ? -1 : a.basePrompt > b.basePrompt ? 1 : 0) || Number(a.structuredOutput) - Number(b.structuredOutput);

/** Merges the profiles. local/remotes: { entries: [profile], deletions: [{ id, deletedAt }] }. `now` in ms. */
export function mergeProfiles(local, remotes, now) {
  const states = [local, ...remotes];
  const deletedAt = new Map();
  for (const d of states.flatMap((s) => s.deletions)) {
    if (now - d.deletedAt <= TOMBSTONE_RETENTION_MS) deletedAt.set(d.id, Math.max(deletedAt.get(d.id) ?? -Infinity, d.deletedAt));
  }
  const best = new Map();
  for (const p of states.flatMap((s) => s.entries).filter((p) => p.id !== DEFAULT_PROFILE_ID)) {
    const current = best.get(p.id);
    if (!current || profileOrder(current, p) < 0) best.set(p.id, p);
  }
  const winners = new Map([...best].filter(([id, w]) => !deletedAt.has(id) || w.updatedAt > deletedAt.get(id)));
  const position = new Map(local.entries.map((p, i) => [p.id, i]));
  const entries = [...winners.values()].sort(
    (a, b) => (position.get(a.id) ?? Infinity) - (position.get(b.id) ?? Infinity) || a.updatedAt - b.updatedAt || (a.id < b.id ? -1 : a.id > b.id ? 1 : 0),
  );
  const deletions = [...deletedAt]
    .filter(([id, time]) => !winners.has(id) || winners.get(id).updatedAt <= time)
    .map(([id, time]) => ({ id, deletedAt: time }))
    .sort((a, b) => (a.id < b.id ? -1 : a.id > b.id ? 1 : 0));
  return { entries, deletions };
}

// ---------------------------------------------------------------------------------------------
// Questions (SAVED_QUESTIONS.md, section 7.3)
// ---------------------------------------------------------------------------------------------

const cmp = (a, b) => (a < b ? -1 : a > b ? 1 : 0);

/** Which of two copies of one question wins: later time, then the larger answer, then the other fields (so every device picks the same). */
export function compareQuestions(a, b) {
  return (
    cmp(a.askedAt, b.askedAt) || cmp(a.answer, b.answer) || cmp(a.question, b.question) || cmp(a.entryKey, b.entryKey) ||
    cmp(a.provider ?? "", b.provider ?? "") || cmp(a.model ?? "", b.model ?? "") ||
    cmp(a.fromSummary ? 1 : 0, b.fromSummary ? 1 : 0) || cmp(a.shortened ? 1 : 0, b.shortened ? 1 : 0) || cmp(a.textCut ? 1 : 0, b.textCut ? 1 : 0)
  );
}

/**
 * Merges the questions of this device with those of the other files.
 *   local, remotes: arrays of questions ({ id, entryKey, question, answer, askedAt, provider, model, fromSummary, shortened, textCut });
 *   questionDeletions: the question deletions of this device and of all files ({ id, entryKey, deletedAt });
 *   tombstones: the entry tombstones, the same list you pass to mergeHistory ({ entryKey, variantKey, deletedAt });
 *   presentKeys: a Set of the entry keys that this device has after mergeHistory;
 *   now: Date.now().
 * Returns { questions, deletions }: what to keep (sorted for the file: entry key, time, id) and which question deletions to keep (sorted by id).
 */
export function mergeQuestions(local, remotes, questionDeletions, tombstones, presentKeys, now) {
  const deleted = new Map();
  for (const d of questionDeletions) {
    if (now - d.deletedAt > TOMBSTONE_RETENTION_MS) continue;
    const read = { id: d.id, entryKey: canonicalEntryKey(d.entryKey), deletedAt: d.deletedAt };
    const known = deleted.get(read.id);
    if (!known || read.deletedAt > known.deletedAt || (read.deletedAt === known.deletedAt && read.entryKey > known.entryKey)) deleted.set(read.id, read);
  }
  const cutoff = new Map();
  for (const t of tombstones) {
    if ((t.variantKey ?? "") !== "") continue;
    const key = canonicalEntryKey(t.entryKey);
    cutoff.set(key, Math.max(cutoff.get(key) ?? -Infinity, t.deletedAt));
  }
  const best = new Map();
  for (const q of [...local, ...remotes.flat()]) {
    const read = { ...q, entryKey: canonicalEntryKey(q.entryKey) };
    const current = best.get(read.id);
    if (!current || compareQuestions(current, read) < 0) best.set(read.id, read);
  }
  const questions = [...best.values()]
    .filter((q) => !deleted.has(q.id))
    .filter((q) => !(cutoff.has(q.entryKey) && q.askedAt <= cutoff.get(q.entryKey)))
    .filter((q) => presentKeys.has(q.entryKey) || now - q.askedAt <= TOMBSTONE_RETENTION_MS)
    .sort((a, b) => cmp(a.entryKey, b.entryKey) || cmp(a.askedAt, b.askedAt) || cmp(a.id, b.id));
  return { questions, deletions: [...deleted.values()].sort((a, b) => cmp(a.id, b.id)) };
}
```

## 13. Test vectors and a worked example

### 13.1 Entry keys

Taken from the phone's unit tests (`HistoryKeysTest`, `YouTubeVideoIdTest`) and from its code. `historyEntryKey(sourceLink, sourceText)`:

| sourceLink | sourceText | key |
|---|---|---|
| `  https://example.com/a ` | `null` | `link:https://example.com/a` |
| `https://www.youtube.com/watch?v=dQw4w9WgXcQ` | `null` | `video:yt:dQw4w9WgXcQ` |
| `https://youtu.be/dQw4w9WgXcQ?si=AbCdEf` | `null` | `video:yt:dQw4w9WgXcQ` |
| `https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=42s` | `null` | `video:yt:dQw4w9WgXcQ` |
| `https://youtube.com/shorts/dQw4w9WgXcQ` | `null` | `video:yt:dQw4w9WgXcQ` |
| `  https://www.youtube.com/embed/dQw4w9WgXcQ ` | `null` | `video:yt:dQw4w9WgXcQ` |
| `https://youtube.com/watch?v=IZhGvZ4UlPs&si=3GIuKtub4W0KqfL1` | `null` | `video:yt:IZhGvZ4UlPs` |
| `https://m.youtube.com/watch?feature=share&v=IZhGvZ4UlPs` | `null` | `video:yt:IZhGvZ4UlPs` |
| `https://www.youtube.com/live/IZhGvZ4UlPs?feature=share` | `null` | `video:yt:IZhGvZ4UlPs` |
| `youtube.com/watch?v=IZhGvZ4UlPs` | `null` | `video:yt:IZhGvZ4UlPs` |
| `http://www.example.com/post/` | `null` | `link:https://example.com/post` |
| `https://m.Example.com/post#comments` | `null` | `link:https://example.com/post` |
| `https://example.com/post?utm_source=x&fbclid=y&si=z` | `null` | `link:https://example.com/post` |
| `https://example.com/post?utm_medium=a&id=1` | `null` | `link:https://example.com/post?id=1` |
| `https://example.com/post?id=2` | `null` | `link:https://example.com/post?id=2` |
| `content://docs/Report.PDF` | `null` | `link:content://docs/Report.PDF` |
| `https://example.com:8080/a/` | `null` | `link:https://example.com:8080/a` |
| `HTTPS://EXAMPLE.COM/A` | `null` | `link:https://example.com/A` |
| `https://example.com` | `null` | `link:https://example.com` |
| `https://example.com/?` | `null` | `link:https://example.com` |
| `https://www.bilibili.com/video/BV1xx?p=2&utm_source=a` | `null` | `link:https://bilibili.com/video/BV1xx?p=2` |
| `example.com/post` | `null` | `link:example.com/post` |
| `https://example.com/watch?v=IZhGvZ4UlPs` | `null` | `link:https://example.com/watch?v=IZhGvZ4UlPs` |
| `https://www.youtube.com/@somechannel` | `null` | `link:https://youtube.com/@somechannel` |
| `https://www.youtube.com/watch?v=short` | `null` | `link:https://youtube.com/watch?v=short` |
| `null` | `  some pasted text ` | `text:309fc4161264af7120c9abba1c32d5c6` |
| `` | `some pasted text` | `text:309fc4161264af7120c9abba1c32d5c6` |
| `https://example.com/a` | `ignored` | `link:https://example.com/a` |
| `null` | `null` | `null` |
| `  ` | ` ` | `null` |

`contentFingerprint("abc")` = `ba7816bf8f01cfea`.

`canonicalEntryKey` (6.6):

| key as written | key today |
|---|---|
| `link:https://youtu.be/dQw4w9WgXcQ?si=x` | `video:yt:dQw4w9WgXcQ` |
| `link:http://www.example.com/post/` | `link:https://example.com/post` |
| `video:yt:dQw4w9WgXcQ` | `video:yt:dQw4w9WgXcQ` |
| `text:309fc4161264af7120c9abba1c32d5c6` | `text:309fc4161264af7120c9abba1c32d5c6` |

`variantKey` (6.5): `{profileId:"quick_brief", language:"fr", length:"SHORT"}` → `quick_brief|fr|SHORT`; `{profileId:null, language:null, length:"MEDIUM"}` → `default||MEDIUM`.

### 13.2 A complete file (before 0.13.0: no questions)

This file was produced by `encodeSyncFile`; its digest was recomputed independently with another SHA-256 implementation (Python) and it
decodes with `decodeSyncFile`. Every line ends with `\n`. Use it to test the reader and the writer of the add-on.

```
{"header":{"app":"utubesummary","format":2,"deviceId":"a1b2c3d4e5f6","deviceName":"Phone","writtenAt":1780000000000}}
{"entry":{"title":"Never Gonna Give You Up","author":"Rick Astley","createdOn":1779990000000,"type":"VIDEO","subtype":"YOUTUBE","sourceLink":"https://youtu.be/dQw4w9WgXcQ","sourceText":null,"length":"SHORT","pinned":true,"pinnedAt":1779995000000,"results":[{"length":"SHORT","summary":"A short summary.","provider":"OPENAI","model":"gpt-x","overview":null,"keyPoints":["one","two"],"tags":["music"],"profileId":"default","profileName":null,"language":"app","createdOn":1779990000000,"sourceFingerprint":"ba7816bf8f01cfea"}]}}
{"deletion":{"entryKey":"video:yt:aaaaaaaaaaa","variantKey":"","deletedAt":1779999000000}}
{"profile":{"id":"quick_brief","name":"Quick brief","basePrompt":"Be brief.","structuredOutput":false,"updatedAt":1779998000000}}
{"profileDeletion":{"id":"old_profile","deletedAt":1779997000000}}
{"end":{"entries":1,"deletions":1,"profiles":1,"profileDeletions":1,"digest":"aa4d3d82ee8682261f06ce7f1eb5e262cd8d954d62f1984a6b987aa280661c3a"}}
```

The footer digest is the SHA-256 of: `a1b2c3d4e5f6\nPhone\n` followed by the four body lines (entry, deletion, profile, profileDeletion), each followed by `\n`.

The same content written by the reference code of this version has the same body lines and the same digest; only the footer has two more keys
(`"questions":0,"questionDeletions":0`). Both footers are valid.

### 13.2b A complete file with questions (0.13.0)

The same file plus one `question` and one `questionDeletion`. Its digest was recomputed independently (Python) and the file decodes with
`decodeSyncFile`. An older reader (before 0.13.0) reads everything except the two new lines and verifies the digest.

```
{"header":{"app":"utubesummary","format":2,"deviceId":"a1b2c3d4e5f6","deviceName":"Phone","writtenAt":1780000000000}}
{"entry":{"title":"Never Gonna Give You Up","author":"Rick Astley","createdOn":1779990000000,"type":"VIDEO","subtype":"YOUTUBE","sourceLink":"https://youtu.be/dQw4w9WgXcQ","sourceText":null,"length":"SHORT","pinned":true,"pinnedAt":1779995000000,"results":[{"length":"SHORT","summary":"A short summary.","provider":"OPENAI","model":"gpt-x","overview":null,"keyPoints":["one","two"],"tags":["music"],"profileId":"default","profileName":null,"language":"app","createdOn":1779990000000,"sourceFingerprint":"ba7816bf8f01cfea"}]}}
{"deletion":{"entryKey":"video:yt:aaaaaaaaaaa","variantKey":"","deletedAt":1779999000000}}
{"profile":{"id":"quick_brief","name":"Quick brief","basePrompt":"Be brief.","structuredOutput":false,"updatedAt":1779998000000}}
{"profileDeletion":{"id":"old_profile","deletedAt":1779997000000}}
{"question":{"id":"0f3a9c2b7d1e4a65","entryKey":"video:yt:dQw4w9WgXcQ","question":"What is the chorus about?","answer":"It promises …","askedAt":1780000200000,"provider":"OPENAI","model":"gpt-x","fromSummary":false,"shortened":false,"textCut":false}}
{"questionDeletion":{"id":"1111111111111111","entryKey":"video:yt:dQw4w9WgXcQ","deletedAt":1780000300000}}
{"end":{"entries":1,"deletions":1,"profiles":1,"profileDeletions":1,"questions":1,"questionDeletions":1,"digest":"644c51578c96473de32fb6d9e9a59b999e16deb5deba12e6a634f51c91ded018"}}
```

The footer digest is the SHA-256 of `a1b2c3d4e5f6\nPhone\n` followed by the six body lines (entry, deletion, profile, profileDeletion, question, questionDeletion), each followed by `\n`.

### 13.3 Merge scenarios (all pass with the reference code)

1. An entry that only another device has is added; an entry that only this device has is left alone.
2. Of two copies of the same entry the one with the later result `createdOn` wins, whichever side is local.
3. An entry keeps **one** result, the newest, even when profile or length differ (older `SHORT` + newer `LONG` → `LONG`).
4. Pin: the later `pinnedAt` wins (a later *unpin* beats an earlier pin).
5. A tombstone (`deletedAt` 100) removes a result made at 50 and the entry with it (`removed` = 1).
6. A result made at 150 after that tombstone survives; the entry comes back with only that result and keeps the local copy's data.
7. A tombstone with a `variantKey` removes only that variant made before it; a newer result of that variant and other variants survive.
8. Three devices merging each other's files in any of three orders give the same entries; merging the result again changes nothing.
9. `https://youtu.be/ID?si=…` and `https://www.youtube.com/watch?v=ID` are one entry.
10. A tombstone with the old key `link:https://youtu.be/ID` still deletes the entry.
11. Profiles: a profile of another device arrives; the newer edit wins; a deletion at the same time as the edit leaves the profile deleted;
    a later edit revives it and drops the deletion; `default` is never synced; deletions older than 365 days are forgotten.
12. Folding local duplicates (11.5): two records of one video with link forms `https://youtu.be/ID` and `https://www.youtube.com/watch?v=ID` become **one** record
    (the one with the newest result survives; ties: created first, then smaller id); every other result becomes an older version, nothing is lost, local-only fields are kept,
    the pin rule holds, a second run changes nothing, records without a key are left alone, and the merge afterwards keeps the older versions.
13. File: a cut-off file, a changed line, a lost line, a wrong footer count are invalid; format 3 is "too new"; a CRLF copy still reads;
    a line of an unknown kind makes an old digest wrong (it is part of the checksum); an entry with an unknown `type` is skipped, not the file;
    the writer refuses a non-integer time, an unknown `type`, an entry without results, a `null` title and a non-array `keyPoints`;
    the same content with a different `writtenAt` gives the same footer.

**Questions (section 8, "Merging questions"; all pass with `mergeQuestions`):**

14. Union by id: questions of three files with an overlapping one give each question once, in the order (entry key, time, id).
15. Two copies of one id: the later `askedAt` wins, on equal time the larger `answer` text; the same result whichever side is local.
16. A question deletion removes its question, also a copy of it read later from a file that still holds it, and also when the question's `askedAt`
    is later than the deletion; the largest `deletedAt` per id is kept and deletions older than 365 days are forgotten.
17. An entry tombstone at 100 removes the questions of that entry asked at 50 and at 100 and keeps one asked at 150; questions of other entries stay;
    a tombstone with a `variantKey` removes no question; an old-style tombstone key (`link:https://youtu.be/ID?si=x`) removes the questions of `video:yt:ID`.
18. A question of an entry that this device does not have is kept (and written) while it is younger than 365 days and dropped after that.
19. Three devices merging each other's questions in any order end with the same questions and deletions; merging the result again changes nothing.
20. File: a `question` line with a missing `answer` or a string `askedAt` makes the file invalid; a file that lost a `question` line or has a wrong
    `questions` count is invalid; the writer refuses a non-integer `askedAt`, a `null` answer or a deletion without `deletedAt`;
    an old reader that does not know the lines skips them and still verifies the digest (it checks only the four old counts, which are right);
    the same content with another `writtenAt` gives the same footer; a file without question counts in its footer is read as before.

## 14. Verification, interoperability checklist, limits

### 14.1 How this document was checked
- Written from the app's source (`SyncFile.kt`, `SyncFileCodec.kt`, `HistoryMerge.kt`, `HistoryResults.kt`, `HistoryKeys.kt`,
  `YouTubeVideoId.kt`, `ProfileMerge.kt`, `SyncHistoryUseCase.kt`) at app version 0.8.1; the question lines, their merge and the
  restore rule (8) were added at 0.13.0 from `QuestionMerge.kt`, `SyncFileCodec.kt`, `RestorePlan.kt` and `SAVED_QUESTIONS.md`.
- The JavaScript of section 12 was run (Node 22) against all key vectors, merge scenarios, profile scenarios, question scenarios and file tests of section 13;
  the example file digests (13.2 and 13.2b) were recomputed with Python.
- **Not tested here:** the behaviour of Chrome's File System Access API and of Google Drive for desktop (section 10). Test them on the
  target browser and PC before relying on them. The Kotlin app was not run; only its source and its unit-test expectations were used.

### 14.2 Interoperability test (do this with a real phone, 13 steps)
1. Fresh add-on, empty folder: sync → `history-<id>.json` appears; the phone's *Other devices* lists "<device name>" after the phone syncs.
2. Summarize a YouTube video in the add-on → sync → sync on the phone: the entry appears with title, summary, tags, language.
3. Summarize a video on the phone → sync on both: it appears in the add-on; summarize the **same** video (other link form) in the add-on later: **one** entry, newer summary wins on both.
4. Delete an entry in the add-on → sync both: gone on the phone. Delete one on the phone: gone in the add-on. Summarize it again afterwards: it comes back.
5. Pin on one side, unpin on the other later: the later change wins.
6. A phone's **document** and **pasted text** entries appear in the add-on read-only and are still in the add-on's file after another sync.
7. Edit a profile on the phone: it arrives; edit it in the add-on later: the add-on's edit wins on the phone.
8. Two syncs in a row without changes: the second does **not** rewrite the file (check the file's modified time).
9. Damage the add-on's file (remove the last line) and sync the phone: the phone says "unreadable file" and ignores it; sync the add-on: it rewrites a valid file; the phone reads it at its next sync.
10. Remove folder permission (restart Chrome): the add-on shows "Allow folder access" and does not lose data; allow → it syncs.
11. Make a copy of the add-on's file as `history-<id> (1).json`: the phone says "copy skipped"; the add-on ignores it as well.
12. Two local records of one video (two link forms) become **one** entry with an older version; both summaries are still there afterwards and only the newest is in the file.
13. Forget the add-on on the phone ("Other devices" → Forget): the file is deleted; the next add-on sync writes it again. (If this is not wanted the user must remove the add-on's folder access.)
14. Questions (add-on that implements 4.8): ask a question about a video in the add-on → sync both: it appears under the entry on the phone with its date; ask one on the phone: it appears in the add-on.
15. Delete a question on one side → sync both: it is gone on the other side and does not come back at the next syncs. Delete an entry on one side: its questions are gone on the other side too; ask a new question about the same video afterwards: it stays.
16. A phone with an older app version (before 0.13.0) keeps syncing the entries, profiles and deletions of the add-on without an error; it simply does not show the questions.

### 14.3 Known limits
- Newest-wins uses each device's clock; a device whose clock is far off can win or lose unfairly. The phones warn when a file is written more than 10 minutes ahead; the add-on SHOULD show the same notice.
- The phones keep **one summary per entry**; the add-on's other summaries of the same source exist only locally.
- Link keys can differ for exotic addresses (6.7); the result is a duplicate entry, never lost data.
- Sync files and the folder are not encrypted; anyone who can open the Drive folder or the local folder can read all summaries, and (since 0.13.0) all questions and answers.
- There is no limit on the number or size of the questions of an entry, as for the History itself: the files grow with how much the user asks. Questions are not compressed.
- Format changes: if the phone's format ever changes, this document and its vectors are updated together with the app (see `AGENTS.md`); the header `format` number tells a reader to stop.
