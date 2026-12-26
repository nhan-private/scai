# Phase 13 — Autonomous decision log

Branch `claude/admiring-franklin-822ujj`. Written 2026-12-13 under the user's Phase 13 authorization:
open questions are resolved by Claude without asking, using evidence. Unverifiable decisions are
made safe and reversible, and each one comes with a verification plan.

**Evidence labels** (used in every row):

| Label | Meaning |
|---|---|
| **DOC-SONY** | Official Sony documentation (cited in the Phase 02–04 research packages) |
| **DOC-3P** | Third-party documentation or source code, mainly libgphoto2 `camlibs/ptp2` (`ptp.h`, `config.c`, master branch, fetched 2026-12-13) |
| **CODE** | Verified by reading SCAI's own source |
| **TEST** | Automated unit or Robolectric test with synthetic data |
| **SIM** | SCAI's real code against `SimulatedSonyCamera`. This proves SCAI's behaviour, not a camera's |
| **HW** | Physical FX30 / phone test. **None exists yet**, so every HW cell reads **NOT VERIFIED** |

Status values: **Implemented**, **Kept** (the current default is confirmed as the decision),
**Deferred** (a genuine limit blocks it), **User** (only the user can act).

---

## A. Phase approvals and process

| # | Original question | Decision | Reasoning / evidence | Implemented? | Verification | Remaining risk |
|---|---|---|---|---|---|---|
| A1 | Phases 05–12 were never explicitly approved. Can Phase 13 start? | Treat them as approved. | The Phase 13 authorization tells me to resolve unanswered approvals myself. Every phase was built, tested and pushed. | n/a | Each phase's build report | None for the code. Hardware validity of earlier phases is still open (see H-series) |
| A2 | D1: approve the Phase 04 architecture? | Approved (it has been the basis of Phases 05–12). | CODE: Phases 05–12 follow it without a major deviation | n/a | – | – |
| A3 | Phase 13 had no "original deliverables" list. | Deliverables: this log, a consolidated report, an implementation report, test results, known issues, a build report, a consolidated hardware plan, and the next-phase handoff. | Same set as earlier phases, plus the two documents the brief requires | Yes | Files in `docs/phase13/` | – |

## B. Camera identification, capability mapping and protocol

