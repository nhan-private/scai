# Recommended SCAI architecture (for approval; nothing here is implemented)

Research date: 2026-12-01. The existing layering (`ui → domain → core`) is sound and should stay.
These are **targeted changes to the connection layer**, ordered by evidence. Each item names the
finding that justifies it and the evidence still needed. **Do not start any of this without
approval.**

## 1. Principles

1. **The camera is the source of truth.** Offer a control only if the camera reports it (SCAI's
   existing rule). Never infer capabilities from a model name.
2. **Evidence before protocol code.** The Sony remote protocol is not published (S1/S2 are gated),
   so every protocol decision should be backed by a captured trace from the real camera, not by
   the simulator.
3. **Separate the three jobs**: *control* (settings, shutter, record), *picture* (live view /
   monitoring) and *files* (capture download, card import). Sony's modes split them (see below);
   SCAI's UI should present the combination that works rather than let users pick incompatible ones.
4. **Say why**: when something is unavailable because of a camera mode or a documented limit, say
   which menu setting changes it (SCAI already does this for several cases).

## 2. Target structure of the connection layer

```
Transports (Android-specific, replaceable)
  UsbHostTransport      – UsbManager, interface claim, bulk/interrupt endpoints
  PtpIpTransport        – TCP 15740 command + event channels   (+ optional authenticated variant, §6)
  BleTransport          – GATT; optionally Companion Device Manager for pairing
  UvcSource             – Camera2 external camera (video only)

Sony protocol drivers (pure Kotlin, testable with recorded traces)
  SonyRemoteDriver      – the SDIO command set, with explicit protocol-generation handling (§3)
  SonyBleRemoteDriver   – FF01/FF02 command set (experimental until verified)
  CardSessionDriver     – MTP/PTP file access (exists)
  LegacyRemoteApiDriver – Wi-Fi JSON (exists, older bodies)

Capability model        – derived from what the camera reports (exists)
Domain controllers      – unchanged (state store, live view, shooting, controls, video, media, monitoring)
Diagnostics             – extended (§4): measuring + "compatibility probe"
```

## 3. Changes, in priority order

