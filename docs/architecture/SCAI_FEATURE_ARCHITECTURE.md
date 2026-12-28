# SCAI feature architecture (groups A–E)

Part of the [Phase 04 architecture](SCAI_FINAL_SYSTEM_ARCHITECTURE.md). Status is from the code at `5d77828` [CODE] and the test record ([package 07](../research/MASTER_RESEARCH_PACKAGE/07_TEST_RESULTS_AND_VERIFICATION.md)).

**Column legend:**
- **Impl.:** ✔ exists, ◐ partial, ✘ missing.
- **Camera:** verification state on real hardware ([compat §3](SCAI_CAMERA_COMPATIBILITY_ARCHITECTURE.md#3-support-states-four-used-everywhere)). **NV = Not yet verified for every camera-facing feature**, because no hardware test has been done.

## A. Professional monitoring (M12, rendering via M09, frames via M07/M08)

| Feature | Impl. | Camera | Target design | Limits |
|---|---|---|---|---|
| Live View | ✔ | NV | [Live-view design](SCAI_LIVE_VIEW_TECHNICAL_DESIGN.md) | PTP rate is camera-bound; FX30 rate unknown |
| Focus peaking | ✔ CPU | NV | GPU per-pixel on 33+ (WP10) | 8-bit JPEG source: 0 false peaking at q50–90 on synthetic frames [TEST-SIM] |
| Zebra (high/low) | ✔ | NV | GPU on 33+ | JPEG levels ±1 code [TEST-SIM] |
| False colour | ✔ | NV | GPU on 33+ | as above |
| Histogram / RGB histogram | ✔ | NV | Analysis worker (CPU) | Live-view JPEG, not the recorded signal |
| Waveform (luma/RGB/parade) | ✔ | NV | Analysis worker | Parade 4.3 ms at 960 px [TEST-SIM host] |
| Vectorscope | ✔ | NV | Analysis worker | ±1–2 px JPEG effect [TEST-SIM] |
| LUT preview & management (.cube import, intensity) | ✔ | n/a | GPU on 33+ (3D texture lookup) | Picture profile not readable: input profile set by hand |
| Frame guides (aspect, safe areas) | ✔ | n/a | unchanged | |
| Grid & composition guides (thirds, centre, diagonals, square, custom) | ✔ | n/a | unchanged | |
| Image overlay (reference still / onion skin) | ✘ | n/a | **New**, small module: pick an image from Library; draw scaled with opacity over live view; no camera interaction | Requested in Phase 04; not in earlier steps |
| Anamorphic desqueeze | ✔ | n/a | unchanged | |
| Digital zoom / pan | ✔ | n/a | unchanged; full-res decode while zoomed (LV §8) | Digital, not camera magnification |
| Rotation (90°) / mirror | ✔ | n/a | **Add vertical flip** (`MonitorSettings.flipVertical`, same transform path) | |
| Exposure monitoring (exposure meter/strip) | ✔ | NV | unchanged | |
| Magnification (focus check) | ✔ digital | NV | unchanged; camera-side magnifier only if the property is writable (0xD22D status only today [CODE]) | |
| Audio meters (USB audio) | ✔ | NV | unchanged | |
| Screen lock | ✘ | n/a | **New**: lock button that blocks touch on the monitor (except unlock gesture/long-press), optional keep-screen-on; no layout change | |

## B. Photography (M10; capture via M13)

| Feature | Impl. | Camera | Notes |
|---|---|---|---|
| Remote shutter (half/full, burst, self-timer, bracket hold) | ✔ | NV | 0xD2C1/0xD2C2; drive plan `SonyDrive` |
| ISO, aperture, shutter, EC | ✔ | NV | Read-back verified; aperture read-only in some modes (lock reason shown) |
| Exposure Index | ✔ where reported | NV | 0xD216 |
| AF modes, MF drive, focus area, AF tracking | ✔ | NV | 0xD2D1 near/far; area codes partly unverified (0xD22C) |
| Touch-to-focus | ✔ where reported | NV | 0xD2DC on a 640×480 grid; mapping unverified (Low) |
| Metering, WB (presets, Kelvin, A-B/G-M shift), DRO | ✔ | NV | WB shift 0xD21C/0xD210 unverified |
| Drive modes, shooting modes (P/A/S/M, auto) | ✔ | NV | Value tables corrected (STEP 5) |

### Photography and video control flow

```mermaid
sequenceDiagram
  autonumber
  participant UI as Panel (UI)
  participant C as CameraControlsController / VideoController (M10/M11)
  participant S as CameraSession (M03)
  participant PS as SonyPropertyService
  participant ARB as PtpArbiter (M04)
  participant CAM as Camera
  UI->>C: user selects value (e.g. ISO 800)
  C->>C: check profile: writable? enabled? lock reason?
  C->>S: setProperty(ISO, 0xD21E, key)
  S->>PS: set
  PS->>ARB: submit(USER) SetControlDeviceA 0x9205 (unless denied by profile)
  ARB->>CAM: transaction (after current LIVE transaction)
  CAM-->>ARB: OK / error
  CAM-->>PS: PropertyChanged event (event thread)
  PS->>ARB: submit(HOUSEKEEPING, coalesced) GetAllDevicePropData 0x9209
  ARB->>CAM: read table
  PS-->>S: properties StateFlow updated
  S-->>C: read-back value
  C-->>UI: confirmed value, or "camera kept X" message (no fake success)
  Note over C,UI: REC: startRecording → 0xD2C8=2 → MovieStateTracker confirms via 0xD21D within 3 s, else explicit failure
```

## C. Video (M11)

| Feature | Impl. | Camera | Notes |
|---|---|---|---|
| Start/stop recording | ✔ | NV | Confirmed by the camera (0xD21D learned), tally, duration, connection-loss reconciliation |
| ISO / EI, aperture, shutter, EC, WB, AF/MF | ✔ (shared props) | NV | Same property path as photo |
| Resolution / frame rate / codec / bitrate / format | ◐ | NV | Shown as Sony's **file format** (0xD241) and **recording setting** (0xD242) values. Codec and bitrate are parts of those combined values; no separate properties in the sources read [3P libgphoto2]. **Not split into fake separate controls** |
| Picture profile | ◐ | NV | Selection where 0xD23F is reported; contents (gamma/gamut) not readable |
| Log / Cine EI | ◐ | NV | Shown if the camera reports the mode/property; otherwise "set on camera". Scopes' input profile (S-Log3 → 709) set by hand. Writable Cine EI only after export evidence (D9) |
| S&Q / HFR | ✔ (exposure-mode values 0x8084–87, 0x8080–83) | NV | Mode selection; S&Q frame-rate property not mapped [UNVERIFIED] |
| Movie transfer | ◐ | NV | Not over PC Remote (camera limit); via MTP mode or Wi-Fi contents transfer |

## D. Media management (M13, M14)

| Feature | Impl. | Camera | Notes |
|---|---|---|---|
| Remote photo capture with confirmation thumbnail | ✔ | NV | [TEST-EMU] RAW+JPEG saved after the fix |
| Auto-save to Android (Gallery / private / SAF) | ✔ | NV | Default: Gallery `Pictures/SCAI` |
| JPEG, RAW (ARW), RAW+JPEG, HEIF (HIF/HEIF/HEIC) | ✔ | NV | Format chosen on the camera; extensions recognised [CODE `MediaKind`]; HEIF value labels in `SonyProps` |
| Media browser (camera card) | ✔ MTP / Remote API | NV | Not in PC Remote mode (camera limit) |
| Thumbnails | ✔ | NV | Camera thumbnails (MTP `thumbSize`), local thumbnails for Library |
| Multi-select, share, export, albums, favourites | ✔ | n/a | |
| Transfer progress, recovery, dedupe | ✔ | NV | Interrupted transfers resume/fail visibly |
| Local storage management | ◐ | n/a | Add: free-space pre-check, SAF `.part` cleanup, ≥ 4 GB size handling |

**Verification rule (unchanged, mandatory):** a save is "done" only after the stored file is re-read and matches the byte count and SHA-256 computed during the stream, and the format signature (JPEG SOI/EOI, TIFF/ARW header, ISO-BMFF `ftyp` for HEIF/MP4) is valid. Then it is published. Any failure → the file is deleted or kept as failed, and the user is told. There are no success toasts before verification [CODE `MediaWriter`, `TransferManager`].

### Media capture and transfer flow

```mermaid
sequenceDiagram
  autonumber
  participant U as User
  participant SC as ShootingController (M13)
  participant CAP as SonyCaptureService (M03)
  participant ARB as PtpArbiter
  participant CAM as Camera
  participant TM as TransferManager (M14)
  participant MW as MediaWriter
  participant DB as TransferDatabase
  U->>SC: shutter
  SC->>CAP: capture()
  CAP->>ARB: USER: 0xD2C1/0xD2C2 press/release
  CAM-->>CAP: ObjectAdded event / 0xD215 > 0x8000
  loop each pending object (RAW then JPEG)
    CAP->>ARB: USER: GetObjectInfo(0xFFFFC001) → name, size
    CAP->>TM: CaptureReceiver.open(IncomingFile)
    TM->>DB: record transfer (pending)
    TM->>MW: create target (IS_PENDING=1)
    CAP->>ARB: USER: GetObject(0xFFFFC001) streamed into VerifyingStream
    MW->>MW: re-read stored file: size + SHA-256 + signature
    alt verified
      MW->>MW: publish (IS_PENDING=0)
      TM->>DB: mark saved (hash, uri)
      TM-->>U: "Saved" with thumbnail
    else mismatch / I/O error
      MW->>MW: abort and delete
      TM->>DB: mark failed (reason)
      TM-->>U: explicit failure, camera copy kept if Dest.+Camera
    end
  end
  Note over ARB: live view paused during the download (same pipe), then resumes
```

## E. Lens and metadata (M15)

| Item | Status | Design |
|---|---|---|
| Body-reported lens functions (aperture, AF/MF, focus drive) | ✔ via body properties | Unchanged. Shown only when the body reports them |
| Lens identity / focal length / aperture range in live session | ✘ | Gated on D10: decode only from a verified source (0x9223 layout or property codes) seen in a real export. Show "Lens: reported by camera" only then |
| Lens model in saved files | ◐ | Read EXIF `LensModel`/`FocalLength` from saved JPEG/HEIF with `exifinterface` (dependency present) [REC]; ARW via its TIFF/EXIF IFD if `ExifInterface` supports the file [UNVERIFIED for ARW] |
| Focus distance, zoom position | ✘ | SDK-only on listed bodies; FX30 not listed for focus position [OFFICIAL S1]. Not offered |
| Lens switches, rings, firmware, correction profiles | ✘ | No documented path. Not offered; explained |
| Sony, Sigma, Tamron, Samyang/Rokinon, Viltrox, Zeiss, Laowa, Tokina | NV | Treated identically: only what the body reports. Manual lenses report nothing [INFERRED background, unverified]. Per-maker behaviour recorded only from H12 exports |

**Rule:** SCAI distinguishes "reported by the camera body" from "not accessible through the camera protocol" in the UI text. It never fills gaps with assumed lens data.

## Feature → module → work package index

| Group | Modules | Work packages ([roadmap](SCAI_FINAL_IMPLEMENTATION_ROADMAP.md)) |
|---|---|---|
| A Monitoring | M07, M08, M09, M12 | WP1–WP5, WP10, WP13 |
| B Photography | M10, M13, M03 | WP3, WP4 (arbiter, property service), H5 |
| C Video | M11, M03 | WP4, H6 |
| D Media | M13, M14 | WP4, WP12 |
| E Lens | M15, M02 | WP15 (gated) |
