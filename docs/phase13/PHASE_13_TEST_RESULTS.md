# Phase 13 — Test results

Full run: `assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks`, 2026-12-13, host
JVM (4 cores). **No result in this file comes from a camera or a phone.**

## 1. Totals

| | Phase 12 | Phase 13 |
|---|---|---|
| Unit + Robolectric tests | 465 | **480** |
| Passed | 464 | **479** |
| Failed | 0 | **0** |
| Skipped | 1 (manual simulator tool) | 1 (same) |

The first Phase 13 full run failed one test: `SonyCapabilityDetectorTest.grantsOnlyWhatTheCameraReports`
expected 10 explained capability decisions, but there are now 12 (the two magnifier decisions). The test was
updated to expect 12 and to assert that neither magnifier capability is granted when the camera does not list
the codes. The next full run passed. An earlier attempt stopped without a result when its shell closed; it was
run again as a tracked task. No test was skipped or weakened.

## 2. New and changed tests

| Test class | Tests | Result | Kind |
|---|---|---|---|
| `core.sony.FocusMagnifierSimTest` | 4 | pass | SIM |
| `core.transfer.TransferHistoryClearTest` | 2 | pass | TEST (SQLite, v1→v2 migration) |
| `core.media.RawPreviewOrientationTest` | 4 | pass | TEST |
| `core.transfer.TransferStatePublishingTest` | 2 (+1) | pass | TEST |
| `core.camera.ControlSupportTest` | 10 (+1, 1 changed) | pass | TEST |
| `core.sony.SonyCapabilityDetectorTest` | changed | pass | TEST |
| `ui.Phase13UiTest` | 3 | pass | Robolectric UI, EN + VI screenshots |

Screenshots: `benchmarks/phase13_control_focus_magnifier_{en,vi}.png` and
`benchmarks/phase13_monitor_stale_settings_{en,vi}.png`. They were reviewed: the row fits a 411 dp phone and the
Vietnamese text wraps without clipping.

## 3. Regression

- All earlier phases' tests (Phases 05–12) pass, including the live-view scheduling, control, capture,
  transfer, monitoring, LUT and library suites.
- Live-view engine benchmark (`benchmarks/engine-after-phase13.txt`, simulator):

| Case | Phase 12 | Phase 13 |
|---|---|---|
| L1 instant camera | 172.6 fps | 175.0 fps |
| L10 33 ms camera, all tools | 29.4 fps, p95 11.5 ms | 29.4 fps, p95 9.6 ms |
| L11 instant camera, all tools | 137.4 fps displayed, 21 % dropped | 160.1 fps displayed, 9 % dropped |

  No regression. The L11 difference is within the host's run-to-run noise (P6-K7); no live-view code was changed.

## 4. Hardware

| Area | Status |
|---|---|
| Focus magnifier on FX30 | **NOT VERIFIED** |
| Live-view pause note on a real download | **NOT VERIFIED** |
| RAW preview orientation with real ARW | **NOT VERIFIED** |
| Database migration on a phone with real history | **NOT VERIFIED** (tested on a v1-schema file in Robolectric) |
