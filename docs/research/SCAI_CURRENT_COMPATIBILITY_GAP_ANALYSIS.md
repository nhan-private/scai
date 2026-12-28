# SCAI 0.5.0-beta: compatibility gap analysis (current code vs. evidence)

Research date: 2026-12-01. Code inspected at commit `97117a0` (STEP 10), read-only.
Evidence labels: [Official] Sony page read · [Community] third-party · [Code] read in this
repository · [Observed] seen in SCAI's own emulator run.

## 0. The honest starting point

* **SCAI has never communicated with a real Sony camera.** Every claim in SCAI's docs that the
  protocol "works" rests on a simulator written from the same understanding as the client
  (libgphoto2 + Sony help text). The simulator cannot discover that the FX30 behaves differently.
* **The report that SCAI is "not properly compatible" with the FX30 and shows low live-view
  performance is real data we have not yet seen.** No log, protocol trace or diagnostics export
  from the FX30 is in the repository. So *no root cause below is confirmed*; each is a ranked
  hypothesis with the evidence that would confirm or reject it.
* The UI is not a plausible source of a handshake failure. It could contribute to *perceived*
  live-view slowness (decode/analysis), which SCAI's own pipeline counters can separate from link
  speed.

## 1. What SCAI actually does today [Code]

| Area | Implementation | File |
|---|---|---|
| USB | Sony VID 0x054C attach filter; PTP over bulk endpoints (`bulkTransfer`, 512 KB read chunk); Cancel + Get Device Status resync; mode read from descriptors | `core/ptp/UsbPtpTransport.kt`, `res/xml/usb_device_filter.xml` |
| Sony control | SDIO handshake: `0x9201` phase 1, phase 2, `0x9202` with parameter `0xC8`, then phase 3 (up to 10 tries, 200 ms apart); property table via `0x9209`; set via `0x9205`; buttons via `0x9207`; capture object `0xFFFFC001`; live-view object `0xFFFFC002`; "protocol ≥ 3.00 ⇒ two enumeration lists" | `core/sony/SonyPtpCamera.kt`, `SonyProps.kt` |
| Wi-Fi | SSDP discovery (`ScalarWebAPI`, `urn:microsoft-com:service:MtpNullService:1`), gateway probe on ports 8080/10000/15740; **plain PTP/IP on TCP 15740** (init command/event channels), **no authentication**; legacy Remote API client for old bodies | `core/remoteapi/*`, `core/ptp/PtpIpTransport.kt`, `core/connection/ConnectionManager.kt` |
| Bluetooth | LE scan (manufacturer id 0x012D, first byte 0x03); service `8000FF00-…`, characteristics `FF01/FF02`; shutter/record/AF/zoom commands | `core/ble/SonyBleRemote.kt` |
| Video | `ExternalVideoSource` via Camera2 external cameras | `core/uvc/ExternalVideoSource.kt` |
| Capabilities | Derived from the camera's own reports, never from model name | `core/sony/SonyCapabilityDetector.kt` |
| Model knowledge | Hand-written table of models → "connections SCAI can use" | `core/compat/CameraDatabase.kt` |
| Placeholders/simulation in shipped code | **None found.** The word "simulated" appears in main code only in a comment saying scopes are *not* simulated. Simulators/test doubles exist only in test sources (`SimulatedSonyCamera`, `TestCameraSession`, `ScriptedCamera`, `SimulatorServer`) | `app/src/test/…` |

## 2. Gap register

Priority: **P0** blocks FX30 communication or is a risk of wrong behaviour; **P1** limits quality;
**P2** hygiene/knowledge.

