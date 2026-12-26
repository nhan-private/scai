# SCAI — Step 0 Full Project Audit

Date: 2026-11-30 · Audited revision: `f94295d` (branch `claude/scai-android-complete-t8c6sp`)
· Provided binary: `SCAI-0.4.0-release.apk` (SHA-256 `4e9bb1d8…b02f`)
· Primary target camera: **Sony FX30 (ILME-FX30)** · Platform in scope: **Android APK only**

No application code was changed by this audit. The only change is this document.

---

## 1. Summary

SCAI 0.4.0 is a single-module Android app (Kotlin, Jetpack Compose) of about 10,000 lines
of Kotlin. It was written from scratch after the 0.3.0 APK was decompiled. The architecture is
sensible: one `CameraSession` abstraction, a hand-written PTP stack (USB and PTP/IP), a
verifying transfer pipeline and a CPU monitoring pipeline. **No part of it has ever run against
a real camera or a real Android device.** Every camera feature rests on protocol notes from
libgphoto2 and Sony's Remote API reference, and it is "tested" only against simulators written
from those same notes. For the FX30 in particular, every protocol claim is unverified.

The highest-value next step is not new features. It is **hardware bring-up on the FX30 over
USB PC Remote**, with logging good enough to diagnose what the real camera does. Several
concrete bugs (below) should be fixed before or during that bring-up.

---

## 2. Current architecture

### 2.1 Stack

| Item | Value |
|---|---|
| Language | Kotlin 2.2.21 (JVM 17 target); no Java, no native (NDK) code |
| UI | Jetpack Compose (BOM 2026.06.00), Material 3, custom "Liquid Glass" design system |
| Build | Gradle 8.14.3 (wrapper), AGP 8.13.2, single `:app` module, Kotlin DSL |
| SDK levels | minSdk 29 (Android 10), target/compile 36 |
| Runtime deps | AndroidX core/activity/lifecycle, documentfile, exifinterface, kotlinx-coroutines. **No DI, network, image or database library** (plain `SQLiteOpenHelper`, `HttpURLConnection`, `org.json`) |
| Test deps | JUnit 4, Robolectric 4.16, Roborazzi 1.50, coroutines-test |
| App id | `app.scai` (release), `app.scai.debug` (debug) |

### 2.2 Layers

```
UI (Compose)        ScaiRoot → 6 tabs: Monitor · Control · Capture · Library · Connect · Settings
                    one shared AppViewModel (live-view demand, actions, toasts)
App graph           AppGraph (manual DI in ScaiApplication): settings, DB, writer, transfers,
                    connection, LUTs, pipeline, UVC source, audio meter, media repo
Connection          ConnectionManager: USB attach/permission, Wi-Fi join/SSDP/probe, session
                    lifecycle, reconnect (6× backoff), diagnostics; owns SonyBleRemote
Camera backends     CameraSession interface implemented by
                      SonyPtpCamera   — Sony "PC Remote" over USB PTP or PTP/IP
                      PtpCardSession  — MTP card browse/import
                      RemoteApiCamera — legacy Sony Camera Remote API (Wi-Fi, 2013–2018 bodies)
                    outside the abstraction: SonyBleRemote (BLE), ExternalVideoSource (UVC via
                    Camera2 external camera), UsbAudioMeter (UAC via AudioRecord)
Protocol            core/ptp: PtpTransport (UsbPtpTransport, PtpIpTransport), PtpSession (mutex),
                    dataset parsers, SonyPropParser
Transfer            TransferManager (CaptureReceiver) → VerifyingOutputStream → MediaWriter
                    (MediaStore / private / SAF), TransferDatabase (SQLite), CameraSessionService
                    (foreground service, connectedDevice)
Monitoring          MonitorPipeline (JPEG decode → downscale → LUT/tone → FrameAnalyzer: histogram,
                    waveform/parade, vectorscope, zebra, peaking, false colour, exposure meter)
```

### 2.3 Persistence
* SharedPreferences `scai_store` / `scai_language` (0.3.0-compatible keys plus `v4.*` keys).
* SQLite `scai_library.db` v1: transfers, favourites, albums (`onUpgrade` is empty).
* Files: `files/luts/*.cube`, `files/Library/` (private library), `files/last_crash.txt`.

---

## 3. Feature inventory

Legend: **Impl** = code exists and is wired to the UI · **Sim** = covered by a simulator/unit
test · **HW** = verified on real hardware (nothing is) · **FX30?** = relevance and open
questions for the FX30.

