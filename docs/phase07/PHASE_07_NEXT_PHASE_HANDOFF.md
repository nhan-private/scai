# Phase 07 next-phase handoff

**Status: Phase 07 is complete as far as possible without hardware.**
- Phase 08 has **not** been started.
- It waits for explicit approval.

## 1. State at the end of Phase 07

| Area | State |
|---|---|
| Control engine (exposure, focus, WB, photo, video, sync) | Implemented; values only from the camera; success only on read-back |
| Busy handling, out-of-date marking, step verification | Done (P7-1..P7-5) [SIM/TEST] |
| Live view during commands | One settings read per command; duplicate event read removed; scheduler protected from lock waits [SIM] |
| Support classification | `ControlSupport` in diagnostics; FULL / PARTIAL / UNSUPPORTED per session, hardware NOT VERIFIED |
| Not controllable | Focus magnifier, custom WB capture, Cine EI / base ISO (no documented command) |
| Hardware verification | **None** |

## 2. Recommended next step: one hardware session (Phase 06 + Phase 07 together)

Follow [PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md](../phase06/PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md), then add these control steps (USB, live view on):

1. **Settings while live view runs:** change ISO, shutter, aperture, exposure compensation, white balance and Kelvin from SCAI. For each, note whether the camera follows and whether SCAI shows an error.
2. **Quick taps:** tap ISO + five times quickly. The camera must end on SCAI's last value.
3. **Body-side change:** turn a dial on the FX30 (e.g. ISO). Note how long SCAI takes to show it.
4. **Photo / video:** switch between still and movie on the camera; open both Photo and Video tabs; note which controls appear.
5. **Video codes:** for each value of movie file format, record setting and picture profile shown in SCAI ("Code 0x…"), select it and write down what the FX30's own menu shows. This maps the codes (known issue P7-K1).
6. **Disconnection:** unplug during a setting change; reconnect; check values match the camera.
7. **Export diagnostics** at the end. It contains the "Control support" table, the full property list, the `DeviceBusy retries` counter and the firmware version.

Record every result as observed; anything not done stays NOT VERIFIED.

## 3. Proposal for the protocol limitations (needs a decision; not implemented)

Brief §9 asks to report Sony protocol limits with evidence before any workaround.

| Feature | Evidence | Options |
|---|---|---|
| Focus magnifier | Only status code 0xD22D is named in SCAI's table (from libgphoto2); no command known | (a) Look for an unknown writable code in the FX30 export that changes when magnifying on the body; (b) evaluate Sony's Camera Remote SDK documentation for an equivalent; (c) keep SCAI's own digital zoom on the live view (exists already) as the substitute |
| Custom WB capture | No command known | Same (a)/(b); selecting a stored custom WB works when the camera lists it |
| Cine EI / base ISO | No property code known | (a) Compare FX30 exports taken in Cine EI and in Flexible ISO; a property that changes is a candidate. Implement only after the camera's menu confirms it |

**Recommended:** option (a) for all three, using the hardware session above. No code is written until the export shows the property.

## 4. Candidate Phase 08 scope (for approval)

Depends on the hardware session:
1. Map the video codes (P7-K1) and any confirmed new properties (P7-K2).
2. Tune busy retry and coalescing constants from exports (P7-K6, P6-K1).
3. If live view or commands are slow on the phone: GPU display effects (WP10) or the arbiter (WP3).
4. Otherwise the planned feature work from the Phase 04 roadmap.

## 5. Decisions waiting for the user

| ID | Decision | Default used |
|---|---|---|
| – | Approve Phase 07 and the next step (§2) or Phase 08 scope (§4) | Waiting |
| – | Protocol-limit proposal (§3) | Nothing implemented |
| D3 | Property refresh policy during live view | Events + 2 s backup, coalesced (Phase 06) |
| D14 | Release keystore custody | Unchanged (scratchpad only) |
| – | Version bump (0.6.0 / 0.7.0) | Not bumped (0.5.2-beta) |

## 6. Pointers

- Control measurement: `./gradlew testDebugUnitTest --tests '*ControlDuringLiveViewSimTest'` → `app/build/reports/scai-control-liveview.txt`.
- Simulator hooks: `busySets`, `eventAfterSetMs`, `failPropertyReads`, `dropLinkOnSet` (`SimulatedSonyCamera`).
- Support table: `ControlSupport.report(properties, capabilities)`.
