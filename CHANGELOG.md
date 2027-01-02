# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed

- Newer AI, networking and Android libraries; built with Kotlin 2.5 against Android SDK 37.2

## [0.13.1] - 2026-12-26

### Changed

- While a summary runs, the screen names the step ("Getting the transcript…", "Sent 9,307 characters to the model, waiting for the answer…") with the seconds counted up; a hint appears when the model takes over 45 s
- A request whose connection is dropped (for example by a busy free model after about 100 s) is sent once more by itself; the log now shows how many seconds it ran and the exact error

## [0.13.0] - 2026-12-24

### Added

- The questions you asked (and their answers) now travel with the History sync: ask on one device, read on the others; a deleted question is deleted everywhere, and deleting an entry deletes its questions on every device
- Snapshots keep the questions; a restore brings back the snapshot's questions
- The sync protocol (`docs/SYNC_PROTOCOL.md`) describes the new lines; older app versions still sync everything else

## [0.12.0] - 2026-12-24

### Added

- Every answered question is kept with its History entry (video, page or text): it comes back when you open the entry or summarize the same link again, and new questions continue it
- Delete a question (Undo for a few seconds); the History search also finds words in questions and answers; the list shows how many questions an entry has

## [0.11.0] - 2026-12-22

### Added

- Transcript chip below a summary (Home and History): copy, share or save the text of the video, article or document as Markdown; a History entry without a saved text is fetched again
- After you ask questions: copy, share or save the summary with all questions and answers; long texts are shared as a file

## [0.10.1] - 2026-12-21

### Fixed

- Log files of release builds show readable names (source type, attempt result, exception type) instead of shortened ones like "bh7"

## [0.10.0] - 2026-12-21

### Added

- Settings → Data → Logs: log files in a folder you choose, with level (Error to Debug), days and size to keep; Debug also records the model requests

### Changed

- The overview/key points card is for the Default profile only; length buttons and additional instructions reach a profile only through the placeholders `[Length instructions]` and `[Additional instructions]` (the presets have them)

## [0.9.3] - 2026-12-20

### Fixed

- Profiles with their own report format are no longer overridden: a warning and the output mode (card or free-form) are shown, the extra instructions go before the profile text, "Long" has a correct length sentence, key points lose a doubled "-", and "Socket closed" says "Connection lost"

## [0.9.2] - 2026-12-20

### Added

- Settings → Data: optional debug log of model requests (off by default): the whole system prompt, the start and end of the text, the reply and errors; Save log to a file and Clear

## [0.9.1] - 2026-12-19

### Fixed

- A generic "Provider returned error" from a router such as OpenRouter now shows the hosting provider's reason (for example "Nvidia: DEGRADED function cannot be invoked") instead of the bare sentence

## [0.9.0] - 2026-12-18

### Added

- Summaries and questions keep running when you leave the app (ongoing notification with Cancel; "ready" or "failed" notification when the app is closed); Settings switch "Background notifications"
- Video title and thumbnail of a YouTube link on the first screen, above the summary and in History

### Fixed

- Slow models no longer fail after about 100 s; a dropped connection says "Connection lost"

## [0.8.1] - 2026-12-03

### Fixed

- Arabic, Czech, Japanese, Ukrainian, Turkish and Chinese: about 560 texts that were still in English are translated (machine translation); a test now keeps all languages complete

## [0.8.0] - 2026-12-03

### Added

- Home shows a card "Sync is not working" (reason, last success, Open Sync, Dismiss) after 3 failed syncs in a row, or a failed sync when the last success is a day old

## [0.7.1] - 2026-12-03

### Changed

- Logs of release builds no longer contain links, file names or keys (the host and the error stay); internal rename of the change listener

## [0.7.0] - 2026-12-03

### Added

- Settings → Data: **Export settings** and **Import settings** (a file without API keys, BiliBili login or sync setup; providers, models, context windows, language, theme, prompts and profiles). Import asks first and keeps your keys
- Settings search finds Snapshots, Other devices, Backup folder and Export history

## [0.6.1] - 2026-12-03

### Changed

- A summary no longer waits forever: it stops with "The request took too long" after 1 minute of fetching a video or page, 3 minutes for a document or image, or 10 minutes for the model's answer

## [0.6.0] - 2026-12-03

### Changed

- Questions: the text is cut to the model's context window (new field "Context window (tokens)" next to the model; the answer says so); a refusal as too long is retried once with half the text
- "Try again" on a failed question
- Saved texts up to 1 MB; hint and 5-minute timeout for texts above 100,000 tokens
- "Request too large" and 413 errors count as "too long", not as rate limit

Older versions: see the git history and the GitHub releases.
