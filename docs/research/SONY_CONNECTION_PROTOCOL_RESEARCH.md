# Sony connection protocols: what the documentation actually says

Research date: 2026-12-01 · Primary camera: **ILME-FX30** · Source labels: see the
[documentation index](SONY_OFFICIAL_DOCUMENTATION_INDEX.md).

> **Confidence key.** **[Official]** = stated on a Sony page that was read. **[Community]** =
> third-party evidence (libgphoto2, alphawire, sony-alpha-python, freemote). **[Inference]** = my
> reasoning from the above. **[Unverified]** = not established in this session. Nothing here was
> tested on a real camera.

## 1. The four things that are *not* interchangeable

The FX30's Help Guide (S3a) offers five USB Connection Modes: **Sel. When Connect**, **USB
Streaming**, **MassStorage (MSC)**, **MTP** and **Remote Shooting**. They are different devices as
far as the phone is concerned.

| Mode | What the phone sees [Official unless noted] | Live view | Remote control | Settings | Capture & download | Movie files | Notes |
|---|---|---|---|---|---|---|---|
| **Remote Shooting** | PTP-class device with Sony's proprietary extension [Official: S2 "Sony's proprietary extension of the ISO standard PTP"; USB mode described in S3a] | Via Sony's remote protocol (resolution/quality **not documented**) | Yes (S3a: Imaging Edge Desktop (Remote); Creators' App over USB) | Yes (SDK/Command feature) | Yes | Not by this mode as documented in SCAI's research so far [Unverified] | The only mode in which a third-party app can control the camera over USB |
| **MTP** | Media device; stills and movies can be transferred (S3a) | No | No | No | Browse/copy files | Yes | Slot-1 card is the target (S3a) |
| **MassStorage (MSC)** | Removable disk (S3a) | No | No | No | Files | Yes | Android's USB host API does not give an app a generic filesystem; the system Files app may mount it [Inference] |
| **USB Streaming** | Video (+ audio) stream. S5 ties this mode to UVC: "UVC setup: set USB Connection Mode to USB Streaming". Formats MJPEG or YUV420, PCM 48 kHz 16-bit 2 ch (S3d) | **Yes, full video**: 4K 14.99p/12.5p, 1080p 59.94p/50p/29.97p/25p, 720p 29.97p/25p. **USB 2.0 ⇒ 720p only** (S3d) | **No.** "You cannot… while USB Streaming is running: playback, Network functions (Remote Shooting, FTP, smartphone operation, Bluetooth)" (S3d). S5: "For UVC output, remote control is not supported" | No | No | No | Android must expose the camera as a video source |

Consequences that must shape SCAI's design:

1. **Live view with control, over USB, only exists as the PTP remote-protocol live view.** Its
   resolution and frame rate are not published in anything that could be read.
2. **High-quality video monitoring (USB Streaming or HDMI→UVC) cannot be combined with control
   over the same USB cable**, and USB Streaming also switches off Wi-Fi remote functions and
   Bluetooth (S3d).
3. **The only documented way to have both** is Sony's own pattern in Monitor & Control (S5): video
   through **HDMI** (a capture device) with control through **Wi-Fi or USB**: "For HDMI output,
   remote control is supported using Wi-Fi connection or USB connection." A phone with one USB-C
   port can use the port for the capture device and Wi-Fi for control [Inference].

## 2. USB

**What Sony documents [Official].**

* Mode selection is on the camera (S3a). The USB-C port is the connector (S3b).
* Creators' App can use a USB cable: "provides more stable communication than with a Wi-Fi
  connection"; the phone needs a **USB Type-C** terminal; connect "**without using an adapter**";
  for high speed the camera, phone and cable must all comply with **USB 3.2** (S4, CA_usb_connect).
* In Remote Shooting mode on USB, "When the camera and a smartphone are connected, you cannot
  control the camera from a computer" (S3b), so a Bluetooth/Wi-Fi smartphone link on the camera can block
  Remote Shooting. SCAI should check/explain this rather than just fail.
* USB 2.0 vs 3.x matters for **USB Streaming** (720p limit, S3d). Whether it limits PTP live view is
  **unknown**.

**What Sony does not publish.** The USB descriptors of the FX30 per mode, the endpoints, the
operation list and the live-view format. Sony's route is its toolkits (S1/S2), which are built for
desktop operating systems (S1) and, for Command, restricted to "corporate customers" (S2).

