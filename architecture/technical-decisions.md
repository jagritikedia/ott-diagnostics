# Technical Decisions — Architecture Decision Records

Source of truth: `AI_Driven_OTT_Diagnostics_SDK_Assignment.docx` (the storage decision must be an ADR covering
alternatives, trade-offs, rationale and limitations; the selected approach must support the full functionality).
Related: `system-architecture.md`, `../specs/*`.

| ADR | Title | Status | Date |
|---|---|---|---|
| ADR-001 | Hybrid offline-first storage: Room + WorkManager + Firebase Firestore | Accepted | 2026-12-10 |
| ADR-002 | Single library module `:diagnostics-sdk` with feature packages | Accepted | 2026-12-10 |
| ADR-003 | Manual internal DI instead of Hilt/Koin inside the SDK | Accepted | 2026-12-10 |
| ADR-004 | Player-agnostic `PlayerDiagnosticsAdapter` with Media3 reference implementation | Accepted | 2026-12-10 |
| ADR-005 | Separate repositories linked via `mavenLocal()` / `.aar` | Accepted | 2026-12-10 |

Decision criteria used for all ADRs (from the assignment): architecture fit, reliability, development effort,
security, scalability, maintainability, and the 4-week timeline.

---

## ADR-001 — Hybrid offline-first storage (Room + WorkManager + Firebase Firestore)

### Context

The SDK must capture playback diagnostics reliably on devices that go offline, get killed by the OS, or run
many concurrent writers; it must report them to a backend; and a separate RN dashboard must display real data,
including data from other devices (support use case) and filtered by device/session/event type. The assignment
requires that choosing local-only vs backend must not reduce functionality. Constraints: 4 weeks, free tier,
Kotlin/Android SDK embedded in an existing app (no control over host DI/config), RN dashboard in a separate repo.

### Alternatives evaluated

| Criterion (weight) | A. Local-only (Room) | B. Firebase-only (Firestore with built-in offline cache) | C. Supabase (Postgres + REST) + local queue | **D. Hybrid: Room queue + WorkManager + Firestore (chosen)** |
|---|---|---|---|---|
| Offline durability / process death (high) | ★★★★★ Room is durable | ★★★ Firestore cache persists writes, but queue is opaque, no cap/retention control, behaviour on process kill/cache eviction is not ours to test | ★★★★★ with own queue | ★★★★★ own queue, fully testable |
| Cross-device history for the dashboard (high) | ★ none — dashboard sees only its own device; fails "filter by device" use case | ★★★★★ | ★★★★★ | ★★★★★ |
| Retry/backoff/batching control (high) | n/a | ★★ opaque SDK-internal retry; no batching policy | ★★★★ | ★★★★★ WorkManager + `RetryPolicy` |
| Deduplication / idempotency (high) | ★★★★★ | ★★★★ doc ids | ★★★★ upsert | ★★★★★ UUID PK + doc id |
| Retention & storage bounds (medium) | ★★★★ | ★★ cache size knob only | ★★★★ | ★★★★★ |
| Testability in JVM (high) | ★★★★★ | ★★ needs emulator | ★★★ | ★★★★★ `RemoteDataSource` fake |
| Security (high) | ★★★★★ no network | ★★★ client writes need rules/App Check | ★★★ RLS + anon key exposure | ★★★ same as B, mitigated (below) |
| Scalability (medium) | n/a | ★★★★★ managed | ★★★★ | ★★★★★ managed, batched writes |
| Dev effort / timeline (high) | ★★★★★ lowest | ★★★★ low | ★★★ SQL schema, RLS, REST client | ★★★★ moderate (queue + worker + Firestore wrapper) |
| RN integration (medium) | Native Module only | `@react-native-firebase/firestore` | REST/`supabase-js` | `@react-native-firebase/firestore` + Native Module |
| Free tier fit (medium) | ★★★★★ | ★★★★ Spark quota (50k reads/20k writes/day) | ★★★★ | ★★★★ same as B; batching + sampling reduce cost |

### Decision

Adopt **D — hybrid, offline-first**:

1. **Room** is the system of record on device (event queue with `eventId` UUID primary key, delivery state,
   retry state, retention).
2. **WorkManager** performs network-aware batching, exponential backoff and survives process death.
3. **Firebase Firestore** is the cloud store with flat collections `devices/{deviceId}`, `sessions/{sessionId}`,
   `events/{eventId}`. `eventId` is the document id ⇒ idempotent `set`.
4. The RN dashboard reads **history from Firestore** (`@react-native-firebase/firestore`) and **live/local/un-synced
   data and controls from the Native Module**; results merge by `eventId` (FR-RN-11).
