# SCAI — Sony camera companion for Android

SCAI is a personal Android app (Kotlin and Jetpack Compose) for watching, controlling and shooting with Sony cameras, and
for bringing photos and videos to the phone. Current version: **0.8.0-beta**. Interface in Vietnamese and English.

![Six screens of the app](docs/design/screens-dark.webp)

*Drawn by the app's own interface tests. The camera, its picture and its numbers are test data.*

> **Status: beta. Not yet tested with a physical Sony camera.** The app is checked with unit, integration and interface
> tests, a simulated Sony camera, and Android emulators that run the signed release file:
> [what was checked, and what is still unknown](docs/design/TEST_REPORT.md).
> Versions 0.6.0 to 0.6.6 close on opening on every phone. Use 0.8.0-beta.

## What it does

| Area | Summary |
|---|---|
| **Direct photo saving** | Shutter in SCAI → camera captures → original file (JPEG/HEIF/RAW/RAW+JPEG) streamed to the phone → size + format + storage verification → published to Gallery / private library / chosen folder → shown in Library with a confirmation card. Duplicates detected by camera file identity and SHA-256. |
| **Auto Transfer** | JPEG-only / RAW-only / RAW+JPEG, original or optimized preview, Wi-Fi/USB toggles, video transfer, auto-import of new card files, queue with pause/resume, retries, progress, history, remaining count. |
| **Remote control** | ISO, shutter, aperture, EV, exposure mode, WB/Kelvin, metering, focus mode, drive mode (incl. bracketing/self-timer), file format, image size, save destination… exactly as the connected camera reports them. Half-press AF, touch AF, manual-focus drive, burst, movie start/stop. |
| **Monitoring** | Live view (USB PC Remote, Wi-Fi, or UVC/HDMI capture), focus peaking, zebra (high/low), false colour, luma/RGB histogram, waveform / RGB parade, vectorscope, exposure meter, USB audio meters, grids, safe areas, aspect & anamorphic guides, magnification, LUT (.cube) and S-Log3/HLG preview. Everything is calculated from the picture that is shown. |
| **Shooting modes** | On Sony cameras without a mode dial (FX30, FX3, ZV, RX0, QX …) a mode switch in Live View and Capture, with the modes of that very model: [per camera](docs/SHOOTING_MODES.md). |
| **Frames for photos and videos** | 73 frames with Sony cameras, the lenses of Sony, ZEISS, SIGMA, TAMRON, VILTROX and ARRI, logo, shooting details and the colours of the photo; eleven of them name the camera the way DJI Mimo does, for example "Shot on SONY FX30". Another camera or lens can be chosen; own styles; up to 30 at once: [how it works](docs/PHOTO_FRAMES.md). |
| **Saving framed videos** | *Straight* (size, frame rate, bitrate, sound and camera data as recorded) or *Compress* (own bitrate, resolution and frame rate from 1 fps on). Also reads 4:2:2 10 bit, All-Intra and ProRes: [formats and quality](docs/VIDEO_FRAMES.md). |
| **Connectivity** | USB-C (PTP "PC Remote", MTP, USB Streaming), Wi-Fi (Sony Camera Remote API, PTP/IP PC Remote, SSDP discovery, in-app join of the camera network), Bluetooth LE remote, reconnection with backoff, diagnostics. |
| **Library** | Phone/camera/Transfer Center, thumbnails, full-res viewer, EXIF & video metadata, favourites, albums, search, sort, filters, batch share/export/delete, storage stats. |

## Build

Requirements: JDK 17+ (21 tested), Android SDK platform 36 + build-tools 36.0.0.

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk   (id app.scai.debug)
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk (id app.scai)
./gradlew testDebugUnitTest      # unit + simulator + Robolectric tests (+ UI screenshots in app/build/screenshots)
```

### Release signing

Release signing is read from `keystore.properties` (git-ignored) or environment variables:

```properties
storeFile=signing/scai-release.jks
storePassword=…
keyAlias=scai
keyPassword=…
```

(`SCAI_STORE_FILE`, `SCAI_STORE_PASSWORD`, `SCAI_KEY_ALIAS`, `SCAI_KEY_PASSWORD` also work.)
Without signing material, `assembleRelease` produces an unsigned APK.

## Install & update

* Needs Android 10 or later. Allow your file manager or browser to install apps, then open the APK.
* 0.8.0-beta installs over any 0.6.x and 0.7.x version, and keeps settings, history and files: same signing key.
* Versions before 0.5.0 were signed with other keys. Uninstall them first; this deletes SCAI's settings, history, LUTs and
  *private library*. Photos in the gallery stay.
* Keep the signing key: later versions must be signed with it to install over this one.
* The debug APK uses the id `app.scai.debug` and installs next to a release version.
* Steps for every release: [docs/RELEASE.md](docs/RELEASE.md). What changed: [RELEASE_NOTES.md](RELEASE_NOTES.md).

## Project layout

```
app/src/main/java/app/scai/
  core/ptp/          PTP containers, USB & PTP/IP transports, session
  core/sony/         Sony PC Remote client (SonyPtpCamera), MTP card session, property catalogue
  core/remoteapi/    Sony Camera Remote API client, SSDP discovery, live-view stream parser
  core/ble/          Bluetooth LE remote
  core/uvc/          UVC/HDMI video source (Camera2 external), USB audio meter
  core/live/         Live view pipeline (decode, transform, analyse)
  core/analysis/     Scopes/overlays analyser, LUT parser, tone curves
  core/transfer/     Transfer manager, verifying writer (MediaStore/SAF/private), history DB, FG service
  core/media/        Local library (MediaStore, favourites, albums, metadata)
  core/connection/   Connection manager (USB/Wi-Fi/BLE, reconnection, diagnostics)
  core/compat/       Sony camera compatibility database
  core/log/          Central log (ScaiLog), PTP protocol trace
  core/error/        Error model, mapping and reporting
  domain/            Feature modules: camera state, live view, shooting, controls, media, monitoring
  settings/          Settings (0.3.0-compatible)
  ui/glass/          The glass: icon tiles, buttons, panels, light and shadow
  ui/icons/          109 own icons, generated from tools/design
  ui/theme/          Colours, type, motion (generated design tokens)
  ui/                Six screens, texts (English and Vietnamese); AppViewModel is a thin facade over domain/
tools/design/        Sources of icons, tokens and the Framer boards
```

## Documentation

* Interface: [design system](docs/design/README.md) · [icons](docs/design/ICONS.md) · [motion](docs/design/MOTION.md) ·
  [test report](docs/design/TEST_REPORT.md)
* Language: [Vietnamese style guide, glossary and sources](docs/localization/README.md)
* Cameras: [connections](docs/CONNECTIVITY.md) · [live view](docs/LIVE_VIEW.md) · [compatibility](docs/COMPATIBILITY.md) ·
  [plan for tests with a real camera](docs/phase17_5/PHASE_17_5_HARDWARE_VALIDATION_PLAN.md)
* Engineering: [architecture](docs/ARCHITECTURE.md) · [testing](docs/TESTING.md) ·
  [limits](docs/KNOWN_LIMITATIONS.md) · reports of every phase in `docs/phase05` to `docs/phase17_5`

## Copyright

© 2026 Trần Đắc Nhân. All rights reserved: see [LICENSE](LICENSE). The typeface and the libraries keep their own
licences. Sony and the names of its cameras and lenses are trademarks of Sony; SCAI is an independent app.
