# ott-diagnostics-android

Reusable **Native Android Diagnostics SDK** for OTT apps built on **AndroidX Media3 (ExoPlayer)**. It captures
playback, device and network diagnostics, stores them offline-first in **Room**, and reports them in
network-aware batches with **WorkManager** to **Firebase Firestore**. A separate React Native dashboard
(`ott-diagnostics-rn`) visualizes the data.

> **Status:** Phase 1–2 baseline (documentation, AI rules/skills, architecture, Gradle scaffold). The module builds
> and publishes an empty-but-valid AAR; Kotlin implementation starts in Phase 3 after review
> (see `tasks/task-breakdown.md`).

## Repository map

| Path | Purpose |
|---|---|
| `AGENTS.md`, `CLAUDE.md`, `.cursorrules` | AI agent rules (single source: `AGENTS.md`; the others are pointers) |
| `skills/` | Reusable AI skills: Android, React Native, testing, AI-assisted workflow/review |
| `specs/` | Requirements, non-functional requirements, acceptance criteria |
| `architecture/` | System architecture (6 Mermaid diagrams) and ADR-001…005 |
| `plans/`, `tasks/`, `tests/` | 4-week plan + risks, task breakdown, test strategy |
| `diagnostics-sdk/` | The Android library module (`com.ott.diagnostics`) |
| `gradle/libs.versions.toml` | Version catalog (all dependency versions pinned here) |

Reading order for new contributors: `AGENTS.md` → `specs/requirements.md` → `architecture/system-architecture.md` →
`architecture/technical-decisions.md` → `tasks/task-breakdown.md`.

## Architecture summary

- **Single module** `:diagnostics-sdk`, feature packages under `com.ott.diagnostics`: `api`, `core`, `device`,
  `network`, `playback`, `storage`, `reporting` — a Repository per feature, strict import rules (`AGENTS.md` §3).
- **Player-agnostic.** The core depends on `PlayerDiagnosticsAdapter`; only `Media3PlayerAdapter` imports Media3.
- **10 playback events:** `PLAYER_INITIALIZED`, `PLAYBACK_REQUESTED`, `PLAYBACK_STARTED`, `BUFFERING_STARTED`,
  `BUFFERING_ENDED`, `PLAYBACK_PAUSED`, `PLAYBACK_RESUMED`, `PLAYBACK_ERROR`, `PLAYBACK_COMPLETED`, `PLAYBACK_STOPPED`,
  each enriched with session, content, device and network context.
- **Offline-first pipeline:** player callback → bounded channel → single-writer manager → Room (`eventId` UUID primary key
  = dedup) → WorkManager batch worker (exponential backoff, process-death recovery) → Firestore flat collections
  `devices/{deviceId}`, `sessions/{sessionId}`, `events/{eventId}` (idempotent `set`).
- **No DI framework** inside the SDK (manual constructor DI + one internal composition root).
- **React Native dashboard** (separate repo) reads history from Firestore and live/local data from a Native Module
  exposing 7 Promise APIs + `NativeEventEmitter` events.

Details and diagrams: [`architecture/system-architecture.md`](architecture/system-architecture.md). Decisions:
[`architecture/technical-decisions.md`](architecture/technical-decisions.md).

## Prerequisites

| Tool | Version |
|---|---|
| JDK | **17** (`java -version`; Gradle toolchain and bytecode target are 17) |
| Android SDK | Platform **35** (compile) — 34 also recommended for device testing; Build-Tools 34+ |
| Gradle | Provided by the wrapper (**8.10.2**) — no manual install needed |
| Android Gradle Plugin / Kotlin / KSP | 8.7.3 / 2.0.21 / 2.0.21-1.0.28 (pinned in the version catalog) |
| `ANDROID_HOME` | Points to the Android SDK (or set `sdk.dir` in a git-ignored `local.properties`) |
| Network access | First build downloads dependencies from Google Maven, Maven Central and the Gradle plugin portal |

## Build

```bash
git clone <repo-url> ott-diagnostics-android && cd ott-diagnostics-android
./gradlew :diagnostics-sdk:assembleRelease      # AAR: diagnostics-sdk/build/outputs/aar/diagnostics-sdk-release.aar
./gradlew :diagnostics-sdk:assembleDebug
./gradlew :diagnostics-sdk:lintRelease          # Android Lint
./gradlew clean                                  # remove build outputs
```

## Test

```bash
./gradlew :diagnostics-sdk:testDebugUnitTest                              # all JVM unit + JVM integration tests
./gradlew :diagnostics-sdk:testDebugUnitTest --tests "com.ott.diagnostics.storage.*"   # one package
./gradlew :diagnostics-sdk:testDebugUnitTest --rerun-tasks                # force re-run (flakiness check)
```

