# UTubeSummary 0.1.0 — manual test cases

> **Status (branch `ccr-cad0612b-nqwuv3`, after batch 7 and the follow-up cleanups):** CI compiles both flavors and the
> unit tests pass. Since the first version of this document the app gained: the tablet/landscape layouts
> (section 15), the open History entry surviving rotation (15.4), a text-to-speech chunk fix (9.1), text
> files with a byte order mark or Windows line endings (4.12, 12.2), and code moves that touched the
> share-intent handling (section 13) and the Home screen. The list of cases that deserve extra attention
> after those code moves is in [Regression focus](#regression-focus-after-the-code-moves). Room schema
> export is **not** enabled (it broke the two-flavor build and was reverted).

Everything here needs a person, a device and (for most cases) a real AI provider key. The pure logic
behind these features is covered by the unit tests (`./gradlew testGmsDebugUnitTest`); see
[What the unit tests already cover](#what-the-unit-tests-already-cover) at the end, so you do not
repeat those checks by hand. The **Emulator tests** workflow runs the gms debug app on pull requests (not Dependabot's)
(onboarding, a summary of typed text from a fake model, History, the theme choices with their system bar
icons, the instant summary popup); look at its screenshots. It does not replace the cases with a real
provider, a release build, the standalone build or a tablet.

How to use: install the build, work through the sections in order (later ones reuse the History you
create), and mark each case **P** (pass), **F** (fail, add a note) or **S** (skipped). Report a
failure with the case id, what you did and what you saw; for crashes add the Logcat stack trace.

---

## 0. Preparation

**Devices / builds**

| Id | What | Needed for |
|----|------|------------|
| D1 | Phone, Android 13+, portrait (also rotate it) | everything |
| D2 | Tablet or emulator ≥ 840 dp wide (e.g. Pixel Tablet) | section 15 |
| D3 | Android 13 or 14 device/emulator | PDF case 4.6 |
| B1 | `gms` debug APK | all |
| B2 | `standalone` debug APK | image/OCR cases (4.9, 4.10) |

**Accounts and keys** (at least one cloud provider; more is better)

- K1: a working key for one cloud provider (OpenAI, Gemini, Claude, …).
- K2: a second working provider/key, to test switching.
- K3: a deliberately wrong key (e.g. `sk-wrong`).
- K4 (optional): Ollama or LM Studio on the same Wi-Fi, for the local-server cases.
- K5 (optional): a model with a small context window, for case 8.6.

**Test content** (keep these handy, ideally in a note on the phone)

| Id | Content |
|----|---------|
| C1 | A YouTube video with captions, 5–15 min, in a language other than your app language |
| C2 | A YouTube video with manual (not auto) captions in its spoken language |
| C3 | A very long YouTube video (2 h+) or a book-length text |
| C4 | A private, an age-restricted and a deleted YouTube video link |
| C5 | A BiliBili video link with subtitles; one without subtitles |
| C6 | A normal article URL; a URL that blocks bots (Cloudflare/“Just a moment…”); a URL with a typo |
| C7 | A text PDF; a scanned PDF (pictures of pages) |
| C8 | A Word `.docx` with a table, tabs and several line breaks |
| C9 | A `.txt` file and a `.md` file (headings, list, code block) |
| C10 | A photo/screenshot of English text (jpg/png/webp) |
| C11 | A paragraph of plain text (about 500 words) |
| C12 | A video-summaries JSON backup of the original app (for import) |
| C13 | A YouTube video whose manual subtitles exist in several languages but not in English (and has no auto-generated captions) |

**Priority tags.** Every case carries a tag: `P0` smoke (27 cases, about 45 minutes, run on every
build), `P1` normal (66, run before a release), `P2` rare or cosmetic (38, run when the area
changed). See the [smoke run](#smoke-run-p0-only) below.

**Test providers.** Cases that only need *a* model answer (sections 5–11, 13, 15) can use any provider or a
local OpenAI-compatible test server added as a **Custom Provider**. Error cases are made repeatable with a
wrong key (8.1), a non-existing model id (8.2), and a very long text on a small-context model (8.6). Real
providers are needed for 3.1, 3.3–3.6, 4.x (the real YouTube/BiliBili/article/file extraction) and one final run.

Start with a clean install unless a case says otherwise (Settings > App info > Storage > Clear data).

## Smoke run (P0 only)

Install over the previous build, then: 1.1 (fresh) or 1.2 (update) → 3.1, 3.3 → 4.1, 4.7, 4.12, 4.13 →
5.2, 5.3 → 6.3 → 7.2 → 8.1 → 9.1 → 10.1 → 11.1, 11.2, 11.4, 11.5, 11.7 → 12.3, 12.4 → 13.1, 13.4 →
14.1 → 15.2, 15.6 (tablet or landscape). Everything passes, no crash, no stuck spinner.

## Regression focus after the code moves

The batch-7 refactoring moved code without intending any change. The unit tests cover the moved logic,
but only a device shows wiring mistakes. Run these once (they are mostly `P0`/`P1` already):

| Moved code | Cases to run |
|-----------|--------------|
| Share/intent handling (`IncomingShare.kt`, both activities) | 13.1, 13.2, 13.4, 13.6, 13.7, 16.5, plus sharing a PDF and an image to the app (4.6, 4.9) |
| Home screen split into several files | 4.1, 4.14, 4.15, 5.3, 6.5, 7.2, 15.6, 15.7 |
| Instant dialog in its own file | 13.1, 13.3, 13.4, 13.5, 13.8 |
| Summary card rules (author and overview display) | 4.1 (author shown, overview not repeated), 4.13 (no author for pasted text), 5.3 |
| History grouping (`HistorySections.kt`), open entry kept on rotation | 11.3, 11.6, 11.8, 11.12, 15.2, 15.4, 15.5 |
| Text to speech chunking | 9.1 (very long summary) |
| Text file decoding | 4.12 (file with BOM, file with Windows line endings), 12.1, 12.2 |
| Width constants (`ContentMaxWidth` etc. replace repeated dp values) | 2.4, 13.8, 15.8, 15.9 (nothing should look different) |
| Self-hosted server path (`openAiCompatibleEndpoint`) | 3.7, 3.8 with LM Studio / Custom Provider (bare host and host with `/v1`) |
| BiliBili link helpers (moved out of the tool class) | 4.5 with a `bilibili.com/video/BV…` link and a `b23.tv` short link |
| Summary card action buttons (copy, share, save, speak) moved to `SummaryActionButtons.kt` | 9.1–9.4 and the buttons in the History detail (11.3) and the instant dialog (13.1) |
| Time and id sources (`Clock`, `IdGenerator`) injected into the summarize use case, History merge and profile creation | 5.6 (create a custom profile), 11.1, 11.2 (date of the merged entry is the newest summary), 11.12 |
| Injected IO dispatcher in the summarize, ask and import use cases | 4.1 (one summary end to end), 7.2 (cancel), 10.1 (ask), 12.1 (import) |
| YouTube client profiles, fallback chain and error handling (`YouTubeClient.kt`, `YouTubeFallback.kt`) | 4.1, 4.3, 4.4 (private/removed/no subtitles keep their texts), 8.4 (airplane mode says no internet), 4.17, 4.18 |
| Subtitle ranking, wanted subtitle language from the summary language, transcript language in `ExtractedContent` | 4.1, 4.3, 4.18, 6.3 |
| Shared link while History/Settings is open goes to Home (`backStackForStartAction`) | 13.9, 13.1, 13.4, 11.11 (Summarize again) |
| Extracted text reused for the same input (`SummarySource.Extracted`, `SourceTextStore.putContent`) | 4.19, 4.1, 4.7, 5.3, 10.1 (Ask after a reused run), 11.2 |
| History Update (`UpdateHistoryEntryUseCase`, `contentFingerprint`, `SourceTextStore.putContent`) | 11.16, 11.17, 11.2, 11.11, 4.19 |
| Profile ids moved to the model layer | 5.1, 5.5, 5.6, 11.9, 11.14 |

---

## 1. Install, upgrade and data migration

**1.1 `P0` Fresh install shows the tutorial.** Install, open. *Expected:* onboarding appears; finishing it
lands on Home; reopening the app does not show it again.

**1.2 `P0` Update keeps data (migration 2→3).** Install the *previous* build (2.0.0 or an older CI
build), add a provider, create 3 History entries (one with Short and Long of the same video), then
install this build **over** it. *Expected:* no crash on first start; provider, key, model and all
History entries are still there; old entries open in the detail view, show their summary, and can be
pinned/deleted; no profile label is wrong (older entries count as “Default”).

**1.2b `P0` Update keeps data (migration 3→4, History sync groundwork).** Install the *previous* build (0.1.1),
create at least 4 History entries (pin one, one video twice under two link forms), then install this build **over**
it. *Expected:* no crash on first start; every entry is still there and the pin is kept; then pin and unpin an
entry, delete one with Undo, remove a single summary of an entry with Undo, search and filter by profile:
everything behaves as before. (The upgrade adds a pin-time column and a table of remembered deletions; a
mistake in it would crash the app at start, which only a device can show.)

**1.3 `P2` Unreadable settings do not crash.** (Developer-only, optional) corrupt the settings file via
`adb run-as … ` and start the app. *Expected:* the app starts with default settings instead of
closing after the tutorial.

**1.4 `P2` Version label.** Settings footer shows `0.1.0` (CI builds: `0.1.0-ci<N>+<commit>`) and each new
CI build installs over the previous one.

---

## 2. Settings basics

**2.1 `P2` Theme.** Settings > Theme: light, dark, system, dynamic colour on/off. *Expected:* applies at
once; survives restart.

**2.2 `P2` Settings search.** Type “prompt”, “thumb”, “language” in the Settings search bar. *Expected:*
matching entries are listed; clearing the field restores the full list.

**2.3 `P2` Display > thumbnails.** Toggle “show thumbnails” off/on, then open History (see 11.15).

**2.4 `P1` Tablet width.** On D2 or in landscape, open Settings. *Expected:* the list is centred and not
wider than about 840 dp (it does not stretch edge to edge).

---

## 3. AI providers

**3.1 `P0` Add a provider with a key.** Settings > AI provider > choose OpenAI (or another), paste K1,
Save. *Expected:* Home top bar shows the provider/model indicator; the key is hidden after saving.

**3.2 `P2` Official URL is shown and editable.** Open a built-in provider dialog. *Expected:* its official
URL is displayed (editable); saving the unchanged URL keeps using the official endpoint.

**3.3 `P0` Test connection — good key.** In the dialog tap **Test**. *Expected:* success message; the model
list is filled in automatically from the provider.

**3.4 `P1` Test connection — wrong key (K3).** *Expected:* “credentials rejected” style message, not a
crash and not “no internet”.

**3.5 `P2` Test connection — wrong URL.** Use a typo path (e.g. `https://api.openai.com/xx`). *Expected:*
“endpoint not found” hint. With airplane mode on: “unreachable” message.

**3.6 `P1` Pasted version path.** For OpenRouter paste `https://openrouter.ai/api/v1`; for OpenAI paste
`https://api.openai.com/v1`. *Expected:* test and summaries work (no HTTP 404 “Not Found”).

**3.7 `P2` URL without a scheme.** For LM Studio/Ollama/Custom type `192.168.1.10:1234`, then
`mypc.local:11434`, then `api.example.com`. *Expected:* the first two are treated as `http://…`, the
third as `https://…`. *Unit-tested:* the url rules (`ProviderConfigUseCaseTest`); only the real server connection needs a device. *Unit-tested:* how the server address maps to the called path (`OpenAiCompatibleEndpointTest`); the device check is the real connection.

**3.8 `P1` Local server without key (K4).** Ollama: leave the key empty, test, summarize. *Expected:* works;
no “you have to provide an API key” error. LM Studio / Custom Provider: optional token is accepted
and not sent when blank. *Unit-tested:* how the server address maps to the called path (`OpenAiCompatibleEndpointTest`); the device check is the real connection.

**3.9 `P2` Models: search, use a typed name, edit, delete, reorder.** In the model dialog type part of a name in
**Search model** (the list narrows, drag handles disappear, clear brings them back), type an unlisted id and tap
**Use "id"**, rename it, delete another, drag to reorder, then use **Reset to default**. *Expected:* each change is shown
immediately, survives restart; reset restores the built-in list and first model.

**3.10 `P1` Provider ordering and quick switcher.** Reorder providers in Settings. Long-press the indicator
on Home. *Expected:* quick switcher lists providers in your order; choosing one changes provider and
model on Home; the confirmation switch works.

**3.11 `P2` Key that cannot be decrypted.** (Hard to force; optional) restore the app data to another device.
*Expected:* a clear “saved key can no longer be read, enter it again” message, not “no key”.

**3.12 `P1` No provider selected.** Fresh install, skip provider setup, try to summarize. *Expected:* a
message asking you to select a provider; nothing is sent.

---

## 4. Summarizing every kind of content

For each case: paste/select the input on Home and tap **Summarize**. Expected for all: progress
shows “Fetching content…” then “Summarizing…”, a result card appears with title, author (when
known), provider/model, and the entry appears at the top of History.

**4.1 `P0` YouTube (C1), full URL.** *Expected:* card with overview, key points, summary, tags (Default
profile); title and channel name filled in.

**4.2 `P2` YouTube link forms.** `youtu.be/ID`, `m.youtube.com/watch?v=ID`, `youtube.com/shorts/ID`,
a link with `&t=30s`. *Expected:* all summarize the same video; in History they count as the same video
(see 11.2).

**4.3 `P2` Manual captions preferred (C2).** *Expected:* summary is based on the manual track (no obvious
auto-caption errors).

**4.4 `P1` YouTube special errors (C4).** Private / age-restricted / removed video. *Expected:* each gives
its own specific message (private, age-restricted, unavailable), not a generic failure.

**4.5 `P1` BiliBili (C5).** With subtitles: works. Without: a clear “no subtitles” style message. When
BiliBili asks for a login, the app opens Settings > third-party service. After login, retry works;
**Clear BiliBili Login** asks for confirmation and clears it. *Unit-tested:* link forms and video-id extraction (`BiliBiliLinkTest`), error mapping (`BiliBiliHttpFailureTest`); the live subtitles and login need the real site.

**4.6 `P1` PDF text (C7, D3).** Text PDF and scanned PDF on Android 13/14. *Expected:* both summarize; no
crash on scanned pages.

**4.7 `P0` Article URL (C6).** *Expected:* title and author from the page (or from the URL when the page
gives none). The title is never “Medium”, “Just a moment…” or “Text Input”. *Unit-tested:* which title and author are chosen (model, page, link, placeholders such as “Text Input”, “Medium”, “Just a moment…”) in `TitleAndAuthorTest`; the device check is that a real page gives sensible values.

**4.8 `P1` Blocked article.** *Expected:* the app falls back to the reader service and still summarizes;
airplane mode gives a network error, not a wrong-fallback message.

**4.9 `P1` Image (C10).** Pick from the gallery. *Expected:* text recognized and summarized (standalone
works offline; gms needs Play Services). An image with no text gives a clear message.

**4.10 `P2` Camera photo.** Use the camera button. *Expected:* same as 4.9.

**4.11 `P1` Word file (C8).** *Expected:* table cells, tabs and line breaks are in the summarized text (ask a
question about a table cell to confirm, see 10.x).

**4.12 `P0` `.txt` and `.md` files (C9).** Pick each. *Expected:* both are accepted by the picker and
summarized; `.md` headings/lists are not lost. Also try a `.txt` saved with a byte order mark (Notepad “UTF-8 with BOM”) and one with Windows line endings. *Expected:* no stray character at the start, lines separate normally. *Unit-tested:* `TextDecodingTest`, `FileKindTest`, `SupportedFileTypesTest` (every type the picker offers is readable).

**4.13 `P0` Plain text (C11).** Paste text. *Expected:* summary; title is generated by the model or derived,
never empty or “Text Input”. *Unit-tested:* title rules (`TitleAndAuthorTest`).

**4.14 `P1` Clipboard paste.** Tap the paste icon. *Expected:* input is filled; nothing is sent until you
tap Summarize.

**4.15 `P1` Empty input.** Tap Summarize with an empty field. *Expected:* nothing is sent, no crash.

**4.16 `P1` Unreadable file.** Pick a file, remove or lose access to it (move it/revoke permission), then
Summarize. *Expected:* “pick it again” message.

**4.17 `P2` YouTube extraction failure and fallback.** The app asks YouTube as the Android client first (exactly
as before), then as the full Android client without the API key, then as the iOS client; the first that works
wins. You cannot force a failure on demand, but every run logs it: in Logcat (tag `YouTubeExtractor`) a normal
video shows `Attempt ANDROID 20.10.38 +key for …: Success`. *Expected when YouTube refuses all of them:* “Could
not read this YouTube video. YouTube may have changed something…”, and **Show details** lists every attempt, for
example `ANDROID 20.10.38 +key · player API: HTTP 400 | ANDROID 20.10.38 no key · … | IOS 20.10.4 no key · …`. It
must **not** say “private / age-restricted / removed” unless YouTube really says so (a real private or removed
video: 4.4), a video without any subtitles still says “no transcript” (4.4), and without internet it says “no
internet” (8.4). *Unit-tested:* the whole policy (`YouTubeFallbackTest`, `YouTubeClientTest`); the device check is
that the first attempt succeeds for a normal video. If a YouTube case starts failing, check the client
constants in `YouTubeClient.kt` and report the Logcat lines (tag `YouTubeExtractor`).

**4.18 `P1` Subtitle choice with many auto-generated tracks.** Summarize `https://youtu.be/9UMpD5QMU-c`
(English video with automatic dubbing: 20 auto-generated subtitle tracks in other languages and one manual
`en-US`) with **Video language**. *Expected:* the summary is in **English** (before the fix it was Arabic,
because the first auto track is Arabic); Logcat (`YouTubeExtractor`) shows “Caption tracks for …; chosen
en-US”. Then choose **German** as summary language: *Expected:* still the English transcript (no manual
German track), summarized in German. Also try a video with only translated manual subtitles (C13): the track
YouTube marks as default is used. *Unit-tested:* the whole ranking (`YouTubeTrackChoiceTest`,
`YouTubeTranscriptToolTest`); the device check is that real YouTube answers contain the fields the code reads.

**4.19 `P1` Second summary reuses the extracted text.** Summarize a YouTube link, then the **same link** with another
profile (or language or length). *Expected:* Logcat (`YouTubeExtractor`) shows **no** second `Attempt …` line, the
result arrives faster, the History entry holds both summaries with the same title and author, and an Ask question
still works. Same for an article and a PDF (no second download or OCR). A **different** link, or plain text, is
extracted on its own; after force-stopping the app the next summary downloads again. *Known:* an article that
changed in between is not refreshed until the app process ends. *Unit-tested:* `SummarizeContentUseCaseImplTest`,
`InMemorySourceTextStoreTest`, `ExtractedSourceTest`.

---

## 5. Summarization profiles

**5.1 `P1` List.** Home shows a profile selector (once more than one profile exists): Default, Technical
Deep Dive, Critical Analysis, Learning Mode, Technical Content Quality Evaluator, Quick Brief.

**5.2 `P0` Default = card.** Summarize C1 with Default. *Expected:* structured card (overview, key
points, tags).

**5.3 `P0` Other profile = free-form.** Same video with Quick Brief and with Critical Analysis.
*Expected:* answer follows each profile’s own format, Markdown is rendered (headings, bold, lists,
tables), no empty “overview/key points” sections.

**5.4 `P1` Selector is disabled while running**, and the selection survives restart. *Unit-tested:* when a result counts as out of date (`ResultStalenessTest`).

**5.5 `P1` Edit a preset.** Settings > Summarization profiles > Quick Brief > edit the prompt, save.
*Expected:* labelled **Edited**; Home uses the new prompt (visible in the answer style); **Reset to
preset** restores the original.

**5.6 `P1` Create / rename / delete a custom profile.** Name it, prompt “Answer in exactly 3 bullet
points.”, save, use it, then delete it. *Expected:* works; deleting the selected profile falls back
to Default; presets cannot be deleted.

**5.7 `P1` Default profile prompt.** Advanced Summary Setup > Base Prompt box follows the selected
profile; for Default it edits the Default prompt. “Append Custom Prompt” on/off changes whether the
extra text is added on top of any profile.

**5.8 `P2` Prompt tokens.** In a custom prompt put `[Language instructions]` and `[Length instructions]`.
*Expected:* language and length rules are placed where you put them (not duplicated at the end).

**5.9 `P1` Overview/key points/tags switch.** In a non-default profile switch **Overview, key points and
tags** on. *Expected:* the card layout appears for that profile; off returns to free-form.

**5.10 `P2` Share a profile.** Profile > Share. *Expected:* JSON text is shared. Copy it, then on the
profiles screen choose **Import profile from clipboard**. *Expected:* “Profile imported: name”; the
profile appears. Importing random text shows “clipboard does not contain a shared profile”. Importing
the same profile twice does not overwrite a built-in by accident.

---

## 6. Summary length and language

**6.1 `P1` Lengths.** Short / Middle / Long on a long article. *Expected:* clearly different lengths;
switching length after a result re-uses cached results where it has them and otherwise asks you to
summarize again.

**6.2 `P1` Length switch off.** Settings: turn “show length” off. *Expected:* the selector disappears and
the summary has no length constraint.

**6.3 `P0` Language choices.** On Home choose **Video language**, **App language**, then Japanese,
Spanish, Arabic. Summarize C1 each time. *Expected:* the summary is in the chosen language each time;
the same choice appears in Advanced setup and the instant dialog.

**6.4 `P2` Old setting is honoured.** (Upgrade only) with the old “Original language” switch on and no new
choice made, the summary language is the video language; after choosing, the new choice wins.

**6.5 `P1` Changing language marks the result stale.** After a result, change the language. *Expected:*
the app offers to summarize again (button changes), and the old result is not silently relabelled. *Unit-tested:* the stale rules for length, profile and language, including results restored from History (`ResultStalenessTest`); the device check is the button label changing.

---

## 7. Progress, cancel and concurrency

**7.1 `P1` Status text.** Watch “Fetching content…” → “Summarizing…”.

**7.2 `P0` Cancel.** Tap **Cancel** while running (once while fetching, once while summarizing).
*Expected:* stops at once; no error banner; nothing is added to History; you can start again.

**7.3 `P1` Replace a running request.** Start a long summary, change the link, tap Summarize again.
*Expected:* only the newer result appears; the old one never shows up later.

**7.4 `P1` Clear while running.** Tap clear during a request. *Expected:* result does not reappear.

**7.5 `P2` Status after an older request finishes.** (From instant dialog + app) start a summary in the
instant dialog, open the app and start another; *Expected:* the second keeps its own “Summarizing…”
status.

---

## 8. Errors

**8.1 `P0` Wrong key (K3).** *Expected:* “incorrect key” style banner; **Show details** shows provider,
model, URL and raw cause (no key in it).

**8.2 `P1` Unknown model.** Set a non-existing model id. *Expected:* “model not found”.

**8.3 `P2` Rate limit / quota.** (If you can trigger one.) *Expected:* rate-limit message.

**8.4 `P1` No network.** Airplane mode. *Expected:* a network message, not an invalid-key message.

**8.5 `P1` Text containing error-looking words.** Summarize a text that contains “500”, “quota”,
“unauthorized”. *Expected:* it summarizes normally (words in ordinary text are not mistaken for
errors).

**8.6 `P1` Context too long (C3 / K5).** *Expected:* a message that the content does not fit the model and
to choose a model with a larger context; the content is **not** truncated silently.

**8.7 `P2` Unknown/blocked errors keep a readable message.** No raw `Error from client:` or `Status code:
-1` prefixes anywhere.

---

## 9. Result card: speech, copy, share, save

**9.1 `P0` Text to speech.** Play on a long summary with Markdown (bold, bullets). *Expected:* reads the text
without saying “asterisk/hash”; long summaries do not fail; pause/stop works; changing speed works
(Settings); speech stops when a new result arrives. *Fixed:* a chunk sent to the speech engine could be one character over its limit; now it never is. Use a very long summary: it must read to the end and then stop. *Unit-tested:* `SpeechChunksTest`, `MarkdownTextTest`.

**9.2 `P2` Copy.** Copy summary and copy answer. *Expected:* clipboard holds the text.

**9.3 `P1` Share as Markdown.** Share a Default card and a free-form result. *Expected:* title, author,
source link, overview, key points, summary and tags (for the card); readable Markdown in the target app.

**9.4 `P1` Save as Markdown file.** Choose a location. *Expected:* `.md` file is created with the same text;
cancelling the file dialog does nothing.

---

## 10. Ask about a summary

**10.1 `P0` Ask.** After summarizing, ask “What is the main claim?”. *Expected:* answer appears; the box
scrolls above the keyboard.

**10.2 `P1` Follow-up uses history.** Ask a second question that depends on the first answer. *Expected:*
consistent with the earlier answer.

**10.3 `P1` Failed question.** Airplane mode, ask. *Expected:* the question stays with an error line; asking
again later works.

**10.4 `P2` Blank question** is ignored.

**10.5 `P2` Content gone.** After the app is restarted (content no longer in memory), the ask box is not
offered for old results.

**10.6 `P2` New input clears the chat.** Summarize something else. *Expected:* the old chat is gone.

**10.7 `P1` Table question (C8).** Ask about a specific table cell of the Word document. *Expected:* answered
correctly.

---

## 11. History

**11.1 `P0` Save.** Every successful summary appears at top (“Today”) with type icon and profile name.

**11.2 `P0` Same item merges.** Summarize C1 again with another profile, another language and another
length. *Expected:* **one** entry with several sections in the detail view, oldest first, the
newest expanded and the older collapsed; same result twice (same profile, language and length)
replaces itself instead of duplicating; the youtube link in another form (4.2) joins the same entry.

**11.3 `P1` Detail view.** Open an entry. *Expected:* header per section “Profile · Language · Length ·
date”; summary card with copy/share/speak; pin button; “Summarize again with other settings”.

**11.4 `P0` Remove one summary.** In a multi-section entry tap the delete icon on one section. *Expected:*
snackbar “Summary removed”; **Undo** brings it back in place. Removing the newest promotes the next
newest. Removing the only summary removes the whole entry (and closes the detail).

**11.5 `P0` Delete an entry by swipe.** *Expected:* entry removed with **Undo**; Undo restores it exactly (same
date, no merge with another entry of the same link).

**11.6 `P1` Pin / unpin.** In the detail view and from selection mode. *Expected:* pinned items show in a
“Pinned” section on top regardless of sort; pin survives summarizing the same item again.

**11.7 `P0` Multi-select.** Long-press an item, tap more. *Expected:* title shows “N selected”; back
button / back gesture / close icon leaves selection; **Pin**, **Unpin** and **Delete** apply to all;
bulk delete offers **Undo** that restores all of them.

**11.8 `P1` Sort.** Newest first, Oldest first, Title A–Z. *Expected:* order changes; pinned stay on top;
Title sort shows no date headers; list jumps to the top when sort/filter changes. *Unit-tested:* section keys and corner shapes for pinned / date / title sorting (`HistorySectionsTest`).

**11.9 `P1` Filters.** Type chips (video/article/…), pinned only, profile filter (All profiles + each
profile used). *Expected:* an entry with *any* result from the chosen profile matches; combining
filters narrows; the empty state explains an empty result.

**11.10 `P1` Search.** Search a word from a title, from a summary, an author. Search `%` and `_`.
*Expected:* normal words match; `%` and `_` only match those characters (not everything).

**11.11 `P1` Summarize again.** From the detail view. *Expected:* detail closes, Home opens with the source
filled in so you can change profile/language/length and run it.

**11.12 `P2` Date grouping.** Entries of today/yesterday/last week/older appear under the right headers. *Unit-tested:* date titles (`HistoryDateSectionTest`) and grouping (`HistorySectionsTest`).

**11.13 `P2` Large History.** (50+ entries, e.g. via import) scroll smoothly; pagination spinner at the end.

**11.14 `P2` Profile name shown.** The detail header of an entry made by a custom profile shows its name,
even after that profile was renamed or deleted (the stored name remains).

**11.15 `P2` Thumbnails.** YouTube entries show a small thumbnail (also imported/older ones); with the
switch off or offline, an icon is shown instead; Settings shows no excessive cache (cap 50 MB).

**11.16 `P1` Update an entry.** Summarize an article with three different profiles (one History entry, three
summaries), open it and tap **Update**, confirm. *Expected:* the dialog names the number of summaries (3);
“Updating 1/3…” counts up and can be cancelled; Logcat shows **one** download of the page; the three summaries are
replaced (same profiles, languages and lengths) and the detail shows the new ones; a message says “Updated 3
summaries”. Summaries made before this version have no fingerprint, so the first Update re-summarizes them once.
Works the same for a YouTube entry (usually “Already up to date”, see 11.17) and in the tablet layout.
*Unit-tested:* `UpdatePlanTest`, `UpdateHistoryEntryUseCaseTest`, `ContentFingerprintTest`, `HistoryViewModelTest`.

**11.17 `P2` Update edge cases.** (a) Update again right away: *Expected:* “Already up to date”, no model call (no
model traffic, no cost). (b) A **text** or **document** entry shows no Update button. (c) Delete a custom profile
that an entry used, then Update: that summary is kept and the message says it was skipped. (d) Airplane mode: the
normal “no internet” text, nothing changed. (e) **Cancel** while updating: the entry shows what was made again so
far. (f) A page that changed (a test page you control) re-summarizes only the changed content; unchanged ones are kept.

---

## 12. Import and export

**12.1 `P1` Import (C12).** Settings > Import video summaries > choose the backup. *Expected:* “Imported N.
Skipped M already in your history. K entries could not be read.”; imported items keep their original
date; repeating the import imports 0 and skips all.

**12.2 `P2` Import — bad file.** Choose a random JSON/text/image file and a file > 25 MB. *Expected:*
“not a valid backup” / “too large”, no crash. Also import a backup saved with a byte order mark (many Windows editors add one). *Expected:* it imports instead of “not a valid backup”. *Unit-tested:* `TextDecodingTest`, `VideoSummaryBackupParserTest`.

**12.3 `P0` Export.** Settings > Export History (with YouTube summaries). *Expected:* “History exported”; the
file opens as JSON with `video_id`, `video_url`, `video_title`, summary text.

**12.4 `P0` Export round trip.** Delete all History, import the file you exported. *Expected:* the YouTube
entries return with titles, authors, dates, summaries.

**12.5 `P2` Export with nothing to export.** Only article entries. *Expected:* “no YouTube video summaries to
export”, no file written.

**12.6 `P2` Export write failure.** Pick a read-only/full location. *Expected:* “could not be exported”.

---

## 13. Instant summary dialog and entry points

**13.1 `P0` Share sheet.** In YouTube/Chrome share a link to UTubeSummary (instant). *Expected:* dialog
opens over the other app, shows progress, then the result with provider/model. *Unit-tested:* which text or file link a share carries and when the app starts summarizing by itself (`IncomingShareTest`); the device check is the real hand-over.

**13.2 `P1` Text selection toolbar.** Select text in any app > “Summarize” (if offered). *Expected:* same as
13.1.

**13.3 `P1` Pickers.** In the dialog change profile and language. *Expected:* changing one summarizes the
text again.

**13.4 `P0` Open in app.** Tap open-in-app after a long summary. *Expected:* the main app opens with the same
result (no 1 MB intent error, no empty screen), including the other lengths.

**13.5 `P2` Dismiss.** Close the dialog. *Expected:* it does not stay in recents; the next instant summary
never shows the previous result.

**13.6 `P2` Single instance.** Share a link while the app is already open. *Expected:* the existing app
instance is reused, no second app window.

**13.7 `P1` Clipboard shortcut.** Use “Summarize from clipboard”. *Expected:* the field is filled; nothing is
sent until you tap Summarize. A web page link `utubesummary://clipboard` in a browser does nothing. *Unit-tested:* only shares and process-text are read by the dialog, never the clipboard (`IncomingShareTest`, `ArchitectureRulesTest` guards the layers).

**13.8 `P1` Landscape dialog.** Rotate to landscape during an instant summary (or open it in landscape).
*Expected:* the dialog uses up to about 90% of the height, content is scrollable; in portrait about
55%.

**13.9 `P1` Share while another screen is open.** Open **History**, then share a YouTube link to the app (not the
instant dialog). *Expected:* the app shows **Home** with the link in the input and the current Profile, Language
and Length selectors, so they can be changed before summarizing; pressing Back on Home leaves the app (History is
not left behind). Repeat with **Settings** and **Advanced Summary Setup** open, with the instant dialog's “Open in
app” while History is open, and while Home is already open (unchanged). During the first-run tutorial the link
appears on Home after the tutorial. *Unit-tested:* the back-stack rule (`NavBackStackTest`); the device check is the
real hand-over.

---

## 14. Process death and rotation

**14.1 `P0` File survives process death.** Pick a document, then in Developer options enable “Don’t keep
activities” (or `adb shell am kill io.github.utubesummary`), return. *Expected:* the file name and
source are still in the input; Summarize works. Same for a camera photo.

**14.2 `P1` Rotation keeps input.** Type a URL, rotate twice. *Expected:* text and chosen profile/length/
language are kept; a running summary continues.

**14.3 `P1` Background during a summary.** Press Home while summarizing, come back. *Expected:* result appears
or the status is correct; no stuck spinner.

**14.4 `P1` Back navigation.** From Settings sub-pages back to Home; from History detail back; no unexpected
exits.

---

## 15. Tablet and landscape layouts (D2 and a phone in landscape)

**15.1 `P1` Wide rule.** Phone portrait: single column everywhere. Phone landscape (≥ 600 dp wide) and
tablet: two-pane. Tablet portrait ≥ 840 dp wide: two-pane; a small tablet (600 dp) in portrait:
single column.

**15.2 `P0` History two-pane.** List on the left (about 40%), detail on the right. *Expected:* with nothing
selected the right pane says “Select a summary to read it here”; tapping an item shows it on the
right with no bottom sheet; the pin, remove-with-undo, text-to-speech, copy/share and “Summarize
again” buttons all work in the pane; search, filter and sort keep working; multi-select long-press
still works (tapping items while selecting toggles selection and does not open them). *Unit-tested:* the wide-layout rule (`WindowLayoutTest`); everything else here is visual.

**15.3 `P1` Remove last summary in two-pane.** Remove the only section of the selected entry. *Expected:* the
entry disappears and the right pane returns to the hint; Undo restores and re-selects it.

**15.4 `P1` Rotate while an entry is selected.** Open an entry (sheet on a phone, right pane on a wide
screen), rotate. *Expected:* the same entry is shown again after the rotation (also when the rotation
switches between sheet and pane); if the entry was deleted in the meantime nothing is selected and no
error appears. Closing the sheet or pane and rotating keeps it closed.

**15.5 `P1` Switch layouts.** Phone: open an entry (sheet), rotate to wide layout: sheet is replaced by the
pane. Rotate back: the sheet appears again for the selected entry. *Expected:* no crash.

**15.6 `P0` Home two-column.** Input, selectors (profile, language, length) on the left; result + question box
on the right; each side scrolls on its own; the floating buttons stay visible; the right side
leaves room at the bottom so the floating button does not cover the last lines.

**15.7 `P1` Home flow.** Paste a link, Summarize, watch progress and result appear on the right, ask a
question, change profile (result marked stale), run again, clear input. Keyboard and the
question box remain usable in landscape.

**15.8 `P2` Large screen.** On a 12–13” tablet the content is centred and does not stretch beyond about
1200 dp (Home) / uses the 40/60 split (History).

**15.9 `P1` Settings, Advanced setup and profiles screens** on a tablet: content is centred with a
maximum width (about 840 dp); dialogs are not clipped.

---

## 16. Privacy and security

**16.1 `P1` No analytics.** Use the app with a traffic monitor (e.g. PCAPdroid or a proxy). *Expected:*
requests only go to your provider, YouTube/BiliBili for content and thumbnails, the article site,
and (only when a site blocks the app) the reader service.

**16.2 `P1` Keys hidden.** The key never shows in clear text in the UI, Show details or share text.

**16.3 `P2` BiliBili cookie.** After logging in, (rooted/adb) the stored value is not plain text; upgrading
from an older build migrates it and you stay logged in.

**16.4 `P1` Nothing stored for chat.** After force-stopping the app, previous questions and the transcript
are gone (only History summaries remain).

**16.5 `P1` No auto-send from other apps.** Another app (or `adb shell am start`) cannot make the app read the
clipboard and summarize it. The removed `INSTANT_SUMMARIZE` action does nothing.

---

## 17. Languages, accessibility, appearance

**17.1 `P1` Languages.** Switch the phone language to German, Spanish, French, Italian, Portuguese, Arabic
(RTL), Japanese, Chinese, Czech, Turkish, Ukrainian. *Expected:* new texts (profiles, language,
progress, pin, export, “select a summary…”) are translated or at least readable English; no layout
breaks; Arabic mirrors correctly in both layouts.

**17.2 `P1` TalkBack.** Home, History and detail are navigable; icons have meaningful descriptions
(delete, pin, share, play); decorative icons are not read aloud; selected rows are announced as
selected.

**17.3 `P2` Font scale and display size.** Largest font: no clipped buttons in profile selector, History
chips, detail header.

**17.4 `P2` Dark and light, dynamic colour** on every screen listed in this plan.

---

## 18. Final regression sweep (about 15 minutes)

Run once on D1 in portrait and once on D2: install over previous → open → summarize C1 (Default) →
summarize C1 again with Quick Brief → open History → check 2 sections → pin → filter by Quick Brief →
export → delete all → import → instant summary from the share sheet → rotate → Settings tour →
no crash, no stuck spinner.

| Area | Result | Notes |
|------|--------|-------|
| 1 Install/migration | | |
| 2 Settings | | |
| 3 Providers | | |
| 4 Content types | | |
| 5 Profiles | | |
| 6 Length/language | | |
| 7 Progress/cancel | | |
| 8 Errors | | |
| 9 Speech/share/save | | |
| 10 Ask | | |
| 11 History | | |
| 12 Import/export | | |
| 13 Instant dialog | | |
| 14 Process death | | |
| 15 Tablet/landscape | | |
| 16 Privacy | | |
| 17 Accessibility/i18n | | |

---

## 19. Sync between devices (two or three devices, Google Drive)

Needs the same Google account with the Drive app signed in on every device. Start with **Sync between devices**
off everywhere. The merge rules themselves are unit-tested; these cases check the Drive folder, the file picker and
real timing, which only devices show.

**19.1 `P0` Turn on.** Device A: *Settings → Sync between devices → Turn on*, name it, **Choose folder**, create a
folder in Drive and **Use this folder**. *Expected:* a short "Checking the folder and syncing…", then the screen
shows the folder name, **This device**, **Sync now** with "Last sync … Everything is up to date" (or counts); in the
Drive app the folder now holds `history-<id>.json` and no leftover `utubesummary-check.txt`.

**19.2 `P0` A change reaches the other device.** Device A: summarize a video. Tap **Sync now** on A, then turn on
sync on B with the **same** folder (or **Sync now** if already on). *Expected:* the entry with its summary appears on
B (History), same title, summary and profile; the Drive folder now has two `history-….json` files.

**19.3 `P0` Deletion travels.** Delete the entry on B (and tap **Sync now**), then **Sync now** on A. *Expected:* it
disappears on A. Make a *new* summary of the same video on A afterwards, sync both: it comes back on both with only the
new summary.

**19.4 `P1` Same video, different settings.** On A summarize a video with *Default*; on B the same video with *Quick
Brief*; sync both twice. *Expected:* one entry on both devices with **only the newer** summary (B's *Quick Brief*).
Then summarize it again with *Default* on B and sync both: A shows only B's newest *Default* summary. Also check on
one device: summarize a video, then paste the same video as `youtu.be/ID?si=x` and summarize with another length:
History shows **one** entry with the new summary.

**19.5 `P1` Pins.** Pin an entry on A, sync both, unpin it on B later, sync both. *Expected:* unpinned on both.

**19.6 `P1` One summary per entry.** Open an entry: there is **no** bin next to the summary (only a cleaned-up
older entry could still show two). Delete the entry instead (Undo works, the deletion travels).

**19.6b `P0` First start after updating from 0.2.x.** With a History that had doubled videos (the same video with
`www.youtube.com/watch?v=ID` and `youtube.com/watch?v=ID&is=…`) and entries with several summaries, install this build
over it. *Expected:* after the start every video appears **once** with its newest summary; pins are kept; nothing is
added to **Other devices**; a second start changes nothing. Take **Export history** before this test.

**19.7 `P1` Rename.** Rename the device (**This device**), **Sync now**. *Expected:* still exactly one file for this device in
the folder; the name inside the file (open it in Drive) is the new one.

**19.8 `P1` Folder problems.** (a) Airplane mode, **Sync now**; (b) sign out of the Drive app, **Sync now**; (c) delete
the folder in Drive, **Sync now**. *Expected:* each time "Sync failed: …" with a reason, the History unchanged, no crash;
after restoring the situation (or **Folder → Choose folder** again) **Sync now** works.

**19.9 `P1` A folder that does not work.** Choose a folder of an app that cannot be written (for example a read-only
folder, if available). *Expected:* a clear message ("The app cannot write in this folder…"), sync stays off or on the
old folder.

**19.10 `P2` Turn off.** **Turn off**, confirm. *Expected:* History unchanged, the files stay in Drive, **Sync now** is gone;
turning on again with the same folder works.

**19.11 `P2` Privacy and layout.** The explanation shows what is written; on a tablet and in landscape the screen is
centred and readable; the settings search finds "Sync".

**19.12 `P0` A change travels without tapping.** Sync on and working on A and B. On A summarize something (or
delete or pin an entry), then leave the app open and do nothing. *Expected:* after about a minute A syncs by itself
(**Last sync** on A changes); open the app on B (or wait): the change is there without a tap on **Sync now**.

**19.13 `P0` Leaving the app syncs at once.** On A make a change and press Home right away (before a minute
passes). *Expected:* the sync still runs within a short time (watch the Drive folder or **Last sync**), even if the
app is swiped away from the recent apps afterwards.

**19.14 `P1` Wi-Fi only.** Switch **Wi-Fi only** on, turn Wi-Fi off (mobile data on), make a change and leave the
app. *Expected:* nothing is synced on mobile data (**Last sync** does not change); tap **Sync now**: it works on
mobile data. Turn Wi-Fi on again: the waiting automatic sync runs by itself.

**19.15 `P1` Offline changes.** Airplane mode on, make a change, leave the app, airplane mode off. *Expected:* the
sync runs by itself shortly after the network is back; no error is shown for the time offline.

**19.16 `P1` App start.** Start the app (not within 5 minutes of the last sync), then start it again at once.
*Expected:* **Last sync** changes after the first start only; the second start within 5 minutes does not sync.

**19.17 `P2` Turn off stops it.** **Turn off**, make a change, leave the app. *Expected:* no sync runs (the files
in the folder do not change) and **Last sync** keeps its old time. Turn on again: the first sync runs at once.

**19.18 `P0` A snapshot appears, once a day.** After the update, **Sync now** on A. *Expected:* the Drive folder holds
`snapshot-<today>.json` next to the `history-….json` files; **Sync now** again (and on B) does not add another one.
*Settings → Sync between devices → Snapshots* lists today's day.

**19.19 `P0` Restore on one device.** On A delete two entries and summarize something new, then open **Snapshots**,
tap today's snapshot. *Expected:* the dialog names the day, the number of entries and the device, and says that
entries not in it are removed here and on the other devices; after **Restore** the two entries are back, the new one
is gone, a message says how many entries were restored, and **Before a restore** (with the date and time) appears first in the list.

**19.20 `P0` The other devices follow.** After 19.19, **Sync now** on B (and on C). *Expected:* B shows exactly the
restored History: the two entries are back, the new one is gone, pins as in the snapshot; syncing again on A and B
changes nothing. Something made on B after the restore stays and reaches A.

**19.21 `P1` Undo a restore.** Restore **Before a restore** (the newest), sync both. *Expected:* the History is again as it
was before 19.19 on A and on B.

**19.22 `P1` Restore failures.** (a) Airplane mode, tap a snapshot: a clear "folder cannot be read" message, no crash.
(b) Airplane mode right after the dialog, **Restore**: "Restore failed", the History is unchanged. (c) While a sync is
running (tap **Sync now** and **Restore** quickly): "A sync is running", nothing changed.

**19.23 `P2` Retention.** Change the phone's date forward day by day (or wait): at most one snapshot per day appears;
only the 3 newest are kept, older ones are deleted (also in the backup folder). The `history-….json` files and
the copies **Before a restore** (the last 3) are never deleted by the daily snapshots.

**19.24 `P0` A profile travels.** On A create a profile (or edit a built-in one), **Sync now**, then **Sync now** on B.
*Expected:* it is in the profile list on B with the same name and prompt; the selected profile of B did not change.

**19.25 `P1` Newest edit wins.** Edit the same profile on A and then on B (later), sync both twice. *Expected:* both show
B's version. Edit it again on A: both show A's.

**19.26 `P1` Delete and reset travel.** Delete a custom profile on A and reset an edited built-in one, sync both.
*Expected:* the custom one is gone on B and the built-in one is back to its shipped prompt. Create a profile with the
same name afterwards: it appears normally.

**19.27 `P0` Forget a device.** On A open *Sync between devices → Other devices*. *Expected:* B (and C) are listed with
name, last sync and number of entries. **Forget** B and confirm: the message says it was forgotten, B's
`history-….json` is gone from the Drive folder, A's History is unchanged, and A's own file is still there.

**19.28 `P1` Forget a device that is still in use.** After 19.27 use B and **Sync now**. *Expected:* B's file is back and B
is listed on A again; nothing was lost on A or B.

**19.29 `P1` Forget keeps deletions.** Delete an entry on B, sync B, forget B on A before C syncs, then sync C.
*Expected:* the entry disappears on C as well.

**19.30 `P0` Second backup folder.** *Sync between devices → Backup folder*, choose a folder of another cloud (or another
Drive folder). *Expected:* the folder passes the check, the screen shows its name and **Last backup**, and the folder holds
`snapshot-<today>.json` (and nothing else); a second sync the same day adds nothing. Choosing the sync folder itself is
refused with a message.

**19.31 `P1` Restore from the backup folder.** In **Snapshots** a second section **Backup folder** lists its snapshots.
Delete two entries, restore today's snapshot from the backup section. *Expected:* the entries are back (same dialog as
19.19). **Stop backing up** removes the section; the files in the cloud stay. With the cloud app signed out, **Sync now**
still works and the Sync screen shows **Backup failed**.

## 20. Ask about entries in History

Needs a working AI provider. Use a YouTube video with subtitles and an article.

**20.1 `P0` A new summary, then ask later.** Summarize a video. Close the app completely and open it again. Open the
entry in **History** and scroll to the end. *Expected:* the box **Ask about this content** is there; a question about a
detail of the video (not in the summary) is answered from the full text without a delay for fetching; *Settings →
Saved texts* shows 1 text and its size.

**20.2 `P0` An old entry fetches the text again.** Open an entry made **before** this version (or tap **Clear saved
texts** first) and ask a question. *Expected:* the answer comes after a short wait (the text is fetched again); the
next question is quick; *Saved texts* now counts that entry.

**20.3 `P0` The text cannot be fetched.** Clear the saved texts, turn on airplane mode, ask a question about a video
entry. *Expected:* the turn shows the reason and a button **Answer from the summary instead**; tapping it (with
the network back or not) gives an answer marked **Answered from the summary only**.

**20.4 `P1` Articles and pasted text.** Ask about an article entry (fetch or saved text) and about an entry made from
pasted text (answer from its own text, nothing is fetched and nothing appears in *Saved texts*).

**20.5 `P1` One conversation per entry.** Ask two questions on entry A, open entry B, ask one, go back to A. *Expected:*
A shows its two questions and answers, B only its own; the second question uses the first as context. Leave the
History screen and return: the conversations are gone. Tablet: the same in the right pane, and the typed text does
not move to another entry.

**20.6 `P1` Delete and clear.** Delete an entry: its text disappears from the count in *Saved texts*. **Clear saved
texts** (confirm): the count is 0, the entries stay, the next question fetches again.

**20.7 `P1` The switch.** Switch **Keep the text of summaries** off, summarize a video, then ask about it in History.
*Expected:* it works (fetch, in memory only) and *Saved texts* still counts 0 for it. Switch it on again.

**20.8 `P1` Not synced, not in the backup.** With sync on, check the Drive folder: the `history-….json` files and
snapshots contain no transcript text (small files). On a second device the first question about the same entry
fetches the text itself.

## 21. Storage and maintenance (0.3.1)

**21.1 `P0` The Storage screen.** *Settings → Data → Storage*: three rows (History database, Saved texts, Thumbnails and
icons) with plausible sizes; also found by the Settings search ("storage"). Open History so thumbnails load, come back:
the image size grew. Tap **Clear image cache**: **Image cache cleared.**, the size drops, thumbnails load again later.

**21.2 `P1` Compaction.** Note the database size on the Storage screen. Delete many entries (select, delete, do not
Undo), close the app completely and start it again, open Storage. *Expected:* the database size dropped (only when
more than a fifth of the file was free; a small deletion leaves the size as it is). History works as before.

**21.3 `P1` Orphan texts.** Ask a question about an entry (its text is saved), delete the entry, start the app again:
the saved texts count in *Settings → Saved texts* went down by one. After a sync that removes an entry the count
also goes down without a restart.

**21.4 `P1` Export saved texts.** *Settings → Saved texts → Export saved texts*, choose a place: the message names
the number of texts; open the ZIP: one readable `Title [source].txt` per entry. With no saved texts: "There are no
saved texts to export." and no file.

**21.5 `P2` Cut text.** Ask about a very long video (more than 6 hours) or an entry whose text reached the limit:
the answer ends with "The saved text was cut at its limit…".

**21.6 `P0` Snapshots.** After the first sync of this version, *Snapshots* lists at most 3 daily snapshots (plus
the copies **Before a restore**, if there are any).

## 22. Search and sync format (0.4.0)

**22.1 `P0` The first start after the update.** Install over 0.3.1 (after **Export history**). History opens with every
entry as before. Search for a word of a title: found.

**22.2 `P0` Search ignores case and accents.** Search `ελλαδα` (no accent, lower case) and an entry titled
`Ελλάδα` or with that word in its summary is found; `cafe` finds `café`; `ΚΟΤΛΙΝ`-style capitals find lower case.
Search for text that is only in the summary (not in the title) and for an author.

**22.3 `P0` The sync file.** *Sync now*, then open `history-….json` in the Drive app: readable text, the first line
starts `{"header":`, one `{"entry":` per line, the last line starts `{"end":`. **Sync now** again: the file is not
rewritten (its modified time stays). Rename the device and sync: it is rewritten.

**22.4 `P1` Old files.** A `history-….json` or a snapshot written by 0.3.x (one pretty-printed JSON object) is still
read: restoring an old snapshot works.

**22.5 `P1` A cut-off file.** Put a text file called `history-test.json` with only the first line of a real
file into the sync folder: **Sync now** works and says "The file history-test.json cannot be read and was skipped."
Delete it afterwards.

**22.6 `P1` Export history.** *Settings → Export history* writes a file that the **Import** of the same
version reads again (same entries); with no YouTube entries no file is written.

**22.7 `P2` The copy before the upgrade.** (CI also checks that this copy exists: the Release smoke test upgrades the
previous release with data in its database.) After the first start of 0.4.0 the folder
`noBackupFilesDir/db_backup/` holds `utubesummary_db.before-upgrade` (not reachable without a debug session; it is
only a safety net).

## 23. Backup and folder access (0.4.1)

**23.1 `P1` The folder permission is lost.** *Sync between devices* works. In the Android settings revoke the access
of the app to the folder (for example *Settings → Apps → Files → …*, or remove the cloud app's permission; if you
cannot, restore the app on a phone: the permission is not restored). Open the Sync screen. *Expected:* the Folder row
says **Access lost: tap to choose the folder again** (the Backup folder row too, if one is set). Tap it and choose the
folder: the check runs, **Sync now** works, the device name is unchanged, no second file for this device appears.

**23.2 `P2` No Android backup.** `adb shell dumpsys backup` (or *Settings → System → Backup*) does not list the app
as backed up; the app's manifest has `allowBackup="false"` (CI checks this: `ManifestRulesTest`).

## 24. Sync correctness (0.5.0)

**24.1 `P1` A copy of a sync file.** In the Drive app copy your own `history-<id>.json` and name the copy
`history-<id> (1).json` (or make a copy with the cloud app). **Sync now**. *Expected:* the result says "The file
history-… (1).json is a copy and was skipped"; the History does not change; *Other devices* does not list the copy.
Delete the copy afterwards. The same for `snapshot-<date> (1).json`: after the next sync it is gone.

**24.2 `P1` Two restores.** Restore a snapshot, then restore another one. *Expected:* *Snapshots* lists two
**Before a restore** entries with their date and time, the newest first; restoring the older copy works. After four
restores only the last three copies are listed.

**24.3 `P2` A document on another device.** Summarize an image or a document on phone A; on phone B (same folder)
open the entry and ask a question. *Expected:* "This file is on another device or is no longer available." with the
button to answer from the summary.

**24.4 `P2` The same page twice.** Summarize `https://www.example.com/post/`, then the same page as
`http://example.com/post?utm_source=x`. *Expected:* one entry in History, with the newer summary (sync off or on).

**24.5 `P2` A clock that is ahead (two devices).** Set the date of B one hour ahead (automatic time off), change
something on B, **Sync now** on B, then on A. *Expected:* A's result says the clock of B is about 60 minutes ahead.
Set B's time back to automatic.

## 25. Questions about entries (0.6.0)

**25.1 `P1` Shortened text.** *Settings → Select Model*, select a model, enter **Context window** `8k`, OK. Ask a question
about a long video (more than 1 hour). *Expected:* an answer that says "The text was shortened to fit the model…".
Set the field to `1M`: the same question gives no such note. Empty field: back to automatic.

**25.2 `P1` Bad number.** Type `abc` in the field. *Expected:* the field shows the error and OK is disabled; `256k`,
`1M` and `256,000` are accepted.

**25.3 `P1` Try again.** Switch on airplane mode and ask about an old entry (or after clearing the saved texts).
*Expected:* an error with **Try again**. Switch the network on and tap **Try again**: the answer appears in the same
turn. The same for a failed question on the Home screen.

**25.4 `P2` Large text.** Ask about an entry of more than 6 hours. *Expected:* no "saved text was cut" note (the limit
is now 1 MB), and under the box "The whole text (about N tokens) is sent with each question."

**25.5 `P2` Model refuses the text.** With a model of a small window and no number entered (custom model), ask about a
long text. *Expected:* the answer comes with the "shortened" note (retry with half the text), or the clear error
"too long for the selected model".

## 26. Smoke test: screen tour and timeouts (0.6.1)

**26.1 `P2` The CI tour.** The Release smoke test (every push to `main`, or *Run workflow*) starts the release APK of
**both flavors** (gms and standalone) on an emulator, leaves the onboarding with **Skip**, opens **History**,
**Settings**, **Sync between devices** and **Storage** by tapping and checks after every step that the app did not
crash (`.github/scripts/tour-test.sh`); the gms job then runs the upgrade test. The log lines "History opened",
"Settings opened", "Sync opened", "Storage opened" and "Screen tour OK" must be there. The tour finds buttons by their
English text: when a text of one of these screens changes, change the same text in `tour-test.sh`. The script prints
the texts that are on the screen when a step fails.

**26.2 `P2` Run the tour by hand.** With an emulator or phone connected and the app installed:
`bash .github/scripts/tour-test.sh io.github.utubesummary` (needs `adb` and `python3`).

**26.3 `P2` A summary that takes too long.** Switch on airplane mode right after tapping Summarize for a link, or use
a model server that does not answer. *Expected:* the summary stops with "The request took too long. Try again later."
(about 1 minute for a video or page, 3 minutes for a document or image, 10 minutes for the model); tapping Summarize
again works. A **Cancel** before that still just stops it, without the message.

## 27. Settings search and settings file (0.7.0)

**27.1 `P2` Search.** In Settings type "snapshots", "other devices", "backup", "export" and "import": each finds its
entries (Snapshots, Other devices, Backup folder, Export history, Export settings, Import settings); tapping one
opens the screen or the file picker.

**27.2 `P1` Export has no secrets.** *Settings → Data → Export settings*, save `utubesummary-settings.json`, open it
in a text editor. *Expected:* readable JSON with providers, models, prompts, theme, language; **no** API key, no
BiliBili cookie, no sync folder or device id.

**27.3 `P1` Import on a clean install.** On a second install (or after *Clear data*) *Import settings*, choose the
file. *Expected:* a confirmation "This replaces these settings…" with the counts; **Cancel** changes nothing;
**Import** brings the providers, models, language, theme and profiles; a provider that had a key on the old phone
now has none, and the done message says how many.

**27.4 `P1` The key stays.** On a phone with an OpenAI key, import a file whose OpenAI models differ.
*Expected:* the models change, the key still works (Test button).

**27.5 `P2` Bad files.** Import a photo, an old *history* export (`utubesummary-history.json`) and an empty `{}`.
*Expected:* "This is not a settings file of this app." / "The file has no settings to import."; nothing changes.

**27.6 `P2` Profiles.** Edit a profile on phone A, export; edit it differently (later) on phone B and import A's file
on B. *Expected:* B keeps its newer edit; a profile deleted on B after A's edit does not come back.

## 28. Logs and the CHANGELOG rule (0.7.1)

**28.1 `P2` Release logs.** Install the **release** APK, switch on airplane mode, summarize a web link and a YouTube link,
then read the log of the app (`adb logcat -d | grep -i -E "ArticleExtractorTool|YouTubeExtractor|Summariz"`).
*Expected:* the host of the failing site and the error are visible; **no** path, query (`?…`), file name, token or
key. A debug build (CI debug APK) shows the full text, that is intended.

**28.2 `P2` Document name.** Summarize a document whose file cannot be opened any more. *Expected:* the log has
`<path>` / `<file>.pdf` instead of the real path and name.

**28.3 `P2` The CHANGELOG rule.** `ChangelogRulesTest` (in the Build) fails when the version in
`app/build.gradle.kts` has no section in `CHANGELOG.md`, when the section is empty or longer than 500
characters, or when a version heading appears twice.

## 29. Sync notice on Home (0.8.0)

**29.1 `P1` The card appears.** Turn sync on with a working folder, then make it fail: remove the cloud app or its
permission for the folder (or use airplane mode and tap **Sync now** three times). *Expected:* after the third
failed sync the Home screen shows "Sync is not working" with the reason ("Access lost…" or "Sync failed: …") and
"Last successful sync: …"; **Open Sync** opens the Sync screen.

**29.2 `P1` Dismiss and come back.** Tap **Dismiss**. *Expected:* the card is gone, also after leaving and opening
the app; the next failed sync shows it again.

**29.3 `P1` A success removes it.** Fix the problem (network on, choose the folder again) and **Sync now**.
*Expected:* the card is gone and does not come back at the next start.

**29.4 `P2` No false alarm.** Leave the phone unused for more than a day with sync on and open the app.
*Expected:* no card while the first sync after opening is still running or succeeds.

**29.5 `P2` One failure is quiet.** A single failed sync (airplane mode, **Sync now** once) with a success from
the last hours shows no card; the same failure after a day without a success does.

**29.6 `P2` Sync off.** Turn sync off. *Expected:* no card, even after earlier failures.

## 30. Languages (0.8.1)

**30.1 `P1` No English left.** For each of Arabic, Czech, Japanese, Ukrainian, Turkish and Chinese set the language of
the app (Android *Settings → Apps → UTubeSummary → Language*), then open Home, the AI provider and model dialogs,
Settings (every section), History (with an entry, the question box), the Sync screen and an error (a wrong API key).
*Expected:* no English text except names (OpenAI, YouTube, BiliBili, "Koog" …); before 0.8.1 many texts were English.

**30.2 `P2` Nothing cut off.** In the same languages look for texts that are cut off or overlap: the buttons
(Summarize, Try again, Dismiss), the chips with the lengths, the model switcher, dialog buttons. Try a small phone
and the largest font size.

**30.3 `P2` Arabic.** The layout is mirrored (back arrow on the right, text right-aligned); the arrows ↔ ↕ in the
quick switcher still make sense; numbers and the "%1$d" values are readable.

**30.4 `P2` The test.** `StringResourcesTest` (in the Build) fails when a string is missing in a language, a language
has an extra string, placeholders differ from English, a string is empty or has an unescaped apostrophe.

## 31. Background work and video card (0.9.0)

**31.1 `P1` Leave the app during a long summary.** Start a summary of a long video (or use a slow model), press Home
at once and wait 2 to 3 minutes with the screen off. *Expected:* an ongoing notification "Summarizing…" is shown the
whole time; when it ends a "Summary ready" notification appears; tapping it opens the app on that summary; the entry
is in History. Before 0.9.0 the request failed after about a minute with "No internet" or a timeout.

**31.2 `P1` Permission.** On a fresh install (or after clearing the app data) tap Summarize once. *Expected:* Android
asks for the notification permission once; the summary runs either way. Refuse it: the summary still finishes in the
background, no notifications appear, and the question is not asked again at the next Summarize. *Settings → Display →
Background notifications* turned off then on asks again.

**31.3 `P1` Cancel from the notification.** Start a summary, leave the app, press **Cancel** in the notification.
*Expected:* the notification disappears, no "ready" or "failed" notification; back in the app the progress bar is gone
and no error is shown.

**31.4 `P2` App in front.** Start a summary and stay in the app. *Expected:* the ongoing notification shows while it
works and goes away at the end; no "Summary ready" notification (the result is on the screen).

**31.5 `P2` Failure in the background.** Use a wrong API key, start a summary and leave the app. *Expected:* a
"Request failed" notification with the reason; a tap opens the app.

**31.6 `P2` Questions.** Ask a question about a summary (Home) and another in History, leave the app each time.
*Expected:* same ongoing notification ("Answering your question…"); the answer is there when you come back.

**31.7 `P2` Instant dialog.** Share a link to the instant dialog and close it before the summary ends. *Expected:*
the request goes on (ongoing notification), the result is in History and a "Summary ready" notification appears;
**Open in app** while it works starts it again in the app and does not leave a second request running.

**31.8 `P2` Rotation.** Rotate the phone during a summary. *Expected:* the summary finishes and is shown.

**31.9 `P1` Video card on Home.** Paste a YouTube link. *Expected:* about half a second later a card with the
thumbnail, title (two lines at most) and channel appears under the field; paste text or another kind of link and it
goes away; a tap opens the video. Tablet or landscape: the card is in the left column.

**31.10 `P1` Video card in the result and History.** Summarize a YouTube video. *Expected:* the card appears above the
summary card (the summary keeps its own title); open the same entry in History: the card is at the top. A non-YouTube
entry has no card.

**31.11 `P1` Thumbnails off.** Switch **Video thumbnails** off. *Expected:* no card on Home, in the result or in
History, and no request for the title (check with an offline test: no error appears either).

**31.12 `P2` Offline.** Paste a YouTube link in flight mode. *Expected:* the card shows the thumbnail placeholder and
"YouTube video"; no error banner. Back online, edit the link: the card fills in.

**31.13 `P2` Dropped connection.** Start a summary on a slow provider and switch to flight mode half-way.
*Expected:* a clear "Connection lost…" message (not a technical error); **Try again** works later.

**31.14 `P2` Slow model.** A model that needs more than 100 seconds to answer (a large local model) finishes
instead of failing after about 100 seconds; after 10 minutes it stops with "took too long".

## 32. Profiles: card, length and additional instructions (0.10.0)

**32.1 `P1` Card for Default only.** Edit any profile: there is no switch "Overview, key points and tags". Summarize
with Default: the card (overview, key points, tags). With the evaluator preset: the full report as free-form text.
A profile that had the switch on before the update now answers free-form.

**32.2 `P1` Length buttons.** Select Default: the Short / Middle / Long buttons are shown. Select Quick Brief: they are
shown, and Short gives a shorter brief. Select Technical Deep Dive or the evaluator: the buttons are gone and the
Advanced Setup screen says the profile has no place for a length.

**32.3 `P1` Additional instructions.** With Append Custom Prompt on and a line such as "key points in bullets": Default
gets it at the end of its prompt; a preset gets it in its own place at the end ("Additional instructions from the user
(apply them within the output format…"). Your own edited profile without `[Additional instructions]` ignores it, and
Advanced Setup shows a red hint. Add the token to the text and it is used.

**32.4 `P2` Empty field.** With the additional field empty, no "Additional instructions" text reaches a preset.

## 33. Logs (0.10.0)

**33.1 `P1` Choose the folder.** *Settings → Data → Logs*. Turn on **Write log files** without a folder: "Choose a
folder first". Choose a folder (create `UTubeSummary-logs` inside Downloads). The folder name is shown; turn the switch on.

**33.2 `P1` Levels.** Level **Warning**: cause an error (a wrong API key) and open the folder with a file manager:
`app-YYYY-MM-DD.log` has the error line, within about two seconds. Switch to **Info**: a summary adds "Summary
started" and "Summary done" lines.

**33.3 `P1` Debug and the model.** Level **Debug** shows the red warning. Summarize a video: the file has an entry
"Summary request" with the whole system prompt, the start and end of the text, and the reply. At the other levels the
file has no such entry.

**33.4 `P2` Days and size.** Set days to 1 and sizes to 1 MB; change the phone date or add old `app-` files with other
dates: files older than the days are deleted at the next write, and the oldest files go when the total is above the
size. Files of other names in the folder stay.

**33.5 `P2` Folder trouble.** Delete the folder in the file manager while logging is on. The Logs screen shows "The
folder cannot be written"; the app keeps working. Choose a folder again and it recovers.

**33.6 `P2` Delete.** **Delete log files** removes the `app-` files only.

**33.7 `P2` Old switch.** After the update the separate model debug log is gone from Settings → Data and the old file
`llm_debug.log` has been removed from the app's storage.

## 34. Transcript and export of the questions (0.11.0)

**34.1 `P1` Transcript on Home.** Summarize a YouTube video. Below the summary card tap **Transcript**: Copy (paste it
somewhere: title, channel, link, language, then the text), Share (a text in the share sheet), Save (a file
`<title> - transcript.md` with the same content).

**34.2 `P1` Transcript in History.** Open an older entry. With *Settings → Saved texts* on and a saved text, the chip
works at once. Clear the saved texts, open the entry and tap Copy: "Loading the transcript…", then the text (it is
saved again). In flight mode the message is the reason (no internet), not a crash.

**34.3 `P2` Documents and texts.** A pasted-text entry: its own text. A document entry: the chip is shown only when its
text was saved.

**34.4 `P2` Long transcript.** A transcript of more than 100,000 characters (a long video or article): Share gives a
file (`... - transcript.md`), not text; Save writes the whole text; Copy of more than 500,000 characters says it is too
large and points to Save.

**34.5 `P1` Questions export.** Ask two questions about a summary: below the answers three icons appear (copy, share,
save). Copy: the summary and then "## Questions" with **Q:** and the answers. Save: `<title> - questions.md`. The same in
History for an entry.

**34.6 `P2` No answer, no buttons.** Before the first answer, and while a question is running, the icons are not shown.

## 35. Questions kept in History (0.12.0)

**35.1 `P1` Kept on Home.** Summarize a YouTube video, ask two questions. Leave Home (open History, then come back)
or summarize the same link again: both questions and answers are shown again and a third question continues them.

**35.2 `P1` Kept in History.** Open the entry in History (phone: sheet; tablet: right pane): the conversation is in the
box at the end. Ask another question: it is added. Close and reopen the entry, then restart the app: still there.

**35.3 `P1` Delete and Undo.** Tap the bin under an answer: it disappears, **Question deleted** with **Undo**; Undo puts
it back in its place. Without Undo, reopen the entry: it is gone. Home and History both.

**35.4 `P1` Delete the entry.** Delete an entry that has questions (swipe), then **Undo**: the entry and its questions
come back. Delete the same entry again and wait: the questions are gone from the entry (open a new summary of the same
link: no old questions).

**35.5 `P1` Search and count.** Search for a word that only appears in an answer: the entry is found. A row of an entry
with questions shows "n questions" (also "1 question").

**35.6 `P2` What is not kept.** Turn on flight mode and ask a question: the error is shown, nothing is kept (reopen the
entry: not there). Cancel a running question from the notification: nothing kept.

**35.7 `P2` Entry changes keep the questions.** On an entry with questions: remove one summary, run **Update**, summarize
again with another profile: the questions stay.

**35.8 `P2` Upgrade.** Install over 0.11.x with History entries: they open as before, the search still works (also for
entries made before 0.12.0), and old entries can get questions.

**35.9 `P2` Export.** On an entry with kept questions the copy / share / save buttons below the answers export the summary
with all kept questions.

## 36. Questions in the sync (0.13.0)

Needs two devices with sync on and the same folder (two phones, or a phone and a tablet); both with 0.13.0.

**36.1 `P1` A question travels.** On A ask a question about a video that both devices have; wait a minute or tap **Sync now** on both. On B
open the entry in History: the question and its answer are there with their date; the list row shows "1 question".

**36.2 `P1` A deleted question.** On B delete that question (**Undo** offered, do not use it); sync both: it is gone on A and does not come back
after more syncs.

**36.3 `P1` Delete an entry.** Ask two questions on A, sync both, delete the entry on A, sync both: the entry and its questions are gone on B. Ask a
new question about the same link on B afterwards: it stays after the next syncs.

**36.4 `P2` Undo of an entry delete.** Delete an entry with questions and tap **Undo** at once: entry and questions are back; sync: both devices agree.

**36.5 `P1` Snapshots and restore.** After a sync the day's snapshot holds the questions. Ask one more question on A, then in *Settings → Sync between
devices → Snapshots* restore the day's snapshot on A: the extra question is gone, the snapshot's questions are there; sync B: it follows.

**36.6 `P2` Older app version.** Put 0.12.x or older on a device in the same folder: it syncs without an error, shows no question (entries, pins and
deletions of the others still arrive), and the others still have their questions afterwards.

**36.7 `P2` Upgrade.** Install 0.13.0 over 0.12.0 with questions and sync on: the questions are still there; the first sync writes them into the file.

## 37. Progress steps and the retry after a dropped connection (0.13.1)

**37.1 `P1` Steps of a video.** Summarize a YouTube video: the line under the bar shows **Getting the transcript…**, then **Sent N characters to
<model>, waiting for the answer…**; after 3 s the seconds are added ("… · 12 s"). The same text in the instant dialog (share sheet).

**37.2 `P1` Other sources.** A web page: **Reading the web page…**. A pasted text or a second summary of the same link (text already read): **Preparing the
text…**. A PDF: **Reading the document…**.

**37.3 `P2` Slow model hint.** With a slow model (or a local model) the second line "A busy or free model can take over 100 s…" appears after 45 s.

**37.4 `P1` Dropped connection.** With a busy free OpenRouter model that is cut after about 100 s: the line changes to **Connection lost after N s, trying
again…**, the seconds restart, and after a second cut the message **Connection lost during the request. The provider may have closed it because the model
is busy…** appears with details (**Show details**: "dropped after N s and again after M s"). The log has `ModelRequest` lines with the seconds and the error chain.

**37.5 `P2` Not retried.** Flight mode: **No internet** at once (no second try). A wrong API key: the key message at once. Cancel while "trying again": stops, no error.

**37.6 `P2` Questions.** Ask a question about a video: the waiting line shows the seconds; a dropped connection is retried once as well.

## What the unit tests already cover

Run: `./gradlew testGmsDebugUnitTest` (CI does it on every push).

| Area | Test classes |
|------|--------------|
| Summarize use case (also: result stamped with the injected clock, slow and cancelled requests in virtual time): provider choice, profile prompt, structured vs free-form, language, length, no secret in errors, cancellation, phase | `SummarizeContentUseCaseImplTest`, `SummarizeContentUseCaseTest`, `ActiveProviderTest`, `PromptsTest`, `SummaryLanguageTest`, `SummarizationProgressTest` |
| Summary view model: cancel, replace, stale results, caching, length switch, chat | `SummaryViewModelTest`, `AskAboutContentUseCaseImplTest`, `QuestionPromptTest` |
| Profiles: built-ins, editing/resetting, custom, sharing/import | `BuiltInProfilesTest`, `ResolveProfilesTest`, `UpdateSummaryProfilesUseCaseTest` (also generated ids), `ProfileShareTest` |
| History model and storage: merge by variant, alternatives, remove, pin, escape search, undo restore | `HistoryResultsTest`, `UpdatePlanTest`, `UpdateHistoryEntryUseCaseTest`, `ContentFingerprintTest`, `HistoryRepositoryImplTest` (also merge timestamp), `HistoryMapperTest`, `HistoryLengthResultsConverterTest`, `RemoveHistoryResultUseCaseTest`, `HistoryUseCasesTest`, `HistoryFilterTest` |
| History view model: search, filters, sort, selection, bulk delete/pin, reopening an entry by id | `HistoryViewModelTest` |
| Questions kept in History: keys, save, delete + Undo, entry delete + Undo, conversation in History and on Home | `KeptQuestionsTest`, `HistoryChatViewModelTest`, `SummaryViewModelTest`, `StringResourcesTest` (plurals) |
| Progress steps (`SummarizationProgress`, `SummarizationStep`) and the retry after a dropped connection (`retryOnceIfDropped`) | `SummarizationProgressTest`, `RetryOnceIfDroppedTest`, `SummaryViewModelTest`, `SummarizeContentUseCaseImplTest`, `StringResourcesTest` |
| Questions in the sync: merge rules, file lines and footer (also for an older reader), two devices, deletion, entry deletion, restore, forgotten device | `QuestionMergeTest`, `SyncFileCodecTest`, `SyncQuestionsTest`, `RestorePlanTest`, `RestoreSnapshotUseCaseTest`, `SyncDeviceUseCasesTest` |
| Import/export | `VideoSummaryBackupParserTest`, `VideoSummaryBackupWriterTest`, `ImportVideoSummariesUseCaseTest`, `HistoryUseCasesTest` (export) |
| Providers: URL normalization, called path of self-hosted servers, config use case, connection test requests, model parsing | `ProviderConfigUseCaseTest`, `OpenAiCompatibleEndpointTest`, `ProviderConfigTest`, `ProviderConnectionRequestTest`, `ProviderDialogButtonsTest`, `SettingsViewModelTest` |
| Errors | `LlmErrorParserTest`, `SummaryExceptionTest`, `BiliBiliHttpFailureTest` |
| Content tools | `YouTubeTranscriptToolTest`, `YouTubeTrackChoiceTest`, `YouTubeClientTest`, `YouTubeFallbackTest`, `BiliBiliLinkTest`, `ArticleExtractorToolTest`, `DocxTextBuilderTest`, `FileKindTest`, `YouTubeVideoIdTest`, `YouTubeThumbnailTest` |
| Sharing, Markdown, handoff | `ShareTextTest`, `MarkdownTextTest`, `SummaryHandoffTest`, `InMemorySourceTextStoreTest` |
| Settings storage / security | `UserPreferencesCompatibilityTest`, `SecureValueCodecTest`, `StringListConverterTest` |
| Caches, executor | `BoundedLruCacheTest`, `GeminiRequestTest` |
| Layout and display rules | `WindowLayoutTest`, `HistorySectionsTest`, `HistoryDateSectionTest`, `ResultStalenessTest`, `SummaryCardRulesTest`, `ReorderableListStateTest`, `LlmSwitcherStateTest` |
| Title and author choice | `TitleAndAuthorTest`, `ArticleExtractorToolTest` |
| Text to speech text, text files, picker types | `SpeechChunksTest`, `MarkdownTextTest`, `TextDecodingTest`, `SupportedFileTypesTest`, `FileKindTest` |
| Share intents (what is summarized, auto start) and the back stack after a share | `IncomingShareTest`, `NavBackStackTest` |
| Search state | `SettingsSearchStateTest`, `HistorySearchStateTest` |
| History sync: keys, merge, file format, folder check, turn on/off, Sync now, automatic triggers (what is scheduled when), Wi-Fi switch, repository change notices | `HistoryKeysTest`, `HistoryMergeTest`, `SyncFileCodecTest`, `SyncHistoryUseCaseTest`, `SyncSetupUseCasesTest`, `SyncTriggerTest`, `SyncViewModelTest`, `HistoryRepositoryImplTest`, `SnapshotRetentionTest`, `RestorePlanTest`, `SnapshotUseCasesTest`, `RestoreSnapshotUseCaseTest` (two devices), `SnapshotsViewModelTest`, `ProfileMergeTest`, `UpdateSummaryProfilesUseCaseTest`, `SyncDeviceUseCasesTest`, `DevicesViewModelTest`, `BackupUseCasesTest`, `FileSourceTextArchiveTest`, `AskAboutHistoryEntryUseCaseTest`, `TokenEstimateTest`, `RequestTimeoutTest`, `SettingsTransferTest`, `RedactForLogTest`, `ChangelogRulesTest`, `StringResourcesTest`, `SyncProblemTest`, `SyncStatusTest`, `SyncProblemUseCasesTest`, `SyncProblemViewModelTest`, `SettingsFileUseCasesTest`, `SettingsFileViewModelTest`, `HistoryChatViewModelTest`, `SavedTextsViewModelTest` |
| Layering of the code (ui/vm/domain/model imports) | `ArchitectureRulesTest` |

**Not unit-testable today (so only the manual cases above cover them):** the Koog agent graph itself in
`SummarizationStrategy` (the title/author choice is now tested separately), the real network behaviour of
`YouTubeTranscriptTool`, `BiliBiliSubtitleTool` and `ArticleExtractorTool` (their parsing is tested, the
live sites are not), `FileExtractorTool` (PDF/OCR need Android), the Compose screens (History two-pane, Home
two-column, instant dialog), Room migration 2→3, Keystore encryption on a real device, text to speech,
the share sheet and the file/photo pickers.

## Known limitations (not defects of this test plan)

- The language of the chosen subtitles is carried inside the app (`ExtractedContent.languageCode`) but not yet shown
  to the user and not yet given to the model; a wrong-language summary for “Video language” can still
  happen with a model that ignores the language rule (parked on purpose).
- The active row of the History list is not highlighted in the two-pane layout (the row style is the
  multi-select check mark).
- Room schema files are not exported, so there is no automated migration test; case 1.2 is the check.
- The summary-card author rule and the article-extractor author rule are two similar but separate lists;
  an author shown in one place may be hidden in another.
- Real YouTube/BiliBili/article extraction can break when those sites change; keep one live check in every
  release run (4.1, 4.5, 4.7).
