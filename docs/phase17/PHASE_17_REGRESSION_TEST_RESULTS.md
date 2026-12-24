# Phase 17 — Regression test results

Full build `full-17.log`, code commit `b446852`, 2026-12-15, 4-core build host. Software-level only (JUnit,
Robolectric, simulated Sony camera). **No physical hardware.**

| Item | Result |
|---|---|
| All unit + integration tests | **533 run, 0 failed, 0 errors, 2 skipped** |
| Skipped | `SimulatorServer` (manual tool, every phase); `phase10LutLibraryDialog` (P15-K8, environment) |
| New in Phase 17 (8) | `TranslationCoverageTest` 1, `LutPreviewSourceTest` 3, `CrossModuleQaTest` 2, `ManifestSecurityTest` 2: all pass |
| Phase 16 baseline | 525 → 533 (+8), no previously passing test now fails |
| Phase 16 security intact | `LocalAddressTest` 8, `ConnectionRecoveryTest` 4, `MemoryTrimTest` 2: pass |
| Camera control / capture / video / transfer / library / lifecycle suites | pass (unchanged from Phase 16) |
| Lint | 0 errors, 52 warnings (same count as Phase 16), 9 hints. `DataExtractionRules` now only asks for `fullBackupContent` on API 29–30, where `allowBackup="false"` already disables backup and transfer: informational, no effect |

## Phase 14 performance check (median of 5, `benchmarks/pipeline-phase17-median5.txt`)

| Scenario | Phase 14 final run: proc ms | Phase 17 run: proc ms | fps (paced 30) |
|---|---|---|---|
| B0 no tools | 3.3 | 2.0 | 30.0 |
| T2 LUT 33³ + sharpening | 24.0 | 12.1 | 30.3 |
| H1 everything | 20.9 | 12.0 | 30.3 |
| P9 everything + LUT | 28.2 | 15.1 | 30.3 |

All scenarios keep the paced 30 fps. Today's per-frame times are lower than the Phase 14 recording, but Phase 17
changed no pipeline performance code (only a boolean flag on `MonitorFrame`). The difference is host load
(the Phase 14 figures were taken on a busier host), **not an improvement**. Conclusion: no regression. Phone numbers remain
NOT VERIFIED.
