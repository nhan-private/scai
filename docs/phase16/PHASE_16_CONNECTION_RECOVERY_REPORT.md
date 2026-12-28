# Phase 16 — Connection recovery report

Evidence: CODE, TEST (Robolectric + simulated Sony PTP/IP camera). **Physical USB/Wi-Fi/BLE recovery is NOT VERIFIED.**

## 1. Connection state machine (as implemented)

`ConnectionManager` owns one session at a time behind a mutex. States (`LinkState`):
`Idle → Connecting → Connected → (link lost) Reconnecting(attempt n) → Connected | Failed`; user Disconnect → `Idle`. A USB unplug goes straight to `Failed("Camera disconnected")` without a reconnect loop.

| Rule | Mechanism | Evidence |
|---|---|---|
| One session at a time | all connects run under `connectMutex`; `ConnectionPolicy.onConnectRequest` returns ALREADY_CONNECTED / ALREADY_CONNECTING for a repeated request to the same target, CONNECT (closing the old session first) for a different target | CODE, TEST `repeatedConnectRequestsDoNotOpenDuplicateSessions` |
| Bounded retries | `MAX_RECONNECT_ATTEMPTS = 6`, backoff 1, 2, 4, 8, 8, 8 s (≈31 s) then FAILED with a message naming the attempts | CODE, TEST `cameraGoneExhaustsBoundedRetriesAndReportsFailure` |
| USB unplug | `ACTION_USB_DEVICE_DETACHED` → `onUsbDetached` closes the session with `reconnect = false` and shows "The USB cable was unplugged"; re-plug + permission grant starts a fresh `connectUsb` | CODE |
| Wi-Fi loss | socket error → `Reconnecting` loop over the same network | TEST `droppedLinkReconnectsWithinTheBackoffBudget` |
| Camera shutdown | indistinguishable from link loss → same bounded loop → FAILED | CODE |
| Cleanup | session close releases USB interface/streams or sockets, stops live view and property polling; transfers in flight are marked FAILED (never "saved") | CODE, TEST (Phase 08) |
| User disconnect / camera switch | **new in Phase 16 (P16-D2):** connect epoch | below |

## 2. P16-D2 — user intent beats the reconnect loop

**Defect:** `reconnectLoop` checked `userDisconnected` only before sleeping. If the user pressed
Disconnect (or connected another camera) during the 1–8 s backoff, the loop woke up and reconnected the old camera.

**Fix:** `connectEpoch` (AtomicInteger). Every user action — `connectUsb`, `connectWifi`, `disconnect` —
increments it. A reconnect attempt captures the epoch when it starts and checks it after each delay and
after each attempt (`superseded()`); `connectUsb/connectWifi(reconnectEpoch = e)` refuse to proceed
inside the mutex if the epoch moved or the user disconnected. Only user calls clear `userDisconnected`.

**Proof:** `ConnectionRecoveryTest.disconnectDuringReconnectBackoffStaysDisconnected` fails on the previous
code (`expected:<1> but was:<2>` sessions opened) and passes with the fix.

## 3. Tests (all against the simulated camera on 127.0.0.1)

| Test | Checks | Result |
|---|---|---|
| `disconnectDuringReconnectBackoffStaysDisconnected` | drop link, press Disconnect during backoff → stays DISCONNECTED, camera sees no new session | pass |
| `droppedLinkReconnectsWithinTheBackoffBudget` | drop link → CONNECTED again in < 10 s with exactly one new session | pass |
| `repeatedConnectRequestsDoNotOpenDuplicateSessions` | 5 concurrent connect requests → 1 session | pass |
| `cameraGoneExhaustsBoundedRetriesAndReportsFailure` | camera disappears → FAILED after 6 attempts, message says "6 times" | pass |
| Phase 15 `MultiGenerationPersonaSimTest` FX3 drop-link recovery | recovery keeps model identity | pass |
| Phase 14 `LongSessionSoakTest.repeatedSessionsReleaseThreadsFilesAndMemory` | repeated sessions return threads, open files and heap to baseline | pass |

## 4. Not covered / NOT VERIFIED

- Real USB unplug/replug timings, Android USB permission dialogs after replug, BLE drop while pairing.
- Phone Wi-Fi roaming away from the camera AP (Android may route sockets elsewhere; SCAI binds to the
  camera network, behaviour on real phones not measured).
- Recovery time numbers above are simulator wall-clock, not phone measurements.
