# Phase 15 — Lens compatibility report

**No lens was tested.** No camera body or lens was available, so every brand below is
**NOT VERIFIED** for every field.

## 1. What SCAI can read about a lens today

| Source | Fields | Status |
|---|---|---|
| Live session (PTP) | Current aperture (F-number property 0x5007) as the camera reports it; focal length and lens name: **not read** | Aperture: SOFTWARE VERIFIED (simulator). Lens name / focal length: not implemented — Sony's lens property layout (0x9223 and related) is not documented (decision D10) |
| Saved photo (EXIF, after transfer) | `LensModel`, `FNumber`, `FocalLength`, `FocalLengthIn35mmFilm`, `Make`, `Model` | CODE + TEST with generated files; never with a file from a real body |
| Sony maker note | Lens ID, focus distance, etc. | Not read (Phase 12 decision) |
| Live session (Remote API) | None | — |

`CameraProfile.lens` is always null for a live session today. SCAI never shows a lens it was not told about.

## 2. Third-party lenses

What reaches SCAI is whatever the **camera body** writes into EXIF or reports as a property; SCAI
has no lens protocol of its own.

| Brand | Lens name in EXIF | Focal length in EXIF | Aperture | Notes |
|---|---|---|---|---|
| Sony | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | Expected to be written by the body for E-mount lenses (expectation, not tested) |
| Sigma | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | |
| Tamron | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | |
| Samyang / Rokinon | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | Manual-focus models have no electronic contacts: expect no lens data |
| Viltrox | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | |
| Zeiss | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | Manual Loxia/Batis differ |
| Laowa | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | Many models are manual with no contacts |
| Tokina | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | |

## 3. Lens control

SCAI has **no direct electronic lens control**. It can ask the camera body to set the aperture
(when the body lists it as writable) and to drive focus in steps (MF drive) or touch AF; the body
decides how its lens responds. No claim is made that any lens responds to these requests.

## 4. Hardware procedure (per lens)

On the FX30 (or another body), USB Remote Shooting, for each available lens:
1. Note brand, model and firmware of the lens.
2. In SCAI, change aperture across its range; record whether the camera and SCAI show the same value.
3. Take one JPEG + RAW from SCAI. Open it in SCAI's library → Info: record Lens, Focal length, Aperture.
4. Compare with the camera's own playback info.
5. Record results in the table above (one row per lens model), with the export file name.
