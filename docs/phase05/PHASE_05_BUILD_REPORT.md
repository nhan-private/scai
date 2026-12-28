# Phase 05 build report

| Item | Baseline | Phase 05 final |
|---|---|---|
| Command | `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --console=plain` | same |
| Result | BUILD SUCCESSFUL | BUILD SUCCESSFUL (9 min 3 s, cold daemon) |
| Release APK | 3,378,320 bytes | 3,411,088 bytes (+32,768) |
| Debug APK | – | 64,358,032 bytes |
| Release signing | certificate SHA-256 `e335aa96…76a7` | same certificate (`apksigner verify --print-certs`) |
| Lint | 0 errors / 51 warnings / 7 hints | 0 / 51 / 7 |
| Version | 0.5.2-beta (versionCode 7) | unchanged |
| Dependencies | AndroidX only, no native code | unchanged |

Notes:
- **No version bump.** Phase 05 is foundation work. Releasing it is a user decision; the version would be 0.6.0 per the Phase 04 roadmap.
- **Signing:**
  - The release build uses the existing keystore from the session scratchpad, through environment variables.
  - No key, password or keystore is in the repository or in these documents.
  - Decision **D14** (keystore custody) is still open. If the scratchpad is lost, in-place updates of installed builds are no longer possible.
- **Build environment:** the Linux container with the Android SDK in the scratchpad. The APK was **not** installed on a phone in Phase 05.
