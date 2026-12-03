# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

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

## [0.5.0] - 2026-12-03

### Changed

- Sync: copies of sync files made by a cloud drive are reported, not merged; a sync that gets no answer from the cloud ends after 4 minutes; a device with a clock that is ahead is reported
- Deletions are remembered for a year; Devices shows "Last changed"
- The last 3 restores keep their copy, with date and time
- The same web page under another form of its link is one entry; a document from another device says so

## [0.4.1] - 2026-12-03

### Changed

- Android's backup and phone-to-phone transfer are off: History comes back on a new phone through the sync folder (see the user guide, New phone)
- The Sync screen says "Access lost: tap to choose the folder again" when Android took the folder permission away

## [0.4.0] - 2026-12-03

### Changed

- Search is faster and ignores case and accents (a new search column; a copy of the database is kept before the upgrade)
- Sync files are readable text, one JSON object per line, written and read a page at a time; a half-written file is detected and skipped
- Update every device together: 0.3.x cannot read the new files

## [0.3.1] - 2026-12-03

### Added

- Settings, Storage: sizes of the database, saved texts and images, Clear image cache (cache up to 150 MB)
- Export saved texts (ZIP); answers from a cut text say so
- At every start: old deletions are forgotten, orphan texts removed, the database compacted when worthwhile

### Changed

- Only the 3 newest daily snapshots are kept (older ones are deleted at the next sync)

## [0.3.0] - 2026-12-02

### Changed

- One video or page is one History entry with its newest summary; summarizing again replaces the earlier one
- The same video is one entry whatever the link form (youtu.be, watch?v=, share parameters); at the first start the History is joined and cut to the newest summary (export first: older summaries are gone)

### Fixed

- Duplicate videos after a sync or an import

## [0.2.1] - 2026-12-01

### Fixed

- The release build closed at start: R8 removed the constructor of WorkManager's database (keep rule added)
- Questions about History entries no longer wait for ever: they say what they wait for, time out and offer the summary

## [0.2.0] - 2026-12-01

### Added

- Sync History between your devices through a cloud folder (Settings, Sync between devices): automatic, optional Wi-Fi only, daily snapshots with Restore, profiles, Other devices with Forget, optional backup folder
- Ask questions about entries already in History; the text of summaries is saved on the device (Settings, Saved texts)

## [0.1.1] - 2026-11-24

### Added

- NVIDIA provider (build.nvidia.com models)
- Release notes are filled in automatically from this changelog

### Changed

- Manage Models: "Add Model" is now "Search model" over the provider's list, with "Use name" for unlisted models

## [0.1.0] - 2026-11-20

First release of this fork, for personal use (no store listing). Includes everything below 2.2.0.

### Removed

- Google Play "Rate us" and Discord links in Settings
- Play Store upload from the release workflow

## [2.2.0] - 2026-11-18

### Added

- Two-pane History and Home on tablets/landscape
- History: remove one, bulk delete/pin, sort, Update
- Summarize .txt/.md; Word tables; save as Markdown; export History
- YouTube: fallback clients and clearer errors
- Summarize again reuses the downloaded text

### Fixed

- File or photo kept after the app is killed
- de/es/fr/it/pt translations
- Settings list no longer stretches on tablets
- Wrong YouTube subtitle language for dubbed videos
- Shared link opens Home from any screen

## [2.1.0] - 2026-11-17

### Added

- Ask about a summary; import summaries; History thumbnails
- LM Studio, Custom Provider, model auto-list, new icon
- Profiles (share, import), summary language, cancel, progress
- Markdown sharing; every summary kept per item; pin and filter History

### Fixed

- Tutorial and PDF crashes, Ollama, OpenRouter, prompt fields
- Clearer context-length, YouTube and BiliBili errors

### Security

- Encrypted BiliBili cookie; no clipboard auto-send

## [2.0.0] - 2026-10-17

### Added

