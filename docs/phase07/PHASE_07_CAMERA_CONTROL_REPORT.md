# Phase 07 camera control report

**Status:**
- The camera control engine is implemented and tested against a scripted camera simulator and an in-memory test session.
- **No command has been confirmed on a physical camera.** No camera or phone was reachable from this environment. Every hardware result is **NOT VERIFIED**.

Labels used below:
- **[CODE]** read from the source;
- **[SIM]** measured or tested with SCAI's real code against `SimulatedSonyCamera`;
- **[TEST]** logic test with the in-memory `TestCameraSession`;
- **[NV]** not verified on hardware.

Companion reports:
- [compatibility matrix](PHASE_07_CAMERA_COMPATIBILITY_MATRIX.md)
- [test results](PHASE_07_CONTROL_TEST_RESULTS.md)
- [known issues](PHASE_07_KNOWN_ISSUES.md)
- [build](PHASE_07_BUILD_REPORT.md)
- [handoff](PHASE_07_NEXT_PHASE_HANDOFF.md)

## 0. Phase gate

| Gate item | Finding |
|---|---|
| Phase 05 complete | Yes: 7 reports in `docs/phase05/`, handoff present |
| Phase 05 approved | Yes: the user started Phase 06 after the Phase 05 report |
| Phase 06 complete | Yes for all software work: 9 reports in `docs/phase06/` incl. root cause and FX30 procedure. Hardware verification of Phase 06 is still open (NOT VERIFIED) |
| Phase 06 approved | **Inferred**: the Phase 07 instruction was sent in reply to the Phase 06 report that asked for approval. No separate "approved" message was given |
| Handoffs checked | Phase 05 and Phase 06 handoffs read. The Phase 06 handoff recommended a hardware session first; the user chose Phase 07 instead, so the hardware session remains open |

## 1. Starting point

Most of the control engine existed before Phase 07 (built in earlier steps, extended in Phases 05–06) [CODE]:

| Part | Where | Behaviour |
|---|---|---|
| Controls built from the camera's report | `PhotoControls`, `CameraControlsController.photoControls / videoControls` | A control appears only when the camera reports the property; values come only from the camera's own list |
| Read-back verification | `CameraControlsController.setAndVerify` | A change counts as successful only when the camera reports the requested value back within 2 s; otherwise "NOT APPLIED" with what the camera kept |
| Latest choice wins | `CameraControlsController.setProperty` | Requests for one setting run one at a time; an overtaken request is dropped, not reported as a failure |
| Pending / success / failure states | `pending`, `feedback` flows | The UI shows a progress state while a change is in flight and an error next to the control on failure |
| Capability detection | `SonyCapabilityDetector`, `CameraProfile`, `AdapterSelector` | Operations (touch AF, MF drive, record) are granted from the camera's reported operation and control codes, with evidence |
| Unsupported handling | `CameraStateStore.requireCapability`, `UnsupportedByCameraException` | A command the session does not report is refused with a clear message, never sent |
| Body-side changes | `SonyPtpCamera.pollLoop` + property-changed events | Event-driven refresh, coalesced during live view (Phase 06), 2 s backup poll |
| Recording state | `MovieStateTracker` | Recording is shown as confirmed only when the camera reports it |
| Bluetooth | `SonyBleRemote` | Remote button only (shutter, record, AF, focus/zoom); no settings, no live view |

## 2. Baseline measurement (before any Phase 07 change) [SIM]

`ControlDuringLiveViewSimTest`:
- live view runs against a camera that produces a new frame every 33 ms;
- 10 consecutive ISO changes are sent, each awaited until the camera reports the new value.

Output: [`benchmarks/control-0-baseline.txt`](benchmarks/control-0-baseline.txt).

| Case | Live view without commands | Live view during commands | Command time p50 / max | Settings-table reads per command |
|---|---|---|---|---|
| C1: settings read instant | 28.5 fps | 29.6 fps | 83 / 92 ms | 1.0 |
| C2: settings read takes 100 ms | **21.0 fps** | **11.4 fps** | 184 / 192 ms | 1.1 |
| C3: C2 + camera event 30 ms after each change | **18.5 fps** | **9.8 fps** | 186 / 236 ms | **1.7** |

**What the baseline showed:**
1. **Live view slowed after every slow settings read, even without commands (C2/C3 idle).** The Phase 06 scheduler learned the camera's frame period from the time between new frames. When a 100 ms settings read held the session, that gap was learned as if the camera were slower (learned period 55 ms instead of 33 ms), so SCAI asked for frames too slowly for a while after each read.
2. **A camera event after SCAI's own change caused a second full settings read (C3: 1.7 reads per command).** Each read blocks live view for the read time.
3. Gaps found by code audit:
   - a `DeviceBusy` answer to a setting change failed at once (no retry);
   - when settings reads failed, the old values stayed on screen as if current;
   - relative-step changes (older bodies) were not verified;
   - no per-feature support classification existed.

