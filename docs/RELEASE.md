# Release steps (every version)

The unit tests run on the desktop Java, which is not Android: 0.6.0–0.6.6-beta passed all of them and closed on
every launch. So a version is released only after these steps, in this order:

1. Full build: `./gradlew assembleDebug assembleRelease testDebugUnitTest lintDebug`, no failures.
   Then use the app at random, with other orders each time: `SCAI_RANDOM_SEEDS=1-8 ./gradlew testDebugUnitTest --tests '*RandomUseTest'`.
   It presses, slides and types whatever the pages offer while the camera changes its mode, records or goes away (0.8.0).
2. `apksigner verify` and `zipalign -c -P 16` on the signed APK; the certificate must be the one below.
3. **Install the signed release APK (not the debug build) on an emulator, once fresh and once over the previous
   version, open it, open every tab, and read logcat.** Any `FATAL EXCEPTION` stops the release. The emulator also
   works without KVM (`-accel off`), only slowly; how to set it up is in `tools/emulator/README.md`. Then:
   * nothing else may run on the computer meanwhile. The emulator draws in software; on a busy computer Android reports
     "not responding" for apps that are fine;
   * include the oldest supported Android. Open each tab several times and enlarge the pictures, in both appearances:
     Android 10 showed two faults of the drawing that no other version and no unit test showed (0.7.0);
   * connect the simulated camera, turn the phone sideways and back while its picture runs, and look at every step. A
     page without a picture looks right where a page with one does not (0.7.0);
   * switch the phone's Wi-Fi off for a minute and on again, then the camera: both must come back without a tap (0.7.0);
   * let the simulated camera stay silent at an address of its own on the phone's network, then on the phone's own hotspot:
     the search must find it both times (0.7.0). An emulator's Wi-Fi without internet is given up by Android 10 after a
     while; join it again in the phone's settings before blaming SCAI;
   * plug the simulated camera into the emulator's **USB port** (`tools/emulator/README.md`): with SCAI closed, with SCAI open, and on
     a complete phone image once without *always open SCAI*. The start of the background service, the size of every read and
     Android's own questions only show there (0.7.1);
   * on Android 10, hold up the display driver while the live view runs (`tools/emulator/holdup.sh`): the picture must go on by
     itself (0.7.2);
   * save a framed video in both ways, *Straight* and *Compress*, **on Android 10 and 11 too**, and once with SCAI in the background on
     Android 15 or newer (0.8.0);
   * open the library with a video of every kind in the table of `docs/VIDEO_FRAMES.md` and look at each small picture. The emulated
     phones have no decoder for H.265 with 10 bits, so its tile shows whether SCAI's own decoder steps in (0.8.0);
   * run the conditions listed in `docs/design/TEST_REPORT.md`, section 3.
4. Look through the finished file for classes that Android 10 does not have:
   `python3 tools/release/newer-classes.py <apk> <mapping.txt>`. Each place it names must lie behind a check of the Android version. R8 can
   make such places itself when it merges classes, and then only the release file fails, only on old phones (0.8.0).
5. Store the R8 mapping file in `docs/release-mapping/`, so a crash report from this version can be read.
6. **`targetSdk` stays at 36 until SCAI asks for `ACCESS_LOCAL_NETWORK`.** An app that targets 37 is shut out of the local
   network on Android 17 until the user allows it, and then no camera can be reached over Wi-Fi. With 36, Android 17 gives
   that access without a question. Source: `developer.android.com/privacy-and-security/local-network-permission`, read on
   2026-12-26.

# SCAI 0.5.0-beta — final build & test report (STEP 10)

> **Not production-ready.** SCAI builds, installs and runs, and its workflows pass end to end
> against a **simulated** Sony camera, including once on a real Android runtime (emulator). **No
> real camera has been connected and no physical phone has been used.** Treat this build as a
> beta for testing with the FX30.

## The APK

