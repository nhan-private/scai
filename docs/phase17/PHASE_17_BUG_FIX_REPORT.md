# Phase 17 — Bug fix report

| ID | Severity | Bug | Root cause | Fix | Test |
|---|---|---|---|---|---|
| P17-B1 | Medium | 12 user-facing messages appeared in English with Vietnamese selected (connection help, live view notices) | strings added in later phases without table entries; no automated check | entries added; "Live View" unified | `TranslationCoverageTest` (new) |
| P17-B2 | Low | Private app data could be copied by Android 12+ device-to-device transfer (`allowBackup=false` is ignored there) | manifest predates Android 12 rules | `data_extraction_rules.xml` excludes all domains for cloud backup and device transfer | `ManifestSecurityTest` (new) |
| P17-B3 | Low | LUT library "after" preview stacked the previewed LUT on an already LUT/log-converted picture on the USB Streaming/UVC path | UVC frames keep no untouched copy (`original` null) and the preview fell back to the converted image | `MonitorFrame.transformed` flag + `untransformedPicture()`; preview uses the reference chart when no untouched picture exists | `LutPreviewSourceTest` (new) |

No Critical or High defect was found. Classification of everything open: `PHASE_17_REMAINING_ISSUES.md`.
