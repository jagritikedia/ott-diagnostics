# Requirements Specification — OTT Diagnostics SDK (Native Android) & RN Dashboard

| | |
|---|---|
| Version | 1.0 (Phase 1–2 baseline) |
| Source of truth | `AI_Driven_OTT_Diagnostics_SDK_Assignment.docx` |
| Related | `non-functional-requirements.md`, `acceptance-criteria.md`, `../architecture/*`, `../tasks/task-breakdown.md` |
| Priority legend | **M** = Must (mandatory by assignment), **S** = Should, **C** = Could |

Requirement IDs are stable and referenced from tasks, tests and commits. Normative words: *shall* = mandatory.

---

## 1. Purpose and scope

Deliver a reusable **Native Android Diagnostics SDK** (`:diagnostics-sdk`) that plugs into an existing
company OTT app using **AndroidX Media3 (ExoPlayer)**, captures playback, device and network diagnostics,
persists them offline-first (Room), reports them in batches (WorkManager → Firebase Firestore), and exposes
them to a separate **React Native (TypeScript) dashboard** (`ott-diagnostics-rn`) through a Native Module
and Firestore.

In scope: SDK, storage/reporting, Media3 reference adapter, bridge contract, dashboard requirements.
Out of scope: iOS; other player implementations (only the adapter seam is delivered); server-side
analytics/alerting; video quality (QoE scoring) beyond the 10 mandatory events; user-facing authentication UI;
Firestore security-rules deployment pipeline (rules are specified, not automated).

## 2. Actors and glossary

| Term | Meaning |
|---|---|
| Host app | The company Native Android OTT app embedding the SDK |
| Integrator | Android engineer wiring the SDK into the host app |
| Support engineer | Uses the RN dashboard to inspect diagnostics |
| Session | One playback lifecycle of one content item (see FR-SES) |
| Event | Immutable record of one playback state transition (see §3.4) |
| Pending / In-flight / Synced / Quarantined | Event delivery states in the local queue (see FR-PER) |
| Adapter | Implementation of `PlayerDiagnosticsAdapter` for a specific player |

## 3. Native Android SDK — functional requirements

### 3.1 Public API and lifecycle (`api/`)

| ID | P | Requirement |
|---|---|---|
| FR-API-01 | M | The SDK shall expose a single entry point `OttDiagnostics` with `initialize(context, config)`, `start()`, `stop()`, `shutdown()`, `attachPlayer(adapter)`, `detachPlayer()`, `flush()`, and query functions (FR-API-05). |
| FR-API-02 | M | `initialize` shall use the application context only, be idempotent (second call with an equal config is a no-op; with a different config returns `Failure(AlreadyInitialized)`), and perform no disk/network I/O on the calling thread. |
| FR-API-03 | M | All public functions shall be thread-safe and callable from any thread; calls before `initialize` shall return a typed failure (`NotInitialized`), never throw. |
| FR-API-04 | M | `DiagnosticsConfig` shall provide: `enabled`, `batchSize` (default 50, 1–500), `periodicSyncIntervalMinutes` (default 15, min 15), `syncedRetentionDays` (7), `maxRetentionDays` (30), `maxStoredEvents` (50 000), `maxMetadataEntries` (20), `logLevel` (default WARN), `syncOnUnmeteredOnly` (false), `collectNetworkInfo` (true), `samplingRate` (1.0, 0.0–1.0 per session). Invalid values shall be rejected with `InvalidConfig` listing the field. |
| FR-API-05 | M | The API shall expose: `suspend getDeviceInfo()`, `suspend getNetworkInfo()`, `networkInfoFlow: Flow<NetworkInfo>`, `suspend getEvents(query)`, `suspend getSessions(query)`, `suspend getErrors(query)`, `eventFlow: Flow<PlaybackEvent>` (hot, live), `syncState: StateFlow<SyncState>`. |
| FR-API-06 | M | `stop()` shall detach the player adapter, unregister all callbacks, cancel collectors, flush pending in-memory events to Room, and keep persisted data; `start()` after `stop()` shall resume cleanly. `shutdown()` additionally cancels the SDK scope and closes the DB. |
| FR-API-07 | S | The SDK shall allow the host to set an app-supplied `contentId`/`metadata` per playback via `PlaybackContext` passed to `attachPlayer` or `beginPlayback(context)`. |
| FR-API-08 | M | The SDK shall never initialize itself automatically (no `ContentProvider`, no `androidx.startup` initializer) so app start-up cost is zero until the host calls `initialize`. |
| FR-API-09 | M | The SDK shall never crash the host: any internal failure is logged through `SdkLogger` and diagnostics degrade (see FR-LOG). |

