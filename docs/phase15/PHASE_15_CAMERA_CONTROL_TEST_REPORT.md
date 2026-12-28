# Phase 15 — Camera control test report

**Hardware: NOT VERIFIED.** No control was tested on a physical camera. All results here are
SIMULATOR (SIM) or unit-test (TEST) evidence for SCAI's code paths. They prove what SCAI sends and
how it reacts; they do not prove what any Sony body accepts.

## 1. Controls by evidence level

| Control | How SCAI drives it | Software status | Hardware |
|---|---|---|---|
| ISO, shutter, aperture, EV, WB, Kelvin, metering | Sony SDIO SetControlDeviceA (absolute) when the camera lists values; SetControlDeviceB ±1 on step-only bodies | SOFTWARE VERIFIED (absolute + step-only, busy retry, refused values, body-side changes) | NOT VERIFIED |
| Exposure mode (P/A/S/M), focus mode, focus area, drive mode, image quality, size, aspect | Same | SOFTWARE VERIFIED | NOT VERIFIED |
| Shutter (half press, capture, continuous) | Sony control codes | SOFTWARE VERIFIED | NOT VERIFIED |
| Movie record start/stop with state read-back (0xD21D) | Sony control code + recording-state property | SOFTWARE VERIFIED | NOT VERIFIED |
| Touch AF, MF drive | Sony control codes | SOFTWARE VERIFIED (codes sent) | NOT VERIFIED |
| Focus magnifier | Only when the camera lists 0xD2CB/0xD2CC (decision D-FM) | SOFTWARE VERIFIED (gating + key presses) | NOT VERIFIED |
| Picture profile, movie format, record setting | Selectable, shown as raw "Code 0x…" | Partial: codes not mapped (P7-K1/P11-K2) | NOT VERIFIED |
| Cine EI, base ISO, S&Q rate, exposure lock, custom WB capture | No documented PTP code known | UNSUPPORTED in SCAI (not sent) | — |
| Remote API settings (ISO, shoot mode, postview size) | JSON-RPC | SOFTWARE VERIFIED | NOT VERIFIED |

SCAI never sends a control for a property the camera did not list. Phase 15 added no new control
and sent nothing to any device.

## 2. Phase 15 persona results (SIM)

`MultiGenerationPersonaSimTest`, 4 tests, all passed:

| Persona (simulator reports) | Steps | Result |
|---|---|---|
| `ILME-FX30`, SDIO 300, photo + video + recording-state properties | Identify → FX30 Creators row; capabilities; 5 frames; ISO 400 → 1600 absolute; capture RAW + JPEG; close; reconnect; 3 frames | Pass |
| `ILCE-7M3`, SDIO 200, ISO step-only | Identify → α7 III PC Remote row; "Wi-Fi PTP/IP not documented" flagged; ISO +1 step → 800; 3 frames | Pass |
| `ILCE-9M4` (not a known model) | Unknown → NOT VERIFIED; capabilities still from the session; 3 frames | Pass |
| `ILME-FX3`, link dropped during live view | Live view ends without hanging; new session gets frames | Pass |

These personas only change what the simulator reports. They are not models of those cameras.

## 3. Regression

All earlier control tests (`CameraControlEngineSimTest`, `PhotoSettingsProtocolTest`,
`VideoProtocolTest`, `ControlDuringLiveViewSimTest`, `RemoteShootingProtocolTest`,
`FocusMagnifierSimTest`, `Phase11WorkflowTest`, UI control tests) ran in the Phase 15 full build;
results are in `PHASE_15_AUTOMATED_TEST_REPORT.md`.
