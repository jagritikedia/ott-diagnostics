# Skill: React Native Development (companion app `ott-diagnostics-rn`)

**Use when:** working in the separate `ott-diagnostics-rn` repository (TypeScript, Android only) or when
changing the Native Module contract that `:diagnostics-sdk` must satisfy. This skill lives in the Android
repo so the contract has one authoritative description; copy it into `ott-diagnostics-rn/skills/` at
repo creation and keep both in sync.

**Prerequisites:** `AGENTS.md` §7 (security/privacy) applies to the RN side too. The SDK is consumed as
`com.ott.diagnostics:diagnostics-sdk:0.1.0` from `mavenLocal()`.

---

## 1. Inputs

| Input | Source |
|---|---|
| Task ID | `tasks/task-breakdown.md` (Week 3 tasks `W3-*`) |
| Bridge contract (7 APIs + events) | `specs/requirements.md` §6, reproduced in §3 below |
| Screen requirements (Overview, Sessions, Events Timeline, Errors & Logs) | `specs/requirements.md` §7 |
| Data-source rules (Firestore vs native) | §5 below, `architecture/system-architecture.md` Diagram 5 |

## 2. Step-by-step workflow

1. **Contract first.** Update the TypeScript types in `src/native/types.ts` and the native method
   signature simultaneously; they must match `specs/requirements.md` exactly.
2. **Write a Jest test** for the service/store/hook (mock `NativeModules`/Firestore). Component tests with
   `@testing-library/react-native`.
3. **Implement** the layer in order: native module wrapper → service → Zustand store → hook → screen.
4. **Wire cleanup**: every subscription returns an unsubscribe that is called in the hook's effect cleanup.
5. **Run** `npm run typecheck && npm run lint && npm test`; build the app (`npx react-native run-android`)
   against the SDK published to `mavenLocal()`.
6. **Verify on device/emulator** with real SDK data (no hard-coded sample data in final demo builds).
7. **Update** docs/tasks; commit (Conventional Commits).

## 3. Native Module bridging — `OttDiagnosticsModule`

Kotlin side (in `ott-diagnostics-rn/android`, depends on the SDK, **not** inside the SDK): a
`ReactContextBaseJavaModule` named `OttDiagnosticsModule` registered through a `ReactPackage`. It is a thin
adapter: it converts SDK models → `WritableMap`/`WritableArray`, **no business logic**.

All 7 methods return a `Promise`. They run on the module's background executor (never block the RN
bridge/JS thread); the SDK is already main-safe.

| # | JS method | Resolves with | Reject codes |
|---|---|---|---|
| 1 | `getDeviceInfo(): Promise<DeviceInfo>` | device snapshot | `E_NOT_INITIALIZED`, `E_INTERNAL` |
| 2 | `getNetworkInfo(): Promise<NetworkInfo>` | current network snapshot | `E_NOT_INITIALIZED`, `E_INTERNAL` |
| 3 | `startDiagnostics(config?: DiagnosticsConfig): Promise<void>` | `undefined` (idempotent) | `E_INVALID_CONFIG`, `E_INTERNAL` |
| 4 | `stopDiagnostics(): Promise<void>` | `undefined` (idempotent) | `E_INTERNAL` |
| 5 | `getPlaybackEvents(query?: EventQuery): Promise<PlaybackEvent[]>` | events, `timestampMs` ascending | `E_NOT_INITIALIZED`, `E_INVALID_QUERY`, `E_STORAGE` |
| 6 | `getPlaybackSessions(query?: SessionQuery): Promise<PlaybackSession[]>` | sessions, `startedAtMs` descending | same |
| 7 | `getPlaybackErrors(query?: EventQuery): Promise<PlaybackError[]>` | `PLAYBACK_ERROR` events with `errorDetails` | same |

`EventQuery = { deviceId?: string; sessionId?: string; eventTypes?: EventType[]; fromMs?: number;
toMs?: number; limit?: number /*default 200, max 1000*/; offset?: number }`.