| | |
|---|---|
| File | `app/build/outputs/apk/release/app-release.apk` (copied to `dist/SCAI-0.5.0-beta-release.apk`; neither is committed) |
| SHA-256 | `e6582eb7ceff50ad473426f456f2b767e6701385354b1765520bbe6d494e400f` |
| Size | 3,345,552 bytes (R8-minified, resources shrunk) |
| Application ID | `app.scai` (unchanged since 0.3.0) |
| Version | `0.5.0-beta`, versionCode 5 |
| SDK | min 29 (Android 10), target 36 |
| ABIs | arm64-v8a, armeabi-v7a, x86, x86_64 |
| Signature | APK Signature Scheme v3. Certificate `CN=SCAI Release 0.5, O=SCAI`, SHA-256 `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` |
| Signing material | Generated for this build **outside the repository**. It was passed to Gradle through environment variables and is never written to the repo, logs or docs. `keystore.properties`, `*.jks` and `/signing/` are git-ignored |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` (`app.scai.debug`; installs next to the release) |

**Upgrading from 0.4.0 / 0.3.0:**

- 0.4.0 was signed with `CN=SCAI Release, O=SCAI` (SHA-256 `9e1adbdd…662bdf`) and 0.3.0 with
  `CN=SCAI Personal`. Neither key was available, so Android will refuse to install 0.5.0 over
  them. **Uninstall the old version first.**
- Uninstalling deletes SCAI's own data: settings, transfer history, imported LUTs, and files in
  the *SCAI private library*. **Photos saved to Gallery (Pictures/SCAI) are kept.**
- To keep updating in place from now on, future builds must use the same key. Keep it, or sign
  with your own key via `keystore.properties` (see the README).

## Installation

1. Copy `SCAI-0.5.0-beta-release.apk` to the phone (or `adb install SCAI-0.5.0-beta-release.apk`).
2. Allow "Install unknown apps" for your file manager or browser, open the APK, and confirm.
3. Open SCAI. Allow notifications (used for the transfer/session notification).
4. **FX30 over USB:** set the camera's USB connection to **PC Remote**, connect the cable, and
   accept Android's USB prompt for SCAI.
   **FX30 over Wi-Fi:** enable PC Remote over Wi-Fi on the camera, join its network, then use
   Connect → Wi-Fi → Search (or enter its address and tap Probe).
5. Captures go to **Gallery → Pictures/SCAI** by default (Settings → Auto Transfer).

## 1. Final checks

| Check | Result |
|---|---|
| All tests | **248 run: 247 pass, 0 fail, 1 skipped by design** (`SimulatorServer`, a tool used for the emulator run, active only when `SCAI_SIM_MINUTES` is set) |
| Static analysis (Android Lint) | 0 errors, 51 warnings. They are style, Kotlin-extension and newer-dependency-version notices; none is in code changed in this step |
| Dependency compatibility | Clean debug and release builds with Kotlin 2.2.21, AGP 8.13.2, Compose BOM 2026.06.00, compile/target SDK 36. Lint reports newer AndroidX/coroutines versions; these were **not** upgraded at the final step to avoid untested changes |
| Permissions | Reviewed (table below). Each dangerous permission is requested only when its feature is used |
| Startup | Release APK installed and launched on an Android 10 x86_64 emulator: `am start -W` status ok, no crash, no ANR from SCAI. Launch time (8–9 s) was measured under **software CPU emulation** (no KVM) and says nothing about phone speed |
| Camera connection | Emulator → host simulator over Wi-Fi PTP/IP, connected through the UI (Connect → Wi-Fi → address → Probe) |
| Live view stability | Emulator: about 6,000 live-view frames served across connect, capture, recording, background and foreground, with no crash. JVM integration test: 0 corrupt frames, 0 main-thread decodes, no buffer growth in steady state |
| Memory | Steady-state live view allocates no new bitmaps or analysis buffers (integration test counters). The thumbnail cache is capped at 1/8 of the heap |
| Crashes | No SCAI crash in the crash log after the full emulator session |

### Permissions

| Permission | Why | When requested |
|---|---|---|
| INTERNET, ACCESS/CHANGE_NETWORK_STATE, ACCESS/CHANGE_WIFI_STATE, CHANGE_WIFI_MULTICAST_STATE | Wi-Fi camera control (PTP/IP, Remote API, SSDP discovery) | normal permissions |
| NEARBY_WIFI_DEVICES (neverForLocation) | Wi-Fi discovery and joining on Android 13+ | when searching for a camera |
| ACCESS_FINE/COARSE_LOCATION (maxSdk 32 only) | Wi-Fi / BLE scanning on Android 12L and older | when searching |
| BLUETOOTH_SCAN (neverForLocation), BLUETOOTH_CONNECT; BLUETOOTH/BLUETOOTH_ADMIN (maxSdk 30) | Bluetooth LE remote (shutter / record) | when using Bluetooth |
| CAMERA | USB Streaming / HDMI capture devices appear to Android as external cameras | when choosing a video device |
| RECORD_AUDIO | Audio meters from the camera's USB audio interface | **when turning Audio meters on** (fixed in this step) |
| READ_MEDIA_IMAGES/VIDEO/VISUAL_USER_SELECTED; READ_EXTERNAL_STORAGE (maxSdk 32) | Showing photos SCAI did not save ("All on device") | only for that view. SCAI's own saves need no permission |
| FOREGROUND_SERVICE(_CONNECTED_DEVICE), WAKE_LOCK, POST_NOTIFICATIONS | Keep the session and transfers alive with the screen off; show their notification | notifications (Android 13+): with the first camera or the first framed video |
| FOREGROUND_SERVICE_DATA_SYNC (up to Android 14), FOREGROUND_SERVICE_MEDIA_PROCESSING (from Android 15) | Finish a framed video while another app is on the screen | never asked |

## 2. Optimisation in this step

| Area | Change |
|---|---|
| Battery / camera communication | The camera property poll (a backup to camera events) drops from every 0.7 s to every 2.5 s while SCAI is in the background (`AppVisibility`). Captures and changes still arrive through camera events. Test: `propertyPollIsSlowerInTheBackground` |
| Battery / CPU / GPU (STEP 9) | Live view stops in the background; it was previously decoded and analysed behind the home screen. Confirmed on the emulator: live-view traffic stopped after HOME and resumed on return, on the same connection |
| Live view rendering (STEPs 6, 8, 9) | Reused bitmaps and analysis buffers; no backdrop blur on small glass controls; nothing decoded on the main thread |
| UI responsiveness (STEP 9) | Per-setting "latest wins" command queue, so rapid taps never queue stale commands |
| Image transfer | Streaming straight into the final destination (no extra copy), 256 KB buffers, verification during the write |
| Memory | Thumbnail cache sized to the heap (STEP 9); no per-frame allocations |
| Startup | Reviewed: `Application.onCreate` builds the object graph and registers callbacks; history loading and cleanup run off the main thread. A baseline profile could not be generated without a physical device |

## Bugs found and fixed in STEP 10

| Severity | Bug | Root cause | Fix |
|---|---|---|---|
| **Critical** | **Saving to Gallery (the default destination) failed for every photo.** The file was written, rejected and deleted ("Storage reports 0 bytes, expected 180000"). Found by the emulator install test | Verification read MediaStore's SIZE column, which Android 10 leaves at 0 for a pending item until it is published and scanned | The stored size is read from the file itself (`openFileDescriptor().statSize`). Re-tested on the emulator: DSC00002.ARW (250,000 B) and DSC00002.JPG (180,000 B) are in Pictures/SCAI, published (`is_pending=0`), sizes exact, JPEG markers FFD8…FFD9 |
| Medium | Audio meters could never work, and their failure was invisible | RECORD_AUDIO was never requested. Without it `AudioRecord` is created uninitialised and failed silently in the background, and the meter panel did not display its message | Permission requested when the meters are turned on; initialisation, start and read are checked; the reason is shown in the meter panel |

The JVM tests could not catch the Critical bug: Robolectric has no real MediaProvider, which was
listed as a verification gap in STEPs 7 and 9. **No Critical bug is open.**

## 3–4. Installation testing (Android 10 emulator, x86_64, software CPU emulation)

The simulated Sony camera ran on the build host. The installed **release** APK connected to it
through the UI.

| Workflow | Result |
|---|---|
| Install (`adb install`) | Success: versionName 0.5.0-beta, versionCode 5 |
| Launch | OK, no crash |
| Connect (Wi-Fi PTP/IP by address) | Connected; Monitor showed the camera model, battery and fps |
| Live view + histogram + exposure strip | Shown ([screenshot](screenshots/step10_emulator_monitor.png)) |
| Change ISO through the adjustment panel | ISO 400 → 800 confirmed by the camera |
| Remote capture → Gallery | Failed before the fix (Critical bug above). After the fix: RAW+JPEG saved to Pictures/SCAI and verified |
| Record start / stop | Camera recording true → false; REC tally with timecode shown |
| Background / foreground | Live view stopped in the background, the foreground service kept the session, and live view resumed on return with no reconnection |
| Library | Lists the 2 saved files (419.9 KB) ([screenshot](screenshots/step10_emulator_library.png)). Thumbnails are blank because the simulator's "photos" are random bytes, not images |
| Crash log | Empty for SCAI |

## 5. Feature lists

### Implemented
- **Connectivity:** USB PC Remote (PTP), Wi-Fi PC Remote (PTP/IP), the legacy Wi-Fi Camera
  Remote API, USB MTP card access, a Bluetooth LE remote, discovery, connect by address,
  automatic reconnection and diagnostics.
- **Live view:** health states, recovery, zoom, pan, touch AF, guides, anamorphic desqueeze,
  and USB Streaming / HDMI capture devices.
- **Monitoring:** histogram, RGB histogram, waveform (luma, RGB, parade), vectorscope, false
  colour, zebra, focus peaking, exposure meter, LUT preview and management, magnification,
  audio meters.
- **Photo controls:** exposure mode, ISO with Auto, aperture, shutter, EV, EI, white balance
  with Kelvin and shift, focus mode, area and tracking, metering, DRO, drive mode and bracketing.
  All with camera read-back.
- **Video controls:** record start/stop with confirmation, duration and connection-loss
  handling; movie format, recording setting and picture profile.
- **Remote shooting:** single, burst, self-timer, bracket hold, multi-image drive modes, capture
  confirmation with a thumbnail.
- **Media:** automatic and manual transfer, Gallery, private library or chosen folder,
  verification, duplicate detection, interrupted-transfer recovery, card browser with preview and
  multi-select, Save to Gallery, library with albums, favourites, share and export.
- **UI:** dark Liquid Glass design, monitor exposure strip, adjustment panels, Vietnamese
  translation.

### Verified
- **On an Android runtime** (emulator, real Android framework, simulated camera): install;
  launch; Wi-Fi PTP/IP connection; live view display; histogram; exposure strip; ISO change;
  RAW+JPEG capture saved to Gallery; recording start/stop and tally; background/foreground live
  view; library listing.
- **On the JVM** (simulated camera and test doubles; see [INTEGRATION.md](INTEGRATION.md)): the
  full testing matrix.
- **Not verified on any real hardware:** every camera-facing feature with the FX30 (or any Sony
  body), USB (PTP and MTP), Bluetooth, USB Streaming/HDMI capture, touch AF, real live-view
  quality and timing, and performance on a phone.

### Unsupported
- Movie transfer and card browsing in **Sony PC Remote mode** (a camera limitation): use USB MTP
  mode or Wi-Fi contents transfer.
- Over **Bluetooth**: live view, settings and file transfer (Bluetooth is shutter / record only).
- Reading the camera's **picture profile**: the input profile for scopes is set by hand.
- Switching the camera between stills and movie mode from the Capture tab's Photo/Video switch
  (it only changes SCAI's buttons).
- Updating in place over 0.3.0 / 0.4.0 (signing keys unavailable; see above).

## Known issues
- **Medium:** with the camera saving to "phone only" and phone storage full, a capture is lost.
  The default "phone + card" keeps the original.
- **Medium:** after the foreground service has stopped, a reconnect that happens in the
  background cannot restart it on Android 12+ (a platform restriction).
- **Low:** SCAI does not reconnect to the last camera on launch; connect from the Connect tab
  (reconnection after a link drop is automatic).
- **Low:**
  - A continuous bracket can be cut short by long noise reduction on the camera.
  - A card import detects a photo already saved by remote capture only after downloading it.
  - Partial files in a user-chosen folder are not cleaned up at startup.
  - Transfer notices are English only.
  - The portrait tool strip scrolls.
- **Low:** lint shows 51 warnings, and newer dependency versions exist.
- Each STEP document (MONITORING, MEDIA, UI_DESIGN, INTEGRATION) has its own detailed table.

## Final verdict

| | |
|---|---|
| Build | **Pass**: signed release and debug APKs build from a clean tree |
| Tests | **Pass**: 247/247 executed tests; lint 0 errors |
| Install / launch | **Pass** on the Android 10 emulator |
| End-to-end on Android (simulated camera) | **Pass** after the Critical Gallery fix |
| Real camera / real phone | **Not tested** |
| Production-ready | **No.** Next: run the FX30 checklists in MEDIA.md, MONITORING.md, VIDEO_CONTROLS.md and PHOTO_CONTROLS.md on a phone, then fix what they reveal |
