# Phase 12 — Next-phase handoff

## 1. State at the end of Phase 12

- **Phase gate:** Phase 11 was not explicitly approved; the Phase 12 brief was treated as approval (same handling as Phases 07–11).
- **Done in software:**
  - library engine with collections, combined filters, sort, grouping, and grid and list views;
  - rename;
  - **delete confirmation** (defect fixed);
  - metadata labelled by source;
  - storage panel with a safe cache clear and a low-space warning;
  - camera list with search, filter, sort and per-file transfer state;
  - viewer rotate and LUT before/after.
- **Not done on hardware:** everything. No phone and no camera were available.
- **Not built (on purpose):**
  - a RAW decoder (large native dependency; the embedded preview is used);
  - Sony maker-note and XML-sidecar parsing (undocumented formats);
  - a second transfer system (Phase 08 reused).

## 2. Hardware test procedure (FX30 + Android phone, about 40 minutes)

Record each result as PASS / FAIL / NOT TESTED, together with the phone model and Android version.

**Library**
1. Capture JPEG, RAW+JPEG and HEIF on the FX30 and let SCAI transfer them.
   - In Library → On phone, check that the tiles appear only after the Transfers tab shows *Saved*.
   - Check the JPEG, RAW and HEIF chips and the "From camera" chip.
2. Thumbnails: do JPEG, HEIF and ARW all show a picture? Note any grey tile with its format.
3. Viewer:
   - open each format and zoom to 8×;
   - rotate a portrait shot;
   - turn on a LUT in Monitoring, then try LUT before / after in the viewer.
   - Report whether the HEIF opens and whether the ARW preview is sideways.
4. Info panel:
   - compare ISO, aperture, shutter, lens and focal length with the FX30's own playback info;
   - check that "Received from ILCE-FX30" appears under *From SCAI's transfer record*.
5. Video:
   - record 10 s each in XAVC S 4K 25p and XAVC HS 4K (H.265 10-bit);
   - import them from the card (MTP) and play both;
   - check codec, frame rate and duration in Info.

**Management**

6. Rename a photo, then confirm:
   - it is still a favourite;
   - "Received from" is still shown;
   - the Gallery app shows the new name.
7. Delete one photo on the phone:
   - the dialog must say the card is not affected;
   - check the file is still on the card (On camera tab).
8. Storage: note the free space, cache size and thumbnail memory, then Clear cache. Confirm that photos and any running transfer are unaffected.

**Camera list (MTP mode)**

9. Search "DSC", filter RAW, sort largest first.
10. Import 5 files. Watch Queued → % → Verifying → green phone icon on the tiles.
11. Close the app during a large video import, reopen it, and check that:
    - the transfer shows Failed (Interrupted) and Retry works;
    - no partial file appears in the library.

Then export diagnostics from Settings.

## 3. Decisions needed from you

1. Approve Phase 12, or list changes.
2. **P12-K3:** should "Clear" in Transfers keep the records of saved files (and only hide them), so that "From camera" and the camera filter survive? This changes Phase 08 behaviour.
3. Phase 08 **Option B** (a note explaining why live view pauses during large downloads) is still open.
4. Phase 13 scope. Candidates:
   - (a) the hardware session above, plus the FX30 code mapping from Phases 07/11;
   - (b) on-device performance profiling (live view fps, library with 10k+ files);
   - (c) whatever your Phase 13 brief specifies.

## 4. Pointers for the next phase

| Topic | Where |
|---|---|
| Library query engine | `core/media/MediaQuery.kt` |
| Metadata sources, rename, storage, cache | `core/media/LocalMediaRepository.kt` |
| URI-keyed history (models, rename) | `core/transfer/TransferDatabase.kt` (`savedModelsByUri`, `findByUri`, `renameUri`) |
| UI | `ui/screens/LibraryScreen.kt` |
| Tests | `core/media/MediaQueryTest.kt`, `core/media/LibraryRepositoryTest.kt`, `ui/LibraryUiTest.kt` |
| Benchmark output | `docs/phase12/benchmarks/scai-library-query.txt`, `engine-after-phase12.txt` |

Phase 12 stops here. Phase 13 has not been started.
