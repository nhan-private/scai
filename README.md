# SCAI — Sony camera companion for Android

SCAI is an Android app for monitoring, remote control, direct photo saving and media
management with Sony cameras. Version **0.4.0** is a full rebuild of SCAI 0.3.0 (Kotlin +
Jetpack Compose) with a Liquid Glass–inspired interface.

> **Status:** implemented, built, unit/simulator/UI-render tested. **Not yet tested with a
> physical Sony camera or on a physical Android device.** See [docs/TESTING.md](docs/TESTING.md).

## What it does

| Area | Summary |
|---|---|
| **Direct photo saving** | Shutter in SCAI → camera captures → original file (JPEG/HEIF/RAW/RAW+JPEG) streamed to the phone → size + format + storage verification → published to Gallery / private library / chosen folder → shown in Library with a confirmation card. Duplicates detected by camera file identity and SHA-256. |
| **Auto Transfer** | JPEG-only / RAW-only / RAW+JPEG, original or optimized preview, Wi-Fi/USB toggles, video transfer, auto-import of new card files, queue with pause/resume, retries, progress, history, remaining count. |
| **Remote control** | ISO, shutter, aperture, EV, exposure mode, WB/Kelvin, metering, focus mode, drive mode (incl. bracketing/self-timer), file format, image size, save destination… exactly as the connected camera reports them. Half-press AF, touch AF, manual-focus drive, burst, movie start/stop. |
| **Monitoring** | Live view (USB PC Remote, Wi-Fi, or UVC/HDMI capture), focus peaking, zebra (high/low), false colour, luma/RGB histogram, waveform / RGB parade, vectorscope, exposure meter, USB audio meters, grids, safe areas, aspect & anamorphic guides, magnification, LUT (.cube) and S-Log3/HLG preview. All computed from real pixels. |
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

* Enable "Install unknown apps" for your file manager/browser and open the APK.
* **Updating from 0.3.0:** 0.3.0 was signed with the certificate `CN=SCAI Personal` (SHA-256
  `3e8579b3…d8a76c`). That key was not available for this build, so the provided release APK is
  signed with a new key and **cannot install over 0.3.0**. Either uninstall 0.3.0 first (its
  settings/LUTs are then lost), or rebuild with the original keystore via `keystore.properties`
  for an in-place update that keeps all 0.3.0 data (SCAI 0.4.0 reads the same preferences and
  `files/luts` directory).
* The debug APK uses `app.scai.debug` and installs next to any release build.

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
  ui/                Liquid Glass design system, six screens, i18n (English/Vietnamese);
                     AppViewModel is a thin facade over domain/
```

Documentation: [STEP 0 audit](docs/AUDIT_STEP0.md) · [STEP 1 foundation](docs/STEP1_FOUNDATION.md) · [STEP 2 connectivity](docs/CONNECTIVITY.md) · [STEP 3 live view](docs/LIVE_VIEW.md) · [STEP 4 photo controls](docs/PHOTO_CONTROLS.md) · [STEP 5 video controls](docs/VIDEO_CONTROLS.md) · [STEP 6 monitoring](docs/MONITORING.md) · [STEP 7 shooting & media](docs/MEDIA.md) · [STEP 8 UI design](docs/UI_DESIGN.md) · [STEP 9 integration](docs/INTEGRATION.md) · [0.3.0 audit](docs/AUDIT_0.3.0.md) · [architecture](docs/ARCHITECTURE.md) ·
[compatibility](docs/COMPATIBILITY.md) · [testing](docs/TESTING.md) ·
[known limitations](docs/KNOWN_LIMITATIONS.md) · [release notes](RELEASE_NOTES.md)
