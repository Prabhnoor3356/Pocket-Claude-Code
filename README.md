# PocketForge

Native Android AI Coding Workspace, Mobile-First Diff/Code Viewer, and GitHub Remote Workflow Controller built in **Kotlin + Jetpack Compose**—engineered to keep heavy compilation and builds off your phone in **GitHub Actions**.

## Core Features

1. **Encrypted Key & Model Vault (`ui/vault`, `data/security`)**
   - Stores API keys, custom base URLs, and GitHub PAT locally in `EncryptedSharedPreferences` backed by an **Android Keystore AES-256-GCM** `MasterKey`.
   - Supports **Anthropic**, **OpenAI**, **DeepSeek**, and **OpenRouter** (plus custom OpenAI/Anthropic-compatible base URLs).
   - Per-task model profiles (`Fast / Low-Cost`, `Deep Reasoning`, `Custom`) with per-million token pricing and Anthropic thinking budget support.
   - Real-time **OkHttp SSE streaming** (`okhttp-sse`) with collapsible reasoning traces and monthly token/USD spend tracking with warning thresholds and optional hard-stop caps.

2. **Reusable Prompt & Skill Manager (`ui/skills`)**
   - Create, edit, tag, and filter reusable System Prompts, Coding Rules, and Context Templates (`{{repo}}`, `{{branch}}`, `{{file_path}}`, `{{file_preview}}`).
   - One-tap injection into active coding sessions and local **JSON / Markdown** export & import via Storage Access Framework or clipboard.

3. **Mobile-First Diff & Code Viewer (`ui/diff`, `domain/parser`)**
   - Parses AI-generated unified diffs, multi-file `diff --git` blocks, GitHub PR patches, and fenced code blocks (` ```lang:path `).
   - Toggleable **Unified**, **Side-by-Side**, and **Code** views with syntax highlighting, file status/search filtering, hunk jump navigation, Copy, and **Apply** directly to the staged working tree.
   - Adaptive split-pane layout on wide screens/tablets and hardware keyboard/mouse shortcuts:
     - `Ctrl + Enter`: Send prompt
     - `Ctrl + 1..5`: Switch tabs (`Workspace`, `Diffs`, `Skills`, `GitHub`, `Vault`)
     - `Ctrl + F` / `Ctrl + K`: Focus search / file filter
     - `Ctrl + D`: Toggle Unified vs Side-by-Side diff view
     - `Ctrl + Tab` / `Ctrl + Shift + Tab`: Cycle files or tabs
     - `Alt + Left` / `Alt + Right`: Previous / Next hunk
     - `Ctrl + /`: Open keyboard shortcuts cheat sheet

4. **GitHub Remote Workflow Bridge (`ui/github`, `data/remote/github`)**
   - Authenticates via encrypted Personal Access Token (`repo`, `workflow` scopes).
   - Browse repositories, switch branches, open files directly into the code viewer/AI context, and inspect PR/branch compare diffs.
   - Stage AI-applied patches and commit atomically across multiple files via the Git Data API, create feature branches, and open Pull Requests.
   - Dispatch, re-run, cancel, and auto-poll **GitHub Actions** workflows, inspect jobs/steps/artifacts, and build debug/release APKs in the cloud.

## Architecture

- **MVVM + Repository Pattern + Manual `AppContainer` DI**
- **Networking**: Retrofit 2.11 + `converter-kotlinx-serialization` + OkHttp 4.12 + `okhttp-sse`
- **Persistence**: Room (`chat_sessions`, `chat_messages`, `prompt_skills`, `model_profiles`, `usage_records`) + Jetpack `DataStore` + `EncryptedSharedPreferences`
- **Pure-Kotlin Domain Layer**: `DiffAndCodeParser`, `UnifiedDiffApplier`, `SkillSerializer`, `PromptTemplateRenderer`, `TokenEstimator` covered by JVM unit tests (`app/src/test`).

## Cloud APK Build (`.github/workflows/build.yml`)

Push to `main`/`master`, open a PR, or trigger `workflow_dispatch` on GitHub to run:
- `gradle testDebugUnitTest`
- `gradle lintDebug`
- `gradle assembleDebug`
- `gradle assembleRelease` (signed automatically if `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` repository secrets are set; otherwise builds an unsigned release APK cleanly).

> Note: `gradle/wrapper/gradle-wrapper.properties` targets Gradle `8.10.2`. CI uses `gradle/actions/setup-gradle@v4` directly without requiring a checked-in binary `gradle-wrapper.jar`; if opening from CLI locally without Android Studio, run `gradle wrapper` first to generate `gradlew`.
