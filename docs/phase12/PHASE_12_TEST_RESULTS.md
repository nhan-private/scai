# Phase 12 — Test results

Final build: `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks` — **BUILD SUCCESSFUL** (15 m 23 s).

| | Phase 11 | Phase 12 |
|---|---|---|
| Unit / Robolectric tests | 445 (444 passed, 1 skipped) | **465: 464 passed, 0 failed, 1 skipped** |
| Skipped | Manual simulator tool | Same test, same reason |

**Hardware: NOT VERIFIED.** No phone and no camera. Nothing below was tested with files from a real Sony camera.

## New tests (20)

| Brief test area | Test | Result |
|---|---|---|
| Media library | `MediaQueryTest.collections` (all 9 collections, including Recent by added date and "From camera" by transfer record) | Pass |
| Search & filter | `filtersCombineWithAndValuesWithinAGroupWithOr`, `dateRangeIsHalfOpen`, `resolutionAndSizeBucketBoundaries` | Pass |
| Sort / organise | `sortsAreDeterministic`, `groupingKeepsTheSortOrder`, `modelListPutsUnknownLast` | Pass |
| Camera list | `cameraCardListUsesTheSameRules` | Pass |
| Formats | `formatsComeFromTheExtensionThenTheMimeType` (JPG, HIF/HEIC, ARW, MTS, MXF, MIME fallback) | Pass |
| File management | `fileNameValidation` (illegal characters, dot-prefix, `.part`, length) | Pass |
| Metadata | `metadataFormatting` (codec names, EV) and `LibraryRepositoryTest.metadataIsLabelledByWhereItCameFrom` (real EXIF, sources, no guessed rows) | Pass |
| Large library | `largeLibraryBenchmark` (50,000 rows; time and heap per row) | Pass |
| Incomplete files | `LibraryRepositoryTest.incompleteAndHiddenFilesAreNeverListed` | Pass |
| Rename | `renameKeepsBytesMetadataFavouritesAndTransferRecord` (SHA-256 unchanged, EXIF kept, refuses to overwrite, favourite and record follow) | Pass |
| Delete | `deleteRemovesOnlyTheChosenPhoneFiles` | Pass |
| Cache / storage | `clearCacheNeverTouchesMediaOrRunningTransfers`, `lowSpaceThreshold` | Pass |
| UI (EN + VI) | `LibraryUiTest.libraryEnglish`, `libraryVietnamese`: real app, list/grid, grouping, filter sheet, storage panel, delete confirmation; `.part` never shown; nothing deleted before confirming | Pass |

Screenshots (`benchmarks/phase12_library_*_{en,vi}.png`) were reviewed. That review found and fixed:
- the filter sheet's Done/Reset buttons scrolled out of view (now a fixed footer, also in the storage panel);
- a false "storage low" warning when Android reports no totals;
- date headers in English while the app is set to Vietnamese.

## Regression
- All 445 earlier tests still pass, including Phase 08 transfer, persistence and interrupted-transfer recovery (`MediaPersistenceTest`, `TransferManagerTest`, `StorageSpaceTest`) and the full-app screenshot test.
- `TranslationFormatTest` passes with the 96 new Vietnamese strings (format specifiers match).
- Live-view engine benchmark: no change beyond normal variation (see the performance report).

## Not testable here
| Area | Why | Status |
|---|---|---|
| HEIF / ARW / video decode, thumbnails, playback | Robolectric cannot decode HEIF or MP4; Android's thumbnail loader is not available | NOT VERIFIED |
| Gallery (MediaStore) rename / delete consent dialogs | Needs a device | NOT VERIFIED |
| Video metadata (codec, fps) | No MP4 can be created here | NOT VERIFIED |
| Gestures (zoom, pan, rotate), LUT before/after in the viewer | Not exercised by tests | Compiled, NOT VERIFIED |