## 3. What was implemented

| ID | Change | Files | Evidence |
|---|---|---|---|
| P7-1 | **Bounded retry on `DeviceBusy`** for setting changes and steps: at most 3 retries, 100 / 200 / 300 ms apart (≤ 0.6 s), with the session lock released between attempts so live view continues. Any other refusal is reported at once. Counter `DeviceBusy retries` in the camera diagnostics | `SonyPtpCamera.busyRetry`, `setRaw`, `stepProperty` | [SIM] `busyCameraIsRetriedAFewTimesThenTheChangeApplies`, `retriesAreBoundedWhenTheCameraStaysBusy` |
| P7-2 | **Out-of-date values are marked.** `CameraStatus.propertiesStale` is set when a settings read fails and cleared by the next good read; `propertiesReadAtMillis` records the last good read. Implemented for Sony PTP (USB and Wi-Fi) and the Remote API event loop | `CameraSession.kt`, `SonyPtpCamera.refreshProperties`, `RemoteApiCamera.eventLoop` | [SIM] `failedSettingsReadMarksValuesAsOutOfDateUntilTheNextGoodRead` |
| P7-3 | **Control screen note while values are out of date**: "Could not read the camera's settings. The values shown are the last ones read and may be out of date." Shown only in that state (existing `UnavailableNote` style; English and Vietnamese) | `ControlScreen.StaleSettingsNote`, `Vi.kt` | UI tests and screenshots unchanged (the note is hidden normally) |
| P7-4 | **Unconfirmed is not "failed" and not "applied".** When the change cannot be read back because settings reads fail, the message says the change is not confirmed and asks to check the camera, instead of claiming "the camera kept its value" | `CameraControlsController` | [TEST] `unreadableSettingsMakeTheChangeUnconfirmedNotFailedOrApplied` |
| P7-5 | **Relative steps are verified** like absolute changes: success only when the camera reports a different value; otherwise NOT APPLIED | `CameraControlsController.stepProperty` | [TEST] `relativeStepIsVerifiedLikeAbsoluteChanges` |
| P7-6 | **No duplicate read for SCAI's own change.** A camera event that arrives while SCAI's own change is being applied waits for SCAI's read-back (≤ 1 s) and is skipped when a read that started after the event has completed. Events for changes SCAI did not make are still read | `SonyPtpCamera.pollLoop`, `settingsInFlight`, `lastReadStartNs` | [SIM] `ownChangeIsReadOnceEvenWhenTheCameraAnnouncesIt`; C3 1.7 → 1.1 reads per command |
| P7-7 | **Live-view period learning ignores lock waits.** A frame interval in which requests waited more than 25 % of the time for the session lock (a settings read or a command) is not learned as the camera's frame period | `PtpPullScheduler.onReply(lockWaitNs)`, `SonyPtpCamera.liveView` | [TEST] `lockWaitsDoNotStretchTheLearnedPeriod`; C2/C3 idle 21.0 / 18.5 → 27.5 fps |
| P7-8 | **Per-feature support classification** (`ControlSupport`): FULL / PARTIAL / UNSUPPORTED for the connected session, from reported properties and capabilities only; hardware verification kept separate (all NOT VERIFIED). A setting whose listed values are all raw codes ("Code 0x…") is rated PARTIAL, whatever the protocol. Printed in the diagnostics report | `core/camera/ControlSupport.kt`, `ConnectionManager.diagnosticsReport` | [TEST] `ControlSupportTest` (9) |
| P7-9 | **Simulator hooks** for the tests above: busy replies to sets, event after a set, failed settings reads, link dropped when a set arrives | `SimulatedSonyCamera` (test source) | — |

## 4. After the changes [SIM]

Output: [`benchmarks/control-1-final.txt`](benchmarks/control-1-final.txt).

| Case | Live view without commands | Live view during commands | Command time p50 / max | Reads per command |
|---|---|---|---|---|
| C1 | 28.0 fps | 28.8 fps | 83 / 86 ms | 1.0 |
| C2 | 21.0 → **27.5 fps** | 11.4 → **17.0 fps** | 182 / 185 ms | 1.1 |
| C3 | 18.5 → **27.5 fps** | 9.8 → **16.6 fps** | 183 / 284 ms | 1.7 → **1.1** |