| # | Area | Finding | Basis | Likely root cause / why it matters | Evidence needed to confirm | Pri |
|---|---|---|---|---|---|---|
| G1 | Sony USB handshake | SCAI sends host version **0xC8 (2.00)** to `GetSDIOExtDeviceInfo` regardless of camera generation; the camera's reported version is only used afterwards to choose the property layout | [Code] `SonyPtpCamera.start()` | If the FX30 expects a different handshake (the community calls it a "PTP 3" camera [C3]; Sony says "PTP 2 commands may become unusable… from 2027" [S2]), the handshake can fail or yield an empty/partial property table, which SCAI then reports as "not in PC Remote mode" or "no capabilities" | Protocol trace of the first ~20 transactions from an FX30, and the SDIO version it returns (SCAI logs "SDIO protocol x.xx"). libgphoto2's `ptp_sony_*` sequence for protocol ≥ 3.00 (config.c/library.c were not readable) | **P0** **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| G2 | Wi-Fi authentication | SCAI speaks plain PTP/IP only. The FX30's Wi-Fi remote function has an "Access Authen." setting, and the only third-party description of the authenticated link is an **SSH-based** one [S3b, C3] | [Code] `PtpIpTransport`; [Official] S3b; [Community] C3 | With Access Authen. **On** (SCAI's docs say it is the default; Sony's page says only what happens when Off), SCAI cannot connect over Wi-Fi at all. SCAI says so correctly; it is a **capability gap, not a bug** | Camera setting check on the FX30; the Command Reference (needs a Sony application) for the handshake | **P0** for Wi-Fi |
| G3 | Live-view throughput | The live-view loop is a strictly serial request/response: one `GetObject(0xFFFFC002)` per frame inside the session lock; every property poll, button press and capture drain takes the same lock. A property refresh (`0x9209`, an ≈4 KB blob) happens every 0.7 s in the foreground, **blocking** the next frame | [Code] `SonyPtpCamera.liveView()`, `pollLoop()`, `session.exclusive` | Frame rate = 1 / (round-trip + transfer) and is further cut by lock contention. This design cannot exceed what one outstanding USB transaction allows | Per-frame timings: GetObject duration, bytes per frame, lock-wait gaps; "received vs displayed" counters. **SCAI does not record these today (see G17)**, so this needs a measuring build or a log of the first sample + counts | **P0** (the reported symptom) |
| G4 | Live-view image size/quality | SCAI never sets or reads the live-view image quality; property `0xD26A` ("Live view image quality") is shown only as an opaque "Code 0x…". SCAI's docs say remote live view is "~VGA–XGA JPEG" with **no source** | [Code] `SonyProps.kt` (`LiveViewImageQuality` is in `rawValueCodes`); [Code] docs/CONNECTIVITY.md, COMPATIBILITY.md | The size may be a camera setting SCAI could change (unverified), or fixed. SCAI's "VGA–XGA" figure is an assumption, not evidence | JPEG dimensions + byte size per frame from an FX30 (the trace keeps only the *first* live-view transaction, whose `bytesIn` gives one frame size); the value list the camera reports for `0xD26A` (it is listed in the property table of the report) | **P1** |
| G5 | USB read strategy | Reads use blocking `bulkTransfer` with a 512 KB buffer, one at a time. `UsbRequest` (documented in A1) allows queued asynchronous reads | [Code]; [Official] A1 | Possible throughput loss at the host side on large objects (RAW) and at USB 3 speeds. Likely **secondary** to G3 for live view (frames are small) | Throughput numbers for a large `GetObject` over USB 3 vs 2; endpoint max packet size from the trace | **P1** |
| G6 | USB speed and cable | SCAI records the endpoint max packet size but does not tell the user whether the link is USB 2 or 3. Sony says USB streaming drops to **720p** on USB 2.0 (S3d) and Creators' App wants a USB 3.2 cable/phone/**no adapter** (S4) | [Official] S3d, S4; [Code] | A USB 2.0 link (cable, adapter or phone port) would limit throughput and could explain "low live view" without any protocol fault | The max packet size in the diagnostics (512 ⇒ high speed, 1024 ⇒ SuperSpeed); testing with the cable Sony recommends | **P0** to check |
| G7 | Camera mode / state | The camera must be in **USB Connection Mode = Remote Shooting** (S3a). "Sel. When Connect" asks each time. A smartphone connection on the camera blocks computer control (S3b). USB Streaming switches off Bluetooth and network functions (S3d) | [Official]; [Code] SCAI explains these in `ConnectionPolicy` | Most "can't connect" reports on newer bodies are mode problems. SCAI detects the USB mode from descriptors, but the Sony help text implies mode/state interactions (e.g. a paired phone) that are not modelled | The USB interface list in the diagnostics export; the camera's mode at failure time | **P0** to check |
| G8 | Legacy opcode risk | SCAI's Sony control uses `0x9201–0x9209` (libgphoto2). Sony announced that "Camera Control PTP 2 commands may become unusable on some models from 2027" (S2) | [Official] S2; [Code] | Whether those opcodes are the "PTP 2" set is **unestablished**; if they are, the approach has a **time limit** for newer bodies | The Command Reference; a trace showing which opcodes the FX30 itself advertises in `GetDeviceInfo` | **P1** (strategic) |
| G9 | Bluetooth | Scan filter requires manufacturer data whose **first byte is 0x03** (mask 0xFF,0x00). Command codes follow freemote (half-press 0x0106/0x0107, full 0x0108/0x0109, record 0x010E/0x010F) which a search snippet says differs across forks. Shutter sequencing follows freemote's warning | [Code] `SonyBleRemote.kt`; [Community] C4 | The filter byte is unsourced; FX30 is not among cameras anyone reported testing. Wrong codes could leave a camera "stuck" (C4 warning) | A BLE capture of a real remote commander with the FX30; the advert bytes of an FX30 in pairing mode | **P1** |
| G10 | Model table | `CameraDatabase` assigns each model a "generation" and connection set that SCAI inferred (for example FX6: "USB MTP, HDMI"; FR7: "HDMI"; ZV-E10/ZV-1: "Wi-Fi Remote API"). Sony's lists contradict or do not support several entries (FX6V/T, FR7 and ZV-E10/1 appear in the SDK/Command lists; the legacy-API list could not be read) | [Code] `CameraDatabase.kt`; [Official] S1/S2 | Users see per-model feature tables that look authoritative but are inferences. Under-claiming (FX6, FR7) hides options; over-claiming (Remote API on ZV-E10) can send a camera a protocol it does not speak | Per-model evidence from real cameras or the SDK README | **P2** |
| G11 | Undocumented-protocol disclosure | The in-app model table and Info tab present "USB PC Remote… ✔" cells as *expected* capabilities. They are labelled unverified in docs and the UI, but the labels are small | [Code] docs, UI | Risk of the user trusting a ✔ | – | **P2** |
| G12 | Lens | SCAI shows aperture/focus controls only when the camera reports them (correct), but reads **no lens identity** and uses no lens operation. `GetLensInformation 0x9223` exists in libgphoto2 (C1) | [Code]; [Community] C1 | Missing feature, not a bug. No evidence yet on what the FX30 returns | The reply of `0x9223` with Sony and third-party lenses | **P2** |
| G13 | Official SDK | No Sony SDK or Command integration. The SDK has no Android build (S1); Command is "corporate customers" only (S2) | [Official] | The only route to authenticated Wi-Fi and authoritative per-model commands is closed or unavailable on Android | A Sony answer on an Android build / a personal-use application | **P1** (decision) |
| G14 | High-quality monitoring path | SCAI supports UVC (USB Streaming / HDMI capture) as a *separate source*, but the documented FX30 combination for pro monitoring is **HDMI→UVC for the picture and Wi-Fi/USB for control** (S5). SCAI's UI does not present this as one workflow | [Official] S5; [Code] | Users on USB Streaming lose control and Bluetooth (S3d) and may think the app is broken | Device-level testing of a capture device + Wi-Fi control | **P1** |
| G15 | Reinstall/storage | After uninstalling, SCAI cannot list its previously saved Gallery photos without `READ_EXTERNAL_STORAGE` (A5). The release notes say Gallery photos are kept (true) but not that the library will look empty | [Official] A5 | Cosmetic, but misleading | – | **P2** |
| G16 | Network binding | SCAI binds the process to the camera's Wi-Fi network (no internet there). Android's page on peer-to-peer connections confirms "no internet connection" (A2); `bindProcessToNetwork` side effects (other apps/Play services) were not read | [Official] A2; [Code] | While bound, other traffic from SCAI (none expected) would fail; unbind on disconnect must be reliable | Test: leave the camera network and check the phone regains internet via SCAI | **P2** |
| G17 | **Diagnostics cannot answer the live-view question** | The PTP trace summarises live-view `GetObject` and property-poll transactions: it keeps the **first** one and a **count** (`summarise(...)` in `ConnectionManager`), so **per-frame durations, sizes and gaps are not recorded**. The diagnostics report has no frame size, fps, received/displayed/dropped counters or pipeline stats (those exist in `LiveViewStatus`/`PipelineCounters` but are not exported). On phones the info bar shows **fps only**; the frame size is hidden below 600 dp (STEP 8). The STEP 8/9 note that the resolution "is also in Diagnostics" is **incorrect** | [Code] `ConnectionManager.kt:128-129`, `diagnosticsReport()`, `MonitorScreen.kt` | This is why the reported low live-view performance cannot be diagnosed from the app's existing exports. The handshake **is** preserved in the trace (it is not evicted by live-view traffic), so a connection failure can be diagnosed | Add read-only instrumentation (frame size, per-frame time, counters) to the export, in a measuring build | **P0** |

