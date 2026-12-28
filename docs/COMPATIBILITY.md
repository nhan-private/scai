# Compatibility

## Camera compatibility

> **None of these entries has been verified on physical hardware by SCAI 0.4.0.** They describe
> the connection methods each body documents (Sony Help Guides, Sony's Camera Remote API and
> Camera Remote SDK model lists, libgphoto2) and therefore what SCAI's implementation is
> expected to support. The in-app list (Connect → Info) shows a per-feature table for each model.

### Protocols and what they allow

| Protocol (camera setting) | SCAI backend | Shutter | Original transfer | RAW | Live view | Settings | Movie rec | Movie transfer |
|---|---|---|---|---|---|---|---|---|
| USB "PC Remote" | `SonyPtpCamera` over USB | ✔ | ✔ every capture, incl. camera-button shots | ✔ | ✔ (JPEG, ~VGA–XGA) | ✔ (absolute; +/− steps on older bodies) | ✔ | ✘ (stays on card) |
| Wi-Fi "PC Remote" (access authentication **off**) | `SonyPtpCamera` over PTP/IP | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✘ |
| Wi-Fi "Ctrl w/ Smartphone" (2013–2018 bodies) | `RemoteApiCamera` | ✔ | JPEG original if the camera offers "Original" postview, else labelled 2 MP postview | ✘ | ✔ | ✔ (API-dependent) | ✔ | partial (Contents Transfer, MP4 only) |
| USB "MTP" | `PtpCardSession` | ✘ | card import + auto-import of new files | ✔ | ✘ | ✘ | ✘ | ✔ (verified) |
| USB "USB Streaming" (UVC/UAC) | `ExternalVideoSource` | ✘ | ✘ | ✘ | ✔ full video (up to device's UVC mode) | ✘ | ✘ | ✘ |
| HDMI → UVC capture card | `ExternalVideoSource` | ✘ | ✘ | ✘ | ✔ | ✘ | ✘ | ✘ |
| Bluetooth LE remote | `SonyBleRemote` | ✔ | ✘ | ✘ | ✘ | ✘ | ✔ | ✘ |

Feature classification used in the app: **Fully supported · Partially supported · Unsupported
by the camera · Unsupported by Android or the protocol.**

### Not supported (and why)

* **Wi-Fi with "Access Authentication" on** (Creators' App pairing on 2020+ bodies): Sony only
  exposes this through its licensed Camera Remote SDK (C++, desktop/Linux, registration
  required). Workaround: turn access authentication off, or use USB.
* **Camera body temperature:** not exposed by any documented Sony remote protocol.
* **Audio meters over PTP/Wi-Fi:** these protocols carry no audio; meters work with USB Streaming.
* **Movie transfer in PC Remote mode:** the protocol only exposes the still-image buffer.
* **Handycam / PTZ / FX6 network control:** different, proprietary protocols.

### Model list

| Model | Code | Year | Generation | Connections SCAI can use |
|---|---|---|---|---|
| α1 II | ILCE-1M2 | 2024 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| α1 | ILCE-1 | 2021 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| α9 III | ILCE-9M3 | 2023 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| α7R V | ILCE-7RM5 | 2022 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| α7 IV | ILCE-7M4 | 2021 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| α7S III | ILCE-7SM3 | 2020 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| α7C II | ILCE-7CM2 | 2023 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| α7CR | ILCE-7CR | 2023 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| α7C | ILCE-7C | 2020 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α6700 | ILCE-6700 | 2023 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| FX2 | ILME-FX2 | 2025 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| FX3 | ILME-FX3 | 2021 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| FX30 | ILME-FX30 | 2022 | Creators | USB PC Remote ("Remote Shooting"), USB MTP, USB Streaming, Wi-Fi PTP/IP (Access Authen. Off only), BLE remote (experimental), HDMI — settings and sources in [CONNECTIVITY.md](CONNECTIVITY.md) |
| FX6 | ILME-FX6V | 2020 | Creators | USB MTP, HDMI |
| FR7 (PTZ) | ILME-FR7 | 2022 | Creators | HDMI |
| ZV-E1 | ZV-E1 | 2023 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| ZV-E10 II | ZV-E10M2 | 2024 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| ZV-E10 | ZV-E10 | 2021 | Pc Remote | USB PC Remote, USB MTP, USB Streaming, Wi-Fi Remote API, BLE remote, HDMI |
| ZV-1 II | ZV-1M2 | 2023 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| ZV-1F | ZV-1F | 2022 | Creators | USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| ZV-1 | ZV-1 | 2020 | Pc Remote | USB PC Remote, USB MTP, USB Streaming, Wi-Fi Remote API, BLE remote, HDMI |
| RX1R III | DSC-RX1RM3 | 2025 | Creators | USB PC Remote, USB MTP, USB Streaming, Wi-Fi PTP/IP, BLE remote, HDMI |
| α9 II | ILCE-9M2 | 2019 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α9 | ILCE-9 | 2017 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α7R IVA | ILCE-7RM4A | 2021 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α7R IV | ILCE-7RM4 | 2019 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α7R IIIA | ILCE-7RM3A | 2021 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α7R III | ILCE-7RM3 | 2017 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α7 III | ILCE-7M3 | 2018 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α6600 | ILCE-6600 | 2019 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α6400 | ILCE-6400 | 2019 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| α6100 | ILCE-6100 | 2019 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| RX100 VII | DSC-RX100M7 | 2019 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| RX100 VI | DSC-RX100M6 | 2018 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| RX10 IV | DSC-RX10M4 | 2017 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| RX0 II | DSC-RX0M2 | 2019 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, BLE remote, HDMI |
| RX0 | DSC-RX0 | 2017 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α99 II | ILCA-99M2 | 2016 | Pc Remote | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α6500 | ILCE-6500 | 2016 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α6300 | ILCE-6300 | 2016 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α6000 | ILCE-6000 | 2014 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α5100 | ILCE-5100 | 2014 | Remote Api | USB MTP, Wi-Fi Remote API, HDMI |
| α5000 | ILCE-5000 | 2014 | Remote Api | USB MTP, Wi-Fi Remote API, HDMI |
| α7S II | ILCE-7SM2 | 2015 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α7R II | ILCE-7RM2 | 2015 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α7 II | ILCE-7M2 | 2014 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α7S | ILCE-7S | 2014 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α7R | ILCE-7R | 2013 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α7 | ILCE-7 | 2013 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| QX1 | ILCE-QX1 | 2014 | Remote Api | Wi-Fi Remote API |
| QX100 | DSC-QX100 | 2013 | Remote Api | Wi-Fi Remote API |
| QX30 | DSC-QX30 | 2014 | Remote Api | Wi-Fi Remote API |
| QX10 | DSC-QX10 | 2013 | Remote Api | Wi-Fi Remote API |
| RX100 VA | DSC-RX100M5A | 2018 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| RX100 V | DSC-RX100M5 | 2016 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| RX100 IV | DSC-RX100M4 | 2015 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| RX100 III | DSC-RX100M3 | 2014 | Remote Api | USB MTP, Wi-Fi Remote API, HDMI |
| RX10 III | DSC-RX10M3 | 2016 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| RX10 II | DSC-RX10M2 | 2015 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| RX1R II | DSC-RX1RM2 | 2015 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| HX99 | DSC-HX99 | 2018 | Remote Api | USB MTP, Wi-Fi Remote API |
| HX95 | DSC-HX95 | 2018 | Remote Api | USB MTP, Wi-Fi Remote API |
| HX90V | DSC-HX90V | 2015 | Remote Api | USB MTP, Wi-Fi Remote API |
| HX80 | DSC-HX80 | 2016 | Remote Api | USB MTP, Wi-Fi Remote API |
| WX500 | DSC-WX500 | 2015 | Remote Api | USB MTP, Wi-Fi Remote API |
| WX800 | DSC-WX800 | 2018 | Remote Api | USB MTP, Wi-Fi Remote API |
| HX400V | DSC-HX400V | 2014 | Remote Api | USB MTP, Wi-Fi Remote API |
| FDR-X3000 | FDR-X3000 | 2016 | Remote Api | USB MTP, Wi-Fi Remote API |
| HDR-AS300 | HDR-AS300 | 2016 | Remote Api | USB MTP, Wi-Fi Remote API |
| HDR-AS50 | HDR-AS50 | 2016 | Remote Api | USB MTP, Wi-Fi Remote API |
| HDR-AS200V | HDR-AS200V | 2014 | Remote Api | USB MTP, Wi-Fi Remote API |
| FDR-AX43A | FDR-AX43A | 2022 | Remote Api | USB MTP, HDMI |
| NEX-6 | NEX-6 | 2012 | Remote Api | USB MTP, Wi-Fi Remote API |
| NEX-5T | NEX-5T | 2013 | Remote Api | USB MTP, Wi-Fi Remote API |
| NEX-5R | NEX-5R | 2012 | Remote Api | USB MTP, Wi-Fi Remote API |
| α77 II | ILCA-77M2 | 2014 | Remote Api | USB PC Remote, USB MTP, Wi-Fi Remote API, HDMI |
| α68 | ILCA-68 | 2015 | Remote Api | USB PC Remote, USB MTP, HDMI |
| NEX-7 | NEX-7 | 2011 | Legacy | USB MTP, HDMI |
| SLT-A99V | SLT-A99V | 2012 | Legacy | USB PC Remote, USB MTP, HDMI |
| SLT-A77V | SLT-A77V | 2011 | Legacy | USB PC Remote, USB MTP, HDMI |
| SLT-A58 | SLT-A58 | 2013 | Legacy | USB MTP, HDMI |
| DSLR-A850 | DSLR-A850 | 2009 | Legacy | USB MTP, HDMI |
Unknown Sony models still work with whatever protocol they speak: SCAI detects the USB mode
and the camera's reported operations/properties at connect time instead of relying on the list.

## Android compatibility

| Item | Support |
|---|---|
| Android versions | 10 (API 29) and later; made for 16 (API 36). Which ones were tried is in the [test report](design/TEST_REPORT.md) |
| Backdrop blur | Android 12+ (RenderEffect); Android 10–11 use near-opaque glass |
| USB camera control | Requires USB host (OTG) support — reported in Diagnostics |
| UVC / HDMI capture | Requires the phone to expose external cameras (`android.hardware.camera.external`); many phones do not — reported in Monitor → Video source and Diagnostics |
| Wi-Fi camera | Android 10+ in-app network join (`WifiNetworkSpecifier`); process bound to the camera network |
| Bluetooth LE remote | Android 10+; permissions: location (≤11) or Bluetooth scan/connect (12+) |
| Storage | MediaStore (no storage permission needed for SCAI's own files), SAF folders (SD card / USB drive / cloud providers), private storage |
| Notifications | Android 13+ asks for notification permission with the first camera or the first framed video (state of the session and of saving) |
| Screens | Phones (portrait: floating bottom bar; landscape: floating side rail), tablets, foldables (adaptive grids, max content width) |
| Processors | One APK for all: arm64-v8a, armeabi-v7a, x86_64. On 32-bit x86, which hardly any phone with Android 10 has, SCAI runs without its own video decoder (native code since 0.8.0) |

Not yet tested on physical devices from specific manufacturers.
