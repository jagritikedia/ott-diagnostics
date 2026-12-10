# Implementation Plan — 4-Week Delivery

Source of truth: `AI_Driven_OTT_Diagnostics_SDK_Assignment.docx` (weekly objectives and deliverables).
Specs: `../specs/*` · Architecture: `../architecture/*` · Tasks: `../tasks/task-breakdown.md` (IDs `Wn-nn`).

## 1. Strategy

1. **Spec-first, test-first, vertical slices.** Each week ends with a demonstrable, building, tested increment.
2. **Foundation before features.** Contracts (`core`, `api.model`, repositories) and fakes come first so storage,
   playback and reporting can be developed and tested independently on the JVM.
3. **Risk-first ordering.** The riskiest integrations (Media3 event mapping, WorkManager + Firestore sync,
   RN ↔ native bridge, `mavenLocal()` consumption) are exercised early with thin end-to-end slices.
4. **AI-assisted, human-owned.** Every task follows `skills/ai-assisted-development.md`: spec → tests → code →
   AI review → human validation → decision log.
5. **Always shippable `main`.** Small PRs, Conventional Commits, green build/test before merge.

### Phase mapping inside Week 1

The assignment's Week 1 includes documentation *and* initial implementation. It is delivered in four phases so each can
be reviewed independently:

| Phase | Scope | Status |
|---|---|---|
| 1 | Repository, AI rules and skills, specs, architecture (6 diagrams), ADRs, plan, tasks, test strategy | This baseline |
| 2 | Gradle/Kotlin DSL/version catalog scaffold, `:diagnostics-sdk` library, `maven-publish` to `mavenLocal()`, verified build | This baseline |
| 3 | Core interfaces, device and network collectors, ≥ 20 unit tests | Next (after review) |
| 4 | React Native skeleton (`ott-diagnostics-rn`): navigation shell, typed bridge stub, Jest setup | After Phase 3 |

## 2. Milestones

### Week 1 — Foundation (AC-W1-*)

| Day | Focus | Output |
|---|---|---|
| 1 | Requirement analysis, gap list, ADR options | `specs/requirements.md` draft, ADR drafts |
| 2 | NFRs, acceptance criteria, architecture + diagrams | specs + `system-architecture.md` |
| 3 | AI rules/skills, plan, tasks, test strategy, Gradle scaffold, verified build | **Phases 1–2 complete** (review gate) |
| 4 | `core`, `api.model`, contracts, `DeviceInfoCollector`, `NetworkMonitor` + tests (≥ 20) | **Phase 3** |
| 5 | RN skeleton (Phase 4), walkthrough prep, self-assessment | Week 1 demo |

Exit gate: AC-W1-01…14.

### Week 2 — Native SDK (AC-W2-*)

| Day | Focus | Output |
|---|---|---|
| 1 | `InternalServiceLocator`, Room entities/DAOs/DB, schema export | storage skeleton + tests |
| 2 | `RoomEventRepository`, `EventWriter`, `RetentionManager`, concurrency tests | storage complete (EC-03/04/10) |
| 3 | `SessionManager`, `PlaybackEventManager`, `Media3PlayerAdapter` | 10 events from a fake player + real ExoPlayer |
| 4 | `FirestoreDataSource`, `RetryPolicy`, `BatchProcessor`, `EventSyncWorker`, `SyncScheduler` | reporting complete (EC-01/02/05/07/08) |
| 5 | `OttDiagnostics` facade, lifecycle tests, host integration, Firebase project + e2e check, docs update | Week 2 demo, ≥ 60 tests |

Exit gate: AC-W2-01…13.

### Week 3 — React Native + integration (AC-W3-*)

| Day | Focus | Output |
|---|---|---|
| 1 | RN hardening (strict TS, lint, Jest), Android build against `mavenLocal()` + Firebase | RN app builds with SDK |
| 2 | `OttDiagnosticsModule` — 7 Promise APIs + error mapping; TS wrapper/types | 7/7 APIs working |
| 3 | `NativeEventEmitter` events, services (`diagnosticsService`, `firestoreService`), Zustand stores | live + historical data in stores |
| 4 | Hooks, components, Overview + Sessions + Timeline + Errors & Logs, filters | dashboard functional on real data |
| 5 | ≥ 25 Jest tests, bridge integration tests, E2E demo, docs update | Week 3 demo |

