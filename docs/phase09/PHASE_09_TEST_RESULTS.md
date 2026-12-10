# Phase 09 test results

[SIM] = unit or integration test on this computer (controlled test images, SCAI's real pipeline). **No test used a camera or phone. Hardware results are NOT VERIFIED.**

## 1. Totals (final full build)

| | Phase 08 end | Phase 09 end |
|---|---|---|
| Tests | 381 | 398 |
| Passed | 380 | 397 |
| Failed | 0 | 0 |
| Skipped | 1 (manual simulator tool) | 1 (same) |

The 17 new tests are 14 in `MonitoringPhase09Test` and 3 in `MonitoringToolsBenchmark`. `MonitoringPerformanceTest` gained measurements but no new tests.

## 2. New tests

| Test | Area (brief §7) | What it checks | Result |
|---|---|---|---|
| `clipWarningMarksExactlyThePixelsAtOrBeyondTheLevels` | Zebra/threshold | 256-step ramp: every pixel at or above 98 % is red, every pixel at or below 2 % is blue, none in between | Pass |
| `shadowWarningOffAtZeroAndPixelsInBetweenAreUntouched` | Threshold | Shadow level 0 turns the shadow warning off; other overlay pixels are kept | Pass |
| `noiseFilterKeepsEveryMarkOfARealEdge` | Focus peaking | 3 contrasts × 3 sensitivities: filtered marks = unfiltered marks | Pass |
| `noiseFilterRemovesMostIsolatedNoiseMarks` | Focus peaking | Never adds marks; halves or better where marks are sparse (output in §3) | Pass |
| `filteredPeakingIsIdenticalOnOneAndTwoBands` | Multi-thread | Two-thread result = single-thread result = reference | Pass |
| `overlayLayerOrderIsZebraThenClipWarningThenPeaking` | Overlay rendering, multiple tools | Clip warning over zebra, peaking over both; zebra only below the clip level | Pass |
| `clipWarningAloneTurnsOnTheOverlayLayer` | Overlay rendering | Layer turns on; stale marks are cleared on the next frame | Pass |
| `sharpeningLeavesFlatAreasAndAmountZeroUnchanged` | Image processing | Exact | Pass |
| `sharpeningOvershootsAnEdgeByTheExpectedAmount` | Image processing | 100/160 → 70/190 at 50 %; clamped; alpha kept | Pass |
| `sharpeningOnBandsMatchesOnePass` | Multi-thread | Identical | Pass |
| `customFrameGuideUsesTheCustomRatio` | Composition | Custom 2.4:1 and DCI 256:135 areas | Pass |
| `phase09SettingsSurviveJsonAndAreClamped` | Settings, regression | Round trip; old settings get defaults; out-of-range values clamped | Pass |
| `processingWidthNeverScalesUpAndSkipsNearlyEqualSizes` | Pipeline | Width rule | Pass |
| `diagnosticsListOnlyTheToolsThatAreOn` | Diagnostics | – | Pass |
| `MonitoringToolsBenchmark.report` | Performance, multiple tools | 17 scenarios; asserts 0 corrupt frames and 0 steady-state bitmap allocations | Pass |
| `MonitoringToolsBenchmark.stageCosts` | Performance | Stage timings | Pass (informative) |
| `MonitoringToolsBenchmark.togglingToolsWhileRunningStaysBounded` | Memory leak, lifecycle | 60 toggles while frames flow; no lost frames; steady state allocates nothing | Pass |

## 3. Measured accuracy outputs [SIM]

Peaking marks on a 320×200 image with no real edge, unfiltered → filtered:

| Noise | Sensitivity 50 % | Sensitivity 100 % |
|---|---|---|
| Gaussian σ 5 | 0 → 0 | 45 → 8 |
| Gaussian σ 7 | 0 → 0 | 1307 → 609 |
| Gaussian σ 9 | 0 → 0 | 5998 → 4621 |
| Uniform ±16 | 0 → 0 | 6694 → 5040 |
| Uniform ±20 | 0 → 0 | 19032 → 18404 |
| Uniform ±8, ±12 | 0 → 0 | 0 → 0 |

75 % colour bars after a real JPEG round trip, at quality 90, 75 and 50:
- 0 peaking marks inside flat bars, with or without the filter;
- edge marks 310 → 310;
- luma error at bar centres ≤ 1 code;
- vectorscope offset ≤ 2 px.

## 4. Existing tests re-run (regression)

All passed unchanged:
- `MonitoringAccuracyTest`: luma, histograms, waveform, parade, vectorscope, false colour, zebra, peaking, exposure, LUT, anamorphic.
- `MonitoringPerformanceTest`, including 0.1 KB per frame allocation with all tools on.
- `GuideGeometryTest`, `LiveViewGeometryTest`, `LiveViewHandoffTest`.
- The whole Phase 05–08 suite (camera, control, transfer, storage).

`LiveViewSchedulingSimTest`, the test that failed once in Phase 08 (P8-K10), passed in this build.

## 5. Static analysis and build

- Lint: 0 errors, 50 warnings (unchanged).
- Build: see the [build report](PHASE_09_BUILD_REPORT.md).

## 6. Not tested

| Item | Status |
|---|---|
| Every tool on the FX30 / your phone | **NOT VERIFIED** |
| New UI controls, rendered | Compiled only. There is no Compose UI test dependency, and none was added |
| Screen lock behaviour | Compiled only |
| Phone CPU / GPU usage | **NOT VERIFIED** |
