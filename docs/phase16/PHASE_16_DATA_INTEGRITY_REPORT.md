# Phase 16 — Data integrity report

Evidence: CODE, TEST (unit + Robolectric + simulator). Real-phone MediaStore behaviour: **NOT VERIFIED**.

| Requirement | Implementation | Evidence |
|---|---|---|
| Transfer completion | `VerifyingOutputStream` counts bytes; `finishVerification` throws "Incomplete transfer: x of y bytes" if the count differs from the camera-reported size | CODE, TEST |
| Integrity | byte count + file signature check (JPEG SOI/EOI, TIFF/ARW header, ISO-BMFF `ftyp`, MPEG-TS sync); SHA-256 computed on the phone side. The camera provides no checksum, so end-to-end comparison is impossible | CODE (`TransferManager` header comment), TEST (Phase 08) |
| Never show incomplete files | writes go to hidden `.part` (folder target) or MediaStore `IS_PENDING=1`; only published after verification | CODE, TEST |
| Destination | MediaStore `DCIM/SCAI/<date>` or user-picked SAF folder; checked before writing | CODE, TEST |
| Storage availability | free-space check (size + reserve) before starting | CODE, TEST |
| Duplicates | detected by camera identity + name + size + capture id, and by SHA-256 → state `DUPLICATE`, nothing written twice; existing files are never overwritten | CODE, TEST (Phase 08/12) |
| Interrupted transfer | FAILED with reason; partial file deleted; retry starts from zero (PTP partial reads not verified on Sony) | CODE, TEST |
| Temp cleanup | `MediaWriter.cleanupOrphans` at start removes `.part`, `cache/transfer` leftovers and stale pending MediaStore rows | CODE, TEST |
| Camera originals | **never deleted automatically.** Deleting card files exists only in the MTP browser, after an explicit confirmation dialog, and each deletion is confirmed by the camera no longer listing the file | CODE, TEST (Phase 08/12) |
| "Clear cache" | never touches library, Gallery, chosen folder, LUTs, presets, settings or the transfer folder | CODE, TEST (Phase 12) |

Phase 16 made no change to the transfer path; its tests ran again in the full build (see regression results).
