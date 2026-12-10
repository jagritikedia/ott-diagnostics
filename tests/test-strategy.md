# Test Strategy — OTT Diagnostics SDK & RN Dashboard

Source of truth: `AI_Driven_OTT_Diagnostics_SDK_Assignment.docx` (unit, integration, regression and performance
testing; weekly test-count gates). Practices and edge-case recipes: `../skills/testing-and-validation.md`. Gates:
`../specs/acceptance-criteria.md`. Targets: `../specs/non-functional-requirements.md`.

## 1. Objectives

1. Prove functional requirements (FR-*) and non-functional targets (NFR-*) with automated, deterministic tests.
2. Make every mandatory failure mode reproducible on the JVM (network drop mid-sync, process death, concurrent
   writes, duplicates, exponential backoff).
3. Catch regressions on every change within a 90-second unit suite.
4. Provide measured performance and leak evidence in Week 4.

## 2. Test pyramid and layers

| Layer | Scope | Location / runner | Speed | Counts toward |
|---|---|---|---|---|
| **Unit** | One class with fakes: `RetryPolicy`, `EventMapper`, `SessionManager`, `PlaybackEventManager`, `DeviceInfoCollector`, `NetworkMonitor`, `ErrorSanitizer`, config validation | `diagnostics-sdk/src/test/.../<pkg>/`, JUnit 4 | < 200 ms each | Unit gates 20 / 60 / 80 |
| **Integration (JVM)** | Several real components together: Room in-memory DB + repository + `EventWriter` + `BatchProcessor` + `FakeRemoteDataSource`; `TestListenableWorkerBuilder` for `EventSyncWorker`; manager → repository → DB pipeline | `src/test/.../integration/` (package `integration`, class suffix `IntegrationTest`) | < 2 s each | Integration gate ≥ 20 (Week 4) |
| **Concurrency** | N producers/consumers on a shared DB or manager, deterministic via `runTest` + controlled executors | within unit/integration | < 3 s | EC-03, EC-09 |
| **Lifecycle** | `start/stop/shutdown`, listener registration/removal, attach/detach, background/foreground | unit + integration | fast | EC-06, EC-11, EC-12 |
| **Contract/Schema** | Event payload keys/types, allowed-field (PII) test, Room schema migration, Firestore document mapping | unit | fast | NFR-SEC-01, NFR-REL-09 |
| **Instrumented / device** *(Week 2–4, as needed)* | Real Media3 `ExoPlayer`, real `ConnectivityManager`, real Room on device, `adb` process kill | `src/androidTest` or manual scripted checklist with logs | minutes | Evidence for AC-W2-02, AC-W4-04/05 |
| **RN unit/component** | Services, stores, hooks, components with `NativeModules` and Firestore mocked | `ott-diagnostics-rn` Jest + `@testing-library/react-native` | fast | RN gate ≥ 25 (Week 3) |
| **RN ↔ Native integration** | `OttDiagnosticsModule` against a fake SDK facade (JVM); on-device run of 7 APIs + events | RN repo Android unit tests + manual E2E checklist | mixed | AC-W3-02/03/10 |
| **Performance** | Microbenchmarks, soak, profiler/Perfetto, RN perf monitor | scripts + manual evidence | minutes–hours | Week 4 results table (§7) |
| **Regression** | Every fixed defect gets a failing-first test; full suite on every PR | CI/local | — | Defect log |

Target distribution at Week 4 (SDK): ≥ 80 unit (≈ 65 %) / ≥ 20 integration (≈ 20 %) / device & perf checks (≈ 15 %).

## 3. Tooling

