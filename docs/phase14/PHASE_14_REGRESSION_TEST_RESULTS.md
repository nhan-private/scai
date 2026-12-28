# Phase 14 — Regression test results

Final full build at commit `d0d94d7` (source), run with `--rerun-tasks`:
`assembleDebug assembleRelease testDebugUnitTest lintDebug`. **BUILD SUCCESSFUL in 18 m 31 s.**

**No test ran on a phone or camera.** Unit, Robolectric and simulator tests only; every hardware result is
NOT VERIFIED.

## Totals

| | Phase 13 | Phase 14 |
|---|---|---|
| Test classes | 80 | 84 (4 new) |
| Tests | 480 | **488** |
| Failed | 0 | **0** |
| Skipped | 1 (manual simulator tool `SimulatorServer.serve`) | 1 (same) |

Tests per area (Phase 14 build): core.sony 90, core.analysis 74, domain 63, core.live 46, core.transfer
34, ui 32, core.camera 30, core.ptp 23, core.media 22, core.diag 19, core.compat 15, core.log 13,
core.connection 12, core.remoteapi 7, core.error 6, integration 2.

## New in Phase 14 (8 tests)

| Test | What it checks | Result |
|---|---|---|
| `Phase14PipelineEquivalenceTest.jpegPathShowsExactlyTheReferenceChain` | Shown picture = decode → tone/LUT → sharpen, pixel for pixel, 7 configurations (sharpening only; S-Log3 with and without sharpening; S-Log3 + sharpening with scopes on the camera signal; peaking + zebra + sharpening; LUT 80 % + sharpening + scopes; LUT only) | Pass |
| `Phase14PipelineEquivalenceTest.argbPathShowsExactlyTheReferenceChain` | Same for the UVC path, 4 configurations | Pass |
| `LongSessionSoakTest.repeatedSessionsReleaseThreadsFilesAndMemory` | 25 × connect → live view, everything on → disconnect (SIM): threads, files, heap stable; every session ≥ 9 frames; 0 corrupt | Pass (threads 40 → 41, files 272 → 271, heap 111.4 → 111.5 MB in the build) |
| `DeviceHealthTest` (3) | Rates from two samples; `na` for missing values; no battery rate when charging or under 10 min; battery broadcast read | Pass |
| `ToolKernelBenchmark.report` | Kernel timing (report only) | Pass |
| `MonitoringToolsBenchmark.phase14Report` | Interleaved scenarios; asserts no corrupt frame and no steady-state bitmap allocation in each | Pass |

## Regression areas the brief lists

| Area | Covered by (all passing) |
|---|---|
| Camera connection and live-view lifecycle | `LiveViewHandoffTest`, `LiveViewTelemetrySimTest`, `LiveViewEngineBenchmark` (L1–L11 incl. dropouts), `PtpPullSchedulerTest`, the new soak test |
| Photo and video controls | `SonyPtpCameraSimulationTest`, `ControlDuringLiveViewSimTest`, `FocusMagnifierSimTest`, `ControlSupportTest`, domain workflow and preset tests |
| Media transfer and storage | `TransferManager*`, `TransferHistoryClearTest`, `CaptureDuringLiveViewSimTest`, card large-file test, library tests |
| Monitoring and scopes | `MonitoringAccuracyTest`, `MonitoringPhase09Test`, `Phase10ScopesLutTest`, `Phase10LutLibraryTest`, `AnalysisTest`, the new equivalence test |
| Memory leaks and cleanup | `togglingToolsWhileRunningStaysBounded` (no steady-state allocation), new soak test, Phase 08 96 MB transfer memory test |
| UI | `Phase11*`, `Phase12*`, `Phase13UiTest` Compose tests (no UI change in Phase 14) |

## Benchmarks against the previous baseline

* Live view engine (SIM): Phase 13 code and Phase 14 code on the same day give the same results (L11
  102.8 vs 103.0 fps displayed; L10 latency p50 10.0 vs 10.3 ms) — no regression. See the
  [live view benchmarks](PHASE_14_LIVE_VIEW_BENCHMARKS.md).
* Monitoring pipeline: interleaved medians of 5 before and after; heavy combinations 20–27 % faster, single
  tools unchanged. See the [optimization report](PHASE_14_PERFORMANCE_OPTIMIZATION_REPORT.md).
* Benchmark numbers printed during the full build itself are noisy (single pass, other tasks running);
  they are kept for reference only:
  [`benchmarks/pipeline-single-pass-during-final-build.txt`](benchmarks/pipeline-single-pass-during-final-build.txt),
  [`benchmarks/tool-kernels-during-final-build.txt`](benchmarks/tool-kernels-during-final-build.txt).

## Static analysis

Lint: **0 errors, 51 warnings, 9 hints** — unchanged from Phase 13.

## Failures during the phase

None in the final builds. The first Phase 14 full build (commit `d238970`, before the peaking change) was
also successful (488 tests, 0 failed). No test was skipped, disabled or relaxed to make a build pass.
