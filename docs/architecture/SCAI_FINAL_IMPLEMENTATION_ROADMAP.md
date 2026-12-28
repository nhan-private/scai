# SCAI final implementation roadmap (Phase 05 plan)

Part of the [Phase 04 architecture](SCAI_FINAL_SYSTEM_ARCHITECTURE.md). Nothing here has started. **Phase 05 needs explicit approval**, and each work package (WP) needs its own approval. This replaces the ordering of [CORRECTION_PLAN §4–5](../research/CORRECTION_PLAN.md) and [liveview/IMPLEMENTATION_ROADMAP](../liveview/IMPLEMENTATION_ROADMAP.md). Their content is merged here (mapping in §4).

**Every WP ends with:**
1. Unit + simulator tests for the change.
2. The full check `assembleDebug assembleRelease testDebugUnitTest lintDebug`.
3. A regression run of the existing 256 tests.
4. A bug table (Critical/High/Medium/Low).
5. A report.

A WP is **not complete while a Critical bug it introduced or touched is open**. Every behaviour change sits behind a flag with the old path kept until hardware evidence confirms the new one ([migration §4](SCAI_MIGRATION_AND_ROLLBACK_PLAN.md#4-rollback-mechanisms)).

## 1. Ordered work packages

| WP | Content | Modules | Depends on | Hardware needed to start | Acceptance (measurable; detail in [testing](SCAI_TESTING_STRATEGY.md)) |
|---|---|---|---|---|---|
| **WP0** | Safety net. **Scripted-fault simulator**: reply-code scripts, frame period, duplicate frames, no-JPEG replies, slow 0x9209, event storms, disconnects. Baseline benchmark run recorded. Feature-flag plumbing | test infra, M17 | – | No | Baseline numbers for E1–E7 reproduced. No app behaviour change |
| **WP1** | **PTP pull scheduler + reply classifier** inside `SonyPtpCamera.liveView()` (later moved into `PtpPullSource` by WP6). Removes fixed 250/60 ms waits, the no-JPEG busy loop and the unpaced spin. Per-class counters | M07, M03, M17 | WP0 | No | T-LV-1..3 |
| **WP2** | **Telemetry v2 + limiting-stage classifier + export v2** (`key=value` section) | M17 | WP1 | No | T-DG-1..3 |
| **WP3** | **PtpArbiter**: dedicated `ptp-io` thread, LIVE/USER/HOUSEKEEPING lanes, deadlines; `PtpSession.exclusive` becomes a USER-lane alias | M04 | WP0 | No | T-LV-4; all capture/burst/bracket/REC tests green; T-AR-1..3 |
| **WP4** | **SonyPropertyService / SonyCaptureService** split. Event-driven, coalesced 0x9209 refresh; backup poll 2 s during live view (D3); drain on ObjectAdded / 0xD215 instead of a full-table poll every 120–250 ms | M03, M13 | WP3 | No | T-LV-5; property/capture regression suites |
| **WP5** | **Reception/decoding/presentation**: `FrameBufferPool`, zero-copy sink, latest-frame mailbox, present-before-analyse, analysis worker, `inSampleSize`, adaptive `processingWidth` | M08, M09 | WP1 | No | T-LV-6..8 |
| — | **Release 0.6.0-beta** (WP0–WP5) for the user's hardware evidence | | | | Signed APK; diagnostics export v2 |
| **WP9** | **Hardware evidence round 1 (user)**: H1–H8 on the FX30 (+ other affected bodies), Monitor+ black-box benchmark, phone capability facts. Claude analyses the exports → `docs/evidence/EVIDENCE_ANALYSIS_*.md`; classifier thresholds calibrated | – | 0.6.0 | **Yes** | R1–R6 each confirmed/rejected with data |
| **WP6** | **LiveViewEngine + FrameSource** refactor (PTP pull, Remote API push with buffer reuse, UVC) beneath `LiveViewController`; `LiveViewProfile` learned per session | M07 | WP1, WP5 | No (WP9 informs parameters) | T-LV-1..8 still pass; Remote API parser tests |
| **WP7** | **CameraProfile + CompatibilityRegistry** (JSON asset, four states, sources); `CameraDatabase` migrated (all NOT_VERIFIED); "~VGA–XGA" removed; UI shows states honestly | M02 | WP2 | No | T-CP-1..4 |
| **WP8** | **PreconditionChecker + unified error taxonomy** (phone paired, playback, no card / save destination, USB Streaming active, USB 2 link, Access Authen. rejection) | M16, M01 | WP7 | No (messages from Sony docs); H7 confirms | T-ER-1..2; H7 |
| **WP14** | **Per-camera adaptation** from WP9 data: verified overrides; P-A GetObjectInfo probe; P-B readiness gate (0xD221); P-C quality (0xD26A); Remote API size fallback; SDIO level decision (D2); operation deny-list (K2) | M03, M07, M02 | WP6, WP7, **WP9** | **Yes** | Per-body A/B exports show improvement or no change; no regression on other bodies |
| **WP10** | **GPU display effects** (AGSL: LUT, log→709, false colour, zebra, peaking) on API 33+; CPU fallback | M09, M12 | WP5 | No (phone CPU check later) | T-GP-1..2 |
| **WP11** | **UVC / HDMI guided mode**: phone Camera2 EXTERNAL check, "HDMI capture + Wi-Fi control" guide, honest "no control over USB Streaming" | M07, M01 | WP6 | Yes (dongle + phone) for verification | H10 + UVC fps test |
| **WP12** | **Storage gaps**: free-space pre-check for "phone only", SAF `.part` cleanup, 64-bit sizes for ≥ 4 GB, reinstall listing permission flow | M14 | WP0 | Partly (≥ 4 GB on hardware: Q14) | T-MS-1..4 |
| **WP13** | **Monitoring additions**: vertical flip, screen lock, reference-image overlay (existing panel patterns, no redesign) | M12 | WP5 | No | UI tests + screenshots |
| **WP15** | **Lens information** (display only) | M15 | WP9 export with 0x9223 / properties (D10) | **Yes** | H12 |
| **WP16** | **Bluetooth verification + Companion Device Manager** evaluation (D11) | M06 | – | **Yes** | H11 |
| (gate) | **Access Authen. (SSH) Wi-Fi**: research gate only, no implementation without documentation and a decision (D5) | M05 | D5 | – | – |

## 2. Recommended order and rationale

`WP0 → WP1 → WP2 → WP3 → WP4 → WP5 → release 0.6.0 → WP9 (hardware) → WP6 → WP7 → WP8 → WP14 → WP10 → WP11 → WP12 → WP13 → WP15 → WP16`

- **WP1 first:**
  - It is the only measured mechanism that yields exactly 4.0 fps independent of camera speed (E7 [TEST-SIM]).
  - It is a defect in code whatever the hardware shows.
  - It is small (one function plus a classifier) and fully testable without hardware.
  - It does not change any other feature.
- **WP2–WP5 before hardware:** they remove the remaining SCAI-side mechanisms (lock contention, drain polling, allocation, serial analysis) and make the next hardware export **decisive**. The user's hardware time is then spent once, on 0.6.0.
- **WP9 before WP14/WP15:** camera-specific behaviour is only coded from evidence.
- **WP12 may run in parallel** with any WP after WP0 (independent module).

## 3. First module recommended for implementation

**WP1: the adaptive PTP pull scheduler with reply classification (M07 `PtpPullSource` logic, initially inside `SonyPtpCamera.liveView()`).** Scope, tests and rollback: [migration §3 M07](SCAI_MIGRATION_AND_ROLLBACK_PLAN.md#m07-live-view-engine-wp1-wp6). It needs WP0's scripted simulator to prove T-LV-1..3.

## 4. Mapping from earlier plans

| Earlier item | Now |
|---|---|
| Correction Plan Phase 0 (FX30 evidence) / liveview L0 | WP9 (the instrumentation is already in 0.5.1) |
| Correction Plan Phase 1 (diagnostics) | Done (0.5.1); extended by WP2 |
| Correction Plan Phase 2 (certain defects) / L1 (E1, E3) | WP1, WP3, WP4 |
| Correction Plan Phase 3 (preconditions) | WP8 |
| Correction Plan Phase 4 (handshake level) | WP14 (D2) |
| Correction Plan Phase 5 (transport refactor) / L3 | WP3, WP6 |
| Correction Plan Phase 6 (quality 0xD26A) / L4 | WP14 |
| Correction Plan Phase 7 (model table) | WP7 |
| Correction Plan Phase 8 (HDMI→UVC) / L5 | WP11 |
| Correction Plan Phase 9 (Bluetooth) | WP16 |
| Correction Plan Phase 10 (lens) | WP15 |
| Correction Plan Phase 11 (Access Authen.) | Gate (D5) |
| L2 pipeline (E5, E6, E7, E9) | WP5 |
| L6 GPU tools | WP10 |
| R1 push-stream research | Not scheduled (needs official documentation; D12) |

## 5. Effort estimates [EST]

| WP | Size |
|---|---|
| WP0, WP2, WP12, WP13 | Small–medium |
| WP1 | Small |
| WP3, WP4, WP5, WP7 | Medium |
| WP6, WP10, WP11, WP14 | Medium–large |
| WP8, WP15, WP16 | Small–medium |

These are relative sizes, not schedule promises.
