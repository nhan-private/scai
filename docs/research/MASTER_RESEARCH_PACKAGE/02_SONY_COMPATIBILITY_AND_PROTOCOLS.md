# 02 · Sony compatibility and protocols

Detail: [SONY_CONNECTION_PROTOCOL_RESEARCH](../SONY_CONNECTION_PROTOCOL_RESEARCH.md), [SONY_CAMERA_COMPATIBILITY_MATRIX](../SONY_CAMERA_COMPATIBILITY_MATRIX.md), [VALIDATION_REPORT](../VALIDATION_REPORT.md), [SONY_OFFICIAL_DOCUMENTATION_INDEX](../SONY_OFFICIAL_DOCUMENTATION_INDEX.md), [liveview/SONY_MULTI_CAMERA_PROTOCOL_MATRIX](../../liveview/SONY_MULTI_CAMERA_PROTOCOL_MATRIX.md), [COMPATIBILITY](../../COMPATIBILITY.md).
Research dates: 2026-12-01 (ecosystem, validation) and 2026-12-05 (live view). **No camera has been tested with SCAI.**

## 1. Key Sony sources (read)

| ID | Source | URL |
|---|---|---|
| S1 | Camera Remote SDK, Ver. 2.02.00 (2026-06-10). Lists ILME-FX30. OS: macOS, Windows 11, Linux; **no Android** | https://support.d-imaging.sony.co.jp/app/sdk/en/index.html |
| S2 | Camera Remote Command (PTP reference). Corporate customers only. PTP-IP since 2024.1.0. Warns "Camera Control PTP 2 commands may become unusable on some models from 2027" | https://support.d-imaging.sony.co.jp/app/cameraremotecommand/en/index.html |
| S3 | ILME-FX30 Help Guide (2220) | https://helpguide.sony.net/ilc/2220/v1/en/ |
| S3a | USB Connection Mode | …/contents/TP1000843988.html |
| S3b | Remote Shoot Function | …/contents/TP1000884035.html |
| S3c | Smartphone connection / pairing | …/contents/TP1000887604.html |
| S3d | USB Streaming | …/contents/TP1000888924.html |
| S4 | Creators' App Help Guide | https://helpguide.sony.net/di-app/ca/v1/en/ |
| S5 | Monitor & Control (lists FX30) | https://helpguide.sony.net/promobile/mc/v1/en/ |
| S6 | Imaging Edge supported devices | https://support.d-imaging.sony.co.jp/app/imagingedge/l/devices/ |
| S7 | Sony press release, Camera Remote SDK (2020): snippet only | https://sony.mediaroom.com/2020-02-12-Sony-Electronics-Announces-New-Camera-Software-Development-Kit-for-Third-party-Developers-and-Integrators |
| S8 | Legacy Camera Remote API | https://developer.sony.com/camera-remote-api (**blocked**: snippets only) |
| S9 | Sony press: PTP remote control (EU) / SDK updates (pro.sony): HTTP 403, snippets only | https://www.sony.eu/presscentre/sony-enables-remote-control-of-a-wide-camera-range-through-iso-ptp-protocol-through-proprietary-extension |
| S10 | Help Guides, "Remote Shoot Function" pages (other bodies): snippet | e.g. https://helpguide.sony.net/ilc/2380/v1/en/contents/0903_pc_remote_function.html |

Licence agreements S1b and S2b were read in part. They forbid reverse engineering (affects risk K3 in 08).

**Community sources (OBSERVED; not Sony documentation):**