**Community evidence for the Remote Shooting protocol [Community, C1].** libgphoto2's header
contains the Sony vendor extension: vendor id `0x00000011`, `SDIO_Connect 0x9201` (comment shows three
phases 1,0,0 / 2,0,0 / 3,0,0), `GetExtDeviceInfo 0x9202`, `GetDevicePropdesc 0x9203`,
`GetDevicePropertyValue 0x9204`, `SetExtDevicePropValue 0x9205`, `GetControlDeviceDesc 0x9206`,
`ControlDevice 0x9207`, `GetAllExtDevicePropInfo 0x9209`, `SDIO_OpenSession 0x9210`,
`GetPartialLargeObject 0x9211`, `SetContentsTransferMode 0x9212`, `GetDisplayStringList 0x9215`,
`GetLensInformation 0x9223`. libgphoto2's recent issue list shows Sony control over USB being used
and debugged on **ILCE-7M4, ZV-E10, ZV-E1 and FX3** (2025–2026). FX3 is the FX30's closest
sibling in Sony's lists, but **no FX30 issue was visible** and the live-view object handle, the
in-memory capture handle and the property table were not part of the portion read.

**Important mismatch to resolve.** The community library sony-alpha-python says the FX30 is "a
camera compatible with Sony's **PTP 3** protocol" (C3), and Sony says "Camera Control **PTP 2**
commands may become unusable on some models from 2027" (S2). Sony does not say which opcodes are
"PTP 2" and which "PTP 3", nor which models are affected. SCAI's implementation follows the
libgphoto2 opcodes above and handles a "protocol 3.00" property layout. **Whether the FX30
accepts that command set unchanged is unverified**; only a protocol trace from a real FX30 can
settle it (see the gap analysis).

**Android side.** USB host mode, attach intent filters, per-device permission, interface claiming
and `bulkTransfer` are all documented (A1). Details in
[ANDROID_INTEGRATION_REQUIREMENTS.md](ANDROID_INTEGRATION_REQUIREMENTS.md).

## 3. Wi-Fi

**Sony documents [Official, S3b, S3c, S4, S5].**

* **Remote Shoot Function** (computer control): MENU → Network → Wi-Fi → Wi-Fi Connect → On, then
  Cnct./Remote Sht. → Remote Shoot Function → Remote Shooting → On. Either the same access point
  or **Wi-Fi Direct** (the camera shows SSID and password).
* Credentials: "Access Authen. Info" is entered in Imaging Edge Desktop (Remote). With
  **[Access Authen.] [Off]**, communication runs "without authentication or encryption via SSH connection" (wording
  as read; it is ambiguous whether "SSH" qualifies the absence or the presence).