Exit gate: AC-W3-01…10.

### Week 4 — Production readiness (AC-W4-*)

| Day | Focus | Output |
|---|---|---|
| 1 | Integration test suite (≥ 20), unit gap-filling (≥ 80) | test reports |
| 2 | Performance: CPU, memory, threads, DB, bridge, RN rendering; fix hotspots | NFR-PERF results table |
| 3 | Leaks (LeakCanary soak), StrictMode/ANR, reliability and failure injection on device | evidence + fixes |
| 4 | Security review, AI-driven full code review, defect triage and fixes | review report, 0 open Critical/High |
| 5 | Final docs, clean-clone reproducible build, demo rehearsal, self-assessment | Final delivery |

Exit gate: AC-W4-01…12.

## 3. Dependencies and critical path

```
W1: specs → architecture → ADRs → Gradle scaffold → core/api.model → collectors → tests
W2: core + api.model → storage ─┬→ playback (needs EventRepository)
                                └→ reporting (needs EventRepository, RemoteDataSource) → facade → host integration
W3: facade (W2) + mavenLocal publish → Native Module → TS wrapper → services/stores → screens
W4: all features → integration tests → perf/leaks → review → docs
```

Critical path: `W1 Gradle scaffold → W1 core/api.model → W2 storage → W2 reporting → W2 facade → W3 Native Module →
W3 screens → W4 review/perf`. External dependencies: Firebase project (needed by end of W2 day 4), access to the company
OTT app or an equivalent Media3 host (W2 day 3), a physical or emulator device with Google Play services for Firebase
(W2 day 5).

## 4. Risk register

Likelihood (L) and Impact (I): 1 = low … 5 = high. Score = L × I. Review weekly; add new risks as found.

| ID | Risk | L | I | Score | Mitigation | Contingency / trigger |
|---|---|---|---|---|---|---|
| R-01 | Week 2 is overloaded (storage + playback + reporting + facade + Firebase) | 4 | 4 | 16 | Contracts and fakes finished in Week 1; P1/P2 tasks pre-marked as slip candidates; daily progress check; AI-generated tests first | If < 60 % of W2 P0 by day 3, cut `FR-REP-09`, defer RN-independent extras; escalate with details |
| R-02 | RN ↔ native build incompatibilities (RN Gradle/AGP/Kotlin vs SDK AGP 8.7.3 / Kotlin 2.0.21) | 4 | 4 | 16 | Create RN skeleton in Week 1 and consume a published `0.1.0` AAR by end of Week 1/2 to expose problems early; align Kotlin via `kotlin.version` constraints | If versions clash, publish SDK built with the RN-required Kotlin/AGP or use a Gradle resolution strategy; fall back to the toolchain versions recommended by the chosen RN release |
| R-03 | Firebase/Firestore setup delay or free-tier limits (20k writes/day) | 3 | 4 | 12 | Create the project and rules in Week 1; use the Firestore emulator for CI/dev; batching and `samplingRate` | Use emulator for demos; Blaze with budget alert |
| R-04 | Media3 event mapping yields duplicate/phantom events (seek, audio focus, rebuffer vs initial buffering) | 4 | 3 | 12 | State-machine tests with a scripted fake `Player`; FR-PB-11 de-bounce; dedicated reason metadata; manual scenario matrix on device | Add `AnalyticsListener` inside the adapter for disambiguation |
| R-05 | Event loss on process death within coalescing window | 3 | 3 | 9 | 500 ms/20-event window; flush on `onStop`/`stop()`; documented NFR-REL-02 | Reduce window or write-through for terminal/error events |
| R-06 | WorkManager timing (Doze, 15-min minimum periodic) delays reporting; flaky worker tests | 3 | 3 | 9 | Expedited one-time work on thresholds/connectivity/`flush()`; `TestListenableWorkerBuilder`; no real time in tests | Provide manual `flush()` and "Sync now" action in dashboard |
| R-07 | Client-write security (anonymous token abuse, fake data) | 3 | 4 | 12 | App Check + rules + validation + quotas; documented in ADR-001 | Move ingestion behind Cloud Function behind `RemoteDataSource` |
| R-08 | `mavenLocal()` staleness/skew between repos | 3 | 3 | 9 | Pinned exact version; republish script in README; `--refresh-dependencies`; record SDK commit in RN README | Bump patch version per publish |
| R-09 | AI-generated code contains hallucinated APIs or subtle concurrency bugs | 4 | 4 | 16 | AGENTS.md rules, review checklist, tests-first, never trust unverified API names, decision log | Revert and re-spec; add rule to AGENTS.md |
| R-10 | `firebase-firestore-ktx` deprecation / BoM upgrades break build | 2 | 3 | 6 | Pin BoM 33.7.0; use only main-artifact APIs | Swap to `firebase-firestore` artifact (no code change expected) |
| R-11 | Room schema churn forces migrations mid-project | 3 | 3 | 9 | Freeze v1 schema design in Week 2 day 1 from the documented model; migration tests mandatory | Only additive columns; bump with migration + test |
| R-12 | Performance budgets missed on low-end devices | 2 | 4 | 8 | Early microbenchmarks; hot path is `trySend` only; batching; Week 4 profiling time | Tune coalescing window, reduce metadata, sampling |
| R-13 | Confidential company code exposed to AI tools / policy breach | 2 | 5 | 10 | Follow company AI policy; use the sample host or redacted snippets; no secrets/PII in prompts | Stop and consult security/team lead |
| R-14 | Kotlin/KSP/AGP version mismatch breaks Room codegen | 2 | 3 | 6 | Versions pinned together in catalog (Kotlin 2.0.21 ↔ KSP 2.0.21-1.0.28 ↔ AGP 8.7.3 ↔ Gradle 8.10.2); build verified | Upgrade as a set only |
| R-15 | RN re-render storms / bridge flooding under live events | 3 | 3 | 9 | Batched store commits (250 ms), selectors, memoized rows, `FlatList` tuning, throttled `onSyncStateChanged` | Lower live-event rate, sample on native side |
| R-16 | Firebase not initialized in host (missing `google-services.json`) | 3 | 2 | 6 | Typed `RemoteFailure`; capture continues locally; README setup checklist | Provide diagnostic hint in `onSdkError` |
| R-17 | Existing company app unavailable or difficult to modify | 3 | 4 | 12 | Keep SDK host-independent; build a minimal Media3 host screen inside the RN demo app for integration and demo | Demo with RN host app only; document company-app integration steps |

