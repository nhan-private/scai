# Phase 08: Media transfer report

Labels: **[SIM]** simulator, **[TEST]** logic or Robolectric test, **[HW]** physical camera. There are **no [HW] results** in this phase.

## 1. Transfer engine (STEP 7, re-checked)

`TransferManager` is the single path from camera to phone. It handles:
- captures in PC Remote mode;
- automatic import of new card files;
- manual card import;
- Remote API postviews and contents.

| Requirement (brief §4) | How | State |
|---|---|---|
| Separate from live view | Card imports run on their own worker coroutine. Captures are read by the camera session's drain loop, not on the UI thread | Present (but see §4 for the protocol lock) |
| Media list, thumbnails | `CameraSession.listMedia/thumbnail`. MTP: GetObjectHandles/GetObjectInfo/GetThumb. Remote API: contents list | Present; thumbnails are cached per camera |
| Large files | Streamed chunk by chunk (`StreamSink`) straight into the destination stream. Never held in RAM | Present; **measured** in §3 |
| Progress, speed | Bytes, %, MB/s per transfer. Summary on the Capture screen | Present |
| Timeout, disconnection | GetObject timeout 60 s (captures) / 120 s (card). On a disconnect a card job becomes "Camera disconnected" without using a retry | Present |
| Resume / re-transfer | Re-queued automatically on reconnect. After an app restart, the file is found again on the card by name, date and size. Whole-file re-transfer: PTP has no resumable GetObject that SCAI uses | Present |
| Integrity | Byte count = announced size; format signature (JPEG SOI/EOI, TIFF, ftyp, TS); stored size = bytes written; SHA-256 recorded | Present |
| No overwrite | New name `name (n).ext` in the private library and folders; MediaStore never overwrites | Present |
| Temp clean-up | `.part` files, cache temp files and SCAI's own pending MediaStore items are removed at start-up; a failed or cancelled transfer aborts its target | Present (SAF `.part` files: known issue P8-K5) |
| Queue, no duplicates | One worker. A file already queued or active is not queued again. Saved files are recognised by camera, name, size and source id, and by SHA-256 | Present |
| Incomplete files never shown as complete | MediaStore `IS_PENDING=1` and private `.name.part` until verification passes | Present |

### States the user sees (brief §4: distinguish clearly)

| Brief state | SCAI state / indicator |
|---|---|
| New file created on the camera | Card browser: file listed with no phone badge. Capture: "camera working" until the buffer reports it |
| Transferring | `RECEIVING` (bytes, %, speed) |
| Transfer complete | `VERIFYING` (size, signature, stored size, hash) |
| Saved on Android | `SAVED` (+ "Saved & verified" banner; card browser shows the **new phone badge**, P8-6) |
| Failed / not verified | `FAILED` with the reason; `DUPLICATE`, `SKIPPED`, `CANCELLED` with their reason |

## 2. Changes in Phase 08

| ID | Change | Files | Evidence |
|---|---|---|---|
| P8-1 | **Free-space check before reading a file.** Needs the file size plus a 64 MB reserve. When there is not enough room: card imports fail with "Not enough free space … Free some space, then tap Retry" (no retry is used up). Captures are handled as in the [shooting report](PHASE_08_REMOTE_SHOOTING_REPORT.md). If free space cannot be known (a chosen SAF folder), the transfer is not blocked | `TransferManager.storageShortfall`, `MediaWriter.availableBytes`, `InsufficientStorageException` | [TEST/SIM] `StorageSpaceTest` (4) |
| P8-3 | **Delete on the camera (MTP)**, only when the camera lists PTP DeleteObject (`Capability.CONTENT_DELETE`) and the user confirms. Safety checks: the file is looked up again and must have the same name and size (handles change between sessions). Protected files are refused before anything is sent. Success is reported only when the camera answers "no such object" afterwards | `PtpCardSession.deleteMedia`, `CameraSession.deleteMedia`, `MediaController.deleteFromCard` | [SIM] `CardMediaSimTest` (5) |
| P8-6 | **Phone badge on card thumbnails** for files that already have a verified copy on this phone | `LibraryScreen.CardThumb` | UI only |
| P8-9 | **Simulator card (MTP)** for tests: storage, handles, object info, thumbnails, delete, protection; a "deletes nothing but answers OK" mode; paced object transfer | `SimulatedSonyCamera` (test source) | – |

Before Phase 08, card mode had **no automated tests at all**. It now has 6.

## 3. Large-file measurement [SIM]

From `CardMediaSimTest.largeFileStreamsByteForByteWithoutBufferingTheWholeFile` ([output](benchmarks/card-large-file.txt)):

| Item | Result |
|---|---|
| File | 96 MB `C0001.MP4` from the card, PTP/IP over loopback |
| Integrity | Byte count and SHA-256 identical |
| Streaming | First data reached the destination after 64 KB; progress reported while running |
| Heap growth during the transfer | ≈ 2 MB (includes garbage not yet collected; informative only) |
| Speed | ≈ 870 MB/s. **This is loopback; it says nothing about USB or Wi-Fi speed** |

## 4. Effect on live view

Sony PTP has one command channel, and the camera serves the captured file (0xFFFFC001) in a single GetObject. While a file is read, no live-view frame can be requested. Measured with SCAI's real capture and live-view code [SIM] ([output](benchmarks/capture-during-liveview.txt)) (standalone run; the run inside the final full build gave 48 ms / 705 ms / 2.88 s, see [test results](PHASE_08_TEST_RESULTS.md)). Frame rate 30 fps; file sizes and link speeds are **assumptions**:

| Case | Longest live-view gap | Live view during capture | Shutter → last byte |
|---|---|---|---|
| T0: 0.4 MB shot, unpaced | 36 ms | 25.4 fps | 275 ms |
| T1: 24 MB ARW + 8 MB JPEG at 35 MB/s | **667 ms** | 8.4 fps | 1.19 s |
| T2: same at 8 MB/s | **2.87 s** | 2.4 fps | 4.12 s |

- Live view resumes between the two files of a RAW+JPEG pair, and after the transfer.
- Card imports (MTP) do not affect live view, because MTP mode has no live view.

**Not changed in this phase** (brief §12: report protocol limits before major changes). The proposal is in the [handoff §3](PHASE_08_NEXT_PHASE_HANDOFF.md):
1. Read the file in parts (PTP GetPartialObject 0x101B) and let live-view frames in between the parts.
2. Whether Sony bodies accept partial reads of the in-memory capture object, and whether a partial read releases it from the buffer, is **unknown**. With save destination "phone only", a wrong guess could lose the only copy, so it needs a hardware check first.

## 5. Formats

The transfer is a byte copy, so any format the camera offers is transferred unchanged.

| Format | Signature check | MIME | Transferred in tests | Hardware |
|---|---|---|---|---|
| JPEG | SOI + EOI | image/jpeg | Yes [SIM/TEST] | NOT VERIFIED |
| ARW (RAW) | TIFF header | image/x-sony-arw (Downloads fallback on OEMs that refuse it) | Yes [SIM/TEST] | NOT VERIFIED |
| HEIF (.HIF) | `ftyp` box | image/heif | Signature unit test only | NOT VERIFIED |
| MP4 / XAVC S, XAVC HS | `ftyp` box | video/mp4 | Yes, 96 MB [SIM] | NOT VERIFIED |
| MTS | TS sync | video/mp2t | Unit test | NOT VERIFIED |

**No file format has been transferred from a real camera.**
