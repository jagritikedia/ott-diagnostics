# Non-Functional Requirements — OTT Diagnostics SDK & RN Dashboard

Source of truth: `AI_Driven_OTT_Diagnostics_SDK_Assignment.docx` (Week 4: performance, reliability, security,
resource cleanup). Functional counterparts: `requirements.md`. Each NFR has an ID, a **measurable target**,
and a **verification method** (VM). Reference device class for all numbers: mid-range Android 10+ phone
(4 GB RAM, ~2019 SoC) unless stated; the emulator is only valid for functional checks.

## 1. Performance and resource overhead (`NFR-PERF`)

| ID | Requirement | Target | Verification |
|---|---|---|---|
| NFR-PERF-01 | Main-thread cost per player callback (map + `trySend`) | p99 ≤ 1 ms, max ≤ 5 ms | Microbenchmark / `System.nanoTime` harness in unit test (JVM) + Perfetto trace on device |
| NFR-PERF-02 | Main-thread blocking by any SDK public API | **0** calls that perform I/O or wait; `StrictMode` (`detectDiskReads/Writes/Network` + `penaltyDeath` in the sample app) shows 0 violations | StrictMode in sample app; code scan `rg runBlocking` = 0 |
| NFR-PERF-03 | `OttDiagnostics.initialize()` caller-thread time | ≤ 5 ms (heavy init deferred to the SDK scope) | JVM timing test + trace |
| NFR-PERF-04 | App start impact (no auto-init) | 0 ms added before host calls `initialize` (no ContentProvider/Initializer) | Manifest merge check |
| NFR-PERF-05 | Steady-state CPU while playing | Avg ≤ 1 % of one core attributable to SDK threads; peak ≤ 5 % during a batch sync | Android Studio Profiler / `adb shell dumpsys cpuinfo` over a 30-min session |
| NFR-PERF-06 | Memory overhead | Java heap delta ≤ 8 MB steady state; native (Room/SQLite) ≤ 5 MB; no growth > 1 MB over a 60-min soak after warm-up | `dumpsys meminfo` snapshots every 10 min; LeakCanary in sample app |
| NFR-PERF-07 | Event throughput | ≥ 500 events/s sustained into Room (single writer, coalesced transactions); 1 000-event burst loses 0 events (buffer 256 + backpressure to Room, drops only above 5 000/s and counted) | Stress test (JVM in-memory Room) |
| NFR-PERF-08 | Event latency to persisted | p95 ≤ 750 ms from player callback to committed row (write coalescing 500 ms) | Test with `FakeClock` + Perfetto spot check |
| NFR-PERF-09 | DB query latency | Filtered, paged read (limit 200) over 50 000 rows p95 ≤ 50 ms (indexed) | Instrumented/JVM benchmark with seeded DB |
| NFR-PERF-10 | Batch sync efficiency | One Firestore `WriteBatch` per ≤ `batchSize` (50 default; ≤ 500) events; ≤ 1 network commit per batch; whole sync run ≤ 8 min | Unit tests with fake remote; Firestore usage metrics |
| NFR-PERF-11 | Battery/network friendliness | WorkManager constraints only (`CONNECTED`); periodic interval ≥ 15 min; no wake locks or foreground services; upload payload ≤ 1 KB/event avg | Code review; `adb shell dumpsys batterystats` sample |
| NFR-PERF-12 | RN bridge latency | `getPlaybackEvents(limit=200)` p95 ≤ 150 ms native-side; live event → JS handler ≤ 200 ms | RN integration test, timing logs |
| NFR-PERF-13 | RN render performance | Timeline with 1 000 rows scrolls ≥ 55 fps on the reference device; ≤ 4 store commits/s under 500 events/s burst | Perf monitor, Jest fake-timer test |

## 2. Threading, ANR prevention and thread safety (`NFR-THR`)

