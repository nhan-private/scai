# Android integration requirements for camera communication

Research date: 2026-12-01 · Android sources A1–A8 were **read** (see the
[index](SONY_OFFICIAL_DOCUMENTATION_INDEX.md)). Items marked **[Unverified]** were not covered by a
page that could be read. **[Observed]** marks facts SCAI learned first-hand in its own emulator
test (STEP 10).

## 1. USB host (A1)

| Requirement | Documentation | What SCAI must do |
|---|---|---|
| Feature declaration | `android.hardware.usb.host` via `<uses-feature>` | SCAI declares it `required="false"` so the app still installs on phones without host mode, and tells the user |
| Attach | Intent filter `USB_DEVICE_ATTACHED` + `<meta-data>` pointing to a device filter; the system shows a dialog and, "If users accept, your application automatically has permission… until the device is disconnected" | SCAI has this, with `vendor-id="1356"` (0x054C, Sony) |
| Permission | "You must check for permission… before trying to communicate"; otherwise `requestPermission` and handle `EXTRA_PERMISSION_GRANTED` in a receiver | Implemented; one dialog per device |
| Threads | "create a new thread on which to carry out all data transmissions" | PTP runs on IO dispatchers |
| Interface/endpoints | `claimInterface`, `bulkTransfer`; `UsbRequest` for asynchronous transfers | SCAI uses `bulkTransfer` with 512 KB reads. **A single `bulkTransfer` call is synchronous; `UsbRequest` allows queuing several reads.** Worth measuring on the FX30 (see gap analysis) |
| Detach | `ACTION_USB_DEVICE_DETACHED`; release interface and close the connection | Implemented (detach handled without futile retries) |
| Speed | The page does not describe USB speed negotiation | **[Unverified]** how an app can read the negotiated speed. SCAI records the endpoint's max packet size (512 B = USB 2.0 high speed, 1024 B = SuperSpeed) in its trace |

**Sony-specific requirement (S4):** for Creators' App over USB, Sony asks for a Type-C cable
**without an adapter** and USB 3.2-compliant camera, phone and cable for high speed. Android gives
the app no control over this; SCAI can only advise and show what it detects.

## 2. Wi-Fi (A2)

* A camera's own access point is a network **without internet**. `WifiNetworkSpecifier` +
  `ConnectivityManager.requestNetwork` creates a peer-to-peer connection (Android 10+) that "does
  not provide an internet connection to the app or to the device"; "Initiating the request… launches
  a dialog" and non-specific requests (SSID/BSSID patterns) need user approval.
* Binding the app's sockets to that network (`bindProcessToNetwork`/`Network.getSocketFactory`)
  was **not in the page that was read [Unverified here]**; SCAI already does this and its own docs
  explain why.
* Multicast discovery (SSDP) needs `CHANGE_WIFI_MULTICAST_STATE` and a multicast lock; the page
  that covers this was not among those read **[Unverified]**.
* Sony's guidance: Wi-Fi Direct (camera as access point) is a "standard" method for the FX30 group
  (S5); both 2.4 GHz Wi-Fi and Bluetooth share a band (S3c).

## 3. Bluetooth / BLE (A3, A4)

* Android 12+ (targetSdk 31+): declare `BLUETOOTH_SCAN` (only if scanning) and
  `BLUETOOTH_CONNECT` (to talk to paired devices); both are **runtime** permissions.
* `neverForLocation` on `BLUETOOTH_SCAN` filters some beacons; Sony cameras advertise manufacturer
  data, so a scan filtered on Sony's company id (`0x012D`, C4) should be unaffected **[Unverified]**.
* Android 11 and lower need `BLUETOOTH` + location because scanning "could potentially be used to
  gather information about the location of the user".
* **Companion Device Manager** "provides a pairing UI on behalf of your app and doesn't require
  location permissions": a better pairing UX than a custom scan UI. Evaluate it for Sony pairing.
* "The data that's communicated between the two devices is accessible to **all** apps on the
  user's device": nothing secret should travel over BLE.
* Creators' App notes that pairing must be done from the app (S4); whether Sony's remote-commander
  mode behaves the same is unknown.

## 4. Storage and saving photos (A5, A6)

* On Android 10+, "you don't need storage-related permissions to access and modify media files
  that your app owns"; the app's own camera photos need no storage permission.
