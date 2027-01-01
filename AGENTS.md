# AGENTS.md

This file provides guidance for AI agents working with code in this repository.

## Project Overview

UTubeSummary is an AI/LLM summarizer FOSS Android app that summarizes YouTube/BiliBili videos, web articles, images, and documents. It follows [MAD (Modern Android Development)](https://developer.android.com/courses/pathways/android-architecture) principles using pure Kotlin + Jetpack Compose + Material 3 Expressive. The app is BYOK (Bring Your Own Key), allowing users to configure their own LLM API keys.

---

## Common Commands

### Building
```bash
# Clean and build debug APK
./gradlew clean assembleDebug

# Build release APK (requires keystore.properties setup)
./gradlew assembleRelease

# Build specific flavor variant
./gradlew assembleGmsRelease
./gradlew assembleStandaloneRelease
```

### Testing
Unit tests live in `app/src/test/kotlin/` (JUnit 5, `kotlinx-coroutines-test`, no mocking library):
shared fakes are in `testutil/` (`FakeHistoryRepository`, `FakeUserPreferencesRepository`,
`FakeProviderConfigRepository`), time, ids and the IO dispatcher are injected (`Clock`, `IdGenerator`,
`@IoDispatcher`) so use cases can be tested deterministically, and `ArchitectureRulesTest` fails when a
layer imports one it must not know (`model`/`domain` → ui/vm/data/di, `vm`/`ui` → data/repositories).
Manual test cases are in `docs/MANUAL_TESTS.md`; remaining refactoring ideas are in `docs/REFACTORING_BACKLOG.md`; known risks and ideas (numbered) are in `docs/back_log.md`.
YouTube client versions live in `YouTubeClient.kt`; check them when YouTube extraction starts failing (Logcat tag
`YouTubeExtractor` lists every attempt).
```bash
# Run unit tests
./gradlew clean test

# Run a specific unit test class
./gradlew testDebugUnitTest --tests="io.github.utubesummary.ExampleUnitTest"

# Without a JDK/Gradle at hand, the CI build runs compileGmsDebugKotlin, compileStandaloneDebugKotlin
# and testGmsDebugUnitTest on every push. The "Release smoke test" (workflow_dispatch and every push to main)
# starts the release APK (gms and standalone) on an emulator, taps through History, Settings, Sync and Storage
# (`tour-test.sh`) and then installs the gms APK over the previous release with data in its database
# (`.github/scripts/smoke-test.sh`, `tour-test.sh`, `upgrade-test.sh`, `history_db.py`).

# Run instrumented tests on connected device/emulator
./gradlew connectedAndroidTest
```

**Look at every screen you change.** Two ways, both write PNG files that you open and check:
- *Screenshot tests* (`app/src/testGmsDebug/`, no device): `./gradlew testGmsDebugUnitTest` writes
  `app/build/outputs/roborazzi/`. Add a case to `ScreenshotTest` for each new screen or state.
- *Emulator tests* (`app/src/androidTest/`, the real gms debug app): the **Emulator tests** workflow runs them on
  every pull request. Get its screenshots with `git fetch origin screenshots/pr-<number>` and
  `git archive FETCH_HEAD | tar -x -C <folder>` (none for pull requests of forks and Dependabot). Cover each new
  user flow in `AppSmokeTest`. The model is `FakeModelServer` inside the test, set up through the debug-only
  `di/TestSetupEntryPoint.kt`; the screenshots are public, so use made-up text only. It leaves YouTube and
  BiliBili out: do not add real requests to them in CI.

Say which of the two you looked at. A screenshot test is not proof that the app works on a device.

### Claude cloud sessions
- `scripts/cloud-setup.sh` installs Java 25 and the Android SDK (the network must allow `dl.google.com`). There is
  no emulator: use CI for the emulator tests.
- `gradle/gradle-daemon-jvm.properties` asks for JetBrains' Java, which Gradle downloads from JetBrains' servers;
  a session whose network blocks them cannot build. To use the installed Java 25 instead, set the file aside in
  your checkout only, and never commit that:
  ```bash
  git update-index --skip-worktree gradle/gradle-daemon-jvm.properties
  mv gradle/gradle-daemon-jvm.properties /tmp/
  ```

### Code Quality & Lint
```bash
# Run lint analysis
./gradlew lint
```

> [!TIP]
> Coding agents should use the `android-cli` skill for CLI workflows, SDK management, running/debugging apps on emulators/devices, UI inspection, and taking screenshots.
> The project skills live in `.agents/skills/` and are mirrored in `.claude/skills/` for Claude Code; keep both copies in sync.

---

## Risk assessment and project scope (owner's standing rule)

- **Risk first.** Before proposing anything that touches distribution, money, accounts or third-party
  services, state the risks clearly and plainly (terms-of-service breaches, store policy violations,
  account suspension, legal action, privacy/GDPR, licensing), with how likely and how severe each one is.
  Then let the owner decide. Never hide, soften or postpone a risk.
- **Never propose risky monetization.** Do not suggest monetizing, selling or store-publishing anything
  that could breach a provider's terms (e.g. YouTube, BiliBili), get a developer account closed, or lead to
  legal action.
- **Scope of this repository:** UTubeSummary is for **personal use only**. It will never be published on
  the Google Play Store or any other store and is not monetizable (no paid version, in-app purchases, ads
  or donations). Do not add store listings, billing, ads, Play upload steps or store links.

---

## Development Guidelines

### Code Style
- **Simple structure**: Keep the code structure as simple and readable as possible.
- **Imports**: Never use fully-qualified class names inline; always use import statements.
- **Style guide**: Follow the [Kotlin Android Style Guide](https://developer.android.com/kotlin/style-guide).
- Modifier parameter should be the first optional parameter.

### Material 3 Expressive UI
- **Expressive Compliance**: Use the `material-3` skill to check and ensure that any newly added or updated UI complies with Material Design 3 Expressive guidelines (expressive shapes, spring motion physics, tonal elevation, dynamic color, and tokens).
- **Material 3 Version**: The app targets Compose Material 3 Expressive features using `1.5.0-alpha26`.

---

## Architecture

### Architectural Patterns
- **Clean Layered Architecture & UDF**:
  - **UI Layer (`ui/`, `vm/`)**: Compose + ViewModels exposing reactive `StateFlow`, adhering to Unidirectional Data Flow (UDF). ViewModels encapsulate coroutines within `viewModelScope` and consume domain UseCases exclusively (ViewModels never interact directly with repository interfaces). ViewModels never accept another ViewModel's UI state.
  - **Domain Layer (`domain/`, `model/`, `exception/`)**: Pure Kotlin domain logic completely decoupled from UI, Room, and Android framework classes:
    - **UseCases (`domain/usecase/`)**: Discrete business operations (`SummarizeContentUseCase`, `GetHistorySummariesUseCase`, `DeleteHistorySummaryUseCase`, `RestoreHistorySummaryUseCase`, `UpdateProviderConfigUseCase`, `GetOnboardingStatusUseCase`, `SetOnboardingStatusUseCase`, `GetUserSettingsUseCase`, `UpdateUserPreferencesUseCase`, `UpdateSummaryProfilesUseCase`; `resolveProfiles()` merges built-in profiles from `llm/BuiltInProfiles.kt` with user entries stored in `UserPreferences.profileEntries`).
    - **Repository Interfaces (`domain/repository/`)**: Contracts for data access (`HistoryRepository`, `UserPreferencesRepository`, `AIProviderConfigRepository`).
    - **Provider Interfaces (`domain/provider/`)**: Abstractions for system capabilities (`DocumentMetadataProvider`, `AppLocaleProvider`).
    - **Domain Models (`model/`)**: Pure Kotlin data classes and enums (`HistorySummary`, `SummaryType`, `SummaryOutput`, `SummarySource`, `ProviderConfig`, `UserPreferences`, `UserSettings`).
    - **Centralized Exceptions (`exception/`)**: Centralized custom exceptions (`SummaryException`) with string resource localization support.
  - **Data Layer (`data/`)**: Implements domain repository interfaces as the Single Source of Truth (SSOT). Coordinates between local Room database, ProtoBuf DataStore, Ktor network client, and LLM engines. Room entities (`HistoryEntity`, `AIProviderConfigEntity`) and mappers live in `data/local/database/`.
- **Component Placement Conventions**:
  - **Global Reusable Components**: Place in `ui/component/` (e.g. `SummaryCard`, `LlmSwitcher`, `LlmIndicator`, `LogoIcon`, `ClickablePasteIcon`).
  - **Page-Specific Components**: Place alongside the screen in `ui/page/` (or `ui/page/<feature>/`) scoped to that specific screen/feature (e.g. `BilibiliLoginScreen.kt` sheet).
- **Dependency Injection (Hilt)**:
  - Repository interfaces are bound to implementations in `di/RepositoryModule.kt` via `@Binds`.
  - App-wide infrastructure (Database, DAOs, HTTP client, LLM handler) is provided in `di/AppModule.kt`.
- **Database (Room)**:
  - Database name: `utubesummary_db`.
  - Main entity: `HistoryEntity` with `HistoryDao`. Mapped to pure domain `HistorySummary` via extension mappers.
  - Custom type converters reside in `data/converters/`.
- **Custom Exceptions**:
  - Centralized in `exception/SummaryException.kt` with string resource localization support.

### Koog LLM Integration Architecture

The app uses the [Koog Agents library](https://docs.koog.ai/) for orchestrating LLMs and multi-source tool extraction.

- **Modular Components (`io.github.utubesummary.llm`)**:
  - **`LLMHandler`**: Slim entry-point facade injected into `SummarizeContentUseCase`. Coordinates tools, caches, and delegates agent construction.
  - **`LLMExecutorFactory`**: Manages instantiation and bounded LRU caching (`MAX_EXECUTOR_CACHE_SIZE = 10`) of Koog `PromptExecutor` instances across supported providers (OpenAI, Gemini with sanitizing engine, Anthropic, DeepSeek, Mistral, Qwen, Ollama, LM Studio, custom OpenAI-compatible endpoint, OpenRouter, Kimi, MiniMax, Zhipu, NVIDIA).
  - **`AgentConfigFactory`**: Resolves model IDs (`resolveModel`) and constructs `AIAgentConfig` with model capability detection.
  - **`SummarizationStrategy`**: Houses the Koog execution graph (`summarization_router_strategy`), extraction subgraph, structured output execution, and fallback strategies.
- **Session & State Management**:
  - **Stateless Execution**: Graph strategies avoid mutable closure state; data flows through typed routing models (`ExtractedPayload`, `SummarizationResult`).
  - **1 Session Per Request**: Each summarization operation executes an isolated agent session, ensuring concurrency safety.
  - **Thread-Safe Caching**: `AIAgent` and `PromptExecutor` instances are cached using bounded `ConcurrentHashMap` structures keyed by provider, endpoint, model, and system prompt.
- **Structured Output & Fallback**:
  - **Schema Model (`LlmSummaryResponse`)**: `@Serializable` data class with `@LLMDescription` field metadata (`title`, `author`, `overview`, `keyPoints`, `bodySummary`, `tags`, etc.).
  - **Capability Detection**: Checks `model.supports(LLMCapability.Schema.JSON.Standard)` and `model.supports(LLMCapability.Schema.JSON.Basic)`.
  - **Parsing Resilience**: Employs `StructureFixingParser(model, retries = 2)`. If schema parsing fails or the model lacks JSON schema support, it automatically falls back to plain-text `requestLLMWithoutTools()`.
  - **Missing Data Handling**: UI and mappers handle missing titles and unknown authors gracefully.
- **LLM Error Handling Pipeline**:
  - **`LlmErrorParser`**: Sanitizes raw client responses and extracts nested JSON errors from various providers (OpenRouter, OpenAI, Anthropic, Gemini, Ollama), removing technical prefixes like `Error from client:`, `Status code: -1`, and internal routing metadata.
  - **Domain Mapping**: Converts parsed errors into typed `SummaryException` subclasses (`AccessDeniedException`, `ModelNotFoundException`, `IncorrectKeyException`, `RateLimitException`, `LlmServerException`).
  - **Presentation Layer**: UI layers consume `ErrorMessage` composable and `resolveUserErrorMessage()` extension for clean, human-readable error banners while logging full tracebacks to Logcat.
- **Prompt Architecture**:
  - Default prompt in `Prompts.kt` (`defaultSystemPromptPlaceholder`) prunes transcript noise (sponsors, subscribe/like appeals, conversational filler), enforces objective reporting without meta-announcements, and preserves interpolation tokens (`[Language instructions]`, `[Length instructions]`).

### Technology Stack & Key Dependencies
- **Language**: Kotlin 2.4.x
- **UI Framework**: Jetpack Compose with Material 3 Expressive (`1.5.0-alpha26` for expressive features)
- **Dependency Injection**: Dagger / Hilt
- **Database**: Room (SQLite) 3.0.x with Paging 3
- **Networking**: Ktor Client 3.x
- **LLM Integration**: Koog library (`ai.koog:koog-agents`, client executors for OpenAI, Gemini, Anthropic, DeepSeek, Mistral, Qwen, Ollama, OpenRouter)
- **HTML Parsing**: Jsoup
- **Image Loading**: Coil (`io.coil-kt:coil-compose`)
- **Async**: Kotlin Coroutines + Flow
- **ML Kit**: Text recognition from images (Google Play Services / standalone bundled)

---

## Code Structure

### Build Flavors & Distribution
The app defines two product flavors under the `distribution` dimension (`app/build.gradle.kts`):
- **`gms`**: Uses Google Play Services ML Kit (`com.google.android.gms:play-services-mlkit-text-recognition`). Smaller APK size, requires Google Play Services (no Play Store release: the app is for personal use only).
- **`standalone`**: Bundles ML model in the APK (`com.google.mlkit:text-recognition`). Larger package size, functions offline without Google Play Services.

### Project Structure

#### Core Application (`app/src/main/kotlin/io/github/utubesummary/`)
- **`App.kt`**: Application entry point with `@HiltAndroidApp`
- **`MainActivity.kt`**: Main activity handling deep links, share intents, and navigation
- **`InstantSummaryActivity.kt`**: Overlay activity for instant summarization via share sheet or text selection (its dialog is `ui/page/instant/InstantSummaryDialog.kt`)
- **`IncomingShare.kt`**: Pure rules for what a share intent asks to summarize and when the app starts by itself (used by both activities)
- **`SummaryHandoff.kt`**: Passes a finished summary from the instant dialog to the main activity in memory

#### Dependency Injection (`di/`)
- **`AppModule.kt`**: Provides Room database, DAOs, LLM handler, and Ktor HTTP client
- **`RepositoryModule.kt`**: `@Binds` domain repository interfaces to data layer implementations

#### Domain Layer (`domain/`, `model/`, `exception/`)
- **`domain/usecase/`**: Discrete business operations
  - `SummarizeContentUseCase.kt`: Content resolution, provider selection, LLM execution, history persistence
  - `GetHistorySummariesUseCase.kt`: Filtered and searched history streams
  - `DeleteHistorySummaryUseCase.kt`: History entry deletion
  - `RestoreHistorySummaryUseCase.kt`: History entry restoration
  - `UpdateProviderConfigUseCase.kt`: URL normalization, model management
  - `GetOnboardingStatusUseCase.kt`: Onboarding status observation stream
  - `SetOnboardingStatusUseCase.kt`: Onboarding completion persistence
  - `GetUserSettingsUseCase.kt`: Reactive user preferences and provider configs stream
  - `UpdateUserPreferencesUseCase.kt`: User settings mutations and prompt defaults
- **`domain/repository/`**: Domain contracts for data access
  - `HistoryRepository.kt`: History repository contract
  - `UserPreferencesRepository.kt`: User settings contract
  - `AIProviderConfigRepository.kt`: AI provider credentials contract
- **`domain/provider/`**: System capability abstractions
  - `DocumentMetadataProvider.kt`: File name resolution
  - `AppLocaleProvider.kt`: Locale resolution
  - `Clock.kt`: `Clock` and `IdGenerator` (time and ids are injected, with system defaults)
  - `IoDispatcher.kt`: qualifier for the IO dispatcher that use cases receive
- **`model/`**: Pure domain models without framework annotations
  - `ExtractedContent.kt`, `HistorySummary.kt`, `LlmSummaryResponse.kt`, `ProviderConfig.kt`, `SummaryData.kt`, `SummaryLength.kt`, `SummaryOutput.kt`, `SummarySource.kt`, `SummaryType.kt`, `UserPreferences.kt`, `UserSettings.kt`, `VideoSubtype.kt`
- **`exception/`**: Custom exceptions hierarchy (`SummaryException.kt`) and error parsing (`LlmErrorParser.kt`)

#### Data Layer (`data/`)
- **`local/database/`**: Room database, DAOs, entities, and mappers
  - `AppDatabase.kt`, `HistoryDao.kt`, `AIProviderConfigDao.kt`
  - `entity/`: `HistoryEntity.kt`, `AIProviderConfigEntity.kt`
  - `mapper/`: `HistoryMapper.kt`
- **`converters/`**: Room type converters
- **`local/datastore/`**: User preferences ProtoBuf DataStore and serializer
- **`provider/`**: Android-backed system providers (`AndroidDocumentMetadataProvider.kt`, `AndroidAppLocaleProvider.kt`)
- **`repository/`**: Implementations of domain repository interfaces
  - `HistoryRepositoryImpl.kt`
  - `UserPreferencesRepositoryImpl.kt`
  - `AIProviderConfigRepositoryImpl.kt`

#### Background work and video card (0.9.0)
- **`domain/provider/RequestRunner.kt`**: `RequestRunner` / `ScopedRequestRunner` run every model request (summaries on Home and in the instant dialog, questions on Home and in History) in an app-wide scope, so a request outlives the screen; `SummaryViewModel` and `HistoryChatViewModel` start it with `start(kind, label) { useCase(...) }` and wait for it with `await()` (cancelling the wait does not cancel the request; only `RequestRun.cancel()` / `cancelAll()` do; a request cancelled from the notification ends the wait normally, `isCancelled`). `RequestObserver` is the Android hook
- **`data/work/RequestForegroundService.kt`** (foreground service `dataSync`, not exported; ongoing notification with Cancel, channels `work` / `result`) + **`data/provider/AndroidRequestObserver.kt`** (starts the service, "ready" / "failed" notifications when `ProcessLifecycleOwner` is not STARTED and `UserPreferences.backgroundNotifications`; a finished summary is handed to `MainActivity` through `SummaryHandoff`) + `ui/component/NotificationPermission.kt` (asked once at the first Summarize: `notificationPermissionAsked`; Settings → Display switch); `di/AppModule.kt` installs `HttpTimeout` (connect 30 s, socket `MODEL_TIMEOUT_MILLIS`) and provides the runner; `SummaryException.ConnectionLostException` (reset / aborted / silent connection)
- **Video card**: `model/LinkPreview.kt`, `domain/provider/VideoInfoProvider.kt` + `data/provider/YouTubeOEmbedVideoInfoProvider.kt` (oEmbed, 8 s, last 50 in memory), `domain/usecase/GetLinkPreviewUseCase.kt` (same `classifySummarySource` rules as Summarize; nothing fetched when `showThumbnails` is off), `SummaryViewModel.previewState` (400 ms debounce, `onInputChanged`), `vm/LinkPreviewViewModel.kt`, `ui/component/VideoPreviewCard.kt` (`VideoPreviewCard`, `LoadedVideoPreviewCard`) on Home, in `SummaryResultSection` and in `HistoryDetailContent`

#### Profiles and logs (0.10.0)
- **Prompt tokens** (`llm/Prompts.kt`: `LANGUAGE_TOKEN`, `LENGTH_TOKEN`, `ADDITIONAL_TOKEN`, `generateFinalPromptString`): a profile text gets the length sentence and the user's additional instructions only where it holds `[Length instructions]` / `[Additional instructions]` (the presets end with the latter, Quick Brief has the former; the Default prompt has the length token and takes the additional text at its end). `usesStructuredOutput` is true for the Default profile only (the stored `structuredOutput` of a profile is kept in files but unused); `supportsLength(profile)` / `acceptsAdditionalInstructions(profile)` in `domain/usecase/ResolveProfiles.kt` decide the Home length buttons (`SettingsUiState.lengthOptionsApply`) and the Advanced Setup hints
- **Log files** (Settings → Data → Logs): `util/AppLog.kt` (`LogSink`, `AppLog.sink`) → `data/provider/FolderLogWriter.kt` (one `app-YYYY-MM-DD.log` per day in a folder chosen with the folder picker, written through `SafTreeFolder.append` (`SafLogFolder`), batched once a second, `problem` flow, cleanup by `domain/logging/LogFiles.kt` `logFilesToDelete`: days and MB); `model/LogLevel.kt` (a level records itself and the more serious ones); `UserPreferences.logEnabled/logLevel/logFolderUri/logKeepDays/logKeepMb`; `ui/page/settings/LogsScreen.kt` + `vm/LogsViewModel.kt` + `domain/usecase/LogSettingsUseCase.kt`; the model requests (`domain/provider/LlmDebugLog.kt`, written by `SummarizationStrategy` / `LLMHandler.askQuestion`) are entries at the Debug level only, with the whole system prompt (`llm/DebugLogFormat.kt` cuts long texts)

#### Progress steps and the retry (0.13.1)
- **`model/SummarizationPhase.kt`** (`STARTING`, `FETCHING_TRANSCRIPT`, `FETCHING_PAGE`, `READING_DOCUMENT`, `PREPARING_TEXT`, `WAITING_FOR_MODEL`, `ASKING_AGAIN`, `RETRYING`) + `SummarizationStep` (phase, `startedAt`, characters, model, `previousSeconds`) in `llm/SummarizationProgress.kt` (`step`, `report`), reported by the nodes of `SummarizationStrategy` (`onPhase(phase, characters, model, previousSeconds)`), observed by `ObserveSummarizationPhaseUseCase` → `SummarizationState.step`, shown by `ui/component/SummarizationStatus.kt` (+ `ElapsedSeconds.kt`: seconds from 3 s, hint from 45 s) on Home and in the instant dialog; `ChatState.askingSince` gives the questions their seconds.
- **`llm/RequestTimeout.kt`**: `retryOnceIfDropped(what, onRetry) { … }` sends a summary request and a question once more when the connection was dropped (`isDroppedConnection`, only that: no timeout of ours, no HTTP status, no cancel), logs `ModelRequest` lines with the seconds and `describeChain()`, and ends with a `ConnectionLostException` whose details name both tries. Koog installs its own `HttpTimeout` (900 s) over the client of `AppModule`, so our values are not what cuts a request after about 100 s (that is outside the app).

#### Questions kept in History (0.12.0 local, 0.13.0 sync)
- **0.13.0 (sync)**: `model/SyncFile.kt` (`SyncQuestion`, `SyncQuestionDeletion`, `SyncFile.questions/questionDeletions`, `SyncFooter.questions/questionDeletions`, mappers; keys re-computed with `canonicalEntryKey`) + `SyncFileCodec.kt` (`SyncFileWriter.question/questionDeletion`, decode and footer counts) + `SyncFileStreams.kt` (`writeSyncFile(..., questions, questionDeletions)`, `syncLines`) + **`domain/sync/QuestionMerge.kt`** (`mergeQuestions`, pure: union by id, deletions by id final, entry tombstones cut older questions, hidden orphans 365 days) + `HistoryQuestionRepository` (`getAll`, `getDeletions`, `applySync`, `recordDeletions`, `pruneDeletions`; `delete` remembers a deletion in `history_question_deletions`, Room v7) used by `SyncHistoryUseCase` (merge after the History, write with the own file), `SnapshotUseCases` (daily snapshot, before-restore copy, **restore**: `planQuestionRestore` in `RestorePlan.kt` deletes every current question and writes the snapshot's with new ids dated after the restore), `ForgetSyncDeviceUseCase`, `MaintainStorageUseCase`; the repository tells `SyncChangeListener` about asking and deleting; **`docs/SYNC_PROTOCOL.md`** has 4.8/4.9, section 8 "Merging questions", the reference JavaScript (`mergeQuestions`), vectors 13.2b and scenarios 14-20 (run with Node 22)
- **0.12.0 (local)**: `model/HistoryQuestion.kt` (`newQuestionId`, `searchText`) + Room v6 (`history.entryKey`, table `history_questions`, `HistoryQuestionDao`, `HistoryQuestionEntity`, migration in `di/AppModule.kt`, copy of a v5 database before the upgrade) + `domain/repository/HistoryQuestionRepository.kt` / `data/repository/HistoryQuestionRepositoryImpl.kt` + **`domain/usecase/KeptQuestions.kt`** (`keyOfInput` with the Summarize classification, `save` when the answer arrives, `delete`/`restore`, `counts`) used by `SummaryViewModel` (Home: `currentEntryKey`, `loadKept`, `deleteQuestion`, `deletedQuestions` for the Undo snackbar) and `HistoryChatViewModel` (`open(entry)` loads kept turns, `deleteQuestion`, `undoDeleteQuestion`); `DeleteHistorySummary(ies)UseCase` delete an entry's questions and return them (`HistorySummary.questions`, only filled on a deleted entry) so `RestoreHistorySummaryUseCase` puts them back; the History search (`HistoryDao.getSummaries`) also matches `history_questions.searchText`; the list shows `plurals historyQuestionCount` (`HistoryViewModel.questionCounts`); `QuestionSection` shows date, provider/model, copy and delete
- **`docs/SAVED_QUESTIONS.md`**: the specification, written with the Chrome add-on (confirmed by the owner 2026-12-24): every answered question is kept with its History entry, shown again, deletable with Undo, searchable, counted in the list, and synced as the new line kinds `question` and `questionDeletion` of format 2. The sync part changes `docs/SYNC_PROTOCOL.md` (same commit as the code); the add-on copies the new protocol unchanged.

#### Transcript and conversation export (0.11.0)
- **`model/Transcript.kt`** (`toMarkdown`) + **`domain/usecase/GetTranscriptUseCase.kt`** (`forInput`: the content in `SourceTextStore`; `forEntry`: `loadEntrySourceText`, shared with `AskAboutHistoryEntryUseCase`: pasted text, saved text, memory, or fetched again; `isAvailable`: a document needs its saved text) + `SummaryViewModel.loadTranscript` / `HistoryChatViewModel.transcriptOf` + **`ui/component/TranscriptMenu.kt`** (chip with Copy / Share / Save)
- **`ui/component/TextExport.kt`** (`shareTextOrFile`: text up to `MAX_SHARE_TEXT_CHARS`, longer as a file through the `FileProvider` of the manifest, `res/xml/file_paths.xml` = `cache/shared/`; `MAX_COPY_CHARS`) + **`ConversationExportButtons.kt`** (below the answers in `QuestionSection`: copy / share / save of `conversationShareText` = `summaryShareText` + "## Questions")

#### History sync (opt-in, see `docs/user_guide.md` 8.9)
- **`docs/SYNC_PROTOCOL.md`**: the sync format 2 as a contract for other implementations (the Chrome add-on): fields, keys, merge, checksum, reference JavaScript and test vectors. **A change of the sync file format, the entry key rules or the merge rules must update this document and its vectors in the same commit** (and the header `format` number if old readers must stop).
- **`domain/sync/HistoryMerge.kt`**: pure merge of this device's History with the other devices' files and the remembered deletions; **`SyncFileCodec.kt`**: the readable file (`model/SyncFile.kt`): format 2 (0.4.0) is JSON Lines — a `header` line, one `entry` / `deletion` / `profile` / `profileDeletion` object per line, an `end` footer with the counts and a SHA-256 digest; `SyncFileWriter` writes it a line at a time (`domain/sync/SyncFileStreams.kt` pages the History from the database, `HistoryRepository.forEachSummaryPage`), `SyncFileCodec.decode` reads it line by line and still reads format 1 (one pretty JSON object); a file without a matching footer is `Invalid` (half-written); `SyncFolder.openRead/openWrite` stream the files
- **One entry = one video = its newest summary** (0.3.0): `model/HistoryResults.kt` (`newestResultOrder`, `latestOnly()`); the merge, `HistoryRepositoryImpl.saveSummary` and `planRestore` keep only the newest summary of an entry; `domain/usecase/CollapseHistoryUseCase.kt` joins doubles and cuts old entries once at app start (`UserPreferences.historyLatestOnly`, without deletion records)
- **`domain/usecase/SyncHistoryUseCase.kt`**: reads the other devices' files, merges, writes this device's own file; **`SyncSetupUseCases.kt`**: folder check, turn on, **Sync now** (single flight), rename, turn off
- **`domain/provider/SyncFolder.kt`** / **`data/provider/SafSyncFolder.kt`**: the shared folder through the Storage Access Framework; deletions are remembered in the `history_deletions` table (a year)
- **`domain/sync/SyncTrigger.kt`**: when it syncs by itself (app foreground after 5 min, 60 s after a change, at once on leaving the app with a change pending); the repository tells it about user changes (`SyncChangeListener`), never about sync results
- **`domain/provider/SyncScheduler.kt`** / **`data/provider/WorkManagerSyncScheduler.kt`** / **`data/work/SyncWorker.kt`**: one unique WorkManager job (network constraint, Wi-Fi only switch), no retry by itself; the worker reaches `SyncNowUseCase` through a Hilt entry point
- **`domain/usecase/SnapshotUseCases.kt`**: daily snapshot after a successful sync (`SnapshotHistoryUseCase`, `snapshot-YYYY-MM-DD.json`, retention in `domain/sync/SnapshotRetention.kt`: the 3 newest, `SNAPSHOTS_KEPT`), list, read, **Restore**; **`domain/sync/RestorePlan.kt`**: a restore records an entry deletion at time T for every current entry and re-stamps the snapshot's summaries and pins after T, so the other devices follow at the next merge (`HistoryRepository.restoreHistory`); the copies before a restore are `snapshot-before-restore-YYYY-MM-DD-HHmmss.json` (UTC, the last 3 kept, `beforeRestoreCopiesToDelete`; the single `snapshot-before-restore.json` of 0.4.x is still listed); only `history-<id>.json` whose header `deviceId` equals the id is a device (`syncFileDeviceId`), copies get `SyncNotice.DuplicateFile`; a remote file written > 10 min ahead gives `SyncNotice.ClockAhead`; a sync that takes more than 4 minutes is given up (`SYNC_TIMEOUT_MILLIS`)
- **`domain/sync/ProfileMerge.kt`**: profiles travel in the same files (`SyncFile.profiles`, `profileDeletions`; `ProfileEntry.updatedAt`, `UserPreferences.profileDeletions`): newest edit wins, a deletion removes what is not newer, merged inside `SyncHistoryUseCase` through `UserPreferencesRepository.updateProfileSync`
- **`domain/usecase/SyncDeviceUseCases.kt`** + **`ui/page/settings/DevicesScreen.kt`** / **`vm/DevicesViewModel.kt`**: list the other devices' files and **Forget** one (sync, take over its deletions, delete the file, sync)
- **`domain/usecase/BackupUseCases.kt`**: optional second folder (`@BackupFolder SyncFolder`, `data/provider/SafSyncFolder.kt` has `SafTreeFolder`, `SafSyncFolder`, `SafBackupFolder`) that receives the daily snapshots after a successful sync; the Snapshots screen lists and restores from both
- **`ui/page/settings/SnapshotsScreen.kt`** + **`vm/SnapshotsViewModel.kt`**: the Snapshots screen
- **`ui/page/settings/SyncScreen.kt`** + **`vm/SyncViewModel.kt`**: the Sync screen

#### Backup and folder access (0.4.1)
- **`AndroidManifest.xml`**: `android:allowBackup="false"` (kept by `ManifestRulesTest`): no Google backup and no phone-to-phone transfer, so the sync device id, the folder address and the keys are never restored onto another install; a new phone gets its History through the sync folder (`docs/user_guide.md` 8.11)
- **`SyncFolderAccess.hasAccess`** (`SafSyncFolder`: `persistedUriPermissions`) fills `SyncSettings.folderAccessLost` / `backupFolderAccessLost`; the Sync screen shows "Access lost: tap to choose the folder again"

#### Search (0.4.0)
- **`model/SearchText.kt`**: `normalizeForSearch` (lower case, no accents, one sigma) and `HistorySummary.searchText()`; stored in `HistoryEntity.searchText` (database version 5, migration in `di/AppModule.kt`; rows from before are filled in by `ensureDeduplicated`); `HistoryDao.getSummaries` searches only this column and the query is normalized the same way; `data/provider/DatabaseBackup.kt` saves a copy of a version 4 database (`noBackupFilesDir/db_backup/`) before the upgrade

#### Storage (0.3.1)
- **`domain/usecase/MaintainStorageUseCase.kt`**: at every start after `CollapseHistoryUseCase` (`App.kt`): prune deletions older than a year, `SweepSavedTextsUseCase`, then `DatabaseMaintenance.compactIfWorthIt()` (`domain/provider/StorageProviders.kt`, `data/provider/SqliteDatabaseMaintenance.kt`: own connection, `VACUUM` only when `isCompactionWorthIt` (`model/DatabaseCompaction.kt`: > 20 % or > 5 MB free) and the disk has room, then `wal_checkpoint(TRUNCATE)`); `SyncNowUseCase` runs the sweep after every successful sync (`afterSync`)
- **`ui/page/settings/StorageScreen.kt`** + **`vm/StorageViewModel.kt`** + **`domain/usecase/StorageUseCases.kt`**: sizes of the database, the saved texts and the image cache (`ImageCacheStorage`, `data/provider/CoilImageCacheStorage.kt`; the Coil disk cache is 150 MB, `App.kt`), Clear image cache
- **`domain/usecase/ExportSavedTextsUseCase.kt`**: ZIP of the saved texts through `BinaryFileWriter` (button on the Saved texts screen); answers carry `HistoryAnswer.Answer.textCut` when the saved text reached `MAX_SAVED_TEXT_CHARS`

#### Sync notice (0.8.0)
- **`model/SyncStatus.kt`** (`withSyncStatus`: the failure counter, `syncLastSuccessTime` and the dismissal in `UserPreferences`, shared by the repository and the test fake) + **`domain/sync/SyncProblem.kt`** (`shouldShowSyncProblem`: 3 failures in a row, or a failure with the last success 24 h old) + **`domain/usecase/SyncProblemUseCases.kt`** + **`vm/SyncProblemViewModel.kt`** + **`ui/component/SyncProblemCard.kt`** on the Home screen; release routine in `docs/RELEASE_CHECKLIST.md`

#### Logs (0.7.1)
- **`util/AppLog.kt`** + **`util/LogRedaction.kt`** (`redactForLog`): every log call goes through `AppLog` (no direct `android.util.Log`); release builds hide links (host stays), paths, file names, tokens and key parameters, also in exception messages (stack frames are kept); debug builds log everything; `RedactForLogTest`

#### Settings file (0.7.0)
- **`model/SettingsFile.kt`** (format 1, every setting optional) + **`domain/settings/SettingsTransfer.kt`** (`buildSettingsFile`, `SettingsFileCodec`, `sanitized()`, `describe()`) + **`domain/usecase/SettingsFileUseCases.kt`** (`ExportSettingsUseCase`, `ReadSettingsFileUseCase`, `ApplySettingsImportUseCase`) + **`vm/SettingsFileViewModel.kt`** + **`ui/page/settings/dialog/ImportSettingsDialog.kt`**: Settings → Data → Export / Import settings; the file never holds API keys, the BiliBili login, onboarding or sync/backup state (a unit test checks the text); import replaces what the file holds, keeps the keys of the phone and merges profiles with `mergeProfiles`

#### Ask about History entries
- **`domain/provider/SourceTextArchive.kt`** / **`data/provider/FileSourceTextArchive.kt`**: the extracted text of each link entry, one file per `historyEntryKey` in `noBackupFilesDir/source_texts` (outside the backup, never in sync files or snapshots), cut at 1,000,000 characters; saved by `SummarizeContentUseCaseImpl` and `UpdateHistoryEntryUseCaseImpl` when `UserPreferences.keepSourceText` is on, deleted by the delete use cases and by `SweepSavedTextsUseCase` at app start
- **`domain/usecase/AskAboutHistoryEntryUseCase.kt`**: text of the entry itself (pasted text), saved text, memory, or fetched again (`LlmGateway.extractContent`) and saved; `SourceUnavailable` lets the UI offer an answer from the stored summaries (`summaryOnly`)
- **`vm/HistoryChatViewModel.kt`**: one session-only conversation per entry id; the box is the shared `QuestionSection` at the end of `HistoryDetailContent`; **`ui/page/settings/SavedTextsScreen.kt`** + **`vm/SavedTextsViewModel.kt`**: switch, usage and Clear

#### LLM Integration (`llm/`)
- **`LLMHandler.kt`**: Slim facade coordinating executor caching, configuration, tool registration, and agent invocation
- **`LLMExecutorFactory.kt`**: Factory and LRU cache (`MAX_EXECUTOR_CACHE_SIZE`) for Koog `PromptExecutor` instances
- **`AgentConfigFactory.kt`**: Model ID resolution and `AIAgentConfig` construction
- **`SummarizationStrategy.kt`**: Koog strategy graph (`summarization_router_strategy`), tool extraction dispatch, structured output execution, and fallback
- **`AIProvider.kt`**: Provider definitions (OpenAI, Gemini, Claude, DeepSeek, etc.)
- **`Prompts.kt`**: Prompt templates with transcript noise and sponsor filtering
- **`CustomModel.kt`**: Custom model configuration
- **`GeminiSanitizingHttpClientEngine.kt`**: Engine decorator for Google Gemini compatibility
- **`tools/`**: Extraction tools
  - `YouTubeTranscriptTool.kt`: YouTube transcript extraction
  - `BiliBiliSubtitleTool.kt`: BiliBili subtitle extraction
  - `ArticleExtractorTool.kt`: Web article content extraction
  - `FileExtractorTool.kt`: Document parsing
  - `YouTubeClient.kt`: client identities (`ANDROID_LEGACY`, `ANDROID_FULL`, `IOS`), the ordered `YOUTUBE_ATTEMPTS`, request body/headers, `PlayerOutcome` and error mapping
  - `YouTubeFallback.kt`: pure `runAttempts` policy (first success wins; restriction, no subtitles and extraction failure are told apart)

#### ViewModels (`vm/`)
- **`AppViewModel`**: App-level lifecycle, onboarding status (`isOnboarded`), intent routing
- **`SettingsViewModel`**: App configuration, AI provider credentials, model management, appearance
- **`SummaryViewModel`**: Summarization state, length result caching, invokes `SummarizeContentUseCase`
- **`HistoryViewModel`**: Reactive search query, history filtering, deletion and restore
- **`UiState.kt`**: State classes for UI rendering (`SettingsUiState`, `SummarizationState`, `AppStartAction`)

#### UI Layer (`ui/`)
- **`AppNavigation.kt`**: Navigation graph setup
- **`Nav.kt`**: Route definitions
- **`page/`**: Screen composables & page-specific subcomponents (`home/`, `history/`, `settings/`, `onboarding/`)
  - `HomeScreen.kt`: Main summary screen (state and launchers); `HomeContent.kt` lays out the input and result (one column, or two on wide screens); `HomeActions.kt` holds the action bundle and picker types; `ResultStaleness.kt` decides when a result is out of date
  - `HistoryScreen.kt`: History browser with paging (list and detail side by side on wide screens); `section/HistorySections.kt` holds the grouping rules; `sheet/HistoryDetailSheet.kt` the bottom sheet and the shared `HistoryDetailContent`
  - `SettingsScreen.kt`: App configuration
  - `AdvancedSetupScreen.kt`: Advanced prompt setup
  - `OnboardingScreen.kt`: First-run setup
  - `BilibiliLoginScreen.kt`: BiliBili authentication sheet
- **`component/`**: Global reusable UI components (`SummaryCard`, `SummaryActionButtons`, `SummaryCardRules`, `WindowLayout` (wide-layout rule and width constants), `SpeechChunks`, `ContentBadge`, `ErrorMessage`, `LlmSwitcher`, `LlmIndicator`, `LogoIcon`, `ClickablePasteIcon`)
- **`theme/`**: Material 3 theming (colors, typography, theme)

---

## Supported Content & LLM Providers

### Supported Content Types

| Type            | Source       | Processing Method                                 |
|-----------------|--------------|---------------------------------------------------|
| YouTube videos  | Video URL    | Transcript extraction via `YouTubeTranscriptTool` |
| BiliBili videos | Video URL    | Subtitle extraction via `BiliBiliSubtitleTool`    |
| Articles        | URL          | Content extraction via `ArticleExtractorTool`     |
| Images          | File / URI   | ML Kit text recognition (flavor-dependent)        |
| Documents       | File / URI   | File parsing via `FileExtractorTool` (PDF, DOCX)  |
| Text            | Direct input | Direct LLM processing                             |

### Supported LLM Providers

- **OpenAI**
- **Gemini**
- **Claude**
- **DeepSeek**
- **Mistral**
- **Ollama**
- **LM Studio** (URL + optional token)
- **Custom Provider** (any OpenAI-compatible endpoint: URL + optional token)
- **OpenRouter**
- **DashScope (Qwen)**
- **NVIDIA** (hosted models of build.nvidia.com, OpenAI-compatible)
- **Bedrock**
- **Custom models** (OpenAI-compatible endpoints)

### Code Style
- Follow [Kotlin Android Style Guide](https://developer.android.com/kotlin/style-guide)
- Keep code structure as simple as possible
- Follow Android best practices

### Architecture Patterns
- **Layered Architecture & UDF**: UI Layer (Compose + ViewModels with StateFlow), Domain/Model Layer (`model/`, `exception/`), and Data Layer (`data/repository/`, `data/local/`).
- **Repository Pattern**: Repositories act as the Single Source of Truth (SSOT). ViewModels never interact directly with DAOs, DataStores, or raw network clients.
- **Dependency Inversion**: Models and domain logic are decoupled from UI and ViewModel layers.
- **Component Placement Conventions**:
  - **Global Reusable Components**: Place in `ui/component/` (e.g. `SummaryCard`, `LlmSwitcher`, `LlmIndicator`, `LogoIcon`, `ClickablePasteIcon`).
  - **Page-Specific Components**: Place alongside the screen in `ui/page/` (or `ui/page/<feature>/`) scoped specifically to that screen/feature (e.g. `BilibiliLoginScreen.kt` sheet).
- **Custom Exceptions**: Centralized in `exception/SummaryException.kt` with string resource localization support.

### Key Configuration Files
- **`build.gradle.kts`**: Root build file defining build plugins (AGP, Kotlin, KSP, Hilt).
- **`app/build.gradle.kts`**: App build configuration (Min SDK: 33, Target SDK: 37, Java 25 toolchain, flavors, packaging).
- **`gradle/libs.versions.toml`**: Centralized version catalog for dependencies and plugins.
- **`local.properties`**: Local Android SDK paths (not tracked in git).
- **`keystore.properties`**: Release signing credentials (not tracked in git).

### Build & Packaging Notes
- **ProGuard / R8**: Release builds enable minification and resource shrinking with rules in `app/proguard-rules.pro`.
- **Packaging Exclusions**: Certain license and netty property files are excluded from the APK in `packaging.resources`.
- **Lint**: `MissingTranslation` rule is disabled in `app/build.gradle.kts`; instead `StringResourcesTest` fails the Build when a language (ar cs de es fr it ja pt tr uk zh) lacks a string of `values/strings.xml`, has an extra one, or differs in placeholders: every new string goes into all 12 files in the same commit (machine translation; `translatable="false"` for names).
- **Release**: `docs/RELEASE_CHECKLIST.md` lists what to check. `CHANGELOG.md` will cover the whatsnew for each release, it MUST be within 500 characters for each version (`ChangelogRulesTest` fails the Build when the section of the current version is missing, empty or longer, or a version heading appears twice). Write the section for the new version before tagging: the release workflow (`.github/scripts/release-notes.sh`) publishes it as the release description; without one it falls back to the commit subjects since the previous tag.