HTML report: `diagnostics-sdk/build/reports/tests/testDebugUnitTest/index.html`. XML results:
`diagnostics-sdk/build/test-results/testDebugUnitTest/`. Strategy, tooling and edge-case matrix:
[`tests/test-strategy.md`](tests/test-strategy.md). Weekly test-count gates: [`specs/acceptance-criteria.md`](specs/acceptance-criteria.md).

## Publish to `mavenLocal()` (`com.ott.diagnostics:diagnostics-sdk:0.1.0`)

Coordinates come from `gradle.properties` (`SDK_GROUP_ID`, `SDK_ARTIFACT_ID`, `SDK_VERSION`).

```bash
./gradlew :diagnostics-sdk:generatePomFileForReleasePublication      # dry run: inspect the POM under diagnostics-sdk/build/publications/release/
./gradlew :diagnostics-sdk:publishReleasePublicationToMavenLocal     # writes to ~/.m2/repository/com/ott/diagnostics/diagnostics-sdk/0.1.0/
```

`mavenLocal()` writes outside the repository (`~/.m2`). Re-publish after every SDK change; if you republish the
same version, run the consumer with `--refresh-dependencies`, or bump the version (e.g. `0.1.1`) in `gradle.properties`.

### Consuming from the company OTT app (native Android, Media3)

`settings.gradle.kts` of the host app:

```kotlin
dependencyResolutionManagement {
    repositories {
        mavenLocal()   // first, so the locally published SDK is found
        google()
        mavenCentral()
    }
}
```

Host `app/build.gradle.kts`:

```kotlin
plugins {
    id("com.google.gms.google-services")      // host owns Firebase configuration (google-services.json, git-ignored)
}

dependencies {
    implementation("com.ott.diagnostics:diagnostics-sdk:0.1.0")
    // Media3 is compileOnly in the SDK: the host must already depend on it (>= 1.2), e.g.
    // implementation("androidx.media3:media3-exoplayer:<host-version>")
}
```

Integration calls (planned public API, implemented in Phases 3–5; see `architecture/system-architecture.md` §4.1):

```kotlin
OttDiagnostics.initialize(applicationContext, DiagnosticsConfig())   // once, e.g. Application.onCreate (cheap, no I/O on caller thread)
OttDiagnostics.start()
OttDiagnostics.attachPlayer(Media3PlayerAdapter(exoPlayer), PlaybackContext(contentId = "channel-1042"))
// ... when leaving the player screen / releasing the player:
OttDiagnostics.detachPlayer()
OttDiagnostics.stop()
```

Firebase prerequisites for the host/RN app: a Firebase project with Firestore (and Anonymous Auth + App Check),
`google-services.json` placed in the app module (**never commit it**), and the composite indexes from
`specs/requirements.md` §7.4.

### Consuming from the React Native repo (`ott-diagnostics-rn`)

In `ott-diagnostics-rn/android/build.gradle` (project level) and `android/app/build.gradle`:

```groovy
// android/build.gradle
allprojects {
    repositories {
        mavenLocal()     // must be declared before google()/mavenCentral()
        google()
        mavenCentral()
    }
}

// android/app/build.gradle
dependencies {
    implementation "com.ott.diagnostics:diagnostics-sdk:0.1.0"   // exact pin
}
```

The RN Android module `OttDiagnosticsModule` (contract in `specs/requirements.md` §6 and
`skills/react-native-development.md` §3) wraps the SDK's public API. Typical local loop:

```bash
# in ott-diagnostics-android
./gradlew :diagnostics-sdk:publishReleasePublicationToMavenLocal
# in ott-diagnostics-rn
cd android && ./gradlew --refresh-dependencies :app:assembleDebug   # then: npx react-native run-android
```

## Conventions

- Conventional Commits (`feat:`, `fix:`, `docs:`, `test:`, `refactor:`), small PRs, Task ID in the body.
- No Hilt/Dagger/Koin in the SDK; no Main-thread blocking; no PII; package boundaries per `AGENTS.md` §3.
- Every behaviour change updates specs/architecture/tasks in the same PR.

## Troubleshooting

| Symptom | Fix |
|---|---|
| `SDK location not found` | Set `ANDROID_HOME` or create `local.properties` with `sdk.dir=/path/to/Android/Sdk` (git-ignored) |
| `Unsupported class file major version` / JDK errors | Use JDK 17 (`JAVA_HOME`) |
| Consumer cannot resolve `com.ott.diagnostics:diagnostics-sdk` | Publish first; ensure `mavenLocal()` is declared and listed first; use `--refresh-dependencies` |
| `FirebaseApp is not initialized` in sync | Add `google-services.json` and the `google-services` plugin to the host/RN app; capture still works offline |
| KSP / Kotlin version mismatch | Upgrade Kotlin, KSP and AGP together (see `gradle/libs.versions.toml`) |
