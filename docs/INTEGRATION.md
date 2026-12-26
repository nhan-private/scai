# STEP 9 — System integration & debugging

**Bottom line.** All modules are integrated and tested together against a simulated Sony camera.
**No feature has been verified with a real camera or on a phone.** SCAI is buildable and
internally consistent, but **not production-ready** until the hardware checklists in
[MEDIA.md](MEDIA.md), [MONITORING.md](MONITORING.md), [VIDEO_CONTROLS.md](VIDEO_CONTROLS.md)
and [PHOTO_CONTROLS.md](PHOTO_CONTROLS.md) have been run on an FX30.

## How integration was tested

`AppIntegrationTest` starts the **real application graph** under Robolectric:

- ScaiApplication's AppGraph
- ConnectionManager
- CameraStateStore
- LiveViewController with MonitorPipeline
- CameraControlsController, ShootingController, VideoController
- TransferManager with MediaWriter

It connects to the simulated Sony PC Remote camera over **PTP/IP on port 15740**, exactly as it
would connect to a camera on Wi-Fi. There are no test hooks in that path. In one session it
drives:

- connection
- live view, with performance and memory counters
- six photography settings, round-tripped and synchronised in both directions
- a value the camera refuses
- autofocus
- remote capture, saved byte-for-byte on the phone
- movie recording start and stop
- a link drop followed by automatic reconnection and live view resuming
- release of live view

The simulator implements SCAI's own understanding of Sony's protocol (from libgphoto2 and Sony
documentation). It proves the modules work together; it cannot prove that an FX30 behaves the
same way.

## Fixed issues (STEP 9)

