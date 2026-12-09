# Phase 06 root-cause analysis: the ~4 fps live view

**Status:**
- The cause is identified from the source code and reproduced with SCAI's real code against the scripted simulator [SIM].
- It is fixed in code.
- Whether this was the cause on the user's FX30 and other bodies is **NOT VERIFIED**: no camera was reachable from this environment.
- The hardware procedure that settles it is in [PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md](PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md).

Tags used below:
- **[SRC]** read from the source code;
- **[SIM]** measured by running SCAI's code against the scripted simulator on the host JVM;
- **[EST]** estimate or reasoning;
- **[NOT VERIFIED]** needs a physical camera or phone.

## 1. The symptom

- SCAI showed about 4 fps on several Sony bodies, not only the FX30 (user report).
- Monitor+ looked clearly smoother with the same kind of connection (user report).
- A cap at the *same* value on *different* models points at something in SCAI that does not depend on the model. A camera or link limit would be expected to differ between models and connections.

## 2. The cause [SRC]

Before Phase 06, the PTP live-view loop in `SonyPtpCamera.liveView()` (commit `63fc099`, lines 568–574) handled a reply without a frame like this:

```kotlin
val resp = r.getOrNull()
...
if (resp == null || !resp.ok) {
    failures++
    if (failures > 50 && r.isFailure) throw r.exceptionOrNull()!!
    val waitStart = System.nanoTime()
    delay(if (resp?.code == PtpRc.DeviceBusy) 60 else 250)
    liveViewMetrics.retryWait((System.nanoTime() - waitStart) / 1000)
    continue
}
```

**What happens:**
1. SCAI asks for a frame (`GetObject 0xFFFFC002`) right after it received the previous one.
2. If the camera has no new frame yet, it answers with a "not ready" response code.
3. For any code other than `DeviceBusy` (0x2019), SCAI waits a fixed **250 ms**.
4. After 250 ms the camera has a frame, SCAI gets it, asks again at once, gets "not ready" again, and waits 250 ms again.

**Result:** one frame per 250 ms plus two short transactions, which is **1000 / 250 = 4.0 fps at most**. This holds whatever the camera produces: 30, 60 or 25 fps all become 4 fps.

**Why it matches the symptom:**
- It does not depend on the model, the resolution or the link. Any body whose early reply is not exactly `DeviceBusy` hits it.
- Not-OK replies never ended the stream: the `throw` only fires for exceptions (`r.isFailure`), not for error *codes*. So the stream kept going at 4 fps with no visible error.
- The same loop with `DeviceBusy` waited 60 ms, which caps a 30 fps camera at about 16 fps. Bodies that answer `DeviceBusy` would look better, but still not smooth.

**Which code a real body sends is NOT VERIFIED.** The Sony PTP live-view protocol is not publicly documented. The new diagnostics count every reply class (`loop.reply.*`) and every not-OK code (`loop.not_ok`), so one export answers it.

## 3. Evidence [SIM]

The benchmark runs SCAI's real `SonyPtpCamera` → `PtpSession` → `PtpIpTransport` → `MonitorPipeline` code, with real JPEG decoding, against a scripted camera. The camera's behaviour is an input; the numbers show how SCAI's code reacts to it.

| Scenario (camera behaviour given as input) | Before (`engine-0-baseline.txt`) | After (`engine-4-p65.txt`) |
|---|---|---|
| L4: new frame every 33 ms, early request → GeneralError 0x2002 | **4.0 fps** | 28.6 fps |
| L5: new frame every 66 ms, early request → 0x2002 | **4.0 fps** | 14.8 fps |
| L3: new frame every 33 ms, early request → DeviceBusy | 16.2 fps | 28.4 fps |
| L6: early request → previous frame again | 30.2 fps at 7,877 requests/s | 28.8 fps at 66 requests/s |
| L7: early request → OK without JPEG | 30.2 fps at 21,409 requests/s | 28.6 fps at 66 requests/s |
| L9: 33 ms camera + property event every 100 ms | 7.4 fps | 23.6 fps |

- The older E7 benchmark (`bottleneck-0-baseline.txt` → `bottleneck-3-final.txt`) shows the same: 0x2002 at 33 ms and at 66 ms both gave **4.0 fps** before, and 28.8 / 14.8 fps after.
- The before-column reproduces the reported 4.0 fps exactly with a camera that produces 15 or 30 frames per second.
- These are simulator results. They do not show what a real camera does.

## 4. Hypotheses ruled out from the source [SRC]

