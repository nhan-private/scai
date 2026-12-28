# Validation of the research findings (2026-12-01)

Method: every key Sony claim was **re-fetched independently** (fresh reads, verbatim quotes) and
ten FX30 Help Guide pages that had not been read before were added. Every code claim in the gap
analysis was re-checked against the source at commit `0bdc09a`. **No source code was changed.**

## 1. Sony documentation: claim-by-claim verdicts

| # | Claim in the research | Verdict | Verbatim evidence (URL) |
|---|---|---|---|
| V1 | FX30 USB Connection Mode options are Sel. When Connect / USB Streaming / MSC / MTP / Remote Shooting | **Confirmed** | "[Live Stream(USB Streaming)], [Image Transfer (MSC)], [Image Transfer (MTP)], or [Remote Shooting]" — helpguide.sony.net/ilc/2220/v1/en/contents/TP1000843988.html |
| V2 | Remote Shooting mode controls the camera from a computer; Creators' App also uses USB | **Confirmed** | "Uses Imaging Edge Desktop (Remote) to control the product from a computer…"; "You can also use Creators' App to shoot images remotely and transfer images to your smartphone via a USB connection." (same page) |
| V3 | MTP/MSC target the slot-1 card | **Partly** | "The memory card in memory card slot 1 is the connection target." appears under the MTP entry only |
| V4 | A smartphone connection blocks computer control | **Confirmed** | "When the camera and a smartphone are connected, you cannot control the camera from a computer." + "Make sure that the camera is not connected to a smartphone beforehand." — …/TP1000884035.html |
| V5 | USB remote shooting uses the camera's USB-C terminal | **Confirmed** | "Connect the USB Type-C terminal on the camera to the computer with the USB cable (supplied)." (same page) |
| V6 | Access Authen. is SSH-based encryption with credentials | **Confirmed (new, stronger than before)** | Access Authen. Settings: "Encrypts communications between the camera and device during remote shooting or image transfer" (firmware 2.00+); With Off "communication is performed without SSH connection authentication or encryption, so the content may be intercepted"; username/password "are automatically generated and set when the camera is purchased"; Access Authen. Info shows "the username, password, MAC address, and fingerprint" — …/TP1001106326.html, …/TP1001106325.html |
| V7 | **Access Authen. is On by default** (stated in SCAI's CONNECTIVITY.md) | **Not confirmed** at the time; **confirmed on 2026-12-25** | The FX30 "List of default setting values" ([TP1000888857](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000888857.html)) gives Access Authen. On. It also gives Wi-Fi Connect Off, Remote Shooting Off, Save Image Size 2M and RAW+J Save Image JPEG Only |
| V8 | With Access Authen. Off over an access point, the camera must be **paired** with the computer | **Confirmed (new)** | "When connecting via a Wi-Fi access point without using the [Access Authen.] function, pair the camera with the computer." — …/TP1000884035.html |
| V9 | USB Streaming outputs and formats | **Confirmed** | "[4K(2160p)14.99p]/[4K(2160p)12.5p]/[HD(1080p)59.94p]/…/[HD(720p) 25p]"; "Video format: MJPEG* or YUV420"; HD (720p) is MJPEG only — …/TP1000888924.html |
| V10 | USB 2.0 forces 720p streaming | **Confirmed** | "When you connect the camera to a device using the USB 2.0 standard, the resolution and frame rate… become set to HD(720p)29.97p/HD (720p) 25p." |
| V11 | During USB Streaming: no playback, no network functions, no Bluetooth | **Confirmed** | "Network functions (Remote Shooting, FTP transfer, remote operation from a smartphone, Bluetooth function, etc.)"; Picture Profile and Power Save Start Time are also disabled |
| V12 | Creators' App needs camera firmware 2.00+ | **Partly** | "This function can be used when the camera's system software (firmware) is Ver.2.00 or later." The page is about smartphone pairing; it does not name Creators' App in that sentence — …/TP1000887604.html |
| V13 | Up to 2 Bluetooth devices at once | **Confirmed** | "Up to 2 devices can be connected to the camera at the same time using Bluetooth communication." |
| V14 | **FX30 USB-C is SuperSpeed** | **Confirmed (new)** | Specifications: USB Type-C terminal "SuperSpeed USB 10 Gbps (USB 3.2)", "Compatible with USB Power Delivery"; separately a "Multi/Micro USB Terminal: Hi-Speed USB (USB 2.0)" is listed — …/TP1000888850.html. Also: "Use a SuperSpeed USB 10Gbps (USB 3.2)-compatible computer and the USB cable (supplied) for higher-speed communications." — …/TP1000843973.html |
| V15 | Remote Shoot Setting (save destination etc.) | **Confirmed (new)** | Still Img. Save Dest. [Destination Only]/[Dest.+Camera]/[Camera Only]; Save Image Size [Original]/[2M]; RAW+J / RAW+H Save Image; no release with Dest.+Camera/Camera Only and no card; "While a still image is being played back on the camera, you cannot perform remote shooting." — …/TP1000886882.html |
| V16 | Bluetooth remote commander | **Confirmed (new)** | "Only one Bluetooth remote commander can be connected to the camera at a time."; power-saving mode is unavailable while [Bluetooth Rmt Ctrl] is On; "The Bluetooth connection is only active while you are operating the camera using the Bluetooth remote commander." No protocol and no named models — …/TP1000884196.html |
| V17 | Camera Remote SDK lists ILME-FX30; desktop OS only; no Android | **Confirmed** | FX30 in "Supported device"; OS list macOS/Windows 11 (Intel/AMD only)/Linux ARMv8, ARMv7, x86-64; **the word "Android" does not appear on the page**; latest "Ver. 2.02.00" (2026-Jun-10) — support.d-imaging.sony.co.jp/app/sdk/en/index.html |
| V18 | Camera Remote Command: PTP 2 warning, corporate-only, FX30, PTP-IP, live view not on some models | **Confirmed** | "Camera Control PTP 2 commands may become unusable on some models from 2027, so their use is not recommended. For details, refer to the supplied README file."; "Camera Remote Command is only available for corporate customers."; FX30 listed; "Added support for control via IP connection (PTP-IP)."; "…on some models live view monitoring, are not supported." — …/cameraremotecommand/en/index.html |
| V19 | Monitor & Control: HDMI output allows remote control; UVC does not; page covers FX30 | **Confirmed** | "For HDMI output, remote control is supported using Wi-Fi connection or USB connection." / "For UVC output, remote control is not supported." Title includes ILME-FX30 — helpguide.sony.net/promobile/mc/v1/en/contents/connecting_hdmi_uvc.html |
| V20 | Creators' App USB: more stable, no adapter, USB 3.2 | **Confirmed** | All three sentences verbatim — helpguide.sony.net/di-app/ca/v1/en/contents/CA_usb_connect.html |
| V21 | Firmware version is visible on the camera | **Confirmed (new)** | MENU → Setup → Setup Option → Version: shows body and lens firmware; online check from Ver.5.00 — …/TP1000887636.html |

## 2. Corrections to the earlier research and to SCAI's docs

| Earlier statement | Correction |
|---|---|
| "Wi-Fi Access Authen. is on by default" (SCAI CONNECTIVITY.md) | **Unconfirmed.** Sony says credentials are generated at purchase; the default On/Off value was not found |
| "The 'Off' wording is ambiguous about SSH" (my research) | **Resolved**: Access Authen. *is* SSH-based authentication + encryption (V6) |
| "Creators' App needs firmware 2.00+" | **Partly**: the 2.00 requirement is stated for smartphone pairing (V12) |
| "USB speed of the FX30 is unknown" | **Resolved**: the USB-C terminal is SuperSpeed USB 10 Gbps (V14). Sony also lists a Hi-Speed (USB 2.0) Multi/Micro USB terminal on the same page; **which physical port the user is plugged into matters** |
| "MTP/MSC use slot 1" | Partly: stated under MTP only (V3) |
| Remote live view is "~VGA–XGA" (several SCAI docs) | **Still unsourced**; nothing in Sony's pages gives the PTP live-view size |
| The PTP opcodes SCAI uses are "PTP 2" or "PTP 3" | **Still unestablished** (Sony refers to its README, which is gated) |

## 3. What is officially confirmed vs assumed

**Officially confirmed (Sony):** V1, V2, V4–V11, V13–V21 (V7 since 2026-12-25).
**Partly confirmed:** V3, V12.
**Not confirmed / assumptions:** PTP live-view resolution/frame rate;
which opcodes Sony calls "PTP 2"; the exact handshake for "protocol 3.00" cameras; BLE command codes;
the Bluetooth scan-filter byte; any per-model capability beyond the FX30 Help Guide; any lens data
format.
**Community only (not Sony):** the opcode values 0x9201–0x9223 (libgphoto2), SSH-based Wi-Fi
control working with an FX30 (sony-alpha-python), the BLE GATT protocol (freemote).

## 4. Code re-audit: each gap-analysis claim checked

| Gap | Claim | Verdict | Code evidence |
|---|---|---|---|
| G1 | Fixed host version 0xC8 sent to `GetSDIOExtDeviceInfo` | **Confirmed** | `SonyPtpCamera.start()`: `txData(PtpOp.SonyGetSdioExtDeviceInfo, 0xC8L)`; then `SonySdioConnect` phase 3 retried 10× **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| G2 | Plain PTP/IP, no authentication | **Confirmed** | `PtpIpTransport`; the class comment says authenticated cameras reject the handshake |
| G3 | Live view shares one lock with polls, captures and buttons | **Confirmed** | `PtpSession.exclusive` = one `Mutex` + `withContext(IO)`; `liveView()` takes it per frame; `refreshProperties()` (0x9209) takes it every 0.7 s in the foreground |
| G3b | **New:** during a capture drain, `pendingObjects()` downloads the **whole property table** (0x9209) every 120–250 ms through the same lock | **Confirmed** | `pendingObjects()` → `txData(PtpOp.SonyGetAllDevicePropData)`; called in `capture()`, `holdUntilSetComplete()`, `drain()` |
| G3c | **New: live-view busy loop.** If a frame's data contains no JPEG, the loop retries **immediately with no delay and no failure count** | **Confirmed (defect)** | `liveView()`: `val range = JpegLocator.locate(bytes) ?: continue` |
| G4 | Live-view quality 0xD26A and live-view status 0xD221 are only displayed as raw codes; SCAI never checks 0xD221 before requesting frames | **Confirmed** | `SonyProps.kt` (`rawValueCodes`); no other use |
| G5 | Blocking `bulkTransfer`, 512 KB chunk | **Confirmed** | `UsbPtpTransport.IN_CHUNK = 512 * 1024` |
| G9 | BLE scan filter byte 0x03; codes 0x0106–0x010F | **Confirmed** (as implemented; still unverified against a camera) | `SonyBleRemote.kt` |
| G10 | Hand-written model table | **Confirmed** | `CameraDatabase.kt` |
| G17 | Live-view GetObject and 0x9209 summarised in the trace; diagnostics lack live-view metrics | **Confirmed** | `ConnectionManager.kt:128-129`; `diagnosticsReport()` has no live-view section |
| – | No placeholders or simulated responses in shipped code | **Confirmed** | Simulators exist only under `app/src/test` |

## 5. Implications of the validated facts for SCAI (not yet in the code)

1. **Explain more failure causes with Sony's own words**: a phone connected to the camera (V4),
   playback on the camera (V15), no card with Dest.+Camera/Camera Only (V15), USB Streaming active
   (V11), Bluetooth Rmt Ctrl disabling power saving (V16).
2. **Check the port and link speed**: the FX30's USB-C is SuperSpeed (V14). A 512-byte bulk max packet
   size means the link is running at USB 2.0 (cable, adapter, hub or phone port), which SCAI can
   detect and tell the user.
3. **Wi-Fi with Access Authen. On is SSH** (V6). Supporting it means an SSH client plus Sony's
   protocol inside it. Neither is documented by Sony for third parties beyond the gated toolkits.
4. **Pairing is required for Wi-Fi with Access Authen. Off via an access point** (V8). SCAI's docs
   mention pairing; the in-app guidance should state it exactly as Sony does.
