# Phase 17.5 — GPU and image processing report

## 1. Current state (checked in source)

- All monitoring tools run on the CPU in `core/analysis` and `core/live/MonitorPipeline.kt`:
  - zebra, false colour, peaking, histograms, waveform, parade, vectorscope;
  - LUT (trilinear 3D), S-Log3/HLG tone conversion, desqueeze, zoom, sharpening.
- Work is split into row bands across a helper thread (Phase 09/14).
- **Measured on the 4-core build host** (Phase 17, median of 5 runs; frames held at 30 fps in every scenario):
  - no tools: 2.0 ms per frame;
  - typical tool set: 12.1 ms per frame;
  - all tools + LUT: 15.1 ms per frame.
- Phone timing is NOT VERIFIED.

## 2. Research (A6, Khronos registry blocked)

- OpenGL ES 3.0 is on API 18+ "if the device manufacturer provides an implementation". The minimum here is
  API 29, so ES 3.0 is in practice universal, but implementations differ between GPU vendors.
- Compute shaders need ES 3.1 (API 21+) or Vulkan (API 24+).
- What suits the GPU:
  - a 3D LUT as a 3D texture with hardware trilinear filtering;
  - the tone curve and false colour as 1D lookups;
  - zebra and peaking as fragment shaders.
- What does not:
  - histograms, waveform and vectorscope are scatter or reduction work, so they need compute shaders, atomics
    and read-back;
  - a mid-range phone's CPU handles them at analysis resolution already.

## 3. Decision (D17.5-5): still not shipped, with a concrete plan

- **Reason:** shader code cannot run in this environment. There is no emulator (no `/dev/kvm`, no system
  image) and no phone. Untested GPU code is the one change here that can crash or render garbage on specific
  GPU drivers. The brief says "If GPU acceleration is unavailable on a particular device, retain a CPU
  fallback". Shipping GPU code with zero device runs would make the GPU path the untested default.
- The CPU path holds 30 fps with all tools on the build host. The GPU is worth it only if a phone measurement
  shows the CPU is the limit. Phase 14 telemetry (`proc ms`, thermal headroom) exports exactly that.

**Plan (ready to implement after one phone export shows processing above about 25 ms per frame):**
1. An ES 3.0 `GLSurfaceView`/`TextureView` renderer for the *display* path only:
   - camera JPEG decoded into a texture;
   - shader stages: LUT (3D texture), tone curve (1D), false colour (1D), zebra, peaking (Sobel), desqueeze,
     zoom, flip and rotate.
2. Scopes stay on the CPU, from the analysis-size frame, as now.
3. Off by default behind a setting ("GPU display processing (experimental)"). It falls back automatically to the
   CPU path on any GL error or shader compile failure, and logs that to diagnostics.
4. Acceptance: pixel parity with the CPU tools within ±2/255 on test patterns (rendered off-screen via FBO),
   and a phone A/B of processing time.

## 4. Image processing improved in Phase 17.5 (CPU, tested)

| Change | Why | Test |
|---|---|---|
| Log-aware false colour (S-Log3 / HLG signal) | ARRI method (R1) applied to Sony's S-Log3 curve. The old Rec.709 bands misplaced "+1 stop" by about 1.5 stops on S-Log3. | `LogFalseColorTest` (3) |
| ARW decoding | New capability (codec report) | `ArwDecoderTest` (8) |
| Rec.709 false colour | Unchanged (byte-identical table) | `LogFalseColorTest`, `MonitoringAccuracyTest` |

The new false-colour table is a 256-entry lookup, exactly like the old one, so per-pixel cost is unchanged.