| Hypothesis | Finding |
|---|---|
| Nagle's algorithm delays small PTP/IP packets over Wi-Fi | `PtpIpTransport` sets `tcpNoDelay = true` on both the command and the event socket |
| USB reads are too small (old 16 KB `bulkTransfer` limit) | `UsbPtpTransport` reads in 512 KB chunks; minSdk 29 is above the API level where the 16 KB limit was lifted |
| JPEG decoding blocks the camera loop | Decoding runs in `MonitorPipeline` behind a one-slot mailbox; the camera loop never waits for it. L1 shows the loop running at 180 requests/s on this host |
| Compose redraws throttle the stream | The pipeline publishes one `StateFlow` value per frame; the measured display rate follows the received rate (L2–L10: drop 0–1 %) |
| The camera only sends 4 fps | Cannot be ruled out from code. It is the main hardware question. A 4 fps camera would show `CAMERA_BOUND` with `loop.frame_period_ms` ≈ 250 in the export |

## 5. Secondary defects found and fixed

These do not cause exactly 4 fps, but each costs smoothness or stability.

| ID | Defect [SRC] | Effect [SIM] | Fix |
|---|---|---|---|
| P6-B2 | Fixed 60 ms wait after `DeviceBusy` | 30 fps camera shown at 16 fps | Adaptive scheduler waits for the learned frame period, bounded |
| P6-B3 | Zero wait after a duplicate frame or an OK reply without JPEG | Busy loop: up to 21,409 requests/s and 176 % CPU; duplicates decoded again | Same scheduler; duplicates are detected and not decoded |
| P6-B4 | Every property-changed event caused a full property-table read inside the same lock as live view | Event storm cut live view to 7.4 fps | Property reads coalesced during live view; user actions bypass |
| P6-B5 | New receive array per frame; vectorscope allocated about 2.4 MB per analysed frame | 7.2 MB/s and 52 MB/s of garbage | Pooled receive buffers; allocation-free vectorscope |
| P6-B6 | Scopes computed before the frame was shown | L10 latency p50 12.7 ms | Scopes on their own worker, after the frame is shown |
| P6-B7 | Failure counter never reset | 5 dropouts over a long session ended live view for good | Counter resets after 10 good frames |
| P6-B8 | USB: when a camera ends a packet-aligned data phase without a zero-length packet, the RESPONSE container arrives in the same transfer. The old code dropped the bytes after the data, so the next read waited for the 3 s live-view timeout and then resynchronised | A 3 s freeze, about once every 512 frames on a USB 2.0 link if the body behaves this way (1 in 512 frame sizes is packet-aligned) [EST] | The excess bytes are kept and read as the response; counted as `responses merged into data transfers` in the link info |
| P6-B9 | USB: a stream of zero-length reads during the data phase was retried forever | Live view hung with one CPU core busy | Fails after 16 empty reads; normal recovery then runs |

**Whether a Sony body omits the zero-length packet (P6-B8) is NOT VERIFIED.** If it does, it would show as stutter (regular 3 s freezes), not as a steady 4 fps.

## 6. What the code cannot answer

| Question | Why code cannot answer it | Where the answer comes from |
|---|---|---|
| Which response code the FX30 sends to an early live-view request | Protocol behaviour of the body | Export: `loop.reply.*`, `loop.not_ok` |
| How many frames per second the FX30 produces over USB and Wi-Fi | Camera firmware | Export: `loop.frame_period_ms`, verdict |
| Negotiated USB speed with the user's cable and phone | Hardware | Export: `camera.link` (bulk-in packet size 512 B = USB 2.0 High Speed, 1024 B = SuperSpeed) |
| Live-view JPEG size and resolution on the FX30 | Camera firmware | Export: `loop.mean_object_bytes`, `loop.frame_size` |
| Decode, overlay and display time on the user's phone | Phone CPU and GPU | Export: `pipe.decode_ms`, `pipe.analysis_ms`, `pipe.arrival_to_display_ms` |
| How Monitor+ achieves its smoothness | Closed source; SCAI makes no claim about its internals | Side-by-side recording (procedure H14) |

## 7. Conclusion

- **Identified [SRC] and reproduced [SIM]:** a fixed 250 ms back-off after a not-ready reply. It caps live view at 4.0 fps on any body that answers not-ready with a code other than `DeviceBusy`, independent of model and link.
- **Fixed in code:** the adaptive scheduler replaces fixed waits with the learned frame period, bounded both ways.
- **NOT VERIFIED on hardware:** that this was the cause on the user's bodies. If live view is still slow after this change, the export now shows which stage limits it (camera, link, transaction lock, decode or display).
