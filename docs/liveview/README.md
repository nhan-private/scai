# SCAI live view architecture research (2026-12-05)

Research only: **no source code, component or UI was changed.** Read in this order:

1. [SCAI_LIVE_VIEW_TECHNOLOGY_COMPARISON.md](SCAI_LIVE_VIEW_TECHNOLOGY_COMPARISON.md): the seven Sony live-view technologies
2. [SONY_MULTI_CAMERA_PROTOCOL_MATRIX.md](SONY_MULTI_CAMERA_PROTOCOL_MATRIX.md): which camera generation can use which path
3. [ANDROID_LIVE_VIEW_ENGINE_DESIGN.md](ANDROID_LIVE_VIEW_ENGINE_DESIGN.md): Android-side engine, mapped to SCAI's code
4. [SCAI_LIVE_VIEW_ARCHITECTURE_PROPOSAL.md](SCAI_LIVE_VIEW_ARCHITECTURE_PROPOSAL.md): architectures A/B/C compared, recommendation
5. [LIVE_VIEW_PERFORMANCE_TARGETS.md](LIVE_VIEW_PERFORMANCE_TARGETS.md): realistic fps/latency per path, Monitor+ benchmark method
6. [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md): phases with gates (needs approval)
7. [TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS.md](TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS.md)

## Evidence labels (used in every document)

| Label | Meaning |
|---|---|
| **[OFF]** | Official Sony or Android/AOSP documentation, text read in this or the earlier research session |
| **[SNIP]** | Only a web-search result summary was seen (lead, not proof) |
| **[MEAS]** | Measured by SCAI's own benchmarks: real SCAI code, **simulated camera, build-host JVM** (not a phone, not a camera) |
| **[COMM]** | Measured or stated by a third-party project or user; not reproduced by us |
| **[EST]** | Estimate derived from arithmetic or the above |
| **[HYP]** | Hypothesis; must be tested before it drives a decision |

## Sources

Sony and Android sources S1–S9, A1–A8 and C1–C5 are defined in
[../research/SONY_OFFICIAL_DOCUMENTATION_INDEX.md](../research/SONY_OFFICIAL_DOCUMENTATION_INDEX.md). New in this research:

| ID | Source | Status |
|---|---|---|
| S10 | Sony Help Guides, "Operating the camera from a computer (Remote Shoot Function)" pages (e.g. https://helpguide.sony.net/ilc/2380/v1/en/contents/0903_pc_remote_function.html) | [SNIP]: "When shooting continuously using [Remote Shoot Function], the update interval of the live view display on the computer may become longer." |
| A9 | https://source.android.com/docs/core/camera/external-usb-cameras | [OFF] read: Camera2 support for UVC webcams; "lightweight use cases such as video chatting and photo kiosks"; "isn't designed to support performance-intensive, complex tasks involving high-resolution and high-speed streaming"; requires `android.hardware.usb.host` and kernel `CONFIG_USB_VIDEO_CLASS`; EXTERNAL hardware level from Android 9 (API 28) |
| A10 | https://developer.android.com/reference/android/hardware/usb/UsbRequest | [OFF] read: async `queue(ByteBuffer)` + `UsbDeviceConnection.requestWait`; "Before Build.VERSION_CODES.P, a buffer of length larger than 16384 bytes would throw IllegalArgumentException. In API Build.VERSION_CODES.P and after, any size buffer is valid." |
| A11 | https://developer.android.com/reference/android/hardware/usb/UsbDeviceConnection | [OFF] read: `bulkTransfer` length >16384 truncated before P, any length from P; `requestWait(timeout)` |
| A12 | https://developer.android.com/reference/android/graphics/ImageDecoder | [OFF] read: decodes JPEG etc.; default output typically `HARDWARE`, immutable; `setTargetSampleSize`/`setTargetSize`; **no bitmap-reuse option found** |
| A13 | https://developer.android.com/reference/android/graphics/BitmapFactory.Options | [OFF] read: `inBitmap` reuse "as long as the resulting byte count … is less than or equal to the allocated byte count"; `inSampleSize`; `inMutable` cannot combine with `HARDWARE` |
| A14 | https://developer.android.com/reference/android/graphics/Bitmap.Config | [OFF] read: `HARDWARE` "stored only in graphic memory … always immutable … optimal for cases, when the only operation with the bitmap is to draw it on a screen" |
| A15 | https://developer.android.com/reference/android/graphics/RuntimeShader | [OFF] read: per-pixel AGSL function contributing to the GPU fragment shader (API level not shown on the fetched text; widely documented as API 33, **not verified here**) |
| A16 | https://developer.android.com/reference/android/view/SurfaceView and …/TextureView | [OFF] read: TextureView "may have slower performance than SurfaceView … contents must be copied … SurfaceView is recommended as a more general solution"; SurfaceView overlays cost a full alpha-blended composite when the surface changes |
| A17 | https://developer.android.com/reference/android/view/Choreographer | [OFF] read: vsync timing pulses; `postFrameCallback` for rendering synchronised with the display |
| C6 | https://github.com/Indukto/sony-liveview-usb (README) | [COMM] read: Android prototype, a6300 USB PC Remote; **1024×680 JPEG, 105–132 KB; USB transfers 2–8 ms; camera-paced pull "typically lands in the 10–15 fps range"; Imaging Edge ~10 fps (~100 ms cycle with host-side sleeps); ~85–90 ms camera floor**; Imaging Edge sequence: SDIO connect phases, 0x9202 param 0xC8, ten 0x9209 readiness polls, then repeated **GetObjectInfo + GetObject(0xFFFFC002)**; claims Monitor+'s 30 fps comes from an undocumented "SDIO monitoring push stream" (`SDIO_Start`, `deliveryId`, codecs H264/MJPEG/JPEG up to `FrameRate_30_00`, AES ciphers), **inferred from strings in the Monitor+ binary** |
| C7 | https://github.com/otonielpv/SonyLiveMonitor (README) | [COMM] read: Android/iOS monitor via **Camera Remote API Wi-Fi** on a6000: "Validated on a real a6000: ~25 fps, ~5 ms frame age"; keeps only the newest frame; raw socket with `TCP_NODELAY`; optional HDMI → UVC capture path on Android OTG |
| C8 | Stack Overflow (mirror) Q&A on Remote API live-view size (https://kiwix.lema.org/stackoverflow.com_en_all_2023-11/questions/49410397/…, …/39963228/…, …/36486723/…) | [SNIP]: size "varies depending on the camera models, and some camera models change the liveview quality instead of making the size larger"; not all listed cameras honour it; an A7R user saw no gain with "M" |
| C9 | Monitor+ store listings (App Store id1554619768, Google Play `com.uhi.monitorplusflutter.gstore`), monitorplus.cc FAQ | [SNIP] only (pages unreachable from this environment): seller HON IN UN, "not affiliated with Sony"; **Android and iOS versions exist**; Wi-Fi list includes a7R V/IV, a9 III/II, a7C/C II/CR, a7S III, a1, FX3, **FX30**, ZV-1, ZV-E10, a7 IV; wired also a7 III, a7R III, a6100/6300/6400/6500/6600; one review: "15 fps" for video "useless"; one review: a6700 + S24 Ultra USB-C preview "occasionally freezes for several seconds" |
| C10 | https://sourceforge.net/p/gphoto/support-requests/153 | [SNIP]: libgphoto2 user, A7S, preview pulled at roughly 10 Hz |
| M1 | [../research/LIVE_VIEW_BENCHMARK_OUTPUT.txt](../research/LIVE_VIEW_BENCHMARK_OUTPUT.txt) | [MEAS] SCAI PTP loop vs simulated camera (E1–E7) |
| M2 | [../research/LIVE_VIEW_PATHS_BENCHMARK_OUTPUT.txt](../research/LIVE_VIEW_PATHS_BENCHMARK_OUTPUT.txt) | [MEAS] pipeline, USB transport, Remote API parser |

Unreachable this session: monitorplus.cc, play.google.com, apps.apple.com, developer.sony.com (DNS/blocked).