### 3.1 Camera communication

| Feature | State | Notes |
|---|---|---|
| USB PTP transport (`UsbPtpTransport`) | Impl, **never executed** | Simulators use PTP/IP only, so the USB bulk/interrupt code path has no test. It is the most important path for the FX30. |
| PTP/IP transport | Impl, Sim | Standard CIPA DC-005 handshake. Sony "Access Authentication" is not supported. |
| Sony SDIO handshake (0x9201 phases 1-3, 0x9202 with 0xC8) | Impl, Sim | The ext-info version argument (0xC8 = 2.00) may need to be 0x12C (3.00) on Creators-generation bodies such as the FX30. **Unverified.** **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| Property read (0x9209 GetAllDevicePropData) | Impl, Sim | Self-correcting parser for v2/v3 enum layouts. Polled every 700 ms and every 120 ms during capture. |
| Property write (0x9205 absolute, 0x9207 step) | Impl, Sim | Value labels come from libgphoto2 tables, and unknown values are shown as hex. |
| Shutter / half-press (0xD2C1/0xD2C2) | Impl, Sim | |
| Movie record (0xD2C8) | Impl, Sim | Recording state is **assumed** after the button press. The camera's own recording-state property is never read, so pressing REC on the body is not reflected and a refused start still shows "recording". |
| Touch AF (0xD2DC, 640×480 grid) | Impl | Coordinate model taken from libgphoto2. Unverified. |
| MF drive (0xD2D1, ±7) | Impl | Unverified. |
| MTP card session | Impl | Re-enumerates **all handles on all storages every 3 s** and holds the PTP lock for the full listing. Slow on large cards. Object sizes are u32, so for files over 4 GB (common for FX30 XAVC) the size check is skipped. |
| Legacy Camera Remote API | Impl, Sim | **Not relevant to the FX30.** Sony retired this API before the FX30 launched. Keep it, but don't prioritise it. |
| SSDP discovery / gateway probe | Impl, Sim (parser) | |
| In-app Wi-Fi join (`WifiNetworkSpecifier`) | Impl | Binds the **whole process** to the camera network. |
| BLE remote (Sony FF01/FF02) | Impl, never tested | Lives outside `CameraSession`; the Capture screen calls it directly. Pairing/bonding flow for Creators-generation bodies is unverified. |
| Reconnection | Impl | 6 attempts with linear backoff. Races described in section 4. |

### 3.2 Live view, shooting, recording, transfer

| Feature | State | Notes |
|---|---|---|
| PTP live view (`GetObject 0xFFFFC002`) | Impl, Sim | libgphoto2 calls `GetObjectInfo` first; SCAI does not, and some bodies may require it. Resolution is roughly VGA to XGA JPEG. |
| UVC / HDMI-capture monitoring | Impl | Relies on Android's **external camera (Camera2) HAL**, which most phones do not ship. There is no user-space UVC fallback. |
| USB audio meters | Impl | Uses `AudioRecord` on the USB input. Only works with USB Streaming. |
| Remote capture → original saved | Impl, Sim (RAW+JPEG byte-for-byte) | Core "Creators' App" feature. |
| Camera-button shots auto-saved | Impl, Sim | Requires save destination to include "PC". |
| Movie transfer | MTP only | Not possible in PC Remote mode (protocol limitation per libgphoto2). Unverified for the FX30. |
| Verification (size, signature, stored size, SHA-256) | Impl, Sim (Robolectric) | |
| Auto-transfer queue, retry, pause | Impl, Sim (partial) | |
| Foreground service | Impl | Not tested on a device. |

### 3.3 Monitoring tools (Monitor+-style)

Implemented and unit-tested on synthetic frames: histogram (luma/RGB), waveform, RGB parade,
vectorscope, zebra (high/low), peaking, false colour, exposure meter, 1D/3D `.cube` LUTs,
S-Log3/HLG → Rec.709 tone curves, grids, safe areas, aspect/anamorphic guides,
magnification. All run on the CPU, in Kotlin.

**Missing compared with Monitor+ Pro (for the FX30):** a timecode display, a recording-state
indicator read from the camera, remaining record time, movie format and frame-rate display,
shutter angle, picture profile, S-Log3 auto-detection from the camera's property, focus
magnifier driven by the camera, and AF area display from live-view frame info. Fully
synchronised camera state for video settings is also missing.

