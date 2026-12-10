# Task Breakdown

Source of truth: `AI_Driven_OTT_Diagnostics_SDK_Assignment.docx`. Requirements: `../specs/`. Plan: `../plans/implementation-plan.md`. Rules: `../AGENTS.md`.

## Conventions

- **Priority:** P0 = required for the weekly gate; P1 = should complete in the week, first to slip with approval; P2 = optional/stretch.
- **Estimate:** focused engineer-hours *including* AI-assisted generation, review and validation (not raw typing time). Planning capacity is ≈ 50 h/week.
- **Status:** `[ ]` open, `[x]` done and verified against the task's acceptance reference. Update the box in the same PR that completes the task. Commits reference the Task ID (`Refs: W2-14`).
- **Phase** applies to Week 1 only (1 docs, 2 Gradle scaffold, 3 core/collectors/tests, 4 RN skeleton).
- **Dependencies** list Task IDs that must be complete first (checked for acyclicity by the generator script).

## Week 1 — Foundation (Phases 1–4)

| ID | Phase | Task | Pri | Depends on | Est (h) | Refs | Status |
|---|---|---|---|---|---|---|---|
| W1-01 | 1 | Initialize git repo, directory tree and Android `.gitignore` | P0 | - | 0.5 | AC-W1-08 | [x] |
| W1-02 | 1 | Write `AGENTS.md`, `CLAUDE.md`, `.cursorrules` (rules, package boundaries, Conventional Commits) | P0 | W1-01 | 1 | AC-W1-02 | [x] |
| W1-03 | 1 | Write `skills/android-development.md` | P0 | W1-02 | 1 | AC-W1-03 | [x] |
| W1-04 | 1 | Write `skills/react-native-development.md` | P0 | W1-02 | 1 | AC-W1-03 | [x] |
| W1-05 | 1 | Write `skills/testing-and-validation.md` | P0 | W1-02 | 1 | AC-W1-03 | [x] |
| W1-06 | 1 | Write `skills/ai-assisted-development.md` (SDLC, review, debugging, decision log) | P0 | W1-02 | 1 | AC-W1-03 | [x] |
| W1-07 | 1 | Write `specs/requirements.md` (10 events, schema, device/network, persistence, bridge, dashboard, gaps) | P0 | W1-01 | 2.5 | AC-W1-04 | [x] |
| W1-08 | 1 | Write `specs/non-functional-requirements.md` (measurable targets) | P0 | W1-07 | 1 | AC-W1-01 | [x] |
| W1-09 | 1 | Write `specs/acceptance-criteria.md` (week-by-week gates) | P0 | W1-07, W1-08 | 1 | AC-W1-01 | [x] |
| W1-10 | 1 | Write `architecture/system-architecture.md` with the 6 Mermaid diagrams | P0 | W1-07 | 2.5 | AC-W1-05 | [x] |
| W1-11 | 1 | Write `architecture/technical-decisions.md` (ADR-001…005) | P0 | W1-10 | 2 | AC-W1-06 | [x] |
| W1-12 | 1 | Write `plans/implementation-plan.md` (milestones, risk register) | P0 | W1-09, W1-10, W1-11 | 1 | AC-W1-07 | [x] |
| W1-13 | 1 | Write `tasks/task-breakdown.md` | P0 | W1-12 | 1 | AC-W1-07 | [x] |
| W1-14 | 1 | Write `tests/test-strategy.md` | P0 | W1-08, W1-09 | 1 | AC-W1-01 | [x] |
| W1-15 | 1 | Write `README.md` (setup, build, test, mavenLocal publishing) | P0 | W1-10 | 1 | AC-W1-01 | [x] |
| W1-16 | 2 | Gradle Kotlin DSL scaffold: settings, root build, `gradle.properties`, version catalog, wrapper (8.10.2) | P0 | W1-01 | 1.5 | AC-W1-08, AC-W1-09 | [x] |
| W1-17 | 2 | `:diagnostics-sdk` module: AGP/KSP/Room schema export, manifest, ProGuard files, `maven-publish` to `mavenLocal()` | P0 | W1-16 | 1 | AC-W1-09, FR-PUB-01 | [x] |
| W1-18 | 2 | Verify: `assembleRelease`, `testDebugUnitTest`, POM generation, Mermaid parse, file-tree check | P0 | W1-10, W1-17 | 1 | AC-W1-05, AC-W1-08 | [x] |
| W1-19 | 3 | `core`: `DispatcherProvider`, `Clock`, `IdGenerator`, `SdkLogger`, `ErrorSanitizer` (+ test fakes) | P0 | W1-18 | 2.5 | FR-LOG-01, NFR-SEC-03 | [ ] |
| W1-20 | 3 | `api.model`: `EventType`, `PlaybackEvent`, `DeviceInfo`, `NetworkInfo`, `ErrorDetails`, `PlaybackSession`, `SdkError`, `DiagnosticsResult` | P0 | W1-18 | 2.5 | FR-LOG-02, §3.4 | [ ] |
| W1-21 | 3 | `api` contracts: `PlayerDiagnosticsAdapter`, `PlayerSignal`/sink, `DiagnosticsConfig` + validation | P0 | W1-20 | 1.5 | FR-PL-01, FR-API-04 | [ ] |
| W1-22 | 3 | Repository interfaces: `DeviceRepository`, `NetworkRepository`, `EventRepository` | P0 | W1-20 | 1 | AC-W1-10 | [ ] |
| W1-23 | 3 | `device`: `DeviceInfoCollector`, `DeviceIdStore`, `DeviceRepository` implementation | P0 | W1-19, W1-22 | 2.5 | FR-DEV-01..04 | [ ] |
| W1-24 | 3 | `network`: `ConnectivitySource`, `NetworkMonitor` (`callbackFlow`), `NetworkRepository` implementation | P0 | W1-19, W1-22 | 3 | FR-NET-01..03, FR-NET-05 | [ ] |
| W1-25 | 3 | Unit tests `core` (≥ 5) | P0 | W1-19 | 1.5 | AC-W1-12, EC-13 | [ ] |
| W1-26 | 3 | Unit tests `device` (≥ 6) | P0 | W1-23 | 1.5 | AC-W1-12, NFR-SEC-01 | [ ] |
| W1-27 | 3 | Unit tests `network` (≥ 6) | P0 | W1-24 | 2 | AC-W1-12, EC-11 | [ ] |
| W1-28 | 3 | Unit tests `api` models/config validation (≥ 3) | P1 | W1-21 | 1 | AC-W1-12 | [ ] |
| W1-29 | 4 | Create `ott-diagnostics-rn`: TypeScript strict, 4-tab navigation shell, folder structure | P0 | W1-18 | 2.5 | AC-W1-13 | [ ] |
| W1-30 | 4 | RN typed bridge stub (`OttDiagnostics.ts`, `types.ts`) + Jest/ESLint setup + first tests | P1 | W1-29 | 1.5 | AC-W1-13 | [ ] |
| W1-31 | 4 | Week 1 walkthrough, evidence pack, self-assessment | P1 | W1-28, W1-30 | 1 | AC-W1-14 | [ ] |

