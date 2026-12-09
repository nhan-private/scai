# Phase 06 FX30 hardware test procedure

**Purpose:** verify on a real Sony FX30 and a real phone what Phase 06 could only measure in the simulator.

**Status of every result below: NOT VERIFIED** until this procedure has been run and the results table (§9) filled in from real exports.

**What it answers:**
1. Was the fixed 250 ms back-off ([root cause](PHASE_06_ROOT_CAUSE_ANALYSIS.md)) the cause of ~4 fps on the FX30?
2. If live view is still slow, which stage limits it: camera, USB/Wi-Fi link, transaction lock, decode or display?
3. How does SCAI compare with Monitor+ under the same conditions?

Total time: about 60–75 minutes.

## 1. What you need

| Item | Notes |
|---|---|
| Sony FX30 | Note the firmware version (MENU → Setup → Setup Option → Version) |
| Battery | Charged, or a dummy-battery supply. Live view drains it |
| Memory card | In the camera (some bodies restrict remote shooting without one) |
| Lens | Any. Note which (focal length, AF/MF) |
| Android phone | The phone you normally use. Note model and Android version |
| USB-C cable | Ideally a USB 3 data cable, camera to phone directly, no hub. Note the cable |
| SCAI | The Phase 06 build (`0.5.2-beta`, built from this commit or later) |
| Monitor+ | Only for §7 |
| Second phone or camera that records slow motion (240 fps) | Only for §7 |
| A millisecond clock | Only for §7. A stopwatch app on a laptop or tablet screen |

**Keep constant for the whole session:** the same scene (something with motion and detail), lighting, camera settings and phone.

## 2. Camera setup (USB)

1. **Disconnect other devices from the camera.** Unpair or switch off Bluetooth and Creators' App on any phone. A smartphone connection on the camera can block computer control.
2. **USB Connection Mode = Remote Shooting** (on the FX30: [Live Stream (USB Streaming)], [Image Transfer (MSC)], [Image Transfer (MTP)] or [Remote Shooting]; choose Remote Shooting, not "Sel. When Connect").
3. Shooting mode: Movie, your usual project settings. **Write them down** (resolution, frame rate, codec, picture profile).
4. Turn off the camera's own auto power off if your settings use a short timer.
5. Phone: close other apps. Battery saver off. Screen brightness and refresh rate as you normally use them.

## 3. H1: connect

1. Plug the cable into the camera, then into the phone.
2. Open SCAI. Allow USB access when Android asks.
3. Open **Connect → USB** and connect.

**Record:**
- Did it connect on the first try? Any error text?
- **Connect → Info → Link** line, for example `bulk-in max packet 512 B → USB 2.0 High Speed`.

**If it fails:** **Connect → Info → Export diagnostics** and keep the export. Do not continue with live view.

## 4. H2: link speed

Read **Connect → Info → Link**:

| Shows | Meaning |
|---|---|
| `1024 B → USB 3.x SuperSpeed` | Best case |
| `512 B → USB 2.0 High Speed` | USB 2.0 link: either the cable, the phone port or the camera mode. Try another cable once and note the result |
| `64 B → USB 1.1 Full Speed` | Far too slow for live view. Change cable or port before continuing |

If the line also shows `responses merged into data transfers: N`, note N (see §6.3).

## 5. H3: live view, 5 minutes each

Run each run for **5 full minutes** without touching the phone, then export. Restart SCAI between runs (swipe it away and reopen) so the counters start fresh.

| Run | Tools on the Monitor screen | Export name |
|---|---|---|
| H3a | All monitoring tools **off** | `fx30-usb-tools-off.txt` |
| H3b | The tools you normally use **on** (for example zebra, peaking, false colour, histogram, waveform, vectorscope) | `fx30-usb-tools-on.txt` |

**Steps for each run:**
1. Connect (§3) and open the **Monitor** screen.
2. Set the tools for the run.
3. Point the camera at the scene. Leave it for 5 minutes. Optionally move the camera slowly for the last 30 s.
4. Go to **Connect → Info**. Write down the **Live view** line (`… fps shown · … fps received · W×H · decode … ms`).
5. Tap **Export diagnostics** and save the text (share it to Files, email or a note).

