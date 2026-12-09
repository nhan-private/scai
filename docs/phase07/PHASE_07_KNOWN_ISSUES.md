# Phase 07 known issues

Severity scale: Critical / High / Medium / Low. **No Critical issue is open.**

## Fixed in Phase 07

| ID | Severity | Issue | Fix | Evidence |
|---|---|---|---|---|
| P7-B1 | High | After every slow settings read during live view, the live-view scheduler learned the read's delay as camera frame time and requested frames too slowly (18.5–21 fps instead of ~28 with 100 ms reads, no commands) | Intervals stretched by lock waits are not learned (`PtpPullScheduler`, P7-7) | C2/C3 idle → 27.5 fps [SIM]; `lockWaitsDoNotStretchTheLearnedPeriod` |
| P7-B2 | Medium | A camera event after SCAI's own setting change caused a second full settings read, blocking live view again (1.7 reads per command) | Own changes tracked in flight; a covered event is skipped (P7-6) | 1.7 → 1.1 reads per command [SIM]; `ownChangeIsReadOnceEvenWhenTheCameraAnnouncesIt` |
| P7-B3 | Medium | A `DeviceBusy` answer to a setting change failed at once | Bounded retry (3 retries, ≤ 0.6 s) with the lock released between attempts (P7-1) | `busyCameraIsRetried…`, `retriesAreBounded…` [SIM] |
| P7-B4 | Medium | When settings reads failed, the last values stayed on screen as if current | `propertiesStale` + Control-screen note (P7-2, P7-3) | `failedSettingsReadMarksValues…` [SIM] |
| P7-B5 | Medium | When reads failed, a change was reported as "the camera kept its previous value" although nothing was known | "Not confirmed, check the camera" message (P7-4) | `unreadableSettingsMakeTheChange…` [TEST] |
| P7-B6 | Low | Relative steps (older bodies) were never verified | Read-back check like absolute changes (P7-5) | `relativeStepIsVerified…` [TEST] |

## Open

| ID | Severity | Issue | Evidence / cause | Plan |
|---|---|---|---|---|
| P7-HW | High (verification gap) | **No control command has been confirmed on a physical camera.** All Phase 07 results are simulator or logic tests | No hardware reachable | Hardware session (handoff §2) |
| P7-K1 | Medium | Movie file format, movie record setting, picture profile and AF tracking sensitivity show raw camera codes ("Code 0x…") on Sony PTP. The user cannot tell which code is, e.g., 4K 25p or S-Log3 | Value meanings are not documented; SCAI's table lists these codes as "named by libgphoto2, values undocumented" (`SonyCode.rawValueCodes`) | Map codes from an FX30 export compared with the camera's own menu (handoff §2, step 5). Rated PARTIAL in `ControlSupport` |
| P7-K2 | Medium | Focus magnifier, custom WB capture and Cine EI / base ISO cannot be controlled | No documented PTP command or property code known to SCAI (only the read-only magnifier status 0xD22D). **Protocol limitation per brief §9; no workaround implemented** | Proposal in handoff §3; decision needed from the user |
| P7-K3 | Low | Each command blocks live view for one full settings read (the read-back). With a 100 ms read and back-to-back commands, live view runs at ~17 fps while commands last [SIM] | Sony PTP reads all settings in one transaction (0x9209); verification needs it | Accepted (correctness first). Repeated taps on one control are collapsed already |
| P7-K4 | Low | The out-of-date note is shown on the Control screen only, not next to the quick chips on the Capture screen | Minimal UI change | Add the same note there in a UI pass |
| P7-K5 | Low | A step past the end of a range is reported as "the camera kept …" | The step-only protocol gives no "at limit" answer | Accepted; message says "no further step in that direction, or the change was not accepted" |
| P7-K6 | Low | `BUSY_RETRIES`, `BUSY_RETRY_MS`, the 25 % lock-share rule and the 1 s in-flight wait are estimates | No hardware timing | Tune from FX30 exports (`DeviceBusy retries` counter) |
| P7-K7 | Low | Bluetooth carries only remote-button commands; recording over Bluetooth is never confirmed | Sony's Bluetooth remote protocol has no settings or state read-back | By design; shown in UI since Phase 05 |
| P7-K8 | Low | No transaction arbiter with priority lanes (WP3); commands wait for at most one live-view transfer | No measured need | Implement only if hardware shows lock waits |
| Carried over | – | Phase 06 open items (P6-K1 body-change delay up to ~2 s without events, P6-K2 overlay cost on phone, K-HW) | See [Phase 06 known issues](../phase06/PHASE_06_KNOWN_ISSUES.md) | Unchanged |

## Regression risks introduced by Phase 07

| Area | Risk | Mitigation |
|---|---|---|
| Busy retry | A body that answers `DeviceBusy` for a reason that never clears now waits up to 0.6 s before the error | Bounded; counter in diagnostics |
| Skipping event reads | An event for a different change arriving while SCAI's own change is in flight is covered by SCAI's read-back only if that read started after the event; otherwise it is read normally | Conservative rule (read start time compared with event time); a 2 s backup poll still runs |
| Live-view period learning | Intervals with > 25 % lock wait are not learned; a body whose frame rate drops during heavy command use adapts more slowly | The scheduler still paces by the last learned period and probes; only the learned value is protected |
| Out-of-date marking | A single failed read shows the note until the next good read (≤ 1 poll interval) | Cleared automatically |
| Step verification | Older bodies that apply a step but report it late (> 2 s) would show "not applied" | Same 2 s window as absolute changes |
