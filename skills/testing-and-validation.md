# Skill: Testing & Validation

**Use when:** writing, generating, reviewing or debugging tests for `:diagnostics-sdk` (and, by analogy, the
RN app — see `skills/react-native-development.md` §10). Coverage targets and the full matrix are in
`tests/test-strategy.md`.

---

## 1. Inputs

| Input | Source |
|---|---|
| Production class/contract under test | The interface + KDoc (write tests against the contract, not the implementation) |
| Requirement/acceptance IDs | `specs/*.md` — each test names the behaviour it proves |
| Edge-case checklist | §4 below |
| Test layer | JVM unit (`src/test`), Room/JVM integration (`src/test` with in-memory DB), instrumented (`src/androidTest`, from Week 4 only if required) |

## 2. Tooling & conventions

| Concern | Tool |
|---|---|
| Runner / assertions | JUnit 4 (`org.junit.Test`, `Assert.*`); `@get:Rule` for `TemporaryFolder`, custom rules |
| Mocking | MockK (`mockk`, `coEvery`, `coVerify`, `slot`, `relaxed = false` by default) |
| Coroutines | `kotlinx-coroutines-test`: `runTest`, `StandardTestDispatcher(testScheduler)`, `advanceUntilIdle`, `advanceTimeBy`, `runCurrent` |
| Flows | Turbine: `flow.test { awaitItem(); expectNoEvents(); cancelAndIgnoreRemainingEvents() }` |
| Room | `Room.inMemoryDatabaseBuilder(...)` with `allowMainThreadQueries()` **only in tests**, driven by a test dispatcher (`.setQueryExecutor(dispatcher.asExecutor())`); migrations via `room-testing` `MigrationTestHelper` |
| Time | `FakeClock` (`core/Clock` implementation controlled by the test) |
| Dispatchers | `TestDispatcherProvider(testDispatcher)` implementing `DispatcherProvider` |
| Network/Firestore | `FakeRemoteDataSource` (scriptable: success, transient failure, permanent failure, partial success, latency) — real Firestore is never touched in unit tests |
| Android classes | Prefer constructor-injected wrappers/fakes (e.g. `ConnectivitySource`) over mocking framework classes; `isReturnDefaultValues = true` is a safety net, not a design |

Naming: `` fun `given pending events when sync fails transiently then attempt count increments`() `` — one
behaviour per test; Arrange/Act/Assert with blank-line separation. Test doubles live under
`src/test/java/com/ott/diagnostics/testing/` (shared fakes; test-only code).

## 3. Step-by-step workflow

1. Identify the contract and enumerate behaviours: happy path, boundaries, failures, concurrency, lifecycle.
2. Pick the layer: pure logic (`RetryPolicy`, mapper, `ErrorSanitizer`) → plain JUnit; coroutine components
   → `runTest`; Flow → Turbine; DAO/Repository → in-memory Room; worker → `TestListenableWorkerBuilder`
   with fake dependencies injected through the locator test hook.
3. Write the failing test first; confirm it fails for the **right reason** (assertion, not exception in
   setup).
4. Implement/adjust production code; rerun until green.
5. Mutate mentally (or via a quick manual mutation): would the test fail if the line under test were
   removed/inverted? If not, strengthen it.
6. Run the full unit suite `./gradlew :diagnostics-sdk:testDebugUnitTest` 3× (flakiness check for
   concurrency tests: also `--rerun-tasks` once).
7. Record the test count delta against the weekly target in `specs/acceptance-criteria.md`.

## 4. Mandatory edge cases (each has ≥ 1 dedicated test; ID used in `tests/test-strategy.md`)

