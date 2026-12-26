# Known limits of SCAI 0.7.1-beta

What SCAI cannot do, or may not do well, and what to use instead. The [test report](design/TEST_REPORT.md) says what was
checked; the tables of [phase 17.5](phase17_5/PHASE_17_5_KNOWN_LIMITATIONS.md) give the evidence behind each protocol limit.

## Not verified

* **No physical Sony camera and no physical phone was available.** Everything ran against simulated cameras, over a network and
  over Android's own USB port, on emulated phones. A real camera may answer differently; expect corrections after the first test.
* The report of about 4 frames per second with an FX30 is not explained by a measurement on that camera. One cause was found in the
  code and removed (a fixed wait after every "not ready" answer); whether it was the only one shows the five-minute test in the guide.
* Names of some settings (drive mode, metering, exposure mode) come from libgphoto2's tables. A value that is not in them is shown as
  its code instead of a guess. Settings are always chosen from the list the camera sends, so a wrong *name* cannot send a wrong *value*.
* Touching the picture to focus uses the 640 × 480 grid known from libgphoto2.

## Set by the camera or by Sony

* **Wi-Fi with Access Authen. on** needs Sony's licensed software; SCAI cannot open such a connection. Turn it off on the camera, or use
  the cable.
* **Videos do not come over in the Remote Shooting mode.** Choose the USB mode MTP on the camera and copy them from the memory card.
* **Which files the camera sends** is set in its Remote Shoot Setting. A new FX30 sends small 2M copies of the JPEG only. SCAI changes
  *Save Image Size* and *RAW+J Save Image* to what is chosen in SCAI and says so. A camera that refuses keeps sending small copies; they are
  labelled as such.
* **Picture profile, S-Log, Cine EI, Base ISO and S&Q** cannot be set from SCAI: their codes are not public. SCAI shows S-Log3 with a
  normal look and applies LUTs to the picture on the phone.
* Older cameras that speak the Camera Remote API never send RAW files, and some send a 2-megapixel copy only (labelled).
* The live picture is a small, compressed JPEG with 8 bits; its size depends on the camera. Peaking, zebra and the scopes are a guide, not
  a measurement of the recording. USB Streaming or HDMI gives a better picture where the phone supports it.
* The camera's temperature is not part of these protocols. The audio meter needs USB Streaming.
* Bluetooth releases the shutter, focuses and records. It carries no pictures.
* Sony has announced that older commands may stop working on some models from 2027.

## Set by Android or the phone

* USB Streaming and HDMI need a phone that offers external cameras to apps. Many do not; SCAI says so.
* Some phones have a switch called OTG that must be on before they see anything on the cable, and some turn it off again by themselves.
* The question for the camera belongs to Android. It comes back every time unless "Always open SCAI" is ticked.
* Another app that holds the camera (a file manager, a photo import) keeps SCAI from using it.
* Transfers go on in the background with a notification. Phones with strict battery rules may still stop them: allow SCAI to run in the
  background there.
* Played and shown only if the phone can: HEIF 4:2:2, XAVC HS (HEVC 10 bit 4:2:2), AVCHD. MXF, ProRes, R3D and BRAW are listed, not played.
* The glass blurs what is behind it from Android 12 on. On Android 10 and 11 it is almost opaque instead.

## Not built

* Live view tools and LUTs run on the phone's processor, at up to 1280 pixels in width. A version for the graphics chip waits for
  measurements on a real phone.
* RAW files: uncompressed and compressed ARW are developed simply, without colour calibration or lens correction, up to 3000 pixels. For
  others the preview inside the file is shown.
* No pages of its own for interval shooting, focus stacking and focus transition. What the camera offers appears under *All settings*.
* No reading of the QR code with the camera's network name: type the name and the password, or join the network in Android's settings.

## Updates

* 0.7.1-beta installs over 0.5.0 and later. Versions before that were signed with other keys and have to be removed first.
* The signing key is not in the repository. Without it no later version can be installed over this one.
