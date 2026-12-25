# STEP 7 — Remote shooting & media management

Status vocabulary as in [TESTING.md](TESTING.md). **Nothing here has been run with a Sony
camera or on a phone yet.**
- Protocol behaviour is tested against the simulated Sony PC Remote camera.
- Storage is tested with the real transfer pipeline under Robolectric, writing to SCAI's private
  library.
- The Gallery (MediaStore) path needs a device to test.

## What a capture does (Sony PC Remote over USB or Wi-Fi)

1. **Shutter.** SCAI sends AF-on and shutter press through SetControlDeviceB. How the shutter is
   handled depends on the drive mode the camera reports (`SonyDrive.plan`):

   | Camera drive mode | Shutter | Images expected per press |
   |---|---|---|
   | Single, self-timer (2/5/10 s) | held until the camera has focused, at most 2 s | 1 |
   | Multi self-timer (×3 / ×5) | the same | 3 / 5 |
   | WB bracket, DRO bracket | the same | 3 (one exposure, three images) |
   | **Continuous exposure bracket** (Bracket C ×3/×5/×9) | **held until the set has arrived** | 3 / 5 / 9 |
   | Single exposure bracket (Bracket S) | held until the camera has focused, at most 2 s | 1 per press, as on the camera |
   | Continuous (burst) | held while you hold SCAI's shutter; one tap: until the camera has focused, at most 1 s | while held |
   | Values SCAI does not know | held until the camera has focused, at most 1 s | 1 (never guessed) |

   The hold ends as soon as the camera reports focus (0xD213, as libgphoto2 does), reports that it found none, or a photo
   arrives. In manual focus it lasts 60 ms. A camera set to focus priority takes no photo when the button comes up earlier.
   If the camera found no focus and no photo arrives, SCAI says so after about five seconds. When the connection is closed
   while a button is held, SCAI lets go of it first.

   For a continuous bracket, SCAI releases the shutter once at least *N* images are in the
   camera's buffer and no new image has arrived for `max(1.5 s, 2 × exposure + 1 s)`. The
   exposure time comes from the camera's shutter-speed value, and the quiet period covers RAW+JPEG
   pairs. The camera stops on its own after the set, so holding slightly longer does no harm.
   When the camera keeps its photos on the card only, nothing arrives: SCAI does not wait, and says once per connection where
   to change it.
2. **Transfer.** Each image waits in the camera buffer (ObjectInMemory 0xD215) and is read from
   handle 0xFFFFC001.
   - It streams straight into its final destination (Gallery, SCAI library, or a chosen folder).
   - It is saved only after verification: byte count, format signature, the size Android stored,
     and a SHA-256 duplicate check.
   - Only then is it published. A capture is never kept only in app memory or cache.
   - For multi-image drive modes, SCAI keeps reading the buffer until the expected images have
     arrived.
3. **Confirmation.** The "Saved & verified" banner shows a thumbnail, and the last-capture button
   updates. RAW-only captures use the RAW file's embedded preview.

**Auto Transfer settings.** *Transfer automatically after capture*, *Over USB* and *Over Wi-Fi*
now apply to photos taken from SCAI as well as with the camera's own button.

- **Auto Transfer off:** images are still read out of the camera's buffer, otherwise the camera
  stops shooting when the buffer is full. They are not saved, and the user is told "Photo taken
  but not transferred … It stays on the camera card".
- **Camera saves to "phone only":** the image is always saved, whatever the filters say, because
  the phone holds the only copy.

**Storage failure.** If the chosen destination cannot be opened (folder permission revoked, or
the MediaStore refuses), the capture is saved to SCAI's private library with a note. Before this
fix it was lost.

## Video

Start and stop recording, recording status and duration are covered in
[VIDEO_CONTROLS.md](VIDEO_CONTROLS.md).

Recorded movies stay on the card. Sony PC Remote mode has no way to transfer them, which is a
camera limitation. To get them onto the phone:

- **USB in MTP mode:** browse and import from Library → Camera. New files are imported
  automatically if *Import new card files automatically* is on.
- **Wi-Fi Remote API cameras that list card contents:** same browser.

## Media browser (Library → Camera)

| Feature | How it works |
|---|---|
| Browse | Lists the card's photos and videos (MTP or Remote API content list), newest first |
| Thumbnails | The camera's own embedded thumbnails, cached for each camera |
| Preview | Tap a file: thumbnail (labelled as low resolution), type, size, date, dimensions, "Already saved on this phone", Import |
| Multi-select | Long-press to start selecting, then tap to add files; or Import all |
| Transfer progress | Transfer centre: each file with bytes, speed and state; summary on the Capture screen |
| Duplicates | Skipped if this camera file was already saved and the copy still exists; identical content is caught by SHA-256 |
| Interrupted transfers | See below |

**Interrupted-transfer recovery**
- **Link drops during a card import:** the transfer is marked *Camera disconnected* without using
  up a retry. When the same camera reconnects it resumes automatically.
