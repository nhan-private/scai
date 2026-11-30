# Architecture

```
            ┌──────────────── UI (Compose, Liquid Glass) ────────────────┐
            │ Monitor · Control · Capture · Library · Connect · Settings  │
            └───────────────┬───────────────────────────┬────────────────┘
                    AppViewModel (live-view demand, actions, toasts)
                            │                           │
   ConnectionManager ───────┤                           ├──── MonitorPipeline ◄─ ExternalVideoSource (UVC)
   (USB / Wi-Fi / BLE,      │ CameraSession             │      FrameAnalyzer, Lut, ToneCurves
    reconnection, diag)     ▼                           │
   ┌────────────────────────────────────────────┐      │
   │ SonyPtpCamera   (USB PTP / PTP/IP)          │      │
   │ PtpCardSession  (USB MTP)                   │──────┘ liveView(): Flow<LiveFrame>
   │ RemoteApiCamera (Wi-Fi Camera Remote API)   │
   └──────────────┬─────────────────────────────┘
                  │ CaptureReceiver.open(IncomingFile) → IncomingHandle (stream)
                  ▼
           TransferManager ── VerifyingOutputStream ── MediaWriter (MediaStore / private / SAF)
                  │                                        │
           TransferDatabase (history, favourites, albums)  LocalMediaRepository (Library)
           CameraSessionService (foreground, connectedDevice)
```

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
  sampling) and publishes only after verification. Card imports (MTP / Remote API contents)
  go through a pausable queue with retries.
* **Live view never waits for analysis.** Frames flow through a conflated channel; the
  analyser works on a down-scaled copy at the user's processing resolution and reuses
  buffers. UVC display uses a `TextureView` at full quality; analysis gets a parallel YUV stream.
* **Liquid Glass material** is implemented natively: content is recorded into a Compose
  `GraphicsLayer`; each glass surface draws a clipped, `BlurEffect`-blurred reference to it
  (API 31+), plus adaptive tint (darker over bright footage), specular gradient, rim light,
  inner glow and shadow. "Reduce transparency" and API 29–30 fall back to near-opaque glass.
  Motion uses springs (stretching tab droplet, morphing shutter, spring-scaled presses) and
  collapses to snaps when reduced motion is on (in-app or Android's "Remove animations").
* **Lifecycle.** Sessions and transfers live in an application-scoped `AppGraph`; a
  `connectedDevice` foreground service keeps them running while SCAI is in the background.
  Uncaught exceptions are written to `files/last_crash.txt` and shown in Diagnostics.
* **Localisation.** English source strings looked up in a Vietnamese table (`ui/Vi.kt`),
  matching 0.3.0's two languages.
