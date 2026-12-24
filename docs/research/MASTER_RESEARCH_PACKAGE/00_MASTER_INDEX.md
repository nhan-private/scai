# SCAI master research package: index

Consolidated 2026-12-05. **This package is documentation only.** No application code was changed to produce it.
It consolidates the 40 original Markdown documents and 2 benchmark outputs. The originals are untouched and remain the full record. Each file here links back to the originals for detail.

**Phase status:** Phases 0–03 (STEP 0–10, research, validation, live-view research) are complete. **Phase 04 (Final Architecture Design) has NOT started and is NOT approved.**

## Evidence tags (used in every file)

| Tag | Meaning | Maps from older labels |
|---|---|---|
| **OFFICIAL** | Stated in Sony or Android/AOSP documentation that was actually read (URL given) | [OFF], "Official", "Verified" (research docs), V-verdict "Confirmed" |
| **VERIFIED** | Confirmed **in this repository**: code reading, a passing unit/simulator test, a build, or the emulator install test. **Never used for real-camera behaviour.** | [Code], [MEAS] when the claim is only about SCAI's own code |
| **OBSERVED** | Seen but not reproducible here: the user's own hardware reports, third-party READMEs and forum posts, and host/simulator measurements of camera-dependent behaviour | [COMM], [MEAS] (simulator/host), user report |
| **INFERRED** | Reasoned from the evidence; not stated anywhere | [EST] |
| **UNVERIFIED** | A hypothesis, search snippet only, or a claim with no source | [HYP], [SNIP], "Unknown" |

**Hardware truth:** SCAI has **never** been run against a real Sony camera or on a physical phone by the developer (Claude). The only Android runtime used was an Android 10 x86_64 emulator against a simulated camera (STEP 10). The ~4 fps FX30 live view, and the low fps on other models, come from the **user's reports** (OBSERVED). They were not measured here.

## Files and reading order

| # | File | Contents | Read when |
|---|---|---|---|
| 1 | [09_NEXT_PHASE_HANDOFF.md](09_NEXT_PHASE_HANDOFF.md) | Status, done/not done, next steps, documents required before Phase 04, fresh-session instructions | **First, always** |
| 2 | [01_PROJECT_REQUIREMENTS.md](01_PROJECT_REQUIREMENTS.md) | User's goals, STEP 0–10 requirements, standing rules | Before any work |
| 3 | [08_UNRESOLVED_QUESTIONS_AND_RISKS.md](08_UNRESOLVED_QUESTIONS_AND_RISKS.md) | Open bugs, risks, hypotheses, contradictions | Before any design |
| 4 | [02_SONY_COMPATIBILITY_AND_PROTOCOLS.md](02_SONY_COMPATIBILITY_AND_PROTOCOLS.md) | Sony protocols, SDK/Command, FX30 facts, model families | Connectivity/protocol work |
| 5 | [03_LIVE_VIEW_PERFORMANCE_RESEARCH.md](03_LIVE_VIEW_PERFORMANCE_RESEARCH.md) | 4 fps diagnosis, benchmarks, Monitor+, options A/B/C, targets | Live-view work |
| 6 | [04_ANDROID_TECHNICAL_CONSTRAINTS.md](04_ANDROID_TECHNICAL_CONSTRAINTS.md) | USB/Wi-Fi/BLE/storage/background/UVC/rendering constraints | Any Android-side design |
| 7 | [05_FEATURE_AND_LENS_COMPATIBILITY.md](05_FEATURE_AND_LENS_COMPATIBILITY.md) | Feature-by-feature support status, lens layers | Feature scoping |
| 8 | [06_EXISTING_CODEBASE_AUDIT.md](06_EXISTING_CODEBASE_AUDIT.md) | Architecture, components, bug history, gaps in code | Before touching code |
| 9 | [07_TEST_RESULTS_AND_VERIFICATION.md](07_TEST_RESULTS_AND_VERIFICATION.md) | What was tested, how, and what never was | Before claiming anything works |

## Status at a glance

| Area | Status | Tag |
|---|---|---|
| App | 0.5.2-beta (versionCode 7), signed release APK built; lint 0 errors | VERIFIED |
| Automated tests | 256 total: 255 pass, 1 skipped by design, 0 fail (last full run, 0.5.2) | VERIFIED |
| Real camera compatibility (any model) | **Not verified** | — |
| FX30 live view | ~4 fps (user report); root cause **not confirmed** | OBSERVED |
| Leading hypothesis for 4 fps | Fixed 250 ms retry on non-OK replies (R1) | UNVERIFIED (mechanism reproduced in simulator) |
| Wi-Fi PTP/IP on FX30 | Access Authen. (SSH) not supported by SCAI | OFFICIAL (SSH) / VERIFIED (code lacks it) |
| Release readiness | **Not production-ready**: camera functions unverified | — |

## Original documents (all preserved, 40 .md files)