## 3. Why live view might be slow: ranked hypotheses (none confirmed)

| Rank | Hypothesis | Why plausible | How to confirm / reject |
|---|---|---|---|
| 1 | **The camera's PTP live-view frame is small/slow by design**, and the frame rate is bounded by one outstanding request | Serial design (G3); no published fps; SCAI's own "~VGA–XGA" note | First live-view frame's `bytesIn` in the trace gives one frame size; **fps is visible in the phone info bar; resolution is not (G17)** |
| 2 | **USB 2.0 link** (cable/adapter/port) | S3d: USB 2.0 ⇒ 720p for streaming; S4: USB 3.2 + no adapter | Max packet size 512 vs 1024 in the trace; retest with a USB 3.2 cable directly to the phone |
| 3 | **Lock contention with the 0.7 s property poll** | G3: poll and live view share the lock | **Not measurable today** (G17: per-frame timings are not recorded). Needs a measuring build; or reduce polling in a test build and compare fps |
| 4 | **Camera busy** (focus, recording, display modes) returning `DeviceBusy` | SCAI waits 60 ms on busy | Busy responses are only recorded if they are errors or non-OK; summarised repeats are only counted for *successful* responses, so non-OK busy replies **are** kept in the trace (check for response code 0x2019) |
| 5 | **Phone-side decode/analysis** | JPEG decode + scopes (JVM-measured ≈ 7 ms/frame at 960×640, not a phone number) | Pipeline counters (`PipelineCounters`) exist but are **not exported** (G17); needs the instrumentation above |
| 6 | **Wi-Fi** (if used): interference with Bluetooth, Wi-Fi Direct bandwidth | S3c | Repeat over USB; turn Bluetooth off |