**Real-time events** via `NativeEventEmitter(NativeModules.OttDiagnostics)`:

| Event name | Payload |
|---|---|
| `OttDiagnostics.onPlaybackEvent` | `PlaybackEvent` |
| `OttDiagnostics.onNetworkChanged` | `NetworkInfo` |
| `OttDiagnostics.onSyncStateChanged` | `{ pending: number; synced: number; failed: number; lastSyncAtMs: number \| null }` |
| `OttDiagnostics.onSdkError` | `{ code: string; message: string }` |

Rules:
- Implement `addListener(eventName)` / `removeListeners(count)` on the native module (required by RN's
  `NativeEventEmitter`). Start the SDK flow collector on the first listener and cancel it when the last is
  removed (listener-count tracking) so there is no background collection without consumers.
- Emit with `RCTDeviceEventEmitter` only while the React context is active; guard
  `reactContext.hasActiveReactInstance()`. On `onCatalystInstanceDestroy`/`invalidate`, cancel all native
  collectors and detach.
- Never put an `Activity`/`Player` reference in the module. The RN app is a *dashboard*; playback runs in
  the host OTT app/SDK process. (Both run in one process when the SDK is embedded in the RN demo app.)
- Reject with `promise.reject(code, message, throwable)`; never include stack traces or content URLs in
  `message`.
- Large payloads: page with `limit`/`offset`; never serialize more than 1000 events per call.

TypeScript wrapper (`src/native/OttDiagnostics.ts`): typed facade over `NativeModules.OttDiagnostics`
that (a) throws a typed `DiagnosticsError(code, message)` on rejection, (b) exposes
`subscribe<E extends EventName>(event, handler): () => void`.

## 4. State management — Zustand

- One store per concern under `src/store/`: `deviceStore`, `networkStore`, `eventsStore`, `sessionsStore`,
  `filtersStore`, `diagnosticsStore` (running/idle, sync state). Each is created with `create<State>()(...)`
  with explicit state and action types.
- Stores hold **normalized, serializable** data: `eventsById: Record<string, PlaybackEvent>` +
  `eventIds: string[]` sorted by `timestampMs`, so merging local + Firestore data de-duplicates by
  `eventId`.
- Selectors: always select the minimum slice (`useEventsStore(s => s.eventIds)`), use `shallow` for
  multi-field selections; derived/filtered lists via memoized selectors (`useMemo` / reselect-style) keyed on
  filters. No derived state stored in the store.
- Actions are the only mutators; async actions set `status: 'idle' | 'loading' | 'error'` + `error:
  DiagnosticsError | null`. Stale-response protection: attach a `requestId` and ignore out-of-order
  responses.
- Real-time events are batched (flush every 250 ms or 50 events) before being applied to the store to avoid
  re-render storms.

## 5. Data sources & Firestore (`@react-native-firebase/firestore`)

Architecture decision (ADR-001): history/cross-device views read **Firestore**; the native module serves
live/local data and the controls.

| Screen data | Primary source | Fallback / merge |
|---|---|---|
| Device info | Native `getDeviceInfo()` for this device; Firestore `devices` for the device picker | — |
| Network info | Native `getNetworkInfo()` + `onNetworkChanged` | — |
| Sessions | Firestore `sessions` (`where deviceId ==`, `orderBy startedAtMs desc`) | Native `getPlaybackSessions()` for un-synced local sessions |
| Events timeline | Firestore `events` (`where sessionId ==` / `deviceId ==`, `orderBy timestampMs`) | Native `getPlaybackEvents()` + live `onPlaybackEvent`; merged by `eventId` |
| Errors & logs | Firestore `events` `where eventType == PLAYBACK_ERROR` | Native `getPlaybackErrors()` |

