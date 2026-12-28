# 04 · Android technical constraints

Detail: [ANDROID_INTEGRATION_REQUIREMENTS](../ANDROID_INTEGRATION_REQUIREMENTS.md) (A1–A8, read 2026-12-01), [liveview/README sources](../../liveview/README.md#sources) (A9–A17, read 2026-12-05), [liveview/ANDROID_LIVE_VIEW_ENGINE_DESIGN](../../liveview/ANDROID_LIVE_VIEW_ENGINE_DESIGN.md), [COMPATIBILITY §Android](../../COMPATIBILITY.md#android-compatibility).

SCAI targets **minSdk 29 (Android 10) – targetSdk 36** (VERIFIED). It has **not** been run on a physical phone. Only an Android 10 x86_64 emulator was used.

## 1. Official Android sources used

| ID | URL | Key statement |
|---|---|---|
| A1 | https://developer.android.com/develop/connectivity/usb/host | Attach intent + device filter; check/request permission per device; do I/O on a separate thread; `bulkTransfer` sync, `UsbRequest` async |
| A2 | https://developer.android.com/develop/connectivity/wifi/wifi-bootstrap | `WifiNetworkSpecifier` peer-to-peer network (Android 10+) has **no internet**; the request launches a system dialog |
| A3 | https://developer.android.com/develop/connectivity/bluetooth/ble/ble-overview | BLE data is readable by **all apps** on the device |
| A4 | https://developer.android.com/develop/connectivity/bluetooth/bt-permissions | Android 12+: `BLUETOOTH_SCAN`/`CONNECT` runtime permissions; ≤11 needs location |
| A5 | https://developer.android.com/training/data-storage/shared/media | Own media needs no permission on 10+; `IS_PENDING` hides until published; after reinstall the files are no longer owned |
| A6 | https://developer.android.com/training/data-storage/use-cases | Saving media without storage permissions |
| A7 | https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start | Android 12+: no foreground-service start from the background |
| A8 | https://developer.android.com/develop/background-work/services/fgs/service-types | Android 14: service type mandatory; `connectedDevice` prerequisites |
| A9 | https://source.android.com/docs/core/camera/external-usb-cameras | UVC via Camera2 EXTERNAL is **optional per device**, meant for "lightweight use cases" |
| A10 | https://developer.android.com/reference/android/hardware/usb/UsbRequest | `queue` + `requestWait`. Before P, buffers over 16 KB are truncated |
| A11 | https://developer.android.com/reference/android/hardware/usb/UsbDeviceConnection | `bulkTransfer` has no 16 KB limit from P on |
| A12 | https://developer.android.com/reference/android/graphics/ImageDecoder | Default output `HARDWARE`, immutable; **no bitmap reuse** |
| A13 | https://developer.android.com/reference/android/graphics/BitmapFactory.Options | `inBitmap` reuse needs a mutable bitmap with enough bytes |
| A14 | https://developer.android.com/reference/android/graphics/Bitmap.Config | `HARDWARE` bitmaps are GPU-only and immutable |
| A15 | https://developer.android.com/reference/android/graphics/RuntimeShader | AGSL per-pixel shader (API level not visible in the text read) |
| A16 | https://developer.android.com/reference/android/view/SurfaceView (and TextureView) | TextureView "may have slower performance than SurfaceView" |
| A17 | https://developer.android.com/reference/android/view/Choreographer | vsync `postFrameCallback` |

## 2. Constraints and SCAI's status

| Area | Constraint | Tag | SCAI (VERIFIED = code/test) |
|---|---|---|---|
| USB host | `usb.host` feature, per-device permission, detach handling | OFFICIAL A1 | Declared `required=false`; one dialog per device; detach handled |
| USB speed | No API for negotiated speed | UNVERIFIED (not on page) | Phase 1 infers it from max packet size (512 = USB 2, 1024 = USB 3) |
| USB link | Sony asks for a direct Type-C cable without adapter, USB 3.2 end to end | OFFICIAL S4 | Can only advise (G6) |
| USB reads | Blocking 512 KB `bulkTransfer`; async queue possible | OFFICIAL A10/A11 | Synchronous (G5). Gain INFERRED small (transfers 2–8 ms: C6) |
| Wi-Fi | Camera AP has no internet; system dialog; process bound to the network | OFFICIAL A2 | Implemented |
| SSDP | Multicast lock + `CHANGE_WIFI_MULTICAST_STATE` | UNVERIFIED (page not read) | Implemented for Remote API |
| BLE | Runtime permissions (12+); data visible to all apps; Companion Device Manager avoids location | OFFICIAL A3/A4 | Custom scan. CDM not evaluated |
| Storage | `IS_PENDING` write-then-publish; no permission needed for own media | OFFICIAL A5 | Implemented |
| Storage (Android 10) | A pending item's `SIZE` reads 0 | OBSERVED (emulator, STEP 10) | Fixed: verification reads the file |
| Reinstall | Earlier Gallery files need `READ_EXTERNAL_STORAGE` to be listed again | OFFICIAL A5 | Not handled (G15) |
| Background | No FGS start from background (12+); service type `connectedDevice` (14+) | OFFICIAL A7/A8 | Declared. FGS restart from background is blocked (Medium, open) |
| Lifecycle | Session owned by the Application; live view stops when no screen is visible | VERIFIED (STEP 9) | Implemented |
| UVC | Camera2 EXTERNAL is device-dependent; Sony's own list names Xperia 1/5/PRO, PDT-FP1, iPad, macOS | OFFICIAL A9, S5 | Reported in Diagnostics; untested |
| Decode | `ImageDecoder` cannot reuse bitmaps → keep `BitmapFactory` + `inBitmap` | OFFICIAL A12/A13 | BitmapFactory ring of 3 |
| GPU tools | AGSL `RuntimeShader` (API 33+: UNVERIFIED, U6) | OFFICIAL A15 | CPU only |
| Display | SurfaceView over TextureView; vsync pacing | OFFICIAL A16/A17 | Compose Canvas; no vsync pacing |
| Blur | RenderEffect on Android 12+; near-opaque glass on 10–11 | VERIFIED | Implemented |
| APK | ~3.3 MB R8 (0.5.0). Only native lib is AndroidX path .so → ABI splits not worthwhile | VERIFIED | Universal APK |
| Native code (future) | If added: arm64-only sideload or AAB | UNVERIFIED (AAB page not read) | – |
| Sony SDK on Android | Linux ARM builds ≠ Android (bionic, no libusb device nodes) | OFFICIAL S1 (no Android) / UNVERIFIED (porting) | Not used |
| Sony minimum Android | Creators' App phone list unreachable | UNVERIFIED | Unknown |
| Phone as common factor | Host stack, CPU and thermal not measured on any phone | UNVERIFIED | Needs device data |

## 3. Design rules derived (INFERRED from the above, already in research docs)

- The camera session lives in the Application, never in an Activity. No live view in the background.
- Do not promise UVC/HDMI on every phone: check `android.hardware.camera.external` at runtime.
- Memory: no per-frame allocation growth (pooled buffers, `inBitmap`). Analysis must not block display.
- Keep the CPU tool path for minSdk 29. GPU tools are optional on newer phones.