## 4. Why the connection may fail: ranked hypotheses (none confirmed)

| Rank | Hypothesis | Check |
|---|---|---|
| 1 | Camera not in **Remote Shooting** mode, or "Sel. When Connect" not answered, or USB Streaming/MTP active | USB interface list in the diagnostics export |
| 2 | **Another connection on the camera** (smartphone/Creators' App, Bluetooth pairing) blocks Remote Shooting (S3b) | Disconnect other devices; retry |
| 3 | **Handshake/protocol-generation mismatch** (G1/G8) | Trace + SDIO version |
| 4 | **Wi-Fi: Access Authen. On** (G2) | Camera setting |
| 5 | **Android permission/prompt** (USB dialog dismissed; foreground service) | Logcat of the permission result |
| 6 | **Cable or adapter** (S4) | Retest with the cable Sony recommends |

## 5. What to collect from the FX30 (zero code changes needed)

1. The camera's **firmware version** (Version page of the camera's menu).
2. Connect tab → Info → Diagnostics → **export the report** (it includes the USB device list, capabilities
   with evidence, the property table, the log and the PTP trace; the handshake is kept because live-view and
   poll traffic is summarised, not stored) after: (a) USB, Remote Shooting mode; (b) Wi-Fi,
   Access Authen. Off; (c) USB Streaming.
3. The **fps shown in the info bar** (the phone hides the frame size, and the received/displayed counters are not exported; see G17, so these two need a measuring build).
4. The **phone model and Android version**, the cable type, and whether an adapter/hub is used.
5. The exact **on-screen message** SCAI shows at failure.

## 6. Parts of SCAI that need correction (evidence-driven, after approval)

| Part | Change | Depends on |
|---|---|---|
| Sony handshake | Make the host protocol version and phase sequence data-driven (from the camera's reported version), with a trace-based fallback | G1 evidence |
| Live-view transport | Separate the live-view request path from property polling; rely on camera events instead of 0.7 s polling; instrument per-transaction timing | G3/G4 evidence |
| Diagnostics | Add live-view instrumentation (G17) and an explicit **compatibility probe** report (descriptors, DeviceInfo, SDIO ext info, property table, one live-view sample, lens-info reply) | none (read-only) |
| Model table | Remove or relabel inferred rows; show only what Sony lists or SCAI observed | G10 |
| Monitoring workflow | Present "HDMI/UVC picture + Wi-Fi control" as one guided mode | G14, device test |
| Bluetooth | Verify codes and the scan filter on the FX30 before leaving "experimental" | G9 evidence |
