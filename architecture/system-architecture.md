# System Architecture — OTT Diagnostics SDK & React Native Dashboard

| | |
|---|---|
| Version | 1.1 (Phase 3 — Week 1 foundation implemented) |
| Source of truth | `AI_Driven_OTT_Diagnostics_SDK_Assignment.docx` |
| Requirement IDs | `../specs/requirements.md` (FR-*), `../specs/non-functional-requirements.md` (NFR-*) |
| Decisions | `technical-decisions.md` (ADR-001…ADR-005) |

## 1. Context and goals

The company's native Android OTT app plays content with AndroidX Media3 (ExoPlayer). We add a reusable
**Diagnostics SDK** (`:diagnostics-sdk`, package `com.ott.diagnostics`) that observes the player through a
player-agnostic adapter, enriches events with device and network context, persists them offline-first in Room,
and reports them in batches to Firebase Firestore via WorkManager. A separate **React Native** app
(`ott-diagnostics-rn`) visualizes the data through a Native Module (live/local data and controls) and
`@react-native-firebase/firestore` (history and cross-device views).

### Architectural principles

1. **Player-agnostic core.** Only `Media3PlayerAdapter` knows Media3 (ADR-004).
2. **Offline-first.** Capture never depends on connectivity; delivery is eventual and idempotent (ADR-001).
3. **Guest in the host app.** Zero Main-thread blocking, bounded memory, no crashes, no auto-init, no PII.
4. **Single module, strict packages.** Feature packages with a Repository per feature; boundaries enforced by
   rules in `AGENTS.md` §3 (ADR-002).
5. **Manual DI.** Constructor injection, one composition root (ADR-003).
6. **Thin bridge.** The RN Native Module only translates; all logic lives in the SDK or the RN service layer.
7. **Idempotency everywhere.** `eventId` is the identity from creation to Firestore document id.

### Week 1 implementation snapshot (Phase 3)

The following is **live in `:diagnostics-sdk`** today; everything else in this document remains the **target**
architecture for Week 2–4.

| Package | Shipped (Week 1) | Planned (Week 2+) |
|---|---|---|
| `api/` | `OttDiagnosticsSdk`, `DiagnosticsConfig`, `PlayerDiagnosticsAdapter`, `PlaybackEventListener`, public models (`PlaybackEventType`, `DiagnosticEvent`, `DeviceInfo`, `NetworkInfo`, …) | Rename/extend to full `OttDiagnostics` facade with `DiagnosticsResult`, `SyncState`, `shutdown()`, `flush()` (FR-API-*) |
| `core/` | `DispatcherProvider`, `Clock`, `SdkLogger`, `InternalServiceLocator` (idempotent init, start/stop) | `IdGenerator`, `ErrorSanitizer`, SDK-owned `CoroutineScope`, worker accessors |
| `device/` | `SharedPrefsDeviceIdProvider`, `AppPackageSource`, `DeviceInfoCollector`, `DeviceRepository` | Display metrics / memory fields if required by spec |
| `network/` | `ConnectivityDataSource`, `NetworkMonitor` (`StateFlow`), `NetworkCapabilitiesMapper`, `NetworkRepository` | Expedited sync on connectivity regain (`SyncScheduler`) |
| `playback/` | `PlaybackDiagnosticsGateway` + `StubPlaybackDiagnosticsGateway` (attach/detach, empty queries) | `Media3PlayerAdapter`, `PlaybackEventManager`, `SessionManager` |
| `storage/`, `reporting/` | — | Room queue, `EventRepository`, WorkManager, Firestore |

Public entry point today: **`OttDiagnosticsSdk`** (`initialize`, `startDiagnostics` / `stopDiagnostics`,
`getDeviceInfo`, `getNetworkInfo`, stub playback queries, `observeNetworkState`). Week 2 wires persistence and
replaces the playback stub without breaking the public model types.

## 2. Diagram 1 — Overall system architecture

