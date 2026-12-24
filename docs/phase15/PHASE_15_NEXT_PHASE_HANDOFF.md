# Phase 15 — Next phase handoff

Phase 15 is complete at software level. **No camera or phone was tested.** Phase 16 is not
started and waits for the user's approval.

## 1. State

* SCAI 0.6.2-beta (versionCode 10), same signing certificate as before.
* New: six-category evidence model, generated compatibility matrix, export importer,
  multi-generation simulator personas, the P15-D1 identification fix, α7 V in the database.
* Every hardware row is NOT VERIFIED. The matrix moves only when exports arrive (hardware testing
  report §5).

## 2. Hardware procedures

Common to every session:
* Phone: note make, model, Android version. Charge to ≥ 80 %, unplug, Wi-Fi on, battery saver off.
* SCAI 0.6.2-beta installed. Settings → Diagnostics → Export after **each** numbered run; name the
  file `<date>-<camera>-<connection>-<run>.txt`.
* Camera: note model, firmware (MENU → Setup → Version), lens, monitoring resolution, Picture Profile.
* Never use a menu option to "test" something SCAI does not show. SCAI only sends what the camera lists.

Each result cell starts as **NOT VERIFIED**; write PASS / FAIL / N/A plus the export file name.

### 2.1 FX30 (priority 1) — about 2 hours

| # | Run | Steps | Record | Result |
|---|---|---|---|---|
| 1 | USB identify | Camera: USB Cnct Mode → Remote Shoot/Trn.; connect USB-C; open SCAI | Model string, firmware, link speed shown in Connect → Info | NOT VERIFIED |
| 2 | Live view 5 min, tools off | Start live view; leave 5 min; export | `loop.frames_per_s`, `pipe.presented_fps`, `pipe.drop_ratio`, `verdict`, `loop.frame_size` | NOT VERIFIED |
| 3 | Glass-to-glass latency | Film camera's view of a phone stopwatch + SCAI screen with a second phone at 240 fps; step frames | Average and spread of 10 readings (ms) | NOT VERIFIED |
| 4 | Live view 5 min, all tools + LUT | Turn on zebra, peaking, false colour, waveform, vectorscope, LUT | Same as run 2 + `pipe.analysis_ms` | NOT VERIFIED |
| 5 | Controls during live view | Change ISO, shutter, aperture, EV, WB/Kelvin, focus mode, focus area from SCAI; verify on the body | Each: applied on body? shown back in SCAI? | NOT VERIFIED |
| 6 | Body-side changes | Turn dials on the body | Time until SCAI shows the value (expect ≤ ~2 s) | NOT VERIFIED |
| 7 | Capture + save | JPEG, RAW, RAW+JPEG, HEIF if offered; check the phone's gallery and SCAI library | Files present, sizes match the card, Lens/Focal length/Aperture in Info | NOT VERIFIED |
| 8 | Record start/stop | Record 10 s from SCAI | REC tally matches the body's red indicator; file on card | NOT VERIFIED |
| 9 | Unplug / replug | Pull the cable during live view; replug | SCAI explains the loss; reconnects; live view returns | NOT VERIFIED |
| 10 | Long session | 30 min live view, tools on, unplugged | Device health block: battery %/h, thermal worst, temperature rise, threads start/now | NOT VERIFIED |
| 11 | Card mode | USB Cnct Mode → MTP; browse; import a movie; delete one test file with confirmation | Listing, import verified, delete only after confirmation | NOT VERIFIED |
| 12 | Wi-Fi PTP/IP | Access Authen. **Off**; connect over Wi-Fi; 5 min live view | Same as run 2 | NOT VERIFIED |
| 13 | Bluetooth remote | Pair; shutter, record, AF | Each works? | NOT VERIFIED |
| 14 | Video code mapping | For each Picture Profile / record setting, note the "Code 0x…" SCAI shows next to the body's menu name | Table of code → name | NOT VERIFIED |
| 15 | Monitor+ comparison | Same phone, same USB cable, same camera settings, 5 min each app, alternate twice | Visible fps (screen recording), latency (run 3 method), stability | NOT VERIFIED |
| 16 | Open the LUT library on the phone (P15-K8) | Open Monitor → tools → LUT library, leave 1 min, type in search | Smooth? CPU in the device health block calm? | NOT VERIFIED |

### 2.2 FX3, α1 / α1 II, α7 IV / α7 V, α7S III, α7R V, α9 III, α6700, ZV-E1 (Creators era)

Runs 1, 2, 3, 5, 7, 8, 9, 12 of §2.1 (about 60 min). Extra check: the identification string (P15-K2).

| Model | Firmware | Runs passed | Exports | Status |
|---|---|---|---|---|
| FX3 | — | — | — | NOT VERIFIED |
| α1 / α1 II | — | — | — | NOT VERIFIED |
| α7 IV / α7 V | — | — | — | NOT VERIFIED |
| α7S III / α7R V / α9 III / α6700 / ZV-E1 | — | — | — | NOT VERIFIED |

### 2.3 FX6

Only card import is documented for SCAI: run 11 and the identification string. Remote control and
live view are expected to be unavailable (documented); record whether SCAI says so.

### 2.4 α9, α9 II, α7 III, α7R III/IV, α6100/6400/6600 (PC Remote era)

Runs 1, 2, 5 (expect **step** changes: +/− buttons), 7, 8, 9, 11 over USB; then the Wi-Fi Remote API
(camera: Ctrl w/ Smartphone) with runs 2 and 7 (expect a 2 MP postview unless the body offers
"Original").

### 2.5 α6000/6300/6500, α7 II / α7S II / α7R II, RX100 IV/V (Remote API era)

Wi-Fi Remote API (Smart Remote Control app on α6000-class bodies): runs 2, 5, 7, 8. USB PC Remote
where listed (relative settings). Expect JPEG only over Wi-Fi.

### 2.6 Lenses

Lens report §4, one row per lens, on the FX30.

## 3. Proposed Phase 16 options

| Option | Content | Needs hardware |
|---|---|---|
| **A (recommended)** | Run §2.1 on the FX30, import the exports, update the matrix; fix what the exports show (K-LV ~4 fps first) | Yes |
| B | Latency percentiles in the export (P15-K3); GPU path for sharpening / LUT (P14-K1), behind a switch, CPU path kept | No (GPU result needs a phone to verify) |
| C | Video code mapping from run 14 exports (P7-K1 / P11-K2) | Exports from run 14 |

## 4. User actions outside the code

* The release keystore is only in this cloud session (K-10 / D14); copy it to your own machine.
* Optional: Sony Camera Remote SDK registration (D12) if authenticated Wi-Fi is wanted.
