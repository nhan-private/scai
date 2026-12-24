# Phase 05 module status

States:
- **Done (code)**: implemented and unit/simulator-tested.
- **Partial**: some of the Phase 04 design is implemented.
- **Not started**.
- **Hardware**: whether it has run on a physical camera. It is NOT VERIFIED for every row.

| Module (Phase 04) | Phase 05 state | Implemented in | Tests | Hardware | Remaining |
|---|---|---|---|---|---|
| M01 Connection / identification | Partial | `AdapterSelector`, `ConnectionManager` events, Remote API verified start | `AdapterSelectorTest`, `RemoteApiSimulationTest.startFailsWhenTheCameraDoesNotAnswer` | NOT VERIFIED | Precondition checks (M16: phone paired, playback, no card, USB 2 link) – WP8 |
| M02 Capability profile | Done (code) except lens and learned live-view profile | `CameraProfile`, `CameraProfiles`, `CameraStateStore.profile` | `CameraProfileTest` (9) | NOT VERIFIED | `LiveViewProfile` learned from frames (WP1); lens (D10/WP15) |
| M03 Compatibility registry | Partial | Verification states, `CompatibilityRegistry`, `HardwareResult`; Kotlin table kept | `CompatibilityRegistryTest` (11) | NOT VERIFIED (no results recorded) | JSON asset + schema test; `VerifiedOverride`; fixture replay (T-CP-2/3) – need exports |
| Adapter descriptors | Done (code) | `AdapterDescriptors` (5) | `AdapterDescriptorTest` (4) | NOT VERIFIED | Update when adapters change |
| Structured logging | Done (code) | `ScaiLog.event`, `LogEntry.event/fields` | `StructuredLogTest` (3) | n/a | Apply to transfer and live-view events when those modules are next touched |
| M17 Telemetry / diagnostics | Done (code) for PTP; partial overall | `LiveViewCounters`, `RollingStats`, `TelemetrySnapshot`, `LimitingStageClassifier`, report integration | `TelemetryTest` (14), `LiveViewTelemetrySimTest` (1) | NOT VERIFIED | Counters for Remote API/UVC; per-reply-class counts and `FRAME_NEW`/s (WP1); threshold tuning from hardware exports |
| Error handling | Unchanged + category on connection events | `ErrorMapper` (existing) | existing suites | NOT VERIFIED | Precondition messages (T-ER-1) – WP8 |
| WP1 Adaptive scheduler + reply classifier | Not started | – | – | – | Recommended first item for Phase 06 |
| WP3 Transaction arbiter | Not started | – | – | – | Later |
| WP5 Pipeline split (present before analyse) | Not started | – | – | – | Later |
| UI | Preserved; one dialog label change | `ConnectScreen` model detail | UI/screenshot suites pass | n/a | Screenshot test for the compatibility dialog (T-CP-4) |

## Adapters

| Adapter | Connections | Live view | Phase 05 change | Hardware |
|---|---|---|---|---|
| `sony-ptp` (`SonyPtpCamera`) | USB PC Remote, Wi-Fi PTP/IP | PTP pull | `linkSpeed`, `protocolLevel`, `liveViewCounters()`, retry-wait metric | NOT VERIFIED |
| `ptp-card` (`PtpCardSession`) | USB MTP | none | `linkInfo`, `linkSpeed` | NOT VERIFIED |
| `remote-api` (`RemoteApiCamera`) | Wi-Fi Remote API | Remote API push | start must get the API list (bug fix) | NOT VERIFIED |
| `uvc` (`ExternalVideoSource`) | USB Streaming | UVC | descriptor only | NOT VERIFIED |
| `ble-remote` (`SonyBleRemote`) | Bluetooth LE | none | descriptor only | NOT VERIFIED |