| ID | Scenario | How to test deterministically |
|---|---|---|
| EC-01 | **Network drops mid-sync** (batch partially uploaded, connection lost) | `FakeRemoteDataSource` succeeds for the first N events then throws `UnavailableException`; assert synced rows → `SYNCED`, the rest back to `PENDING` with `attemptCount+1`, worker returns `retry`, no event lost, no event duplicated on the next run |
| EC-02 | **Process death** with `IN_FLIGHT` rows / mid-batch | Build DB on a temp file path, insert `IN_FLIGHT` rows, drop all references, re-create database + repository + `ServiceLocator`, run recovery; assert rows return to `PENDING` and are uploaded exactly once. Also: pending rows survive DB close/reopen |
| EC-03 | **Concurrent DB writes** | `runTest` + N (e.g. 200) coroutines inserting on `Dispatchers`-like parallel test executor, simultaneously with a status update and retention cleanup; assert final count, no `SQLiteDatabaseLockedException`, no lost update, per-session ordering preserved |
| EC-04 | **Duplicate event prevention** | Insert same `eventId` twice (second returns `-1`), re-delivered batch after a lost ack (same ids uploaded twice → remote doc count unchanged, idempotent `set`), player callback fires twice for one transition (manager dedupes within window) |
| EC-05 | **Exponential backoff** | Table-driven `RetryPolicy` test: attempts 0..N → exact delays (jitter seed fixed/`Random(0)`), cap respected, overflow-safe for attempt ≥ 31; worker integration test: time advanced with `FakeClock`, event not retried before `nextAttemptAtMs`, retried after |
| EC-06 | Backgrounding / foreground transitions | Lifecycle fake emits `STOPPED`/`STARTED`; assert flush-on-background is enqueued once, no work duplicated |
| EC-07 | Server/storage failure | `FakeRemoteDataSource` permanent error (`PERMISSION_DENIED`) → events quarantined (`FAILED_PERMANENT`) after `maxAttempts`, healthy events still flow; Room insert failure (disk full simulated by throwing DAO fake) → logged, SDK keeps running, host not crashed |
| EC-08 | Network recovery | `FakeConnectivitySource` flips offline → online; assert an expedited sync is scheduled once (debounced) |
| EC-09 | Simultaneous events (multiple sources within the same ms) | Emit 1 000 events from 8 coroutines; assert all persisted (or counted as dropped when overflow policy triggers — assert the counter) and `sequenceNumber` strictly increasing per session |
| EC-10 | Retention/cleanup | Seed rows with varied ages/statuses; assert only expected rows removed, un-synced young rows never deleted, row cap enforced oldest-synced-first |
| EC-11 | Listener lifecycle | After `stop()`: no active collectors (`coroutineContext.job.children` empty), adapter `detach` called, callbacks unregistered (verify with MockK) |
| EC-12 | Public API misuse | Double `start`/`stop`, call before `initialize`, call after `shutdown`, concurrent `start` from 8 threads → exactly one initialization, no exception to caller |
| EC-13 | PII/log safety | `ErrorSanitizer` strips URLs/tokens; `SdkLogger` redaction test; metadata limits enforced |

## 5. Anti-patterns (rejected in review)

`Thread.sleep`/`delay` with real time in tests · `runBlocking` · `Dispatchers.setMain` without resetting ·
sharing mutable fixtures between tests · asserting on log output instead of behaviour · over-mocking (mocking
data classes, the class under test, or Room DAOs when an in-memory DB is available) · tests that pass when the
production line is deleted · `relaxed = true` mocks hiding missing interactions · snapshot of timing via
wall-clock · ignoring `@Ignore`d tests without a Task ID.

## 6. Expected outputs

Test classes mirrored under `src/test/java/com/ott/diagnostics/<pkg>/`, shared fakes under `.../testing/`,
a test report (`diagnostics-sdk/build/reports/tests/testDebugUnitTest/index.html`), updated counts in
`specs/acceptance-criteria.md` / `tasks/task-breakdown.md`, and for any defect found: a regression test that
fails before the fix.

## 7. Constraints

Deterministic and hermetic (no network, no wall-clock, no randomness without fixed seed) · each unit test
< 200 ms, whole unit suite < 90 s · no test depends on execution order · no production code compiled only for
tests (use constructor injection) except `@VisibleForTesting internal` where unavoidable and justified.

## 8. Validation criteria

- [ ] All tests green locally, 3 consecutive runs, no flakiness.
- [ ] Each mandatory edge case EC-01…EC-13 relevant to the change has a test (listed in the PR).
- [ ] New logic has branch coverage ≥ target in `tests/test-strategy.md`.
- [ ] Tests fail when the production change is reverted (verify at least once per feature).
- [ ] Cumulative counts meet the weekly acceptance gate (20 / 60 / 80 unit; 20 integration by Week 4).
- [ ] No test uses forbidden constructs from §5.
