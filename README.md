# Pocket Claude (Pocket Claude Code)

A native Android AI coding workspace, mobile-first diff/code viewer, and GitHub workflow controller built in **Kotlin + Jetpack Compose**—engineered so heavy APK/project compilation runs in **GitHub Actions** rather than heating your phone.

## Core Features

1. **Encrypted Key & Model Vault**
   - Stores API keys, custom base URLs, and GitHub Personal Access Tokens locally inside `EncryptedSharedPreferences` (`AES256_SIV` keys / `AES256_GCM` values) backed by an **Android Keystore AES-256-GCM** `MasterKey`.
   - Supports **Anthropic**, **OpenAI**, **DeepSeek**, and **OpenRouter** (plus custom compatible endpoints).
   - Configurable per-task model profiles (`Fast / Low-Cost`, `Deep Reasoning`, `Custom`), real-time **OkHttp SSE streaming** (`okhttp-sse`) with collapsible reasoning traces, and monthly token/USD spend warnings with optional hard-stop caps.

2. **Reusable Prompt & Skill Manager**
   - Create, edit, tag, search, and toggle reusable System Prompts, Coding Rules, and Context Templates (`{{repo}}`, `{{branch}}`, `{{file_path}}`, `{{file_preview}}`) into active sessions.
   - Local **JSON** and **Markdown** export/import via Android Storage Access Framework or clipboard.

3. **Mobile-First Diff & Code Viewer**
   - Parses AI-generated unified diffs, multi-file `diff --git` patches, GitHub PR diffs, and fenced code blocks (` ```lang:path `).
   - Switch between **Unified**, **Side-by-Side**, and **Code** views with syntax highlighting, file status/search filters, hunk jump navigation, Copy, and **Apply** directly to the staged working tree.
   - Adaptive split-pane layout on wide screens and hardware keyboard/mouse shortcuts:
     - `Ctrl + Enter`: Send prompt
     - `Ctrl + 1..5`: Switch tabs (`Workspace`, `Diffs`, `Skills`, `GitHub`, `Vault`)
     - `Ctrl + F` / `Ctrl + K`: Focus search / file filter
     - `Ctrl + D`: Toggle Unified vs Side-by-Side diff view
     - `Ctrl + Tab` / `Ctrl + Shift + Tab`: Cycle files or tabs
     - `Alt + Left` / `Alt + Right`: Previous / Next hunk
     - `Ctrl + /`: Show shortcuts cheat sheet

4. **GitHub Remote Workflow Bridge**
   - Authenticate with a GitHub PAT (`repo`, `workflow` scopes) to browse repos, branches, files, and PR/branch compare diffs.
   - Stage applied diffs and commit atomically across multiple files via the Git Data API, create branches, and open Pull Requests.
   - Trigger (`workflow_dispatch`), re-run, cancel, and auto-poll **GitHub Actions** runs, jobs, and build artifacts.

## Architecture

- **MVVM + Repository Pattern + Manual `AppContainer` DI**
- **Networking**: Retrofit 2.11 (`converter-kotlinx-serialization`) + OkHttp 4.12 + `okhttp-sse`
- **Persistence**: Room (`chat_sessions`, `chat_messages`, `prompt_skills`, `model_profiles`, `usage_records`) + Jetpack `DataStore` + `EncryptedSharedPreferences`
- **Tests**: Pure-Kotlin domain parsers and `MockWebServer` SSE/GitHub tests under `app/src/test`

## Cloud Builds & Releases (`.github/workflows/main.yml`)

Every push/PR to `main` runs `testDebugUnitTest`, `lintDebug`, `assembleDebug`, and `assembleRelease` on GitHub Actions using Gradle `8.10.2`.
Pushing a `v*` tag (or dispatching `main.yml` with `create_release: true`) automatically publishes a GitHub Release containing the Debug APK, Release APK, and source archives.

- Download prebuilt APKs from the repository **Releases** section (`PocketClaude-*-release.apk` is R8-optimized and signed for direct installation on Android 8.0+ / API 26+).
- To sign release APKs with your own production keystore in CI, configure `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` in repository secrets (otherwise CI falls back cleanly to debug signing so the release APK stays directly installable).

## Security Principles

- Never commit API keys, access tokens, private keys, or production secrets.
- Credentials remain encrypted on-device in Android Keystore / `EncryptedSharedPreferences` and are sent only to your configured model or GitHub endpoints.
- See [SECURITY.md](SECURITY.md) for vulnerability reporting and [CONTRIBUTING.md](CONTRIBUTING.md) for contribution guidelines.

## Licensing & Affiliation

Licensed under the [MIT License](LICENSE).

“Claude” is a product name associated with Anthropic. This is an independent project and is not affiliated with, endorsed by, or sponsored by Anthropic.