| # | Change | Justification | Needs first | Risk |
|---|---|---|---|---|
| A1 | **Compatibility probe + live-view instrumentation** (read-only): export descriptors, DeviceInfo (operations/properties/vendor ext version), SDIO ext info, property table, the `0xD26A` options, one live-view frame's size, **per-frame timings and pipeline counters**, `GetLensInformation` reply | G17, G1, G4, G12: the app currently cannot explain the FX30 symptoms | nothing | Very low (adds logging) |
| A2 | **Protocol-generation-aware handshake**: send the version the camera reports/requests instead of a fixed 0xC8; keep a table of observed sequences keyed by (model, firmware, reported version) | G1/G8: community says FX30 is "PTP 3"; Sony says "PTP 2" commands may go away | A1 trace from an FX30 (and ideally an FX3/α7 IV) | Medium (core handshake) **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| A3 | **Live-view transport redesign**: dedicated live-view reader that does not share the lock with periodic property polls; use camera property-changed events instead of 0.7 s polling; keep one outstanding request but remove avoidable waits; evaluate `UsbRequest` | G3/G5 | A1 measurements showing where time goes | Medium |
| A4 | **Live-view quality control** if `0xD26A` turns out to be a writable size/quality setting | G4 | A1 value list | Low–medium |
| A5 | **Guided monitoring workflow** "HDMI→UVC picture + Wi-Fi/USB control" (Sony's own pattern, S5) alongside USB-only control; explain USB Streaming's limits (S3d) | G14 | Device test with a capture device | Low (UI/flow) |
| A6 | **Model table made evidence-based**: only Sony-listed or SCAI-observed rows; unknown otherwise; show "observed on this camera" from probe data | G10/G11 | – | Low |
| A7 | **Bluetooth verification** before removing "experimental" (scan filter byte, command table, FX30 behaviour); consider Companion Device Manager for pairing (no location permission, A4) | G9 | BLE capture/testing on the FX30 | Low |
| A8 | **Wi-Fi authentication**: decide after getting Sony's reference (see §6) | G2/G13 | Sony Command Reference or Android-capable SDK | High (crypto, unspecified) |
| A9 | **Lens information display** only after the probe shows what `0x9223` returns with Sony and third-party lenses | G12 | A1 data | Low |

## 4. Diagnostics design (A1)

* Keep the existing report (USB list, capabilities with evidence, properties, log, trace).
* Add a **"Live view" section**: frame width/height (first and last), JPEG bytes (min/avg/max),
  frames received/decoded/dropped, mean and 95th-percentile GetObject time, bytes per second,
  count of `DeviceBusy` replies, and the share of time the session lock was held by polls.
* Add a **"Probe" section** for first-contact data: DeviceInfo operation list, vendor extension
  version, SDIO ext info, the property codes that are present, the options of `0xD26A` and any
  property SCAI cannot name.
* Optionally write the trace to a **file** that survives the session (the in-memory ring buffer
  holds 2,000 entries).
* Keep it privacy-safe: no GPS, no file names beyond sizes.

## 5. Connection modes the app should guide users to (FX30)

| Goal | Camera setting | App behaviour |
|---|---|---|
| Control + photos to phone | USB Connection Mode = **Remote Shooting** (S3a) | Default path. Explain phone/Bluetooth pairing conflicts (S3b) |
| Best picture, no control | USB Connection Mode = **USB Streaming** (S3a/S3d) | Warn that control, network and Bluetooth stop; 720p on USB 2.0 |
| Best picture **with** control | **HDMI → UVC capture device**, control over **Wi-Fi** (S5) | Guided combo (A5); needs Wi-Fi auth solution (A8) or USB control via a second route |
| Card import | USB Connection Mode = **MTP** (S3a) | Existing |
| Shutter/record only | Bluetooth | Existing, experimental |

## 6. The official SDK question

Findings: the SDK is free and its licence allows shipping it inside an app (S1, S1b partial), but
it is built for macOS, Windows 11 and Linux (S1), the Command reference is for "corporate customers"
(S2), and neither page mentions Android. Options:

| Option | Feasibility (evidence) | Verdict |
|---|---|---|
| Use the desktop SDK binaries on Android | Not established. Desktop Linux (glibc) libraries are not Android libraries; USB access differs | Do not assume |
| Ask Sony (regional pro.sony contact / application page, S1) for an Android build or the Command Reference for personal/non-commercial use | Unknown; the application page exists, the policy for individuals is unknown | **Recommended parallel track** — costs nothing |
| Keep the community-documented command set and verify it on the FX30 | Possible now, but legacy-opcode risk (G8) | **Primary track** |
| Reverse engineer Imaging Edge's authenticated Wi-Fi link | Possible technically but Sony's SDK licence forbids reverse engineering the SDK itself (S1b); legal/ethical review needed | Not recommended without legal advice |

## 7. Testing strategy (to avoid repeating the simulator problem)

1. **Trace-based tests:** save real camera traces from A1 as fixtures and replay them against the
   client. Remove assumptions that only the simulator proved.
2. **Keep the simulator** but label its behaviours "SCAI's understanding", and add trace-derived
   behaviours as they are observed.
3. **Hardware checklist per model** recorded in a status table (observed / not observed), shown in
   the app (see A6).

## 8. APK size and variants

* Today: 3.3 MB, no meaningful native code (see the Android report §8). **No ABI splits or bundles
  are needed.**
* If a native library is added: sideload an **arm64-v8a-only APK** (most current phones), and use an
  **Android App Bundle** if publishing to Google Play. Keep the 200 MB target as an upper bound, not a goal.
* Do not add dependencies "for compatibility" that have no evidence behind them.
