# Audit of SCAI 0.3.0

## Source availability

Only the APK (`SCAI-0.3.0.apk`, 3.6 MB) was provided; the repository was empty. The APK is
R8-minified with obfuscated class and resource names, and its core logic lives in a native
library (`libscai_jni.so`) without source. **No original source code was modified**, because
none was available.

**Recovery strategy used:** decompile (jadx/apktool) to recover behaviour, data formats and
identifiers, then re-implement SCAI from scratch as a readable Kotlin/Compose codebase under the
same application id, migrating every piece of persisted user data. The native library was not
reused (no source, opaque ABI); its features were re-implemented in Kotlin.

## Identity & build configuration

| Item | 0.3.0 | 0.4.0 |
|---|---|---|
| applicationId / package | `app.scai` | `app.scai` (unchanged) |
| versionCode / name | 3 / 0.3.0 | 4 / 0.4.0 |
| minSdk / targetSdk / compileSdk | 29 / 36 / 36 | 29 / 36 / 36 |
| Toolchain | Gradle 8.14.3, Kotlin 2.2.21, Compose (ui 1.11.4) | same Gradle/Kotlin, AGP 8.13.2, Compose BOM 2026.06 (ui 1.11.3) |
| Signing | v2, `CN=SCAI Personal, O=SCAI (personal use)`, RSA 4096, SHA-256 `3e8579b31605b510ce7ef0fe977fc45acafcfa6911ead068c1f93c3e38d8a76c` | new key `CN=SCAI Release` (original key unavailable) |
| Native code | `libscai_jni.so` (frame processing, LUT, camera DB) for arm64/armv7/x86_64 | none (pure Kotlin) |

## Implemented in 0.3.0

* Monitoring of **UVC/HDMI capture devices and "USB Streaming"** through Android's external
  camera (Camera2), with native frame processing: histogram, waveform, vectorscope, peaking,
  zebra, false colour, 1D/3D .cube LUTs, S-Log3/HLG→Rec.709 tone conversion, guides
  (thirds grid, safe areas, centre mark, aspect masks), rotation/mirror, processing resolution.
* **USB MTP** browsing of the camera card and copying to `Pictures/SCAI`, `Movies/SCAI`, or
  `Download/SCAI` via `android.mtp.MtpDevice.importFile`.
* A camera compatibility database (in native code) and capability states.
* Vietnamese (default) and English UI.

## Incomplete / non-functional in 0.3.0

* **No remote control or shutter at all.** The app shipped *without the INTERNET permission*
  and had no PTP vendor-operation path, so no Sony remote protocol could be used. Pressing a
  shutter could therefore never save a photo — the root cause of the critical bug reported.
* Wi-Fi/Bluetooth connection kinds and auth errors existed only as UI strings.
* MTP copy did not verify sizes, had no duplicate detection, no progress/queue/retry, and
  RAW (`.ARW`) files were sent to `Download/` as "other" files.
* The home screen itself stated "Remote camera control is not available" and showed a
  "Preview — not for real work" notice.

## Persisted data (migrated by 0.4.0)

| Store | Keys | 0.4.0 handling |
|---|---|---|
| `scai_language` prefs | `language` (`vi`/`en`) | read unchanged; unset now follows device language |
| `scai_store` prefs | `processing` (640/960/1280), `source`, `monitor` (JSON), `cameras` | same keys; `monitor` JSON parsed with identical field names/enum names (tools bits zebra=1/false colour=2/peaking=4, scopes bits histogram=1/waveform=2/vectorscope=4) and extended with new fields |
| `files/luts/*.cube` | imported LUTs | same directory |

## Performance / stability observations

* Frame processing was native and synchronous with the camera callback; 0.4.0 uses a conflated
  pipeline so analysis can never back-pressure capture or live view.
* No foreground service: copies stopped when the app was backgrounded.
