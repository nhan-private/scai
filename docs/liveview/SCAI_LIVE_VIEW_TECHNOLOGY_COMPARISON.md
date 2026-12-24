# Sony live-view technologies compared (for an Android app)

Labels and source IDs: see [README.md](README.md). Nothing here was tested on a camera.

## Summary table

| Technology | What the phone receives | Remote control at the same time | Documented fps / resolution | Observed fps (third party) | Android route | Usable by SCAI today |
|---|---|---|---|---|---|---|
| 1. Camera Remote API (legacy, Wi-Fi JSON-RPC) | Push stream of JPEG packets over HTTP | Yes (JSON-RPC) | Not available to us (docs unreachable, S8); size "varies by model" [SNIP C8] | ~25 fps a6000 [COMM C7] | Plain HTTP; works on any Android | **Yes** (`RemoteApiCamera`) |
| 2. Camera Remote SDK (C++ library) | Library calls (live view included in features) | Yes | Not published in pages read | – | **No Android build**; macOS, Windows, Linux x86/ARM only [OFF S1] | **No** |
| 3. Camera Remote Command (Sony PTP extension reference) | PTP over USB / PTP-IP | Yes | Not published in pages read | – | Any PTP stack (it is a protocol spec) | Protocol is what SCAI speaks, but the **reference is corporate-only** [OFF S2/V18] |
| 4. PC Remote / USB Remote Shooting (PTP pull, object 0xFFFFC002) | One JPEG per GetObject request | Yes | **Not published** (V-report) | a6300 10–15 fps, Imaging Edge ~10 fps, camera floor ~85–90 ms [COMM C6]; A7S ~10 Hz [SNIP C10] | USB host API (A1, A10/A11) | **Yes** (`SonyPtpCamera` USB) |
| 4b. Same over Wi-Fi (PTP/IP, TCP 15740) | Same pull | Yes | Not published | – | Sockets | **Partly**: SCAI has no Access Authen. (SSH) support (V6) |
| 4c. "SDIO monitoring push stream" | Pushed H.264/MJPEG/JPEG, up to 30 fps, possibly encrypted | Presumably | **No public documentation** | Claimed for Monitor+ [COMM C6, inferred from binary strings] | Unknown | **No** ([HYP]) |
| 5. USB Streaming (UVC/UAC) | Video stream (MJPEG or YUV420) + audio | **No**: network/Bluetooth and Remote Shooting off [OFF S3d/V11]; Sony: "For UVC output, remote control is not supported" [OFF S5/V19] | 4K 14.99p/12.5p; 1080p 59.94/50/29.97/25p; 720p 29.97/25p; **USB 2.0 → 720p only** [OFF S3d/V9/V10] | – | Camera2 EXTERNAL (API 28+) **only if the phone maker enabled it**; AOSP calls it for lightweight use [OFF A9] | **Partly** (`ExternalVideoSource`, Camera2 only; untested with a Sony body) |
| 6. Wi-Fi live view | = 1 (older bodies) or 4b (PTP/IP, newer bodies) | – | – | – | – | see 1 / 4b |
| 7. HDMI → UVC capture device | Video from the capture device | **Yes**, control over Wi-Fi or USB [OFF S5/V19] | Depends on capture device and camera HDMI output (FX30 output modes not read) | – | Same Camera2 EXTERNAL constraint as 5 [OFF A9] | **Partly** (same `ExternalVideoSource`) |

## 1. Camera Remote API (legacy)

* **Models:** 2013–2016 era bodies (QX, AS Action Cams, NEX/early Alpha, a6000…). The official list is on
  developer.sony.com, **unreachable** (S8); SCAI's `CameraDatabase` lists 39 "Remote API era" entries, all
  declared, none tested.