**Week 1 total:** 46 h (P0 42.5 h, P1 3.5 h, P2 0 h)

## Week 2 — Native SDK

| ID | Phase | Task | Pri | Depends on | Est (h) | Refs | Status |
|---|---|---|---|---|---|---|---|
| W2-01 | - | `core/InternalServiceLocator`: owned scope, exception handler, idempotent init/shutdown | P0 | W1-19 | 2.5 | ADR-003, FR-API-09 | [ ] |
| W2-02 | - | `storage`: entities, DAOs, `DiagnosticsDatabase` v1, schema export | P0 | W1-20 | 2.5 | FR-PER-01..03, FR-PER-06 | [ ] |
| W2-03 | - | `storage`: `EventMapper`, `RoomEventRepository` (insert-ignore, claim, mark*, filtered paged reads, Flow) | P0 | W2-02 | 3 | FR-PER-02, FR-PER-08 | [ ] |
| W2-04 | - | `storage`: `EventWriter` bounded coalescing + overflow accounting | P0 | W2-03 | 2 | FR-PER-04 | [ ] |
| W2-05 | - | `storage`: `RetentionManager` (age, cap, batched deletes) | P0 | W2-03 | 2 | FR-PER-07 | [ ] |
| W2-06 | - | Tests `storage` incl. concurrency, duplicates, retention, process-death recovery (≥ 18) | P0 | W2-03, W2-04, W2-05 | 4 | EC-02, EC-03, EC-04, EC-10 | [ ] |
| W2-07 | - | `playback/SessionManager` (session lifecycle, sequence numbers, aggregates) | P0 | W1-21 | 2.5 | FR-SES-01..04, FR-PB-12 | [ ] |
| W2-08 | - | `playback/PlaybackEventManager` (state machine, de-bounce, backpressure, enrichment) | P0 | W2-07, W2-04 | 3.5 | FR-PB-01..15 | [ ] |
| W2-09 | - | `playback/Media3PlayerAdapter` (listener lifecycle, WeakReference, looper-safe) | P0 | W1-21 | 2.5 | FR-PL-02..04 | [ ] |
| W2-10 | - | Tests `playback`: manager state machine, adapter mapping with scripted fake player (≥ 14) | P0 | W2-08, W2-09 | 3 | EC-04, EC-09, EC-11 | [ ] |
| W2-11 | - | `reporting`: `RemoteDataSource`, `FirestoreDataSource` (WriteBatch, error classification) | P0 | W2-03 | 3 | FR-REP-02, FR-REP-03, FR-CLD-* | [ ] |
| W2-12 | - | `reporting`: `RetryPolicy` + `BatchProcessor` (claim, upload, mark, quarantine) | P0 | W2-11 | 3 | FR-REP-01, FR-REP-05 | [ ] |
| W2-13 | - | `reporting`: `EventSyncWorker` + `SyncScheduler` (periodic, expedited, connectivity, background flush) | P0 | W2-12, W1-24 | 3 | FR-REP-04, FR-REP-06, FR-NET-04 | [ ] |
| W2-14 | - | Tests `reporting`: EC-01, 02, 04, 05, 07, 08 with `FakeRemoteDataSource` (≥ 14) | P0 | W2-12, W2-13 | 3.5 | EC-01, EC-05, EC-07, EC-08 | [ ] |
| W2-15 | - | `api`: `OttDiagnostics` facade, lifecycle state machine, `SyncState`, SDK log ring (`getSdkLogs`) | P0 | W2-01, W2-08, W2-13 | 3 | FR-API-01..09, FR-LOG-03 | [ ] |
| W2-16 | - | Tests API/lifecycle: double start/stop, misuse, concurrent init, background flush (≥ 5) | P1 | W2-15 | 2 | EC-06, EC-11, EC-12 | [ ] |
| W2-17 | - | Integrate into host Media3 player; verify 10 event types on device; record evidence | P0 | W2-15 | 3 | AC-W2-02 | [ ] |
| W2-18 | - | Firebase project: Anonymous Auth, App Check, rules, indexes; end-to-end upload check | P0 | W2-13 | 2.5 | AC-W2-10, FR-CLD-04 | [ ] |
| W2-19 | - | Update specs/ADRs/tasks to match implementation; Week 2 evidence pack | P1 | W2-17, W2-18 | 1.5 | AC-W2-13 | [ ] |
| W2-20 | - | Sampling rate + remote kill-switch (`enabled`) | P2 | W2-15 | 2 | FR-REP-09 | [ ] |