```mermaid
flowchart LR
    subgraph Phone["Android device running the company OTT app"]
        subgraph Host["Company OTT App - native Android"]
            Player["AndroidX Media3 ExoPlayer"]
            HostCode["Host app code"]
        end
        subgraph SDK["diagnostics-sdk AAR"]
            Adapter["Media3PlayerAdapter"]
            Core["Diagnostics core: managers and repositories"]
            Room[("Room DB: event queue")]
            WM["WorkManager: EventSyncWorker"]
        end
        Player -->|"Player.Listener callbacks"| Adapter
        HostCode -->|"OttDiagnosticsSdk: initialize, startDiagnostics, stopDiagnostics, attachPlayer"| Core
        Adapter -->|"neutral PlayerSignals"| Core
        Core -->|"persist events"| Room
        WM -->|"read PENDING batches, mark state"| Room
    end

    Firestore[("Firebase Firestore: devices, sessions, events")]
    WM -->|"WriteBatch upload with backoff retry"| Firestore

    subgraph Dash["Support engineer device: ott-diagnostics-rn dashboard"]
        RNUI["React Native UI and Zustand stores"]
        NativeModule["OttDiagnosticsModule"]
        SDKCopy["Embedded diagnostics-sdk AAR via mavenLocal"]
        RNUI -->|"7 Promise APIs"| NativeModule
        NativeModule -->|"NativeEventEmitter events"| RNUI
        NativeModule -->|"public SDK API"| SDKCopy
    end

    RNUI -->|"react-native-firebase queries and snapshots"| Firestore
```

Notes: the dashboard and the OTT app can be the same app instance (demo) or different devices (support use). In
both cases history is read from Firestore and the dashboard's own SDK instance serves local/live data.

## 3. Diagram 2 — Component architecture

```mermaid
flowchart TB
    subgraph SdkLayers["diagnostics-sdk internal layers"]
        direction TB
        subgraph ApiLayer["api: public surface"]
            Entry["OttDiagnosticsSdk entry point - Week 1"]
            Config["DiagnosticsConfig"]
            AdapterIf["PlayerDiagnosticsAdapter"]
            Listener["PlaybackEventListener"]
            PubModels["Models: PlaybackEventType, DiagnosticEvent, PlaybackSession, DeviceInfo, NetworkInfo"]
        end
        subgraph PlaybackWk1["playback - Week 1 stub"]
            Gateway["PlaybackDiagnosticsGateway"]
            StubGw["StubPlaybackDiagnosticsGateway"]
        end
        subgraph Managers["playback - Week 2+"]
            PEM["PlaybackEventManager"]
            SM["SessionManager"]
            Media3["Media3PlayerAdapter"]
        end
        subgraph Collectors["device and network - Week 1"]
            DevInfo["DeviceInfoCollector"]
            DevId["SharedPrefsDeviceIdProvider"]
            NetMon["NetworkMonitor"]
            ConnSrc["ConnectivityDataSource"]
        end
        subgraph Repos["Repositories"]
            DevRepo["DeviceRepository"]
            NetRepo["NetworkRepository"]
            EvtRepo["EventRepository - Week 2"]
        end
        subgraph Data["storage and reporting - Week 2+"]
            RoomDb["DiagnosticsDatabase and DAOs"]
            Retention["RetentionManager"]
            Batch["BatchProcessor and RetryPolicy"]
            Worker["EventSyncWorker"]
            FsSource["FirestoreDataSource"]
        end
        subgraph CoreInfra["core"]
            Locator["InternalServiceLocator"]
            Disp["DispatcherProvider and Clock"]
            Logger["SdkLogger"]
        end
        Entry --> DevRepo
        Entry --> NetRepo
        Entry --> Gateway
        StubGw -.->|"implements"| Gateway
        Entry --> EvtRepo
        Gateway -.->|"Week 2 replaces stub"| PEM
        Media3 -.->|"implements"| AdapterIf
        Media3 --> Listener
        PEM --> AdapterIf
        PEM --> SM
        PEM --> DevRepo
        PEM --> NetRepo
        PEM --> EvtRepo
        DevRepo --> DevInfo
        DevInfo --> DevId
        NetRepo --> NetMon
        NetMon --> ConnSrc
        EvtRepo --> RoomDb
        Retention --> RoomDb
        Batch --> EvtRepo
        Batch --> NetRepo
        Batch --> FsSource
        Worker --> Batch
        Locator -.->|"wires"| Entry
    end

    subgraph RnLayers["ott-diagnostics-rn layers"]
        direction TB
        Screens["Screens: Overview, Sessions, Events Timeline, Errors and Logs"]
        Hooks["Hooks: useEvents, useSessions, useErrors, useLiveEvents"]
        Stores["Zustand stores: events, sessions, filters, device, network"]
        Services["Services: diagnosticsService, firestoreService"]
        NativeWrap["Native wrapper: OttDiagnostics.ts"]
        Screens --> Hooks
        Hooks --> Stores
        Stores --> Services
        Services --> NativeWrap
    end

    NativeWrap -->|"Native Module bridge"| Entry
    Services -->|"Firestore SDK"| FsSource
```