* **Connection:** camera's own Wi-Fi AP, SSDP discovery, JSON-RPC (C7 describes the same flow).
* **Live view:** `startLiveview` / `startLiveviewWithSize` returns a URL; packets with a common header and
  a 128-byte payload header (SCAI's `LiveviewStreamParser`). **Size** semantics differ by model; some change
  quality instead of size; not all honour the call [SNIP C8].
* **FPS:** no official number readable. Third party: **~25 fps, ~5 ms frame age on an a6000** [COMM C7].
* **Control:** shutter, settings, zoom, movie; no manual focus drive (SCAI code).
* **Android:** works (plain HTTP over a `WifiNetworkSpecifier` network, A2).
* **Limits:** legacy; Sony stated support would end [SNIP S8]; not on Creators'-era bodies.

## 2. Camera Remote SDK

* **Models:** current list includes **ILME-FX30** [OFF S1].
* **Interfaces:** USB, Wired LAN, Wi-Fi [OFF S1].
* **Live view:** listed as a feature ("live view monitoring") [SNIP S7]; frame size/rate not in pages read.
* **Android:** **not supported**. Hosts are macOS, Windows 11 (x86), Linux x86-64 / ARMv8 / ARMv7 [OFF S1].
  Running the Linux ARM64 build on Android (bionic, app sandbox, USB via `UsbManager` instead of libusb
  device nodes) is **untested and not supported** [HYP]; the licence also forbids reverse engineering [OFF S1b].
* **Verdict:** a reference for what Sony's desktop apps can do, not a path for an APK.

## 3. Camera Remote Command (PTP reference)

* "Sony's proprietary extension of the ISO standard PTP"; PTP over USB and **PTP-IP since 2024.1.0**;
  FX30 listed; "Only supports the latest firmware version"; "**Camera Control PTP 2 commands may become
  unusable on some models from 2027**"; "**only available for corporate customers**" [OFF S2/V18].
  Live view "not supported" on some models [SNIP, earlier search].
* **Relevance:** this is the document that would define live-view frame acquisition and any monitoring
  stream for an Android PTP client. SCAI cannot read it (corporate-only) and builds on libgphoto2-derived
  knowledge (C1).

## 4. PC Remote / USB Remote Shooting (what SCAI uses)

* **Models:** PC Remote and Creators' eras; FX30 via USB Connection Mode = Remote Shooting [OFF S3a].
* **Mechanism:** pull. Host sends GetObject(0xFFFFC002); camera returns one JPEG (C1, C6). Sony's own
  Imaging Edge sends **GetObjectInfo + GetObject per frame** after SDIO connect and ten 0x9209 readiness
  polls [COMM C6, from a USB capture]. **SCAI sends GetObject only** (`SonyPtpCamera.kt:560`).
* **Frame size:** a6300 1024×680, 105–132 KB [COMM C6]. FX30 unknown.
* **FPS:** camera-paced, ~10–15 fps on a6300, Imaging Edge ~10 fps, camera floor ~85–90 ms;
  dark scenes with long exposures lower it [COMM C6]; A7S ~10 Hz [SNIP C10]. Continuous shooting lengthens
  the live-view update interval [SNIP S10]. **No official number exists in anything read.**
* **USB cost:** 2–8 ms per transfer on a6300 [COMM C6]; SCAI transport software 0.14 ms/frame [MEAS M2].
* **Android:** USB host API, synchronous `bulkTransfer` or async `UsbRequest`; no 16 KB limit from API 28
  [OFF A10/A11]; SCAI minSdk 29.
* **SCAI fit:** SCAI's ~4 fps is **below** the 10–15 fps that third parties observe on comparable bodies
  [COMM C6, C10], so part of the gap is likely on SCAI's side ([HYP]; candidates in
  [TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS.md](TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS.md)).

### 4c. SDIO monitoring push stream ([HYP])

C6 reports strings in the Monitor+ Android binary naming `SDIO_Start`, `SDIO_ControlMonitoring`, a
`deliveryId`, codecs H264/MJPEG/JPEG, `FrameRate_30_00`, resolutions up to 4K, and AES-128/256 CBC/CTR
ciphers, and says these opcodes are "not published in the public Camera Remote Command SDK or any
open-source project". **This is an inference from binary strings, not documentation.** It is the only
lead we have on how a PC-Remote client could exceed the pull rate. SCAI will not implement it without
official documentation (licence: no reverse engineering, S1b/S2b).

## 5. USB Streaming (UVC)

* **Models:** FX30 (firmware-dependent) and other Creators'-era bodies [OFF S3d].
* **Formats:** 4K 14.99p/12.5p; 1080p 59.94/50/29.97/25p; 720p 29.97/25p (720p MJPEG only); MJPEG or
  YUV420; PCM 48 kHz stereo; USB 2.0 forces 720p [OFF S3d/V9/V10].
* **Control:** **none from SCAI**; Remote Shooting, Wi-Fi, Bluetooth disabled [OFF V11/V19].
* **Android:** Camera2 EXTERNAL (API 28+) if the device implements it; AOSP: "lightweight use cases",
  "isn't designed to support … high-resolution and high-speed streaming" [OFF A9]. Whether a given phone
  exposes UVC through Camera2 is **device-specific** and unknown per phone. A user-space UVC driver over
  `UsbManager` (no Camera2) is possible in principle but **not researched** here [HYP].

## 6. Wi-Fi live view

Not a separate technology: older bodies use Remote API (1); newer bodies use PTP-IP (4b) with
Access Authen. (SSH, V6) or pairing (V8). Bandwidth unknown; PTP pull over Wi-Fi pays a network round trip per
frame ([EST], M2 link model: 119 KB at 5 MB/s ≈ 25 ms per frame before camera time).

## 7. HDMI → UVC capture

* Sony's Monitor & Control (FX30 listed) uses **HDMI/UVC for picture with control over Wi-Fi or USB**;
  "For UVC output, remote control is not supported" (i.e. USB Streaming) [OFF S5/V19].
* Rate/resolution: set by the capture device and the camera's HDMI output (FX30 HDMI page not read).
* Android: same Camera2 EXTERNAL constraint as 5 [OFF A9]; C7 uses this path on Android OTG [COMM].
* Cost: one extra device (capture dongle) and cable, and the phone's single USB-C port is then occupied:
  **control must go over Wi-Fi** unless a USB hub with both devices works on that phone ([HYP], untested).

## Not interchangeable

Picture paths and control paths are different devices on the camera's USB port (S3a): Remote Shooting
gives control + pull live view; USB Streaming gives video and no control; HDMI gives video only. Only
HDMI-plus-Wi-Fi (or HDMI-plus-USB with two ports) yields high-rate video **and** control [OFF S5].
