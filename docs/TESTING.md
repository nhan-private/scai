# Testing report — SCAI 0.4.0

Environment: Linux build container (no Android device, no emulator: no KVM; no Sony camera).
Run with `./gradlew testDebugUnitTest`. **252 tests: 251 passed, 1 skipped by design** (2026-12-01, after Phase 1 diagnostics; plus a release-APK install and workflow run on an Android 10 emulator, see [RELEASE.md](RELEASE.md);
see [STEP1_FOUNDATION.md](STEP1_FOUNDATION.md), [CONNECTIVITY.md](CONNECTIVITY.md), [LIVE_VIEW.md](LIVE_VIEW.md), [PHOTO_CONTROLS.md](PHOTO_CONTROLS.md), [VIDEO_CONTROLS.md](VIDEO_CONTROLS.md), [MONITORING.md](MONITORING.md), [MEDIA.md](MEDIA.md), [UI_DESIGN.md](UI_DESIGN.md) and [INTEGRATION.md](INTEGRATION.md) — which has the full testing matrix for the new suites). The table below describes the
original 0.4.0 suites.

Status vocabulary: **Implemented** · **Built successfully** · **Tested successfully** (with the
kind of test stated) · **Not yet tested** · **Hardware-dependent** · **Unsupported**.

## Automated tests that ran

| Suite | What it exercises | Tests | Result |
|---|---|---|---|
| `PtpParsingTest` | PTP strings/arrays, DeviceInfo, ObjectInfo, Sony property data (v2.00 + v3.00 layouts, self-correcting parser), Sony value formatting, live-view JPEG location | 9 | pass |
| `SonyPtpCameraSimulationTest` | Real `PtpIpTransport` → `PtpSession` → `SonyPtpCamera` against a **simulated Sony PC Remote camera**: SDIO handshake, identity, property listing, absolute set, save-destination set to phone+card, **shutter → RAW+JPEG downloaded byte-for-byte** with correct names/sizes, filtered files still drained from the camera buffer, live view frames, movie start/stop, protocol-3.00 layout | 7 | pass |
| `RemoteApiSimulationTest` | Real `RemoteApiCamera` against a **simulated Camera Remote API camera**: start-up, "Original" postview selection, ISO/battery/storage from events, **capture → original JPEG downloaded byte-for-byte**, reduced postview flagged, live-view stream, parser resynchronisation, SSDP description parsing | 5 | pass |
| `TransferManagerTest` (Robolectric) | Real `TransferManager` + `MediaWriter` + SQLite: verified save byte-for-byte, **incomplete transfer never marked saved**, truncated JPEG rejected, SHA-256 duplicate, same-camera-file duplicate, JPEG-only filter, RAW save | 7 | pass |
| `VerificationTest` | Verifying stream (SHA-256/count/head/tail), format signatures (JPEG/ARW/MP4/MTS), MIME mapping, **reading settings JSON exactly as written by 0.3.0** | 4 | pass |
| `AnalysisTest` | Histogram/clipping, zebra, peaking, false colour, vectorscope placement, waveform, exposure offset, S-Log3 tone curve, 1D/3D LUT apply, all LUT error cases | 11 | pass |
| `UiScreenshotTest` (Robolectric native graphics) | Launches the real `MainActivity`/`ScaiApplication`, navigates all six tabs on phone portrait, phone landscape and tablet landscape, renders screenshots (`app/build/screenshots/*.png`) | 3 | pass |

Bugs found and fixed by these tests: live-view stream resync skipped a valid header after
garbage; a private-library publish could orphan a file if URI resolution failed after rename;
**an initialisation-order bug in `ConnectionManager` that would have crashed the app on launch**.

**Important caveat:** the simulators implement the *same* protocol understanding as the client
(Sony's PTP extensions as documented by libgphoto2 and Sony's Remote API reference). They prove
the client's framing, state handling and transfer/verification logic, not that a specific
camera behaves identically.

## Required scenarios

| # | Scenario | Status |
|---|---|---|
| 1 | Remote photography → original saved to Android → shown in Library | Implemented · Built · **Tested against simulators + Robolectric storage**; **not yet tested with a real camera/device** (hardware-dependent) |
| 2 | Automatic transfer of multiple photos, no duplicates/corruption | Implemented · Built · Tested (simulator RAW+JPEG, hash & identity dedupe, size/format verification); not yet tested on hardware |
| 3 | Video recording start/stop, transfer original, verify | Start/stop implemented and simulator-tested. Transfer: implemented via MTP import (verified) and Remote API Contents Transfer; **not testable without hardware**. PC Remote mode cannot transfer movies (protocol limitation) |
| 4 | Live view + monitoring tools on a real feed | Analysis algorithms unit-tested on synthetic frames; pipeline implemented; **not yet tested with a real camera feed** |
| 5 | Exposure/focus changes reach the camera | Property set/step, AF, touch AF, MF drive implemented; set verified against simulator only; **not yet tested on hardware** |
| 6 | Wi-Fi, Bluetooth, USB connectivity | USB PTP transport: **not testable here (no USB device)**; PTP/IP & HTTP transports tested over loopback; BLE: implemented, **not tested** (hardware-dependent) |
| 7 | Disconnect/reconnect recovery | Implemented (6-attempt backoff, USB detach handling, transfer failure states); **not yet tested on hardware** |
| 8 | Navigation, glass effects, animations, accessibility, responsiveness | Navigation & rendering tested in Robolectric (screenshots). Real-GPU blur, animation smoothness and TalkBack **not yet tested on a device** |
| 9 | Android versions / manufacturers / screen sizes | Phone portrait/landscape & tablet layouts rendered (API 35 Robolectric). **No physical-device testing** |
| 10 | APK installation, launch, permissions, storage, updates | APKs **built and signature-verified** (`apksigner`), manifest checked (`aapt2`); installation/launch on a device **not yet tested**; in-place update over 0.3.0 not possible with the new key (see README) |

## Recommended on-device test plan

1. Install `SCAI-0.4.0-debug.apk` (side-by-side) and open Connect → Info → Diagnostics.
2. USB PC Remote: camera Menu → Network/USB → USB Connection Mode = **PC Remote**; Still Img.
   Save Destination = PC+Camera. Connect → USB → Connect. Shoot from Capture: a "Saved &
   verified" card must appear; check Library and Google Photos (Pictures/SCAI).
3. Repeat with RAW+JPEG and with the camera's own shutter button.
4. MTP: switch USB mode to MTP, Library → On camera → Import; record a movie and import it.
5. Wi-Fi: older body "Ctrl w/ Smartphone" → Connect → Wi-Fi → Join/Search → Capture.
6. USB Streaming / HDMI capture card: Monitor → Video source → External device; enable tools.
7. Pull the cable mid-transfer; reconnect; check Transfer Center states and retries.
8. Export the diagnostics report after each step. Since STEP 1 it contains the camera's
   capabilities with evidence, its full property table and a PTP protocol trace.
