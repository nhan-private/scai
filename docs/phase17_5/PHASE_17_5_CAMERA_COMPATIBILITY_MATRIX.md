# Phase 17.5 — Camera compatibility matrix

The full per-model table (83 bodies, connections and features) is unchanged and remains in
`docs/phase15/PHASE_15_CAMERA_COMPATIBILITY_MATRIX.md`. This document gives the Phase 17.5 verification labels
and the feature deltas.

**Labels used:** DOCUMENTED SUPPORT · SOFTWARE VERIFIED · SIMULATED TEST ONLY · HARDWARE VERIFIED · NOT VERIFIED ·
UNSUPPORTED.

## 1. Overall per model

| Level | Models |
|---|---|
| HARDWARE VERIFIED | **0** |
| DOCUMENTED SUPPORT | 83 (every database entry; Sony documentation lists the connection/feature) |
| NOT VERIFIED | any model string not in the database |

No model moved level in Phase 17.5: there was no hardware.

## 2. Priority models

| Model | Gen | USB PC Remote | Wi-Fi | Live view | Named settings (17.5) | ARW decode (17.5) | Log false colour (17.5) | Notes |
|---|---|---|---|---|---|---|---|---|
| FX30 | Creators | DOC | DOC (PTP/IP) | DOC | SOFTWARE VERIFIED / HW NOT VERIFIED | SOFTWARE VERIFIED (synthetic) | SOFTWARE VERIFIED | Primary test body (hardware plan steps 1–13) |
| FX3 | Creators | DOC | DOC | DOC | same | same | same | SDK: firmware 2.00 or later (S1) |
| FX6 | Creators | — | — | — | n/a | n/a | n/a (no remote live view) | Card import over USB only |
| α1 / α1 II | Creators | DOC | DOC | DOC | same | same | same | |
| α7 IV / α7 V / α7S III / α7R V | Creators | DOC | DOC | DOC | same | same | same | |
| α9 III | Creators | DOC | DOC | DOC | same | same | same | |
| α6700 | Creators | DOC | DOC | DOC | same | same | same | |
| α7 III / α9 / α9 II / α6400 / α6600 | PC Remote | DOC | DOC (Remote API) | DOC | USB only | same | applies when the body outputs S-Log3 | Wi-Fi: JPEG only |
| α6000 / α7 II | Remote API | DOC | DOC (Remote API) | DOC | USB only | older ARW layouts not tested; any unsupported layout is refused with the embedded preview shown | — | |

## 3. Feature status after Phase 17.5 (all bodies)

| Feature | Status |
|---|---|
| Connection, live view, controls, capture, transfer | DOCUMENTED SUPPORT + SIMULATED TEST ONLY; HW NOT VERIFIED |
| Value names for 11 Sony properties | SOFTWARE VERIFIED (decode of libgphoto2 numbers) |
| Picture Profile / Recording setting / File format names | NOT VERIFIED (raw codes until step 10) |
| S-Log / S-Cinetone / Cine EI / Base ISO / S&Q rate control | UNSUPPORTED without S3 |
| AEL | UNSUPPORTED (deferred, D17.5-4) |
| ARW decode (uncompressed 16-bit, cRAW) | SOFTWARE VERIFIED on synthetic files |
| ARW lossless / packed 12-bit / tiled | UNSUPPORTED (embedded preview shown) |
| AVCHD playback | SOFTWARE VERIFIED (repack); phone decode NOT VERIFIED |
| MXF / ProRes / R3D / BRAW playback | UNSUPPORTED on Android platform |
| Lens name live | UNSUPPORTED (0x9223 layout unknown); from EXIF: SIMULATED TEST ONLY |
