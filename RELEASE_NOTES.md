# SCAI 0.4.0 (versionCode 4) — 2026-11-30

A complete rebuild of SCAI as a Sony camera companion. Application id `app.scai` is unchanged;
0.3.0 settings, language and imported LUTs are migrated automatically.

## New
* **Direct photo saving:** shutter in SCAI → original JPEG/HEIF/RAW/RAW+JPEG transferred,
  verified (size, file signature, stored size, SHA-256) and published to Gallery
  (Pictures/SCAI), SCAI's private library or a folder you choose. Photos taken with the
  camera's own shutter button are saved too while connected over PC Remote.
* **Auto Transfer & Transfer Center:** JPEG/RAW filters, original or optimized preview, Wi-Fi/
  USB toggles, video transfer, auto-import of new card files, queue with pause/resume,
  automatic retries, progress & speed, history with verification results, duplicate detection.
* **Remote control:** USB "PC Remote" (PTP), Wi-Fi PC Remote (PTP/IP) and Wi-Fi Camera Remote
  API. Exposure, white balance/Kelvin, focus, drive/bracketing, file format and every other
  property the camera reports; half-press AF, touch AF, MF drive, burst, self-timer, movie
  start/stop.
* **Connectivity:** USB mode detection, Wi-Fi discovery (SSDP), manual address, in-app join of
  the camera's Wi-Fi, Bluetooth LE remote, automatic reconnection, diagnostics export,
  foreground service for background sessions/transfers, crash log.
* **Monitoring:** live view from remote cameras in addition to UVC/HDMI; RGB histogram,
  RGB parade, low zebra, exposure meter, USB audio meters, quarters/crosshair grids, more
  aspect guides, anamorphic desqueeze, magnification/focus assist.
* **Library:** SCAI or all-device media, photos/RAW/videos, favourites, albums, search, sort,
  full-resolution viewer, EXIF and video metadata, batch share/export/delete, camera-card
  browser with verified import.
* **Liquid Glass interface:** new design system (blurred glass, adaptive tint, specular rims),
  six-section navigation with a liquid tab indicator, landscape side rail, tablet layouts,
  spring animations, reduced-motion and reduced-transparency support, haptics.
* Camera compatibility database for 82 Sony models with per-feature classification.

## Changed
* MTP imports are now verified and de-duplicated; RAW files go to Pictures (not Downloads).
* Language follows the device when not set (Vietnamese and English).

## Known limitations
See [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md) — notably: not yet tested with a
physical camera, and the release APK cannot update 0.3.0 in place without the original key.