### 3.4 UI and navigation

* Six tabs (`ScaiRoot`): a floating bottom bar in portrait and a side rail in landscape; tablet
  layouts; immersive monitor mode.
* Screens: Monitor (667 lines), Library (631), Connect (513), Capture (383), Control (298),
  Settings (247). Shared components live in `ui/components`, `ui/glass` and `ui/theme`.
* i18n: English source strings looked up at runtime in a Kotlin map (`ui/Vi.kt`), not in
  Android string resources.
* Permissions are requested lazily per feature (Wi-Fi/BLE/camera/media/notifications).
* No mocked or placeholder screens were found. No `TODO`/`FIXME` markers exist. Features that
  are unavailable show an explicit `UnavailableNote` instead of being faked.

---

## 4. Critical bugs and defects

Severity: **C** = critical (data loss, crash, core feature broken) · **H** = high · **M** = medium.

| # | Sev | Where | Problem |
|---|---|---|---|
| B1 | **C** | `TransferManager.open` + `SonyPtpCamera.drain` | **Silent data loss when the camera saves to "Phone only".** Files that are filtered out (JPEG-only, RAW-only, RAW in optimized-preview mode, Auto Transfer off for camera-button shots) are still drained from the camera buffer, then discarded. With `CameraSaveTarget.PHONE_ONLY` those images exist nowhere. The default (phone + card) is safe. |
| B2 | **H** | `AppViewModel.restartLiveView` → `MonitorPipeline.runJpeg` | **Live-view decode and all analysis run on the main thread.** The flow is collected in `viewModelScope` (Main), and `flowOn(IO)` only moves the upstream PTP reads. Expect UI jank and dropped touches as soon as scopes or LUTs are on. |
| B3 | **H** | `MediaWriter.mediaStore` + `TransferManager.finishVerification` | The check that the stored size equals the bytes written reads `MediaStore.SIZE` on a still-pending item. On some Android versions/OEMs (notably API 29, before FUSE) this column may not be updated before publish, so **every Gallery save could fail verification.** Must be confirmed on a device. |
| B4 | **H** | `SonyPtpCamera.startRecording/stopRecording` | Recording state is optimistic and is never read back from the camera (see section 3.1). This is wrong for a video-first body like the FX30. |
| B5 | **H** | Release process | The APK's embedded VCS revision is `0fc23f2`, but its bytecode contains the `f94295d` init-order fix. It was built from an **uncommitted working tree**, so the shipped binary cannot be reproduced from any commit. |
| B6 | M | `ConnectionManager.onUsbDetached` vs session `Disconnected` event | When the USB cable is pulled, two code paths race. One sets `Failed`, and the other can start `reconnectLoop`, overwriting the state with `Reconnecting`. That produces six reconnect attempts against a device that is gone. |
| B7 | M | `ConnectionManager.connectWifi` | Failures are always labelled `WIFI_REMOTE_API`, even for PTP/IP, so the diagnostics are misleading. |
| B8 | M | `PtpCardSession.watchLoop` / `listMedia` | Full card re-enumeration every 3 s while holding the PTP lock. This will stall imports and the UI on cards with thousands of clips. |
| B9 | M | `PtpFormat` | `Mp4` and `Mpeg` are both `0x300B` (the MTP MP4 container is `0xB982`). This is harmless today because kind detection uses file extensions. |
| B10 | M | `RemoteApiCamera.state` | Plain `LinkedHashMap` mutated from the event-loop thread and caller threads with no synchronisation. |
| B11 | M | `SonyPtpCamera.computeCapabilities` | `LIVE_VIEW`, `STILL_CAPTURE`, `DIRECT_TRANSFER_ORIGINAL` and `CONTINUOUS_SHOOTING` are **always** advertised and never derived from the camera. This contradicts "never assume compatibility". |
| B12 | M | `TransferDatabase.onUpgrade` | Empty. Any future schema change will be silently ignored or will crash. |

---

## 5. Missing functionality (relative to the project vision)

1. **Verified FX30 connectivity of any kind.** This is the precondition for everything else.
2. A video-centric control surface (Monitor+ Pro style): recording state, timecode, remaining
   time, format, frame rate, shutter angle/speed, ISO/gain, WB, iris, focus, and picture
   profile/S-Log3, all from camera properties.