| ID | Requirement | Target | Verification |
|---|---|---|---|
| NFR-THR-01 | ANR prevention | No SDK code path blocks Main > 16 ms; no `runBlocking`/`Thread.sleep`/lock waits on Main; WorkManager workers each ≤ 8 min and cancellable | Static scan + StrictMode + ANR soak (30 min, monkey) = 0 ANRs attributable to SDK |
| NFR-THR-02 | Thread-safe public API | Any public function callable concurrently from ≥ 8 threads without exceptions, deadlocks or corrupted state | Concurrency unit tests (EC-12) |
| NFR-THR-03 | Single-writer ordering | Per-session events are written in `sequenceNumber` order with no gaps unless events were dropped (then `dropped` counter > 0 and gap is logged) | Unit test EC-09 |
| NFR-THR-04 | Dispatcher discipline | All production coroutines use injected dispatchers; CPU-light mapping on `default`, disk/network on `io` | Code review checklist; test with `TestDispatcherProvider` proves no real-thread dependence |
| NFR-THR-05 | Lifecycle correctness | After `stop()`: 0 active SDK coroutines, 0 registered callbacks; after `shutdown()`: DB closed, scope cancelled | EC-11 unit tests; LeakCanary |
| NFR-THR-06 | Thread count | ≤ 4 additional long-lived threads from the SDK (shared dispatchers; Room query executor; WorkManager shared) | Thread dump during soak |

## 3. Reliability and offline durability (`NFR-REL`)

| ID | Requirement | Target | Verification |
|---|---|---|---|
| NFR-REL-01 | Offline durability | With no network for 24 h of simulated use, 0 events lost up to `maxStoredEvents`; oldest-synced-first eviction beyond it | Integration test with fake connectivity + Room |
| NFR-REL-02 | Process-death durability | After `kill -9` at any point, ≤ 1 coalescing window (≤ 20 events/500 ms) of un-persisted events may be lost; all persisted events are eventually delivered exactly once | Process-death test (EC-02); `adb shell am kill`/instrumented check |
| NFR-REL-03 | Exactly-once delivery (effective) | Duplicate Firestore documents = 0 across forced retries; duplicate local rows = 0 | EC-04 |
| NFR-REL-04 | Retry correctness | Backoff delays follow `min(30 s · 2^n, 1 h) ± 20 %`; event never retried before `nextAttemptAtMs`; poison events quarantined after 10 attempts and do not block others | EC-05, EC-07 |
| NFR-REL-05 | Network resilience | Mid-sync drop leaves 0 events in `IN_FLIGHT` after worker end/recovery; no event lost or duplicated | EC-01 |
| NFR-REL-06 | Graceful degradation | Storage, Firestore, WorkManager or Firebase-not-initialized failures never crash host; SDK enters degraded mode and reports `SdkError` | Fault-injection tests (EC-07) |
| NFR-REL-07 | Retention | Row count never exceeds `maxStoredEvents`; DB file ≤ 25 MB at the cap; cleanup does not hold write lock > 100 ms per batch | EC-10, DB size check |
| NFR-REL-08 | Data consistency | Session counters equal derived counts from events (0 mismatches in property/consistency test) | Unit/integration test |
| NFR-REL-09 | Schema safety | 100 % of schema versions have an automated migration test; 0 destructive migrations | `MigrationTestHelper` |
| NFR-REL-10 | Recovery after upgrade | Queue created by SDK vN is delivered by SDK vN+1 | Migration + worker test |

## 4. Deduplication (`NFR-DED`)

| ID | Requirement | Target | Verification |
|---|---|---|---|
| NFR-DED-01 | Event identity | `eventId` is UUIDv4 generated once at creation; never regenerated on retry | Test asserting identical id across attempts |
| NFR-DED-02 | Local dedup | Second insert of an existing `eventId` is ignored and returns a duplicate result | DAO test |
| NFR-DED-03 | Remote dedup | Firestore doc id = `eventId`, written with `set` ⇒ replays overwrite identical content | Fake remote test; rules forbid updating event immutable fields |
| NFR-DED-04 | Player-callback dedup | Equal-type events in a session within 50 ms are collapsed (FR-PB-11) | Unit test |

## 5. Security and privacy (`NFR-SEC`)

