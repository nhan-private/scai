# Phase 17 — Autonomous decision log

| # | Question | Decision | Reasoning | Implemented | Verification | Risk |
|---|---|---|---|---|---|---|
| D1 | Phase 16 not explicitly approved | Proceed: the user wrote "tự hoàn thành giúp tôi đi kh sao đâu" after receiving both briefs | user instruction | n/a | n/a | — |
| D2 | What counts as "IMPLEMENTED AND VERIFIED" | Only physical-hardware evidence; nothing qualifies | brief: never confuse software and hardware evidence | matrix | — | — |
| D3 | Translate camera menu names? | Keep them in English inside Vietnamese text | the camera shows English menu labels when set to English; mixed labels would mismatch | yes | test | a user with the camera menu in Vietnamese sees different labels |
| D4 | Double-LUT preview on UVC: keep an untouched copy per frame, or fall back to the chart? | Fall back to the chart | a copy per frame costs a full-frame allocation on every frame for a rarely-open dialog | yes | test | preview shows the chart instead of the live scene in that one case |
| D5 | Data extraction: exclude everything or allow settings? | Exclude everything | settings contain the last camera address, and transfer history holds file names; nothing needs to move | yes | test | user re-enters settings on a new phone |
| D6 | Cross-module test with a real LUT selection path | Select through settings (MonitoringController), not `LutStore.select` directly | first attempt with the direct call was reverted by the controller, so the test now follows the real UI path | yes | test | — |
| D7 | Ignored LUT dialog UI test (P15-K8) | Keep ignored | environment-caused; unchanged by Phase 17 | — | — | dialog UI not automated |
| D8 | GPU path / Picture Profile names / Cine EI | Not attempted | need hardware or undocumented protocol data | — | — | listed in remaining issues |
| D9 | Version | 0.6.4-beta (12), same key | user-visible changes | yes | build | — |
