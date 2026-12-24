# Keep the questions in History: specification for both apps

**Status: confirmed by the owner on 2026-12-24** (section 9). Nothing here is built yet, in either app. It is written for
UTubeSummary for Android and UTubeSummary for Chrome together, so both behave the same (PARITY_PLAN step 5, DECISIONS
D116). The sync part (section 7) is a **proposal**: the contract is `SYNC_PROTOCOL.md`, owned by the Android app. The
Android side changes it, and the Chrome add-on copies the new version unchanged.

## 1. What changes for the user

Today the questions asked about a summary ("Ask about this content") are kept only while the screen or the browser
session is open. They can be exported (Android 0.11.0, Chrome 0.4.0) but are then gone.

With this feature:

- every answered question is **kept with its History entry**, automatically;
- coming back to the entry shows the conversation again, and new questions continue it;
- History shows the questions of an entry, lets you delete one (with Undo), and finds text in them;
- the questions **travel between devices** with the sync, like the summaries.

## 2. Decisions

Recommended when the owner and the Chrome agent first discussed the feature (2026-12-23); confirmed by the owner on
2026-12-24.

| No. | Question                                                                                                                | Answer                                                                                                                                                                             |
| --- | ----------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | What do the questions belong to?                                                                                        | **The History entry** (the video, page or text), not one summary. A question is about the content; the model also sees the entry's summaries (Chrome D107).                        |
| 2   | When is a question kept?                                                                                                | **Automatically, when its answer arrives.** A question that failed, was cancelled or has no answer is not kept.                                                                    |
| 3   | How many are kept?                                                                                                      | **All of them.** The model still gets only the last 10 as context (`MAX_HISTORY_EXCHANGES`).                                                                                       |
| 4   | Coming back to an entry (Home or the side panel shows a source that has kept questions; or the History entry is opened) | The kept conversation is shown, and new questions **continue it**.                                                                                                                 |
| 5   | History display                                                                                                         | A **Questions** section in the entry, below the summaries: each question with its answer, read-only, with **Delete** (with Undo). Search also finds text in questions and answers. |
| 6   | Backups                                                                                                                 | Questions are in the **full backup** (export and import). The Android video-backup format stays as it is today.                                                                    |
| 7   | Sync                                                                                                                    | Questions travel, as new line kinds in format 2 (section 7).                                                                                                                       |

## 3. What is stored per question

| Field         | Type           | Meaning                                                                                                                                                        |
| ------------- | -------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `id`          | string         | Made once by the device that asked: 16 lowercase hex characters from a random source. It never changes and identifies the question on every device.            |
| `entryKey`    | string         | The key of the History entry (protocol section 6). A question about an entry without a key (a file picked on this device without a link) stays on that device. |
| `question`    | string         | The question as typed, trimmed.                                                                                                                                |
| `answer`      | string         | The answer (Markdown).                                                                                                                                         |
| `askedAt`     | integer ms     | When the answer arrived. Orders the conversation (oldest first).                                                                                               |
| `provider`    | string or null | Who answered (the same names as `result.provider`).                                                                                                            |
| `model`       | string or null | The model id.                                                                                                                                                  |
| `fromSummary` | boolean        | Answered from the summaries only ("Answered from the summary only").                                                                                           |
| `shortened`   | boolean        | The text was shortened to fit the model's context window.                                                                                                      |
| `textCut`     | boolean        | The saved text had reached its size limit.                                                                                                                     |

The earlier answers are not changed when a new question is asked. A question cannot be edited: asking again makes a new
question; the old one can be deleted (owner, 2026-12-24).

## 4. Behaviour

1. **Asking** (Home or the side panel, and History): the earlier questions of the entry are the context (the last 10),
   together with the entry's text and summaries. The answer is shown, and the question is kept with `askedAt = now`.
   - In the panel or on Home before the summary is in History (it failed to save): the conversation is kept in memory
     as today, and saved with the entry once the entry exists. If the entry never exists, the conversation is lost
     when the screen or the browser session ends (owner, 2026-12-24).
