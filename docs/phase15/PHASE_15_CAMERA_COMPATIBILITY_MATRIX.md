# Phase 15 — Camera compatibility matrix

**Physical hardware: no model has been tested. No cell is FULLY VERIFIED or PARTIALLY VERIFIED.**

The table is generated from SCAI's own data (`CameraDatabase` + `EvidenceClassifier`) by
`CompatibilityMatrixExportTest`; the raw output is `benchmarks/compatibility-matrix.md`. It is the
same data the Connect screen shows.

## Status categories

| Category | Meaning | Where it can appear |
|---|---|---|
| FULLY VERIFIED | Tested successfully on physical hardware | Only from a `HardwareResult` with an export file (none yet) |
| PARTIALLY VERIFIED | Some functions tested on hardware, others not | Same |
| DOCUMENTED SUPPORT (shown "DOC") | Sony documentation lists it; not physically tested | Model, connection and feature cells |
| SOFTWARE VERIFIED | SCAI's code path passed simulator/unit tests | Protocol paths only (connection report §1), never a model |
| NOT VERIFIED | Insufficient evidence | Unknown model strings |
| UNSUPPORTED (shown "—") | Documented incompatibility: the connection is not offered by the body, or the protocol cannot carry the feature | Connection and feature cells |

Firmware column: no firmware has been tested; documented firmware prerequisites (e.g. "USB
Streaming: 2.00") are in the Connect screen's model detail. Evidence for every DOC cell: Sony Help
Guides, Sony Camera Remote API list, libgphoto2 (Phase 01–03 research) and, for the α7 V, its Help
Guide fetched 2026-12-15. Test date for hardware: none.

## Summary

| Overall level | Models |
|---|---|
| FULLY VERIFIED | 0 |
| PARTIALLY VERIFIED | 0 |
| DOCUMENTED SUPPORT | 83 (every database entry) |
| NOT VERIFIED | any model string not in the database |

## Priority models (excerpt; columns as in the full table)

| Code | Model | Gen | USB PC Remote | USB MTP | USB Streaming | Wi-Fi PTP/IP | Wi-Fi Remote API | Bluetooth | Live view | Exposure | Picture Profile | Touch AF | Movie rec | Card import |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| ILME-FX30 | FX30 | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILME-FX3 | FX3 | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILME-FX2 | FX2 | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILME-FX6V | FX6 | CREATORS | — | DOC | — | — | — | — | — | — | — | — | — | DOC |
| ILCE-1M2 | α1 II | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILCE-1 | α1 | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILCE-7M5 | α7 V | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILCE-7M4 | α7 IV | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILCE-7M3 | α7 III | PC_REMOTE | DOC | DOC | — | — | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC |
| ILCE-7SM3 | α7S III | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILCE-7RM5 | α7R V | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILCE-9M3 | α9 III | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILCE-9M2 | α9 II | PC_REMOTE | DOC | DOC | — | — | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC |
| ILCE-9 | α9 | PC_REMOTE | DOC | DOC | — | — | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC |
| ILCE-6700 | α6700 | CREATORS | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC | DOC | DOC | DOC | DOC |
| ILCE-6600 | α6600 | PC_REMOTE | DOC | DOC | — | — | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC |
| ILCE-6400 | α6400 | PC_REMOTE | DOC | DOC | — | — | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC |
| ILCE-6000 | α6000 | REMOTE_API | DOC | DOC | — | — | DOC | — | DOC | DOC | — | DOC | DOC | DOC |
| ILCE-7M2 | α7 II | REMOTE_API | DOC | DOC | — | — | DOC | — | DOC | DOC | — | DOC | DOC | DOC |
| DSC-RX100M7 | RX100 VII | PC_REMOTE | DOC | DOC | — | — | DOC | DOC | DOC | DOC | — | DOC | DOC | DOC |
| SLT-A99V | SLT-A99V | LEGACY | DOC | DOC | — | — | — | — | DOC | DOC | — | DOC | DOC | DOC |

## Full table

See `benchmarks/compatibility-matrix.md` (83 rows: code, model, generation, year, overall level,
six connections, six features).

## Known limitations per family

| Family | Limitation (documented) |
|---|---|
| Creators era | Wi-Fi works with SCAI only with access authentication off; USB Streaming carries no camera control; FX30: card slot 1 only in MTP mode |
| FX6, FR7 | No Sony remote protocol SCAI can use (FX6: card import over USB; FR7: none) |
| PC Remote era | Wi-Fi uses the Remote API (JPEG only, 2 MP postview unless "Original" is offered); no Wi-Fi PTP/IP |
| Remote API era | Settings over USB change in steps; Wi-Fi needs the Smart Remote app on some bodies |
| All | Picture profile / record setting codes are shown raw; Cine EI, base ISO, S&Q rate not controllable; lens name not read live |
