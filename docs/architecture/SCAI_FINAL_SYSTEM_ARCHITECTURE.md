# SCAI final system architecture (Phase 04)

Status: **design for approval**. Written 2026-12-06 against commit `5d77828` (app 0.5.2-beta). No source code was changed. Phase 05 (implementation) has **not** started.

Companion documents:

| # | Document | Contents |
|---|---|---|
| 1 | this file | System overview, module catalogue M01–M17, principles |
| 2 | [SCAI_MODULE_DEPENDENCY_MAP](SCAI_MODULE_DEPENDENCY_MAP.md) | Dependency graph, allowed directions, interfaces between modules |
| 3 | [SCAI_LIVE_VIEW_TECHNICAL_DESIGN](SCAI_LIVE_VIEW_TECHNICAL_DESIGN.md) | Highest priority: live-view engine |
| 4 | [SCAI_CAMERA_COMPATIBILITY_ARCHITECTURE](SCAI_CAMERA_COMPATIBILITY_ARCHITECTURE.md) | Capability profiles, verification states, adding models |
| 5 | [SCAI_ANDROID_IMPLEMENTATION_DESIGN](SCAI_ANDROID_IMPLEMENTATION_DESIGN.md) | Platform integration, threading, storage, build |
| 6 | [SCAI_FEATURE_ARCHITECTURE](SCAI_FEATURE_ARCHITECTURE.md) | Feature groups A–E mapped to modules and status |
| 7 | [SCAI_MIGRATION_AND_ROLLBACK_PLAN](SCAI_MIGRATION_AND_ROLLBACK_PLAN.md) | Per-module current → target, migration, rollback |
| 8 | [SCAI_TESTING_STRATEGY](SCAI_TESTING_STRATEGY.md) | Test levels, measurable criteria, hardware tests |
| 9 | [SCAI_FINAL_IMPLEMENTATION_ROADMAP](SCAI_FINAL_IMPLEMENTATION_ROADMAP.md) | Phase 05 work packages WP0–WP16 in order |
| 10 | [SCAI_UNRESOLVED_TECHNICAL_DECISIONS](SCAI_UNRESOLVED_TECHNICAL_DECISIONS.md) | Open decisions D1–D14 and the evidence each needs |

Evidence base: [MASTER_RESEARCH_PACKAGE](../research/MASTER_RESEARCH_PACKAGE/00_MASTER_INDEX.md) and the originals it links. The source code was inspected directly for this phase (file references are given throughout).

## 0. Evidence labels (used in all ten documents)

| Label | Meaning |
|---|---|
| **[OFFICIAL]** | Sony or Android/AOSP documentation that was read (IDs S*, A*, V* → [package 02](../research/MASTER_RESEARCH_PACKAGE/02_SONY_COMPATIBILITY_AND_PROTOCOLS.md), [04](../research/MASTER_RESEARCH_PACKAGE/04_ANDROID_TECHNICAL_CONSTRAINTS.md)) |
| **[CODE]** | Confirmed by reading SCAI's source at `5d77828` |
| **[TEST-SIM]** | Actual result of SCAI's code on the host JVM against a simulated camera (M1/M2 benchmarks, unit/integration tests). **Not a camera or phone result** |
| **[TEST-EMU]** | Actual result on the Android 10 x86_64 emulator with a simulated camera (STEP 10) |
| **[3P]** | Third-party observation (community repo, forum, store listing) |
| **[USER]** | Reported by the user from their own hardware (e.g. ~4 fps). Not measured by Claude |
| **[REC]** | Engineering recommendation (this design) |
| **[EST]** | Estimate or arithmetic, not measured |
| **[UNVERIFIED]** | Assumption or hypothesis with no confirming evidence |

**Hardware truth:** no Sony camera and no physical phone has ever been tested by Claude. Every camera-facing statement is at most [3P], [USER] or [UNVERIFIED].

## 1. Architectural decision summary

