# Phase 16 — Security audit report

SCAI 0.6.3-beta (versionCode 11). Date: 2026-12-15. Commit `7a33e48` (code).

**Evidence labels:** CODE = read in source; TEST = automated test in this repo; DOC = Android/Sony documentation;
HW = physical device. **No HW evidence exists for anything in this report.**

## 1. Scope

Android manifest and components, runtime permissions, network communication (PTP/IP, Remote API HTTP,
SSDP), storage (MediaStore, SAF, private files, FileProvider), logging and diagnostics export, temporary
files and caches, dependencies, release build configuration.

## 2. Findings

| ID | Severity | Finding | Status |
|---|---|---|---|
| P16-D1 | **High** | No network security config. With targetSdk 36 Android blocks cleartext HTTP by default (DOC: Android 9+ `cleartextTrafficPermitted=false`). The Sony Camera Remote API and SSDP description fetch are HTTP-only, so on a real phone every Remote API (older Wi-Fi model) connection would fail with "CLEARTEXT communication not permitted". Robolectric does not enforce the policy, so earlier simulator tests passed. | **Fixed** |
| P16-D2 | Medium | The reconnect loop could reconnect the previous camera after the user pressed Disconnect or connected a different camera during its backoff delay. | **Fixed** |
| P16-D3 | Low | The diagnostics export printed the camera serial number in full. Users share this file. | **Fixed** (masked to last 2 chars) |
| P16-D4 | Low | Remote API JSON replies and SSDP device descriptions were read without a size limit. A hostile device on the same LAN could exhaust memory. | **Fixed** (2 MB / 512 KB) |
| P16-D5 | Low | FileProvider exposed `cache` and `external-files` roots that SCAI never shares. | **Narrowed** (only `files/` kept, needed by stored URIs) |
| P16-D6 | Low (reliability) | No response to Android memory-pressure callbacks; thumbnail caches (up to 48 MB + 8 MB) were kept while backgrounded. | **Fixed** |
| P16-I1 | Informational | The USB permission PendingIntent is `FLAG_MUTABLE`. This is required: UsbManager fills in the device extra. It is explicit (package set), so it cannot be redirected. | Accepted |
| P16-I2 | Informational | No online vulnerability database is reachable from this build environment; dependency review is by version only (see §5). | Documented |
| P16-I3 | Informational | The crash file `last_crash.txt` contains a stack trace (exception messages can include file names). It stays in private storage and is only shown/exported by the user. | Accepted |

No Critical finding. The single High finding is fixed and covered by tests.

## 3. P16-D1 fix in detail (why this is not an "insecure workaround")

Android's network security config cannot scope cleartext to IP ranges (domain-config only accepts
host names). Options considered:

1. Keep cleartext blocked → the Remote API feature can never work on a phone. Rejected: the feature is
   part of the approved architecture and the cameras offer no HTTPS.
2. `base-config cleartextTrafficPermitted="true"` alone → would allow HTTP to anything. Rejected alone.
3. **Chosen:** (2) plus an enforced code guard. `core/net/LocalAddress.requireLocalHttp(url)` is called
   by `RemoteApiClient` (constructor and every request URL, including URLs returned by the camera) and by
   `Ssdp.fetch`. It accepts only IP literals in 10/8, 172.16/12, 192.168/16, 169.254/16, 127/8, IPv6
   loopback, link-local and ULA. Host names are refused **without DNS lookup** (no DNS-rebinding window).
   SCAI has no other HTTP client (CODE: `grep HttpURLConnection` → RemoteApiClient and Ssdp only).

Trust anchors stay "system" only (no user CAs), so this change does not weaken TLS anywhere.
TEST: `LocalAddressTest` (8 tests) checks local/non-local literals, that the client refuses an internet
base URL and an internet URL returned by the camera, bounded reads, and that the NSC does not trust user CAs.
Side effect: a manually typed Remote API address must be an IP address (camera Remote API addresses always are).

## 4. Checked and found correct

| Area | Result | Evidence |
|---|---|---|
| Backup | `allowBackup="false"` | CODE manifest |
| Exported components | Only `MainActivity` (launcher + `USB_DEVICE_ATTACHED` with Sony VID filter). Service and FileProvider are `exported=false`. No deep links. | CODE |
| Intent handling | USB attach intent is only used to read the `UsbDevice` extra; permission is still asked through UsbManager. | CODE |
| Broadcast receivers | Registered at runtime with `RECEIVER_NOT_EXPORTED`. | CODE |
| Wi-Fi credentials | The camera's Wi-Fi passphrase (from BLE handoff or QR) is never written to settings or logs; logs say only "Wi-Fi handoff available: true/false". | CODE |
| PTP trace | Records op codes, sizes, timings; never payloads. | CODE |
| Logging | All logs go through `ScaiLog`; no tokens/passphrases/serials logged. Release logcat still prints INFO+. | CODE |
| Temporary files | Transfers write to hidden `.part` files / MediaStore `IS_PENDING=1`; orphans older than the session are removed by `MediaWriter.cleanupOrphans`. | CODE, TEST (Phase 08) |
| Caches | Thumbnail caches bounded (LRU); "Clear cache" never touches user media, LUTs, presets or the transfer folder. | CODE, TEST (Phase 12) |
| Storage permissions | Scoped storage; `READ_MEDIA_*` only for browsing existing phone media; legacy read ≤ API 32. No `MANAGE_EXTERNAL_STORAGE`. | CODE |
| Release build | R8 minify + resource shrink on; release is not debuggable; signed with the same key. | CODE, build |

## 5. Dependencies

Runtime: Compose BOM, Material3, material-icons-extended 1.7.8, core-ktx 1.18.0, activity-compose 1.12.4,
lifecycle 2.9.4, documentfile 1.1.0, exifinterface 1.4.2, kotlinx-coroutines-android 1.10.2. All are
first-party AndroidX/JetBrains libraries; no network, analytics or native third-party code. Test-only:
JUnit 4.13.2, Robolectric 4.16, Roborazzi 1.50.0, org.json 20240303 (never packaged).
No vulnerability scan was possible offline (P16-I2); recommendation: run OWASP dependency-check or
GitHub Dependabot on the repository.

## 6. Remaining risks

- Cleartext to LAN devices remains possible by design (Remote API). Traffic on a shared/public Wi-Fi can be
  read by other LAN users. Cameras create their own access point, which limits exposure.
- PTP/IP and Remote API have no authentication of the camera; a device impersonating a camera on the LAN
  could feed images. This is a protocol property (DOC: Sony) and is shown as a limitation.
- Hardware behaviour (e.g. real phone NSC enforcement with a real camera) is **NOT VERIFIED**.