## 4. Layer design

### 4.1 `api/` — public surface (FR-API-*)

Exposes the only `public` types of the SDK. **Week 1** ships `OttDiagnosticsSdk`; **Week 2** evolves the facade
toward the full `OttDiagnostics` contract in `specs/requirements.md` (typed `DiagnosticsResult`, `shutdown`,
`flush`, `SyncState`) without changing the public **model** types below.

#### Implemented (Week 1) — `OttDiagnosticsSdk`

```kotlin
public object OttDiagnosticsSdk {
    public fun initialize(context: Context, config: DiagnosticsConfig = DiagnosticsConfig())
    public fun startDiagnostics()
    public fun stopDiagnostics()
    public fun isInitialized(): Boolean
    public fun isRunning(): Boolean
    public fun attachPlayer(adapter: PlayerDiagnosticsAdapter)
    public fun detachPlayer()
    public suspend fun getDeviceInfo(): DeviceInfo
    public suspend fun getNetworkInfo(): NetworkInfo
    public suspend fun getPlaybackEvents(filter: EventFilter = EventFilter()): List<DiagnosticEvent>
    public suspend fun getPlaybackSessions(deviceId: String? = null): List<PlaybackSession>
    public suspend fun getPlaybackErrors(sessionId: String? = null): List<DiagnosticEvent>
    public fun observeEvents(): Flow<DiagnosticEvent>
    public fun observeNetworkState(): Flow<NetworkInfo>
}
```

- `initialize` uses `context.applicationContext`, is **idempotent** (double init ignored), and builds the graph via
  `InternalServiceLocator`.
- Calls before `initialize` throw `IllegalStateException` (Week 1); Week 2 may map misuse to typed
  `DiagnosticsResult` per FR-API-06.
- `attachPlayer` / playback queries delegate to **`PlaybackDiagnosticsGateway`**; the Week 1 stub returns empty
  lists and only tracks adapter bind/unbind.

#### Player contract (Week 1)

```kotlin
public interface PlayerDiagnosticsAdapter {
    public fun bind(listener: PlaybackEventListener)
    public fun unbind()
    public fun getCurrentPositionMs(): Long
    public fun getBufferedPositionMs(): Long
}

public interface PlaybackEventListener {
    public fun onPlaybackEvent(
        eventType: PlaybackEventType,
        contentId: String,
        positionMs: Long,
        error: PlaybackErrorInfo? = null,
        metadata: Map<String, String> = emptyMap(),
    )
}
```

`PlaybackEventType` enumerates all **10** mandatory events (`PLAYER_INITIALIZED` … `PLAYBACK_STOPPED`).

#### Target (Week 2+) — full lifecycle facade

```kotlin
// Design sketch — not yet implemented; see specs/requirements.md FR-API-01
public object OttDiagnostics {
    public fun initialize(...): DiagnosticsResult<Unit>
    public fun start(): DiagnosticsResult<Unit>
    public fun stop()
    public fun shutdown()
    public fun flush()
    // ... same query surface, plus syncState, getSdkLogs, etc.
}
```

Week 2 adds an internal `DiagnosticsManager` behind the facade with `AtomicReference` lifecycle
(`UNINITIALIZED → INITIALIZED → STARTED → …`) for thread-safe, idempotent transitions (FR-API-02/03/06).

### 4.2 `core/` — infrastructure (FR-LOG-*)

| Class | Status | Responsibility |
|---|---|---|
| `DispatcherProvider` | Week 1 | `io`, `default`, `main`; `DefaultDispatcherProvider` + `TestDispatcherProvider` (tests) |
| `Clock` | Week 1 | `nowMs()`; `SystemClock` + `FakeClock` (tests) |
| `SdkLogger` | Week 1 | Level-gated logging via `DiagnosticsConfig.enableLogging`; no PII |
| `InternalServiceLocator` | Week 1 | Composition root: wires device/network/playback stub; idempotent `initialize`; `startDiagnostics` / `stopDiagnostics` toggles `NetworkMonitor` |
| `ErrorSanitizer` | Week 2+ | Sanitize error/metadata before persist/log |
| `IdGenerator` | Week 2+ | UUIDv4 for `eventId` / `sessionId` |
| SDK `CoroutineScope` | Week 2+ | `SupervisorJob` + `default` dispatcher; cancelled on `shutdown()`; worker accessors |

### 4.3 `device/` (FR-DEV-*)

