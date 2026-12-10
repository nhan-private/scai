# Phase 08 — Android storage report

Labels: **[TEST]** Robolectric / logic test, **[SIM]** simulator, **[HW]** phone or camera. There are **no [HW] results** in this phase.
- The MediaStore (Gallery) path has never run on a real device.
- Robolectric has no real MediaProvider. That is why automated storage tests use SCAI's private library.

## 1. Capture → transfer → verify → save (brief §5, steps 1–5)

| Step | Implementation | Test |
|---|---|---|
| 1. Find the actual file on the camera | GetObjectInfo on the capture buffer handle 0xFFFFC001 (name, size, date from the camera); MTP: object handles; Remote API: postview / content URL | [SIM] `SonyPtpCameraSimulationTest`, `RemoteShootingProtocolTest`, `CardMediaSimTest` |
| 2. Transfer to Android | Streamed into the destination's output stream | [SIM] |
| 3. Check the received file | Byte count = announced size; format signature; stored size = bytes written; SHA-256 | [TEST] `TransferManagerTest`, `VerificationTest` |
| 4. Save through MediaStore or a suitable mechanism | MediaStore with `IS_PENDING` (Gallery), private library `.part` → rename, or a SAF folder `*.part` → rename | Private: [TEST]. Gallery/SAF: **NOT VERIFIED (device needed)** |
| 5. Mark as saved only when complete | `SAVED` only after publish | [TEST] `incompleteTransferIsNeverMarkedSaved`, `truncatedJpegFailsFormatCheck` |

End to end, from SCAI's shutter to a verified file: [SIM+TEST] `StorageSpaceTest.onlyCopyStaysInTheCameraBufferUntilThereIsRoom` (SonyPtpCamera → TransferManager → private library, RAW + JPEG).

## 2. Brief §5 additional requirements

| Requirement | State | Phase 08 change |
|---|---|---|
| Choose folder or album | Gallery album name, SCAI private library, or any SAF folder (SD card, USB drive, cloud) | – |
| Organise by capture date | **New setting "Organise by date"** (off by default, so existing albums stay as they are). Gallery uses `Pictures/<album>/yyyy-MM-dd`; a chosen folder gets a `yyyy-MM-dd` subfolder. Card imports use the date the camera reports; captures use the time they are received. The SCAI library lists the date subfolders | P8-2 |
| Keep original file names | Yes. On a clash: `name (n).ext` (private), the provider's own suffix (MediaStore), or a numbered name (SAF) | – |
| Avoid duplicates | By camera + name + size + capture id, then by SHA-256 of the content | – |
| RAW and camera formats | ARW, HEIF, JPEG, MP4/MOV/MTS are written byte for byte. If an OEM refuses ARW in Pictures, it is saved to `Download/<album>`, and the label says so | – |
| Not enough storage | **New:** a free-space check before reading a file (size + 64 MB reserve; `StorageManager.getAllocatableBytes`, which counts cache Android can clear). See the [transfer report](PHASE_08_MEDIA_TRANSFER_REPORT.md). Running out *during* a write is reported as FAILED with the system's error, and the partial file is removed | P8-1 |
| App closed or link lost during a transfer | Pending or partial items are removed at the next start. The transfer resumes on reconnect (card files) | – |
| Never delete originals on the camera unless asked | SCAI never deletes on the camera by itself. Deleting on the camera needs an explicit confirmation dialog, which says how many of the files are **not** saved on the phone (P8-3) | P8-3 |

## 3. If the camera protocol cannot transfer directly (brief §5, last paragraph)

| Limitation (evidence) | Alternative in SCAI |
|---|---|
| Movies in PC Remote mode: the protocol exposes only the still-image buffer (STEP 7 research, libgphoto2) | After recording, a notice says to switch the camera's USB mode to MTP; the card browser then imports the movie with verification |
| Wi-Fi Remote API: RAW is never sent, and some bodies send a 2 MP postview only | The postview is saved and labelled "Reduced postview"; the original stays on the card for later MTP import |
| Bluetooth: shutter/REC button only | Nothing is transferred; the UI says so |

No placeholder file is ever created in place of a missing one.

## 4. Storage hardware checklist (NOT VERIFIED)

1. Gallery destination: a JPEG and an ARW appear in Google Photos under `Pictures/SCAI`; the sizes match the card.
2. Turn on "Organise by date": the next capture goes to `Pictures/SCAI/<today>`, and the SCAI Library still lists it.
3. Fill the phone to under 100 MB free, then shoot with "phone only": SCAI shows the storage notice and the camera keeps the image. Free space, and the image is saved.
4. SAF folder on an SD card: capture, then check that no `.part` file is left after a forced stop.