Rules:
- Use the modular/namespaced API consistently with the installed `@react-native-firebase` version; wrap
  access in `src/services/firestoreService.ts` — components never import Firebase directly.
- Pagination with `limit()` + `startAfter(lastDoc)`; never fetch whole collections.
- Real-time `onSnapshot` listeners only on the visible screen (`useFocusEffect`), **always** unsubscribed in
  cleanup. Count active listeners in dev builds and assert zero after navigation tests.
- Composite indexes required for filter+order combos are listed in `specs/requirements.md` §7.4 and
  committed as `firestore.indexes.json` in the RN repo.
- Handle `permission-denied`, `unavailable`, `failed-precondition` (missing index) explicitly with
  user-readable errors; show cached/native data when offline.
- Firebase config files (`google-services.json`) are git-ignored; never commit them.

## 6. Application structure (reference)

```
ott-diagnostics-rn/src/
  native/        OttDiagnostics.ts, types.ts, events.ts
  services/      diagnosticsService.ts, firestoreService.ts
  store/         *.ts (Zustand)
  hooks/         useDeviceInfo, useNetworkInfo, useEvents, useSessions, useErrors, useLiveEvents
  screens/       OverviewScreen, SessionsScreen, EventsTimelineScreen, ErrorsLogsScreen
  components/    EventRow, SessionCard, FilterBar, StatusBadge, EmptyState, ErrorBanner
  navigation/    RootNavigator.tsx (bottom tabs + stack)
  utils/         time.ts, format.ts, errors.ts
  __tests__/ or colocated *.test.ts(x)
```

- TypeScript `strict: true`, `noUncheckedIndexedAccess: true`; no `any` (use `unknown` + narrowing).
- Lists: `FlatList` with `keyExtractor = eventId`, `getItemLayout` when row height is fixed,
  `initialNumToRender`, `windowSize`, `React.memo` rows, stable callbacks (`useCallback`).
- Filters: device, session, event type (multi-select) — stored in `filtersStore`, applied both in queries
  (server side) and selectors (client side for live data).

## 7. Listener & lifecycle cleanup (mandatory)

- Every `NativeEventEmitter.addListener` / `onSnapshot` / `AppState.addEventListener` / navigation listener
  is created inside `useEffect` and removed in its cleanup. Wrap in `useNativeEvent(event, handler)` /
  `useFirestoreSubscription(...)` hooks that guarantee this.
- Use `AppState` to pause live subscriptions in background and resume (with a refresh) in foreground.
- Guard `setState` after unmount with the cleanup flag/`AbortController`-style cancellation.
- `startDiagnostics()` is called once by a `DiagnosticsProvider` at app start and `stopDiagnostics()` on
  unmount of the root; both are idempotent.

## 8. Expected outputs

Typed services/stores/hooks/screens, Jest tests (target ≥ 25 RN tests by end of Week 3, see
`specs/acceptance-criteria.md`), updated `README` in the RN repo, a recorded list of native API
responses used in tests (fixtures built from real SDK output — scrub identifiers).

## 9. Constraints

TypeScript only · no `any` · no inline hard-coded data in shipped screens · no direct native/Firebase calls
from components · no business logic in the native module · no unbounded lists/queries · no secrets in the
repo · Android only (iOS out of scope) · React Native New Architecture compatibility must not be broken
(avoid deprecated bridge-only patterns where a TurboModule-compatible alternative exists at the same cost).

## 10. Validation criteria

- [ ] `npm run typecheck` (0 errors), `npm run lint` (0 errors), `npm test` green.
- [ ] 7/7 native methods implemented, typed, and covered by tests (success + rejection path).
- [ ] Listener count returns to 0 after unmount/navigation (test + manual check with dev counter).
- [ ] Merge logic de-duplicates by `eventId` (test).
- [ ] No re-render storm: live event burst of 500 events/s produces ≤ 4 store commits/s (test with fake timers).
- [ ] Final demo shows real SDK data; no mock data path reachable in release build.
