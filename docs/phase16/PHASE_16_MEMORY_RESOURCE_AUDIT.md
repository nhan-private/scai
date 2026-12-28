# Phase 16 — Memory and resource lifecycle audit

Evidence: CODE review of each resource owner; TEST where noted. Device memory profiles: **NOT VERIFIED**.

| Resource | Owner | Bounded? | Released when | Evidence |
|---|---|---|---|---|
| Live-view JPEG buffers | `FrameBufferPool` (Phase 06) | yes, fixed pool | live view stop / session close | CODE, TEST pool tests |
| Decoded bitmaps | `MonitorPipeline` mailbox, `inBitmap` reuse | yes (latest-frame-wins, 1 pending) | pipeline stop | CODE, TEST `LongSessionSoakTest` (Phase 14: threads, open files and heap back to baseline after repeated sessions) |
| Analysis/overlay bitmaps | `FrameAnalyzer`, reused per size | yes | size change / stop | CODE, TEST (Phase 09: 0 new bitmaps at steady state) |
| LUT 3D tables | `LutStore` active LUT only in memory | yes (1 active, ≤ 65³) | LUT change | CODE |
| USB interface, endpoints | `UsbPtpTransport` | n/a | session close, detach broadcast | CODE |
| Sockets | `PtpIpTransport`, `RemoteApiClient` | n/a | session close; HTTP `disconnect()` in finally | CODE |
| Worker threads | live-view reader thread, pipeline executor | fixed | `stop()` joins | CODE, TEST `LongSessionSoakTest` (thread count back to baseline) |
| Coroutines | `AppGraph.scope` (SupervisorJob + exception handler) | n/a | process end; per-feature jobs cancelled on stop | CODE |
| Thumbnail cache (phone) | `LocalMediaRepository.thumbs` LRU min(48 MB, heap/8) | yes | LRU, "Clear cache", **memory pressure (new)** | CODE, TEST `MemoryTrimTest` |
| Thumbnail cache (card) | `MediaController.thumbCache` LRU 8 MB | yes | LRU, clear, camera change, **memory pressure (new)** | CODE, TEST |
| Transfer buffers | 256 KB buffered stream per transfer, one transfer at a time | yes | finally-close | CODE, TEST (Phase 08: 96 MB file, +2.6 MB heap) |
| Temp files | `.part`, MediaStore pending, `cache/transfer` | cleaned | success / failure / next start (`cleanupOrphans`) | CODE, TEST |

## P16-D6 — memory pressure (fixed)

`ScaiApplication.onTrimMemory` → `AppGraph.onTrimMemory(level)`: at `TRIM_MEMORY_UI_HIDDEN` or higher the two
thumbnail caches are emptied (re-created on demand). Lower foreground levels are ignored so scrolling stays
smooth. Live view, transfers, LUTs and files are never touched. TEST `MemoryTrimTest` (2 tests).

## Not done

- No GPU resources exist (GPU paths were deferred in Phases 09–14), so no texture lifecycle to audit.
- Heap dumps / LeakCanary on a phone: not possible here; recommended in the hardware session.