## 5. Deviation and change log

Deviations from the specs or the `.docx` are recorded here with reason, impact and approval.

| # | Date | Deviation | Reason | Impact | Approved by |
|---|---|---|---|---|---|
| D-01 | 2026-12-10 | Additive event fields `sequenceNumber`, `schemaVersion` beyond the assignment's payload list | Deterministic ordering and payload evolution (requirement analysis G-05) | Extra Firestore index + 2 columns | Pending review (Phase 1–2) |
| D-02 | 2026-12-10 | JUnit 4 only (assignment lists "JUnit 5 / JUnit 4") | Android JVM ecosystem, `room-testing`, MockK work without extra engine setup | None | Pending review |
| D-03 | 2026-12-10 | Week 1 implementation work (Phases 3–4) starts after the Phase 1–2 review | Requested review gate | Week 1 completion moves to end of Phase 4 | Requested by project owner |

## 6. Quality gates

| Gate | When | Criteria |
|---|---|---|
| Phase 1–2 review | now | All 14 documents + Gradle scaffold complete; Mermaid diagrams parse; build green |
| PR gate | every PR | Build + unit tests green; AGENTS.md DoD checklist; AI review checklist run; docs updated |
| Weekly gate | end of week | All AC-Wn items met or deviation recorded (§5); evidence checklist in `acceptance-criteria.md` |
| Release gate (Week 4) | final | AC-W4-01…12 incl. 0 open Critical/High defects, reproducible clean build |

## 7. Cadence and evidence

- Daily: progress update (done / next / blockers with technical detail).
- Per task: branch `feat/<task-id>-<slug>`, Conventional Commits, PR with spec IDs, test evidence, AI decision log rows.
- Weekly: evidence pack (specs/architecture updates, task status, commits/PRs, builds, test reports, defects, AI
  examples, demo, self-assessment) and recorded feedback for next week's plan.
- Docs are updated in the same PR as behaviour changes; the plan and tasks are re-baselined at each weekly gate.