**Week 2 total:** 54 h (P0 48.5 h, P1 3.5 h, P2 2 h)

## Week 3 — React Native & Integration

| ID | Phase | Task | Pri | Depends on | Est (h) | Refs | Status |
|---|---|---|---|---|---|---|---|
| W3-01 | - | RN hardening: strict tsconfig, ESLint, Jest, folder structure | P0 | W1-29 | 2 | AC-W3-01 | [ ] |
| W3-02 | - | RN Android build against `mavenLocal()` SDK + Firebase (`google-services`) | P0 | W2-18, W2-15 | 2.5 | AC-W3-10, ADR-005 | [ ] |
| W3-03 | - | `OttDiagnosticsModule` + `ReactPackage`: 7 Promise APIs with error mapping | P0 | W3-02 | 5 | FR-BR-01..07, FR-BR-13 | [ ] |
| W3-04 | - | `NativeEventEmitter` events + `addListener`/`removeListeners` counting + cleanup on destroy | P0 | W3-03 | 3 | FR-BR-08..12, FR-BR-15 | [ ] |
| W3-05 | - | TypeScript native wrapper, types, `DiagnosticsError` | P0 | W3-03 | 2 | AC-W3-02 | [ ] |
| W3-06 | - | Services: `diagnosticsService`, `firestoreService` (pagination, indexes, error handling) | P0 | W3-05 | 4 | AC-W3-06, FR-RN-11 | [ ] |
| W3-07 | - | Zustand stores (events, sessions, filters, device, network, diagnostics) | P0 | W3-06 | 3 | FR-RN-06, FR-RN-09 | [ ] |
| W3-08 | - | Hooks (`useEvents`, `useSessions`, `useErrors`, `useLiveEvents`, `useNativeEvent`) with listener cleanup | P0 | W3-07 | 3 | AC-W3-03, AC-W3-08 | [ ] |
| W3-09 | - | Reusable components: `EventRow`, `SessionCard`, `FilterBar`, `StatusBadge`, `ErrorBanner`, `EmptyState` | P0 | W3-01 | 3 | FR-RN-10 | [ ] |
| W3-10 | - | Screens: Overview and Sessions | P0 | W3-08, W3-09 | 4 | FR-RN-01, FR-RN-02 | [ ] |
| W3-11 | - | Screens: Events Timeline and Errors & Logs | P0 | W3-08, W3-09 | 4 | FR-RN-03, FR-RN-04 | [ ] |
| W3-12 | - | Filtering by device, session, event type (server and client side) + refresh | P0 | W3-07 | 2.5 | FR-RN-06, FR-RN-07 | [ ] |
| W3-13 | - | RN Jest tests (≥ 25): services, stores, hooks, components, error propagation | P0 | W3-05, W3-08, W3-10, W3-11 | 6 | AC-W3-09 | [ ] |
| W3-14 | - | Android-side bridge integration tests with fake SDK facade (≥ 5) | P1 | W3-03 | 2.5 | AC-W3-02, AC-W3-07 | [ ] |
| W3-15 | - | End-to-end demo: play content, Firestore, dashboard (real data only) | P0 | W3-12, W3-13 | 2.5 | AC-W3-05, AC-W3-10 | [ ] |
| W3-16 | - | Docs update; confirm SDK ≥ 60 tests still green | P1 | W3-15 | 1.5 | AC-W3-09 | [ ] |

