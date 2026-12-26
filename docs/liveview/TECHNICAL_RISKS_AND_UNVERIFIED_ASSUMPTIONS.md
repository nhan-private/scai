# Technical risks and unverified assumptions

Labels/sources: [README.md](README.md).

## Why SCAI may be at ~4 fps (ranked hypotheses)

| # | Hypothesis | Evidence for | How to test | Status |
|---|---|---|---|---|
| R1 | Camera replies "not ready"/error to early requests and SCAI's fixed **250 ms** retry (or 60 ms on Busy) caps the rate | [MEAS M1 E7]: exactly 4.0 fps with any non-Busy code, 16.3 fps with Busy for a 30 fps camera | Diagnostics "not-OK n (code …)" in a real export | [HYP], single strongest SCAI-side mechanism |
| R2 | Sony bodies expect **GetObjectInfo before GetObject** (Imaging Edge does it per frame); without it replies are slower or fail | [COMM C6] Imaging Edge sequence | A/B probe on hardware (roadmap L1, E2) | [HYP] |
| R3 | Live view started before the camera is ready (0xD221 not checked; Imaging Edge polls 0x9209 ten times first) | [COMM C6]; SCAI code | Export shows early failures; probe | [HYP] |
| R4 | Lock contention with 700 ms 0x9209 polls and 120–250 ms drain | [MEAS M1 E4/E5] −5…−40 % | Export: lock wait | Confirmed mechanism, size on hardware unknown |
| R5 | Camera's own frame period is long on these bodies (~90–100 ms) | [COMM C6, SNIP C10] | Export: request time ≈ period with no errors | Partly: explains ~10 fps, **not** 4 fps alone |
| R6 | Phone-side decode/analysis | [MEAS M2] host 137 fps default | Export: received ≫ displayed | Unlikely alone [EST] |

## Unverified assumptions in the design

| # | Assumption | Consequence if wrong | Status |
|---|---|---|---|
| U1 | PTP live view of Creators'-era bodies runs at a rate similar to a6300 (10–15 fps) | Targets for FX30 etc. could be higher or lower | **Unknown**; no data |
| U2 | The "SDIO monitoring push stream" exists and gives 30 fps | Possible gap to Monitor+ that SCAI cannot close with documented means | [HYP] from binary strings (C6) |
| U3 | Phones expose UVC through Camera2 EXTERNAL | Option C unusable on many phones | AOSP: device support required, for lightweight use [OFF A9]; per-phone unknown |
| U4 | A USB hub lets one phone run HDMI capture and USB PTP control together | Otherwise control must use Wi-Fi | Untested |
| U5 | Remote API "L" size is accepted and helps | Some bodies ignore it or change quality [SNIP C8] | Model-dependent |
| U6 | `RuntimeShader` available from API 33 | GPU tools only on newer phones | API level not visible in the page text read [OFF A15] |
| U7 | Async `UsbRequest` queueing gives measurable gain | Low priority anyway | [EST] transfers already 2–8 ms (C6) |

## Risks

| # | Risk | Severity | Mitigation |
|---|---|---|---|
| K1 | **PTP 2 deprecation**: Sony says "Camera Control PTP 2 commands may become unusable on some models from 2027"; SCAI handshakes at SDIO 0xC8 (200) (`SonyPtpCamera.kt:118`) | **High** (long-term) | Negotiate 300 where the camera reports it; needs protocol knowledge from Camera Remote Command (corporate-only) [OFF S2] **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| K2 | Sending the wrong op can stall a body (C6: 0x9205 stalls a6300's bulk OUT); SCAI uses 0x9205 for settings | High for affected bodies | Per-model deny list from evidence; resync already exists |
| K3 | Licences forbid reverse engineering (S1b/S2b) | Legal | No undocumented stream work without documentation |
| K4 | Changing the request sequence (R2) regresses bodies that work today | Medium | Switchable probe, default unchanged until data |
| K5 | Refactor (L3) regresses capture/transfer | Medium | Sources plug in beneath `CameraSession`; 256 existing tests; staged |
| K6 | HDMI dongles vary (formats, power, OTG) | Medium | Capability check and honest messaging; no fixed promises |
| K7 | Wi-Fi PTP-IP on Creators' bodies needs SSH (Access Authen.) | Medium | Separate project; not part of live-view work |
| K8 | Benchmarks are host/simulator only | Medium | All targets stated relative to measured camera rates; hardware checks per phase |

## Things not researched / unreachable

monitorplus.cc, Google Play and App Store pages (DNS failures here); developer.sony.com (blocked); the
Camera Remote Command and SDK API references (corporate/registration); FX30 HDMI output page; per-phone
Camera2 EXTERNAL support lists; user-space UVC libraries on Android.
