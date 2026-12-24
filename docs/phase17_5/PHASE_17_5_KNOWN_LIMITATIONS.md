# Phase 17.5 — Known limitations

Severity follows the Phase 16/17 scale. Nothing here has been tested on a camera or phone.

| ID | Limitation | Severity | Type | Cause / evidence | Best available alternative |
|---|---|---|---|---|---|
| L1 | No result on real hardware; the ~4 fps FX30 report is still unexplained | High (release blocker) | Hardware | No camera or phone in this environment | Hardware plan steps 1 and 13 |
| L2 | S-Log, S-Cinetone, gamma, Cine EI, Base ISO, S&Q frame rate cannot be **set** from SCAI | Medium | Protocol | No public property codes (O1, S1); S3 needs an application | Set them on the camera; SCAI shows and grades the picture (S-Log3 → 709, LUT, log false colour) |
| L3 | Picture Profile, Recording setting, File format values show as "Code 0x…" | Medium | Protocol / hardware | No public value tables | Hardware plan step 10 names them |
| L4 | AEL is not offered | Low | Protocol | Toggle vs hold undocumented (D17.5-4) | Use the camera's AEL button; SCAI shows the AE-lock indicator |
| L5 | Sony "PTP 2" commands may stop working on some models from 2027 | Medium (future) | Protocol | Notice on S3 | Obtain S3 and move to the documented commands |
| L6 | MXF, ProRes, R3D, BRAW cannot be played | Low | Platform / licensing | Not in Android's supported formats (A1); FFmpeg route deferred (D17.5-6); BRAW SDK has no Android build (B1) | Listed in the library with a clear message; play on a computer |
| L7 | RAW decode is basic: uncompressed and cRAW ARW only; no colour calibration, no lens correction; output reduced to ≤ 3000 px on the long edge | Low | Missing implementation | No colour matrices or real sample files; LJ92 deferred (D17.5-12) | Embedded preview for other layouts, with a reason |
| L8 | GPU processing not implemented | Medium | Hardware | No device to test (D17.5-5) | CPU path; measure on your phone (step 13) |
| L9 | Live lens name not read | Low | Protocol | 0x9223 layout unknown (D17.5-13) | Lens from EXIF after transfer |
| L10 | Log false colour has no yellow/blue zones | Low | Documentation | Per-body clip point and noise floor not published by Sony | Red (clipped), pink, green, purple zones |
| L11 | AVCHD playback depends on the phone's H.264 decoder | Low | Platform | A1 lists Baseline/Main as required; AVCHD uses High | Step 12 checks it |
| L12 | HEIF 4:2:2 and XAVC HS (HEVC 10-bit 4:2:2) depend on the phone | Low | Platform | Optional in A1 | Decoder report in the export (step 2) |
| L13 | Signing key exists only in this cloud session | High (operational) | External | Phase 05 D14 | Copy it to your computer (handoff §4) |
| L14 | Several vendor sites could not be read (RED, Khronos, lens makers, pro.sony S-Log3 PDF) | Info | Network | Proxy/site refusals, recorded in the index | Cross-checked with open sources where possible |
