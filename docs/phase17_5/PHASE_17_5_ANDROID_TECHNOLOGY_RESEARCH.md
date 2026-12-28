# Phase 17.5 — Android technology research

Source numbers refer to `PHASE_17_5_OFFICIAL_DOCUMENTATION_INDEX.md`. "In SCAI" means that the API is already
used in the code (checked in source, Phase 17.5).

| Area | Official API | In SCAI | Phase 17.5 finding / change |
|---|---|---|---|
| USB to the camera | `UsbManager`, `UsbDeviceConnection.bulkTransfer` (USB Host) | Yes (Phases 05–06) | No change. It is the only Android route to a PTP camera. |
| Wi-Fi | `WifiNetworkSpecifier`, `ConnectivityManager.bindProcessToNetwork` | Yes | No change. |
| Bluetooth | `BluetoothLeScanner`, GATT | Yes (discovery/remote) | No change (Sony BLE does not carry live view). |
| Storage | `MediaStore` (scoped storage), SAF `ACTION_OPEN_DOCUMENT_TREE` | Yes (Phases 08, 12) | No change. |
| Video playback | `MediaPlayer` / `VideoView`, `MediaExtractor` | Yes | **New:** `MediaPlayer.setDataSource(MediaDataSource)` (API 23, A2) used to play AVCHD. |
| Container support | A1: MPEG-TS listed (188-byte packets); M2TS/AVCHD, MXF, ProRes not listed | — | AVCHD made playable by repacking 192→188 bytes on the fly. MXF needs a third-party demuxer (codec report). |
| Codec capability query | `MediaCodecList`, `CodecCapabilities.profileLevels` (A3) | **New** | `DecoderSupport` lists every decoder's declared AVC/HEVC profiles in the diagnostics export. |
| HEIF | `ImageDecoder` (A4), Android 9+, device-optional | Yes (Phase 12) | Export now records `ImageDecoder.isMimeTypeSupported("image/heif")`. |
| RAW | A4 lists no RAW/DNG decoder | — | **New:** SCAI's own ARW decoder (Kotlin, no NDK). |
| NDK / JNI | Android NDK (dl.google.com) | No | Not installed here. It would be needed for FFmpeg or a native RAW library. Deferred (codec report §4). |
| GPU | OpenGL ES 2.0–3.2 (A6), Vulkan 1.0+ (API 24+) | No | Deferred again with a plan (GPU report). |
| Thermal | `PowerManager.getThermalHeadroom`, `currentThermalStatus` (A5) | Yes (Phase 14 `DeviceHealth`) | No change. |
| Battery | `BatteryManager` | Yes (Phase 14) | No change. |
| Background work | Foreground service for transfers | Yes (Phase 08) | No change. |
| Permissions | runtime permissions, USB permission dialog | Yes (Phase 16 audit) | No new permission in Phase 17.5. |

## Key facts used

- **A1 MPEG-TS:** listed as a container with AAC audio, "not seekable", for H.264 Baseline/Main. AVCHD files
  usually carry **H.264 High profile and AC-3 audio**, which A1 does not list. So the TS route only works on
  phones whose decoders accept them. SCAI therefore (1) tries, (2) shows a clear message if the phone cannot
  decode the file, and (3) lists the phone's declared H.264 profiles in the export.
- **A1 HEVC:** HEVC Main is required from Android 5.0. Main 10 and 4:2:2 profiles are optional per device.
  This is why XAVC HS 4:2:2 10-bit playback varies by phone; the decoder report makes it visible.
- **A3:** `AVCProfileHigh422` and `HEVCProfileMain10` exist as constants. 4:2:2 HEVC range-extension
  profiles have no constant, so SCAI prints them as "profile N".
- **A5:** headroom polling at most about once per second. SCAI's Phase 14 telemetry already respects this.
