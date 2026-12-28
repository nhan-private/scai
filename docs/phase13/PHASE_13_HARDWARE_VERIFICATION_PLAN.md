# Phase 13 — Consolidated hardware verification plan (FX30 + Android phone)

This plan merges the hardware steps from Phases 06–12 into one ordered programme and adds the
Phase 13 checks. Every result starts as **NOT VERIFIED**. Record each step as PASS / FAIL / NOT TESTED,
with the phone model, the Android version and the FX30 firmware. Write down only what you observe.

Install 0.6.0-beta over the existing app (same signing key). Export diagnostics with
Connect → Info → Export.

## Session 1 — Live view and control (USB "Remote Shooting", about 60 min)

| Step | Source | What to do | Export lines / what to record | Answers |
|---|---|---|---|---|
| 1.1 | Phase 06 procedure | 5 min of live view, no tools → export | `loop.frames_per_s`, `loop.reply.not_ready`, request ms, USB link speed | Was the ~4 fps cause the one fixed in Phase 06 (K-LV)? |
| 1.2 | Phase 06 | Unplug during live view, then reconnect | Recovery message, time to the first frame | Recovery |
| 1.3 | Phase 07 §2 steps 1–3 | Change ISO, shutter, aperture, EV, WB and Kelvin from SCAI; tap ISO five times quickly; turn a body dial | Does the camera follow? Body-change delay (≤ 2 s expected); `DeviceBusy retries` | P7-K6, C3 |
| 1.4 | Phase 07 step 6 | Unplug during a setting change | Values match after reconnect | Recovery |
| **1.5 (M1)** | **Phase 13** | Control → Focus: is "Camera focus magnifier" shown? If yes: press Magnify 3×, each arrow once, then Exit. Watch live view in SCAI **and** on the camera screen | Whether the row appears; what each press does on the camera; any error toast. Export (`Capabilities:` line, properties 0xD22F/0xD230/0xD254 if listed) | **P13-K1**: B1 decision. If the row is absent, the FX30 does not list 0xD2CB/0xD2CC |
| **1.6 (M2)** | **Phase 13** | Pull the USB cable for 2 s while live view runs, plug it back | Does the "Camera settings could not be read" pill appear on Monitor, and does it clear? | C2 |
| 1.7 | Phase 07 step 7 | Export | "Control support" table | – |

## Session 2 — Capture, transfer and storage (about 40 min)

| Step | Source | What to do | Record | Answers |
|---|---|---|---|---|
| 2.1 | Phase 08 step 1 | RAW+JPEG single shot from SCAI | Both files in Gallery → SCAI with matching sizes; shutter-to-saved time; **whether the "Live view paused while the photo downloads" pill appears and for how long** | P8-K1, **C1** |
| 2.2 | Phase 08 steps 2–3 | 2 s burst; bracket; start/stop recording from SCAI and from the camera | Every frame saved; "Recording" confirmed or unconfirmed | – |
| 2.3 | Phase 08 step 4 | Organise by date on, shoot once | `Pictures/SCAI/<today>` | – |
| 2.4 | Phase 08 step 7 | Phone under 100 MB free, camera "phone only", shoot | Notice; image kept on the camera | P8-B1 |
| **2.5 (T1)** | **Phase 13** | After 2.1: Library → Transfers → **Clear**. Then open Library → On phone | The photos still show "From camera" and the camera filter lists ILME-FX30. Re-import the same photo from the card: it is reported as already saved, not copied twice | **D-1** |

## Session 3 — Card mode (USB "MTP", about 20 min)

| Step | Source | What to do | Record |
|---|---|---|---|
| 3.1 | Phase 08 step 5 / Phase 12 steps 9–10 | On camera list: search, RAW filter, largest first; import 5 files | Queued → % → Verifying → phone badge |
| 3.2 | Phase 08 step 6 | Delete one test file if the button appears | Gone on the camera? (or no button = no DeleteObject) |
| 3.3 | Phase 12 step 11 | Close the app during a large video import, reopen | Failed (Interrupted), Retry works, no partial file |

## Session 4 — Monitoring, scopes and LUT (about 45 min)

Phase 09 §2 steps 1–9 (tools one by one, the typical set, everything; zebra against the camera at 95 %;
peaking at ISO 6400; highlight warning; screen lock; guides), then Phase 10 steps H10-1 to H10-9 (scopes,
S-Log3 grey card, full/legal range, a real 33³/65³ LUT, the worst combination, the library, a bad file,
dock layout). Export after each step. Judge with the Phase 09 rule: more than 20 % fps loss with the
typical set makes the GPU path (decision C6) the next priority.

## Session 5 — Workflow, presets and code mapping (about 30 min)

Phase 11 §2 steps 1–10. Step 10 (PP1→PP8, record settings, body-side changes with an export after
each) is the input for mapping the raw codes (B6) and for finding any Cine EI / base ISO / S&Q
codes (B5).

## Session 6 — Media browser (about 40 min)

Phase 12 §2 steps 1–8. Phase 13 additions:

| Step | What to do | Record | Answers |
|---|---|---|---|
| **6.3a (R1)** | Shoot a **portrait** RAW (camera turned 90°). Open it in Library | Is the tile and the viewer upright? If it is over-rotated (sideways the other way), P13-K3 applies and the D-2 rule must be reversed for ARW | **D-2** |
| 6.x | Library sort chip and viewer rotate icon | Icons display correctly (no visual change expected) | D-3 |

## What to send back

All exports (`.txt`), screenshots of 1.5, 2.1, 2.5 and 6.3a, and the PASS/FAIL table. With these,
the decisions marked **NOT VERIFIED** in the decision log can be confirmed or reversed.