| Severity | Issue | Root cause | Fix | Test |
|---|---|---|---|---|
| **High** | Live view kept streaming, decoding and analysing in the **background** (battery and CPU drain; competes with transfers for USB/Wi-Fi bandwidth), and the foreground service kept the process alive | Live view was held by Compose `DisposableEffect`, which is not disposed when the activity stops | `HoldLiveView`: live view is held only while the activity is STARTED (LifecycleStartEffect). Transfers keep running in the foreground service | `LifecycleAndStateSyncTest` (fails on the old code) |
| Medium | An external UVC/HDMI video device stayed open in the background, and **was not reopened** on return (black picture) | Opening was tied only to TextureView surface callbacks | Open only while the surface exists AND the app is started; reopen on start | Lifecycle logic; device verification pending |
| Medium | Quick successive changes to one setting could leave the **camera on an older choice**, with a **false "camera kept…" error**; three quick › taps moved only one step | Each change was an independent concurrent coroutine | One queue per setting where the latest request wins; superseded requests are dropped without an error; steps count from the pending target | `ControlsConcurrencyTest` (both fail on the old code) |
| Medium | Transfer **state changes could be missing from the UI** (for example, SKIPPED or DUPLICATE entries), and a STEP 7 test failed intermittently because of it | `put()` sent state changes through the 80 ms progress throttle, which has no trailing emit | State changes always publish; only byte progress is throttled | `TransferStatePublishingTest` (fails on the old code) |
| Medium | The REC tally on Monitor and Capture **reset to 00:00:00 after a reconnect** and **disappeared while the link was lost**, while the video panel showed the true state | Two sources of recording state (`CameraStatus` and VideoController) | One source (VideoController's `RecordingState`) and one `RecTally` component. It stays visible in amber, marked "link lost" or "unconfirmed" | `RecTallyTest` |
| Low | Export to a folder left a partial file when a copy failed | The created file was not deleted on error | Delete on any failed or short copy | — |
| Low | The thumbnail cache was a fixed 48 MB (about a third of the heap on small devices) | Fixed size | At most 1/8 of the heap | — |
| Low | Timecode formatting was duplicated three times | Copy-paste | `Timecode.format` | `RecTallyTest` |
| Low | Deprecated non-mirrored "input" icon (wrong direction in right-to-left languages) | — | AutoMirrored icon | — |

Also checked and found sound:

- The pipeline never recycles a bitmap that might still be on screen.
- The bitmap ring is synchronised. *(Not enough, as 0.7.1 showed: a bitmap could be written again while it was still being
  drawn. See [LIVE_VIEW.md](LIVE_VIEW.md), "Memory".)*
- Steady-state live view allocates no new buffers and does no work on the main thread
  (measured in `AppIntegrationTest`).
- The foreground service stops itself 3 s after the camera disconnects and no transfers remain.
- The notification permission is requested on Android 13+.

## Testing matrix

"Simulated" means the real SCAI code ran against the simulated camera or a scripted test
session. **No row is hardware-verified.**

| Feature | Automated evidence | Result | Hardware |
|---|---|---|---|
| Camera connection | AppIntegrationTest (Wi-Fi PTP/IP via ConnectionManager), ConnectionStabilityTest, ConnectionPolicyTest, UsbPtpTransportTest (USB framing with scripted pipes), RemoteApiSimulationTest | pass (simulated) | not verified |
| Live view | AppIntegrationTest (frames, LIVE phase, 0 corrupt frames, 0 main-thread frames, no steady-state allocations), LiveViewPipelineTest, LiveViewHealthTest, LifecycleAndStateSyncTest | pass (simulated) | not verified |
| Photography controls | AppIntegrationTest (ISO round trip, camera-side change reflected, refusal reported), PhotoControlsTest, PhotoSettingsProtocolTest, ControlsConcurrencyTest, MonitorWithCameraTest (panels send values) | pass (simulated) | not verified |
| Video controls | VideoProtocolTest, VideoControllerTest, VideoControlsUiTest | pass (simulated) | not verified |
| Autofocus | AppIntegrationTest (half-press AF reaches the camera). Touch AF is capability-gated; the simulator does not report it, so it was not run end-to-end | partial | not verified |
| White balance | AppIntegrationTest (WB round trip), PhotoControlsTest (Kelvin only in colour-temperature mode) | pass (simulated) | not verified |
| Metering | AppIntegrationTest round trip | pass (simulated) | not verified |
| DRO | AppIntegrationTest round trip | pass (simulated) | not verified |
| Drive modes | AppIntegrationTest round trip, RemoteShootingProtocolTest (burst, continuous / WB / DRO bracket, multi self-timer) | pass (simulated) | not verified |
| Remote shooting | AppIntegrationTest, RemoteShootingProtocolTest, BurstOrderingTest | pass (simulated) | not verified |
| Recording | AppIntegrationTest (start/stop confirmed by the camera's state), RecTallyTest | pass (simulated) | not verified |
| Media browsing | MediaPersistenceTest (card session test double), RemoteApiSimulationTest (content list) | pass (test double) | not verified; USB MTP never run |
| Media transfer | TransferManagerTest, MediaPersistenceTest, TransferStatePublishingTest | pass | not verified |
| Automatic local photo saving | AppIntegrationTest and MediaPersistenceTest (verified files in SCAI's private library; survive restart) | pass for the private library | **Gallery (MediaStore) needs a device** |
| Connection recovery | AppIntegrationTest (link drop → reconnect → live view resumes), MediaPersistenceTest (transfer resume after disconnect and after restart), ConnectionStabilityTest | pass (simulated) | not verified |

## Remaining issues

| Severity | Issue | Cause |
|---|---|---|
| — verification gap | No hardware verification of any feature. FX30-specific behaviour (property codes offered, PC Remote over USB and Wi-Fi, live-view size, bracket behaviour, buffer size) is unconfirmed | No camera or phone is attached to the build environment |
| — verification gap | Gallery (MediaStore) saving, cleanup of pending items, and Save to Gallery are untested | No MediaProvider in the JVM test environment |
| Medium | If phone storage is full while the camera saves to "phone only", that photo is lost | Nowhere left to write. Default "phone + card" keeps the original on the card |
| Medium | After the foreground service has stopped, a reconnect that happens in the background cannot restart it on Android 12+. The session works, but Android may kill the process | Android restricts starting a foreground service from the background. It restarts on the next foreground connection |
| Low | Touch AF uses Sony's AF-area-position command as libgphoto2 documents it; whether a given body accepts it is unknown | Not in the simulator; no hardware |
| Low | The Capture tab's Photo/Video switch is SCAI-side; it does not change the camera's still/movie mode | Mode switching is offered only where the camera reports the property |
| Low | Lint: 50 warnings (style, Kotlin-extension suggestions, one API-30 constant on an API-29 path) | Not triaged one by one. None is an error |
| Low | Transfer notices (toasts) are in English | Produced in the core layer, not translated |

## Known limitations (camera and platform, not bugs)

- **Sony PC Remote mode cannot transfer movies** and cannot browse the card. Use USB MTP mode or
  Wi-Fi contents transfer.
- **Bluetooth** is shutter / record only: no live view, settings or transfer over Bluetooth.
- **Remote live view is a compressed 8-bit preview**, so scopes and peaking are a guide (see
  MONITORING.md).
- The legacy **Camera Remote API** applies only to older bodies. Newer bodies such as the FX30
  use PC Remote (PTP and PTP/IP).
- SCAI cannot read the camera's picture profile. The input profile (Rec.709, S-Log3 or HLG) for
  scopes and exposure is set by hand.

## Build readiness

| Item | Status |
|---|---|
| Debug APK | builds (`app-debug.apk`, about 65 MB, not minified) |
| Release APK | builds, **unsigned** (`app-release-unsigned.apk`, about 3.3 MB, R8 minified). No signing key in the repository, by design |
| Unit, integration and UI tests | **246, all pass** (several timing-based suites repeated without failures) |
| Lint | 0 errors, 50 warnings |
| Version | 0.4.0 (versionCode 4) — to be set in STEP 10 |
| Hardware verification | **none** |
| Verdict | **Ready for device testing, not for release.** Remaining blockers: hardware verification of the testing matrix, Gallery saving on a device, signing configuration |
