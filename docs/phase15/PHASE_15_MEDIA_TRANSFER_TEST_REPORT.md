# Phase 15 — Media transfer test report

**Hardware: NOT VERIFIED.** No file was transferred from a physical camera and nothing was saved
on a physical phone in Phase 15. Results are SIMULATOR or Robolectric (Android framework emulation
on the build computer).

## 1. Paths

| Path | Documented for | Software status | Hardware |
|---|---|---|---|
| Direct transfer after capture (PC Remote: RAW, JPEG, HEIF as the camera delivers) | USB / Wi-Fi PTP bodies | SOFTWARE VERIFIED: byte-for-byte, size check, filtered kinds still drained from the camera buffer, "only copy" when saving to PC only | NOT VERIFIED |
| Postview over Remote API (original if offered, else 2 MP labelled) | Remote API bodies | SOFTWARE VERIFIED | NOT VERIFIED |
| Card browsing and import (MTP), including movies | MTP bodies | SOFTWARE VERIFIED: listing, thumbnails, 96 MB file streamed (Phase 08), stale handles, delete only when listed and confirmed | NOT VERIFIED |
| Saving to Android (MediaStore, date folders, no overwrite, free-space check, pending files hidden) | All | TEST (Robolectric) | NOT VERIFIED |
| Interrupted transfer: partial file removed, history marked failed | All | SOFTWARE VERIFIED | NOT VERIFIED |

## 2. Phase 15 additions

The FX30 persona capture (SIM) confirmed that delivered files carry the model string the camera
reported (`IncomingFile.camera.model`), which the library uses for its "From camera" label and its
camera filter. With the P15-D1 fix, an unknown model's files keep the reported string and are not
relabelled as an older model.

## 3. Formats (from Phase 12, unchanged)

| Format | Transfer | View on phone |
|---|---|---|
| JPEG | SOFTWARE VERIFIED | TEST |
| ARW (RAW) | SOFTWARE VERIFIED | Embedded preview only (Android has no ARW decoder) |
| HEIF 4:2:2 | SOFTWARE VERIFIED (bytes) | Depends on the phone — NOT VERIFIED |
| XAVC S / HS (MP4) | MTP: SOFTWARE VERIFIED | Depends on the phone — NOT VERIFIED |
| MTS / MXF | Listed | Not playable |

## 4. Regression

`TransferManagerTest`, `VerificationTest`, `MediaPersistenceTest`, `StorageSpaceTest`,
`TransferHistoryClearTest`, `CardMediaSimTest`, `CaptureDuringLiveViewSimTest`,
`LibraryRepositoryTest`, `LibraryUiTest` ran in the Phase 15 full build (see the automated test report).