| Class | Status | Responsibility |
|---|---|---|
| `SharedPrefsDeviceIdProvider` | Week 1 | Generates and persists anonymous UUID in private `SharedPreferences` (stable across restarts) |
| `AppPackageSource` / `AndroidAppPackageSource` | Week 1 | Package name and `versionName` with safe fallbacks |
| `DeviceInfoCollector` | Week 1 | `Build` + app metadata → immutable `DeviceInfo` |
| `DeviceRepository` | Week 1 | Thread-safe in-memory cache; first load on `dispatchers.io` via `Mutex` |

### 4.4 `network/` (FR-NET-*)

| Class | Status | Responsibility |
|---|---|---|
| `ConnectivityDataSource` | Week 1 | Test seam over `ConnectivityManager` (`activeNetworkCapabilities`, register/unregister default callback) |
| `NetworkCapabilitiesMapper` | Week 1 | Maps capabilities → `NetworkInfo` (`NetworkType`, metered, downstream bandwidth); dedupe-friendly snapshots |
| `NetworkMonitor` | Week 1 | Registers callback on `start()`, unregisters on `stop()` (safe if already unregistered); exposes `StateFlow<NetworkInfo>`; suppresses consecutive identical values |
| `NetworkRepository` | Week 1 | `suspend getNetworkInfo()` + `observeNetworkState(): StateFlow<NetworkInfo>` |

Week 2 may wrap emissions in `callbackFlow` for back-pressure policies; enrichment for events still reads
`NetworkRepository` / current `StateFlow` value.

### 4.5 `playback/` (FR-PL-*, FR-PB-*, FR-SES-*)

#### Week 1 — gateway stub

| Class | Responsibility |
|---|---|
| `PlaybackDiagnosticsGateway` | Internal boundary for attach/detach and playback queries |
| `StubPlaybackDiagnosticsGateway` | No-op persistence: empty lists / empty `observeEvents()`; `attachPlayer` swaps adapters and calls `unbind()` on the previous |

`OttDiagnosticsSdk` depends only on this interface until Week 2 replaces the stub with a gateway backed by
`PlaybackEventManager` + `EventRepository`.

#### Week 2+ — player pipeline

- `PlayerDiagnosticsAdapter` (in `api/`): `bind(PlaybackEventListener)`, `unbind()`, position accessors (Week 1 API).
- `Media3PlayerAdapter`: registers a `Player.Listener`; maps callbacks to `PlayerSignal`
  (`StateChanged`, `IsPlayingChanged`, `PlayWhenReadyChanged`, `MediaItemChanged`, `Error`, `Released`) and calls
  `sink.offer(signal)` (non-suspending `trySend`).
- `PlaybackEventManager`: single consumer coroutine reading the bounded `Channel<PlayerSignal>`; applies the
  state machine below, asks `SessionManager` for session context, builds immutable `PlaybackEvent`s (reads
  `DeviceRepository` cache and `NetworkRepository.current.value`), assigns `sequenceNumber`, de-bounces duplicates,
  and writes through `EventRepository` (coalesced).
- `SessionManager`: owns the active session, derives `PlaybackSession` aggregates, closes sessions on terminal
  events/replacement/timeouts.

Playback state machine inside a session (events in **bold**):

| From | Signal | To | Event |
|---|---|---|---|
| (none) | adapter attached | `INITIALIZED` | **PLAYER_INITIALIZED** |
| `INITIALIZED` | media item set/prepare | `REQUESTED` | **PLAYBACK_REQUESTED** |
| `REQUESTED` | buffering | `BUFFERING(INITIAL)` | **BUFFERING_STARTED** |
| `BUFFERING` | ready | `READY` | **BUFFERING_ENDED** |
| `REQUESTED`/`READY` | first `isPlaying=true` | `PLAYING` | **PLAYBACK_STARTED** |
| `PLAYING` | `playWhenReady=false` | `PAUSED` | **PLAYBACK_PAUSED** |
| `PAUSED` | `isPlaying=true` | `PLAYING` | **PLAYBACK_RESUMED** |
| `PLAYING` | rebuffer/seek buffering | `BUFFERING(REBUFFER/SEEK)` | **BUFFERING_STARTED** |
| any non-terminal | player error | `ERRORED` (fatal) or unchanged (non-fatal) | **PLAYBACK_ERROR** |
| `PLAYING`/`PAUSED`/`BUFFERING` | `STATE_ENDED` | `COMPLETED` | **PLAYBACK_COMPLETED** |
| any non-terminal | stop/release/detach/new content | `STOPPED` | **PLAYBACK_STOPPED** |