**Reading it honestly:**
- **Commands still cost live view about one settings-table read each.** The read is the read-back that proves the change applied; it is kept on purpose ("không giả lập thành công"). With a 100 ms read and back-to-back commands, live view runs at about 17 fps while the commands last. With a fast read, there is no visible cost.
- **Command time** is the camera's read time plus an 80 ms settle delay that does not hold the lock.
- Quick repeated taps on one control are already collapsed (latest choice wins), so the back-to-back case is a worst case.
- These are simulator numbers. Real read times and event behaviour of the FX30 are **NOT VERIFIED**.

## 5. Modules (brief §3) and status

"Present" = SCAI sends the command when the camera reports the property; the value list always comes from the camera. Hardware: **NOT VERIFIED** for every row.

| Module | Feature | SCAI support | Notes |
|---|---|---|---|
| A Exposure | ISO, aperture, shutter, exposure compensation, metering, exposure mode (Auto/P/A/S/M as listed) | Present | ISO AUTO toggle from tagged values; locked controls when read-only in the mode |
| A | Exposure index | Present, usually read-only | Shown when reported |
| B Focus | Focus mode (AF-S / AF-A / AF-C / DMF / MF as listed), focus area | Present | Only values the camera lists |
| B | Focus point / touch-to-focus | Present when the camera reports the AF-area-position control | Capability `TOUCH_AF` |
| B | Manual focus drive | Present when the camera reports the near/far control | Capability `MANUAL_FOCUS_DRIVE` |
| B | Focus magnifier | **Unsupported** | Only a read-only status code (0xD22D) is known; no documented command. See known issues |
| C White balance | Auto / presets, Kelvin, WB shift A–B and G–M | Present | Kelvin only when the camera lists colour temperature |
| C | Custom WB capture | **Unsupported** | No documented command; a stored custom setting can be selected when listed |
| D Photo | Drive mode (single / continuous / self-timer / bracket as listed), image quality / file format, image size, aspect ratio | Present | JPEG / RAW / RAW+JPEG / HEIF only as the camera lists them in its quality/format values |
| E Video | Movie file format, movie record setting, picture profile, AF tracking sensitivity | **Partial** | Selectable, but values are shown as raw camera codes ("Code 0x…"): Sony does not document their meaning. Resolution, frame rate and bitrate are one combined Sony setting, not separate controls |
| E | Start / stop recording | Present | Shown as confirmed only when the camera reports recording |
| E | S-Log | Partial | Only as one of the picture-profile codes; SCAI cannot name which code is S-Log |
| E | Cine EI / base ISO | **Unsupported** | No documented property code known |
| F Sync | Read actual state, detect body-side changes, out-of-date marking | Present | Event-driven + backup poll; body change seen after ~0.2 s during live view [SIM] |

## 6. Connection paths

| Path | Control | Notes |
|---|---|---|
| USB-C "PC Remote" (PTP) | Full engine | Primary path for the FX30 |
| Wi-Fi PTP/IP | Same engine as USB | Same code (`SonyPtpCamera`) |
| Wi-Fi Camera Remote API (older bodies) | Its own property set (ISO, shutter, aperture, EV, WB, Kelvin, focus mode, drive, self-timer, quality, movie format/quality, …) | Read-back via the event stream; out-of-date marking added |
| USB Streaming (UVC) | None | Video only, by design of the camera mode |
| Bluetooth | Remote button only | No settings commands are sent over Bluetooth |

## 7. Effect on Live View performance

- **Without commands:** better in the slow-read cases (21.0 / 18.5 → 27.5 fps [SIM]) because of P7-7. No change when reads are fast.
- **During commands:** each command blocks live view for one settings read (unchanged by design, needed for verification). The duplicate read after the camera's event is gone (P7-6).
- **Phase 06 benchmark** rerun in the full build: see the [build report](PHASE_07_BUILD_REPORT.md).

## 8. Not done, with reasons

| Item | Reason |
|---|---|
| Focus magnifier, custom WB capture, Cine EI / base ISO | No documented Sony PTP command or property code is known to SCAI. Per brief §9 this is reported with evidence and a proposal (handoff §3) instead of guessing codes |
| Readable names for movie format / record setting / picture profile codes | Value meanings are undocumented; naming them without evidence would risk wrong labels. Needs an FX30 property export and the camera's own menu to map codes (handoff §2) |
| Transaction arbiter with priority lanes (WP3) | Commands already wait at most one live-view transfer for the lock; no measured need. Needs hardware timing to tune |
| Out-of-date note on the Capture screen quick chips | Kept the UI change minimal (one note on the Control screen); listed as a known issue |
