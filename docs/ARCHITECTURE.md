# Architecture

```
 ui/            Compose screens (Monitor · Control · Capture · Library · Connect · Settings)
                components/CameraSettingsUi: ExposureStrip + AdjustmentPanel (shared by Monitor, Capture) — see UI_DESIGN.md
   │            AppViewModel = thin facade (state for Compose, forwards actions, shows errors)
   ▼
 domain/        Feature modules (application-scoped, independently testable)
   CameraStateStore        one synchronized snapshot: link + session + capabilities + status + properties
   LiveViewController      live-view demand, source selection, runs the pipeline off the main thread,
                           health phases (LIVE/STALLED/RECOVERING/FAILED) and stats — see LIVE_VIEW.md
   ShootingController      shutter / self-timer / burst (ordered press/release) / record / AF / zoom
                           (capability-checked); drive-mode handling in core/sony/SonyDrive — see MEDIA.md
   CameraControlsController photo & video settings with read-back verification; PhotoControls builds the
                           photography controls (Auto, Kelvin, locks, groups) — see PHOTO_CONTROLS.md
   VideoController         movie recording: confirmation, duration, connection-loss reconciliation
                           (MovieStateTracker learns the camera's recording-state values) — see VIDEO_CONTROLS.md
   MediaController         camera-card browse/preview/import (thumbnail cache), phone library, Save to Gallery
   MonitoringController    LUT / signal / audio-meter configuration, LUT import and deletion
   │
   ▼
 core/          Building blocks
   camera/      CameraSession interface, Capability, CameraProp, PropId (+ ControlDomain)
   connection/  ConnectionManager (Android side) + ConnectionPolicy / ConnectionPermissions (pure rules:
                duplicate prevention, backoff, failure diagnosis, permissions) — see CONNECTIVITY.md
   sony/        SonyPtpCamera (PC Remote), PtpCardSession (MTP), SonyCapabilityDetector, SonyProps
   remoteapi/   RemoteApiCamera (legacy Wi-Fi Camera Remote API), SSDP
   ptp/         PTP containers/datasets, UsbPtpTransport (on the testable UsbPipes interface;
                AndroidUsbPipes is the Android implementation), PtpIpTransport, PtpSession
   live/ analysis/  MonitorPipeline, LiveViewGeometry (layout, tap mapping), GuideGeometry
                (composition guides), LUTs, tone curves; FrameAnalyzer orchestrates the independent
                tool modules in MonitorTools.kt (Histogram, Waveform, Vectorscope, FalseColor, Zebra,
                Peaking, Exposure) — see MONITORING.md
   transfer/    TransferManager → VerifyingOutputStream → MediaWriter; TransferDatabase; FG service
   media/       LocalMediaRepository (Library)
   uvc/ ble/    ExternalVideoSource (UVC via Camera2), UsbAudioMeter, SonyBleRemote
   log/         ScaiLog (central log + sinks), ProtocolTrace / TracingPtpTransport
   error/       ScaiError, ErrorCategory, ErrorMapper, ErrorReporter
 settings/      SettingsRepository (0.3.0-compatible persistence)

 AppGraph (ScaiApplication) wires everything by hand (no DI framework).
```

## Foundation (STEP 1)

* **Dependency direction:** `ui → domain → core`. Screens never call a `CameraSession` directly;
  camera actions go through the domain controllers. (Some screens still read connection/library
  services through `vm.graph`; see `docs/STEP1_FOUNDATION.md`, remaining issues.)
* **Platform boundary:** protocol and logic code (`core/ptp` parsing, `core/sony`, `core/log`,
  `core/error`, `domain` state/controls logic) uses no `android.util.Log` and no UI types. Android
  APIs are confined to transports (USB, `Network`), storage (`MediaWriter`, MediaStore), UVC/BLE
  and the UI. This keeps the camera protocol reusable for future iOS/desktop targets.
* **Capability detection:** a capability is offered only if the camera reports what it needs.
  `SonyCapabilityDetector` derives the capabilities of a PC Remote session from the PTP DeviceInfo
  operations, the SDIO vendor code lists (`GetSDIOExtDeviceInfo` 0x9202, libgphoto2 layout) and
  the property table, and records the evidence for each decision (Diagnostics report). The set is
  recomputed when the property table changes (e.g. still ↔ movie mode). Remote API capabilities
  come from `getAvailableApiList`. Controllers call `CameraStateStore.requireCapability`, which
  fails with an explanation instead of sending a command the camera did not advertise.