### 4.6 `storage/` (FR-PER-*)

| Class | Responsibility |
|---|---|
| `DiagnosticsDatabase` | Room database (`ott_diagnostics.db`, `exportSchema=true`), version 1 |
| `EventEntity`, `SessionEntity`, `DeviceEntity` | Persistence models (internal) |
| `EventDao`, `SessionDao`, `DeviceDao` | SQL access: insert-ignore, claim batch, mark synced/failed, filtered paged queries, retention deletes |
| `EventMapper` | Entity ↔ `api.model` mapping |
| `EventRepository` (interface) + `RoomEventRepository` | Boundary for all event/session reads and writes; `withContext(io)`; observable `Flow`s; dedup result |
| `EventWriter` | Bounded write coalescing (≤ 20 events or 500 ms, one transaction) |
| `RetentionManager` | Age/cap cleanup in bounded batches (FR-PER-07) |

### 4.7 `reporting/` (FR-REP-*)

| Class | Responsibility |
|---|---|
| `RemoteDataSource` (interface) | `upload(batch): UploadResult` — keeps Firebase out of logic (B4) |
| `FirestoreDataSource` | The only Firebase importer: maps batch → `WriteBatch` (`events/{eventId}`, merged `sessions/{id}`, `devices/{id}`), commits, maps `FirebaseFirestoreException.Code` to `UploadResult.Transient/Permanent` |
| `BatchProcessor` | Claims `PENDING` events (due), uploads, applies `SYNCED`/retry/quarantine results, returns `SyncOutcome` |
| `RetryPolicy` | Pure function: `delay = min(base·2^attempt, cap) ± jitter`; classification of errors |
| `EventSyncWorker` | `CoroutineWorker`; constraints, backoff criteria; runs `BatchProcessor` until queue empty/blocked; maps outcome to `Result` |
| `SyncScheduler` | Enqueues periodic and one-time unique work; triggered by thresholds, connectivity regain, `flush()`, app background |

## 5. Diagram 3 — Native SDK module and package dependency

Direction of arrows = "depends on / imports". Dotted = library dependency. `InternalServiceLocator` is the only
class allowed to see every package (composition root). Rules B1…B12 in `AGENTS.md` §3.2.

```mermaid
flowchart TD
    subgraph Module[":diagnostics-sdk (single Gradle module)"]
        api["api (OttDiagnosticsSdk, Config, adapters, public models)"]
        playback["playback (Gateway stub Week 1; Manager, SessionManager, Media3 Week 2+)"]
        device["device (DeviceIdProvider, DeviceInfoCollector, DeviceRepository)"]
        network["network (ConnectivityDataSource, NetworkMonitor, NetworkRepository)"]
        storage["storage (Database, DAOs, Entities, EventRepository, RetentionManager)"]
        reporting["reporting (FirestoreDataSource, BatchProcessor, EventSyncWorker, RetryPolicy)"]
        core["core (DispatcherProvider, Clock, SdkLogger, InternalServiceLocator)"]
    end

    api --> playback
    api --> device
    api --> network
    api --> storage
    api --> reporting
    playback --> api
    playback --> device
    playback --> network
    playback --> storage
    reporting --> storage
    reporting --> network
    reporting --> api
    storage --> api
    device --> api
    network --> api
    api --> core
    playback --> core
    device --> core
    network --> core
    storage --> core
    reporting --> core

    Media3Lib["androidx.media3 (compileOnly)"]
    RoomLib["androidx.room"]
    WorkLib["androidx.work"]
    FirebaseLib["firebase-firestore"]
    CoroutinesLib["kotlinx.coroutines"]

    playback -.->|"only Media3PlayerAdapter"| Media3Lib
    storage -.-> RoomLib
    reporting -.->|"EventSyncWorker, SyncScheduler"| WorkLib
    reporting -.->|"only FirestoreDataSource"| FirebaseLib
    core -.-> CoroutinesLib
```

Clarifications for the arrows into `api`: `playback`, `storage`, `device`, `network`, `reporting` depend on the
**`api.model` types and the `PlayerDiagnosticsAdapter` interface**, not on the entry point. `api → storage` is
limited to the `EventRepository` interface (returning `api.model` types), never entities/DAOs (rule B1). The
`api ↔ playback` cycle at package granularity is intentional and bounded: `api` owns contracts and the facade,
`playback` implements the manager behind it; at class level there is no cycle (entry point → manager → contracts).

## 6. Diagram 4 — Playback event data flow