2. **Opening an entry**, or showing a source that is in History: its questions appear, oldest first.
3. **Deleting one question** (History, and the conversation in the panel or on Home): it disappears, with **Undo** for
   about 10 seconds. It travels as a `questionDeletion` (section 7.2).
4. **Deleting the entry** deletes its questions too. No extra records: the entry's tombstone already removes everything of
   that entry made at or before it, questions included (section 7.3).
5. **Removing one summary**, regenerating a summary, or an Update keeps the questions.
6. **Undo** of an entry deletion brings its questions back.
7. **Delete all data** (Chrome) and **Clear History** (Android) delete all questions; nothing travels (as today for
   entries, Chrome Q10).
8. **Saved texts** are unrelated: clearing them keeps the questions.
9. **Search** in History finds text in a question or an answer, like in a summary.
10. **Export** (copy, share or save the summary with all questions and answers) stays as in Android 0.11.0; it now
    includes the kept questions.

## 5. Display

- History, entry detail: after the summaries, a **Questions** section with the number in its heading, each item showing
  the question (bold), the answer (Markdown), its notes ("Answered from the summary only", "shortened", "cut"), the date,
  and **Copy answer** and **Delete**.
- Below it, the **Ask about this content** box (Android 8.10, Chrome 0.4.0), which adds to the same list.
- In the list of entries, an entry with questions shows a small count next to its type and date ("Article · 3 questions
  · Dec 23"), only when it has questions (owner, 2026-12-24).

## 6. Backups

- **Full backup (export and import):** each entry carries its questions (all fields of section 3). Import adds the
  questions it does not have (by `id`) and keeps the others.
- **Android video-backup format:** unchanged (it holds no questions).
- **Settings backup:** no questions (they are History).

## 7. Proposed addition to the sync protocol

The file stays **format 2**. The protocol already says that an unknown kind of line is skipped by a reader and is still
part of the checksum (4.7), and that unknown keys in an object are ignored (4). So the additions below are safe for a
device that does not know them yet: it skips the questions, keeps reading everything else, and verifies the checksum as
before. It does not write questions, so another device's questions travel only through files of devices that know them
(see 7.4).

### 7.1 `question` (one line per kept question)

```json
{
  "question": {
    "id": "0f3a9c2b7d1e4a65",
    "entryKey": "video:yt:dQw4w9WgXcQ",
    "question": "What is the chorus about?",
    "answer": "It promises …",
    "askedAt": 1780000200000,
    "provider": "OPENAI",
    "model": "gpt-x",
    "fromSummary": false,
    "shortened": false,
    "textCut": false
  }
}
```

| Field                                 | Type             | Required     | Meaning                                                                                      |
| ------------------------------------- | ---------------- | ------------ | -------------------------------------------------------------------------------------------- |
| `id`                                  | string           | **yes**      | Section 3.                                                                                   |
| `entryKey`                            | string           | **yes**      | The entry key (section 6 of the protocol). A reader re-computes it with `canonicalEntryKey`. |
| `question`                            | string           | **yes**      |                                                                                              |
| `answer`                              | string           | **yes**      | Markdown.                                                                                    |
| `askedAt`                             | integer ms       | **yes**      |                                                                                              |
| `provider`, `model`                   | string or `null` | no (`null`)  | Display only.                                                                                |
| `fromSummary`, `shortened`, `textCut` | boolean          | no (`false`) | Display only.                                                                                |

### 7.2 `questionDeletion` (one question deleted by the user)

```json
{
  "questionDeletion": {
    "id": "0f3a9c2b7d1e4a65",
    "entryKey": "video:yt:dQw4w9WgXcQ",
    "deletedAt": 1780000300000
  }
}
```

| Field       | Type       | Required | Meaning                                                                 |
| ----------- | ---------- | -------- | ----------------------------------------------------------------------- |
| `id`        | string     | **yes**  | The deleted question.                                                   |
| `entryKey`  | string     | **yes**  | Its entry (so a reader can drop the record with the entry's tombstone). |
| `deletedAt` | integer ms | **yes**  | When. Kept for **365 days**, like tombstones (4.4).                     |

### 7.3 Merging questions

1. **Union by `id`.** Local questions plus every question read from the other files. Two copies with the same `id` are
   the same question; if they differ (should not happen), the one with the larger `askedAt` wins, then the larger
   `answer` text by UTF-16 code units, so that every device chooses the same one.
2. **Question deletions:** union, the largest `deletedAt` per `id`, dropped after 365 days. A question with a deletion
   is removed (questions cannot be edited, so a deletion is final).
3. **Entry tombstones** (`deletion` with `variantKey ""`) also remove every question of that `entryKey` whose
   `askedAt` is **at or before** `deletedAt`. A question asked later survives (like a newer summary, 8.3).
   Single-summary tombstones (`variantKey` not empty) do not touch questions.
4. **A question whose entry this device does not have** (and no tombstone removed it) is kept and written, but not shown:
   its entry may arrive later (owner, 2026-12-24). It is dropped once it is older than 365 days and its entry still has not
   arrived.
5. The outcome does not depend on the order of the files; merging again changes nothing (the properties of section 8).

### 7.4 Writing

- A device that knows questions writes **every question it holds** (its own and the ones it read) and every question
  deletion of the last 365 days, like tombstones (8: "Tombstones the add-on stores"). So a device's questions survive when
  that device is forgotten.
- **Order in the file:** after the `profileDeletion` lines and before `end`: first `question` lines sorted by `entryKey`,
  then `askedAt`, then `id`; then `questionDeletion` lines sorted by `id`. (Readers accept any order.)
- **Footer:** `end` gains `questions` and `questionDeletions`, the numbers of those lines. A reader that knows questions
  checks them; an older reader ignores the unknown keys (4). The digest covers all body lines, as today.
- The rules of 4.7 apply: required fields present, integers for times, `false` rather than missing booleans when known.
  The reference code refuses to write a question line that breaks them.

### 7.5 Reference code and test vectors (to be added to the protocol with the change)

- `toSyncQuestion`, `toSyncQuestionDeletion`, the writer and reader of the two kinds, and `mergeQuestions(local,
remotes, questionDeletions, tombstones)` in section 12.
- Vectors in section 13: a file with questions that an old reader decodes (skipping them, valid digest); union by id;
  deletion by id; an entry tombstone removing older questions and keeping a newer one; a question whose entry is missing;
  the 365-day expiry; order independence.

### 7.6 Size and privacy

- An answer can be long. Questions make the sync files larger in proportion to how much you ask; they are not
  compressed (like the rest of the file, 14.3). There is **no limit** per entry, as for the History itself; it is
  revisited only if the files ever grow too large (owner, 2026-12-24).
- Questions and answers are readable by anyone who can open the sync folder, like the summaries (14.3). The privacy texts
  of both apps say so.

## 8. Order of work

1. Android: the data model and History display (local only), then the protocol change with its reference code and
   vectors (format 2, additive).
2. Chrome: copy the new `SYNC_PROTOCOL.md` unchanged, extract the reference code, then build the same features against
   it, with the protocol's vectors in its tests.
3. Both: a short interoperability check (a question asked on one side appears on the other; a deleted one disappears; an
   old app version still syncs everything else).

## 9. The owner's answers (2026-12-24)

1. The seven decisions of section 2: **confirmed as recommended.**
2. Questions are **not editable**: to change one, ask again (and delete the old one if wanted).
3. A question asked before its entry is saved is **kept in memory until the entry exists**, then saved with it.
4. A question whose entry has not arrived is **kept, hidden, for up to 365 days** and passed on.
5. **No limit** on questions per entry.
6. The History list **shows a question count** for entries that have questions.