**Also note by eye:** does the picture look smooth, are there freezes, does it lag when you move the camera?

## 6. Reading the export

The export ends with a block between `--- scai telemetry v2 ---` and its end marker. One `key=value` per line. `na` means not measured.

### 6.1 The main question: was it the 4 fps back-off?

| Field | What it is |
|---|---|
| `loop.frames_per_s` | New frames per second the camera delivered to SCAI |
| `pipe.presented_fps` | Frames per second shown on screen |
| `loop.reply.frame_new` | Replies with a new frame |
| `loop.reply.not_ready` | Replies saying "no frame yet" (any not-OK code) |
| `loop.reply.busy` | Replies with `DeviceBusy` |
| `loop.reply.frame_dup` | Replies repeating the previous frame |
| `loop.reply.no_jpeg` | OK replies with no picture |
| `loop.not_ok` | Number of not-OK replies |
| `loop.frame_period_ms` | Interval between new frames that SCAI learned from the camera |
| `loop.retry_wait_share` | Share of time spent waiting after failed requests |

| Export shows | Meaning |
|---|---|
| `loop.reply.not_ready` (or `busy`) well above 0 **and** `loop.frames_per_s` well above 4 | The fixed back-off was the cause, and Phase 06 fixed it on this body |
| `loop.frames_per_s` ≈ 4 **and** `loop.frame_period_ms` ≈ 250 **and** verdict `CAMERA_BOUND` | The FX30 itself delivers about 4 new frames per second over this link with these settings. SCAI is waiting for the camera |
| `loop.frames_per_s` high but `pipe.presented_fps` much lower | The phone is the limit (see §6.2) |
| `loop.reply.not_ready` = 0 and `busy` = 0 | The camera never answered "not ready"; the old 250 ms path cannot have been the cause on this body |

### 6.2 If it is still slow: which stage?

`verdict=` names the limiting stage, and `verdict.reasons=` says why.

| Verdict | Meaning | Look at |
|---|---|---|
| `CAMERA_BOUND` | SCAI waits for the camera; most replies have no new frame | `loop.frame_period_ms`, `loop.empty_reply_share` |
| `TRANSFER_BOUND` | Most time is spent inside transfers | `camera.link`, `loop.request_p50_us`, `loop.mean_object_bytes` (bytes per frame ÷ request time ≈ link throughput) |
| `LOCK_BOUND` | Live view waits for other camera traffic | `loop.lock_wait_share`, `loop.property_read_share` |
| `RETRY_BOUND` | Waits after failures dominate | `loop.not_ok`, `loop.exceptions` |
| `DECODE_BOUND` | The phone cannot decode frames fast enough | `pipe.decode_ms`, `pipe.drop_ratio` |
| `DISPLAY_BOUND` | Frames are dropped after decoding | `pipe.analysis_ms`, `pipe.arrival_to_display_ms` |
| `UNCLASSIFIED` / `INSUFFICIENT_DATA` | No clear limit, or the run was too short | Run longer |

Also check:

| Field | Healthy value |
|---|---|
| `loop.receive_buffers_allocated` | Small (≤ 4) and not growing with run length |
| `pipe.bitmap_allocations` | Small and flat |
| `pipe.main_thread_frames` | 0 |
| `pipe.corrupt` | 0 |
| `loop.property_read_share` | Low (under ~0.1) |
| `loop.frame_size`, `loop.mean_object_bytes` | Note them: live-view resolution and JPEG size of the FX30 |

### 6.3 USB response merging (P6-B8)

If the **Link** line shows `responses merged into data transfers: N` with N > 0, the FX30 ends some data transfers without a zero-length packet. Before Phase 06 each of those caused a 3 s freeze. Note N and the run length.

### 6.4 Tools on vs off

Compare H3a and H3b:
- `pipe.presented_fps`: should be about the same. A large drop with tools on means the phone's overlay pass is the limit (known issue P6-K2; the GPU path is the planned fix).
- `pipe.arrival_to_display_ms`: the added delay from the tools on this phone.
- `pipe.analysis_ms`: time for the overlay pass on this phone.

