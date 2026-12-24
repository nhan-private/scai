# Phase 16 — Regression test results

Full build `full-16.log`, commit `7a33e48`, 2026-12-15, 4-core build host. All results are software-level
(JUnit/Robolectric/simulated Sony camera). **No physical hardware was tested.**

| Item | Result |
|---|---|
| Unit + integration tests | **525 run, 0 failed, 0 errors, 2 skipped** (957 s test time) |
| Skipped | `SimulatorServer` manual tool (as every phase); `MonitorWithCameraTest.phase10LutLibraryDialog` (P15-K8, environment AppNotIdleException, documented) |
| New Phase 16 tests | `LocalAddressTest` 8, `ConnectionRecoveryTest` 4, `MemoryTrimTest` 2: all pass |
| Proof of P16-D2 fix | `disconnectDuringReconnectBackoffStaysDisconnected` fails on the Phase 15 `ConnectionManager` (2 sessions opened instead of 1), passes now |
| Phase 15 baseline | 510 tests (1 failed P15-K8 before isolation) → 525 now (+15: 14 new tests + the split dialog test) |
| Live view benchmarks (in-build thresholds) | pass (`LiveViewEngineBenchmark`, `MonitoringToolsBenchmark`, `LongSessionSoakTest`) |
| Camera control / capture / video sim tests | pass (Phase 07/08/11 suites unchanged) |
| Media transfer + integrity | pass (`TransferManagerTest`, `VerificationTest`, `StorageSpaceTest`, `MediaPersistenceTest`) |
| Lifecycle | pass (`LifecycleAndStateSyncTest`, `AppIntegrationTest`) |
| Lint | 0 errors, 52 warnings (+1: `InsecureBaseConfiguration`, expected from the P16-D1 config and mitigated in code), 9 hints |

The Phase 14 performance code paths were not changed by Phase 16 (only connection, network, memory-trim
and diagnostics code). A 5-repeat median benchmark run is recorded in Phase 17.

## Lint security items reviewed
| Lint id | Decision |
|---|---|
| `InsecureBaseConfiguration` (network_security_config.xml:8) | Accepted: Android cannot limit cleartext to IP ranges; `LocalAddress.requireLocalHttp` enforces LAN-only in code (TEST). Not suppressed so it stays visible. |
| `DataExtractionRules` (manifest) | **New finding P16-K5 (Low):** on Android 12+ `allowBackup="false"` does not stop device-to-device transfer of app data (presets, transfer history, crash log). Pre-existing since 0.3.0. Fix scheduled as the first Phase 17 item (`dataExtractionRules` excluding everything). |