**Week 3 total:** 50.5 h (P0 46.5 h, P1 4 h, P2 0 h)

## Week 4 — Production Readiness

| ID | Phase | Task | Pri | Depends on | Est (h) | Refs | Status |
|---|---|---|---|---|---|---|---|
| W4-01 | - | Integration test suite (≥ 20): Room + worker + repository + fake remote, process-death, concurrency | P0 | W2-14 | 8 | AC-W4-02 | [ ] |
| W4-02 | - | Unit gap-filling to ≥ 80 cumulative unit tests | P0 | W4-01 | 4 | AC-W4-01 | [ ] |
| W4-03 | - | Performance profiling (CPU, memory, threads, DB, bridge) and hotspot fixes; fill results table | P0 | W3-15 | 6 | AC-W4-03, NFR-PERF-* | [ ] |
| W4-04 | - | Leak verification: LeakCanary soak, attach/detach ×50, start/stop ×50 | P0 | W3-15 | 3 | AC-W4-04 | [ ] |
| W4-05 | - | StrictMode/ANR verification and Perfetto traces | P0 | W3-15 | 2.5 | NFR-THR-01, NFR-PERF-02 | [ ] |
| W4-06 | - | Reliability validation on device: network interruption, process kill, storage/Firestore failure | P0 | W3-15 | 3 | AC-W4-05 | [ ] |
| W4-07 | - | Security review: allowed-fields test, manifest check, secret scan, rules tests (emulator) | P0 | W3-15 | 3.5 | AC-W4-06, NFR-SEC-* | [ ] |
| W4-08 | - | AI-driven full code review, findings log (accepted/rejected with reasons), fixes | P0 | W4-01, W4-02 | 6 | AC-W4-07, AC-W4-08 | [ ] |
| W4-09 | - | RN performance: render profiling, re-render reduction, bridge throughput | P1 | W3-15 | 3.5 | NFR-PERF-12, NFR-PERF-13 | [ ] |
| W4-10 | - | JaCoCo coverage report + AAR size check | P1 | W4-02 | 2 | AC-W4-11 | [ ] |
| W4-11 | - | Final docs: architecture, SDK integration guide, public API docs, test report, known limitations, performance, AI workflow | P0 | W4-03, W4-08 | 5 | AC-W4-10 | [ ] |
| W4-12 | - | Clean-clone reproducible build verification (SDK and RN) | P0 | W4-11 | 2 | AC-W4-09 | [ ] |
| W4-13 | - | Final demo, walkthrough rehearsal, self-assessment | P0 | W4-12 | 2.5 | AC-W4-12 | [ ] |
| W4-14 | - | Package-boundary test (ArchUnit-style) + binary-compatibility validator | P2 | W4-02 | 2 | NFR-MNT-04, NFR-MNT-06 | [ ] |