3. Accurate full-resolution monitoring on phones **without** an external-camera HAL. This
   needs a user-space UVC path (libusb/libuvc), which would add native code and a
   dependency. That is a decision for you.
4. A Creators' App-equivalent Wi-Fi pairing for 2020+ bodies with **Access Authentication**
   on. This is not achievable without Sony's licensed SDK. The workaround is to turn
   authentication off.
5. QR-code join for the camera's Wi-Fi.
6. Device-level tests (instrumented tests) and a USB-transport test double.
7. A protocol trace/capture facility (log every PTP op, response code and timing) for field
   debugging.

---

## 6. Technical risks: Sony FX30 on Android

Everything below needs confirmation on the FX30 itself. None of it is assumed in the
recommended plan.

| Risk | Detail | How to resolve |
|---|---|---|
| USB connection modes | The modes the FX30 offers (PC Remote / MTP / Mass Storage / USB Streaming) and how they interact. | Read the camera menu; record the USB descriptors in Diagnostics. |
| PC Remote handshake | SDIO ext-info version (0xC8 vs 0x12C), property layout (v2/v3), whether stills capture works in movie mode, and whether a mode switch is needed. | Protocol trace on the device. |
| Live-view object | Whether `GetObjectInfo` is required before `GetObject(0xFFFFC002)`, the frame size, and the achievable fps over USB-C. | Protocol trace. |
| Movie control | Whether the movie-button code and the recording-state property code are correct for the FX30. | Trace and observe the camera. |
| Wi-Fi | Whether PTP/IP works with Access Authentication off on the FX30's current firmware. Creators' App uses an authenticated path SCAI cannot reproduce. | Test on the device. |
| USB Streaming | Firmware support, output format (MJPEG/YUY2), and whether the phone exposes the camera as an external camera. Most phones don't. | Test on the device, then decide on user-space UVC. |
| Files over 4 GB | XAVC clips exceed the u32 object size, so size verification is skipped and must use the 64-bit MTP ObjectSize property. | Implement and test. |
| Android USB | Exclusive interface claim (conflicts with the system MTP host), OTG power, USB-C cable/hub quality, and OEM battery killers stopping the foreground service. | Test on the device. |
| Android MediaStore | Pending-item size semantics (B3) and RAW (`image/x-sony-arw`) acceptance in Pictures on OEM builds. | Test on the device. |

---

## 7. Duplicate implementations and architectural problems

* **Static vs. runtime capability claims.** `CameraDatabase` and `docs/COMPATIBILITY.md` assert
  per-model support for 82 bodies, none of it verified. Meanwhile, the runtime capabilities in
  `SonyPtpCamera` are hard-coded (B11). There should be one source of truth: runtime detection,
  with the database marked "unverified/expected".
* **Abstraction leaks.** The BLE remote, the UVC source, the audio meter and zoom (a downcast
  to `RemoteApiCamera` in the ViewModel) bypass `CameraSession`. The Capture screen calls BLE
  directly.
* **Duplicated property fetch.** `pendingObjects()` re-parses `GetAllDevicePropData` separately
  from `refreshProperties()`.
* **One `AppViewModel` for all six screens.** Large screen files (Monitor 667 lines) mix layout
  and logic.
* **Shared mutable buffers in `MonitorPipeline`.** The JPEG path (Main) and the UVC path
  (Default) use the same `px` arrays. This is safe only because source switching cancels one
  path.
* **Runtime i18n map instead of Android resources.** Missing translations fall back silently.
* **Docs overclaim.** README "What it does" reads as working features. The test status is
  stated, but the compatibility tables present expectations as facts.

---

## 8. Build configuration and development environment

* The build uses the standard Gradle wrapper. Release signing comes from `keystore.properties`
  or env vars (git-ignored). R8/shrink is enabled for release. Lint does not fail the build.
* This audit container has no preinstalled Android SDK. The SDK (platform 36,
  build-tools 36.0.0) was installed into a temporary directory to verify the build:
  **`./gradlew assembleDebug testDebugUnitTest` → BUILD SUCCESSFUL, 46/46 tests passed**
  (AnalysisTest 11, PtpParsingTest 9, RemoteApiSimulationTest 5, SonyPtpCameraSimulationTest 7,
  TransferManagerTest 7, VerificationTest 4, UiScreenshotTest 3).