| Need | Tool (pinned in `gradle/libs.versions.toml`) |
|---|---|
| Test framework | JUnit 4 (`junit:4.13.2`) |
| Mocking | MockK 1.13.13 (strict by default) |
| Coroutines | `kotlinx-coroutines-test` 1.9.0: `runTest`, `StandardTestDispatcher`, `advanceTimeBy` |
| Flow assertions | Turbine 1.2.0 |
| Room | `room-testing` 2.6.1 (`MigrationTestHelper`), `Room.inMemoryDatabaseBuilder` |
| WorkManager | `work-testing` (`TestListenableWorkerBuilder`) — added to the catalog with the first worker test (Week 2, documented in the PR as a justified test-only dependency) |
| Android classes on JVM | Constructor-injected wrappers + fakes; `testOptions.unitTests.isReturnDefaultValues = true` as safety net; Robolectric is **not** used unless a framework class cannot be abstracted (then ADR note) |
| Coverage | JaCoCo (Week 4, `testDebugUnitTest` + report) |
| Static checks | Kotlin compiler warnings as errors for `src/main` (Week 2), Android Lint (`lintRelease`), `rg` boundary scripts (`skills/android-development.md` §6) |
| Leaks | LeakCanary in the host/sample **debug** build only |
| Traces | Android Studio Profiler, Perfetto, StrictMode, `adb shell dumpsys meminfo/cpuinfo/batterystats` |
| RN | Jest, `@testing-library/react-native`, `jest-fetch`-free (Firestore mocked via module mock), ESLint, `tsc --noEmit` |

Shared test doubles (package `com.ott.diagnostics.testing` in `src/test`): `FakeClock`, `TestDispatcherProvider`,
`FakeConnectivitySource`, `FakeRemoteDataSource` (scripted outcomes + latency + call log), `FakePlayerAdapter`,
`InMemoryDeviceIdStore`, `FakeLogSink`, `EventFactory` (builders with deterministic ids).

## 4. Coverage and count targets

| Metric | Week 1 | Week 2 | Week 3 | Week 4 |
|---|---|---|---|---|
| SDK unit tests (cumulative) | ≥ 20 | ≥ 60 | ≥ 60 (no regressions) | ≥ 80 |
| SDK integration tests | — | ≥ 6 (preview) | ≥ 6 | ≥ 20 |
| RN tests | — | — | ≥ 25 | ≥ 25 (+ perf tests) |
| Line coverage (logic packages) | informational | ≥ 70 % | ≥ 75 % | ≥ 80 % lines, ≥ 70 % branches |
| Flaky tests | 0 | 0 | 0 | 0 |

"Logic packages" = `core`, `device`, `network`, `playback`, `storage`, `reporting` excluding generated Room code. Thin
framework wrappers (Media3, Firestore) are covered by contract tests with fakes plus device checks.

Per-package guideline for Week 1 (≥ 20): `core` ≥ 5 (clock, dispatchers, logger levels/redaction, sanitizer, id generator),
`device` ≥ 6 (fields mapped, id persisted/stable, caching, forbidden fields absent, emulator flag, memory), `network`
≥ 6 (type mapping, metered, validated, offline, flow emits distinct values, callback unregistered on cancel), `api`
≥ 3 (config validation boundaries), rest as needed.

## 5. Edge-case matrix (mandatory; IDs defined in `skills/testing-and-validation.md` §4)

| ID | Scenario | Layer | Package under test | Primary assertion | Week |
|---|---|---|---|---|---|
| EC-01 | Network drops mid-sync | Integration | `reporting` + `storage` | Synced subset `SYNCED`; rest `PENDING` with `attemptCount+1`; no loss/dup after next run | 2 |
| EC-02 | Process death with `IN_FLIGHT` rows / mid-batch | Integration | `storage`, `core`, `reporting` | Recovery resets to `PENDING`; delivered exactly once; queue persisted across DB reopen | 2 |
| EC-03 | Concurrent DB writes (inserts + status updates + retention) | Concurrency | `storage` | Final counts exact; no lock errors; ordering preserved | 2 |
| EC-04 | Duplicate event prevention (local insert, replayed batch, double callback) | Unit + integration | `storage`, `reporting`, `playback` | Duplicate returns `-1`/ignored; remote doc count unchanged; de-bounce within 50 ms | 2 |
| EC-05 | Exponential backoff | Unit + integration | `reporting` | Exact delay table, cap, jitter bounds, overflow safe; not retried before `nextAttemptAtMs` | 2 |
| EC-06 | App background/foreground | Lifecycle | `api`, `reporting` | One flush enqueued per transition; no duplicate work | 2 |
| EC-07 | Server/storage failure (permanent error, DAO throws) | Integration | `reporting`, `storage` | Quarantine after 10 attempts; healthy events continue; host not crashed | 2 |
| EC-08 | Network recovery | Integration | `network`, `reporting` | Debounced expedited sync on offline→online | 2 |
| EC-09 | Simultaneous events from many threads | Concurrency | `playback`, `storage` | 1 000/1 000 persisted, strictly increasing `sequenceNumber` | 2 |
| EC-10 | Retention/cleanup | Unit + integration | `storage` | Age and cap rules; un-synced young rows kept | 2 |
| EC-11 | Listener lifecycle after `stop()` | Lifecycle | `api`, `playback`, `network` | 0 collectors, callbacks unregistered, adapter detached | 2 |
| EC-12 | Public API misuse and concurrency | Lifecycle | `api` | No exceptions; single init under 8 threads | 2 |
| EC-13 | PII/log safety | Unit | `core`, `device` | Sanitizer strips URLs/tokens; model keys ⊆ allowed set | 1–2 |