- Kimi, MiniMax, and Zhipu AI support
- Long-press quick model switcher
- Custom prompts, models & provider ordering
- Structured summaries (overview, key points, tags)
- Flexible lengths & unconstrained mode

### Changed

- Brand-new Material 3 Expressive UI
- Improved article extraction & instant handoff
- History search, filters & date grouping
- [BREAKING] LLM configs may need reconfiguration

### Fixed

- Gemini request errors & stability fixes

## [1.4.0] - 2026-07-29

- Bump dependencies (koog 1.1.1, compose 2.26.01.00)
- Bump java to 25
- Target SDK set to 37

## [1.3.1] - 2026-01-04

### Changed
- Bump dependencies
- Update kotlin to 2.3.0
- Update gradle wrapper to 9.2.1

## [1.3.0] - 2025-12-01

### Added

- Mistral support
- OpenRouter support

## [1.2.0] - 2025-11-13

### Added

- Custom model name support
- Qwen support
- Ollama support

### Fixed

- History type filter buttons overflow

## [1.1.0] - 2025-10-10

### Added

- Text-to-speech speed adjustment

## [1.0.3] - 2025-10-09

### Fixed

- Unable to summarize documents and images

## [1.0.2] - 2025-10-08

### Fixed

- Instant summary overlay remaining in recent apps
- Instant summary sometimes showing old summary 

## [1.0.1] - 2025-10-08

### Fixed

- Bilibili shared link extraction

## [1.0.0] - 2025-10-07

### Added

- Filter history by type
- Support document in share sheet

### Changed

- History saving implementation (BREAKING CHANGE: Previous saves will be gone)
- improved LLM interaction

## [0.9.0] - 2025-09-25

### Added

- Support multi lang read out
- Collapse and expand the summary result card

### Changed

- History deletion action using swipe gesture instead of long press
- Improve article extraction accuracy

## [0.8.0] - 2025-09-21

### Added

- Support BiliBili video summary

### Fixed

- Onboarding screen background color

## [0.7.3] - 2025-09-16

### Fixed

- Failed to request deepseek
- Unable to reset AI provider custom base URL

## [0.7.2] - 2025-09-13

### Changed

- UI(icons) improvements

### Fixed

- Model duplication

## [0.7.1] - 2025-09-13

### Changed

- merged API key settings into AI provider

### Fixed

- Auto append https to custom URL if missing

## [0.7.0] - 2025-09-11

### Added

- Support model selection
- Support DeepSeek models

### Fixed

- Google Play link in setting page

## [0.6.1] - 2025-09-08

### Fixed

- Unable to share link from other app
- Go back button in settings screen sometimes not working

## [0.5.0] - 2025-09-05

### Added

- Option to auto extract url from shared content

### Changed

- settings screen options order tweak
- preference storage adjustment(will lose current settings)

## [0.4.0] - 2025-09-04

### Added

- Original link in summary card
- Discord link in settings

## [0.3.1] - 2025-09-03

### Fixed

- unable to rerun agent when error happened

## [0.3.0] - 2025-08-28

### Added

- Claude model support
- Gemini custom baseUrl support

### Fixed

- Settings screen back button not working
- Failed to parse YouTube live video link


## [0.2.5] - 2025-08-23

### Changed

- onboarding screen enhancement

## [0.2.2] - 2025-08-10

### Changed

- no Markdown output(will update in future)
- remove unused multiline setting
- align to baseline purple color schema

### Fixed

- nav back from settings screen will clear inputs
- history page order by date

## [0.2.1] - 2025-08-09

### Added

- shortcut for instant summarization of clipboard content
- overlay for instant summary via share sheet and text selection toolbar

### Changed

- homescreen overhaul: update document adding button to FAB menu
- hide FABs when scroll down
- regenerate button combined with summarize button
- navigation animation more intuitive

### Fixed

- home screen state not saved during navigation
- share url is not available via chrome quick share menu

## [0.1.0] - 2025-08-03

- First MVP

## [0.0.1] - 2025-07-24

- First POC