# Sony camera compatibility matrix

Research date: 2026-12-01 · Sources: [index](SONY_OFFICIAL_DOCUMENTATION_INDEX.md) (S1–S6, C2–C4).

## How the statuses were assigned

| Status | Meaning here |
|---|---|
| **V** Verified | A Sony page that was read states it for this model (or this model's own Help Guide does) |
| **P** Partially supported | Sony lists the model for the toolkit/app, but the page does not give the per-function or per-interface detail, or documents only some functions |
| **X** Unsupported | Official documentation says it is not supported (none are model-wide; see notes) |
| **U** Unknown | Insufficient evidence in the pages that could be read |

**Read this before trusting any cell.**

* Sony's SDK and Command pages list interfaces ("USB / Wired LAN / Wireless LAN") **once for the whole
  toolkit**. The per-model interface and function tables are in the API reference and README, which are
  only given to registered applicants. So almost every non-FX30 cell is **P or U by necessity**.
  This matrix is therefore an *inventory of what Sony documents*, not a prediction that a feature
  works in SCAI.
* **Only the FX30 row is backed by the camera's own Help Guide.** The other rows rest on Sony's
  toolkit/app model lists.
* "Official SDK/API Support" means **Sony's desktop toolkits**. None of Sony's pages that were read
  offers an Android build; Android is not mentioned (S1, S2).
* **Bluetooth:** Sony documents smartphone pairing (Creators' App), not a public control protocol.
  The community project freemote (C4) reports its BLE remote protocol working on an **α7 III**
  and "should work" on ZV-1, RX100VII, ZV-E10, α7C, α6100, α6600, α1, α7R IV, α7S III, α9 II,
  α6400 and α7R III. That is unverified third-party evidence and does not mention FX30, FX3 or ZV-E1.
  Every Bluetooth cell except FX30 is therefore **U**.
* A **Creators' App supported-camera list** (www.sony.net/ca/help/camera/) and the **legacy Camera
  Remote API list** were not accessible. Models only those lists would cover are **U**.

## Cinema Line / professional video

| Camera Model | USB | Wi-Fi | Bluetooth | Live View | Remote Photo | Video Control | Media Transfer | Official SDK/API Support |
|---|---|---|---|---|---|---|---|---|
| **ILME-FX30** | V — USB Connection Mode: Remote Shooting / MTP / MSC / USB Streaming [S3a] | V — Remote Shoot Function over Wi-Fi (needs Access Authen. credentials, or Off) [S3b]; Creators' App via Wi-Fi [S4] | P — smartphone pairing (FW 2.00+) [S3c]; remote-commander control protocol not documented by Sony | V (video) — USB Streaming/HDMI-UVC [S3d,S5]; P (remote-protocol live view: SDK/Command list live view generally, not per model) [S1,S2] | V — Creators' App remote shooting [S3e,S4]; SDK shutter release [S1] | P — remote REC via Creators' App/SDK implied, FX30-specific detail not read; **UVC output has no remote control** [S5] | V — MTP/MSC [S3a]; Select on Cam & Send [S3e]; SDK background file transfer (FX30 in Ver. 1.13.00 footnote) [S1] | V — Camera Remote SDK [S1] and Camera Remote Command [S2] (desktop OS only; Command: corporate customers) |
| ILME-FX3 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | P — SDK background file transfer listed for this model (Ver. 1.13.00 footnote) [S1] | V — Camera Remote SDK (desktop OS only) [S1] |
| ILME-FX3A | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILME-FX2 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILME-FX6V/FX6T | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | P — SDK note lists REC START/STOP, iris, shutter, gain, ND, zoom, focus (basic control) [S1] | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILME-FR7 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILX-LR1 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | P — SDK background file transfer listed for this model (Ver. 1.13.00 footnote) [S1] | V — Camera Remote SDK (desktop OS only) [S1] |
| BURANO (MPC-2610) | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |

## Professional camcorders / PTZ (SDK or Command listed)

| Camera Model | USB | Wi-Fi | Bluetooth | Live View | Remote Photo | Video Control | Media Transfer | Official SDK/API Support |
|---|---|---|---|---|---|---|---|---|
| PXW-Z300 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| PXW-Z380 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| PXW-Z200 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| HXR-NX800 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| BRC-AM7 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |

## Alpha E-mount (ILCE)

| Camera Model | USB | Wi-Fi | Bluetooth | Live View | Remote Photo | Video Control | Media Transfer | Official SDK/API Support |
|---|---|---|---|---|---|---|---|---|
| ILCE-1M2 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-1 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-9M3 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-9M2 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7RM6 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7RM5 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | P — SDK background file transfer listed for this model (Ver. 1.13.00 footnote) [S1] | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7RM4A | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7RM4 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7CR | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7SM3 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7M5 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7M4 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | P — SDK background file transfer listed for this model (Ver. 1.13.00 footnote) [S1] | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7CM2 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7C | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-6700 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ILCE-7RM3A | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ILCE-7M3 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ILCE-7M2 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ILCE-6600 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ILCE-6400A | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ILCE-6400 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ILCE-6100A | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ILCE-6100 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |

## ZV series

| Camera Model | USB | Wi-Fi | Bluetooth | Live View | Remote Photo | Video Control | Media Transfer | Official SDK/API Support |
|---|---|---|---|---|---|---|---|---|
| ZV-E1 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ZV-E10M2 | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | P — listed for the SDK/Command as a whole; per-model split not read · Monitor & Control lists it [S5] | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| ZV-E10 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ZV-1M2 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ZV-1F | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ZV-1A | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| ZV-1 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |

## Cyber-shot (RX / HX)

| Camera Model | USB | Wi-Fi | Bluetooth | Live View | Remote Photo | Video Control | Media Transfer | Official SDK/API Support |
|---|---|---|---|---|---|---|---|---|
| DSC-RX1RM3 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| DSC-RX0M2 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | V — Camera Remote SDK (desktop OS only) [S1] |
| DSC-RX100M7A | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| DSC-RX100M7 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| DSC-RX100M5A | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| DSC-RX10M4 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |
| DSC-HX99 | P — listed for the SDK/Command as a whole; per-model split not read | P — listed for the SDK/Command as a whole; per-model split not read | U — community BLE evidence only (see note) | P — SDK feature; Command: 'not supported on some models'; per-model not read | P — shutter release is an SDK/Command feature; per-model not read | U | U | P — Camera Remote Command only (PTP docs; corporate customers; not in the SDK list) [S2] |

## Older and other models — listed by Imaging Edge only (SDK/Command: not listed)

These appear in Imaging Edge's supported-device list (S6) but not in the SDK or Command lists. The
✓ marks in S6 could not be mapped to functions, so nothing is claimed.

| Camera Model | USB | Wi-Fi | Bluetooth | Live View | Remote Photo | Video Control | Media Transfer | Official SDK/API Support |
|---|---|---|---|---|---|---|---|---|
| ILCE-9 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-7SM2 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-7S | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-7RM3 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-7RM2 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-7R | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-7 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-6500 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-6300 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-6000 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-5100 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-5000 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-3500 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-3000 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCE-QX1 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| DSC-RX1RM2 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| DSC-RX1R / RX1 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| DSC-RX10M5 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| DSC-RX10M3 / M2 / RX10 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| DSC-RX100M6 … RX100 (older) | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| DSC-WX700 / WX800 / HX95 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| DSC-RX0 | U | U | U | U | U | U | U | U — not in the SDK or Command lists |

| Family | USB | Wi-Fi | Bluetooth | Live View | Remote Photo | Video Control | Media Transfer | Official SDK/API Support |
|---|---|---|---|---|---|---|---|---|
| NEX-7, NEX-6, NEX-5T/5R/5N/5, NEX-F3, NEX-3N/C3/3, NEX-VG20/30/900 (NEX (early E-mount)) | U | U | U | U | U | U | U | U — not in the SDK or Command lists |
| ILCA-99M2, ILCA-77M2, ILCA-68, SLT-A99V/77V/65V/58/57/55V/37/35/33, DSLR-A100…A900 (A-mount) | U | U | U | U | U | U | U | U — not in the SDK or Command lists |

## Observations that matter for SCAI

1. **The FX30 is listed by Sony for both toolkits** (SDK Ver. 1.06.00 onward; FX30 also appears in the
   Ver. 1.13.00 footnotes for absolute zoom position, remote emulation, background file transfer and
   recorded-video preview).
2. **The FX30, FX3, FX3A and FX2 sit together** in Monitor & Control and in the SDK. If SCAI works on
   the FX30, the FX3/FX3A/FX2 are the most plausible next models, but that is an inference.
3. Models in the **Command list but not the SDK list** (ILCE-7M3, 7M2, 7RM3A, 6600, 6400/6400A,
   6100/6100A, ZV-E10, ZV-1 series, RX100M5A/M7/M7A, RX10M4, HX99) have Sony PTP documentation
   (corporate customers) but no SDK entry. Whether they use the same PTP generation as the FX30 is
   unknown.
4. **"PTP 2" vs "PTP 3".** Sony warns that "Camera Control PTP 2 commands may become unusable on some
   models from 2027" (S2), and a community library says the FX30 is a "PTP 3" camera (C3). Which
   generation SCAI's current opcodes (0x9201–0x9209, from libgphoto2) correspond to is **not
   established**. Sony does not say which models, and the Command Reference was not accessible.
5. **No row should be read as "SCAI works with this camera".** SCAI has not been tested on any
   camera.
