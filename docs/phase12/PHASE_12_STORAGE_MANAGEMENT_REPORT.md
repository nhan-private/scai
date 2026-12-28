# Phase 12 — Storage management report

**Hardware status: NOT VERIFIED.** Robolectric reports 0 bytes for device space, so the panel shows "Android did not report the free space." in the screenshots.

## Storage panel (Library → Storage)

| Item | Source |
|---|---|
| Free / total on the phone, with a bar | `StatFs` on the app's external files directory |
| Low-space warning | Free space below **1 GiB**, and only when Android reports a total (an unknown value is never shown as "low") |
| Library: file count and size | The current library list |
| By format | Count and bytes per format (JPEG, RAW, HEIF, MP4…) |
| Where the files are | Gallery / SCAI private library / chosen folder |
| Thumbnails in memory | Phone-library thumbnail LRU: used / limit. Limit = min(48 MB, 1/8 of the app heap) |
| Camera thumbnails in memory | Card-thumbnail LRU (8 MB limit) |
| Cache files | `cacheDir` **excluding** `cacheDir/transfer` |
| Transfer files in progress (kept) | `cacheDir/transfer` |

The same low-space warning also appears under the library header.

Phase 08 behaviour is unchanged: before each transfer, `TransferManager.storageShortfall` checks free space against the file size plus a reserve, and refuses with a clear message instead of filling the phone.

## Clear cache — what it removes and what it never touches

| Removed | Never touched |
|---|---|
| Phone thumbnail memory cache | Photos and videos (Gallery, private library, chosen folder) |
| Camera-card thumbnail memory cache | `cacheDir/transfer` (files of transfers that may be running) |
| Other files in `cacheDir` (temporary files SCAI or Android placed there) | LUTs (`filesDir`), presets, settings, favourites, albums, transfer history |

Test `LibraryRepositoryTest.clearCacheNeverTouchesMediaOrRunningTransfers`:
- 25 kB of cache files are removed;
- the 50 kB transfer file and the photo survive;
- the thumbnail memory drops to 0;
- the library still lists the photo afterwards.

## Save folder
The destination (Gallery album, SCAI private library or a chosen folder, optionally organised by date) is still chosen in Settings → Transfer (Phase 08). The storage panel reports by location rather than duplicating that setting.

## Android version notes
- MediaStore with scoped storage (API 29+). No broad storage permission is requested; "All on device" asks for READ_MEDIA_IMAGES/VIDEO (API 33+) or READ_EXTERNAL_STORAGE (API 29–32) only when tapped.
- Renaming or deleting Gallery files that SCAI did not create needs the user's consent on API 30+ (`createWriteRequest` / `createDeleteRequest`). On API 29, SCAI cannot rename another app's files and says so.