```mermaid
flowchart LR
    ExoPlayer["ExoPlayer on application looper"]
    Listener["Player.Listener in Media3PlayerAdapter"]
    Channel["Bounded Channel of PlayerSignal, capacity 256, DROP_OLDEST"]
    Manager["PlaybackEventManager: single consumer coroutine"]
    Session["SessionManager: session id, sequence, aggregates"]
    Enrich["Enrich: DeviceRepository cache and NetworkRepository current value"]
    Writer["EventWriter: coalesce 20 events or 500 ms"]
    Repo["EventRepository"]
    RoomDb[("Room events table: PENDING")]
    LiveFlow["eventFlow SharedFlow to host and RN bridge"]
    Sync["BatchProcessor and EventSyncWorker"]
    Fs[("Firestore events collection")]

    ExoPlayer -->|"callbacks"| Listener
    Listener -->|"map and trySend, no I/O"| Channel
    Channel --> Manager
    Manager --> Session
    Manager --> Enrich
    Enrich -->|"immutable PlaybackEvent"| Writer
    Writer -->|"one transaction, insert IGNORE on eventId"| Repo
    Repo --> RoomDb
    Repo -->|"after commit"| LiveFlow
    RoomDb -->|"claim due PENDING batch"| Sync
    Sync -->|"WriteBatch set by eventId"| Fs
    Sync -->|"mark SYNCED, retry or quarantine"| RoomDb
```

Backpressure and loss accounting: the channel drops the **oldest** signal when full (counter exposed through
`SyncState.dropped` and logged); `EventWriter` flushes immediately at 20 events so a burst is persisted as one
transaction; if Room fails the batch is retried once then dropped with a counted `StorageFailure`, never crashing
the host (FR-PER-04, NFR-REL-06).

## 7. Diagram 5 — Native Android to React Native communication flow

```mermaid
sequenceDiagram
    autonumber
    participant UI as RN Screen and hook
    participant Store as Zustand store
    participant Wrap as OttDiagnostics.ts wrapper
    participant Mod as OttDiagnosticsModule
    participant Sdk as OttDiagnostics SDK API
    participant Db as Room via EventRepository
    participant Emit as NativeEventEmitter

    UI->>Wrap: startDiagnostics(config)
    Wrap->>Mod: startDiagnostics(config) returns Promise
    Mod->>Sdk: initialize and start on background executor
    Sdk-->>Mod: DiagnosticsResult Success
    Mod-->>Wrap: resolve(undefined)
    Wrap-->>UI: started

    UI->>Wrap: getPlaybackEvents(query)
    Wrap->>Mod: getPlaybackEvents(query) returns Promise
    Mod->>Sdk: getEvents(query)
    Sdk->>Db: filtered paged read, limit capped at 1000
    Db-->>Sdk: events
    Sdk-->>Mod: Success(list)
    Mod-->>Wrap: resolve(WritableArray)
    Wrap-->>Store: setEvents merged by eventId
    Store-->>UI: re-render

    UI->>Wrap: subscribe(onPlaybackEvent, handler)
    Wrap->>Emit: addListener(onPlaybackEvent)
    Emit->>Mod: addListener(eventName)
    Note over Mod,Sdk: First listener starts the SDK flow collector
    Mod->>Sdk: collect eventFlow
    loop each new persisted event
        Sdk-->>Mod: PlaybackEvent
        Mod-->>Emit: emit onPlaybackEvent(payload)
        Emit-->>Wrap: handler(payload)
        Wrap-->>Store: enqueue event, flush batched every 250 ms
        Store-->>UI: re-render
    end

    UI->>Wrap: unsubscribe on unmount
    Wrap->>Emit: remove listener
    Emit->>Mod: removeListeners(count)
    Note over Mod,Sdk: Last listener removed cancels the collector
    Mod->>Sdk: cancel collection

    alt native failure
        Sdk-->>Mod: Failure(StorageFailure)
        Mod-->>Wrap: reject(E_STORAGE, sanitized message)
        Wrap-->>UI: DiagnosticsError shown in error banner
    end

    UI->>Wrap: stopDiagnostics()
    Wrap->>Mod: stopDiagnostics() returns Promise
    Mod->>Sdk: stop and cancel collectors
    Mod-->>Wrap: resolve(undefined)
```

The same contract table (7 APIs + 4 events) is in `requirements.md` §6. For history and cross-device data the
dashboard additionally queries Firestore directly through `firestoreService` (ADR-001); results are merged with
bridge results by `eventId`.

