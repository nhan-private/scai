# SCAI: Sony ecosystem and camera compatibility research (2026-12-01)

**Research only.** No application code, UI or architecture was changed. One incorrect sentence in
`docs/UI_DESIGN.md` was corrected (see the limitations report).

## Reports

| File | Contents |
|---|---|
| [SONY_OFFICIAL_DOCUMENTATION_INDEX.md](SONY_OFFICIAL_DOCUMENTATION_INDEX.md) | Every source: URL, read status, what it confirms, what could not be read |
| [SONY_CONNECTION_PROTOCOL_RESEARCH.md](SONY_CONNECTION_PROTOCOL_RESEARCH.md) | USB / Wi-Fi / Bluetooth modes, what each carries, FX30 ranking |
| [SONY_CAMERA_COMPATIBILITY_MATRIX.md](SONY_CAMERA_COMPATIBILITY_MATRIX.md) | Model matrix with Verified / Partially / Unsupported / Unknown |
| [SONY_LENS_ECOSYSTEM_COMPATIBILITY.md](SONY_LENS_ECOSYSTEM_COMPATIBILITY.md) | Body vs lens-via-body vs lens-only functions |
| [ANDROID_INTEGRATION_REQUIREMENTS.md](ANDROID_INTEGRATION_REQUIREMENTS.md) | USB, Wi-Fi, BLE, storage, background rules; APK size/ABI |
| [SCAI_CURRENT_COMPATIBILITY_GAP_ANALYSIS.md](SCAI_CURRENT_COMPATIBILITY_GAP_ANALYSIS.md) | 17 findings in the current code, FX30 hypotheses, what to collect |
| [RECOMMENDED_SCAI_ARCHITECTURE.md](RECOMMENDED_SCAI_ARCHITECTURE.md) | Targeted changes, SDK options, testing strategy |
| [RESEARCH_LIMITATIONS_AND_UNVERIFIED_FEATURES.md](RESEARCH_LIMITATIONS_AND_UNVERIFIED_FEATURES.md) | What could not be confirmed |
| [VALIDATION_REPORT.md](VALIDATION_REPORT.md) | **Post-research validation**: every key claim re-fetched; corrections; code claims re-checked |
| [PHASE1_DIAGNOSTICS.md](PHASE1_DIAGNOSTICS.md) | **Phase 1 done**: what the new diagnostics measure, how to read an FX30 report, findings F8/F9 |
| [CORRECTION_PLAN.md](CORRECTION_PLAN.md) | **Prioritised correction plan** with phases, acceptance criteria and hardware tests |

## What the research established

1. **Sony's official SDK has no Android build.** The Camera Remote SDK (v2.02.00) lists the
   ILME-FX30 and USB/wired LAN/Wi-Fi, but only for macOS, Windows 11 and Linux. Camera Remote
   Command (Sony's PTP command set, incl. PTP-IP) lists the FX30 too, but is "only available for
   corporate customers". Neither page mentions Android.
2. **USB modes are not interchangeable.** On the FX30: *Remote Shooting* = control; *MTP/MSC* =
   files; *USB Streaming* = video only, and while it runs the camera **disables playback, network
   functions and Bluetooth**; over USB 2.0 the stream is limited to 720p.
3. **High-quality picture and control cannot share one USB cable.** Sony's own Monitor & Control app
   pairs **HDMI→UVC video with Wi-Fi/USB control**, and says "For UVC output, remote control is not supported".
4. **Bluetooth is for pairing and a small remote.** No Sony page read says it carries live view,
   settings or images. The control protocol is unofficial (community-documented, tested on an α7 III).
5. **Wi-Fi remote control involves an authentication setting.** Only an unofficial description exists
   (SSH-based). SCAI has no authenticated Wi-Fi support; that is a capability gap, not a bug.
6. **SCAI has never talked to a real camera**, and its diagnostics **cannot currently explain the
   reported FX30 live-view slowness**: per-frame timings, frame size and pipeline counters are not
   recorded or exported (gap G17).

## Answers to the requested questions

* **Most reliable connection for the FX30:** USB-C cable with USB Connection Mode = **Remote
  Shooting**, for control, shutter, settings and originals (Sony says USB is more stable than Wi-Fi).
  This is the best-*documented* path, not a demonstrated one. For picture quality use **HDMI→UVC**
  (control over Wi-Fi) or **USB Streaming** (no control).
* **SDKs/APIs to use:** none of Sony's is available for Android today. Continue the PTP-based
  implementation, and in parallel **ask Sony** (via the application page named on the SDK page) for
  an Android build or the Command Reference for non-commercial use. Keep the legacy Wi-Fi API only
  for old bodies.
* **What can work where:** USB: control, live view (PTP) and file transfer in separate modes;
  Wi-Fi: control and live view (needs authentication handling), transfer; Bluetooth: pairing,
  shutter/record (unofficial); full video: USB Streaming/HDMI-UVC only.
* **Models to support first:** FX30 → FX3/FX3A/FX2 (same Sony lists and Monitor & Control group;
  inference) → α7 IV / ZV-E1 / α6700 (active in the libgphoto2 issue tracker) → models only in
  Sony's Command list. Everything beyond the FX30 is unverified.
* **Third-party lenses:** the camera is the only source of truth; never assume or name a lens;
  collect `GetLensInformation` data from real lenses first (lens report §5).
* **Parts of SCAI that need correction:** handshake generation handling (G1/G8), live-view transport
  and instrumentation (G3, G4, G17), model table honesty (G10), guided HDMI/UVC+Wi-Fi mode (G14),
  Bluetooth verification (G9). Details in the gap analysis §6.

## Prioritised roadmap (each step needs your approval)

| Priority | Step | Needs |
|---|---|---|
| **P0** | **Collect FX30 evidence** with the current build: firmware version, Diagnostics export (USB, Remote Shooting) after connecting, the failure message, phone/cable details (gap analysis §5). *No code change.* | You, the FX30 |
| **P0** | **Add read-only instrumentation** (live-view timings/sizes/counters, compatibility probe) so the next export can answer the live-view question | Approval; very low risk |
| **P1** | Protocol-generation-aware handshake and live-view transport changes, **driven by the trace** | P0 data |
| **P1** | Contact Sony about an Android SDK build / Command Reference (personal use) | You (an application under your name) |
| **P1** | Guided "HDMI→UVC + Wi-Fi control" monitoring mode | Device test with a capture device |
| **P2** | Evidence-based model table; lens-information display; Bluetooth verification | Probe data |
| **P3** | Authenticated Wi-Fi support | Sony's reference; legal review |

## Decisions for you

1. May I add the **read-only instrumentation** (diagnostics only, no behaviour change) so the FX30
   export can answer the live-view question?
2. Can you provide the **P0 FX30 evidence** (firmware, export, failure message, phone, cable)?
3. Do you want to apply to Sony for the SDK/Command materials, and should I prepare the text?
4. Do you want the blocked hosts (www.sony.net etc.) opened so the missing Creators' App and
   legacy-API pages can be read, or will you paste them?

**I have stopped here and will not change the connection architecture until you approve.**