| # | Original question | Decision | Reasoning / evidence | Implemented? | Verification | Remaining risk |
|---|---|---|---|---|---|---|
| B1 | **P7-K2 / P11 / Phase 09 "Focus Magnification if supported":** no PTP command was known for the focus magnifier. | Add a **capability-gated** camera focus magnifier: STEP (0xD2CB), EXIT (0xD2CC), arrow keys (0xD2CD–0xD2D0). Each key is sent as press (2) then release (1) with SetControlDeviceB, u16. The control is shown only when the camera lists 0xD2CB **and** 0xD2CC, and the arrows only when it lists all four keys. Support is classified **Partial** (SCAI does not read back the magnification or position). | **DOC-3P:** `ptp.h` names `PTP_DPC_SONY_FocusMagnifier 0xD2CB`, `FocusMagnifierCancel 0xD2CC` and `RemoteKeyUp/Down/Left/Right 0xD2CD–0xD2D0`. `config.c` `_put_Sony_FocusMagnifyProp` sends `ptp_sony_setdevicecontrolvalueb(…, val ? 2 : 1, UINT16)`, and its comment says this "step-based magnify" is used for the ILCE-7M3. **CODE:** the same SetControlDeviceB path already drives the shutter, AF and movie buttons. Gating on what the camera lists follows the Phase 05 rule (capabilities come from the camera, never the model name). | **Yes** | **SIM:** `FocusMagnifierSimTest` (4 tests: hidden without the codes, exact press/release sequence, unlisted arrow refused before sending). **TEST:** `ControlSupportTest`, `Phase13UiTest`. **HW: NOT VERIFIED.** | The FX30 may not list these codes (then nothing is shown), or may react differently from the α7 III. libgphoto2 also documents a newer 0xD254 setting (magnification + x/y, "used by A7 IV/V"); SCAI does not use it because its value format was not tested by anyone SCAI can cite for the FX30. Reversible: the UI disappears when the capability is absent. |
| B2 | Should SCAI use **0xD254 FocusMagnifierSetting** (absolute magnification and position)? | **Deferred.** It is named in diagnostics only. | **DOC-3P:** a u64 enum, `(mag×10)<<32 \| x<<16 \| y`, with x ≤ 639 and y ≤ 479, set with SetControlDeviceA. Writing a 64-bit value in a format no one has confirmed on the FX30 risks an error state. The key-press path (B1) is the safer first step. | No (named only) | The FX30 export lists whether 0xD254 is present and what its value is after B1 presses | Low |
| B3 | **Custom WB capture** (P7-K2) | **Deferred.** The reason text now cites the libgphoto2 codes. | **DOC-3P:** `ptp.h` names `CustomWBCaptureStandby 0xD2DF`, `…StandbyCancel 0xD2E0` and `CustomWBCapture 0xD2E1`, plus state properties 0xD26B–0xD270. But `config.c` has **no** implementation and no sequence: which states to wait for, what area or frame size to send. Guessing a multi-step sequence that changes a stored camera setting would break the "no assumed protocol support" rule. | Names and reason text only | An FX30 export shows whether the state properties exist | The feature stays unavailable |
| B4 | **Exposure lock / AWB lock** (P11-K3) | **Deferred.** The codes are named for diagnostics. | **DOC-3P:** `AFLButton 0xD2C4`, `AWBLButton 0xD2D9` and `FELButton 0xD2C9` are named, together with the indications 0xD217, 0xD24E and 0xD21F. None is used in `config.c`, so it is not documented whether a press toggles the lock or holds it only while pressed. A lock left on by mistake would silently change exposure. | Names only | Export after the user presses AEL on the body (0xD217 value) | The feature stays unavailable |
| B5 | **Cine EI, base ISO, gamma, S&Q / project frame rate** (P11-K1, D9) | **Deferred**: display-only (D9 default kept). | **DOC-3P:** libgphoto2 has no code for any of them. **DOC-SONY:** the PTP code tables are in the gated Camera Remote SDK / Command docs (D12). | No | Phase 11 step 10 (body-side changes plus exports) reveals any new codes | Unchanged |
| B6 | **Raw "Code 0x…" values** for movie format 0xD241, record setting 0xD242 and picture profile 0xD23F (P7-K1, P11-K2) | **Kept as raw codes.** No value table is invented. | **DOC-3P:** libgphoto2 has no value tables for these. A wrong label ("S-Log3" on the wrong code) is worse than an honest code. | No | Phase 11 step 10 mapping session → then add a table marked with its source | Usability cost stays |
| B7 | Other newly named libgphoto2 codes (FormatMedia 0xD2CA, RemoteTouch 0xD2E4/E5, FocalPosition 0xD24C, magnifier status 0xD22F/0xD230, …) | **Named in `SonyCode` for diagnostics; never sent.** Control codes are added to `SonyCode.buttons` so they are never shown as editable properties. | **DOC-3P.** FormatMedia would erase the card, so it is deliberately never offered. | **Yes** | **TEST** (`magnifierKeysAreNotShownAsEditableProperties`) | None |
| B8 | **D2: SDIO protocol level 200** | **Kept** (200). | No FX30 export says otherwise. Changing it without evidence could break the connection. | Kept | First FX30 export (camera-reported level) | K1: Sony may drop PTP 2 support in 2027 [DOC-SONY] **Revised in 0.8.0:** 3.00 is asked first, with 2.00 as fallback; recordings in libgphoto2 show that newer bodies hide most settings in 2.00 ([PROTOCOL_LEVELS](../PROTOCOL_LEVELS.md)). NOT VERIFIED on hardware. |
| B9 | **D6: GetObjectInfo before GetObject** | **Kept off** (probe only). | No A/B evidence | Kept | A/B export | – |
| B10 | **D4: live-view quality 0xD26A** | **Kept read-only.** | Its option meanings are unknown. Lowering quality "for fps" conflicts with the Phase 06 rule not to reduce image quality without need. | Kept | Export shows the values | – |
| B11 | **D10: lens information source** | **Kept: EXIF from saved files only.** | The 0x9223 layout is undocumented [DOC-3P: absent from libgphoto2]. `FocalPosition 0xD24C` is named but is a focus position, not lens identity. | Kept | H12 (an export with Sony and third-party lenses) | Lens metadata stays `null` during live view (K-9) |
| B12 | **D5: SSH "Access Authen." Wi-Fi** | **No.** | The handshake is undocumented publicly; a reverse-engineered security protocol is out of scope. | Kept | – | Users must turn off Access Authen. |
| B13 | **D11: Bluetooth via Companion Device Manager** | **Kept: custom scan.** | No hardware result (H11) shows that the custom scan fails | Kept | H11 | – |
| B14 | **D8: HDMI→UVC with a USB hub for control** | **Kept: Wi-Fi control only.** | Untested hub behaviour on the user's phone | Kept | Hub test | – |
| B15 | **D12: apply to Sony for the SDK / Command documents** | **User decision.** | DOC-SONY: Camera Remote Command is for corporate applicants only; only the user can apply or accept a licence. | – | – | Blocks B3–B6 if libgphoto2 never documents them |

