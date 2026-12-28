# Phase 08 next-phase handoff

**Status:** Phase 08 is complete as far as it can go without hardware. **Phase 09 has not been started.** It needs your explicit approval.

## 1. State at the end of Phase 08

| Area | State |
|---|---|
| Remote shooting (single, burst, brackets, timer, REC with confirmation) | Implemented since STEP 7, re-checked [SIM] |
| Capture → transfer → verify → save | Implemented. The private library is tested end to end [SIM+TEST]. Gallery / SAF: NOT VERIFIED |
| Storage full | Handled (P8-1) |
| Date folders | Optional setting (P8-2) |
| Card browser: list, thumbnails, import, phone badge, delete with confirmation | Implemented. Delete only when the camera offers it (P8-3, P8-6) |
| Media support table | In the diagnostics export (P8-4) |
| Vietnamese notices | Done (P8-5) |
| Live view during a capture transfer | Pauses while the file is read (P8-K1). Measured [SIM], not changed |
| Hardware verification | **None** |

## 2. Recommended next step: one hardware session (Phases 06–08 together)

Run the [Phase 06 procedure](../phase06/PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md) and the [Phase 07 control steps](../phase07/PHASE_07_NEXT_PHASE_HANDOFF.md), then these steps with the FX30.

**USB "Remote Shooting" (PC Remote):**
1. Set the camera to RAW+JPEG, and to HEIF if you use it. Take a single shot from SCAI. Check that both files appear in Gallery → SCAI and that their sizes match the card. Note the time from shutter to "Saved & verified", and how long live view pauses.
2. Take a 2 s burst, then a bracket. Check that every frame is saved.
3. Start and stop recording from SCAI. Note whether SCAI shows "Recording" (confirmed) or "Unconfirmed". Then start recording with the camera's REC button and note what SCAI shows.
4. Turn on Organise by date. Shoot once, then check `Pictures/SCAI/<today>`.

**USB "MTP":**

5. Open Library → On camera: check the list, thumbnails and phone badges. Import a movie and check that its size matches.
6. If a delete button appears, delete **one test file** you don't need. Check on the camera that it is gone. If no button appears, the FX30 does not offer deleting.

**Storage:**

7. Fill the phone to under 100 MB free, set the camera to "phone only", and shoot. Check that the notice appears and the camera keeps the image. Free some space and check that the image is saved.

**Export diagnostics** in each mode. The export contains:
- the "Media support" table;
- the MTP operations line;
- the transfer speeds in the transfer centre.

## 3. Proposal: live view during capture transfer (P8-K1; needs a decision, not implemented)

| | |
|---|---|
| Evidence | [SIM] 0.67 s gap per 32 MB shot at 35 MB/s; 2.9 s at 8 MB/s. Cause: one PTP command channel and a single GetObject for the captured file |
| Option A | Read the capture object with GetPartialObject (0x101B) in pieces of about 1 MB, and let live-view requests in between. Only if the camera lists 0x101B. On any error, fall back to GetObject for the rest. **Unknown:** whether Sony accepts partial reads of 0xFFFFC001, and whether the first partial read releases the object from the buffer. That would be data loss with "phone only" |
| Option B | Keep the whole-file read, and show "Transferring photo… live view paused" on the monitor instead of a frozen frame |
| Recommendation | Do B now (UI text only). Do A only after the FX30 export shows 0x101B and a test with "phone + card" proves that partial reads keep the object |

## 4. Candidate Phase 09 scope (for approval)

Depends on the hardware session:
1. Fixes found on hardware (Phases 06–08).
2. P8-K1 option B, and A if proven.
3. P7-K1 (map the raw video codes) and P7-K2 (magnifier, custom WB, Cine EI), using the exports.
4. Otherwise, the next item in the Phase 04 roadmap.

## 5. Decisions waiting for you

| Decision | Default used |
|---|---|
| Approve Phase 08 and the next step | Waiting |
| P8-K1 option A / B | Neither implemented |
| Organise by date on by default? | Off (keeps the current album layout) |
| D14 release keystore custody | Unchanged (scratchpad only) |
| Version bump | Not bumped (0.5.2-beta) |