### 3.2 Player integration (`playback/`)

| ID | P | Requirement |
|---|---|---|
| FR-PL-01 | M | The SDK shall define `PlayerDiagnosticsAdapter` (in `api/`): `attach(sink: PlayerSignalSink, context: PlaybackContext)`, `detach()`, `currentPositionMs(): Long`; the adapter pushes neutral `PlayerSignal`s (state change, error, media item change, play/pause) to the sink. `PlaybackEventManager` shall depend only on this interface. |
| FR-PL-02 | M | `Media3PlayerAdapter` shall be the reference implementation for `androidx.media3.common.Player` (ExoPlayer). It is the only class that imports `androidx.media3.*`. |
| FR-PL-03 | M | The adapter shall register one `Player.Listener`, store the player via `WeakReference`, access the player only on its application looper, and be fully removed by `detach()` (idempotent). |
| FR-PL-04 | M | Player callbacks shall perform only mapping + non-blocking hand-off (`trySend`); no I/O, no locking on the callback thread. |
| FR-PL-05 | S | The design shall allow a second adapter (e.g. a legacy ExoPlayer v2 or other SDK) without modifying `PlaybackEventManager`, `storage/` or `reporting/`. |

### 3.3 Playback events (mandatory 10)

Each event is generated by `PlaybackEventManager` from `PlayerSignal`s. `timestampMs` is wall-clock epoch
ms from `Clock`; `playbackPositionMs` is the player position at the moment of the transition.

| ID | `eventType` | Trigger (Media3 reference mapping) | Event-specific `metadata` / `errorDetails` |
|---|---|---|---|
| FR-PB-01 | `PLAYER_INITIALIZED` | Adapter attached to a player (SDK `attachPlayer`) | `playerName`, `playerVersion` (e.g. `media3-1.5.1`) |
| FR-PB-02 | `PLAYBACK_REQUESTED` | Media item set/prepare requested (`onMediaItemTransition`, or `prepare()` observed via first `STATE_BUFFERING` after a new item) | `contentType` (`VOD`/`LIVE`/`UNKNOWN`), `autoplay` (`true`/`false`) |
| FR-PB-03 | `PLAYBACK_STARTED` | First transition to `isPlaying == true` for the session | `startupTimeMs` (STARTED − REQUESTED) |
| FR-PB-04 | `BUFFERING_STARTED` | `STATE_BUFFERING` entered | `reason` (`INITIAL` \| `REBUFFER` \| `SEEK`) |
| FR-PB-05 | `BUFFERING_ENDED` | Leaving `STATE_BUFFERING` to `READY` | `bufferingDurationMs`, `reason` |
| FR-PB-06 | `PLAYBACK_PAUSED` | `isPlaying` true→false because `playWhenReady == false` | `trigger` (`USER` \| `AUDIO_FOCUS` \| `OTHER`) |
| FR-PB-07 | `PLAYBACK_RESUMED` | `isPlaying` false→true after a pause (not the first start) | `pauseDurationMs` |
| FR-PB-08 | `PLAYBACK_ERROR` | `onPlayerError` | `errorDetails` (see §3.4.3) |
| FR-PB-09 | `PLAYBACK_COMPLETED` | `STATE_ENDED` | `watchTimeMs` |
| FR-PB-10 | `PLAYBACK_STOPPED` | `stop()`/release/detach/media replaced while a session is active and not already completed/errored-terminal | `watchTimeMs`, `reason` (`USER` \| `RELEASED` \| `REPLACED` \| `SDK_STOPPED`) |

Rules:

| ID | P | Requirement |
|---|---|---|
| FR-PB-11 | M | Events shall be emitted exactly once per real transition; callbacks that do not change state (duplicate `onIsPlayingChanged`, repeated `STATE_READY`) shall not emit events (de-bounce within 50 ms of an identical type in the same session). |
| FR-PB-12 | M | Within a session, events shall have a strictly increasing `sequenceNumber` starting at 1, assigned by the single consumer coroutine so ordering is deterministic even if two events share `timestampMs`. |
| FR-PB-13 | M | A terminal event (`PLAYBACK_COMPLETED`, `PLAYBACK_STOPPED`, or a fatal `PLAYBACK_ERROR`) shall close the session; no further events for that `sessionId` are accepted except a late `PLAYBACK_STOPPED` is suppressed after `COMPLETED`/fatal `ERROR`. |
| FR-PB-14 | M | A non-fatal player error shall emit `PLAYBACK_ERROR` with `isFatal=false` and keep the session open. |
| FR-PB-15 | M | Playback-affecting host-driven changes (seek during playback) shall not produce `PAUSED/RESUMED` events; seek-induced buffering is `BUFFERING_*` with `reason=SEEK`. |

### 3.3.1 Session management (`playback/SessionManager`)

| ID | P | Requirement |
|---|---|---|
| FR-SES-01 | M | A session shall be created (UUIDv4 `sessionId`) on `PLAYER_INITIALIZED`; its `contentId` is bound at the first `PLAYBACK_REQUESTED`. |
| FR-SES-02 | M | A new `PLAYBACK_REQUESTED` for different content while the session already has a bound `contentId` shall close the previous session (`PLAYBACK_STOPPED`, `reason=REPLACED`) and open a new session (no second `PLAYER_INITIALIZED`; the new session's `PLAYBACK_REQUESTED` carries `metadata.previousSessionId`). |
| FR-SES-03 | M | Session summary (`PlaybackSession`): `sessionId`, `deviceId`, `contentId`, `startedAtMs`, `endedAtMs?`, `state` (`ACTIVE`/`COMPLETED`/`STOPPED`/`ERRORED`), `eventCount`, `errorCount`, `bufferingCount`, `totalBufferingMs`, `startupTimeMs?`, `watchTimeMs`. Derived and persisted by `SessionManager`/`storage` (not recomputed on read for lists). |
| FR-SES-04 | S | A session with no event for 30 min and no terminal event shall be marked `STOPPED` (`reason=TIMEOUT`) at the next SDK start (process-death recovery). |

### 3.4 Event payload schema

#### 3.4.1 `PlaybackEvent` (public model, `api/model`)

| Field | Type | Req. | Description |
|---|---|---|---|
| `eventId` | String (UUIDv4) | M | Globally unique; Room primary key; Firestore document id (idempotency/dedup key) |
| `sessionId` | String (UUIDv4) | M | Owning session |
| `contentId` | String? | M | Host-supplied opaque content/channel id; `null` only for `PLAYER_INITIALIZED` before binding |
| `eventType` | `EventType` enum | M | One of the 10 types in §3.3 |
| `timestampMs` | Long | M | Epoch UTC milliseconds from `Clock` |
| `playbackPositionMs` | Long | M | Player position, ≥ 0 (0 if unknown) |
| `deviceInfo` | `DeviceInfo` | M | Snapshot (§3.5) — stored once per event as `deviceId` + hash in Room, expanded in API/Firestore |
| `networkInfo` | `NetworkInfo` | M | Snapshot at event time (§3.6) |
| `errorDetails` | `ErrorDetails?` | M* | Present iff `eventType == PLAYBACK_ERROR` |
| `metadata` | `Map<String,String>` | M | Event-specific key/values (§3.3), limits per FR-API-04 |
| `sequenceNumber` | Long | S | Per-session order (FR-PB-12). *Additive field beyond the assignment's minimum.* |
| `schemaVersion` | Int | S | Starts at `1`; bumped on breaking payload change. *Additive.* |

#### 3.4.2 Supporting models

`EventType` = `PLAYER_INITIALIZED | PLAYBACK_REQUESTED | PLAYBACK_STARTED | BUFFERING_STARTED |
BUFFERING_ENDED | PLAYBACK_PAUSED | PLAYBACK_RESUMED | PLAYBACK_ERROR | PLAYBACK_COMPLETED |
PLAYBACK_STOPPED`.

`ErrorDetails` — `errorCode: Int?`, `errorCodeName: String` (e.g. `ERROR_CODE_IO_NETWORK_CONNECTION_FAILED`),
`category: ErrorCategory` (`NETWORK | SOURCE | DECODER | RENDERER | DRM | BEHIND_LIVE_WINDOW | TIMEOUT |
UNKNOWN`), `message: String` (sanitized, ≤ 256 chars), `isFatal: Boolean`, `causeType: String?` (simple class
name only, no stack trace, no URL).

#### 3.4.3 Example (JSON as delivered by bridge / written to Firestore)

```json
{
  "eventId": "6f1c3a52-9c4e-4a0b-8f5a-1d2b7c3e9a10",
  "sessionId": "b2a8d9e0-3f6b-4c1d-9a7e-5e4f2c1b0a98",
  "contentId": "channel-1042",
  "eventType": "PLAYBACK_ERROR",
  "timestampMs": 1765377000123,
  "playbackPositionMs": 84210,
  "deviceInfo": { "deviceId": "0d9e...-uuid", "manufacturer": "Google", "model": "Pixel 7", "apiLevel": 34 },
  "networkInfo": { "isConnected": true, "connectionType": "WIFI", "isMetered": false },
  "errorDetails": {
    "errorCode": 2001, "errorCodeName": "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED",
    "category": "NETWORK", "message": "Network connection failed", "isFatal": true, "causeType": "UnknownHostException"
  },
  "metadata": { "contentType": "LIVE" },
  "sequenceNumber": 14,
  "schemaVersion": 1
}
```

### 3.5 Device information (`device/`)

| ID | P | Requirement |
|---|---|---|
| FR-DEV-01 | M | `DeviceInfoCollector` shall collect: `deviceId` (random UUIDv4, persisted, app-scoped), `manufacturer`, `model`, `brand`, `androidVersion`, `apiLevel`, `appPackage`, `appVersionName`, `appVersionCode`, `sdkVersion`, `screenWidthPx`, `screenHeightPx`, `densityDpi`, `totalMemoryMb`, `cpuAbis`, `locale`, `isEmulator`. |
| FR-DEV-02 | M | Static fields shall be collected once and cached (immutable snapshot); `DeviceRepository` exposes the snapshot via `suspend getDeviceInfo()`; creation happens off the Main thread. |
| FR-DEV-03 | M | The SDK shall not collect IMEI, serial, `ANDROID_ID`, MAC/Bluetooth addresses, advertising ID, phone number, account names, or location, and shall request no runtime permission. |
| FR-DEV-04 | M | `deviceId` shall be generated on first `initialize` and survive process death; it resets only when app data is cleared. |

### 3.6 Network monitoring (`network/`)

| ID | P | Requirement |
|---|---|---|
| FR-NET-01 | M | `NetworkMonitor` shall register a `ConnectivityManager.NetworkCallback` (default network) on `start()` and unregister it on `stop()`; it shall be backed by `callbackFlow` with `awaitClose`. |
| FR-NET-02 | M | `NetworkInfo` fields: `isConnected`, `connectionType` (`WIFI \| CELLULAR \| ETHERNET \| BLUETOOTH \| VPN \| OTHER \| NONE`), `isMetered`, `isValidated` (internet reachable per OS), `downstreamKbps?`, `upstreamKbps?`. No SSID/BSSID/carrier/IP. |
| FR-NET-03 | M | `NetworkRepository` shall expose `current: StateFlow<NetworkInfo>` and `changes: Flow<NetworkInfo>` (distinct values) and `suspend snapshot()`. |
| FR-NET-04 | M | A transition offline→online shall trigger a debounced (≥ 5 s) expedited sync when un-synced events exist (FR-REP-06). |
| FR-NET-05 | M | Each persisted event shall carry the `NetworkInfo` valid at event time, read from the in-memory `StateFlow` value (no I/O on the event path). |

### 3.7 Local persistence (`storage/`)

| ID | P | Requirement |
|---|---|---|
| FR-PER-01 | M | Events shall be persisted in Room (`ott_diagnostics.db`) tables `events`, `sessions`, `devices`, with indices on `status`, `nextAttemptAtMs`, `sessionId`, `timestampMs`, `eventType`, `deviceId`. |
| FR-PER-02 | M | `eventId` is the primary key; inserting an existing `eventId` shall be ignored and reported (duplicate prevention). |
| FR-PER-03 | M | Event delivery states: `PENDING` → `IN_FLIGHT` → `SYNCED`; `IN_FLIGHT` → `PENDING` (on failure or recovery); `PENDING` → `FAILED_PERMANENT` (quarantine after `maxAttempts` = 10 or a permanent error). Transitions are atomic. |
| FR-PER-04 | M | In-memory buffering before Room shall be bounded (256) with `DROP_OLDEST`; a persisted write is attempted within 500 ms or when 20 events are buffered (write coalescing, single transaction); dropped counts are exposed in `SyncState`/logs. |
| FR-PER-05 | M | Process death recovery: at SDK initialization all `IN_FLIGHT` rows shall return to `PENDING`; sessions without terminal events older than 30 min are closed (FR-SES-04); the periodic worker shall be (re)scheduled. |
| FR-PER-06 | M | Schema evolution shall use explicit migrations with exported schemas; destructive migration is forbidden. |
| FR-PER-07 | M | Retention (`RetentionManager`) shall run at `initialize`, after each successful sync, and daily: delete `SYNCED` > `syncedRetentionDays`; delete any > `maxRetentionDays`; if rows > `maxStoredEvents` delete oldest `SYNCED` first, then oldest un-synced (counted and logged). Deletions run in bounded batches (≤ 500 rows/transaction). |
| FR-PER-08 | M | The repository shall support filtered, paged reads (`deviceId`, `sessionId`, `eventTypes`, `fromMs`, `toMs`, `limit`, `offset`) and observable `Flow` reads. |

### 3.8 Batching, reporting and retry (`reporting/`)

| ID | P | Requirement |
|---|---|---|
| FR-REP-01 | M | `EventSyncWorker` (WorkManager `CoroutineWorker`) shall read `PENDING` events with `nextAttemptAtMs <= now` in batches of `batchSize` ordered by `timestampMs`, mark them `IN_FLIGHT`, upload via `RemoteDataSource`, and mark `SYNCED` on server acknowledgement. |
| FR-REP-02 | M | `FirestoreDataSource` shall write each batch using a Firestore `WriteBatch` (≤ 500 operations; includes `events/{eventId}`, merged `sessions/{sessionId}` and `devices/{deviceId}` upserts) using `set` with the `eventId` as document id so retries are idempotent. |
| FR-REP-03 | M | Acknowledgement validation: a batch is `SYNCED` only after the commit `Task` completes successfully; on failure no event in that batch is marked `SYNCED`. |
| FR-REP-04 | M | Constraints: `NetworkType.CONNECTED`; periodic work every 15 min (`KEEP`); one-time expedited-style work when `pending ≥ batchSize`, on connectivity recovery, on app background (`flush()`), and on `flush()`. |
| FR-REP-05 | M | Retry: WorkManager `BackoffPolicy.EXPONENTIAL` (30 s initial) for worker-level retry, plus per-event `RetryPolicy` — `delay = min(30s · 2^attempt, 1h)` with ±20 % jitter — persisted in `attemptCount`/`nextAttemptAtMs`. Transient errors (`UNAVAILABLE`, `DEADLINE_EXCEEDED`, `ABORTED`, `RESOURCE_EXHAUSTED`, I/O) retry; permanent errors (`PERMISSION_DENIED`, `INVALID_ARGUMENT`, `UNAUTHENTICATED` after one re-auth attempt, `NOT_FOUND`) quarantine. |
| FR-REP-06 | M | Network-aware processing: no upload attempt while offline; connectivity regain triggers debounced sync (FR-NET-04). |
| FR-REP-07 | M | Quarantined events are retained for diagnostics (`FAILED_PERMANENT`) until retention deletes them and are visible in `SyncState.failed`. |
| FR-REP-08 | M | `SyncState` (`pending`, `inFlight`, `synced`, `failed`, `lastSyncAtMs`, `lastError`) shall be observable as `StateFlow`. |
| FR-REP-09 | S | Optional sampling (`samplingRate`) and a remote kill-switch (`enabled=false`) shall stop capture/reporting without removing persisted data. |

### 3.9 Logging and error management (`core/`)

| ID | P | Requirement |
|---|---|---|
| FR-LOG-01 | M | `SdkLogger` shall support levels `VERBOSE…ERROR/NONE`, default `WARN`; host may inject a `SdkLogSink` to forward logs; output is redacted (`ErrorSanitizer`). |
| FR-LOG-02 | M | Errors shall be typed (`SdkError` sealed hierarchy: `NotInitialized`, `AlreadyInitialized`, `InvalidConfig`, `StorageFailure`, `RemoteFailure(transient)`, `PlayerFailure`, `Internal`). Public APIs return `DiagnosticsResult<T>`. |
| FR-LOG-03 | M | SDK-internal diagnostic logs (`SdkLogEntry`) of level WARN+ shall be retained in a bounded ring (last 200) and exposed for the dashboard "Logs" view (FR-RN-04) as `getSdkLogs()`. |
| FR-LOG-04 | M | No unhandled exception from SDK-owned threads/coroutines shall reach the host: coroutine roots install a `CoroutineExceptionHandler`. |

### 3.10 Cloud data model (Firestore, flat collections)

| ID | P | Requirement |
|---|---|---|
| FR-CLD-01 | M | `devices/{deviceId}`: all `DeviceInfo` fields + `firstSeenAtMs`, `lastSeenAtMs`, `sdkVersion`. |
| FR-CLD-02 | M | `sessions/{sessionId}`: `PlaybackSession` fields + `deviceId`, `updatedAtMs`; merged on each batch. |
| FR-CLD-03 | M | `events/{eventId}`: all `PlaybackEvent` fields with `deviceInfo`/`networkInfo`/`errorDetails` as nested maps, **plus denormalized top-level `deviceId`** and `uploadedAtMs` (client time; server time via `FieldValue.serverTimestamp()` in `serverReceivedAt`) to support flat-collection queries. |
| FR-CLD-04 | M | Access is authenticated (Firebase Anonymous Auth) and verified (App Check); Firestore rules shall (a) allow `create`/`update` of a document only if `request.auth != null` and `deviceId` matches an owner claim recorded in `devices/{deviceId}.ownerUid`, (b) forbid deletes, (c) validate field presence/types/size, (d) allow dashboard read access only to authenticated operator accounts (`request.auth.token.role == 'support'`). Details/limitations: ADR-001. |

## 4. User stories

| ID | Story | Acceptance (summary) | Reqs |
|---|---|---|---|
| US-01 | As an **integrator**, I want to add the SDK with one `initialize` call and one `attachPlayer` call, so that diagnostics start without refactoring my player code. | Works with an existing `ExoPlayer`; no auto-init; < 10 lines of integration code | FR-API-01..08, FR-PL-01..04 |
| US-02 | As an **integrator**, I want the SDK never to block the UI or crash the app, so that playback quality is unaffected. | Zero Main-thread I/O; fault injection test shows no host crash | FR-API-09, FR-PL-04, NFR-PERF-*, NFR-REL-* |
| US-03 | As a **support engineer**, I want each playback session captured with all 10 transition events, so that I can reconstruct what a user experienced. | 10 event types emitted with correct order and metadata | FR-PB-01..15, FR-SES-* |
| US-04 | As a **support engineer**, I want device and network details attached to every event, so that I can correlate issues to hardware/connectivity. | `deviceInfo`, `networkInfo` present on all events | FR-DEV-*, FR-NET-* |
| US-05 | As a **support engineer**, I want diagnostics captured while the device is offline and delivered later, so that outages don't create blind spots. | Events survive offline, process death; delivered after reconnect, exactly once | FR-PER-*, FR-REP-* |
| US-06 | As a **platform owner**, I want duplicate-free, ordered data in the cloud, so that analytics are trustworthy. | Retries never create duplicate docs; `sequenceNumber` ordering | FR-PER-02, FR-REP-02, FR-PB-12 |
| US-07 | As a **platform owner**, I want bounded storage and background work, so that diagnostics don't harm the device. | Retention caps; batch/backoff; battery-friendly constraints | FR-PER-07, FR-REP-04/05, NFR-PERF-*, NFR-REL-* |
| US-08 | As a **privacy officer**, I want no PII collected or logged, so that we comply with policy. | No forbidden fields; sanitized errors/logs | FR-DEV-03, FR-LOG-01, NFR-SEC-* |
| US-09 | As a **support engineer**, I want a dashboard with Overview, Sessions, Events Timeline and Errors & Logs, so that I can investigate quickly. | Four screens with real data | FR-RN-01..10 |
| US-10 | As a **support engineer**, I want to filter by device, session and event type, so that I can isolate an incident. | Filters combine (AND); server-side where possible | FR-RN-06 |
| US-11 | As a **dashboard developer**, I want a typed, promise-based bridge and live events, so that I can build the UI without Android knowledge. | 7 APIs + 4 event types, typed errors | FR-BR-* |
| US-12 | As an **integrator of another player**, I want to implement a small adapter interface, so that I can reuse the SDK. | Adapter contract documented; no change to core | FR-PL-01, FR-PL-05 |
| US-13 | As an **integrator**, I want to publish/consume the SDK from `mavenLocal()`, so that the RN repo can use it before any remote registry exists. | `publishReleasePublicationToMavenLocal` yields `com.ott.diagnostics:diagnostics-sdk:0.1.0` | FR-PUB-01 |

| ID | P | Requirement |
|---|---|---|
| FR-PUB-01 | M | The SDK shall be publishable as an AAR (+ sources jar + POM) with coordinates `com.ott.diagnostics:diagnostics-sdk:0.1.0` to `mavenLocal()`; Media3 is `compileOnly` and therefore not in the POM. |

## 5. Identified gaps and decisions (requirement analysis output)

The assignment leaves some points open. These are the decisions taken so the specs are testable:

| # | Gap | Decision |
|---|---|---|
| G-01 | Where the RN dashboard reads from | Hybrid: Firestore for history/cross-device; Native Module for live/local/unsynced and controls (ADR-001, FR-RN-11) |
| G-02 | Session boundaries | FR-SES-01..04 |
| G-03 | Device identity without PII | Random persisted UUID (FR-DEV-04) |
| G-04 | Firestore auth for a client SDK | Anonymous Auth + App Check + rules; documented limitation that a determined attacker with a valid token can spam writes (mitigated by rules, quotas, App Check) |
| G-05 | Ordering with equal timestamps | `sequenceNumber` (FR-PB-12) |
| G-06 | Behaviour on partial batch failure | Atomic `WriteBatch` per batch; all-or-nothing, then per-event retry state (FR-REP-02/03) |
| G-07 | RN and SDK in the same process? | The RN demo app embeds the SDK and simulates/drives playback via a Media3 player in a native screen; the company OTT app writes to the same Firestore project, so the dashboard also sees its data |
| G-08 | Firebase init ownership | Host app (or RN app) owns `FirebaseApp` via `google-services.json`; SDK uses `FirebaseFirestore.getInstance()` and reports `RemoteFailure` if not initialized |
| G-09 | JUnit 4 vs 5 | JUnit 4 for JVM Android unit tests (ecosystem default; Room testing and MockK fully supported) |

## 6. React Native bridge contract (`OttDiagnosticsModule`)

Module name: `OttDiagnostics` (`NativeModules.OttDiagnostics`). Implemented in `ott-diagnostics-rn/android`
over the SDK public API (the module contains no business logic).

### 6.1 Mandatory APIs (7) — all return Promises

| ID | JS signature | Result | Errors |
|---|---|---|---|
| FR-BR-01 | `getDeviceInfo(): Promise<DeviceInfo>` | §3.5 fields | `E_NOT_INITIALIZED`, `E_INTERNAL` |
| FR-BR-02 | `getNetworkInfo(): Promise<NetworkInfo>` | §3.6 fields | `E_NOT_INITIALIZED`, `E_INTERNAL` |
| FR-BR-03 | `startDiagnostics(config?: Partial<DiagnosticsConfig>): Promise<void>` | idempotent; initializes + starts | `E_INVALID_CONFIG`, `E_INTERNAL` |
| FR-BR-04 | `stopDiagnostics(): Promise<void>` | idempotent | `E_INTERNAL` |
| FR-BR-05 | `getPlaybackEvents(query?: EventQuery): Promise<PlaybackEvent[]>` | local Room events, `timestampMs` asc, default `limit` 200, max 1000 | `E_NOT_INITIALIZED`, `E_INVALID_QUERY`, `E_STORAGE` |
| FR-BR-06 | `getPlaybackSessions(query?: SessionQuery): Promise<PlaybackSession[]>` | sessions, `startedAtMs` desc | same |
| FR-BR-07 | `getPlaybackErrors(query?: EventQuery): Promise<PlaybackError[]>` | `PLAYBACK_ERROR` events (`errorDetails` non-null) | same |

### 6.2 Real-time events (`NativeEventEmitter`)

| ID | Event | Payload | Notes |
|---|---|---|---|
| FR-BR-08 | `OttDiagnostics.onPlaybackEvent` | `PlaybackEvent` | emitted after the event is persisted |
| FR-BR-09 | `OttDiagnostics.onNetworkChanged` | `NetworkInfo` | distinct changes only |
| FR-BR-10 | `OttDiagnostics.onSyncStateChanged` | `{pending, inFlight, synced, failed, lastSyncAtMs}` | throttled to ≤ 1/s |
| FR-BR-11 | `OttDiagnostics.onSdkError` | `{code, message}` | sanitized |

| ID | P | Requirement |
|---|---|---|
| FR-BR-12 | M | The module shall implement `addListener`/`removeListeners`; native collectors start with the first JS listener and stop with the last. |
| FR-BR-13 | M | Native exceptions shall map to rejected promises with the codes above (`code`, `message`; no stack trace, no URL). |
| FR-BR-14 | M | All bridge calls shall execute off the JS and Main threads; payloads ≤ 1000 events per call. |
| FR-BR-15 | M | On React context destroy the module shall cancel collectors and release references (no leaks). |

## 7. React Native dashboard (`ott-diagnostics-rn`, TypeScript)

### 7.1 Screens

| ID | P | Screen | Content |
|---|---|---|---|
| FR-RN-01 | M | **Overview** | Device info card; network info card (live); diagnostics state (running/stopped); sync state (pending/synced/failed, last sync); counts (sessions, events, errors) for current filter |
| FR-RN-02 | M | **Sessions** | Paged list: content, start time, duration, state, buffering count, error count; tap → Events Timeline filtered by session |
| FR-RN-03 | M | **Events Timeline** | Chronological (asc/desc toggle) event list with type badge, relative + absolute time, position, buffering/error highlight, expandable payload, live append of incoming events |
| FR-RN-04 | M | **Errors & Logs** | Playback errors (code, category, fatal, message, session link) and SDK diagnostic logs (`getSdkLogs`), filter by level |
| FR-RN-05 | M | Navigation | Bottom tabs for the four screens; stack for session details |

### 7.2 Behaviour

| ID | P | Requirement |
|---|---|---|
| FR-RN-06 | M | Filtering by **device** (picker populated from Firestore `devices` + local device), **session** (picker/ deep link) and **event type** (multi-select of the 10 types); filters combine with AND and persist across tabs (Zustand `filtersStore`). |
| FR-RN-07 | M | Pull-to-refresh and an explicit refresh action re-fetch from the active source(s). |
| FR-RN-08 | M | Real data only: no hard-coded sample data in the final demo build; empty/loading/error/offline states for every screen. |
| FR-RN-09 | M | Live updates via `NativeEventEmitter` (and `onSnapshot` on the visible screen), batched ≤ 4 UI commits/s; listeners removed on blur/unmount. |
| FR-RN-10 | M | Strict TypeScript, modular layers (native → service → store → hook → screen), typed errors, unit tests ≥ 25 by Week 3. |
| FR-RN-11 | M | Data-source policy per ADR-001: Firestore is primary for sessions/events/errors history; native getters supply un-synced local data and offline fallback; merged by `eventId`. |

### 7.3 Dashboard-visible data (traceability)

Device info (FR-BR-01 / `devices`), network info (FR-BR-02 / `onNetworkChanged`), sessions (FR-BR-06 /
`sessions`), events (FR-BR-05 / `events`), errors & logs (FR-BR-07, SDK logs / `events` where
`eventType == PLAYBACK_ERROR`).

### 7.4 Required Firestore composite indexes

| Collection | Fields (order) | Used by |
|---|---|---|
| `events` | `sessionId ASC, sequenceNumber ASC` | Timeline by session |
| `events` | `deviceId ASC, timestampMs DESC` | Timeline by device |
| `events` | `deviceId ASC, eventType ASC, timestampMs DESC` | Device + event type filter |
| `events` | `sessionId ASC, eventType ASC, sequenceNumber ASC` | Session + event type filter |
| `events` | `eventType ASC, timestampMs DESC` | Global errors |
| `sessions` | `deviceId ASC, startedAtMs DESC` | Sessions by device |
| `sessions` | `contentId ASC, startedAtMs DESC` | (Should) content drill-down |

## 8. Traceability

Every requirement ID maps to at least one acceptance criterion in `acceptance-criteria.md` (AC IDs cite FR/NFR
IDs) and at least one task in `../tasks/task-breakdown.md`.