| ID | Requirement | Target | Verification |
|---|---|---|---|
| NFR-SEC-01 | No PII collected | Only fields listed in FR-DEV-01/FR-NET-02 are collected; 0 forbidden identifiers (IMEI, ANDROID_ID, MAC, SSID, ad ID, IP, location, account) | Code review + test that serializes all models and checks allowed key set |
| NFR-SEC-02 | No runtime permissions | Merged manifest adds only `ACCESS_NETWORK_STATE` and `INTERNET` | Manifest check (`processReleaseManifest`) |
| NFR-SEC-03 | Safe logging | Release default `WARN`; no payloads/URLs/tokens at any level; `ErrorSanitizer` strips URL query strings, credentials, emails, long numeric ids | Unit tests EC-13 |
| NFR-SEC-04 | Transport security | TLS only (Firestore SDK default); no custom trust managers, no cleartext | Code scan; manifest has no `usesCleartextTraffic` |
| NFR-SEC-05 | Backend access control | Anonymous Auth + App Check + security rules (validation, no deletes, owner-bound writes, operator-only reads) | Rules unit tests (Firebase emulator) in Week 4 (Should) |
| NFR-SEC-06 | Secret hygiene | 0 secrets/`google-services.json` in repo or logs | `.gitignore` + secret scan (`gitleaks` or `rg` patterns) in CI/PR checklist |
| NFR-SEC-07 | Input validation | Metadata limits enforced; config validated; query `limit` capped at 1000 | Unit tests |
| NFR-SEC-08 | Data minimization & retention | Local retention ≤ 30 d; remote retention policy documented (Firestore TTL on `events.expireAt` = +90 d, Should) | Docs + TTL config |
| NFR-SEC-09 | Component exposure | SDK manifest declares no exported components | Manifest check |
| NFR-SEC-10 | Dependency hygiene | All versions pinned in the catalog; no unmaintained libs; new deps justified | Review checklist |

## 6. Size, compatibility and maintainability (`NFR-MNT`)

| ID | Requirement | Target | Verification |
|---|---|---|---|
| NFR-MNT-01 | SDK AAR size | Release AAR (excluding transitive deps) ≤ 300 KB at 0.1.0 and ≤ 500 KB at 1.0; transitive additions limited to Room, WorkManager, Firestore, coroutines (no new heavy libs) | `ls -l build/outputs/aar` in CI/check |
| NFR-MNT-02 | Method count/footprint | ≤ 1 500 SDK methods (R8-shrunk host) | `dexcount` or APK analyzer (Week 4) |
| NFR-MNT-03 | Compatibility | `minSdk 24`, `compileSdk 35`; works with Media3 ≥ 1.2 (host-provided); Java/Kotlin 17 | Build; compile against minimum supported Media3 in a CI matrix (Should) |
| NFR-MNT-04 | Public API stability | `explicitApi()` on; `api/` documented; semantic versioning; binary-compat check (Should, `binary-compatibility-validator`) | Build |
| NFR-MNT-05 | Test quality | ≥ 80 % line / ≥ 70 % branch coverage on `core`, `storage`, `reporting`, `playback` logic (excl. generated Room code and the thin Media3/Firestore wrappers covered by fakes) | JaCoCo in Week 4 |
| NFR-MNT-06 | Package boundaries | 0 violations of `AGENTS.md` §3 | `rg` checks in `skills/android-development.md` §6; (Should) ArchUnit-style test |
| NFR-MNT-07 | Documentation currency | Specs, ADRs, tasks updated in the same PR as the behaviour change | PR checklist |
| NFR-MNT-08 | Reproducible builds | Clean clone builds with `./gradlew assembleRelease testDebugUnitTest` with pinned Gradle wrapper + version catalog | README steps verified on a clean checkout |

## 7. Scalability (`NFR-SCL`)

| ID | Requirement | Target | Verification |
|---|---|---|---|
| NFR-SCL-01 | Backend write volume | ≤ 20 events/session-minute typical; design supports ≥ 100 000 devices at ≤ 1 batch/15 min/device without hot-spotting (UUID doc ids) | Capacity note in ADR-001 |
| NFR-SCL-02 | Firestore cost control | Batching, sampling (`samplingRate`), TTL, and a client kill-switch available | Config tests |
| NFR-SCL-03 | Client scale | Local queue supports 50 000 events with p95 query ≤ 50 ms | NFR-PERF-09 |
| NFR-SCL-04 | Extensibility | Adding a player adapter requires 0 changes outside `playback/` + wiring | Design review (FR-PL-05) |

## 8. Observability of the SDK itself (`NFR-OBS`)

| ID | Requirement | Target |
|---|---|---|
| NFR-OBS-01 | `SyncState` exposes pending/in-flight/synced/failed/dropped counters and `lastError` | Always up to date within 1 s of change |
| NFR-OBS-02 | WARN+ SDK logs retained in a bounded ring (200) | Retrievable via API (FR-LOG-03) |
