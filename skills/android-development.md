# Skill: Native Android SDK Development (Kotlin)

**Use when:** adding or changing anything under `diagnostics-sdk/` (features, Room, WorkManager, Media3
adapter, Gradle).
**Prerequisite reading:** `AGENTS.md` (hard rules §2, package boundaries §3), the relevant `specs/` IDs,
`architecture/system-architecture.md`.

---

## 1. Inputs (do not start without these)

| Input | Where it comes from |
|---|---|
| Task ID and goal | `tasks/task-breakdown.md` |
| Requirement IDs (`FR-*`, `NFR-*`, `AC-*`) | `specs/*.md` |
| Target package(s) | `AGENTS.md` §3 (decide the feature package first) |
| Public API impact (yes/no) | If yes, the KDoc contract and `api/` change are part of the task |
| Schema impact (Room / Firestore / event payload) | If yes, a migration + schema export + spec update are required |

## 2. Step-by-step workflow

1. **Restate** the requirement, list the acceptance criteria you will satisfy, and list the files you
   expect to touch. If you will add a package dependency edge, check it against `AGENTS.md` §3.1.
2. **Define the contract first.** Write the interface / data class / sealed type (with KDoc: threading,
   thread-safety, errors). Keep the `api/` surface minimal; everything else `internal`.
3. **Write failing tests** in the mirrored `src/test/java/com/ott/diagnostics/<pkg>/` (see
   `skills/testing-and-validation.md`). Include at least one edge case from its mandatory list when the
   change touches storage or reporting.
4. **Implement** against the contract using constructor injection (`DispatcherProvider`, `Clock`,
   `SdkLogger` are always injected). Wire it in `core/InternalServiceLocator` only.
5. **Run** `./gradlew :diagnostics-sdk:testDebugUnitTest` (and `:diagnostics-sdk:assembleRelease` for
   build-affecting changes). Fix until green.
6. **Self-review** with the checklist in `skills/ai-assisted-development.md` §6 and the constraints below.
7. **Update docs**: spec/architecture/task checkboxes, and ADRs if a decision changed.
8. **Commit** with Conventional Commits and the Task ID.

## 3. Rules by topic

### 3.1 Coroutines & Flow
- One SDK-owned scope: `CoroutineScope(SupervisorJob() + dispatchers.default)` built in the locator and
  cancelled in `shutdown()`. Child jobs for each long-lived collector are stored so `stop()` can cancel them.
- Use `withContext(dispatchers.io)` inside repositories/data sources for disk and network. Never expose a
  `suspend` function that silently needs a particular caller dispatcher.
- Player/system callbacks → bounded pipeline: `Channel<DiagnosticEvent>(capacity = 256, onBufferOverflow =
  DROP_OLDEST)` or `MutableSharedFlow(replay = 0, extraBufferCapacity = 256, onBufferOverflow = DROP_OLDEST)`,
  fed with `trySend`/`tryEmit` (non-suspending, never blocks Main). Overflow is counted and logged once
  per N drops, never silently ignored.
- Exposed state: `StateFlow` (read-only via `asStateFlow()`); events: `SharedFlow` (read-only via
  `asSharedFlow()`). Never expose `Mutable*`.
- Serialize per-session ordering with a single consumer coroutine (single writer) — do not use ad-hoc
  `synchronized` blocks around suspend calls. Use `Mutex` (never `synchronized`) when a critical section
  contains a suspension point.
- Always rethrow `CancellationException`. Use `runCatching` only where you re-throw cancellation, or use
  `try/catch (e: Exception) { if (e is CancellationException) throw e ... }`.
- `flowOn` for upstream context; `catch {}` operator before `collect`; `distinctUntilChanged()` for state.
- No `lateinit` for state that can be read before init; no `GlobalScope`; no `runBlocking` in `src/main`.

### 3.2 Room (storage/)
- Entities, DAOs, `DiagnosticsDatabase` are `internal` and live only in `storage/`. Domain/public models
  stay in `api/model`; map explicitly (`EventMapper`).
- `eventId` (UUIDv4 string) is the primary key; inserts use `OnConflictStrategy.IGNORE` and return the row
  id (`-1L` = duplicate) so dedup is observable and testable.
- Status transitions are single atomic SQL statements (e.g. `UPDATE ... SET status='IN_FLIGHT' WHERE
  eventId IN (:ids) AND status='PENDING'`) or `@Transaction` — never read-modify-write across two DAO calls
  without a transaction.
- Index every column used in `WHERE`/`ORDER BY` (`status`, `nextAttemptAtMs`, `sessionId`, `timestampMs`,
  `eventType`, `deviceId`).
- Queries returning many rows use paging by `LIMIT :limit` (batch size) — never `SELECT *` unbounded into
  memory. Observed queries return `Flow`.
- **Migrations:** `exportSchema = true`; every version bump ships an explicit `Migration` + a
  `MigrationTestHelper` test. `fallbackToDestructiveMigration()` is forbidden (it would silently drop
  un-synced diagnostics). Schemas are committed under `diagnostics-sdk/schemas/`.
- DB opened with WAL (default), single process; DB name `ott_diagnostics.db`. Close on `shutdown()` only.
- Retention (`RetentionManager`): delete `SYNCED` older than `syncedRetentionDays` (7), delete any older than
  `maxRetentionDays` (30), enforce `maxStoredEvents` (50 000, oldest `SYNCED` first). Runs off Main, in
  batches (`DELETE ... WHERE eventId IN (SELECT ... LIMIT 500)`) to keep write locks short.

