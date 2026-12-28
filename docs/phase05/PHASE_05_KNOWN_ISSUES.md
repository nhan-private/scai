# Phase 05 known issues

Severity scale: Critical / High / Medium / Low. **No Critical issue is open.** Nothing on this list was introduced by Phase 05 unless the row says so.

## Fixed in Phase 05

| ID | Severity | Issue | Status |
|---|---|---|---|
| P5-B1 | High | Remote API camera attached as Connected without answering | Fixed (`79b2050`), regression test |
| P5-B2 | Medium | Remote API session not closed when start failed | Fixed (`79b2050`) |
| P5-B3 | Medium | Compatibility overclaim ("~VGA–XGA", "Fully supported" untested) | Fixed (`93c944e`), tests |
| P5-B4 | Low | "SCAI 0.4.0" in compatibility intro | Fixed (`93c944e`) |

## Open

| ID | Severity | Issue | Cause | Plan |
|---|---|---|---|---|
| K-HW | High (verification gap, not a code defect) | **No feature is verified on a physical camera.** Live view, capture, settings, recording, transfer, Wi-Fi, USB Streaming and BLE are NOT VERIFIED | No hardware in this environment | Hardware tests H1–H3 with the export v2 on the user's FX30 before any "verified" claim |
| K-LV | High (open since Phase 01) | Live view about 4 fps on the user's hardware; cause unknown | R1–R6 unresolved. The simulator shows the fixed 250 ms back-off after a non-Busy error gives exactly 4 fps (E7), but this is not confirmed on hardware | Phase 06 WP1 (adaptive scheduler + reply classifier); the new `loop.retry_wait_share` / `loop.not_ok` fields will show on hardware whether this is the cause |
| K-1 | Medium | `ConnectionPolicy` failure text and a `RemoteApiCamera` comment still say Remote API bodies are "about 2013–2018" (package 08 contradiction) | Pre-existing text; outside the Phase 05 modules | Correct with the Info/compatibility text pass (WP7) |
| K-2 | Medium | Classifier thresholds (drop 0.2, decode occupancy 0.8, retry 0.3, lock 0.3, empty 0.5, transaction 0.7) are estimates | No hardware data | Tune from exports; the verdict is labelled an inference |
| K-3 | Medium | Remote API and UVC sessions report no request-loop counters (`loop.* = na`) | Their loops were not instrumented in Phase 05 | Add when those paths are worked on (WP6/WP14) |
| K-4 | Low | Registry is a Kotlin table, not the versioned JSON asset of the Phase 04 design; no `VerifiedOverride`, no fixture replay (T-CP-2/3) | Deliberate: no hardware exports exist to put in them | After the first hardware exports |
| K-5 | Low | No screenshot test for the compatibility dialog (T-CP-4) | No existing test renders that dialog | Add with the next UI test pass |
| K-6 | Low | `CameraStatus.liveViewWidth/liveViewHeight` are never set | Dead fields from an earlier version | Remove or populate in WP5 |
| K-7 | Low | During reconnect, a USB MTP session is reported with kind `USB_PTP_REMOTE` | `reconnectLoop` derives the kind from the target only | Use the last session kind (WP8) |
| K-8 | Low | `LiveViewHealth.STALL_MS` comment says Sony PTP live view "typically runs ≥ 10 fps" | Unverified statement in a code comment | Reword with WP1 |
| K-9 | Low | Lens metadata is always `null` | 0x9223 layout unknown (D10) | WP15 after H12 |
| K-10 | – (decision) | Release keystore only in the session scratchpad (D14) | – | User decision |
| K-11 | Low | Pre-existing compiler deprecation warnings (`allNetworks`, `createAndroidComposeRule`) | API deprecations | Address when those files change |
