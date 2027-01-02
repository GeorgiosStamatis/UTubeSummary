# Release checklist

What to do before and after tagging a release. The numbers refer to [back_log.md](back_log.md) and
[MANUAL_TESTS.md](MANUAL_TESTS.md).

## 1. Dependencies (back log 39)
Dependabot opens pull requests once a month, grouped (`androidx`, `kotlin`, `ktor`, `koog`, `google-and-hilt`, and
one for GitHub Actions; at most 5 open at a time, see `.github/dependabot.yml`).
- Read the open pull requests. Merge those whose **Build** is green; the **Release smoke test** runs after the merge.
- The **Emulator tests** skip Dependabot's pull requests. If an update could change how the app looks or behaves,
  start them first (**Actions → Emulator tests → Run workflow**, on that branch) and look at the screenshots.
- Look twice at these, they have a history of breaking things: **Koog** (the LLM agents, a new version can change
  models and prompts), **Material 3** (a beta or alpha version is in use on purpose, see `libs.versions.toml`),
  **Room** (database format), **WorkManager** (pinned at 2.10.0 until a newer one is tried on a device), **Kotlin and
  KSP** (they must match).
- A grouped pull request that fails because of one library: split it by hand (close it, update the others).

## 2. Before the tag
1. `CHANGELOG.md` has a section for the new version, at most 500 characters (`ChangelogRulesTest` checks it in the
   Build). The release workflow publishes it as the release description.
2. `app/build.gradle.kts`: `versionName` and `versionCode` are raised. Every new string exists in all 12 `strings.xml` files (`StringResourcesTest` fails the Build otherwise).
3. **Build** and **Release smoke test** are green on the commit that will be tagged (gms and standalone, with the
   screen tour and the upgrade check).
4. The manual cases of the areas that changed (P0 and P1 first), on a phone. Always one live check of YouTube
   (4.1, 4.5, 4.7): extraction can break at any time (item 28; client versions are in `YouTubeClient.kt`).
5. If the database changed: `upgrade-test.sh` tested it; also try an upgrade over your own data once.

## 3. Tag and after
1. Merge to `main`, then tag `v<version>`; the Release workflow builds both APKs and the release notes.
2. Check the release page: the notes are the new CHANGELOG section, two APKs are attached.
3. Install over the previous version on your phone and open History, Settings and Sync once.

## 4. The signing key
The key lives in the GitHub secrets (`KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD`, `STORE_PASSWORD`). The Release
smoke test uses it in the **gms** job only (the upgrade test must install over the real previous release); the
standalone job signs with a key made for the run. Review this before the repository becomes public (back log 41).
