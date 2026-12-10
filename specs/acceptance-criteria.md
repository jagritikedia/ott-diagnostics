# Acceptance Criteria — Week-by-Week

Source of truth: `AI_Driven_OTT_Diagnostics_SDK_Assignment.docx` (weekly deliverables). Every criterion is
binary and measurable. "Unit test" = JVM test under `diagnostics-sdk/src/test` (or the RN Jest equivalent
where stated); counts are cumulative and are taken from the Gradle test report XML
(`diagnostics-sdk/build/test-results/testDebugUnitTest/*.xml`, sum of `tests` attribute, `skipped` = 0).
"Meaningful" = asserts behaviour per `skills/testing-and-validation.md`; trivial getter/constant tests do not count.

Phase mapping used in this repo: **Phase 1** = docs/specs/architecture; **Phase 2** = repo + Gradle scaffold;
**Phase 3** = core interfaces, device/network collectors, ≥ 20 unit tests; **Phase 4** = RN skeleton. Phases 1–4
together close Week 1 of the assignment.

---

## Week 1 — Requirements, AI workflow, architecture, foundation

| ID | Criterion | Measure / evidence | Phase |
|---|---|---|---|
| AC-W1-01 | All 14 documents listed in the assignment's Week 1 §A exist, are complete (no `TBD`/placeholder text) and cross-reference by ID | `rg -iw "TBD\|lorem" specs architecture plans tasks skills tests README.md` = 0 hits outside the rule text that forbids them; file list matches | 1 |
| AC-W1-02 | `AGENTS.md`, `CLAUDE.md`, `.cursorrules` established; pointers direct to `AGENTS.md` + skills | Files exist; pointer files mention both | 1 |
| AC-W1-03 | ≥ 4 reusable skills with Inputs, Workflow, Outputs, Constraints, Validation sections | 4 files in `skills/`; section headings present | 1 |
| AC-W1-04 | Requirements cover the 10 events, payload schema, device/network, offline persistence, batching, retry, retention, RN bridge (7 APIs + events) and 4 dashboard screens | Traceability table in `requirements.md` §3–§7 | 1 |
| AC-W1-05 | 6 required Mermaid diagrams render without syntax errors | Mermaid parser check = 0 errors on `architecture/system-architecture.md` | 1 |
| AC-W1-06 | ADR-001…ADR-005 contain Context, Alternatives, Decision, Trade-offs, Limitations | Section check | 1 |
| AC-W1-07 | Implementation plan (4 weeks + risk register) and task breakdown (IDs, week, priority, dependencies, estimate, checkbox) complete | Section/column check | 1 |
| AC-W1-08 | Git repo initialised; Conventional Commits used; Gradle project builds | `./gradlew :diagnostics-sdk:assembleRelease` = BUILD SUCCESSFUL | 2 |
| AC-W1-09 | Version catalog contains every dependency in the brief with pinned versions; `compileSdk 35`, `minSdk 24`, JVM 17; maven-publish configured for `com.ott.diagnostics:diagnostics-sdk:0.1.0` | `generatePomFileForReleasePublication` output contains the coordinates; catalog review | 2 |
| AC-W1-10 | Core interfaces (`DispatcherProvider`, `Clock`, `SdkLogger`, `PlayerDiagnosticsAdapter`, `DeviceRepository`, `NetworkRepository`, `EventRepository`) defined with KDoc | Compiles with `explicitApi()` | 3 |
| AC-W1-11 | Device info collector and network info collector implemented per FR-DEV/FR-NET | Unit tests green | 3 |
| AC-W1-12 | **≥ 20 meaningful unit tests** passing (core ≥ 5, device ≥ 6, network ≥ 6, other ≥ 3) | Test XML sum ≥ 20, 0 failures, 0 skipped | 3 |
| AC-W1-13 | RN application skeleton builds and starts (navigation shell with 4 tabs, typed bridge stub) | `ott-diagnostics-rn`: `npm run typecheck`, app launches | 4 |
| AC-W1-14 | Week 1 walkthrough ready: weekly evidence list (§ Evidence below) complete | Checklist | all |

## Week 2 — Native SDK

| ID | Criterion | Measure / evidence |
|---|---|---|
| AC-W2-01 | Diagnostics manager, device manager, network manager, playback event manager, event queue/processing, persistence, reporting, logging implemented (FR-API/DEV/NET/PB/PER/REP/LOG) | Each FR group has ≥ 1 passing test; code review sign-off |
| AC-W2-02 | **≥ 10 playback event types** emitted by the Media3 reference adapter against a real ExoPlayer instance in the sample/host app | Manual run log + automated mapping tests: 10/10 event types observed in Room |
| AC-W2-03 | Events contain `eventId`, `timestampMs`, `sessionId`, `contentId`, `deviceInfo`, `networkInfo`, metadata | Schema test serializes event and asserts presence/types |
| AC-W2-04 | Thread-safe collection: 1 000 events from 8 concurrent producers → 1 000 persisted, 0 duplicates, ordered per session | EC-09 test |
| AC-W2-05 | Batching + network-aware sync: batch size honoured, no upload offline, sync after reconnect | Worker/fake-remote tests EC-08 |
| AC-W2-06 | Exponential backoff with persisted attempt state; quarantine after 10 attempts | EC-05, EC-07 tests |
| AC-W2-07 | Duplicate prevention locally and remotely | EC-04 tests |
| AC-W2-08 | Process-death recovery restores `IN_FLIGHT` → `PENDING` and delivers once | EC-02 test |
| AC-W2-09 | Retention/cleanup honours age and cap policies | EC-10 test |
| AC-W2-10 | Firestore upload implemented and server acknowledgement validated; verified against a real Firebase project (or emulator) for one end-to-end run with documents present in `devices`, `sessions`, `events` | Screenshot/export of documents; counts equal local `SYNCED` |
| AC-W2-11 | Lifecycle: app background/foreground triggers flush once; `stop()` leaves 0 callbacks/collectors | EC-06, EC-11 tests |
| AC-W2-12 | **≥ 60 cumulative meaningful unit tests** green | Test XML sum ≥ 60 |
| AC-W2-13 | Successful build + demo; documentation updated (specs/ADR/tasks reflect actual implementation) | Build log, demo notes |