* **Smartphone (Creators' App):** pair over Bluetooth, then "The camera and Creators' App are
  automatically connected to Wi-Fi via the Bluetooth function" (S4). There is also "Connect only
  via Wi-Fi" (no pairing) and access-point registration (S4); which cameras support access-point
  registration is on a page that could not be read.
* **Monitor & Control** lists, for FX3/FX3A/FX30/ILCE-1/1M2/9M3, Bluetooth pairing and Wi-Fi Direct
  (camera as access point) as the standard methods, with Wired LAN, USB and HDMI/UVC for a stable
  connection (S5).
* 2.4 GHz Wi-Fi and Bluetooth share a band and may interfere (S3c). If a Wi-Fi connection is
  unstable, switching off the phone's Bluetooth may help (search snippet of S4; not read verbatim).
* Only one thing at a time: a smartphone connection blocks computer control (S3b).

**Authentication [Community, C3 + Official S3b].** The only third-party description of the
authenticated connection is sony-alpha-python: it "is using the SSH authentication method, not the
pairing method as SSH tunneling was far more reliable in my testing", with "the authentication
credentials from said camera". alphawire states "PTPIP backend doesnt support SSL" (C2), which
says nothing about authentication. **The handshake is not documented anywhere that was read.**
Sony's Command page says PTP-IP support was added in 2024.1.0 (S2) but the Command Reference was
not accessible.

**Android side.** A peer-to-peer connection to a camera access point is done with
`WifiNetworkSpecifier` and gives **no internet** (A2); the user must approve it. How SCAI binds its
traffic to that network (`bindProcessToNetwork`) was not documented in the pages read.

## 4. Bluetooth

* **Official:** Bluetooth is used for **pairing** with the smartphone (S3c; FX30 firmware 2.00+
  for Creators' App) and to bring up Wi-Fi automatically (S4). "Up to 2 devices can be connected to
  the camera at the same time using Bluetooth" (S3c). Creators' App pairing must start in the app, not in
  Android's Bluetooth settings (S4). There is a separate **[Bluetooth Rmt Ctrl]** camera menu
  (navigation title seen in S3; the page was not read), and a Sony remote commander (RMT-P1BT) exists
  (search result titles).
* **Does Bluetooth carry live view or full control?** Sony's pages that were read describe Bluetooth
  as the *link used to start Wi-Fi*; live view and transfers are explicitly over Wi-Fi (S4, "shooting
  screen (live view)… connected by Wi-Fi via the Bluetooth function"). **No Sony page that was read
  says Bluetooth carries live view, settings or images.** Treat Bluetooth as **pairing + a small
  remote**.
* **Community [C4]:** a reverse-engineered GATT service `8000FF00-FF00-FFFF-FFFF-FFFFFFFFFFFF`
  with `FF01` (commands) and `FF02` (replies), Sony manufacturer id `0x012D`, shutter command
  sequence "Half down → Fully down → Half up → Fully up" or the camera "will be stuck in an
  inoperable state", record and zoom commands. Command tables disagree between forks
  (a search snippet reported a different mapping in one fork). The author tested an **α7 III**
  only. **FX30 is not mentioned.**

## 5. The protocol and SDK layers Sony offers

| Layer | What it is | Platforms | Access | Relevance to SCAI |
|---|---|---|---|---|
| **Camera Remote SDK** (S1) | High-level C++ SDK ("a high-level command system with dedicated API") covering USB, wired LAN and Wi-Fi; FX30 listed | macOS, Windows 11, Linux (x86-64, ARMv8, ARMv7). **No Android/iOS mentioned** | Application via regional pro.sony pages; "free of charge"; licence allows distributing the library inside an app (S1b, partial read) | The only documented way to the authenticated Wi-Fi link and to model-specific command tables, **but no Android build** |
| **Camera Remote Command** (S2) | The PTP-based command set the SDK sits on; PTP and PTP-IP | Not stated | "Only available for corporate customers" | Would document the exact opcodes. A personal project may not qualify (unverified) |
| **Camera Remote API** (legacy) (S8) | Wi-Fi JSON-over-HTTP for 2013–~2018 bodies; Android/iOS | Android, iOS | Closed; "support will be terminated" (search snippet) | Not offered by FX30-generation bodies (unverified); SCAI keeps it only for older bodies |
| **Sony apps** | Creators' App (S4), Monitor & Control (S5), Imaging Edge (S6) | Android/iOS/desktop | Public apps | Their protocols are not public. Their documented *behaviour* is the benchmark |

## 6. Most reliable method for the FX30 (evidence-based ranking)

"Most reliable" here means *best supported by Sony's own documentation*. It is not a promise that
SCAI works.

| Rank | Goal | Method | Why | Open risks |
|---|---|---|---|---|
| 1 | Control + shutter + settings + originals to the phone | **USB-C cable, USB Connection Mode = Remote Shooting** | Sony says USB is more stable than Wi-Fi (S4); no authentication step; no network handling; the SDK/Command list USB for the toolkit (S1/S2) | FX30 protocol generation (PTP 2 vs 3) vs SCAI's opcodes; cable/USB-3 requirement (S4) |
| 2 | Best picture for monitoring | **HDMI → UVC capture device** (control by Wi-Fi) or **USB Streaming** (no control) | Documented video formats up to 1080p60 (S3d); Monitor & Control uses the HDMI route with remote control (S5) | USB Streaming disables control and Bluetooth (S3d); a UVC phone/device must support external cameras (Android doc not read) |
| 3 | Wireless control | **Wi-Fi Remote Shoot Function** | Documented (S3b) | Access Authen. (SSH) handshake undocumented; works only with it Off in SCAI; Bluetooth interference (S3c) |
| 4 | Shutter / record only | **Bluetooth remote** | Camera menu exists (S3) | Protocol unofficial; FX30 not among tested cameras (C4) |
| — | Official Android SDK | None | S1/S2 do not offer Android | Ask Sony whether an Android build exists |

## 7. Evidence that would settle the open questions

| Question | Evidence needed |
|---|---|
| Does the FX30 accept SCAI's opcodes/handshake? | SCAI's own protocol trace + diagnostics export from an FX30 in Remote Shooting mode (the app already records this) |
| What is the PTP live-view size/format/fps? | Same trace: JPEG dimensions, bytes per frame, time per GetObject, USB max packet size (512 = USB 2.0 high speed, 1024 = SuperSpeed) |
| Does Wi-Fi need the SSH handshake? | Sony's Command Reference (apply via pro.sony) or a packet capture of Imaging Edge Desktop |
| Which BLE codes does the FX30 accept? | A BLE log from the FX30 with a real remote commander, or testing on the camera |
| Is "PTP 2" going away for the FX30? | Sony's Command Reference / README |