| ID | Source | Finding |
|---|---|---|
| C1 | libgphoto2 `ptp.h`: https://raw.githubusercontent.com/gphoto/libgphoto2/master/camlibs/ptp2/ptp.h | Sony vendor id 0x11; SDIO ops 0x9201–0x9209; 0x9223 GetLensInformation. Only the first 39.9 k of 240.9 k characters were read verbatim |
| C1b | libgphoto2 issues | Active Sony issues on ILCE-7M4, ZV-E10, ZV-E1, FX3 (2025–26); no FX30 issue on page 1 |
| C2 | https://github.com/watsonmw/alphawire | C library, USB + TCP/IP, live view, "PTPIP backend doesnt support SSL" |
| C3 | https://github.com/jakkuh/sony-alpha-python | PTP-IP "using the SSH authentication method"; calls the FX30 and A6700 "PTP 3" cameras |
| C4 | https://github.com/coral/freemote | BLE remote: service `8000FF00-…`, FF01/FF02, company id 0x012D; tried on A7 III only |
| C6, C7, C9, C10 | see [03 §5](03_LIVE_VIEW_PERFORMANCE_RESEARCH.md#5-third-party-reference-points-observed-unless-tagged) | Live-view rates |
| C8 | Stack Overflow mirror (Remote API live-view size) | Size "varies depending on the camera models"; some change quality instead (snippet: UNVERIFIED) |

## 2. FX30 facts (OFFICIAL unless tagged)

| # | Fact | Source |
|---|---|---|
| V1 | USB Connection Mode: Sel. When Connect / USB Streaming / MSC / MTP / Remote Shooting. **These are different USB devices**; they cannot be used interchangeably | S3a |
| V2 | Remote Shooting controls the camera from a computer; Creators' App also uses USB | S3a, S4 |
| V3 | MTP targets the slot-1 card (stated under MTP only: partly confirmed) | S3a |
| V4 | **A connected smartphone blocks control from a computer** | S3b |
| V5 | USB remote uses the USB-C terminal | S3b |
| V6 | **Access Authen. = SSH-based encryption with user credentials** | S3 (Access Authen. Settings) |
| V7 | "Access Authen. On by default": **NOT confirmed** (the defaults page was not read) | UNVERIFIED |
| V8 | With Access Authen. Off over an access point, the camera must be **paired** with the computer | S3 |
| V9 | USB Streaming: 4K 14.99p/12.5p; 1080p 59.94/50/29.97/25p; 720p 29.97/25p. MJPEG or YUV420 (720p MJPEG only); PCM 48 kHz | S3d |
| V10 | **USB 2.0 forces 720p 29.97/25p** streaming | S3d |
| V11 | During USB Streaming: no playback, no network functions, no Bluetooth | S3d |
| V12 | Creators' App needs firmware ≥ 2.00 (stated on the pairing page: partly confirmed) | S3c |
| V13 | Up to 2 Bluetooth devices at once | S3c |
| V14 | **USB-C is SuperSpeed 10 Gbps (USB 3.2)**, with USB PD | FX30 specifications |
| V15 | Remote Shoot Setting: Still Img. Save Dest. (Destination Only / Dest.+Camera / Camera Only), Save Image Size (Original/2M), RAW+J / RAW+H | S3 |
| V16 | One Bluetooth remote commander at a time; power saving unavailable while Bluetooth Rmt Ctrl is On | S3 |
| V17 | Remote SDK lists FX30; desktop only | S1 |
| V18 | Command: PTP 2 warning; corporate only; lists FX30; PTP-IP; "live view not supported on some models" | S2 |
| V19 | Monitor & Control: **HDMI output allows remote control over Wi-Fi/USB; UVC does not** | S5 |
| V20 | Creators' App over USB is "more stable", needs no adapter, USB 3.2 | S4 CA_usb_connect |
| V21 | Body and lens firmware are visible at MENU → Setup → Version | S3 |

## 3. Connection routes

| Route | Live view | Control | Tag | SCAI status (VERIFIED = code) |
|---|---|---|---|---|
| USB **Remote Shooting** (Sony PTP extension, "PC Remote") | PTP pull of object 0xFFFFC002. **Size and rate not published** | Yes | OFFICIAL (mode) / OBSERVED (opcodes from libgphoto2) | Implemented (`SonyPtpCamera`). Primary route |
| USB **MTP** | No | No | OFFICIAL | Implemented (`PtpCardSession`). Browse/import incl. movies |
| USB **MSC** | No | No | OFFICIAL | Not used (Android gives apps no generic filesystem access: INFERRED) |
| USB **Streaming** (UVC) | Full video (V9/V10) | **None** | OFFICIAL | `ExternalVideoSource` via Camera2 EXTERNAL; untested |
| **HDMI → UVC capture** + Wi-Fi/USB control | Capture-device rate | Yes, via the other link | OFFICIAL (S5) | Separate source; combined mode not guided |
| Wi-Fi **PTP/IP** (TCP 15740) | PTP pull | Yes | OFFICIAL (route) | Plain PTP/IP only: **fails if Access Authen. is On** (SSH not implemented) |
| Wi-Fi **legacy Remote API** (JSON-RPC + HTTP push) | Push stream | Partial | UNVERIFIED (S8 snippets) / OBSERVED (C7: a6000 ~25 fps) | Implemented (`RemoteApiCamera`); 2013–2016 bodies |
| **Bluetooth LE** remote | No | Shutter/record only | OBSERVED (freemote C4; FX30 not listed) | `SonyBleRemote`; untested |

**Ranking for the FX30 (by documentation, not a promise):**
1. USB-C Remote Shooting for control, capture and originals.
2. HDMI→UVC with Wi-Fi control, or USB Streaming (no control), for picture quality.
3. Wi-Fi Remote Shoot.
4. Bluetooth for shutter/record only.

There is no Android SDK.

## 4. SCAI's Sony PTP usage (VERIFIED in code; opcode meanings OBSERVED from libgphoto2, not Sony docs)

| Item | Value |
|---|---|
| SDIO handshake | `SonySdioConnect` 0x9201 (phases 1–3, phase 3 retried 10×). `GetSdioExtDeviceInfo` 0x9202 sent with **0xC8 (200)** for every camera (`SonyPtpCamera.kt:118`) **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| Settings | `SetControlDeviceA` 0x9205 (property set), `SetControlDeviceB` 0x9207 (buttons), `GetAllDevicePropData` 0x9209 (property table) |
| Live view | GetObject 0xFFFFC002 (no GetObjectInfo); in-memory capture object 0xFFFFC001; 0xD215 ObjectInMemory |
| Properties | 0xD221 LV status, 0xD26A LV quality (both read-only), 0xD21D movie state (values learned at runtime), 0xD2C8 movie button (2 = on, 1 = off), 0xD2C1/0xD2C2 half/full press, 0xD2DC touch AF (640×480 grid), 0xD2D1 MF drive |
| Not used | GetLensInformation 0x9223 (in libgphoto2 header; layout unknown) |

## 5. Model families (detail: matrix)

| Generation (SCAI `CameraDatabase`, itself hand-written: G10) | Bodies | Routes | SDIO level |
|---|---|---|---|
| Legacy (5) | early compacts | MTP only | – |
| Remote API era 2013–2016 (39) | a6000, a5100, NEX-6/5T, QX, RX100 III/IV | Remote API Wi-Fi; some USB PC Remote | Remote API 1.x |
| PC Remote era 2016–2020 (19) | a7 III, a7R III, a9, a6300–a6600, RX100 VI/VII | USB PTP pull | ~200 ("PTP 2"): UNVERIFIED (C3/C6) |
| Creators' era 2020+ (19) | **FX30**, FX3, a7 IV, a7S III, a1, ZV-E10/E1, a6700, a7C II | USB PTP, PTP-IP + SSH, USB Streaming, HDMI | "PTP 3" (300) for FX30: UNVERIFIED (C3) |

- **OFFICIAL:** FX30, FX3, FX3A and FX2 appear together in S1 and S5.
- **INFERRED:** FX3/FX3A/FX2 are the most plausible next models.
- Only the **FX30 row** is backed by its own Help Guide. Other rows rest on toolkit/app model lists. Per-model function tables are gated to registered SDK applicants.

## 6. Contradictions and corrections (protocol-related)

| Item | Older statement | Current evidence |
|---|---|---|
| Access Authen. | "Needs Sony SDK" ([KNOWN_LIMITATIONS](../../KNOWN_LIMITATIONS.md), [CONNECTIVITY](../../CONNECTIVITY.md) C2) | It is SSH (V6). The SDK is one route, but SSH itself is the requirement |
| Access Authen. default | "On by default" ([CONNECTIVITY](../../CONNECTIVITY.md)) | Not confirmed (V7) |
| Remote API era | "2013–2018" ([AUDIT_STEP0](../../AUDIT_STEP0.md)) | 2013–2016 in `CameraDatabase` and later docs. Not resolvable without S8 |
| Live-view size | "~VGA–XGA" ([KNOWN_LIMITATIONS](../../KNOWN_LIMITATIONS.md)) | Unsourced (F7). a6300 is 1024×680 (C6); FX30 unknown |
| Model table cells "✔" | Shown as expected capabilities in the app | Unverified (G11) |