**Week 4 total:** 53 h (P0 45.5 h, P1 5.5 h, P2 2 h)

## Summary

| Week | Tasks | Planned hours | P0 hours | Done hours | Done % |
|---|---|---|---|---|---|
| 1 | 31 | 46 | 42.5 | 22 | 48 % |
| 2 | 20 | 54 | 48.5 | 0 | 0 % |
| 3 | 16 | 50.5 | 46.5 | 0 | 0 % |
| 4 | 14 | 53 | 45.5 | 0 | 0 % |
| **Total** | **81** | **203.5** | **183** | **22** | **11 %** |

Load notes: Week 2 is the heaviest (see risk R-01); its P1/P2 tasks (W2-16, W2-19, W2-20) are the designated slip candidates. Week 1 Phase 3–4 tasks start after the Phase 1–2 review gate.

## Requirement coverage check

Each functional group maps to at least one implementing task:

| Requirement group | Tasks |
|---|---|
| FR-API (public API, lifecycle) | W1-21, W2-15, W2-16 |
| FR-PL / FR-PB / FR-SES (player, 10 events, sessions) | W2-07, W2-08, W2-09, W2-10, W2-17 |
| FR-DEV (device) | W1-23, W1-26 |
| FR-NET (network) | W1-24, W1-27, W2-13 |
| FR-PER (Room persistence, retention, recovery) | W2-02 … W2-06 |
| FR-REP / FR-CLD (batching, retry, Firestore) | W2-11 … W2-14, W2-18, W2-20 |
| FR-LOG (logging, errors) | W1-19, W1-20, W2-15 |
| FR-BR (RN bridge, 7 APIs + events) | W3-03, W3-04, W3-05, W3-14 |
| FR-RN (dashboard) | W3-06 … W3-13, W3-15 |
| FR-PUB (mavenLocal publishing) | W1-17, W3-02 |
| NFR-PERF / NFR-THR / NFR-REL | W4-03, W4-04, W4-05, W4-06 |
| NFR-SEC | W1-19, W4-07 |
| NFR-MNT | W4-10, W4-12, W4-14 |
