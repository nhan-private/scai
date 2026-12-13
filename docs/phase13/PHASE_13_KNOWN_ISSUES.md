# Phase 13 — Known issues

Severity: Critical / High / Medium / Low. **No Critical issue is open.**

## New in Phase 13

| ID | Severity | Issue | Handling |
|---|---|---|---|
| P13-K1 | Medium (unverified) | Focus-magnifier key presses follow libgphoto2's α7 III description. Whether the FX30 lists 0xD2CB/0xD2CC, and how it reacts, is **NOT VERIFIED** | The control is hidden unless the camera lists the codes. Hardware plan step M1 |
| P13-K2 | Low | SCAI does not show the camera's current magnification or position (0xD254/0xD22F/0xD230 are not read back) | They appear in "All camera properties" if reported. Decide after M1 |
| P13-K3 | Low (unverified) | RAW preview orientation assumes the embedded preview is stored unrotated, like the main image | Phase 12 hardware step 3 (portrait ARW) |
| P13-K4 | Low | The "live view paused" pill appears for any camera photo download on PTP links, including body-shutter photos, and does not measure the actual pause | The wording is accurate either way. Pause length comes from the export |
| P13-K5 | Low | Downgrading from 0.6.0 to 0.5.x on a debug build cannot open the v2 transfer database (Android's default `onDowngrade`) | Release downgrades are blocked by Android. Uninstall clears it. No media is stored in the database |

## Carried over (still open), with the Phase 13 decision

| ID | Severity | Issue | Phase 13 decision |
|---|---|---|---|
| K-HW | High (verification gap) | Nothing has been verified on a physical camera or phone | [Hardware plan](PHASE_13_HARDWARE_VERIFICATION_PLAN.md) |
| K-LV | High → pending verification | The user's ~4 fps; Phase 06 removed the one exact-4-fps mechanism found | Hardware plan session 1 |
| P7-K1 / P11-K2 | Medium | Raw "Code 0x…" values for movie format, record setting and picture profile | Kept raw (B6); mapping session |
| P11-K1 | Medium | Cine EI, base ISO, gamma, S&Q / project fps not controllable | Deferred (B5) |
| P11-K3 | Medium | Exposure lock not available | Deferred; codes named (B4) |
| P7-K2 (rest) | Medium | Custom WB capture not available | Deferred; codes named (B3) |
| P8-K1 | Medium | Live view stops during a capture download over PTP | Note added (C1-B); chunked reads deferred |
| P9-K1/K2, P10-K2/K4/K10, P6-K2 | Medium | CPU-only monitoring; phone cost unknown | GPU deferred (C6) |
| P10-K1 / K3 | High / Medium (unverified) | S-Log in live view; full or legal range | Hardware H10-3/H10-4 |
| P12-K1 / K2 | Medium | Phone decoding of HEIF/RAW/video; no maker-note fields | Hardware; not guessed |
| P6-K1 / P11-K6 | Medium | Body-side changes take up to about 2 s to appear | Kept (C3) |
| P8-K5 | Low | `.part` leftovers in a SAF folder after a crash | Deferred (D-5) |
| P8-K10 | Low | Flaky ≥ 27 fps simulator threshold under host load | Kept (C7) |
| P10-K8 | Low | Scope dock overflow with 3+ panels in portrait | Kept (C10) |
| K-1 | Low | "about 2013–2018" wording vs the 2013–2016 table | Deferred (E4) |
| K-6, K-7, K-9 | Low | Unused live-view size fields; MTP reconnect kind; lens metadata `null` | Deferred (E5, B11) |
| K-10 / D14 | **User** | Release keystore only in this session's scratchpad | User action |

## Resolved in Phase 13

P12-K3, P12-K6 (pending hardware confirmation), P12-K11, P7-K4, P8-K1 option B, P7-K2 (magnifier part,
capability-gated), and the version not being bumped since 0.5.2.
