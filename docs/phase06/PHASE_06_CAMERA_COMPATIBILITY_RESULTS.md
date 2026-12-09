# Phase 06 camera compatibility results

**Summary:**
- **No camera was connected during Phase 06.**
- Every per-body live-view result below is **NOT VERIFIED**.
- Nothing in the app's compatibility registry was moved to a "verified" state. `CompatibilityRegistryTest` still asserts that each entry is either NOT VERIFIED or UNSUPPORTED.

What Phase 06 changes for each live-view path, and what is still to be measured:

## 1. Live-view paths and what changed

| Path | Bodies (from SCAI's registry, generation) | Phase 06 change | Expected effect [EST] | Hardware result |
|---|---|---|---|---|
| **USB PTP "PC Remote"** (`SonyPtpCamera` over USB) | Creators'-generation bodies (e.g. FX30, FX3, α7 IV, α6700, ZV-E1) and PC-Remote-generation bodies (e.g. α7 III, α6400, α9 II) | Adaptive scheduler, property coalescing, pooled receive, mailbox, present-before-analyse. P6-5 (USB only): a response merged into the data transfer is no longer lost (was a 3 s stall), and endless empty reads fail instead of spinning | If a body answers early live-view requests with a non-Busy code, the old fixed 250 ms back-off capped it at 4 fps; the scheduler removes that cap. If a body is instead limited by its own frame production or USB, fps will not change much | **NOT VERIFIED** |
| **Wi-Fi PTP/IP** (`SonyPtpCamera` over PTP/IP) | Same bodies when connected over Wi-Fi with Access Authentication off | Same code as USB: the scheduler is transport-independent | As above, plus Wi-Fi throughput limits | **NOT VERIFIED** |
| **Camera Remote API** (HTTP live-view stream) | Older bodies (e.g. α6000/6300/6500, α7 II family) | Mailbox, present-before-analyse, allocation-free scopes (the stream itself is pushed by the camera; no request scheduling). P6-5: pooled receive buffers and loop counters (`loop.*` with `loop.pushed_stream=true`); waiting for packets is classified as the camera's (or network's) pace | Less GC; frame rate set by the camera. The export now shows the packet wait and frame rate for these bodies too | **NOT VERIFIED** |
| **UVC "USB Streaming"** (Camera2 EXTERNAL) | Bodies with USB Streaming (e.g. FX30, FX3, α7S III, ZV-1) on phones that expose UVC cameras | Scopes moved to their worker; display uses the camera surface as before | Smoother scopes; video path unchanged | **NOT VERIFIED** |

## 2. Multi-camera design checks (code, not hardware)

| Requirement (brief §5) | Status [CODE / SIM] |
|---|---|
| Shared rendering/processing infrastructure | One `MonitorPipeline` for PTP, Remote API and UVC sources |
| Camera-specific protocol adapters | Unchanged from Phase 05 (`AdapterSelector` → `SonyPtpCamera` / `RemoteApiCamera` / UVC) |
| Model-specific capability detection | Unchanged (`SonyCapabilityDetector`, registry with evidence) |
| Different image formats and resolutions | Frame size read from each JPEG; buffers follow size changes mid-stream (T-LV-7) |
| Graceful handling of unsupported features | Unchanged: bodies without live view are `UNSUPPORTED` and not started (test) |
| No assumption that all Sony bodies behave alike | The scheduler learns each body's frame period and reply pattern at run time; no model-keyed timing. Simulated cameras with Busy, 0x2002, duplicate and no-JPEG early replies, 15 and 30 fps, all reach ≥ 90 % of their own rate (T-LV-1..3) |

## 3. What each body's first hardware export will show

Export v2 from the Diagnostics screen, after 5 minutes of live view (test H3). The full step-by-step procedure is [PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md](PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md).

| Field | Tells us |
|---|---|
| `loop.reply.frame_new` / elapsed, `loop.frame_period_ms` | The body's real frame production rate over this link |
| `loop.reply.not_ready`, `loop.reply.busy`, `loop.not_ok` | How the body answers early requests: confirms or rules out F1 as the cause of the old 4 fps |
| `loop.reply.frame_dup`, `loop.reply.no_jpeg` | Whether the body repeats frames or sends empty objects |
| `loop.retry_wait_share`, `loop.lock_wait_*`, `loop.property_read_share` | Where SCAI's loop spends its time |
| `loop.receive_buffers_allocated` | Pool reuse works on the phone (should stay ≤ 4) |
| Link line `responses merged into data transfers: N` (USB) | Whether the body omits zero-length packets (P6-B8) |
| Verdict (`LimitingStageClassifier`) | CAMERA_BOUND / TRANSFER_BOUND / DECODE_BOUND / … (an inference, labelled as such) |

## 4. Status per body

| Body | Live view after Phase 06 |
|---|---|
| FX30 (primary test body) | **NOT VERIFIED**: needs H1–H3 on the user's hardware |
| All other bodies in the registry | **NOT VERIFIED** |

**No frame rate is claimed for any body.** In particular, 25–30 fps is not promised: whether a body produces that many live-view frames over PC Remote is a camera property that only the hardware export can show.