## 8. Diagram 6 — Data persistence and reporting sequence

```mermaid
sequenceDiagram
    autonumber
    participant Mgr as PlaybackEventManager
    participant Repo as EventRepository
    participant Db as Room DB
    participant Net as NetworkRepository
    participant Sch as SyncScheduler
    participant WM as WorkManager
    participant Wk as EventSyncWorker
    participant Bp as BatchProcessor
    participant Fs as FirestoreDataSource
    participant Cloud as Firestore

    Note over Mgr,Db: Capture is always offline-first
    Mgr->>Repo: insert(event) coalesced
    Repo->>Db: INSERT IGNORE status PENDING
    Db-->>Repo: rowId or -1 for duplicate
    Repo->>Sch: pending count crossed batchSize

    alt device offline
        Sch->>WM: enqueue unique work with CONNECTED constraint
        Note over WM: Work waits, events stay PENDING in Room
        Net-->>Sch: online regained, debounced 5 s
        Sch->>WM: enqueue expedited sync
    else device online
        Sch->>WM: enqueue unique one-time work
    end

    WM->>Wk: doWork
    loop until no due PENDING events or blocked
        Wk->>Bp: syncNextBatch
        Bp->>Repo: claimDueBatch(limit batchSize)
        Repo->>Db: UPDATE status IN_FLIGHT where PENDING and nextAttemptAt due
        Db-->>Bp: batch of events
        Bp->>Fs: upload(batch)
        Fs->>Cloud: WriteBatch.set events, merge sessions and devices, commit

        alt commit acknowledged
            Cloud-->>Fs: success
            Fs-->>Bp: UploadResult Success
            Bp->>Repo: markSynced(ids)
            Repo->>Db: UPDATE status SYNCED
        else transient failure such as UNAVAILABLE or network drop
            Cloud--xFs: error
            Fs-->>Bp: UploadResult Transient
            Bp->>Repo: markRetry(ids, attempt+1, nextAttemptAt from RetryPolicy)
            Repo->>Db: UPDATE status PENDING with attemptCount and nextAttemptAtMs
            Bp-->>Wk: Outcome Retry
            Wk-->>WM: Result.retry with exponential backoff
        else permanent failure or attempts exhausted
            Cloud-->>Fs: PERMISSION_DENIED or INVALID_ARGUMENT
            Fs-->>Bp: UploadResult Permanent
            Bp->>Repo: markQuarantined(ids)
            Repo->>Db: UPDATE status FAILED_PERMANENT
        end
    end
    Wk->>Repo: RetentionManager cleanup after success
    Wk-->>WM: Result.success

    Note over Db,Wk: Process death while IN_FLIGHT
    Mgr->>Repo: SDK initialize after restart
    Repo->>Db: UPDATE IN_FLIGHT to PENDING and close stale sessions
    Repo->>Sch: ensure periodic work scheduled
```

Delivery guarantee: **at-least-once delivery + idempotent write = effectively exactly-once** in Firestore, because
the document id is the `eventId` and `set` replaces with identical content (NFR-REL-03, NFR-DED-03).

## 9. Data model

### 9.1 Room (schema v1)

| Table | Columns (key ones) | Indices |
|---|---|---|
| `events` | `eventId` PK, `sessionId`, `deviceId`, `contentId?`, `eventType`, `timestampMs`, `sequenceNumber`, `playbackPositionMs`, `networkJson`, `errorJson?`, `metadataJson`, `schemaVersion`, `status` (`PENDING/IN_FLIGHT/SYNCED/FAILED_PERMANENT`), `attemptCount`, `nextAttemptAtMs`, `claimedAtMs?`, `createdAtMs` | `(status, nextAttemptAtMs)`, `(sessionId, sequenceNumber)`, `(deviceId, timestampMs)`, `(eventType, timestampMs)` |
| `sessions` | `sessionId` PK, `deviceId`, `contentId?`, `startedAtMs`, `endedAtMs?`, `state`, `eventCount`, `errorCount`, `bufferingCount`, `totalBufferingMs`, `startupTimeMs?`, `watchTimeMs`, `lastEventAtMs`, `syncDirty` | `(deviceId, startedAtMs)`, `(state)` |
| `devices` | `deviceId` PK, `deviceJson`, `deviceHash`, `lastUploadedHash?` | — |

`deviceInfo` is stored once per device (not per event) and expanded when reading/uploading; `networkInfo`,
`errorDetails` and `metadata` are small JSON columns serialized with `org.json` (no reflection, no extra
dependency).

