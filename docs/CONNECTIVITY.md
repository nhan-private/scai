# Camera connectivity (STEP 2)

Date: 2026-11-30 · Primary camera: **Sony FX30 (ILME-FX30)** · Platform: Android 10–17.

> **Hardware status:** no FX30, Android phone or emulator was available while this was written.
> Everything below is implemented and verified with **protocol-level tests** (scripted USB device,
> simulated Sony PTP/IP camera over real TCP sockets). Nothing has been verified on the FX30 yet.
> The checklist in section 6 is what still requires physical testing.

## 1. What the protocols are and how far they can be trusted

| Protocol | Source | Status in SCAI |
|---|---|---|
| USB Still Image class (PTP over USB bulk, Cancel / Get Device Status requests) | Official standards: PIMA 15740 / ISO 15740, USB Still Image Capture Device Definition 1.0 | Implemented; framing tested against a scripted device |
| PTP/IP (TCP 15740) | Official standard: CIPA DC-005 | Implemented; tested against a simulator |
| Sony PTP vendor extensions ("Remote Shooting"/PC Remote: SDIO connect, GetAllDevicePropData, SetControlDeviceA/B, in-memory capture object, live-view object) | **Not published by Sony.** Documented by libgphoto2 from protocol analysis; Sony's official route is the licensed Camera Remote SDK | Implemented following libgphoto2; **unverified on the FX30** |
| Sony Camera Remote SDK | Official; lists the **ILME-FX30** as supported over USB, wired LAN and Wi-Fi ([Camera Remote Toolkit](https://pro.sony/en_IE/solutions/digital-imaging/sdk)) | **Not used.** Ships for Windows 11, macOS and 64-bit Linux on ARMv8, not Android; requires registration and licence terms. A possible future path (section 7) |
| Sony Camera Remote API (Wi-Fi JSON-RPC) | Official but discontinued; 2013–2018 bodies | Kept for older bodies; **not offered by the FX30** |
| Wi-Fi "Access Authen." (SSH-based) | FX30 Help Guide: on by default; with it Off "communication will be performed without authentication or encryption" | **Not supported** (needs Sony's SDK). SCAI works only with Access Authen. **Off** |
| Creators' App smartphone connection | FX30 firmware 2.00+, Bluetooth pairing then Wi-Fi ([Help Guide](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000887604.html)) | **Not supported** (proprietary, undocumented) |
| Bluetooth remote commander | FX30 officially supports a "Bluetooth compatible remote commander" ([Help Guide](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000884196.html)); the command protocol is **not published** | **Experimental**; uses community-documented commands; unverified |
| USB Streaming (UVC/UAC) | Official: FX30 streams MJPEG/YUV420 video up to 4K 14.99p / 1080p 59.94p and PCM 48 kHz stereo audio ([Help Guide](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000888924.html)) | Implemented through Android's external-camera API (handled in STEP 3/6) |

## 2. FX30 camera settings (from Sony's FX30 Help Guide)

| Goal | FX30 setting |
|---|---|
| **USB remote control + direct transfer** | MENU → Setup → USB → **USB Connection Mode → Remote Shooting** (or "Sel. When Connect" and choose **Remote Shooting** when asked) ([source](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000843988.html)) |
| Where captures are stored | Remote Shoot Setting → **Still Img. Save Dest.**: Destination Only / **Dest.+Camera** (default) / Camera Only ([source](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000886882.html)). SCAI sets "phone + card" on connect; it never discards a file the camera did not keep |
| Which files are sent | Remote Shoot Setting → **Save Image Size** (Original / **2M**, the default) and **RAW+J Save Image** / **RAW+H Save Image** (both / **JPEG Only** or **HEIF Only**, the default / RAW Only). They count only with Dest.+Camera ([defaults](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000888857.html)). Since 0.7.0 SCAI sets both to what the user chose under Settings → Saving to this phone, once per connection and again when that choice changes, and leaves a later change on the camera alone (`SonySaving`). A 2M copy is always labelled as a small copy. NOT VERIFIED on a camera |
| USB card import | USB Connection Mode → **MTP** |
| USB video monitoring | USB Connection Mode → **USB Streaming**. While streaming, the camera disables its network functions, Bluetooth, playback and Picture Profile; over USB 2.0 the output drops to 720p |
| Not used by SCAI | **MassStorage(MSC)**: SCAI does not read the card as a USB drive. Some phones mount it in the system Files app; use MTP for SCAI's verified import |
| **Wi-Fi remote control** | For an access point: MENU → Network → Wi-Fi → **Wi-Fi Connect On** (default Off, firmware 3.00 or later; [source](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1001273516.html)). MENU → Network → Network Option → Access Authen. Settings → **Access Authen. Off** (default On); MENU → Network → Cnct./Remote Sht. → Remote Shoot Function → **Remote Shooting On**, then **Pairing** (first time). Connect the phone to the camera's **Wi-Fi Direct** network (Remote Shoot Function → Wi-Fi Direct Info.) or to the same access point ([source](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000884035.html)) |
| Faster Wi-Fi without an access point | MENU → Network → Wi-Fi → **Wi-Fi Frequency Band → 5GHz** (default 2.4GHz; applies to Wi-Fi Direct; "faster communication speeds and more stable data transfers", [source](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000884195.html)) |
| Camera not seen over USB, or the phone's battery runs down | MENU → Setup → USB → **USB Power Supply Off** (default On: the camera takes power from the device it is connected to, [source](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000868318.html)). Sony's Monitor & Control: "Depending on the cable used", Off "may need to be selected"; one USB-C cable without an adapter; USB 3.2 throughout for high speed ([source](https://helpguide.sony.net/promobile/mc/v1/en/contents/connecting_usb_cable.html), read 2026-12-26) |
| Long sessions over Wi-Fi | MENU → Setup → Power Setting Option → **Power Save Start Time** (default 5 Min). Off "while connected to a computer" and while powered over USB; whether a phone on Wi-Fi counts is NOT VERIFIED ([source](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000868320.html)) |
| Bluetooth remote | MENU → Network → Bluetooth → Bluetooth Function **On**, **Bluetooth Rmt Ctrl On**, then **Pairing** (defaults: both Off; with Rmt Ctrl On the camera does not enter power-saving mode) |
| Limitation | "When the camera and a smartphone are connected, you cannot control the camera from a computer": a Creators' App connection blocks Remote Shooting |

## 3. What each connection can do (FX30, expected)

| | USB Remote Shooting | USB MTP | USB Streaming | Wi-Fi Remote Shooting (auth off) | Bluetooth (experimental) |
|---|---|---|---|---|---|
| Detect camera / model | ✔ USB product string + PTP DeviceInfo | ✔ | ✔ (USB descriptors) | ✔ PTP DeviceInfo (SSDP when advertised) | name only |
| Live view | ✔ (JPEG, low resolution) | ✘ | ✔ (full video, via Android UVC support) | ✔ (JPEG) | ✘ |
| Settings | ✔ | ✘ | ✘ | ✔ | ✘ |
| Shutter / record | ✔ | ✘ | ✘ | ✔ | shutter / record / AF only |
| Photos to phone | ✔ originals | ✔ import | ✘ | ✔ originals | ✘ |
| Movies to phone | ✘ (stays on card) | ✔ import | ✘ | ✘ | ✘ |

Every ✔ is **expected** from the protocol, not verified. At runtime, SCAI only offers what the
camera actually reports (capability detection, STEP 1).

## 4. What STEP 2 implemented

| Requirement | Implementation |
|---|---|
| Detect Sony cameras | USB attach/detach broadcasts plus launch-on-attach (vendor 0x054C). The USB mode is read from interface descriptors: Remote Shooting/MTP, USB Streaming or MSC. Wi-Fi: SSDP (`ScalarWebAPI`, `MtpNullService`), plus a fallback probe of the gateway on ports 8080/10000/15740. Since 0.7.0, when no camera has answered: the addresses near the phone's own on port 15740 (at most 253, private networks only, not while a VPN is on), and the same on the phone's own hotspot. Bluetooth: LE scan filtered on Sony manufacturer data |
| Identify models | The USB product string and PTP DeviceInfo model are matched against `CameraDatabase` (for example `ILME-FX30` → FX30). The list shows the model, VID:PID and USB mode |
| Establish and maintain | `UsbPtpTransport` (rewritten on a testable `UsbPipes` interface) and `PtpIpTransport` (TCP keep-alive added). The Sony session polls properties every 0.7 s; MTP sessions now run a heartbeat even with auto-import off |
| Connection status | Connect tab: state, model, connection type, firmware, signal (Wi-Fi), battery, transfer speed, **time connected**, **reconnect count**; "Connected" badge on the USB device |
| Disconnections | USB detach is handled immediately (no futile retries). Link loss is detected by the poll loop (4 failed polls) or the MTP heartbeat (3) and reported with a reason |
| Reconnection | `ConnectionPolicy`: up to 6 attempts with exponential backoff (1, 2, 4, 8, 8, 8 s), only when it can succeed (not after user disconnect, not with the cable unplugged). A loop ends as soon as the user disconnects or connects something else. Re-plugging the cable reconnects automatically. Since 0.7.0, for Wi-Fi: joining a network ends the wait and the attempts start again from the first; after the sixth attempt SCAI goes on trying the camera's address every 10 s while it is on the screen, up to 60 times (`LOOK_AGAIN_*`), so a camera that was switched off for a new battery comes back without a tap |
| Diagnostics | Each failure gets a title and an explanation naming the **FX30 menu setting** to change (`ConnectionPolicy.diagnose`). The diagnostics report includes the USB interface list, capabilities with evidence, properties and a PTP trace (STEP 1) |
| Permissions | `ConnectionPermissions` gives the runtime permissions per method and Android version (Wi-Fi: NEARBY_WIFI_DEVICES on 13+, nothing before that since 0.7.0; Bluetooth: SCAN/CONNECT on 12+, location on 10–11; USB: none, per-device dialog). USB permission dialogs are de-duplicated: requests within three seconds make one question, later ones ask again (0.7.1) |
| Camera plugged in before SCAI is open | Seen on Android 12 (complete emulator image): with SCAI closed and not yet chosen for this camera, Android shows only a quiet notification, "Đã kết nối với ILME-FX30 / Nhấn để xem tệp". Since 0.7.1 `ConnectionManager.onOpened` goes on with a camera that is already on the cable, once per run and only when it is the only one: it connects, or has Android ask. The question is "Cho phép SCAI truy cập ILME-FX30?" with the box "Luôn mở SCAI khi kết nối ILME-FX30"; ticked, Android opens SCAI at every plug-in and does not ask again |
| Staying connected in the background | `CameraSessionService` (foreground, type connectedDevice). Since 0.7.1 it is started with `startService()` while SCAI is on the screen: `startForegroundService()` lets Android close the app when the notification is not there in time |
| Duplicate connections | `ConnectionPolicy.onConnectRequest`: a request for the camera that is already connected or connecting is ignored. All connects are serialised by a mutex. The attach handler does not start a second connect while one is in progress |
| Communication errors | **USB transport:** the data phase stops at the announced length, unknown-length (≥ 4 GB) objects end at a short packet or ZLP, stale responses from earlier transactions are discarded, events echoed on bulk-in are ignored, and after any failed or timed-out transaction the device is resynchronised with Cancel (0x64) + Get Device Status (0x67) so the next transaction does not read leftover data. All errors are mapped centrally (STEP 1). Since 0.7.1: reads of 32 KB, because Linux sets aside unbroken memory of the size asked for before each read and may refuse more; 512 KB only for files from 1 MB on, repeated with a smaller size after a refusal. A file of 4 GB or more: its size in 64 bits comes from MTP GetObjectPropValue (0x9803, ObjectSize 0xDC04) if the camera lists it |

### Bluetooth decisions
* Bluetooth is a **remote button only** (shutter, record, AF, focus/zoom). The UI states it carries
  no live view, images or settings, and labels it experimental.
* The Wi-Fi-credential "handoff" read over Bluetooth was **disabled**, because Sony does not
  document it for remote commanders. The code is kept, but it is not called.

## 5. Tests (protocol level)

`./gradlew testDebugUnitTest`: **105 tests, all passing.**

| Suite | Covers |
|---|---|
| `UsbPtpTransportTest` (20) | Response without data; data phases of every alignment, incl. exact packet multiples with ZLP; 512 B (USB 2) and 1024 B (SuperSpeed) packets; unknown-length (≥ 4 GB) objects; data-out framing + ZLP; transaction ids and OpenSession reset; stale response discarded; **timeout → Cancel + Get Device Status → next transaction succeeds**; cancelled download resync; busy response passthrough; interrupt-endpoint events; closed transport; small reads for answers, large ones only for large objects, and smaller ones when Android refuses (0.7.1) |
| `ConnectionStabilityTest` (5) | PTP/IP handshake rejected → Access Authen. explanation; camera not listening → "remote shooting not active"; **link drop detected and reported**; **5 connect/disconnect cycles** on one camera; handshake recorded in the protocol trace |
| `ConnectionPolicyTest` (8) | Duplicate prevention; backoff; when to reconnect; USB/Wi-Fi diagnoses with FX30 menu names; permissions per API level; model identification; USB mode labels |
| Existing suites | Sony session simulation, Remote API simulation, capability detection, error mapping, logging, transfer, domain modules, UI rendering |

## 6. Requires physical testing (FX30 + Android phone)

Send the exported diagnostics report (Connect → Info → Export) after each step.

1. **USB Remote Shooting:** plug in; confirm the device shows as FX30 with mode "Remote Shooting or MTP"; connect; check the reported model and firmware. Check the capability evidence (shutter 0xD2C2, movie 0xD2C8, AF area 0xD2DC, focus 0xD2D1) and that properties load. *Verifies:* USB framing on real hardware, the SDIO handshake (and whether the FX30 expects ext-info version 0xC8 or 0x12C), and the vendor code lists.
2. **USB stability:** leave connected 30 min with live view; check reconnect count 0. Then pull the cable, confirm "Camera disconnected" without retries, and re-plug to check automatic reconnection.
3. **Camera sleep / power-off** while connected: reconnect behaviour. Over Wi-Fi: switch the camera off for two minutes with SCAI open, then on again; does SCAI connect by itself, and does the camera ask for confirmation again?
4. **USB MTP:** the mode is detected and the card is listed; with auto-import off, the heartbeat detects unplugging.
5. **USB Streaming:** the device is detected as USB Streaming. Check whether this phone exposes external cameras.
6. **MassStorage(MSC):** the explanation is shown.
7. **Wi-Fi Direct**, Access Authen. Off: pairing prompt on the camera, connection, stability, and range loss and recovery.
8. **Wi-Fi with Access Authen. On** (default): confirm the failure message explains the setting.
9. **Bluetooth:** pair as a remote commander (Bluetooth Rmt Ctrl On); test shutter, record and AF. Record which commands work.
10. **Permissions** on Android 10/11, 12 and 13+: grant/deny flows for Wi-Fi and Bluetooth.
11. **Duplicate prevention:** tap Connect repeatedly; plug in while a connection is in progress.

## 7. Remaining issues

| # | Issue |
|---|---|
| C1 | No hardware verification (section 6). |
| C2 | Wi-Fi with Access Authen. On (FX30 default) is not possible without Sony's Camera Remote SDK. A future option is an Android port of the SDK's Linux ARMv8 build: licence, native-code and USB-access questions would need investigating first. |
| C3 | Whether the FX30 advertises itself over SSDP in Remote Shooting mode is unknown. Manual address and gateway probing cover the case where it does not. |
| C4 | Bluetooth commands are community-documented, not Sony-documented; they are behind the "experimental" label. |
| C5 | The SDIO ext-info request version (0xC8) may need 0x12C on Creators-generation bodies. To be checked from the first FX30 trace. **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| C6 | Remaining lint items from STEP 1: `StateFlow.value` in composition, BOM character in `Lut.kt` (STEP 8). |
| C7 | Only the new short labels were translated to Vietnamese. The new long explanatory texts fall back to English. |