- **Root:** [README.md](../../../README.md), [RELEASE_NOTES.md](../../../RELEASE_NOTES.md)
- **Project (`docs/`):** [AUDIT_STEP0](../../AUDIT_STEP0.md), [AUDIT_0.3.0](../../AUDIT_0.3.0.md), [STEP1_FOUNDATION](../../STEP1_FOUNDATION.md), [ARCHITECTURE](../../ARCHITECTURE.md), [CONNECTIVITY](../../CONNECTIVITY.md), [LIVE_VIEW](../../LIVE_VIEW.md), [PHOTO_CONTROLS](../../PHOTO_CONTROLS.md), [VIDEO_CONTROLS](../../VIDEO_CONTROLS.md), [MONITORING](../../MONITORING.md), [MEDIA](../../MEDIA.md), [UI_DESIGN](../../UI_DESIGN.md), [INTEGRATION](../../INTEGRATION.md), [RELEASE](../../RELEASE.md), [TESTING](../../TESTING.md), [COMPATIBILITY](../../COMPATIBILITY.md), [KNOWN_LIMITATIONS](../../KNOWN_LIMITATIONS.md)
- **Ecosystem research (`docs/research/`, 2026-12-01):** [README](../README.md), [SONY_OFFICIAL_DOCUMENTATION_INDEX](../SONY_OFFICIAL_DOCUMENTATION_INDEX.md), [SONY_CONNECTION_PROTOCOL_RESEARCH](../SONY_CONNECTION_PROTOCOL_RESEARCH.md), [SONY_CAMERA_COMPATIBILITY_MATRIX](../SONY_CAMERA_COMPATIBILITY_MATRIX.md), [SONY_LENS_ECOSYSTEM_COMPATIBILITY](../SONY_LENS_ECOSYSTEM_COMPATIBILITY.md), [ANDROID_INTEGRATION_REQUIREMENTS](../ANDROID_INTEGRATION_REQUIREMENTS.md), [SCAI_CURRENT_COMPATIBILITY_GAP_ANALYSIS](../SCAI_CURRENT_COMPATIBILITY_GAP_ANALYSIS.md), [RECOMMENDED_SCAI_ARCHITECTURE](../RECOMMENDED_SCAI_ARCHITECTURE.md), [RESEARCH_LIMITATIONS_AND_UNVERIFIED_FEATURES](../RESEARCH_LIMITATIONS_AND_UNVERIFIED_FEATURES.md), [VALIDATION_REPORT](../VALIDATION_REPORT.md), [CORRECTION_PLAN](../CORRECTION_PLAN.md), [PHASE1_DIAGNOSTICS](../PHASE1_DIAGNOSTICS.md), [LIVE_VIEW_FPS_DIAGNOSIS](../LIVE_VIEW_FPS_DIAGNOSIS.md), [LIVE_VIEW_MULTI_MODEL_INVESTIGATION](../LIVE_VIEW_MULTI_MODEL_INVESTIGATION.md)
- **Benchmark outputs:** [LIVE_VIEW_BENCHMARK_OUTPUT.txt](../LIVE_VIEW_BENCHMARK_OUTPUT.txt), [LIVE_VIEW_PATHS_BENCHMARK_OUTPUT.txt](../LIVE_VIEW_PATHS_BENCHMARK_OUTPUT.txt)
- **Live-view research (`docs/liveview/`, 2026-12-05):** [README](../../liveview/README.md), [SCAI_LIVE_VIEW_TECHNOLOGY_COMPARISON](../../liveview/SCAI_LIVE_VIEW_TECHNOLOGY_COMPARISON.md), [SONY_MULTI_CAMERA_PROTOCOL_MATRIX](../../liveview/SONY_MULTI_CAMERA_PROTOCOL_MATRIX.md), [ANDROID_LIVE_VIEW_ENGINE_DESIGN](../../liveview/ANDROID_LIVE_VIEW_ENGINE_DESIGN.md), [SCAI_LIVE_VIEW_ARCHITECTURE_PROPOSAL](../../liveview/SCAI_LIVE_VIEW_ARCHITECTURE_PROPOSAL.md), [LIVE_VIEW_PERFORMANCE_TARGETS](../../liveview/LIVE_VIEW_PERFORMANCE_TARGETS.md), [IMPLEMENTATION_ROADMAP](../../liveview/IMPLEMENTATION_ROADMAP.md), [TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS](../../liveview/TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS.md)
- **Images:** `docs/screenshots/` (10 PNGs: Robolectric renders and 2 emulator screenshots)

**Missing or unreadable:** none in the repository. All 40 files were readable. Sources that could **not be reached** during the research are listed in [08 §5](08_UNRESOLVED_QUESTIONS_AND_RISKS.md#5-sources-that-could-not-be-read).

## Source ID families (the original source tables hold full URLs)

- **S1–S10** (Sony): [SONY_OFFICIAL_DOCUMENTATION_INDEX](../SONY_OFFICIAL_DOCUMENTATION_INDEX.md) and [liveview/README](../../liveview/README.md#sources)
- **A1–A17** (Android/AOSP): A1–A8 in [ANDROID_INTEGRATION_REQUIREMENTS](../ANDROID_INTEGRATION_REQUIREMENTS.md) and the documentation index; A9–A17 in [liveview/README](../../liveview/README.md#sources)
- **C1–C10** (community/third-party): same two tables. There is no C5 (a numbering gap in the originals); C1b exists
- **M1–M2:** benchmark outputs
- **V1–V21:** [VALIDATION_REPORT](../VALIDATION_REPORT.md)
- **G1–G17:** [GAP_ANALYSIS](../SCAI_CURRENT_COMPATIBILITY_GAP_ANALYSIS.md)
- **F1–F9, H1–H12:** [CORRECTION_PLAN](../CORRECTION_PLAN.md)
- **E1–E7:** M1
- **R1–R6, U1–U7, K1–K8:** [liveview risks](../../liveview/TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS.md)
- **B1–B12:** [AUDIT_STEP0](../../AUDIT_STEP0.md)
