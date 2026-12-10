# Phase 08 — Remote shooting report

Labels:
- **[SIM]**: SCAI's real code run against the scripted simulated Sony camera (PTP/IP over loopback).
- **[TEST]**: logic or Robolectric test.
- **[HW]**: physical camera. **This phase has no [HW] result: no camera or phone was attached.**

## 0. Phase gate

- Phase 07 delivered its six reports (`docs/phase07/`) and stopped as required.
- Explicit approval of Phase 07 was **not** given in words. The Phase 08 brief was sent after the Phase 07 report, and that is taken as approval, as in Phase 07. If this is wrong, Phase 08 can be reverted as a unit (two commits).
- Read before starting:
  - Phase 04 architecture;
  - Phase 05–07 reports and handoffs;
  - `docs/MEDIA.md` (STEP 7);
  - `docs/COMPATIBILITY.md`;
  - the capture, transfer, storage and library sources.

## 1. Starting point

Most of the remote-shooting path already existed from STEP 7 and was re-checked here.

| Function | Where | State found |
|---|---|---|
| Shutter (single, burst, brackets, multi self-timer, SCAI self-timer) | `ShootingController`, `SonyPtpCamera.capture/startContinuous`, `SonyDrive.plan` | Present. Drive-mode-aware press and hold. A second shutter press while a capture runs is ignored (`compareAndSet`) |
| Capture completion | Camera's `ObjectInMemory` (0xD215) and ObjectAdded events → drain of handle 0xFFFFC001 | Present. A file is "received" only after the transfer and its checks |
| Movie start / stop | `VideoController`, `SonyPtpCamera.start/stopRecording` (MovieRecButtonHold 0xD2C8) | Present. Shown as STARTING until the camera's recording-state property confirms it. UNCONFIRMED when the camera reports no state. CONNECTION_LOST is reconciled after a reconnect |
| Duration | `RecordingState.startedAtMillis` | Shown only while recording is confirmed, or after the user starts recording from SCAI. Kept across a reconnect when the camera still reports recording |
| Movie file after recording | – | PC Remote mode cannot transfer movies (camera protocol). SCAI says so and points to MTP import |
| Feedback | Capture screen banner and transfer chips | Shows: sending, camera working (`capturing`), receiving (bytes and speed), verifying, saved and verified, failed with reason |

## 2. Changes in Phase 08 affecting shooting

| ID | Change | Why | Evidence |
|---|---|---|---|
| P8-1 | **Phone storage full during a capture.** With the camera set to "phone only", the image is **left in the camera's buffer**, not read into nothing. SCAI retries with back-off and saves it once there is room. With "phone + card", the file is not saved and the notice says it stays on the card | Before: when the destination could not be written, a capture with save destination "phone only" was drained and lost (STEP 7 open issue, Medium) | [SIM+TEST] `StorageSpaceTest.onlyCopyStaysInTheCameraBufferUntilThereIsRoom`: 2 files still in the camera buffer while full, then both saved |
| P8-5 | **Camera and transfer notices in Vietnamese** ("Recording stopped on the camera", "Photo taken but not transferred …", storage notices, movie-transfer note) | They were English-only (STEP 7 open issue, Low) | [TEST] `NoticeTranslationTest` |
| P8-4 | **Support table** for remote photo capture and video recording (and the media features) in diagnostics | Brief §7 | [TEST] `MediaSupportTest` |

Not changed:
- shutter sequences;
- recording logic;
- drive-mode handling;
- the half-press / AF path.

These have passed their tests since STEP 7 and Phase 05–07, and nothing measured called for a change.

## 3. Status the user sees (brief §3C)

| Stage | Shown as | Source of truth |
|---|---|---|
| Command sent | Shutter button busy (`capturing`); REC "Starting…" | SCAI |
| Camera working | Capture in progress until the camera's buffer reports the image | Camera property 0xD215 / events |
| File receiving | Transfer chip with bytes, % and MB/s | Transfer engine |
| File saving | "Verifying" | Byte count, signature, stored size, SHA-256 |
| Saved | "Saved & verified" banner with thumbnail | Only after publish |
| Error | Toast and transfer entry with the reason | Exceptions and camera response codes |

Recording is never shown as confirmed only because the command was sent. `RecPhase.STARTING` changes to RECORDING only on the camera's state. A body without a recording-state property shows UNCONFIRMED and asks the user to check the REC lamp.

## 4. Effect on live view

See [Media transfer report §4](PHASE_08_MEDIA_TRANSFER_REPORT.md#4-effect-on-live-view).
- Live view stops while a captured file is transferred over Sony PTP. This is a protocol limitation: there is one command channel, and the file is read in one transaction.
- **[SIM] measurement:** a 32 MB RAW+JPEG shot gives a gap of 0.67 s at an assumed 35 MB/s, and 2.9 s at an assumed 8 MB/s.
- A proposal is in the [handoff](PHASE_08_NEXT_PHASE_HANDOFF.md). It is not implemented.

## 5. Hardware status

No shutter, recording or capture-transfer operation has been run on a physical camera.

| Operation | FX30 | Other bodies |
|---|---|---|
| Single shot from SCAI | NOT VERIFIED | NOT VERIFIED |
| Burst, brackets, self-timer | NOT VERIFIED | NOT VERIFIED |
| Start / stop recording, state confirmation | NOT VERIFIED | NOT VERIFIED |
| Capture → transfer → verify → save | NOT VERIFIED | NOT VERIFIED |

Hardware procedure: [handoff §2](PHASE_08_NEXT_PHASE_HANDOFF.md).
