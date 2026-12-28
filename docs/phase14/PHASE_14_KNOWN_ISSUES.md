# Phase 14 — Known issues

Severity: Critical / High / Medium / Low. **No Critical issue is open.**

## New in Phase 14

| ID | Severity | Issue | Handling |
|---|---|---|---|
| P14-K1 | Medium | "Everything + LUT" (P9) is still near the limit on the 4-core host: it keeps 30 fps, but max 32.4 fps and latency p95 36.9 ms (was 25 fps max, 65.9 ms). On a phone it will very likely fall below 30 fps (EST, NOT VERIFIED) | Shown fps and drop ratio tell the user; GPU sharpening / LUT is the planned remedy (handoff) |
| P14-K2 | Low | The monitoring numbers in the Phase 09–13 reports were measured in the full build and are inflated (peaking 30.6 ms reported vs 9.1 ms alone), partly by build load and partly by the peaking JIT sensitivity fixed in D19 | Superseded by the Phase 14 tables; earlier reports left as written |
| P14-K8 | Low (unverified) | Whether ART on a phone showed the same peaking slowdown as HotSpot is unknown | The branch-free form is kept either way; phone timing in the hardware session |
| P14-K3 | Low | Host benchmark spread between runs is ±10–30 %; changes below about 10 % cannot be told apart | Interleaved medians of 5 for every claim; smaller differences are reported as noise |
| P14-K4 | Low (unverified) | `battery.current_ua` sign and units differ between phone makers; some report 0 | Exported raw and labelled; not used in any rate |
| P14-K5 | Low (unverified) | Thermal headroom needs Android 11+; some phones report no thermal status | Written `na` |
| P14-K6 | Low | The device health block covers the time since live view last started; stopping and restarting live view starts a new comparison | By design; the procedure asks for one continuous run |
| P14-K7 | Low | The full build runs the Phase 14 pipeline benchmark once (not 5 times), so its numbers in a build log are noisy | Use `SCAI_BENCH_REPEATS=5` for comparisons (the report did) |

## Carried over (still open)

| ID | Severity | Issue | Status after Phase 14 |
|---|---|---|---|
| K-HW | High (verification gap) | Nothing verified on a physical camera or phone | Unchanged; Phase 14 adds battery/thermal measurement to the plan |
| K-LV | High → pending verification | The user's ~4 fps | Unchanged; transport cost ruled out again (0.16 ms/frame) |
| P9/P10 CPU-only monitoring (P9-K1/K2, P10-K2/K4/K10, P6-K2) | Medium | Phone cost unknown | Host cost of the heaviest combinations reduced 14–22 %; GPU still deferred |
| P7-K1 / P11-K2 | Medium | Raw "Code 0x…" values for movie format, record setting, picture profile | Unchanged |
| P11-K1, P11-K3, P7-K2 (rest) | Medium | Cine EI / base ISO / gamma / S&Q, exposure lock, custom WB capture | Unchanged |
| P8-K1 | Medium | Live view pauses during a capture download over PTP | Unchanged (note shown) |
| P10-K1 / K3 | High / Medium (unverified) | S-Log in live view; full vs legal range | Unchanged |
| P12-K1 / K2 | Medium | Phone decoding of HEIF/RAW/video; maker-note fields | Unchanged |
| P13-K1 … K5 | Medium–Low | Focus magnifier unverified; magnifier state not read back; RAW preview orientation; pause pill wording; debug downgrade | Unchanged |
| P6-K1 / P11-K6 | Medium | Body-side changes take up to about 2 s to appear | Unchanged |
| P8-K5, P8-K10, P10-K8, K-1, K-6, K-7, K-9 | Low | See Phase 13 known issues | Unchanged |
| K-10 / D14 | **User** | Release keystore only in this session's scratchpad | Unchanged; user action |

## Resolved in Phase 14

None of the carried issues were closed: the remaining ones need hardware or a user decision. The Phase 13
note "phone cost of monitoring unknown" is narrowed by the corrected host baseline (P14-K2).
