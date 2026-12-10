# Phase 09 known issues

Severity: Critical / High / Medium / Low. No Critical issue is open.

## Fixed in Phase 09

| ID | Severity | Issue | Fix |
|---|---|---|---|
| P9-B1 | Medium | Turning on any tool always drew a scaled copy of the frame, even when the frame was the same size as the processing width, or only slightly wider. That fixed cost was larger than most tools themselves | The frame's pixels are now read directly when it is at most 10 % wider than the processing width; frames are never scaled up. With one tool on, median latency fell from about 11 ms to about 7 ms [SIM] |

## Open

| ID | Severity | Issue | Evidence / next step |
|---|---|---|---|
| P9-HW | High | Not a single tool has been tested on a real camera and phone | All results are [SIM]. Hardware steps are in the handoff §2 |
| P9-K1 | Medium | Phone cost is unknown. On the 4-core build computer, "everything on" costs about 24 ms per frame and peaks at about 1.2 CPU cores [SIM]. A phone may be several times slower; at 30 fps the frame thread would then fall behind and the mailbox would drop frames. Delay would not build up, but the displayed fps would fall. Under CPU load inside the full build, "everything on" already fell to 23.7 fps [SIM] | Measure on the phone with a diagnostics export (the "Monitoring tools on" and "Scopes" lines). GPU path proposal: handoff §3 |
| P9-K2 | Medium | Display sharpening is the costliest single tool (about 6 ms over the baseline [SIM]) and runs on the CPU | GPU (`RuntimeShader`, Android 13+) proposed; untestable here |
| P9-K3 | Low | The peaking noise filter removes most isolated noise marks, but only about 3–25 % in dense noise, where specks touch each other | Measured on synthetic noise; real camera noise not tested |
| P9-K4 | Low | Sharpening and the LUT / log view do not apply to a UVC/HDMI source shown in a TextureView unless a view transform is on (existing behaviour of that path) | Documented; unchanged |
| P9-K5 | Low | Screen lock blocks every touch, including the shutter and REC buttons; this is intended. It is not saved, and is cleared when the Monitor screen is left | Not run on a device |
| P9-K6 | Low | Zebra, warning and false colour levels are percent of the 8-bit live-view luma. On an S-Log3 live view the same percent means a different exposure than on Rec.709 | Explained in the panel. Use "Scopes measure: camera signal" together with the exposure meter |
| P9-K7 | Low | Composition guides and the new UI controls were compiled but not rendered on a phone or in a screenshot test (the project has no Compose UI test dependency, and none was added) | Visual check during the hardware session |
| P8-K10 (carried) | Low | `LiveViewSchedulingSimTest.nonBusyErrorNoLongerCapsAtFourFps` can measure just under its 27 fps threshold when lint runs in parallel | Threshold unchanged; passed in the Phase 09 full build |

## Carried from earlier phases (unchanged)

- Phase 08 P8-K1: live view pauses while a captured file is transferred. Your decision on Option B, a UI note, is still open.
- Phase 07 raw-code video settings, focus magnifier, custom WB capture and Cine EI: see the Phase 07 / 08 known issues.
