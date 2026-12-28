# SCAI Android implementation design

Part of the [Phase 04 architecture](SCAI_FINAL_SYSTEM_ARCHITECTURE.md). Platform evidence: [package 04](../research/MASTER_RESEARCH_PACKAGE/04_ANDROID_TECHNICAL_CONSTRAINTS.md), [ANDROID_INTEGRATION_REQUIREMENTS](../research/ANDROID_INTEGRATION_REQUIREMENTS.md) (A1–A8), [liveview/README sources](../liveview/README.md#sources) (A9–A17). The current stack was inspected directly (`app/build.gradle.kts`, `AndroidManifest.xml`, `ScaiApplication.kt`).

## 1. Current stack (kept) [CODE]

| Item | Value | Decision |
|---|---|---|
| Language / UI | Kotlin 2.2.21, Jetpack Compose (BOM 2026.06.00), Material 3 + custom Liquid Glass (`ui/glass`) | Keep |
| Concurrency | kotlinx-coroutines 1.10.2 | Keep |
| Architecture | Single `:app` module; `ui → domain → core`; manual DI `AppGraph` created by `ScaiApplication` | Keep (D13: no multi-module split now) |
| Dependencies | AndroidX core/activity/lifecycle/documentfile/exifinterface only; **no third-party runtime libraries, no native code** | Keep. Any new dependency needs a written reason |
| Build | AGP 8.13.2, Gradle 8.14.3, Java 17 target; R8 (`proguard-android-optimize`) for release | Keep |
| SDK | minSdk 29, targetSdk 36 | Keep (scoped storage, `WifiNetworkSpecifier` need 29+) |
| IDs | `app.scai`, debug `app.scai.debug` | Keep |
| Tests | JUnit 4, Robolectric 4.16 (offline runtime), Roborazzi 1.50, coroutines-test | Keep; add the scripted-fault simulator |
| APK size | 3.38 MB (3,378,320 bytes, 0.5.2 release, `dist/`) | Far below the 200 MB guideline. Nothing in this design adds native code |

## 2. Application architecture on Android

```mermaid
flowchart TB
  APP["ScaiApplication<br/>creates AppGraph (process-wide)"] --> G["AppGraph<br/>singletons: Settings, TransferManager, ConnectionManager,<br/>MonitorPipeline, LiveViewController, controllers"]
  ACT["MainActivity (single activity)<br/>Compose ScaiRoot"] --> VM["AppViewModel<br/>(reads AppGraph)"]
  VM --> G
  SVC["CameraSessionService<br/>foreground, type connectedDevice"] --> G
  PL["ProcessLifecycle<br/>AppVisibility"] --> G
  USBR["USB attach intent filter<br/>+ receiver"] --> G
```

- **Camera session ownership:** the session lives in `AppGraph`, not an Activity. It survives rotation and activity recreation [CODE, A7 guidance].
- **Live view** runs only while a screen holds it (`acquire/release`); it stops in the background (STEP 9, [TEST-EMU]).
- **Transfers** continue in the background under the foreground service.
- **Proposed addition:** the `PtpArbiter` worker thread and the decode/analysis dispatchers are owned by the session and the engine, and closed with them.

## 3. Communication flows

```mermaid
sequenceDiagram
  autonumber
  participant U as User
  participant CM as ConnectionManager (M01)
  participant OS as Android (UsbManager / ConnectivityManager / BluetoothLe)
  participant T as Transport (M04/M05/M06)
  participant A as Adapter (M03)
  participant P as Profile (M02)
  rect rgb(40,40,60)
  note over U,OS: USB-C
  OS-->>CM: USB_DEVICE_ATTACHED (device filter)
  CM->>OS: hasPermission? else requestPermission (one dialog per device)
  CM->>T: UsbPtpTransport.open: claim PTP interface, bulk in/out, interrupt
  T-->>CM: link speed (512 B = USB 2, 1024 B = USB 3)
  CM->>A: GetDeviceInfo → SonySdioConnect? → SonyPtpCamera.start() : PtpCardSession
  end
  rect rgb(40,60,40)
  note over U,OS: Wi-Fi
  U->>CM: join camera SSID (or QR/manual)
  CM->>OS: WifiNetworkSpecifier requestNetwork (system dialog)
  OS-->>CM: Network (no internet) → bindProcessToNetwork
  CM->>T: SSDP M-SEARCH (multicast lock) / probe host:15740
  T-->>CM: Remote API description or PTP/IP Init ack
  CM->>A: RemoteApiCamera / SonyPtpCamera over PtpIpTransport
  note right of T: Access Authen. On → handshake rejected → typed error "turn off + pair" (V6/V8)
  end
  rect rgb(60,40,40)
  note over U,OS: Bluetooth LE (shutter/record only)
  U->>CM: pair remote
  CM->>OS: scan (filter Sony company id 0x012D) / CDM association (D11)
  OS-->>T: GATT connect, service 8000FF00…, FF01 write / FF02 notify
  end
  A->>P: capabilities + registry + overrides → CameraProfile
```

| Area | Android API | Design notes |
|---|---|---|
| USB host | `UsbManager`, `UsbDeviceConnection.bulkTransfer`, interrupt endpoint; attach intent + `device_filter` | `usb.host` `required=false` [CODE]. Blocking I/O only on the `ptp-io` thread. No 16 KB limit (minSdk 29 ≥ P) [OFFICIAL A11]. Async `UsbRequest` optional (U7) |
| USB link speed | none (inferred from max packet size) | Shown in Diagnostics; advice: direct Type-C cable, no adapter, USB 3.2 (S4) |
| Wi-Fi | `WifiNetworkSpecifier`, `requestNetwork`, `bindProcessToNetwork`, `Network.socketFactory` | Camera AP has no internet [OFFICIAL A2]. SSDP needs a multicast lock (`CHANGE_WIFI_MULTICAST_STATE` declared) |
| Bluetooth | BLE scan/GATT; `BLUETOOTH_SCAN`/`CONNECT` on 31+, location ≤ 30 | Data on BLE is visible to all apps → never send secrets [OFFICIAL A3] |
| UVC | Camera2 `LENS_FACING_EXTERNAL`, `ImageReader` YUV_420_888, `SurfaceTexture` preview | Device-dependent [OFFICIAL A9]; `camera.external` `required=false` [CODE] |

## 4. Background execution and lifecycle

| Situation | Behaviour |
|---|---|
| App visible | Live view on demand; property refresh event-driven; foreground service started while visible [OFFICIAL A7] |
| App backgrounded | Live view stops (existing). Session and transfers continue under `CameraSessionService` (`connectedDevice` [OFFICIAL A8]). Property poll at background rate (`POLL_BACKGROUND_MS`) |
| Link lost in background | Reconnect attempts continue. On Android 12+ the service cannot be **re-started** from the background (Medium known issue); the user is notified and resumes on return |
| Activity recreated | No effect on the session |
| Process death | Transfer DB recovers interrupted transfers on the next start (existing) |

## 5. Storage and MediaStore

Kept as implemented [CODE, TEST-SIM, TEST-EMU]:
- **Write path:** `MediaWriter` creates the item with `IS_PENDING = 1` and streams through a `VerifyingStream` (SHA-256, head/tail, byte count).
- **Verification:** the file is re-checked by reading the stored file. On Android 10 `SIZE` reads 0 for pending items [TEST-EMU], so it is never used. Then `IS_PENDING = 0`.
- **Destinations:** Gallery (`Pictures/SCAI`, `Movies/SCAI`), private library, SAF folder.
- **Database:** `TransferDatabase` (SQLite) for identity/dedupe and recovery.

Additions [REC]:
- Pre-check free space before a "phone only" capture (Medium known issue).
- Clean SAF `.part` files at start.
- Use 64-bit sizes for files of 4 GB and more (Q14).
- Request `READ_MEDIA_*` (already declared) only when the user opens Library items created before a reinstall (G15).

## 6. Image decoding, GPU rendering and memory

See the [live-view design §6–§8](SCAI_LIVE_VIEW_TECHNICAL_DESIGN.md#6-buffer-and-memory-strategy). Platform points:
- Decoding: `BitmapFactory` + `inBitmap` (reuse) [OFFICIAL A13]. Not `ImageDecoder` (no reuse, immutable by default [OFFICIAL A12]). Not HARDWARE bitmaps (CPU analysis needs pixels [OFFICIAL A14]).
- GPU: AGSL `RuntimeShader` on API 33+ [OFFICIAL A15; level UNVERIFIED U6]; Compose `ShaderBrush`/`RenderEffect`. CPU fallback on 29–32.
- Blur: `RenderEffect` on 31+, near-opaque glass on 29–30 (existing).
- Memory: bitmap rings bounded (§6 there). The debug build exposes allocation and GC counters in Diagnostics.

## 7. Threading model (summary)

| Work | Where |
|---|---|
| PTP transactions | `ptp-io` single thread (arbiter) |
| PTP events | event thread (existing loop) |
| Remote API HTTP / stream | `Dispatchers.IO` |
| Decode | `Dispatchers.Default.limitedParallelism(1)` |
| Analysis | `Dispatchers.Default.limitedParallelism(1)` |
| Transfers, MediaStore, SQLite | `Dispatchers.IO` |
| UI | main; Compose draw only |

## 8. Permissions and security [CODE manifest]

| Permission | Purpose | Requested when |
|---|---|---|
| `INTERNET`, `ACCESS/CHANGE_NETWORK_STATE`, `ACCESS/CHANGE_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | Wi-Fi camera, SSDP | Install-time |
| Location (≤ 30), `BLUETOOTH_SCAN`/`CONNECT` (31+) | BLE / Wi-Fi scan | When the user opens Bluetooth or Wi-Fi scan |
| `CAMERA` | Camera2 for UVC devices | When the user selects a video device |
| `RECORD_AUDIO` | USB audio meters | When enabled |
| `READ_MEDIA_IMAGES/VIDEO/VISUAL_USER_SELECTED` (+ legacy read ≤ 32) | Library of pre-existing files | When needed |
| `FOREGROUND_SERVICE`, `…_CONNECTED_DEVICE`, `POST_NOTIFICATIONS`, `WAKE_LOCK` | Session service | When connecting |

Security rules:
- Camera Wi-Fi passphrases are stored only in app-private settings, never logged.
- Diagnostics exports exclude serial numbers unless the user opts in [REC].
- Access Authen. credentials (if D5 is ever approved) would go in Android Keystore-encrypted storage.
- No network access other than the camera link.

## 9. Logging and diagnostics

`ScaiLog` (logcat + ring buffer), `ProtocolTrace` (first N transactions + per-op stats), crash file (`last_crash.txt`), `diagnosticsReport()` (Phase 1). Export v2 adds the telemetry snapshot and the limiting-stage verdict ([LV §10](SCAI_LIVE_VIEW_TECHNICAL_DESIGN.md#10-performance-measurement-system-m17)), shared through the Android share sheet as plain text.

## 10. Sony SDK and licensing check

| Option | Platform | Licence | Decision |
|---|---|---|---|
| Camera Remote SDK 2.02.00 | macOS, Windows 11, Linux x86-64/ARMv8/ARMv7 only; **no Android** [OFFICIAL S1] | Prohibits reverse engineering; registration [OFFICIAL S1b, partly read] | **Not used.** Running the Linux ARM build on Android (bionic, no libusb device access through the app sandbox) is untested and unsupported [UNVERIFIED] |
| Camera Remote Command (PTP reference) | Protocol spec | Corporate customers only [OFFICIAL S2] | Would be the authoritative source for D2/D5/D6. The user may apply (D12) |
| Legacy Camera Remote API | Android/iOS (JSON) | Developer pages blocked here [UNVERIFIED S8] | Existing implementation kept |

## 11. Build and release configuration

| Item | Design |
|---|---|
| Variants | `debug` (`app.scai.debug`, `-debug` suffix) and `release` (R8, signed if `SCAI_*` env vars are present) [CODE] |
| Signing | Keystore outside the repo; env vars `SCAI_STORE_FILE`, `SCAI_KEY_ALIAS`, `SCAI_STORE_PASSWORD`, `SCAI_KEY_PASSWORD`; cert SHA-256 `e335aa96…76a7` for 0.5.x. **Keep the keystore safe**: losing it prevents in-place updates (D14) |
| Versioning | `versionCode` +1 per release; `versionName` `0.6.x-beta` for Phase 05 work [REC] |
| ABIs | Universal APK (no app native code). If native code is ever added: arm64-v8a-only sideload or AAB [UNVERIFIED for AAB docs] |
| Feature flags | `BuildConfig`/settings flags for each Phase 05 change (rollback, [migration §4](SCAI_MIGRATION_AND_ROLLBACK_PLAN.md#4-rollback-mechanisms)) |
| Size | Practical target < 200 MB; expected < 10 MB [EST] |
| CI check | `./gradlew assembleDebug assembleRelease testDebugUnitTest lintDebug` per work package |
