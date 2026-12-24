# Phase 05 → Phase 06 handoff

**Phase 06 has not been started.** It waits for the user's explicit approval.

## State at the end of Phase 05

- **Branch** `claude/admiring-franklin-822ujj`: Phase 05 commits `7bc5eb2`, `93c944e`, `79b2050`, `6445bfb`, plus the report commit.
- **Build:** debug and signed release build; 303 tests (1 skipped by design), lint unchanged.
- **Hardware:** NOT VERIFIED for every camera feature.

## What Phase 06 can build on

| Foundation | Use in Phase 06 |
|---|---|
| `LiveViewMetrics.retryWait`, `LiveViewCounters`, `RollingStats` | Before/after measurement for WP1. Acceptance T-LV-1/2 compare presented fps with the simulated camera rate |
| `TelemetrySnapshot` export v2 + `LimitingStageClassifier` | The hardware export for H3. One FX30 export over USB shows `loop.not_ok`, `loop.retry_wait_share` and the verdict, which tests hypothesis R1 (fixed back-off) directly |
| `CameraProfile` | Where WP1 will hold the learned `LiveViewProfile` (frame period, reply classes) |
| `AdapterDescriptors` / `AdapterSelector` | Adapter choice and command inventory; update the descriptor when an adapter's command set changes (the test enforces PTP codes) |
| `CompatibilityRegistry` + `HardwareResult` | The first hardware result is entered here with its evidence file under `docs/evidence/` |
| Structured events (`connection.*`) | Extend to `liveview.*` and `transfer.*` events |

## Recommended Phase 06 scope (proposal, needs approval)

1. **WP1: adaptive PTP pull scheduler and reply classifier.**
   - Replace the fixed 60/250 ms back-off with a schedule learned from replies.
   - Count reply classes (FRAME_NEW, BUSY, NOT_READY, NO_JPEG, ERROR).
   - Acceptance T-LV-1..3 on the simulator. No fps promise for hardware.
2. **Hardware session with the user (when possible): H1, H2, H3.**
   - Connect over USB, read the link speed, run live view for 5 minutes, export diagnostics.
   - This is the first evidence for any "verified" state.
3. Small corrections from the known issues: K-1 (2013–2018 text), K-7 (reconnect kind), K-8 (comment).

Not proposed for Phase 06 without hardware data: WP3 arbiter tuning, D3 property-refresh cadence, D4 quality property, D6 request sequence.

## User decisions still open

| ID | Decision | Default |
|---|---|---|
| D14 | Keep a copy of the release keystore, or accept regenerating it | Not kept; it exists only in this session's scratchpad |
| D5 | Wi-Fi with Access Authentication (SSH) | Not supported; "turn off + pair" explained |
| D12 | Apply for Sony Camera Remote Command/SDK materials | Not applied |
| D13 | Split into Gradle modules | Not now |
| Phase 06 | Approve the scope above, change it, or stop | **Waiting** |

## How to verify Phase 05 yourself

1. Build: `./gradlew assembleDebug testDebugUnitTest lintDebug`.
2. Install the debug APK and connect the FX30 over USB in Remote Shooting mode.
3. Open Settings → Diagnostics → Export, and run live view for at least 2 minutes first.
4. The export contains `--- camera profile ---` and `--- scai telemetry v2 ---`. Send it back. It is the first hardware evidence for this code.
