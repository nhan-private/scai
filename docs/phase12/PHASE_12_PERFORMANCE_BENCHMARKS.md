# Phase 12 — Performance benchmarks

All numbers come from the **build machine** (4-core amd64, JVM/Robolectric). **None comes from a phone or a camera.** A phone is typically several times slower per core, so treat these as relative indicators, not phone timings.

## 1. Large-library query (new) — `MediaQueryTest.largeLibraryBenchmark`

50,000 synthetic metadata rows (test only; the real library is built from Android storage). Each figure is the median of 7 runs after 3 warm-ups. Raw output: `benchmarks/scai-library-query.txt`.

| Query | Results | Median | Max |
|---|---|---|---|
| All · newest first | 50,000 | 7.7 ms | 10.9 ms |
| Photos · name | 37,500 | 2.8 ms | 5.0 ms |
| Search "DSC1" · largest first | 10,000 | 3.5 ms | 3.8 ms |
| FX30 + 4K-and-up + last 30 days · by type | 2,124 | 5.4 ms | 5.6 ms |
| Favourites · oldest | 1,000 | 2.4 ms | 5.9 ms |
| Group by date (365 sections) | — | 24.3 ms | single run |

**Memory:** about **264 bytes per metadata row** retained, including the `Uri` (measured with heap deltas, so approximate). 50,000 files ≈ 13 MB. Only metadata is held; bitmaps live only in the bounded thumbnail cache.

**Fix made because of this benchmark:** grouping by date first formatted a date string for every file (66 ms for 50,000 rows). It now buckets by day number and formats one title per section (13–24 ms across runs). The whole query also moved from the main thread to `Dispatchers.Default`, so even a slow phone does not freeze scrolling or typing while it runs. The previous result stays visible until the new one is ready.

Expectation for phones (estimate, **NOT measured**): at 3–5× slower, "All · newest" over 50,000 files would take roughly 25–55 ms. That runs on a background thread and does not block the UI.

## 2. Memory bounds

| Cache | Limit | Evidence |
|---|---|---|
| Phone thumbnails (LRU, bitmaps) | min(48 MB, heap/8) | `LibraryRepositoryTest`: limit ≤ 48 MB; emptied by Clear cache |
| Camera-card thumbnails (LRU, JPEG bytes) | 8 MB | Unchanged from Phase 08 |
| Viewer | Current page + 1 on each side, ≤ 4096 px each | Code review; **not measured on a phone** |
| LUT before/after copy | ≤ 2048 px (≤ 16 MB) | Code review |
| Large files (transfer, export, share) | Streamed in 256 kB chunks; never loaded into RAM | Phase 08 (96 MB file test, +2.6 MB heap) |

The grid and list are lazy (`LazyVerticalGrid`). A thumbnail is requested only when its tile is composed. No full RAW or video is decoded for the list: RAW uses the embedded preview, video uses Android's thumbnail.

## 3. Live-view regression check

Live-view engine benchmark (Phase 06 harness, simulator, same machine). Raw output: `benchmarks/engine-after-phase12.txt`.

| Scenario | Phase 11 displayed fps / p95 | Phase 12 displayed fps / p95 |
|---|---|---|
| L1 instant camera | 173.4 / 5.0 ms | 172.6 / 3.8 ms |
| L2 33 ms blocking camera | 29.4 / 5.1 ms | 29.4 / 4.0 ms |
| L3 DeviceBusy when early | 28.8 / 4.7 ms | 28.8 / 4.2 ms |
| L5 66 ms frames | 14.6 / 4.5 ms | 14.6 / 4.1 ms |
| L8 property-table reads | 27.6 / 5.1 ms | 28.2 / 4.5 ms |
| L9 property events every 100 ms | 23.0 / 5.2 ms | 23.2 / 4.1 ms |
| L10 all tools + scopes, 33 ms camera | 29.4 / 11.7 ms | 29.4 / 11.5 ms |
| L11 instant camera, all tools (stress) | 141.4 / 13.3 ms (19% dropped) | 137.4 / 13.7 ms (21% dropped) |

Phase 12 did not touch the live-view path. All differences are within the run-to-run variation recorded in earlier phases.

## 4. Not measured (needs a phone)
- Thumbnail decode time for JPEG, HEIF, ARW preview and video.
- Scrolling smoothness with 10,000+ real files.
- Viewer memory with 24–26 MP FX30 images.
- MediaStore query time on a large Gallery ("All on device").