* `IS_PENDING`: "Only your app can view the file until your app changes the value of `IS_PENDING`
  back to 0." This is exactly the write-then-publish pattern SCAI uses.
* After reinstall, files the app created are no longer "owned": `READ_EXTERNAL_STORAGE` is needed to
  see them again (A5). **SCAI's "uninstall first" instruction for 0.5.0 does not delete Gallery
  photos, but after reinstalling, SCAI cannot list them without the permission.**
* **[Observed] Android 10 reports a pending item's `SIZE` as 0.** SCAI's verification read that
  column and rejected every correctly written photo until it was changed to read the file itself.
  This is not in the pages that were read.
* Direct `File` access to media the app owns is permitted without permissions (A5).

## 5. Background execution and the session lifecycle (A7, A8)

| Rule | Consequence for SCAI |
|---|---|
| Android 12+: "Apps… can't start foreground services while the app is running in the background" (`ForegroundServiceStartNotAllowedException`) | Start the foreground session service while a screen is visible (e.g. when the user connects) or from an exempt trigger. A **USB-attach intent** that launches the activity counts as user-visible; a Wi-Fi reconnect that happens fully in the background does not |
| Android 14: a **service type is mandatory**; `connectedDevice` covers "Bluetooth, NFC, IR, USB, or network connection" | SCAI declares `connectedDevice` + `FOREGROUND_SERVICE_CONNECTED_DEVICE` |
| `connectedDevice` prerequisite: one of `CHANGE_WIFI_STATE`, Bluetooth runtime permissions, or "Call `UsbManager.requestPermission()`" | Met by `CHANGE_WIFI_STATE` (declared). A USB-only user who never touches Wi-Fi is also covered by the USB permission request |
| Exemptions: "The user performs an action on a UI element related to your app"; "The user turns off battery optimizations" | Offer "Allow background transfers" guidance |
| Play Console: foreground service types must be declared in the app content page | Needed only if SCAI is published (not for sideloading) |

**Session lifecycle recommendation.** A camera session is a long-lived object owned by the
application (not an activity). It must survive activity recreation, stop live view when no screen is
visible (SCAI does since STEP 9), keep transfers alive via the foreground service, and tear down
the USB interface on detach. This matches SCAI's current design.

## 6. External video (UVC / HDMI capture)

Android's documentation page for external cameras (`media/camera/camera2/external-cameras`) returned
404, so the following is **[Unverified]**: Android can expose UVC devices as Camera2 devices with
`LENS_FACING_EXTERNAL` on devices that include `android.hardware.camera.external`; not every phone
does. Sony's own Monitor & Control names **Xperia 1/5/PRO, PDT-FP1, iPad USB-C and macOS** as UVC
supported devices (S5), which suggests UVC support varies by device. **Actions:** test on the
target phone; do not promise UVC on every Android phone.

## 7. Android version compatibility

* SCAI: minSdk 29 (Android 10), targetSdk 36.
* `WifiNetworkSpecifier` and scoped-storage `IS_PENDING` are Android 10+ APIs, consistent with
  minSdk 29.
* The Bluetooth permission model changes at Android 12 (31); notification permission at 13 (33);
  foreground-service type enforcement at 14 (34). SCAI already branches on these.
* **The FX30-specific Creators' App requirement list (supported smartphones/OS) was in an
  unreachable page**, so a minimum Android version from Sony is **unknown**.

## 8. APK size, ABIs and bundles

* Current release APK: **3.3 MB** (R8-minified). Its only native library is AndroidX's tiny
  `libandroidx.graphics.path.so` for four ABIs (verified by listing the APK), so ABI splits would
  save a few tens of kilobytes. **Splitting is not worthwhile today.**
* The 200 MB figure is irrelevant for the current design; **do not add size**.
* **If** a native component is added later (for example a ported Sony SDK, libusb or a JPEG/video
  decoder), then: ship **arm64-v8a** only for sideloading, or use an **Android App Bundle** for
  Play distribution so each device downloads only its ABI. This is general Android practice
  **[Unverified: the AAB documentation page was not read]**.
* Sony's SDK ships for Linux ARMv8/ARMv7/x86-64 (S1); Android's C library and USB access differ
  from desktop Linux, so a drop-in use of those binaries is **not established** and no Android
  build is offered.
