# Phase 08 known issues

Severity: Critical / High / Medium / Low. **No Critical issue is open.**

## Fixed in Phase 08

| ID | Severity | Issue | Fix | Evidence |
|---|---|---|---|---|
| P8-B1 | Medium (was STEP 7 open issue) | With the phone's storage full and the camera saving to "phone only", a capture was read out of the camera and lost | Free-space check before reading. The only copy stays in the camera's buffer until there is room (P8-1) | [SIM+TEST] `onlyCopyStaysInTheCameraBufferUntilThereIsRoom` |
| P8-B2 | Low | A card import with no room started, filled the phone and then failed, using up a retry | Checked before starting. Message "Free some space, then tap Retry". No retry is used up | [TEST] `StorageSpaceTest` |
| P8-B3 | Low (was STEP 7 open issue) | Transfer and camera notices were English only | Pattern and sentence-wise Vietnamese translation (P8-5) | [TEST] `NoticeTranslationTest` |
| P8-B4 | Low | Card mode (MTP) had no automated tests | Simulator card + `CardMediaSimTest` | 6 tests |

## Open

| ID | Severity | Issue | Evidence / cause | Plan |
|---|---|---|---|---|
| P8-HW | High (verification gap) | **No capture, recording, transfer, save or delete has run on a real camera or phone** | No hardware attached | Hardware session ([handoff §2](PHASE_08_NEXT_PHASE_HANDOFF.md)) |
| P8-K1 | Medium | **Live view stops while a captured file is transferred** over Sony PTP: 0.67 s for a 32 MB RAW+JPEG at 35 MB/s, 2.9 s at 8 MB/s [SIM, assumed sizes and speeds] | One command channel; the capture object is read in one GetObject | Proposal (handoff §3): partial reads with live view interleaved. **Protocol behaviour unknown; not implemented** |
| P8-K2 | Medium | Gallery (MediaStore), the date subfolders in Gallery and SAF, and the Downloads fallback for RAW are not covered by automated tests | Robolectric has no MediaProvider | Device test (storage checklist) |
| P8-K3 | Low | "Delete on camera" exists only for MTP. Not for the Remote API, and not in PC Remote mode | PC Remote exposes only the capture buffer. Remote API deletion was not implemented (no hardware to check it) | Add only after evidence |
| P8-K4 | Low | Whether the FX30 offers DeleteObject in MTP mode is unknown. If it doesn't, the button is hidden | Decided by the camera's DeviceInfo | Export shows "DeleteObject offered" |
| P8-K5 | Low | Partial `*.part` files in a chosen SAF folder are not cleaned at start-up (they are never shown as complete) | Listing a SAF tree is slow | Unchanged from STEP 7 |
| P8-K6 | Low | The free-space reserve (64 MB) is an estimate. Free space for a chosen SAF folder is unknown, so it is never checked. Free space is read with `StorageManager.getAllocatableBytes`, which counts cache Android can clear (falls back to `StatFs`) | No portable API for SAF free space | Accepted |
| P8-K7 | Low | Captures use the time they are received for the date folder, not the EXIF date. Differs only if the camera clock is wrong or a capture arrives after midnight | The folder must be chosen before the first byte is written | Accepted |
| P8-K8 | Low | Thumbnails for card files exist only when the camera embeds one; the preview is labelled low-resolution | Protocol | By design |
| P8-K9 | Low | The phone badge on card thumbnails queries the transfer history once per visible thumbnail | Small cost when scrolling large cards | Batch the query if slow on a phone |
| P8-K10 | Low | `LiveViewSchedulingSimTest.nonBusyErrorNoLongerCapsAtFourFps` (a Phase 06 test, threshold ≥ 27 fps) failed once in a full build at 26.5 fps, while lint ran in parallel. It passed 3/3 times alone and in the next two full builds. Phase 08 does not touch this code path | Timing threshold on a shared 4-core machine | Watch; if it recurs, run the timing benchmarks in a separate Gradle invocation instead of lowering the threshold |
| Carried over | – | Phase 07 items (P7-K1 raw video codes, P7-K2 magnifier / custom WB / Cine EI, etc.) and Phase 06 items | See [Phase 07 known issues](../phase07/PHASE_07_KNOWN_ISSUES.md) | Unchanged |

## Regression risks introduced by Phase 08

| Area | Risk | Mitigation |
|---|---|---|
| Free-space check | A wrong free-space value from the device could block saving | Only blocks when the known free space is less than size + 64 MB. Unknown free space never blocks. Covered by tests both ways |
| Phone-only capture with a full phone | The camera's buffer stays full, so the camera may stop shooting until there is room | Intended: losing the only copy is worse. The notice tells the user why |
| Library query | The Gallery query now also matches `…/<album>/yyyy-MM-dd/` | Narrow LIKE pattern (`____-__-__`) |
| Delete on camera | A deletion removes the user's original | Explicit dialog that counts unsaved files. Name and size re-checked. Protected files refused. Success only when the camera confirms. Never triggered automatically |
| Translation | Pattern matching could translate a message wrongly | Exact table first; patterns are anchored to the whole message; tests cover each pattern |
