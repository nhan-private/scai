# Phase 06 build report

| Item | Phase 05 final | Phase 06 first report (`a4e4667`) | Phase 06 after P6-5 |
|---|---|---|---|
| Command | `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --console=plain` | same | same, plus `--rerun-tasks` (nothing from cache) |
| Result | BUILD SUCCESSFUL | BUILD SUCCESSFUL (11 min 6 s, cold daemon) | **BUILD SUCCESSFUL** (10 min 3 s, 105 tasks executed) |
| Release APK | 3,411,088 bytes | 3,411,088 bytes (same size after R8 and alignment; contents differ) | 3,427,472 bytes |
| Debug APK | 64,358,032 bytes | 65,568,360 bytes | 64,281,649 bytes |
| Release signing | certificate SHA-256 `e335aa96…76a7` | same certificate (`apksigner verify --print-certs`) | same certificate |
| Lint | 0 errors / 51 warnings / 7 hints | 0 errors / 50 warnings / 7 hints | **0 errors / 50 warnings / 7 hints** |
| Unit / integration tests | 303 (1 skipped by design), 0 failures | 333 (1 skipped by design), 0 failures | **338** (1 skipped by design), 0 failures |
| Version | 0.5.2-beta (versionCode 7) | unchanged | unchanged |
| Dependencies | AndroidX only, no native code | unchanged: no dependency added | unchanged |

**Notes:**

- **P6-5 build:** run on the committed P6-5 code; only report text changed after it.

- **One edit after the first full build.** It was a comment-only change: the `STALL_MS` KDoc in `LiveViewController`, known issue K-8. After it, `compileDebugKotlin` was run again and succeeded. No code changed after the full build.

- **No version bump.**
  - Releasing Phase 06 is a user decision.
  - It would be 0.6.0 per the Phase 04 roadmap.

- **Signing:**
  - The release build used the existing keystore in the session scratchpad, through environment variables.
  - No key, password or keystore is in the repository or in these documents.
  - Decision **D14** (keystore custody) is still open. If the scratchpad is lost, builds installed from it can no longer be updated in place.

- **Build environment:**
  - The Linux container, with the Android SDK in the scratchpad.
  - The APK was **not** installed on a phone in Phase 06: no device reachable. On-device behaviour is **NOT VERIFIED**.