* **Build reliability issue:** the first attempt failed with HTTP 429 from Maven Central while
  resolving the Kotlin Gradle plugin. `pluginManagement` does not use the Google Maven Central
  mirror that `dependencyResolutionManagement` already uses. The build succeeded once that
  mirror was added to plugin resolution.
* The provided APK was signed with `CN=SCAI Release`. It cannot install over 0.3.0
  (`CN=SCAI Personal`) without the original key.
* No CI configuration exists in the repository.
* No emulator or KVM is available here. Device and camera testing must happen on your
  hardware, either with you running a test plan, or through a connected computer with
  `adb` if you attach one.

---

## 9. Existing tests and documentation

**Tests:** 46 JVM/Robolectric tests across 7 suites (PTP parsing, Sony PTP simulator,
Remote API simulator, transfer manager, verification, analysis, UI screenshots). They are
real and useful for framing, state handling and verification logic. Their limits:
* The simulators encode the **same** protocol assumptions as the client (circular validation).
* The USB transport, BLE, UVC, MediaStore on a real device, the foreground service and
  reconnection have **zero** coverage.
* There are no instrumented (on-device) tests.

**Docs:** README, RELEASE_NOTES, `docs/ARCHITECTURE.md`, `AUDIT_0.3.0.md`, `COMPATIBILITY.md`,
`KNOWN_LIMITATIONS.md` and `TESTING.md`. They are accurate about the "not tested on hardware"
status. `COMPATIBILITY.md` should state more clearly that its model table is unverified
(see section 7).

---

## 10. Recommended implementation order

Each step is small, keeps working code, and adds no dependencies unless noted.

1. **STEP 1 — Safety fixes, no new features:** B1 (never discard drained data; or force
   phone + card when filters are active), B2 (move pipeline processing off Main), B6, B7,
   B11 (derive capabilities from the camera's reported ops/props), B12. Add tests for each.
2. **STEP 2 — Field-debug instrumentation:** a PTP protocol trace (op, params, response,
   bytes, ms) exportable from Diagnostics; a dump of the USB descriptor/interface list; a dump
   of the raw property table. Reproducible release builds (build only from a clean tree;
   record the commit).
3. **STEP 3 — FX30 USB PC Remote bring-up (on your hardware):** handshake, property table,
   live view, still capture → verified save, camera-button shot, movie start/stop.
   Iterate on trace logs. Fix B3/B4 based on observed behaviour.
4. **STEP 4 — FX30 video control surface:** recording state, timecode, remaining time,
   format/fps, shutter angle, ISO, WB, iris, focus, and picture profile from real properties.
5. **STEP 5 — Media:** MTP import of large XAVC files (64-bit sizes, incremental listing, B8),
   library polish.
6. **STEP 6 — Wi-Fi PTP/IP on the FX30** (Access Authentication off), then BLE remote.
7. **STEP 7 — High-quality monitoring:** USB Streaming / HDMI capture. Decide on user-space
   UVC (a native dependency) only after measuring the phone's external-camera support.
8. Later: GPU (OpenGL/Vulkan) monitoring path, multi-platform groundwork (keep protocol code
   free of Android types where feasible).

---

## 11. Proposed testing strategy

| Layer | Approach |
|---|---|
| Protocol parsing | Keep the JVM unit tests. Add **golden fixtures recorded from the real FX30** (DeviceInfo, property blobs, live-view objects) once STEP 2/3 traces exist. This breaks the simulator circularity. |
| Transports | Add a fake `UsbDeviceConnection`-level test double (packet sizes, ZLP, short reads, unknown-length containers) for `UsbPtpTransport`. Keep the PTP/IP loopback tests. |
| Camera logic | Keep the simulators, but parameterise them from recorded FX30 traces (replay). |
| Storage | Robolectric for logic, plus **instrumented tests on a real device** for MediaStore pending/size semantics, SAF and RAW mime acceptance (B3). |
| Pipeline/perf | A benchmark of decode + analysis per frame at 640/960/1280, and an assertion that nothing runs on Main (B2). |
| UI | Keep the Roborazzi screenshots as regression baselines, and add Compose UI tests for the critical flows (connect → capture → saved card). |
| Hardware | A written FX30 test checklist per release (USB PC Remote, MTP, Wi-Fi, BLE, USB Streaming), each producing an exported diagnostics + protocol trace attached to the result. Status vocabulary stays as in `TESTING.md`. |
| Release | Build only from clean, tagged commits; record `apksigner` verification and SHA-256 in the release notes. |
