# Phase 12 — Media browser report

Scope: the Library tab's **On phone** and **On camera** lists. Phase 08's transfer system (`TransferManager`, `MediaWriter`, `TransferDatabase`) is reused unchanged; no second transfer path was added.

**Phase gate.** Phase 11 was not explicitly approved. As in earlier phases, receiving the Phase 12 brief is treated as approval. If that is wrong, Phase 12 can be reverted as one commit.

**Hardware status: NOT VERIFIED.** No phone and no camera were available. All results come from unit tests, Robolectric (Android on the JVM) and rendered screenshots on the build machine.

## 1. What was there before (Phase 08 audit)

| Area | Before Phase 12 | Gap against the brief |
|---|---|---|
| Collections | All, Photos (JPEG/HEIF only), RAW, Videos, Favourites | No JPEG, HEIF, Recently added or "From camera"; Photos left out RAW |
| Search / filter | File-name search only | No date, camera model, resolution or size filter; filters could not combine |
| Sort | Newest, oldest, name, size | No sort by type |
| Layout | Grid only | No list view, no grouping |
| Delete on phone | **Deleted immediately, no confirmation** (defect) | Brief §6 requires confirmation |
| Rename | Missing | Required |
| Camera list | Grid, import all, multi-select, confirmed delete from card | No search, filter or sort; no per-file transfer state |
| Storage | One caption line (free space) | No storage panel, no cache management |

## 2. What was built

### Library engine — `core/media/MediaQuery.kt` (new)
- Pure functions over the metadata list. No file is opened or decoded to filter, sort or group.
- **Collections:** All, Photos (JPEG, HEIF, PNG, TIFF **and RAW**), Videos, RAW, JPEG, HEIF, Recently added, Favourites, From camera.
  - "Recently added" uses the date the file was added to Android (`DATE_ADDED`), not the capture date. A photo shot last month and imported today counts as recent. For files in SCAI's private library and in a chosen folder, Android provides no separate "added" date, so the file's modification time is used.
  - "From camera" means SCAI has a **SAVED** transfer record for the file's exact URI. Files copied in some other way are never counted, even if their EXIF says Sony.
- **Filters:** name search (case-insensitive), date preset (any, today, last 7 days, last 30 days, this year), camera model, resolution bucket (4K and above / Full HD to below 4K / below Full HD / unknown) and size bucket (<10 MB / 10–100 MB / 100 MB–1 GB / ≥1 GB).
  - All filters combine with AND. Within one group (for example two camera models), any selected value matches (OR).
  - The camera model comes only from SCAI's transfer record. Anything else counts as "Unknown camera". SCAI does not open every file to read EXIF just to fill a filter.
- **Sort:** newest, oldest, name (case-insensitive), largest, file type. Ties are broken by name, so the order is stable.
- **Grouping:** none, by local calendar day (in the phone's time zone, daylight-saving aware), or by file type. Grouping keeps the sort order.
- The **camera list** (`runCard`) uses the same search, type and sort rules on the card listing.

### Library screen — `ui/screens/LibraryScreen.kt`
- The header has search, SCAI / All on device, Filters (with a count of active filters), Sort, Grid ⇄ List, Storage, the collection chips, albums, item count with size, a low-space warning and the grouping chips.
- **List view** shows one row per file: thumbnail, name, format, size, resolution, duration, date, and "From <camera>" when known.
- The query runs **off the main thread** (`Dispatchers.Default`). The previous result stays on screen until the new one is ready, so nothing flickers.
- **States:**
  - Loading: "Loading the library…"
  - Empty: "No photos or videos yet"
  - Nothing matches: "Nothing matches", with a hint to reset the filters
  - Error: errors go through the existing `ErrorReporter` toast
  - Transfer progress: the Transfers tab, plus badges on the camera list
- **Selection bar:** select all, favourite, **rename** (one file), add to album, share, export to folder, save to Gallery, **delete** (now confirmed).

### Delete confirmation (defect fixed)
- Delete from the selection bar or from the viewer now opens a dialog. It names the file (or the number of files) and the total size, and says that files on the camera's memory card are not affected.
- For Gallery files that SCAI did not create, Android's own confirmation still follows. The dialog warns about this.
- Deleting on the camera keeps its separate Phase 08 dialog, which counts how many of the files are **not** saved on the phone.

### Camera list ("On camera")
- New: search, sort and type chips (All, Photos, Videos, RAW, JPEG, HEIF), "N of M files" while filtering, and "Import shown" instead of "Import all".
- Each tile shows one state, taken from the latest card-import record for that file:

| Tile shows | Meaning | Source |
|---|---|---|
| Green phone icon | A verified copy exists on this phone | `TransferManager.wasSaved` (record SAVED **and** the copy still exists) |
| `42%` | Receiving | Transfer record RECEIVING |
| `Verifying` | Size/hash check running | VERIFYING |
| `Queued` | Waiting in the queue | QUEUED |
| Red warning | Last attempt failed | FAILED |
| Nothing | Only on the camera | — |

- "Saved on phone" is re-checked every time that file's transfer state changes, so it appears only after verification.

## 3. Incomplete files are never shown as complete

| Location | Rule | Where | Test |
|---|---|---|---|
| SCAI private library | Hidden `.name.part` files are written first and renamed only after verification; dot files are never listed | `MediaWriter`, `privateFiles()` | `LibraryRepositoryTest.incompleteAndHiddenFilesAreNeverListed`, `LibraryUiTest` (a `.part` file is never shown) |
| Chosen folder (SAF) | `*.part` excluded | `folderFiles()` | Phase 08 tests |
| Gallery (MediaStore) | Files are written with `IS_PENDING=1`; Android hides pending rows from queries by default | `MediaWriter` | Needs a device: **NOT VERIFIED** |
| Transfer temporary files | Live in `cacheDir/transfer`, never listed, and kept by "Clear cache" | `clearCaches()` | `LibraryRepositoryTest.clearCacheNeverTouchesMediaOrRunningTransfers` |

## 4. Interrupted transfers

No change from Phase 08. When the app starts, records left RECEIVING or VERIFYING are marked FAILED ("Interrupted (app was closed during transfer)") and are retryable. Partial files stay hidden. This is covered by the existing `MediaPersistenceTest` and `TransferManagerTest`, which still pass.

## 5. Files changed

| File | Change |
|---|---|
| `core/media/MediaQuery.kt` | **New**: formats, collections, filters, sort, grouping, camera-list query |
| `core/media/LocalMediaRepository.kt` | `addedMillis`, `cameraModel`; metadata with sources; `rename`; `storageReport`; `clearCaches`; name validation |
| `core/transfer/TransferDatabase.kt` | `savedModelsByUri`, `findByUri`, `renameUri` |
| `core/analysis/LutStore.kt` | `preview(…, intensity)` parameter (default 1, existing callers unchanged) |
| `domain/MediaController.kt` | `rename`, `storageReport`, `clearCaches` (also clears the card-thumbnail cache) |
| `ui/AppViewModel.kt` | Wrappers with toasts |
| `ui/screens/LibraryScreen.kt` | Everything above in the UI |
| `ui/Vi.kt` | 96 Vietnamese strings and 3 patterns |
| Tests | `core/media/MediaQueryTest.kt`, `core/media/LibraryRepositoryTest.kt`, `ui/LibraryUiTest.kt` (all new) |

The UI keeps the existing Liquid Glass components (`GlassChip`, `GlassSurface`, `GlassButton`, `StatusPill`). No new design element, dependency or permission was added. Screenshots are in `benchmarks/`.