| # | Decision | Basis |
|---|---|---|
| AD1 | **Evolve the existing app incrementally**; no rewrite. Keep the single Gradle module, Kotlin + Compose, manual DI (`AppGraph`), `ui → domain → core` layering and the current UI | [CODE] 15.6 k lines, 256 tests, working features ([TEST-SIM]/[TEST-EMU]). No evidence that the structure blocks any requirement [REC] |
| AD2 | **`CameraSession` stays the single contract to the UI/domain**. New internals (scheduler, arbiter, sources) live *beneath* it | [CODE] every domain controller already depends only on `CameraSession` via `CameraStateStore` |
| AD3 | **Live view becomes a dedicated engine (M07)** with pluggable *frame sources* (PTP pull, Remote API push, UVC) and one shared intake → decode → present → analyse path. "Architecture B, starting with A, with C optional" from [liveview proposal](../liveview/SCAI_LIVE_VIEW_ARCHITECTURE_PROPOSAL.md) is **re-confirmed** after code review (see [LV design §2](SCAI_LIVE_VIEW_TECHNICAL_DESIGN.md#2-current-implementation-inspected)) | [TEST-SIM] E3/E4/E5/E7; [3P] C6/C7; [OFFICIAL] S3d/S5 |
| AD4 | **One PTP command pipe, arbitrated by priority** (live view > user command > housekeeping), replacing the plain mutex in `PtpSession.exclusive` | [CODE] `PtpSession.kt` single `Mutex`; [TEST-SIM] E4/E5 −5…−40 % |
| AD5 | **Capability-driven behaviour with four verification states** per model × connection × feature: Verified / Partial / Unsupported / Not yet verified. Runtime detection always wins over the static table | [CODE] `SonyCapabilityDetector` exists; `CameraDatabase.Support` lacks "not yet verified" |
| AD6 | **Per-camera differences live in data (`CameraProfile`) plus small per-generation strategies**, not in class hierarchies per model | [REC] to keep new models from destabilising old ones |
| AD7 | **Measure before tuning.** Every live-view change ships with telemetry that names the limiting stage (camera / link / lock / retry / decode / display) | [CODE] Phase 1 metrics exist; classifier missing |
| AD8 | **No undocumented or licence-restricted path**: no Sony desktop SDK port, no reverse-engineered "SDIO monitoring stream", no invented commands | [OFFICIAL] S1 (no Android), S1b/S2b (no reverse engineering) |
| AD9 | **HDMI→UVC (+ Wi-Fi control) is an optional high-frame-rate path**, never a replacement for PTP control | [OFFICIAL] S5/V19; [OFFICIAL] A9 (phone support optional) |
| AD10 | **Save = verified**. No success is reported before size, signature and (where applicable) hash checks pass | [CODE] `MediaWriter`/`TransferManager` already do this; kept |

## 2. Complete system architecture

```mermaid
flowchart TB
  subgraph UI["UI layer (unchanged design) — ui/*"]
    MON[MonitorScreen] --- CAP[CaptureScreen] --- CTL[ControlScreen] --- LIB[LibraryScreen] --- CON[ConnectScreen] --- SET[SettingsScreen]
    VM[AppViewModel]
  end
  subgraph DOMAIN["Domain layer — domain/*"]
    STORE[CameraStateStore]
    M10[M10 Photography Control]
    M11[M11 Video Control]
    M13[M13 Remote Capture]
    M12[M12 Monitoring Engine]
    M07D[M07 Live View Engine — controller]
    MEDIAC[MediaController]
  end
  subgraph CORE["Core layer — core/*"]
    M01[M01 Discovery & Identification]
    M02[M02 Capability Detection & Profiles]
    M03[M03 Sony Protocol Adapters]
    M04[M04 USB-C Engine]
    M05[M05 Wi-Fi Engine]
    M06[M06 Bluetooth Layer]
    M07S[M07 Frame Sources]
    M08[M08 Reception & Decoding]
    M09[M09 Processing & GPU Rendering]
    M14[M14 Media Transfer & Storage]
    M15[M15 Lens & Metadata]
    M16[M16 Recovery & Errors]
    M17[M17 Logging, Diagnostics, Performance]
  end
  UI --> DOMAIN
  STORE --> M16
  M16 --> M01
  M01 --> M04 & M05 & M06
  M01 --> M02
  M02 --> M03
  M03 --> M04 & M05
  M07D --> M07S --> M03
  M07S --> M08 --> M09
  M12 --> M09
  M10 & M11 & M13 --> STORE
  M13 --> M14
  MEDIAC --> M14
  M15 --> M03
  M17 -.observes.-> M03 & M04 & M05 & M07S & M08 & M09 & M14
  Camera[(Sony camera)] <-->|USB PTP / MTP / UVC| M04
  Camera <-->|PTP/IP / Remote API| M05
  Camera <-->|BLE remote| M06
  HDMI[(HDMI capture dongle)] -->|UVC via Camera2 EXTERNAL| M07S
```

Layers and rules (unchanged from [ARCHITECTURE](../ARCHITECTURE.md), [CODE]): UI talks only to domain controllers through `AppViewModel`. Domain depends on `CameraSession` and core services. Core never depends on domain or UI. The full allowed-dependency list is in [SCAI_MODULE_DEPENDENCY_MAP](SCAI_MODULE_DEPENDENCY_MAP.md).

### 2.1 Camera connection and discovery flow

```mermaid
flowchart TD
  S([User opens Connect, or a USB device is attached]) --> K{Link type}
  K -->|USB attach| U1[USB_DEVICE_ATTACHED<br/>device filter]
  U1 --> U2{Permission granted?}
  U2 -->|no| U3[requestPermission dialog] --> U2
  U2 -->|yes| U4[Claim interface<br/>read descriptors + link speed]
  U4 --> ID[M01 CameraIdentifier]
  K -->|Wi-Fi| W1[Join camera AP<br/>WifiNetworkSpecifier, bind process]
  W1 --> W2[SSDP M-SEARCH / manual address probe]
  W2 --> ID
  K -->|Bluetooth| B1[BLE scan filter Sony 0x012D<br/>or CDM association]
  B1 --> B2[Pair remote commander] --> BR[BLE remote ready<br/>shutter/REC only]
  ID --> SEL{AdapterSelector}
  SEL -->|UVC interface| UVS[UvcSource<br/>no control]
  SEL -->|SDIO ops| PTP[SonyPtpCamera<br/>SDIO handshake]
  SEL -->|plain PTP/MTP| MTP[PtpCardSession]
  SEL -->|Remote API| RAPI[RemoteApiCamera]
  PTP & MTP & RAPI --> PRE[M16 PreconditionChecker]
  PRE -->|blocked| ERR[Typed error with Sony's documented reason<br/>+ fix instructions]
  PRE -->|ok| PROF[M02 CameraProfile]
  PROF --> READY([Session attached → UI + live view on demand])
  ERR --> RETRY{User fixes and retries}
  RETRY --> S
  READY -->|link lost| REC[M16 reconnect: 6 attempts, 1–8 s backoff] --> ID
```

## 3. Module catalogue

Each entry lists responsibilities, internal architecture, public interfaces, inputs/outputs, dependencies, communication, error handling and tests. "Now" is the current code [CODE]; "Target" is the design [REC]. Migration detail: [SCAI_MIGRATION_AND_ROLLBACK_PLAN](SCAI_MIGRATION_AND_ROLLBACK_PLAN.md). Test detail: [SCAI_TESTING_STRATEGY](SCAI_TESTING_STRATEGY.md).

### M01 Camera Discovery and Identification
- **Responsibilities:** find cameras (USB attach/enumeration, Wi-Fi SSDP / direct address probe, BLE scan), identify model/firmware/serial and **USB mode** (PC Remote, MTP, USB Streaming), choose the right adapter, enforce one active session.
- **Now:**
  - `ConnectionManager` (613 lines) does USB attach/permission/open, Wi-Fi join/bind/discover/probe, session attach and the reconnect loop.
  - `ConnectionPolicy` decides connect/reconnect and diagnosis.
  - USB mode choice: video interface → USB Streaming marker; `SonySdioConnect` supported → `SonyPtpCamera`; else `PtpCardSession` (`ConnectionManager.kt:269-292`).
- **Target:** keep `ConnectionManager` as the façade. Extract two pure, testable pieces:
  - `CameraIdentifier`: DeviceInfo / USB descriptors / SSDP description → `CameraIdentity` + `UsbMode` + `ProtocolFamily`.
  - `AdapterSelector`: identity + profile → adapter factory.
  
  Discovery stays per-transport (M04/M05/M06).
- **Public interface:** `ConnectionManager.state: StateFlow<LinkState>`, `session: StateFlow<CameraSession?>`, `connectUsb/connectWifi/probeHost/discoverWifi/disconnect/retryLast` (unchanged); new `CameraIdentifier.identify(...)`.
- **Inputs/outputs:** Android USB/Wi-Fi/BLE events → `LinkState`, `CameraSession`, `DiscoveredCamera` list.
- **Dependencies:** M04, M05, M06, M02, M16, M17.
- **Errors:** permission denied, wrong USB mode, phone-paired precondition (V4), USB Streaming active (V11). Each becomes a typed `ConnectError` (M16) with Sony's documented reason.
- **Tests:** identifier/selector unit tests over recorded DeviceInfo fixtures; existing `ConnectionPolicy` tests; hardware H1, H7, H9.

### M02 Camera Capability Detection and Profiles
- **Responsibilities:** decide at runtime what this body supports over this connection; merge it with the static compatibility registry and verified per-model overrides; expose one `CameraProfile`.
- **Now:**
  - `SonyCapabilityDetector` (SDIO vendor info + property/control codes → `Capability` set + evidence).
  - Remote API capabilities from `getAvailableApiList`.
  - `CameraDatabase` is a hand-written model table with `Support` FULL/PARTIAL/CAMERA/PLATFORM. There is no "not yet verified" state (G10/G11).
- **Target:** `CameraProfile` = runtime detection ⊕ registry entry ⊕ verified overrides ⊕ live-view profile (measured). Registry entries carry a `Verification` state per feature. Design: [SCAI_CAMERA_COMPATIBILITY_ARCHITECTURE](SCAI_CAMERA_COMPATIBILITY_ARCHITECTURE.md).
- **Interface:** `CameraSession.capabilities` and `capabilityEvidence` (kept); new `CameraSession.profile: StateFlow<CameraProfile>`; `CompatibilityRegistry.lookup(identity)`.
- **Dependencies:** M03 (raw vendor data), M17 (export).
- **Errors:** an unknown model is not an error: it is "Not yet verified" with runtime detection only.
- **Tests:** detector fixture tests per generation; registry schema test (every entry has a status and a source); hardware H1/H5 confirm per model.

### M03 Sony Protocol Adapter Layer
- **Responsibilities:** translate `CameraSession` calls into Sony protocols; own protocol-level state (property table, movie state, drain of in-memory captures, events).
- **Now:**
  - `SonyPtpCamera` (717 lines): SDIO handshake, property table via 0x9209, set via 0x9205/0x9207, live view, capture/drain, movie, touch AF, MF drive, poll/event/drain loops.
  - `PtpCardSession` (MTP).
  - `RemoteApiCamera` (JSON-RPC + live-view parser).
  - `SonyProps` (value tables from libgphoto2), `SonyDrive`, `MovieStateTracker`.
- **Target:**
  - Keep the three adapters.
  - Split `SonyPtpCamera` along existing seams into `SonyPtpCamera` (façade) + `SonyPropertyService` (table, set/step, event-driven refresh) + `SonyCaptureService` (capture/drain) + `PtpPullSource` (live view, M07).
  - All of them submit work through the `PtpArbiter` (M04/M05 shared).
  - Add a `SdioHandshake` strategy that records the camera-reported protocol level. The host level stays 0xC8 until evidence decides D2. **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.**
  - Add a per-profile **operation deny/allow list** (e.g. avoid 0x9205 on bodies proven to stall: K2).
- **Interface:** `CameraSession` (unchanged surface, plus `profile`, `liveViewSource()`).
- **Dependencies:** M04/M05 transports, M02, M14 (`CaptureReceiver`), M16, M17.
- **Errors:** PTP response codes are classified (OK / Busy / NotReady-like / AccessDenied / SessionLost / Unknown) by one shared `PtpReplyClassifier` (also used by M07). No fixed blind retries.
- **Tests:** existing simulator suites; new scripted-fault simulator (reply-code scripts, slow 0x9209, event storms); hardware H1–H8.

### M04 USB-C Communication Engine
- **Responsibilities:** USB host permission, interface claim, bulk/interrupt I/O, link-speed detection, detach handling; PTP container framing (USB).
- **Now:**
  - `UsbPtpTransport` (blocking `bulkTransfer`, 512 KB `IN_CHUNK`, interrupt events, unknown-length ≥ 4 GB objects).
  - `PtpSession` (one mutex).
  - `TracingPtpTransport`.
  - `ExternalVideoSource` (UVC through Camera2), `UsbAudioMeter`.
- **Target:**
  - Keep `UsbPtpTransport`. Add `linkSpeed` (already inferred from packet size) to the profile.
  - Introduce the **`PtpArbiter`** in place of the bare mutex: a single worker coroutine executes transactions from priority lanes (LIVE, USER, HOUSEKEEPING) and preserves PTP's one-transaction-at-a-time rule.
  - Async `UsbRequest` queueing is optional and evidence-gated (U7).
- **Interface:** `PtpTransport` (unchanged); `PtpArbiter.submit(lane, block)`; `PtpSession.exclusive` stays as a thin alias (lane USER) for compatibility during migration.
- **Dependencies:** Android `UsbManager`; M17.
- **Errors:** timeouts and stalls → transport reset (existing resync); detach → `SessionLost`.
- **Tests:** existing transport tests with fake pipes; arbiter fairness/priority tests; hardware H1, H2, H8.

### M05 Wi-Fi Communication Engine
- **Responsibilities:** join the camera AP (`WifiNetworkSpecifier`), bind sockets to that network, SSDP discovery, PTP/IP transport (TCP 15740), Remote API HTTP client and live-view stream.
- **Now:** `ConnectionManager` (join/bind/discover), `PtpIpTransport`, `RemoteApiClient`, `Ssdp`, `LiveviewStreamParser` (in `RemoteApiCamera`).
- **Target:**
  - Unchanged structure. The PTP/IP path uses the same `PtpArbiter` as USB.
  - **Access Authen. (SSH)** is a gated, separate decision (D5). Until then SCAI detects the authentication failure and explains "turn Access Authen. off and pair" (V8).
  - Socket options: the client already sets `tcpNoDelay = true` on both PTP/IP sockets ([CODE] `PtpIpTransport.kt:172,201`). Keep it (the simulator Nagle artefact F9 was on the simulator side).
- **Errors:** no route, auth rejected, camera AP lost → typed errors (M16).
- **Tests:** loopback simulator suites (existing); hardware H9.

### M06 Bluetooth Pairing and Connection Layer
- **Responsibilities:** BLE scan/pair/connect for the Sony remote-commander service (shutter/record only); never live view, settings or files (OFFICIAL: none documented).
- **Now:** `SonyBleRemote` (freemote-derived codes, filter byte 0x03; UNVERIFIED on FX30: G9).
- **Target:**
  - Keep it.
  - Evaluate Companion Device Manager pairing to avoid location permission on ≤ Android 11 (A3/A4).
  - Mark every BLE feature "Not yet verified" until H11 passes.
  - Keep it independent of `CameraSession`: it may run alongside a USB session (two links) but never controls exposure.
- **Errors:** pairing refused, camera's "Bluetooth Rmt Ctrl" off (V16), second-commander limit (V16).
- **Tests:** command-sequence unit tests (half→full→release order, C4); hardware H11.

### M07 Live View Engine (highest priority)
Full design: [SCAI_LIVE_VIEW_TECHNICAL_DESIGN](SCAI_LIVE_VIEW_TECHNICAL_DESIGN.md).
- **Responsibilities:** start, stop and recover live view for the active source; schedule frame acquisition per source; enforce newest-frame-wins; provide telemetry.
- **Now:** `LiveViewController` (demand counting, restart, recovery with 800 ms × attempt backoff, health phases). The acquisition loop is inside `SonyPtpCamera.liveView()` (fixed 60/250 ms retries, unpaced, no backoff on non-JPEG replies). Remote API push; UVC via `ExternalVideoSource`.
- **Target:**
  - `LiveViewController` (kept) drives a `LiveViewEngine` that owns one `FrameSource` at a time: `PtpPullSource`, `RemoteApiPushSource`, `UvcSource`.
  - `PtpPullSource` uses the **adaptive pull scheduler** with reply classification.
  - Frames go into a single-slot "latest frame" mailbox consumed by M08.
- **Interface:** `LiveViewController.frames/status/acquire/release/retry/setSource` (kept); `FrameSource { fun frames(): Flow<RawFrame>; val telemetry }`.
- **Dependencies:** M03 (source access), M04/M05, M08, M09, M17.
- **Errors:** reply classes drive backoff; stalls drive the recovery state machine; a source failure never blocks capture/control.
- **Tests:** scripted-camera fps tests (targets in the testing strategy); hardware H3 and the Monitor+ black-box benchmark.

### M08 Image Reception and Decoding Engine
- **Responsibilities:** extract the JPEG from each reply (PTP: `JpegLocator`; Remote API: packet parser), decode it into a reusable bitmap, and drop stale frames.
- **Now:** a new `ByteArraySink` per frame (allocation + `toByteArray` copy); `MonitorPipeline.processJpeg` decodes bounds then `BitmapFactory` with an `inBitmap` ring of 3 ([CODE] `MonitorPipeline.kt:138-170`) on `Dispatchers.Default`; `buffer(1).conflate()`.
- **Target:** pooled receive buffers (`FrameBufferPool`, 3 slots sized to the largest frame seen); no `toByteArray` copy (the sink exposes buffer + length); the decode stays `BitmapFactory` + `inBitmap` (ImageDecoder cannot reuse bitmaps, A12); `inSampleSize` only when the frame is ≥ 2× the view size.
- **Tests:** zero per-frame allocation after warm-up (allocation counter, [TEST-SIM]); decode timing per size.

### M09 Image Processing and GPU Rendering Engine
- **Responsibilities:** present the newest decoded frame on vsync; apply display transforms (LUT, log→709, desqueeze, rotation, mirror, zoom); run analysis (scopes, overlays) **without delaying presentation**.
- **Now:** analysis is serial in the decode path (decode → downscale → transform → analyse → publish); Compose Canvas draws a `StateFlow<MonitorFrame?>`; CPU only.
- **Target:**
  - Stage split: **present** first (decoded bitmap → `StateFlow`, drawn by Compose on its next frame, which is already vsync-aligned).
  - **Analyse** on a conflated worker at its own rate.
  - **GPU** path (AGSL `RuntimeShader`, API 33+, U6) for per-pixel display effects (LUT, false colour, zebra, peaking), with the CPU path kept for API 29–32 and as the reference.
  - Scopes stay CPU (they need reductions).
- **Tests:** CPU vs GPU visual parity (Roborazzi tolerance); presentation latency unaffected by tools [TEST-SIM]; phone CPU load on hardware.

### M10 Photography Control Engine
- **Responsibilities:** exposure, focus, WB, metering, DRO, drive and modes; read-back verification; lock reasons.
- **Now:** `CameraControlsController` + `PhotoControls` (domain), `SonyProps` value tables, read-back verification ([CODE], [TEST-SIM]).
- **Target:** unchanged behaviour. Property writes go through the arbiter's USER lane; the property refresh becomes event-driven (M03); controls appear only when the profile reports them (already the rule).
- **Tests:** existing; H5.

### M11 Video Control Engine
- **Responsibilities:** REC start/stop with confirmation (`MovieStateTracker`), movie exposure modes, format/recording setting, picture profile, S&Q/HFR modes, Cine EI/log where the camera reports them.
- **Now:** `VideoController`, `MovieStateTracker` (3 s confirm, learned 0xD21D values).
- **Target:** unchanged. Codec and bitrate are shown as parts of Sony's combined "recording setting" values (Sony exposes no separate properties in the sources read [3P]/[UNVERIFIED]). Cine EI / log: display-only status unless the profile exposes a writable property (D9).
- **Tests:** existing; H6.

### M12 Professional Monitoring Engine
- **Responsibilities:** histogram, RGB histogram, waveform/parade, vectorscope, false colour, zebra, peaking, exposure meter, LUT preview/management, guides/grids, desqueeze, digital zoom, rotation/mirror, magnification, audio meters; new: **vertical flip, screen lock, reference-image overlay** (missing today, [CODE]).
- **Now:** `MonitoringController`, `FrameAnalyzer`, `MonitorTools`, `Lut`, `LutStore`, `GuideGeometry`, `LiveViewGeometry`.
- **Target:** the same tools, consuming frames from M09's analysis lane; new tools as small modules using existing panel patterns (no UI redesign).
- **Tests:** existing `AnalysisTest`/`ScopesRenderTest`; parity tests for the GPU paths.

### M13 Remote Capture Engine
- **Responsibilities:** shutter (half/full), burst, self-timer, bracket hold, capture confirmation, postview.
- **Now:** `ShootingController` + `SonyPtpCamera.capture/drain` (+ `SonyDrive`), Remote API capture.
- **Target:** unchanged logic. The drain is driven by the ObjectAdded event + the 0xD215 property instead of polling the full table every 120–250 ms (G3b), via the HOUSEKEEPING lane, which yields to live view between transactions.
- **Tests:** existing burst/bracket tests; H4.

### M14 Media Transfer and Storage Engine
- **Responsibilities:** receive originals (capture, card import, auto-import), write to Gallery / private / SAF, verify, dedupe, recover interrupted transfers, library.
- **Now:** `TransferManager`, `MediaWriter` (MediaStore `IS_PENDING`, SHA-256, size, signature, head/tail), `TransferDatabase` (SQLite), `LocalMediaRepository`, `CameraSessionService` (foreground).
- **Target:** unchanged core. Fix the listed gaps (≥ 4 GB size handling Q14, `.part` cleanup in SAF, storage-full with "phone only" pre-check, reinstall listing G15).
- **Tests:** existing Robolectric + emulator; MediaStore checks on a real phone (Robolectric lacks a MediaProvider).

### M15 Lens Information and Metadata Engine
- **Responsibilities:** show only body-reported lens data (focal length, aperture range, lens name) if and when the body reports it. Never claim lens-internal features.
- **Now:** none (0x9223 unused: G12).
- **Target:** a read-only `LensInfo` in `CameraProfile` filled from an evidence-verified source (0x9223 layout or property codes), **gated on H12 data** (D10). EXIF from saved files (already read via `exifinterface`) can show lens model **after** capture [CODE dependency present].
- **Tests:** parser fixtures from real exports only.

### M16 Connection Recovery and Error Handling
- **Responsibilities:** typed errors, user-facing explanations, reconnect policy, session-loss reconciliation (recording state, pending transfers).
- **Now:** `ScaiError`/`ErrorReporter`, `ConnectionPolicy.diagnose`, reconnect loop (6 attempts, 1–8 s backoff), `MovieStateTracker` reconciliation, live-view recovery.
- **Target:**
  - Add a **precondition checker** (F6/G7): phone paired, playback mode, no card + save destination, USB Streaming active, link speed.
  - Use one error taxonomy shared by connection, live view and transfer.
  - Reconnect to the last camera on launch (Low gap) as opt-in.
- **Tests:** policy unit tests; scripted disconnect tests; H7/H8.

### M17 Logging, Diagnostics and Performance Monitoring
- **Responsibilities:** protocol trace, per-op stats, live-view metrics, pipeline counters, link info, crash log, diagnostics export.
- **Now:** `ProtocolTrace`/`OpStats`, `LiveViewMetrics`, `PipelineCounters`, `ScaiLog`, the crash log, `diagnosticsReport()` (Phase 1, [CODE]).
- **Target:** add the **limiting-stage classifier** (camera / link / lock / retry / decode / analyse / display), per-reply-class counters, arbiter lane wait times, and a machine-readable export section (key=value) so results can be compared across bodies. **This is the measurement system the whole roadmap depends on.**
- **Tests:** classifier unit tests over synthetic counter sets; export format test.

## 4. Shared vs camera-specific

| Shared (all cameras) | Per protocol family | Per model/firmware (data only) |
|---|---|---|
| `CameraSession` contract, M07 engine, M08/M09 pipeline, M12 tools, M14 storage, M16 taxonomy, M17 telemetry, UI | PTP adapter (USB + PTP/IP), Remote API adapter, MTP card adapter, UVC source, BLE remote | `CameraProfile` entries: verification states, operation allow/deny, scheduler parameters, live-view quality preference, known value-code quirks, movie-state mapping |

New models are added as **data plus fixtures**, never as new adapter subclasses unless a new protocol family appears ([compatibility §6](SCAI_CAMERA_COMPATIBILITY_ARCHITECTURE.md#6-adding-a-new-camera-model)).

## 5. What is deliberately not in this architecture

- No Sony Camera Remote SDK on Android: no Android build exists [OFFICIAL S1], and the licence forbids reverse engineering [OFFICIAL S1b].
- No undocumented "SDIO monitoring push stream" [UNVERIFIED C6] (R1 research track only, with official documentation).
- No multi-module Gradle split now (D13): the app is 15.6 k lines and builds in one module. A split adds build complexity without a measured benefit [REC].
- No iOS/desktop implementation. Portability is preserved by keeping protocol code in `core/` free of Android UI types (already true except transports) [CODE].
- No 25–30 fps promise for PTP pull ([LV design §9](SCAI_LIVE_VIEW_TECHNICAL_DESIGN.md#9-performance-targets-and-what-is-not-promised)).