## 7. H14: Monitor+ comparison (optional, 20 minutes)

**Rules:**
- Same phone, camera, cable, camera settings, scene and lighting for both apps.
- Record both apps in exactly the same way.
- Report only what is observed. This test makes no claim about how Monitor+ works internally.

**Setup:**
1. Put the millisecond clock where the FX30 sees it.
2. Place the phone so its screen and the real clock are both in view of the recording device.
3. Record at 240 fps (slow motion).

**Steps:**
1. SCAI, tools off: record 60 s.
2. Monitor+, comparable tools off: record 60 s.
3. Optional: repeat both with the same tools on.

**Count from the recordings** (frame-step in a video player):

| Measure | How |
|---|---|
| Unique frames per second | Over 10 s, count how many times the phone picture changes; divide by 10 |
| Frame-interval jitter | Note the gaps between picture changes; report the smallest, typical and largest |
| Freezes | Count gaps longer than 500 ms |
| Glass-to-glass latency | In one recording frame: real clock time minus the clock time shown on the phone. Take 10 samples; report the median |

## 8. Other checks

### H8: disconnection and recovery
1. During live view, unplug the cable for about 5 s, then plug it back in.
2. Note: does SCAI show the disconnection, does it reconnect, does live view resume without restarting the app?
3. Repeat 3 times. Then switch the camera off and on during live view once.
4. Export diagnostics at the end.

### H9: Wi-Fi variant
1. Disconnect USB. Set the camera up for Wi-Fi remote shooting (follow SCAI's **Connect → Wi-Fi** instructions).
2. Run H3a for 5 minutes over Wi-Fi and export (`fx30-wifi-tools-off.txt`).
3. Compare `loop.frames_per_s`, `loop.request_p50_us` and the verdict with USB.

### Camera-body settings delay (P6-K1)
During live view, change ISO on the camera body. Note roughly how long SCAI takes to show the new value (expected up to about 2 s). Then change ISO from SCAI and note that the camera follows at once.

## 9. Results template

Copy this table, fill it in, and keep the export files with it. Anything not filled in stays **NOT VERIFIED**.

| Item | Value | Status |
|---|---|---|
| Date | | NOT VERIFIED |
| FX30 firmware | | NOT VERIFIED |
| Camera settings (resolution, fps, codec, profile) | | NOT VERIFIED |
| Lens | | NOT VERIFIED |
| Phone model / Android version | | NOT VERIFIED |
| Cable | | NOT VERIFIED |
| SCAI build (version + commit) | | NOT VERIFIED |
| H1 connect: first try? errors? | | NOT VERIFIED |
| H2 link line | | NOT VERIFIED |
| H3a `loop.frames_per_s` / `pipe.presented_fps` | | NOT VERIFIED |
| H3a `loop.reply.*` counts | | NOT VERIFIED |
| H3a `loop.frame_period_ms` | | NOT VERIFIED |
| H3a `loop.frame_size` / `loop.mean_object_bytes` | | NOT VERIFIED |
| H3a verdict + reasons | | NOT VERIFIED |
| H3b `pipe.presented_fps` / `pipe.analysis_ms` / `pipe.arrival_to_display_ms` | | NOT VERIFIED |
| H3b verdict | | NOT VERIFIED |
| Merged responses N (if shown) | | NOT VERIFIED |
| Smoothness by eye (H3a / H3b) | | NOT VERIFIED |
| H8 recovery (3 unplugs, 1 power cycle) | | NOT VERIFIED |
| H9 Wi-Fi `loop.frames_per_s` / verdict | | NOT VERIFIED |
| H14 SCAI: unique fps / freezes / median latency | | NOT VERIFIED |
| H14 Monitor+: unique fps / freezes / median latency | | NOT VERIFIED |
| Body-settings delay (ISO on body → SCAI) | | NOT VERIFIED |

**Send back:** the filled table and the export files. Those decide the Phase 07 scope (handoff §3).