## C. Live view, control engine and performance

| # | Original question | Decision | Reasoning / evidence | Implemented? | Verification | Remaining risk |
|---|---|---|---|---|---|---|
| C1 | **P8-K1:** live view pauses while a captured file downloads over PTP. Option A (chunked reads with live view between them) or B (a note)? | **Option B implemented; Option A deferred.** The monitor shows "Live view paused while the photo downloads from the camera" only on PTP links (USB PC Remote / Wi-Fi PTP/IP), only for camera photos (remote capture or the body's own shutter), and only while one is being received. | **SIM:** Phase 08 measured the stall (0.67 s for 32 MB at 35 MB/s). Option A needs GetPartialObject behaviour on the FX30's in-memory capture object, which is unknown; an interrupted partial read could lose the only copy of a "phone only" capture. B is pure UI and has no data risk. | **Yes** (B) | **TEST:** `cameraPhotoDownloadIsPublishedWhileReceiving`. **HW: NOT VERIFIED** (stall length on FX30) | The stall itself remains. Revisit A with an FX30 export showing GetPartialObject in the operations list |
| C2 | **P7-K4:** the out-of-date-settings note was missing on the monitor's quick chips | **Implemented:** a warning pill on the monitor while a settings read has failed. It shares one stacked pill column with the digital-zoom and download notes, so they never overlap. | CODE: `CameraStatus.propertiesStale` already existed | **Yes** | **TEST:** `Phase13UiTest` (EN + VI screenshots) | – |
| C3 | **D3 / P6-K1:** refresh policy and delay | **Kept:** events plus a 2 s backup poll. | It is the Phase 06 measured default. Tuning needs the FX30 event rate. | Kept | Phase 06 procedure (export `refresh` counters) | Body-side changes take up to about 2 s to appear |
| C4 | **P7-K6:** busy-retry constants | **Kept** (estimates, labelled). | No hardware timing exists | Kept | Export "DeviceBusy retries" | – |
| C5 | **P6-K5 / P7-K8 / WP3:** dedicated PTP thread or arbiter | **Deferred.** | No measured lock contention; adding threads without evidence raises race risk (Phase 06 rule) | No | Export lock-wait share | – |
| C6 | **D7 + P6-K2, P9-K1/K2, P10-K2/K4/K10:** GPU (AGSL) path for overlays, sharpening and LUT | **Deferred.** | Phone CPU cost is unknown (only 4-core host numbers exist). A shader cannot be run or validated in this environment, and an untested shader can crash on the user's GPU. The Phase 09/10 handoffs give the trigger: more than 20 % fps loss on the phone with the typical tool set. | No | Phase 09 / 10 hardware steps | All-features-on may stutter on a phone |
| C7 | **P8-K10:** flaky `≥ 27 fps` simulator threshold | **Kept as is** and tracked. | Lowering a threshold to get green hides regressions | No | Recurrence count in builds | Occasional false failure under host load |
| C8 | **P10-K1 / K3:** S-Log in live view; full or legal range | **Deferred to hardware.** | Unknowable without the FX30 (Phase 10 steps H10-3/H10-4) | No | H10-3, H10-4 | Scope levels on log live view may be misread |
| C9 | **P10-K11:** "Reset view" also resets the input profile to Rec.709 | **Kept.** | "Reset" returning to the neutral reference is the expected meaning. The Phase 10 UI states it. | Kept | – | – |
| C10 | **P10-K8:** scope dock overflow with 3+ panels in portrait | **Kept** (pre-existing swipe behaviour). | A layout redesign is out of scope ("no UI redesign") | No | H10-9 | Cosmetic |

## D. Media, storage and Android

| # | Original question | Decision | Reasoning / evidence | Implemented? | Verification | Remaining risk |
|---|---|---|---|---|---|---|
| D-1 | **P12-K3:** "Clear" in Transfers deleted SAVED records, so files lost "From camera" and the camera model. It also broke duplicate detection: `findSaved` queries those rows, so a re-import created a second copy. | **Implemented:** database v2 adds a `hidden` column. "Clear" hides SAVED rows and deletes only DUPLICATE / SKIPPED / CANCELLED rows. The list query skips hidden rows; Library lookups and duplicate detection still use them. | CODE: `TransferDatabase.clearFinished` deleted SAVED rows; `findSaved` and `savedModelsByUri` depend on them | **Yes** | **TEST:** `TransferHistoryClearTest` (clear semantics, plus migration of a real v1-schema database) | **Schema change** (impact below) |
| D-2 | **P12-K6:** RAW embedded preview ignored EXIF orientation | **Implemented:** the preview is turned upright with the file's EXIF orientation (all 8 values, including mirrored ones) in both the thumbnail and the viewer. | Standard EXIF semantics; Robolectric tests use synthetic bitmaps | **Yes** | **TEST:** `RawPreviewOrientationTest` (4 tests). **HW: NOT VERIFIED** with real ARW files | If Sony stores the IFD1 preview already rotated, portrait previews would be over-rotated. Check in Phase 12 hardware step 3 |
| D-3 | **P12-K11:** deprecated non-mirrored icons | **Implemented:** `Icons.AutoMirrored.Rounded.Sort` and `RotateRight` | Compiler deprecation | **Yes** | Build (warnings) | – |
| D-4 | "Organise by date" default off (Phase 08) | **Kept off.** | Turning it on would silently change where existing users' new files go | Kept | – | – |
| D-5 | **P8-K5:** stale `*.part` files in a chosen SAF folder | **Deferred.** | Deleting files in a user-chosen folder at start-up needs proof that SCAI created them. SAF exposes no owner, and the brief forbids deleting user data. They are never shown as complete files. | No | – | Leftover `.part` files after a crash |
| D-6 | **P8-K9:** a transfer-history query per card thumbnail | **Kept.** | No measured slowness | No | Phone test | – |
| D-7 | **P12-K1 / K2 / K7 / K8:** HEIF/RAW/video decoding per phone; maker notes; MTS/MXF; rename consent | **Kept** (Android or format limits) | Unchanged since Phase 12 | No | Phase 12 hardware steps | – |

## E. Release, build and project

| # | Original question | Decision | Reasoning / evidence | Implemented? | Verification | Remaining risk |
|---|---|---|---|---|---|---|
| E1 | The version stayed 0.5.2-beta (code 7) through Phases 05–12 | **0.6.0-beta (versionCode 8).** It installs over 0.5.x with the same certificate. A release-notes entry was added. | The database schema changed (D-1), so the version must change too. Phase 04 planned "0.6.0 release notes". | **Yes** | Build report (APK metadata) | – |
| E2 | **D13:** split into Gradle modules | **Not now.** | Single-module build time is acceptable (about 15 min with lint), and there is no multiplatform need | Kept | – | – |
| E3 | **D14:** release keystore custody | **User action required.** | The keystore and its password exist only in this session's temporary scratchpad. Claude must not expose signing credentials, so it cannot hand them over in chat or commit them. | – | – | **If the scratchpad is lost, installed builds can no longer be updated in place** (uninstall needed). |
| E4 | K-1: text says Remote API bodies are "about 2013–2018", but the model table says 2013–2016 | **Deferred** (text only). | The exact final model is not established. A source edit during the release build would have made the APK differ from the commit. | No | – | Inconsistent wording only |
| E5 | K-6 `liveViewWidth/Height` never set; K-7 MTP reconnect kind | **Deferred** (Low) | No user-visible effect found | No | – | – |

### Impact of the one schema change (D-1)

- **Upgrade:** v1 → v2 runs `ALTER TABLE transfers ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0`. Existing rows stay visible. Tested on a database created with the exact v1 schema.
- **Downgrade:** installing 0.5.x over 0.6.0 is already blocked by Android (lower versionCode). If forced on a debug build, Android's default `onDowngrade` refuses to open the database. Uninstall/reinstall clears it. No user media is stored in this database (only history, favourites and albums).
- **Reversal:** to restore the old behaviour, change `clearFinished` back to a delete. The column can stay.

---

## Summary counts

| Category | Count | Items |
|---|---|---|
| Rows in this log (each one a decision recorded) | 40 | A1–A3, B1–B15, C1–C10, D-1–D-7, E1–E5 |
| Process decisions | 3 | A1–A3 |
| Implemented in code | 8 | B1, B7, C1 (option B), C2, D-1, D-2, D-3, E1 |
| Kept as the current default (decided: no change, with reasons) | 17 | B6, B8–B14, C3, C4, C7, C9, C10, D-4, D-6, D-7, E2 |
| Deferred for a genuine technical limit | 10 | B2, B3, B4, B5, C5, C6, C8, D-5, E4, E5 (and option A of C1) |
| Need the user | 2 + hardware session | B15 (Sony SDK application), E3 (keystore custody); the FX30/phone session |

B3 and B4 also changed code (code names and the reason text), but the features stay unavailable,
so they count as deferred.

The consolidated report is in [PHASE_13_CONSOLIDATED_REPORT.md](PHASE_13_CONSOLIDATED_REPORT.md).