* **State synchronization:** the camera is authoritative. Sessions publish values the camera
  reports (property polling every 0.7 s plus event-driven refresh). `CameraStateStore` follows the
  current session. A setting change succeeds only when the camera reports the requested value
  back within 2 s; otherwise the user sees a `NOT_APPLIED` error with the value the camera kept.
  Recording state carries `recordingConfirmed` (true only when the camera reported it).
* **Error handling:** every module reports failures through `ErrorReporter`, which maps the
  exception once (`ErrorMapper`: PTP response codes, Remote API codes, timeouts, link loss,
  permissions, storage) to a `ScaiError` (category, action, message, technical detail), logs it,
  and publishes it to the UI. Coroutine cancellation is never reported as an error.
* **Logging & debugging:** `ScaiLog` is the single log (Logcat sink on Android; a 500-entry ring
  shown in Connect → Info and included in the exported report; DEBUG entries kept in debug builds).
  Every PTP transport is wrapped in `TracingPtpTransport`. It records each operation (code,
  parameters, response code, bytes in/out, duration, error) and each event into a 2000-entry
  `ProtocolTrace`. Live-view frames and property polls are counted rather than stored. The
  diagnostics report adds USB interfaces, capabilities with evidence, status, the full property
  table and the PTP trace. This is the main tool for FX30 hardware bring-up.

## Key design decisions

* **One camera abstraction.** `CameraSession` exposes capabilities, status, properties, live
  view and actions. The UI only shows what a session reports (`Capability`, `CameraProp`), so
  controls adapt to the connected model and nothing is presented as working when it is not.
* **Own PTP stack.** Android's `MtpDevice` cannot send vendor operations, so PTP is implemented
  on `UsbDeviceConnection` bulk/interrupt endpoints. The same `PtpSession` runs over PTP/IP
  (TCP 15740) for Wi-Fi PC Remote. Data phases stream into sinks (multi-GB files never sit in RAM).
* **Sony PC Remote protocol** (from libgphoto2's documentation of Sony's SDIO extensions):
  `SDIOConnect` phases 1/2/3, `GetSDIOExtDeviceInfo`, `GetAllDevicePropData` (with a self-
  correcting parser for the protocol-3.00 dual enumeration layout), `SetControlDeviceA`
  (absolute values) / `SetControlDeviceB` (buttons, +/- steps on older bodies). Capture uses
  AF/shutter press-release, waits for `ObjectInMemory > 0x8000` or `ObjectAdded`, then
  downloads handle `0xFFFFC001` until the buffer is empty. Live view = `GetObject(0xFFFFC002)`.
* **Capture → storage path.** The camera's in-memory buffer must be drained immediately, so
  sessions stream directly into a `CaptureReceiver` handle. `TransferManager` decides (filters,
  dedupe) whether to keep the bytes, writes them to a pending MediaStore item / `.part` file /
  SAF `.part` document through `VerifyingOutputStream` (SHA-256, byte count, head/tail
  sampling) and publishes only after verification. A capture the camera did not keep (save
  destination "phone only") is never discarded by transfer filters (`IncomingFile.onlyCopy`). Card imports (MTP / Remote API contents)
  go through a pausable queue with retries.
* **Live view never waits for analysis.** Frames flow through a conflated channel on
  `Dispatchers.Default` (never the main thread); the analyser works on a down-scaled copy at the user's processing resolution and reuses
  buffers. UVC display uses a `TextureView` at full quality; analysis gets a parallel YUV stream.
* **Liquid Glass material** is implemented natively: content is recorded into a Compose
  `GraphicsLayer`; each glass surface draws a clipped, `BlurEffect`-blurred reference to it
  (API 31+), plus adaptive tint (darker over bright footage), specular gradient, rim light,
  inner glow and shadow. "Reduce transparency" and API 29–30 fall back to near-opaque glass.
  Motion uses springs (stretching tab droplet, morphing shutter, spring-scaled presses) and
  collapses to snaps when reduced motion is on (in-app or Android's "Remove animations").
* **Lifecycle.** Sessions, transfers and feature controllers live in an application-scoped `AppGraph`; a
  `connectedDevice` foreground service keeps them running while SCAI is in the background.
  Uncaught exceptions are written to `files/last_crash.txt` and shown in Diagnostics.
* **Localisation.** English source strings looked up in a Vietnamese table (`ui/Vi.kt`),
  matching 0.3.0's two languages.
