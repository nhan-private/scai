# Live-view performance targets

Labels/sources: [README.md](README.md). A target is only as strong as its evidence; each says which.

## 1. Targets per path

| Path | Current SCAI | Target after Phase L1–L2 | Evidence for the target | Not promised |
|---|---|---|---|---|
| USB PTP pull, PC Remote-era bodies (a6300-class) | ~4 fps (your report) | **≥ 90 % of the camera's own pull rate**; for a6300-class that is ~9–13 fps | [COMM C6] 10–15 fps, ~85–90 ms floor; [MEAS M1] SCAI overhead ~0.7 ms when not retrying | 25–30 fps |
| USB PTP pull, Creators'-era bodies (FX30, a7 IV…) | ~4 fps (your report) | ≥ 90 % of the camera's measured pull rate; the absolute number is **unknown** until a report exists | None for these bodies | Any absolute fps |
| PTP-IP Wi-Fi | not usable with Access Authen. | – (needs SSH work first) | [OFF V6] | – |
| Remote API Wi-Fi (Remote API-era bodies) | not measured | ≥ 90 % of the camera's push rate (a6000 ~25 fps [COMM C7]) | [COMM C7]; [MEAS M2] parser adds no limit | – |
| USB Streaming (UVC), no control | untested | the selected format's rate if the phone supports Camera2 EXTERNAL: 1080p 29.97/59.94, 720p 29.97 on USB 2 | [OFF S3d] formats; [OFF A9] Android limits | that every phone supports it |
| HDMI → UVC + Wi-Fi control | untested | capture device's rate on supported phones | [OFF S5] route; device-dependent | a number before testing |

## 2. Quality targets (all paths)

| Metric | Target | Basis |
|---|---|---|
| SCAI overhead per frame (transport + scheduling) | < 2 ms | [MEAS M1/M2] 0.14–0.7 ms today |
| Lock wait during polls | < 5 % of the frame period | [MEAS M1 E4] up to 23 ms today |
| Requests per displayed frame | ≤ 1.5 (no busy loop) | [MEAS M1 E2] 13× today with an instant camera |
| Drops caused by the phone | < 5 % at default settings | [MEAS M2] host ceiling 137 fps; phone [EST] |
| Pipeline latency (arrival → published) | < 1 frame period | existing telemetry |
| Display pacing | one presented frame per vsync at most, newest only | [OFF A17] |
| Steady-state allocations | none > 1 KB per frame | design rule |

## 3. Monitor+ benchmark (black-box method)

Monitor+ is a third-party app (HON IN UN; Android and iOS; "not affiliated with Sony") [SNIP C9]. Nothing
about its internals is claimed here except what C6 inferred from strings in its binary, labelled [HYP].

**Observable comparison under identical conditions** (same phone, camera, firmware, cable/network, scene,
camera settings, battery state, room temperature):

1. Point the camera at a screen showing a running millisecond clock (a second phone/laptop).
2. Record the SCAI (then Monitor+) screen together with the reference clock using a second phone in
   slow-motion (240 fps) video for 30 s.
3. From the video count: **unique frames per second** (displayed fps), **frame-interval jitter** (s.d. of
   intervals), **glass-to-glass latency** (reference clock vs the clock shown in the live view),
   **freezes > 500 ms**.
4. For SCAI also export diagnostics (received fps, request time, reply codes) for the same run.
5. Repeat for each body and connection. Record results in a table: body, firmware, connection, phone, app,
   fps, jitter, latency, freezes.

This measures behaviour only and needs no knowledge of Monitor+'s implementation.

## 4. What would change the targets

* A per-camera report showing SCAI already at the camera's pull rate → PTP targets become "match" and the
  remaining gap to Monitor+ is a protocol difference ([HYP C6]) or display behaviour.
* Official documentation of a monitoring stream (Camera Remote Command or SDK) → a new path with its own target.
