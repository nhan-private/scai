# SCAI live-view architecture proposal

Labels/sources: [README.md](README.md). Proposal only; implementation needs approval.

## 1. The problem, stated with evidence

* SCAI shows ~4 fps on several Sony bodies (your report; not measured by us).
* Third parties observe **10–15 fps** with the same PTP pull mechanism on an a6300 and ~10 fps from Sony's
  own Imaging Edge [COMM C6], ~10 Hz on an A7S [SNIP C10]. So **SCAI is probably below what the pull protocol
  itself allows** [HYP]; Monitor+'s smoother view may come partly from doing the pull better and partly
  from an undocumented push stream [COMM C6, HYP].
* SCAI's loop has measured mechanisms that cap a camera at 4 or 16 fps (fixed retries) and lose 5–40 %
  to lock contention [MEAS M1]. Whether real bodies trigger them is what the per-camera reports show.

## 2. Alternatives

### A. Improve the existing PC Remote implementation
Fix the loop in place: adaptive retries and pacing, Imaging Edge-style request sequence as a probe,
priority over polls, buffer pooling, analysis decoupled.

### B. Modular multi-protocol live-view engine
Sources (PTP pull, Remote API push, UVC) behind one intake/decode/display/analysis engine; per-connection
`LiveViewProfile`; session arbiter; telemetry classifier. Contains A as its PTP source.

### C. HDMI → UVC capture as an optional high-performance path
Picture from an HDMI capture dongle (Camera2 EXTERNAL), control over Wi-Fi (or USB where the phone can
host both), as Sony's own Monitor & Control recommends [OFF S5].

## 3. Comparison

| Criterion | A. Improve PC Remote | B. Modular engine | C. HDMI → UVC (+ separate control) |
|---|---|---|---|
| **Performance potential** | Up to the camera's pull rate: ~10–15 fps on bodies like the a6300 [COMM C6]; newer bodies unknown | Same as A on PTP; ~25 fps Remote API bodies [COMM C7]; plus C when present | Capture-device rate (1080p 25–60 typical for such devices [EST, not researched]); Android Camera2 EXTERNAL "not designed for … high-speed streaming" [OFF A9] |
| **Latency** | One request round trip + camera time per frame | Same; push sources lower | Capture + Camera2 pipeline; unmeasured |
| **Compatibility (cameras)** | All PC Remote / Creators' bodies over USB | All three generations, each on its best path | Any body with HDMI out; independent of protocol |
| **Compatibility (phones)** | Any USB-host phone | Same | **Only phones whose maker enabled Camera2 EXTERNAL** [OFF A9]; unknown per phone; user-space UVC is a research project |
| **Control features kept** | All | All | Control only via Wi-Fi (Remote API or PTP-IP; PTP-IP with Access Authen. needs SSH, not built) or a USB hub (untested); USB Streaming instead of HDMI would remove control entirely [OFF V11/V19] |
| **Complexity** | Low–medium (1 file mostly) | Medium–high (refactor beneath `CameraSession`) | Medium (UI guidance, dual connection), hardware purchase by user |
| **Stability risk** | Low; testable on simulator | Medium; regressions guarded by existing 256 tests | Depends on dongle/phone/OTG power |
| **Hardware needs** | Cable | Cable / Wi-Fi | Capture dongle + HDMI cable (+ Wi-Fi control) |
| **Evidence it works** | C6 (a6300) | C6, C7 | C7 (Android OTG HDMI path), S5 (Sony's own app) |

## 4. Recommendation

**B, built incrementally, starting with A's fixes as its first phase, with C as an optional path.**

1. **First, A inside B's structure** (highest value per effort): adaptive scheduler (E1), request-sequence
   probe (E2), session arbiter (E3), pooled buffers (E5), decoupled analysis (E7), telemetry classifier (E11).
   These address every SCAI-side mechanism found and are testable without hardware.
2. **Then the profile layer** (E12): per-connection measurement driving per-camera behaviour; verified
   overrides only from real exports.
3. **C as an option, not a replacement:** keep and harden the existing UVC source; add a guided
   "HDMI capture + Wi-Fi control" mode and an honest compatibility check of the phone's Camera2 EXTERNAL
   support. It is the only documented route to a smooth high-rate picture on Creators'-era bodies [OFF S3d/S5].
4. **Not recommended now:** the undocumented SDIO monitoring stream (no documentation; licence; possible
   encryption) [HYP C6]; porting the Remote SDK to Android (not supported) [OFF S1].

Why this order meets your priorities: (1) smooth live view: removes SCAI's own ceilings first, then offers
HDMI for the highest rates; (2) compatibility: every generation keeps its best documented path; (3) latency:
newest-frame-wins everywhere, vsync-aligned display; (4) stable connections: arbiter and adaptive retries remove
starvation and fixed waits; (5) resources: pooled buffers, no busy loop; (6) control features: unchanged, still
on the same session.

## 5. What we will not claim

* No 25–30 fps target for PTP pull on any body: no official rate exists and third-party pull rates are
  10–15 fps [COMM C6]. 25 fps is a third-party result for Remote API on an a6000 only [COMM C7].
* No claim that SCAI will match Monitor+ until both are measured side by side with the method in
  [LIVE_VIEW_PERFORMANCE_TARGETS.md](LIVE_VIEW_PERFORMANCE_TARGETS.md).