### 9.2 Firestore (flat collections; see FR-CLD-*)

| Document | Key | Fields |
|---|---|---|
| `devices/{deviceId}` | `deviceId` | All `DeviceInfo`, `firstSeenAtMs`, `lastSeenAtMs`, `sdkVersion`, `ownerUid` |
| `sessions/{sessionId}` | `sessionId` | `PlaybackSession` fields, `deviceId`, `updatedAtMs` |
| `events/{eventId}` | `eventId` | `DiagnosticEvent` / playback fields (+ nested `deviceInfo`, `networkInfo`, `errorDetails`, `metadata`), top-level `deviceId`, `uploadedAtMs`, `serverReceivedAt`, optional `expireAt` (TTL) |

Write cost: one batch of N events costs N writes + 1 session merge + (rarely) 1 device write.

## 10. Threading model

| Work | Thread / dispatcher |
|---|---|
| Player callbacks | Player application looper (usually Main): map + `trySend` only |
| `PlaybackEventManager` consumer | SDK scope on `dispatchers.default`; single coroutine (ordering) |
| Room reads/writes | `dispatchers.io` via repository `withContext` (Room executors) |
| Network callbacks | ConnectivityManager callback thread → `NetworkMonitor` → `StateFlow` (Week 1); optional `callbackFlow` wrapper in Week 2 |
| Firestore commit | Firebase SDK threads; awaited with `Task.await()` on `dispatchers.io` |
| `EventSyncWorker` | WorkManager background executor (`CoroutineWorker` default dispatcher; switches to io) |
| Public `suspend` queries | Caller's context; internally main-safe |
| RN bridge | Module executor; never Main/JS thread |

## 11. Error handling and recovery

| Failure | Detection | Handling | Result |
|---|---|---|---|
| Player callback burst | Channel full | Drop oldest + counter + log | No ANR; counted loss |
| Room write fails (disk full, locked) | Exception in `EventWriter` | Retry once with backoff in-memory; else drop batch, `StorageFailure` to `SdkLogger`/`onSdkError` | Host unaffected |
| Process killed | Rows `IN_FLIGHT` at next init | Reset to `PENDING`; close stale sessions; re-schedule work | At most one coalescing window lost (≤ 20 events) |
| Network drops mid-upload | `UNAVAILABLE`/I/O | Transient: `markRetry`, `Result.retry` | No loss/duplicate (idempotent set) |
| Permission/validation error | `PERMISSION_DENIED`/`INVALID_ARGUMENT` | Quarantine; surface `onSdkError` | Healthy events continue |
| Firebase not initialized | `IllegalStateException` on getInstance | `Result.failure` for worker, `RemoteFailure` in state; capture continues locally | Data waits locally |
| Auth token expired | `UNAUTHENTICATED` | Re-auth once, retry; else quarantine batch with backoff | Eventual recovery |
| DB corruption | `SQLiteException` on open | Rename corrupt file, create fresh DB, log; (data loss counted) | SDK continues |
| Misuse of public API | State check | Week 1: `IllegalStateException` if not initialized; Week 2+: typed `DiagnosticsResult.Failure` | Documented behaviour |
| Unexpected exception in coroutine | `CoroutineExceptionHandler` | Log, keep scope alive (`SupervisorJob`) | No host crash |

## 12. Security architecture (summary; NFR-SEC-*)

Anonymous Firebase Auth + App Check + Firestore rules (type/size validation, create-only events, no deletes,
owner-bound writes, operator-only reads); no PII collected; sanitized logs; TLS only; no secrets in repo. Limits
and residual risks (token abuse, client-trusted data) are documented in ADR-001 §Limitations.

## 13. Extension points

| Extension | How |
|---|---|
| Another player | Implement `PlayerDiagnosticsAdapter` and emit `PlayerSignal`s (FR-PL-05) |
| Another backend (Supabase/REST) | Implement `RemoteDataSource`; no changes elsewhere |
| New event type | Add enum entry + mapping in manager + spec row + Firestore index review; bump `schemaVersion` if breaking |
| Custom log sink | `SdkLogSink` in `DiagnosticsConfig` |

## 14. Build and distribution

Single Gradle module `:diagnostics-sdk` (Kotlin DSL, version catalog, KSP for Room, `explicitApi()`), published as
`com.ott.diagnostics:diagnostics-sdk:0.1.0` to `mavenLocal()`; Media3 is `compileOnly`, Firebase versions come from
the BoM, and the host (or RN app) applies the `google-services` plugin. See `../README.md`.