### 3.3 WorkManager (reporting/)
- `EventSyncWorker : CoroutineWorker`. Unique work names: `ott_diag_sync_periodic` (`enqueueUniquePeriodicWork`,
  `KEEP`, 15 min) and `ott_diag_sync_now` (`enqueueUniqueWork`, `APPEND_OR_REPLACE`/`KEEP`).
- Constraints: `NetworkType.CONNECTED`; never require charging/idle for diagnostics. Do not use
  `UNMETERED` unless `Config.syncOnUnmeteredOnly` is set.
- Backoff: `setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)`. Return `Result.retry()`
  for transient failures, `Result.success()` when the queue is empty or only quarantined events remain,
  `Result.failure()` only for non-recoverable configuration errors (e.g. Firebase not initialized).
- Per-event retry state (`attemptCount`, `nextAttemptAtMs`) is persisted so process death does not reset
  backoff; `RetryPolicy` is a pure function (`delay = min(base * 2^attempt, cap) ± jitter`), unit-tested.
- `doWork()` is idempotent: it may be killed at any await point; on restart `IN_FLIGHT` rows older than the
  lease (5 min) or all `IN_FLIGHT` rows at SDK init are returned to `PENDING`.
- Must honour cancellation (`isStopped`/`ensureActive()`) between batches; keep each run under ~8 min.
- Worker obtains dependencies from `InternalServiceLocator`; if SDK state is gone after process death the
  worker re-initializes from persisted config (no host `Application` callbacks may be assumed).
- No custom `Configuration.Provider` takeover of the host's WorkManager configuration.

### 3.4 Media3 listener lifecycle (playback/)
- Only `Media3PlayerAdapter` imports `androidx.media3.*`. It implements `PlayerDiagnosticsAdapter` and
  registers exactly one `Player.Listener` (+ `AnalyticsListener` only if truly needed).
- `attach(player)` registers on the player's application thread (Media3 requires access from
  `player.applicationLooper`); `detach()` removes the listener, clears the player reference, and is
  idempotent. Hold the player via `WeakReference`.
- Map callbacks → neutral `PlayerSignal` values; **no logic** inside listener methods beyond mapping and
  `trySend`. Position is read from `player.currentPosition` on the callback thread (cheap, no I/O).
- Event mapping (authoritative list in `specs/requirements.md` FR-PB-*): `onPlaybackStateChanged`
  (`STATE_BUFFERING` → `BUFFERING_STARTED`, back to `READY` → `BUFFERING_ENDED`, `STATE_ENDED` →
  `PLAYBACK_COMPLETED`), `onIsPlayingChanged`, `onPlayWhenReadyChanged`, `onPlayerError`,
  `onMediaItemTransition` (new session). Distinguish initial buffering from rebuffering and pause-induced
  state changes to avoid duplicate/phantom events.
- Detach on `Player.release()` / host lifecycle `onStop`/`onDestroy` as documented in the integration guide;
  `PlayerDiagnosticsAdapter.detach()` must also be called by `DiagnosticsSdk.stop()`.

### 3.5 Memory-leak prevention
- No static references to `Context`, `Player`, `Activity`, listeners or lambdas capturing them.
  `InternalServiceLocator` stores only the application context.
- Every `register*` has a paired `unregister*` executed in `stop()`: `ConnectivityManager.NetworkCallback`,
  `Player.Listener`, any `BroadcastReceiver`, Flow collector jobs.
- `callbackFlow { ... awaitClose { unregister } }` for system callbacks.
- Bound every in-memory buffer (channel capacity, LRU of last N session states, max metadata size).
- LeakCanary is added to the *sample/host* debug build for verification (not as an SDK dependency);
  verification steps live in `tests/test-strategy.md` §7.

### 3.6 Gradle & publishing
- Dependencies only via `gradle/libs.versions.toml`; pinned versions; `compileOnly` for Media3.
- `explicitApi()` stays on. `consumer-rules.pro` keeps only `com.ott.diagnostics.api.**`.
- Publishing: `./gradlew :diagnostics-sdk:publishReleasePublicationToMavenLocal`. Do not publish to remote
  repositories from AI-driven sessions (high-risk action — suggest the command only).

## 4. Expected outputs

For each task deliver: (a) production code in the right package, (b) unit tests in the mirrored test
package, (c) updated KDoc, (d) updated docs/task checkboxes, (e) a short change summary: *what changed, why,
files modified, tests run, new dependency edges (if any)*.

## 5. Constraints (quick list)

No Hilt/Dagger/Koin · No `runBlocking`/`GlobalScope` · No Main-thread I/O · No concrete Media3 outside
`Media3PlayerAdapter` · No Firebase outside `FirestoreDataSource` · No Room outside `storage/` · No PII ·
No `fallbackToDestructiveMigration` · No `!!` · No unbounded queues/queries · No hard-coded dispatchers/time ·
No new dependency without justification.

## 6. Validation criteria (a task is accepted only if all are true)

- [ ] `./gradlew :diagnostics-sdk:testDebugUnitTest` passes; new tests fail without the production change.
- [ ] `./gradlew :diagnostics-sdk:assembleRelease` passes with `explicitApi()` errors = 0.
- [ ] No new forbidden import (verify: `rg "import androidx.media3" diagnostics-sdk/src/main` only matches
      `playback/Media3PlayerAdapter.kt`; same idea for `com.google.firebase`, `androidx.room`, `androidx.work`).
- [ ] `rg "runBlocking|GlobalScope|Thread.sleep|!!" diagnostics-sdk/src/main` returns nothing.
- [ ] Every registered listener/callback has a tested unregister path.
- [ ] Schema changes: migration + exported schema JSON + migration test.
- [ ] Docs and task checkboxes updated; commit message follows Conventional Commits.
