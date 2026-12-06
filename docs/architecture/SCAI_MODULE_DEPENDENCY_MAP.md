# SCAI module dependency map

Part of the [Phase 04 architecture](SCAI_FINAL_SYSTEM_ARCHITECTURE.md). Module IDs M01–M17 are defined in [§3 there](SCAI_FINAL_SYSTEM_ARCHITECTURE.md#3-module-catalogue).

## 1. Module → package mapping (current code [CODE] → target [REC])

| Module | Current packages / classes | Target additions |
|---|---|---|
| M01 Discovery & Identification | `core/connection/ConnectionManager`, `ConnectionPolicy`, `core/remoteapi/Ssdp` | `core/connection/CameraIdentifier`, `AdapterSelector` |
| M02 Capability & Profiles | `core/sony/SonyCapabilityDetector`, `core/compat/CameraDatabase` | `core/compat/CompatibilityRegistry` (JSON asset), `CameraProfile`, `VerifiedOverride` |
| M03 Sony Protocol Adapters | `core/sony/SonyPtpCamera`, `PtpCardSession`, `SonyProps`, `SonyDrive`, `core/camera/MovieStateTracker`, `core/remoteapi/RemoteApiCamera`, `RemoteApiClient` | `core/sony/SonyPropertyService`, `SonyCaptureService`, `SdioHandshake`, `PtpReplyClassifier` |
| M04 USB-C Engine | `core/ptp/UsbPtpTransport`, `PtpSession`, `PtpTransport`, `Ptp.kt`; `core/uvc/*` | `core/ptp/PtpArbiter` |
| M05 Wi-Fi Engine | `core/ptp/PtpIpTransport`, `ConnectionManager` (join/bind) | – (Access Authen. per D5) |
| M06 Bluetooth | `core/ble/SonyBleRemote` | CDM pairing helper (D11) |
| M07 Live View Engine | `domain/LiveViewController`, `SonyPtpCamera.liveView`, `RemoteApiCamera.liveView`, `core/uvc/ExternalVideoSource` | `core/live/LiveViewEngine`, `FrameSource`, `PtpPullSource`, `RemoteApiPushSource`, `UvcSource`, `PullScheduler`, `LiveViewProfile` |
| M08 Reception & Decoding | `core/ptp/ByteArraySink`, `JpegLocator`, `MonitorPipeline.processJpeg` | `core/live/FrameBufferPool`, `FrameMailbox`, `JpegFrameDecoder` |
| M09 Processing & GPU | `MonitorPipeline` (transform/analyse/publish), `MonitorScreen` draw | `core/live/Presenter`, `core/analysis/gpu/*Shader` |
| M10 Photography Control | `domain/CameraControlsController`, `PhotoControls`, `CameraStateStore` | – |
| M11 Video Control | `domain/VideoController`, `MovieStateTracker` | – |
| M12 Monitoring | `domain/MonitoringController`, `core/analysis/*`, `core/live/GuideGeometry`, `LiveViewGeometry` | vertical flip, screen lock, reference overlay |
| M13 Remote Capture | `domain/ShootingController`, `SonyPtpCamera.capture/drain` | (`SonyCaptureService`) |
| M14 Media & Storage | `core/transfer/*`, `core/media/LocalMediaRepository`, `domain/MediaController` | – |
| M15 Lens & Metadata | – | `core/sony/LensInfoReader` (gated D10) |
| M16 Recovery & Errors | `core/error/ScaiError`, `ConnectionPolicy.diagnose`, `ConnectionManager.reconnectLoop`, `LiveViewController` recovery | `core/connection/PreconditionChecker`, unified `ScaiError` taxonomy |
| M17 Diagnostics | `core/log/ProtocolTrace`, `ScaiLog`, `core/live/LiveViewMetrics`, `PipelineCounters`, `AppGraph.diagnosticsReport` | `core/log/LimitingStageClassifier`, export v2 |

## 2. Dependency graph

```mermaid
flowchart BT
  M04[M04 USB-C Engine] 
  M05[M05 Wi-Fi Engine]
  M06[M06 Bluetooth]
  M17[M17 Diagnostics]
  M02[M02 Capability & Profiles]
  M03[M03 Sony Protocol Adapters]
  M01[M01 Discovery & Identification]
  M16[M16 Recovery & Errors]
  M08[M08 Reception & Decoding]
  M09[M09 Processing & GPU]
  M07[M07 Live View Engine]
  M14[M14 Media & Storage]
  M15[M15 Lens & Metadata]
  M10[M10 Photography]
  M11[M11 Video]
  M12[M12 Monitoring]
  M13[M13 Remote Capture]
  UI[UI / AppViewModel]

  M04 --> M17
  M05 --> M17
  M03 --> M04 & M05 & M02 & M14 & M17
  M02 --> M17
  M15 --> M03
  M01 --> M03 & M04 & M05 & M06 & M02 & M16
  M16 --> M17
  M08 --> M17
  M09 --> M08
  M07 --> M03 & M08 & M09 & M04 & M17
  M10 --> M01
  M11 --> M01
  M13 --> M01 & M14
  M12 --> M09
  UI --> M07 & M10 & M11 & M12 & M13 & M14 & M01 & M16
```

Arrows point from the **dependent** module to the module it uses. M10, M11 and M13 reach the camera only through `CameraStateStore` → `CameraSession` published by M01 [CODE `AppGraph`].

## 3. Allowed and forbidden directions

| Rule | Reason |
|---|---|
| `ui` → `domain` → `core` only. `core` never imports `domain`/`ui` | Existing layering [CODE] |
| Domain controllers use `CameraSession` (via `CameraStateStore`), never `SonyPtpCamera`/`PtpSession` directly | Adapter isolation (AD2) |
| Only M03 issues PTP operations; only through `PtpArbiter` (M04) | Single pipe, priority (AD4) |
| M07 frame sources may use transport/arbiter but not property or capture services | Live view must not change camera state |
| M17 is observed-only: nobody makes decisions from log text; decisions use typed counters | Testability |
| M02 registry/overrides can restrict, never grant | Compatibility safety (compat §1) |
| M06 never feeds `CameraSession` exposure/focus APIs | BLE is shutter/record only |

## 4. Key interfaces between modules

| Provider → consumer | Interface (existing ✓ / new ✚) | Data |
|---|---|---|
| M01 → domain | ✓ `ConnectionManager.state`, `.session` | `LinkState`, `CameraSession?` |
| M03 → domain | ✓ `CameraSession` (capabilities, status, properties, events, setProperty, capture, REC, touchFocus, driveFocus, listMedia, download, close, diagnostics) | |
| M03 → domain | ✚ `CameraSession.profile: StateFlow<CameraProfile>` | profile |
| M03 → M07 | ✚ `CameraSession.liveViewSource(): FrameSource?` (replaces direct `liveView()` use; `liveView()` kept as a wrapper during migration) | |
| M04 → M03/M07 | ✓ `PtpTransport`; ✚ `PtpArbiter.submit(lane: Lane, deadlineMs: Long?, block)` | PTP transactions |
| M07 → M08 | ✚ `FrameMailbox.offer(slot)`, `take()` | `RawFrame(buffer, offset, length, tsNanos, seq)` |
| M08 → M09 | ✚ `DecodedFrame(bitmap, w, h, seq, decodeMs)` | |
| M09 → UI | ✓ `MonitorPipeline.frames: StateFlow<MonitorFrame?>` (kept as the presenter output) | |
| M12 → M09 | ✓ `MonitorSettings`, `Lut` (unchanged) | |
| M13/M03 → M14 | ✓ `CaptureReceiver.open(IncomingFile): IncomingHandle` | stream + verification |
| M02 → all | ✚ `CameraProfile` | |
| M16 → UI | ✓ `ErrorReporter`; ✚ `PreconditionResult` | |
| all → M17 | ✓ `ProtocolTrace`, `LiveViewMetrics`, `PipelineCounters`; ✚ `TelemetrySnapshot`, `LimitingStage` | |

## 5. Build order implied by the graph

M17 (classifier) → M04 (arbiter) → M03 (reply classifier, property/capture services) → M07/M08 (scheduler, pools) → M09 (presenter split, GPU) → M02 (profile, registry) → M16 (preconditions) → M12/M15/M06 additions. This is the order of [SCAI_FINAL_IMPLEMENTATION_ROADMAP](SCAI_FINAL_IMPLEMENTATION_ROADMAP.md).
