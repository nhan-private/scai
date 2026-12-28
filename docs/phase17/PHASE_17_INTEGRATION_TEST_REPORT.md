# Phase 17 — Integration test report

All integration tests run the **real application graph** (ConnectionManager, CameraStateStore, LiveViewController +
MonitorPipeline, controls, shooting, video, TransferManager, MediaWriter, LutStore, MonitoringController) against
the simulated Sony PTP/IP camera on 127.0.0.1:15740 under Robolectric. **They prove the modules work together; they
do not prove any real camera behaves like the simulator.**

## Brief combinations → coverage

| Combination from the brief | Test | Result |
|---|---|---|
| Live view + Focus Peaking + Zebra | `CrossModuleQaTest.allToolsScopesLutAndCaptureThenSwitchCameraBody` (all tools on) | pass |
| Live view + False Color + Waveform | same | pass |
| Live view + LUT + RGB histogram | same (LUT selected through settings like the UI; frame `transformed`, histograms present) | pass |
| Live view + multiple scopes | same (histogram + waveform + vectorscope) and `AppIntegrationTest` | pass |
| Live view + camera setting changes | `AppIntegrationTest` (6 settings round-trip, camera-side change, refusal), `ControlDuringLiveViewSimTest` | pass |
| Live view + remote capture | `CrossModuleQaTest` (with everything on, byte-exact save), `CaptureDuringLiveViewSimTest` | pass |
| Live view + media transfer | `CaptureDuringLiveViewSimTest.captureTransferWhileLiveViewRuns` | pass |
| Camera switching with tools active | `CrossModuleQaTest` (ILCE-7M4 → ILCE-1 persona: identity updates, live view resumes, tools/LUT still applied) | pass (new) |
| Link drop during capture/transfer | `CrossModuleQaTest.linkDropDuringTransferIsNeverReportedAsSaved` (4 MB at 1 MB/s, cut mid-way → FAILED, no published partial file) | pass (new) |
| USB disconnect during capture | USB detach path is code-reviewed (session closed, transfers fail); no USB simulator | NOT VERIFIED (USB) |
| Screen backgrounding during a session | `LifecycleAndStateSyncTest.liveViewStopsInTheBackgroundAndResumesInTheForeground` | pass |
| Disconnect during reconnect backoff | `ConnectionRecoveryTest` (Phase 16) | pass |

## Conflict classes checked
| Class | Evidence |
|---|---|
| Shared camera state | state comes only from `CameraStateStore` (camera events/reads); switch test shows no stale identity |
| Thread synchronisation | pipeline asserts 0 main-thread frames and 0 corrupt frames with all tools + LUT |
| Resource ownership | live view holders (`acquire/release`); release stops camera traffic (asserted) |
| Image pipeline | LUT applied once; `original` kept for before/after; preview source fixed (P17-B3) |
| Command queue | Phase 07 `ControlsConcurrencyTest` (coalescing, no duplicates) |
