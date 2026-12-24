# Phase 15 — Connection compatibility report

All rows below are **DOCUMENTED SUPPORT** (Sony Help Guides, Sony's Camera Remote API list,
libgphoto2) or **SOFTWARE VERIFIED** (SCAI's code path against a simulator). **No connection was
tested with a physical camera: hardware status is NOT VERIFIED for every model.**

## 1. Connection types and SCAI's adapters

| Connection | SCAI adapter | Documented for | SCAI software status | Hardware |
|---|---|---|---|---|
| USB "PC Remote" / "Remote Shoot/Trn." (Sony PTP, SDIO extensions) | `SonyPtpCamera` over `UsbPtpTransport` | Creators and PC Remote generations; some Remote API bodies (relative settings) | SOFTWARE VERIFIED for the PTP layer (PTP/IP simulator); USB bulk transport unit-tested (`UsbPtpTransportTest`), not against a USB device | NOT VERIFIED |
| USB MTP (card import) | `SonyPtpCamera` MTP mode | Nearly all bodies | SOFTWARE VERIFIED (`CardMediaSimTest`) | NOT VERIFIED |
| USB Streaming (UVC/UAC) | Android external camera (Camera2) | Creators bodies; some PC Remote bodies with firmware 2.00 | Code only; depends on the phone exposing UVC | NOT VERIFIED |
| Wi-Fi PTP/IP | `SonyPtpCamera` over `PtpIpTransport` | Creators bodies, only with access authentication **off** | SOFTWARE VERIFIED (all Sony simulator tests use this transport) | NOT VERIFIED |
| Wi-Fi Camera Remote API (HTTP/JSON) | `RemoteApiCamera` | 2013–2020 bodies with Smart Remote / built-in remote | SOFTWARE VERIFIED (`RemoteApiSimulationTest`) | NOT VERIFIED |
| Bluetooth LE remote | `SonyBleRemote` | Bodies with "Bluetooth Rmt Ctrl" | Code only (no BLE simulator) | NOT VERIFIED |
| Wi-Fi with access authentication (Creators' App pairing) | — | Creators bodies | UNSUPPORTED: needs Sony's licensed SDK (decision D12) | — |
| HDMI | — (external capture device) | Most bodies | Not a SCAI protocol | — |

Bluetooth carries shutter, record and AF only; it carries no image and no live view (documented
limitation, shown in the UI).

## 2. Per-family documented connections

| Family (examples) | USB PC Remote | USB MTP | USB Streaming | Wi-Fi PTP/IP | Wi-Fi Remote API | Bluetooth |
|---|---|---|---|---|---|---|
| Creators era: FX30, FX3, FX2, α1, α1 II, α7 IV, α7 V, α7S III, α7R V, α7C II, α7CR, α9 III, α6700, ZV-E1 | DOC | DOC | DOC | DOC (auth off) | — | DOC |
| FX6 (ILME-FX6V) | — | DOC | — | — | — | — |
| PC Remote era: α9, α9 II, α7 III, α7R III/IV, α6100/6400/6600, RX100 VI/VII, ZV-1, ZV-E10, α7C | DOC | DOC | ZV-1, ZV-E10 only | — | DOC | most |
| Remote API era: α6000/6300/6500, α7 / II, α7R / II, α7S / II, RX100 IV/V, RX10 II/III | most (relative settings) | DOC | — | — | DOC | — |
| Lens-style, compacts, action cams | — | compacts/action | — | — | DOC | — |
| Legacy (NEX-7, SLT, DSLR-A850), Handycam | SLT-A99V/A77V only | DOC | — | — | — | — |

The exact per-model table is `PHASE_15_CAMERA_COMPATIBILITY_MATRIX.md`, generated from
`CameraDatabase`.

## 3. Identification across generations

SCAI identifies a camera from what it reports (PTP DeviceInfo model string, USB product name,
Remote API friendly name), never from a user choice. Phase 15 found and fixed defect **P15-D1**:

| Reported string | Before (first code that the string starts with) | After |
|---|---|---|
| `ILCE-7M5` (α7 V, shipping) | α7 (ILCE-7, 2013, Remote API era) — wrong | α7 V (added from its Help Guide) |
| `ILCE-7SM4` (hypothetical) | α7S (2014) — wrong | Unknown → NOT VERIFIED |
| `ILCE-9M4` (hypothetical) | α9 (2017) — wrong | Unknown |
| `ILCE-7M4 (2)` | α7 IV | α7 IV (separator suffix still accepted) |

Impact before the fix: the Connect screen and diagnostics showed the wrong model name, generation
and documented feature rows. Capabilities were not affected (they always come from the session), so
no feature was wrongly enabled. Severity: **Medium**.

**Not verified:** the exact model string the FX6 reports over USB (database code `ILME-FX6V`; an
"ILME-FX6" string would show as unknown) and whether any body appends suffixes. The hardware
procedure records the reported string.

## 4. Connection behaviour verified in software (SIM)

| Behaviour | Test | Result |
|---|---|---|
| Connect, open session, read DeviceInfo and SDIO extension info, detect capabilities | `MultiGenerationPersonaSimTest`, `SonyCapabilityDetectorTest` | Pass |
| SDIO version 200 (older lists) and 300 (two enum lists) | Persona tests, `PhotoSettingsProtocolTest` | Pass |
| Link dropped mid-session: live view ends, a new session recovers | `MultiGenerationPersonaSimTest`, `ConnectionStabilityTest` | Pass |
| 25 connect/live-view/disconnect cycles without leaked threads or files | `LongSessionSoakTest` (Phase 14) | Pass |
| Init rejected by the camera (e.g. access authentication on) | `ConnectionStabilityTest` | Pass, explained to the user |
| Remote API: postview size, live view stream, movie record | `RemoteApiSimulationTest` | Pass |

## 5. Not verifiable without hardware

USB negotiated speed per body and phone, Wi-Fi throughput, whether each body's firmware accepts
PTP/IP with authentication off, Bluetooth pairing per model, and USB Streaming on a given phone.
Procedures: handoff §2.