## Week 3 — React Native & integration

| ID | Criterion | Measure / evidence |
|---|---|---|
| AC-W3-01 | RN app (TypeScript strict) with modular architecture: native wrapper, services, Zustand stores, hooks, components, navigation | Folder structure per `skills/react-native-development.md` §6; `tsc --noEmit` = 0 errors |
| AC-W3-02 | **≥ 7 native APIs** working from RN: `getDeviceInfo`, `getNetworkInfo`, `startDiagnostics`, `stopDiagnostics`, `getPlaybackEvents`, `getPlaybackSessions`, `getPlaybackErrors` | 7/7 invoked on device with real results; one test per method (success + error) |
| AC-W3-03 | Event-based communication: `onPlaybackEvent`, `onNetworkChanged`, `onSyncStateChanged`, `onSdkError` delivered to JS; listener count 0 after unmount | Integration test + dev counter |
| AC-W3-04 | Dashboard shows device, network, sessions, ordered event timeline, buffering/errors, SDK logs; filters (device, session, event type); refresh | Manual checklist FR-RN-01…FR-RN-09 + screenshots |
| AC-W3-05 | Displayed data is real: values trace to Room/Firestore records from a live playback | Demo: play content in app → events appear on timeline; no mock path in release |
| AC-W3-06 | Firestore integration through `@react-native-firebase/firestore` with pagination, listener cleanup, index set | Tests with mocked Firestore + manual run; `firestore.indexes.json` matches `requirements.md` §7.4 |
| AC-W3-07 | Error propagation: native exception → rejected promise → typed `DiagnosticsError` → error banner | Tests for each reject code |
| AC-W3-08 | App lifecycle: background/foreground pauses/resumes live subscriptions; refresh on resume | AppState tests |
| AC-W3-09 | **≥ 25 meaningful RN tests** (Jest) green; Android unit tests still ≥ 60 and green | Jest summary; Gradle XML sum |
| AC-W3-10 | End-to-end demo succeeds: SDK (published to `mavenLocal()`) → RN app → Firestore → dashboard | Recorded demo + checklist |

## Week 4 — Production readiness

| ID | Criterion | Measure / evidence |
|---|---|---|
| AC-W4-01 | **≥ 80 cumulative meaningful unit tests** (SDK) green | Test XML sum ≥ 80 |
| AC-W4-02 | **≥ 20 integration tests** (Room + Worker + Repository + fake remote; process-death and concurrency scenarios; RN native-bridge integration counted separately in RN) | Test report grouped by `integration` package/tag |
| AC-W4-03 | Performance targets met: NFR-PERF-01…13 measured and recorded (before/after where optimized) | `tests/test-strategy.md` §7 results table filled; Perfetto/Profiler evidence |
| AC-W4-04 | No memory leak: LeakCanary reports 0 leaks after attach/detach × 50 and start/stop × 50; heap growth < 1 MB over a 60-min soak | Soak report |
| AC-W4-05 | Reliability scenarios pass: network interruption/recovery, process kill, storage failure, Firestore failure, retention | EC-01…EC-10 all mapped to passing tests |
| AC-W4-06 | Security checks: NFR-SEC-01…10 verified (allowed-fields test, manifest check, secret scan, log redaction) | Checklist with evidence |
| AC-W4-07 | **AI-driven code review sign-off**: complete review of architecture violations, duplication, leaks, concurrency, missing tests, security, error handling, performance, maintainability; findings, actions and intentionally rejected findings (with justification) documented | `plans/ai-decision-log.md` + review report; 0 open Critical/High |
| AC-W4-08 | All agreed critical and high-priority defects resolved | Defect log shows 0 open Critical/High |
| AC-W4-09 | Reproducible clean build from a fresh clone (SDK and RN) | Documented command sequence passes on a clean checkout |
| AC-W4-10 | Final documentation: architecture, SDK integration guide, public API docs, build instructions, test execution report, known limitations, performance observations, AI workflow | Files present and reviewed |
| AC-W4-11 | AAR size ≤ budget (NFR-MNT-01) and coverage ≥ targets (NFR-MNT-05) | Size and JaCoCo report |
| AC-W4-12 | Final end-to-end demo and technical walkthrough delivered | Demo checklist |

## Weekly evidence checklist (assignment §7)

- [ ] Updated specs, architecture, planning docs
- [ ] Updated task breakdown with status
- [ ] Git commits (Conventional Commits) and pull requests
- [ ] Working build (command + log excerpt)
- [ ] Unit/integration test report
- [ ] Defect reports and resolutions
- [ ] AI-assisted development examples with validation + AI decision log
- [ ] Demonstration of completed functionality
- [ ] Self-assessment (achievements, challenges, improvement areas)

## Gate rule

A week is "accepted" only when **every** criterion for that week is met or has an explicitly recorded, approved
deviation (reason, impact, plan) in `plans/implementation-plan.md` §5.