5. Firestore access is hidden behind `RemoteDataSource`; only `FirestoreDataSource` imports Firebase (rule B4).

Why Firestore over Supabase: native Android + RN SDKs with built-in auth/App Check, atomic `WriteBatch` (≤ 500),
document-level idempotency, realtime listeners for the dashboard, zero server code/SQL to maintain, and the
fastest path inside 4 weeks. Supabase remains a drop-in alternative behind `RemoteDataSource`.

Why not Firestore's own offline persistence as the queue: it hides retry/queue state, cannot enforce retention
caps or quarantine poison events, and cannot be unit-tested on the JVM, which makes the mandatory edge cases
(process death, duplicate prevention, backoff, concurrent writes) unverifiable.

### Trade-offs

- (+) Capture is independent of network; delivery is effectively exactly-once; every edge case is testable on
  the JVM; backend is swappable.
- (+) Cross-device dashboard and realtime views with no custom server.
- (−) Two storage layers and a mapping layer to maintain; schema changes touch Room (migrations), Firestore
  documents, public models and RN types.
- (−) Firestore cost scales with writes; mitigated by batching, `samplingRate`, TTL, kill-switch.
- (−) A client SDK writes directly to the database, so security relies on rules (below).

### Limitations and risks (explicit)

1. **Client-trusted data.** Any client holding a valid anonymous token can write well-formed fake events.
   Mitigations: App Check, per-device ownership rule (`devices/{id}.ownerUid`), schema/size validation in rules,
   no deletes, quotas/budget alerts. Not eliminated — a server-side ingest function (Cloud Functions) would be the
   stricter option and is a documented future change behind `RemoteDataSource`.
2. **Rules are not deployed by this repo.** They are specified in FR-CLD-04; deployment/emulator tests are
   Week 4 *Should* items.
3. **Free-tier quotas** (Spark: 20k writes/day) cap fleet size for the demo; production needs Blaze + budget alerts.
4. **At-least-once** delivery: duplicates are neutralized by idempotent `set`, but the dashboard may briefly see
   un-synced local events and synced remote events with the same id (merge by `eventId`).
5. **Window of loss**: events buffered in memory (≤ 20 / 500 ms) are lost on `kill -9` (NFR-REL-02).
6. **Clock skew**: `timestampMs` is device time; `serverReceivedAt` (server timestamp) is provided for correction.
7. **Firebase ownership**: the host app must apply `google-services` and initialize Firebase; the SDK does not
   bundle config. If absent, capture continues locally and sync reports `RemoteFailure`.
8. **`firebase-firestore-ktx`** is deprecated in newer BoMs (≥ 34 removes KTX); the SDK pins BoM 33.7.0 and
   uses only APIs that exist in the main artifact, so migration is a dependency swap.
