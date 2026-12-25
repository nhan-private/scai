# Known limitations — SCAI 0.4.0

## Verification
* **No physical Sony camera or Android device was available.** All camera features are
  implemented from Sony's documented / community-documented protocols and validated against
  protocol simulators, not real bodies. Expect model-specific adjustments after field testing.
* Sony value labels for some enum properties (drive, metering, exposure program codes) come
  from libgphoto2's tables; unknown values are shown as hex rather than guessed. Settings are
  always chosen from the camera's own list, so a wrong *label* cannot send a wrong *value*.
* Touch-AF coordinate mapping (640×480 grid) and the focus-indication values on PC Remote are
  based on libgphoto2 and need confirmation on hardware.

## Protocol / camera limits (not app bugs)
* Wi-Fi control of 2020+ bodies with **Access Authentication** enabled needs Sony's licensed
  Camera Remote SDK; SCAI cannot use it. Turn the setting off or use USB.
* **Movies cannot be transferred in PC Remote mode**; import them in MTP mode (or via Wi-Fi
  Contents Transfer on cameras that offer it — XAVC S is often not offered).
* The Wi-Fi Remote API never transfers RAW; some bodies only send a 2 MP postview (saved and
  labelled as such, never silently presented as an original).
* In PC Remote mode a camera sends what its Remote Shoot Setting says: on a new FX30, small 2M copies of the JPEG only.
  SCAI changes *Save Image Size* and *RAW+J Save Image* to the user's choice; a camera that refuses keeps sending small
  copies, which are labelled as such. Until 0.6.7 they were saved under the name of the original. Not tested on a camera.
* Remote live view is a compressed ~VGA–XGA JPEG at 8 bits: scopes/peaking are indicative.
  Use USB Streaming or HDMI capture for accurate monitoring.
  Measured JPEG effects and the full list are in [MONITORING.md](MONITORING.md).
* Camera temperature is not exposed by Sony's remote protocols. Audio meters need USB Streaming.
* Bluetooth carries no images or live view. The BLE Wi-Fi handoff is experimental.

## Android / device limits
* UVC (USB Streaming / HDMI capture) requires the phone to expose external cameras; many
  phones do not. SCAI reports this instead of failing silently.
* Backdrop blur requires Android 12+; Android 10–11 get near-opaque glass.
* If another app (Files, Photos import) holds the camera's USB interface, SCAI cannot claim it.
* PC Remote over USB keeps one exclusive session; Android's own MTP notification may need
  to be dismissed.
* Transfers continue in the background through a foreground service; Android may still stop
  apps under aggressive OEM battery policies — exclude SCAI from battery optimisation if needed.

## Update compatibility
* The 0.3.0 signing key (`CN=SCAI Personal`) was not available. The supplied release APK is
  signed with a new key and cannot update 0.3.0 in place. Building with the original key
  (`keystore.properties`) restores in-place updates; all 0.3.0 settings and LUTs are migrated.

## Not implemented in this version
* LUT preview is CPU-based (fine at 640–1280 px processing width; not full-resolution).
* No QR-code scanning of the camera's Wi-Fi screen (enter SSID/password or join from Android).
* Interval shooting, focus stacking, focus transition (camera properties appear in
  "All camera properties" when the camera exposes them, without dedicated UI).