- **App closed during a transfer:** on the next start, the partial file is deleted (private
  `.part`, cache temp file, or SCAI's own pending MediaStore item). The entry is marked
  *Interrupted* and resumes when the camera reconnects. SCAI finds the file on the card again by
  name, date and size, because object handles change between sessions. Only transfers from the
  last 7 days are resumed.
- **A capture download that keeps failing:** it is retried with an increasing pause (5 s doubling
  up to 5 min) instead of on every poll, and the user is told once. The image stays in the
  camera's buffer until it succeeds.

## Android storage

| Destination | Where | Permissions |
|---|---|---|
| Gallery (default) | `Pictures/<album>` and `Movies/<album>`. RAW files fall back to `Download/<album>` on OEMs that refuse RAW in Pictures, and the label says so | none on Android 10+ (SCAI writes only its own items) |
| SCAI library | app-private storage, hidden from gallery apps | none |
| Chosen folder | Storage Access Framework tree the user picked | that folder's grant (re-pick it if revoked; captures fall back to the SCAI library) |

Showing photos SCAI did not save needs `READ_MEDIA_IMAGES`/`READ_MEDIA_VIDEO` (or
`READ_EXTERNAL_STORAGE` on Android 12 and below). SCAI asks only when you choose "All device
media".

**Save to Gallery** (library selection bar and viewer) copies files from the SCAI library or the
chosen folder into the Gallery album. It is checked the same way as camera transfers, and the
original is kept.

## Bugs (STEP 7)

| Severity | Bug | Root cause | Fix |
|---|---|---|---|
| **Critical** | A capture was lost when the chosen destination failed (for example, folder permission revoked) | `TransferManager.open` turned a destination error into FAILED and drained the image into nothing. The camera had already removed it from its buffer, and with "phone only" it was the only copy | Captures fall back to SCAI's private library, with a note (`createTarget`) |
| High | A quick release during burst could reach the camera before the press, **leaving the shutter held** | Press and release were two independent coroutines with no ordering | Start and stop are serialised (UNDISPATCHED plus a fair mutex). Release goes to the session that pressed, without re-checking capabilities |
| High | After a refused burst press, auto-transfer and property polling stopped for the rest of the session, and AF could stay pressed | `captureInProgress` was set but never cleared on failure, and buttons were not released | Reset and release on every failure path (`releaseButtons`) |
| Medium | Auto Transfer off, and Over USB/Wi-Fi off, were ignored for photos taken from SCAI | The rules were checked only for camera-button imports | One rule for all captures, using the link the file arrived on (`IncomingFile.connection`) |
| Medium | A download that kept failing was retried every 0.7 s, creating a new failed entry each time | The drain loop retried on every poll signal | Increasing back-off and a single notice |
| Medium | A continuous exposure bracket recorded only its first frame | The shutter was released immediately; the camera needs it held for the whole set | Hold until the set has arrived (camera drive value and shutter speed) |
| Medium | WB/DRO bracket, multi self-timer and the end of a burst were treated as camera-button imports (subject to their rules) | The drain stopped after 250 ms without a new image | The drain waits for the expected count, with a quiet period based on the exposure time |
| Medium | Interrupted transfers could not be recovered after a restart, partial files were left behind, and a disconnect used up the retries | Jobs existed only in memory; there was no startup cleanup | Startup cleanup, resume on reconnect, and card lookup by stable identity |
| Low | RAW files that fell back to Downloads were labelled "Gallery · Pictures" | Label built from the first attempt | Label from the directory actually used |
| Low | Thumbnail blank for RAW-only captures | The system cannot thumbnail ARW files | Embedded-preview fallback (the same path as the library) |
| Low | Card thumbnails were fetched again on every scroll | No cache | LRU cache for each camera |
| Low | Remote API: one failed postview stopped the other images of the same capture from downloading | The first exception ended the loop | All images are downloaded, then the error is reported |

No Critical bug is open.

## Unresolved issues

| Severity | Issue | Cause |
|---|---|---|
| — verification gap | Not tested with an FX30 or any Sony body: shutter sequences, bracket hold behaviour, the drive and save-destination values the FX30 offers, buffer size, timing | No camera is attached to the build environment. The simulator implements SCAI's own understanding of Sony's behaviour (from libgphoto2 and Sony documentation), so it cannot reveal differences in a real body |
| — verification gap | The Gallery (MediaStore) destination, pending-item cleanup and Save to Gallery are not covered by automated tests | Robolectric has no real MediaProvider. They need a device test |
| Medium | If phone storage is **full**, a capture fails. With "phone only" save destination, that image is lost | No storage location is left to write to. The default destination "phone + card" keeps the original on the card |
| Low | A continuous bracket can be cut short if the camera pauses longer than the quiet period between frames (for example, long-exposure noise reduction) | The quiet period is based on the exposure time, not on processing the camera does after it. Use single bracket in that case |
| Low | A photo already saved by remote capture is recognised as a duplicate during a later card import only after it is downloaded (SHA-256) | Remote-capture and card files have different source identities |
| Low | Partial files in a user-chosen SAF folder are not cleaned up at startup | Listing a SAF tree is slow. They are named `*.part` and never shown by SCAI |
| Low | Transfer notices (toasts) appear in English | They come from the core layer and are not run through the UI translation table |

## FX30 hardware checklist

1. **USB PC Remote, Gallery destination, Auto Transfer on.** A single shot: the JPEG (and ARW)
   appears in Gallery → SCAI, and its size matches the card copy.
2. **Save destination "phone only", folder destination with permission revoked.** The photo
   appears in the SCAI library with a note.
3. **Auto Transfer off.** The shot is not saved, the notice appears, and the camera keeps
   shooting (its buffer does not fill).
4. **Burst.** Hold for 2 s, then release. The camera stops, and every frame is saved.
5. **Drive modes.** Bracket C ×3, then WB bracket, then multi self-timer: all images are saved
   for one press. Check which bracket modes the FX30 actually offers.
6. **Unplug USB during a card import (MTP), then reconnect.** The import resumes. Force-stop SCAI
   during an import, reopen and reconnect: it resumes, and no `.part` files are left.
7. **Movies.** Record in PC Remote mode, then switch to MTP: the movie can be imported, and
   duration and size match.