9. **Offline reads on RN**: Firestore reads need connectivity (or Firestore's RN cache); the native getters are
   the offline fallback.

---

## ADR-002 — Single library module (`:diagnostics-sdk`) with feature packages vs multi-module Gradle

### Context

The SDK has seven logical areas (api, core, device, network, playback, storage, reporting). The team is small,
the timeline is 4 weeks, and the artifact must be consumed as one dependency by the OTT app and the RN repo.

### Alternatives evaluated

| Option | Description | Pros | Cons |
|---|---|---|---|
| **A. Single module + feature packages + Repository per feature (chosen)** | One AAR, strict package rules in `AGENTS.md` §3 | One artifact/POM, trivial publishing, fastest builds for this size, no inter-module API leakage plumbing, simple host integration | Boundaries are convention-enforced, not compiler-enforced; `internal` is module-wide |
| B. Multi-module (`:core`, `:device`, `:network`, `:storage`, `:reporting`, `:playback-media3`, `:api`) | Gradle module per area | Compiler-enforced boundaries; optional Media3 module; parallel builds at scale | 7 AARs to publish/version, POM complexity, more Gradle config, slower to iterate, `internal` visibility breaks across modules (forcing `public` leakage), overkill for ~60 classes |
| C. Two modules (`:diagnostics-sdk` + `:media3-adapter`) | Split only the player integration | Media3 truly optional at compile time | Two artifacts; adds publishing/dependency work; benefit already achieved with `compileOnly` + adapter class isolation |

### Decision

Single Android library module `:diagnostics-sdk`, feature packages, Repository pattern per feature, Kotlin
`explicitApi()`, `internal` for everything outside `api/`, and enforceable rules B1–B12 (`AGENTS.md`) checked by
review and `rg` scripts (Should: an ArchUnit-style JVM test in Week 4).

### Trade-offs

- (+) Simplest build, fastest Week 1–2 velocity, one version to coordinate with the RN repo.
- (−) No compile-time enforcement; relies on discipline + tests. Mitigated by the boundary checks in
  `skills/android-development.md` §6 and AI review checklist.
- (−) Media3 classes are present in the module's bytecode; hosts without Media3 must not load
  `Media3PlayerAdapter` (it is only referenced when the host uses it — verified by a class-loading test).

### Limitations

Splitting later is feasible because packages already mirror module seams (`storage` and `reporting` have
interface boundaries); estimated 1–2 days. If a second player adapter is added by another team, revisit option C.

---

## ADR-003 — Manual internal DI vs Hilt/Koin inside a reusable SDK

### Context

The SDK ships inside an existing OTT app whose DI framework and versions are unknown. Libraries that bring
Hilt/Dagger/Koin force version coupling, annotation-processor/Gradle-plugin requirements and global component
graphs onto the host. `EventSyncWorker` is instantiated by WorkManager (no custom factory allowed by the host's
config).

### Alternatives evaluated

| Option | Pros | Cons |
|---|---|---|
| **A. Manual constructor DI + one internal `InternalServiceLocator` composition root (chosen)** | Zero DI dependency; no version conflicts; trivial to read; explicit test seams (fakes injected by constructor); no reflection; smallest AAR | Boilerplate wiring; locator is global state; discipline needed so classes don't call it |
| B. Hilt/Dagger | Compile-time graph; familiar | Hilt requires the host to use Hilt (or be forced into `@HiltAndroidApp`); KSP/kapt processors in an SDK; breaks when host Hilt versions differ; enlarges AAR/method count |
| C. Koin (own isolated `KoinApplication`) | Light, isolated context possible | Runtime failures instead of compile-time; extra dependency; global state risks when host also uses Koin; reflection-free but still a framework to maintain |
| D. Kotlin `by lazy` singletons | Simplest | Hidden dependencies, untestable, no lifecycle/shutdown |

### Decision

Option A. Rules: (1) classes receive collaborators via constructors; (2) only `InternalServiceLocator` builds
the graph (lazy, thread-safe, owned scope, `shutdown()` tears down); (3) the only consumer that pulls from
the locator is `EventSyncWorker` (WorkManager constraint); (4) tests build objects directly with fakes — the
locator itself is tested for idempotent init/shutdown. Assignment text allows DI "wherever technically
justified"; for a reusable SDK it is not.

**Week 1 implementation (Phase 3):** `InternalServiceLocator` is live and wires `DispatcherProvider`, `Clock`,
`SdkLogger`, `DeviceRepository`, `NetworkRepository`, `NetworkMonitor`, and `StubPlaybackDiagnosticsGateway`.
`OttDiagnosticsSdk.initialize()` delegates to the locator; `startDiagnostics()` / `stopDiagnostics()` toggle the
network collector. Optional test-only overrides (`createForTests`, repository/monitor overrides) support JVM unit
tests without a DI framework. SDK-wide `CoroutineScope` and `EventSyncWorker` accessors remain Week 2 work.

### Trade-offs

(+) No forced DI on hosts, smaller footprint, deterministic tests. (−) Manual wiring grows with the graph (est. 15
bindings, acceptable); no compile-time graph validation (mitigated by a locator wiring test that constructs
everything with fakes).

### Limitations

Global mutable locator means one SDK instance per process (documented; multi-instance is out of scope). If the
graph grows beyond ~30 bindings, reconsider an isolated, internal-only DI approach.

---

## ADR-004 — Player-agnostic `PlayerDiagnosticsAdapter` with Media3 reference implementation

### Context

The assignment requires the SDK to be independent of the player wherever possible, with Media3/ExoPlayer as the
reference. The company app uses Media3 today but other players (legacy ExoPlayer v2, vendor players) may follow.

**Week 1 contract (implemented in `api/`):** hosts implement `PlayerDiagnosticsAdapter` with `bind(PlaybackEventListener)`,
`unbind()`, and position accessors. Playback persistence goes through internal `PlaybackDiagnosticsGateway`; Week 1
uses `StubPlaybackDiagnosticsGateway` so `OttDiagnosticsSdk.attachPlayer` / query APIs compile without Media3 or
Room. `Media3PlayerAdapter` maps `Player.Listener` → listener callbacks in Week 2.

### Alternatives evaluated

| Option | Pros | Cons |
|---|---|---|
| **A. Adapter interface in `api/` + `PlayerSignal` neutral events; Media3 implementation isolated in one class (chosen)** | Core never imports a player; new players add one class; adapter testable with a fake; Media3 `compileOnly` | One extra mapping layer; lowest-common-denominator signal set |
| B. Direct `Player.Listener` in the manager | Least code | Couples all logic (and tests) to Media3; hard to extend; leaks Media3 types |
| C. Host app calls tracking methods manually (`sdk.trackPlay()`) | Fully player-agnostic, no adapter | Burdens every integrator, error-prone, inconsistent semantics, no automatic state derivation |
| D. Media3 `AnalyticsListener` only | Rich data (load errors, bandwidth) | Still Media3-bound; larger API surface; many events to filter |

### Decision

Option A. The adapter contract:

```kotlin
// design sketch
public interface PlayerDiagnosticsAdapter {
    public fun attach(sink: PlayerSignalSink, context: PlaybackContext)
    public fun detach()
    public fun currentPositionMs(): Long
}
```

`Media3PlayerAdapter(player: Player)` implements it with a single `Player.Listener`, `WeakReference<Player>`,
looper-correct registration/removal. `PlaybackEventManager` consumes only `PlayerSignal`s. An `AnalyticsListener`
may be added inside the same adapter later for extra metadata without API changes.

### Trade-offs

(+) Extensibility (FR-PL-05), testability, boundary rule B3. (−) Signal semantics (buffering reason, pause
trigger) must be derived consistently per adapter; the Media3 adapter is the specification by example and carries
its own mapping tests.

### Limitations

Player-specific details not representable as `PlayerSignal`s are carried in `metadata` strings only. Media3 is
`compileOnly`: hosts must provide Media3 ≥ 1.2 at runtime if they use the reference adapter, and binary
changes in future Media3 majors may require adapter updates. Ad insertion (IMA), DRM license events and
track-selection analytics are out of scope for the 10 mandatory events.

---

## ADR-005 — Separate repositories (`ott-diagnostics-android`, `ott-diagnostics-rn`) linked via `mavenLocal()` / `.aar`

### Context

The Native SDK is a reusable library intended for the company OTT app; the React Native dashboard demonstrates
and validates it. They have different toolchains (Gradle vs Metro/Node), release cadences and owners. No
company Maven registry is available for the exercise.

### Alternatives evaluated

| Option | Pros | Cons |
|---|---|---|
| **A. Two repos; SDK published to `mavenLocal()` (AAR + POM), RN Android project depends on `com.ott.diagnostics:diagnostics-sdk:0.1.0` (chosen)** | Clean separation and versioning; mirrors real consumption by the OTT app; RN repo cannot depend on SDK internals; CI per toolchain | Manual publish step before RN build; `mavenLocal()` is machine-local (not reproducible in CI) |
| B. Monorepo (SDK as `include`d Gradle module in the RN app's Android project) | One checkout, instant changes, easiest debugging | Blurs boundaries; SDK `internal`/API discipline erodes; mixes toolchains; contradicts "reusable library" evaluation |
| C. Prebuilt `.aar` committed to RN repo (`flatDir`) | No `mavenLocal` dependency | Binary in git, no POM/transitive resolution (Room/WorkManager/Firestore versions must be re-declared), stale artifacts |
| D. Private/remote Maven (GitHub Packages, Artifactory) | Best for teams/CI | Requires credentials/infra not available for this exercise; credentials handling risk |

### Decision

Option A. SDK repo: `./gradlew :diagnostics-sdk:publishReleasePublicationToMavenLocal`. RN repo
`android/build.gradle` adds `mavenLocal()` (first) and `implementation("com.ott.diagnostics:diagnostics-sdk:0.1.0")`
(+ `firebase-bom`/`google-services` plugin as in `README.md`). Versions bump per release; RN pins an exact
version. The same coordinates later move to a remote registry (Option D) with no code changes.

### Trade-offs

(+) Honest library boundary; transitive dependencies are resolved from the POM; simple local workflow.
(−) Publishing is manual and machine-local; developers must republish after SDK changes and refresh Gradle
(`--refresh-dependencies` for same-version republishing, or bump to `0.1.0-SNAPSHOT`/patch versions during
development).

### Limitations

`mavenLocal()` artifacts are unsigned and not reproducible across machines/CI; before external distribution move
to a remote registry with signing (Option D) and CI publishing. Media3 is intentionally not in the POM; the RN
app's Android project must declare Media3 if it hosts a player. Version skew between the two repos is managed by
pinning the SDK version in the RN repo and recording compatible versions in both READMEs.