## 6. Test data and determinism rules

- IDs from `IdGenerator` fake (`evt-0001`…); time from `FakeClock`; random jitter from `Random(seed = 42)`.
- No wall-clock, no sleeping, no network, no shared files (use `TemporaryFolder`).
- Seed generators for DB volume tests: 50 000 events across 1 000 sessions, 3 devices, mixed types/statuses.
- Fixtures for RN come from real SDK output captured during demos, with identifiers scrubbed.
- Tests may not rely on execution order; each builds its own graph.

## 7. Performance, leak and soak testing (Week 4)

| Test | Method | Pass criteria (NFR) | Result (filled in Week 4) |
|---|---|---|---|
| Player-callback cost | JVM timing harness + Perfetto | NFR-PERF-01 | — |
| Main-thread I/O | StrictMode `penaltyDeath` in sample; Studio main-thread trace | NFR-PERF-02, NFR-THR-01 | — |
| Throughput | 1 000-event burst, 500 events/s for 60 s | NFR-PERF-07/08 | — |
| DB query latency | Seeded 50 000 rows; paged filtered reads | NFR-PERF-09 | — |
| CPU/battery | 30-min playback, profiler + `dumpsys cpuinfo/batterystats` | NFR-PERF-05/11 | — |
| Heap/native memory | 60-min soak, `dumpsys meminfo` every 10 min | NFR-PERF-06 | — |
| Leaks | LeakCanary after attach/detach ×50, start/stop ×50, activity rotation | AC-W4-04 | — |
| ANR soak | 30-min monkey + playback + airplane-mode toggles | NFR-THR-01 | — |
| Sync efficiency | Fake/emulator Firestore: 5 000 pending events | NFR-PERF-10 | — |
| RN bridge/render | Perf monitor, Jest timers, 500 events/s burst, 1 000-row timeline | NFR-PERF-12/13 | — |

The "Result" column is filled with measured values (device model, OS, build, date) in Week 4; empty cells are tracked as
task `W4-03`, not as placeholders in shipped docs.

## 8. Defect handling

Severity: **Critical** (crash of host, data corruption, security), **High** (lost/duplicated events, ANR, wrong
event semantics), **Medium** (incorrect metadata, minor leak), **Low** (cosmetic/docs). Every defect: reproduce → failing
test → fix → verify → regression test → defect log row (in PR description or `plans/` log). Gate: 0 open Critical/High
at Week 4.

## 9. Execution commands

```bash
./gradlew :diagnostics-sdk:testDebugUnitTest                 # all JVM tests
./gradlew :diagnostics-sdk:testDebugUnitTest --tests "com.ott.diagnostics.storage.*"
./gradlew :diagnostics-sdk:assembleRelease                   # AAR + explicitApi check
./gradlew :diagnostics-sdk:lintRelease                       # Android Lint
python3 - <<'PY'                                             # count tests from XML reports
import glob, xml.etree.ElementTree as E
t=f=s=0
for p in glob.glob('diagnostics-sdk/build/test-results/testDebugUnitTest/*.xml'):
    r=E.parse(p).getroot(); t+=int(r.get('tests'));f+=int(r.get('failures'))+int(r.get('errors'));s+=int(r.get('skipped'))
print(f"tests={t} failures={f} skipped={s}")
PY
```

Reports: `diagnostics-sdk/build/reports/tests/testDebugUnitTest/index.html`.
