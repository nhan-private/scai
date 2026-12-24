# Phase 15 — Hardware testing report

SCAI 0.6.2-beta (versionCode 10) · branch `claude/admiring-franklin-822ujj` · 2026-12-15

## 1. Summary

**No physical camera and no Android phone were available in Phase 15.** The work ran in a cloud
build container with no USB devices, no Wi-Fi radio, no Bluetooth and no attached user machine.
Therefore:

| Question | Answer |
|---|---|
| Models physically tested | **None** |
| Models verified through documentation only (DOCUMENTED SUPPORT) | All 83 database entries (generated matrix) — each has at least one documented usable path; no model reaches a higher level |
| Models with no usable remote protocol (remote rows UNSUPPORTED) | FR7 (HDMI only), FX6 (MTP + HDMI only), the Handycam FDR-AX43A and the legacy bodies; their card-import or HDMI rows are still DOCUMENTED SUPPORT |
| Models not in the database (NOT VERIFIED) | Any model string SCAI does not know, e.g. a future "ILCE-9M4" |
| Hardware-verified features | **None** — every hardware result is NOT VERIFIED |
| Software-verified protocol paths | Sony PTP over PTP/IP (Creators-era absolute settings and PC-Remote-era step settings), PTP MTP card mode, Camera Remote API (HTTP) — against SCAI's simulators only |

Nothing in this phase was "tested on a camera". No arbitrary or undocumented command was sent to
any device (there was none).

## 2. Phase gate

The brief asks for explicit approval of Phase 14 before starting. The user sent the Phase 15 brief
instead of an approval message; as in Phases 07–14, the brief was taken as approval. Phase 14's
state was checked before work started: commits `d238970` … `3cd0994` on the branch, a successful
signed full build (488 tests, 0 failures), and 11 reports in `docs/phase14/`.

## 3. What was done instead of hardware testing

| Work | Evidence level | Where |
|---|---|---|
| Six-category evidence model (FULLY VERIFIED … UNSUPPORTED) in code; the matrix is generated from the app's own tables | CODE + TEST | `core/compat/EvidenceLevel.kt`, `CompatibilityMatrixExportTest` |
| Defect P15-D1 found and fixed: unknown model strings were matched to older models by prefix (α7 V → α7 of 2013) | TEST | `CameraDatabase.find`, `CameraIdentificationTest` |
| α7 V (ILCE-7M5) added from Sony's Help Guide | DOC-SONY | helpguide.sony.net/ilc/2540 (fetched 2026-12-15) |
| Diagnostics export importer: turns a user's export into a per-model evidence record | CODE + TEST | `HardwareEvidence.parse`, `EvidenceClassifierTest` |
| Multi-generation simulator personas (FX30-like, α7 III-like step-only, FX3 with dropped link, unknown model) through the full SCAI path | SIM | `MultiGenerationPersonaSimTest` |
| Per-model hardware procedures with result tables pre-marked NOT VERIFIED | Procedure | `PHASE_15_NEXT_PHASE_HANDOFF.md` §2 |

## 4. Hardware test log

| Date | Camera | Firmware | Phone / Android | Connection | Result |
|---|---|---|---|---|---|
| — | — | — | — | — | No hardware session took place in Phase 15 |

When the user sends diagnostics exports, each becomes a row here, and only then can a matrix row
move above DOCUMENTED SUPPORT (see §5).

## 5. How a hardware result enters the matrix

1. The user runs a procedure from the handoff and exports diagnostics (Settings → Diagnostics → Export).
2. The export is stored under `docs/evidence/<date>-<model>-<connection>.txt`.
3. `HardwareEvidence.parse` reads it: model, firmware, connection, phone, live-view counters, device
   health. `problems()` lists reasons it cannot be used (no model, unknown model, no firmware, fewer
   than 20 frames displayed).
4. A person (not the parser) records each observed outcome as a `HardwareResult` in
   `HardwareResults.ALL` with the export file name. The parser offers one objective check only:
   live view reached the screen (≥ 20 frames displayed, no corrupt frames, presented fps > 0).
5. `EvidenceClassifier` then reports that row as FULLY VERIFIED / PARTIALLY VERIFIED / UNSUPPORTED,
   and the regenerated matrix shows it.

A diagnostics export proves what SCAI measured on the phone. Statements about what the camera did
(e.g. "the ISO on the body changed") still come from the person running the test.
