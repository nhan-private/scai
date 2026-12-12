# Phase 11 test results

**No camera and no phone were used.** The tests run on the build host: JVM unit tests and Robolectric, plus the simulated Sony camera over PTP/IP. **No result here shows that a real camera behaves this way.** Hardware: NOT VERIFIED.

## 1. Totals (final build)

| Item | Result |
|---|---|
| Unit tests | **445**: 444 passed, **0 failed**, 1 skipped |
| Skipped | `SimulatorServer.serve`, the manual simulator tool, skipped in every phase |
| Phase 10 baseline | 427; Phase 11 adds 18 |

## 2. New tests by area

| Brief area | Test | What it shows (logic level) |
|---|---|---|
| Photo workflow | `Phase11WorkflowTest.modesAreSplitIntoPhotoAndVideoFromTheCamerasOwnList` | Auto/P/A/S/M → photo, Movie/S&Q → video, only from the camera's list; current workflow detected |
| Photo / video | `nothingIsListedWhenTheCameraReportsNoModeProperty` | No mode, no S&Q, no recording claimed when nothing is reported |
| Video / cinema | `cinemaFeaturesAreNeverClaimedWithoutAKnownCommand` | S-Log / S-Cinetone / HLG / gamma / Cine EI / Cine EI Quick / base ISO / project fps are Unsupported; raw-code picture profile and record setting are Partial; nothing is hardware-verified |
| Picture profile capability | same test | Raw-code picture profile → Partial, never Full |
| Exposure lock | same test | Unsupported |
| Mode dial | `dialOnlyModeIsPartialAndDiagnosticsSayNotVerified` | Read-only mode → Partial; diagnostics text says NOT VERIFIED |
| Preset save | `captureStoresOnlyWritableReportedValuesOfTheRightWorkflow` | Read-only, zoom and other-workflow settings never stored |
| Compatibility check | `planMarksEveryValueTheCameraCannotTakeNow` | Already set / read-only / not offered / not reported marked; mode first |
| Preset persistence | `presetsSurviveAppRestartAndCorruptEntriesAreDropped` | Round trip; a corrupt entry is dropped alone; an unreadable file is kept for diagnosis |
| Preset apply / state sync | `applySendsModeFirstVerifiesEachValueAndReportsComplete` | Mode first, WB before Kelvin, every value confirmed by read-back |
| Honest partial result | `ignoredValuesMakeThePresetPartialNeverComplete` | The camera keeps a value → Failed "kept …", never "complete" |
| Unsupported commands | `unsupportedValuesAreSkippedWithoutSendingAnything` | Other model, value not offered → nothing sent, all skipped |
| Recording state | `nothingIsSentWhileRecordingAndApplyStopsIfRecordingStarts` | Blocked while recording; stops after the current value when recording starts |
| Duplicate commands | `onlyOnePresetAppliesAtATime` | A second apply is refused while one is running |
| Preset management | `saveRenameDeletePersistThroughTheController` | Save/rename/delete persist and send nothing to the camera |
| Custom layout | `stripLayoutDefaultsAndIgnoresUnknownNames` | Default when unset, unknown names ignored, empty allowed |
| UI | `WorkflowUiTest.workflowPanelsEnglish` / `…Vietnamese` | Workflow card, colour card, preset plan, partial result, empty preset list, strip editor, support list render in both languages (screenshots in `benchmarks/`) |
| UI | `WorkflowUiTest.modeChipSendsOnlyWhenTapped` | Showing the card sends nothing; a tap sends exactly the chosen mode |
| Integration | `AppIntegrationTest.presetSaveAndApplyRoundTripsThroughTheCamera` | Real `AppGraph` over PTP/IP to the simulator: save, change ISO + WB, apply; the simulator's values return to the preset. Every "applied" item matches the camera's reported value |
| Diagnostics | `AppIntegrationTest.cameraConnection…` (extended) | The export contains the workflow section and the preset line |

## 3. Existing tests that cover the rest of the brief

Exposure controls, focus, white balance, Kelvin/shift, verification by read-back, body-side changes, disconnect/reconnect, recording confirmation and duration are covered by the Phase 07/08 tests. These include `CameraControlEngineTest`, `ControlsConcurrencyTest`, `PhotoSettingsProtocolTest`, `VideoProtocolTest`, `LifecycleAndStateSyncTest` and `AppIntegrationTest`. All pass unchanged. Monitoring/LUT integration: the Phase 09/10 tests pass unchanged.

## 4. Failures during the phase

No test failed in the final build or in the targeted runs. The screenshot review found problems that the tests did not catch, and these were fixed:

| Found | Fix |
|---|---|
| Workflow card buttons truncated ("Prese…", "Supp…") | Replaced with chips that wrap |
| "Send 1 settings", "1 saved settings" | Singular strings added |
| Strip editor used the same icon for on and off, and left/right arrows in a vertical list | ✓ / + icons, up/down arrows |
| Four identical S-Log/HLG rows | Merged into one row |
| "The camera kept … instead of …" untranslated in Vietnamese | Pattern added |

## 5. Regression

- Live-view engine benchmark: unchanged within normal variation (`PHASE_11_BUILD_REPORT.md` §3).
- Phase 09/10 monitoring benchmarks run in the build and pass their assertions.
- Lint: 0 errors, 51 warnings (same as Phase 10).

## 6. Not tested

- Any real camera: FX30 mode list, raw-code meanings, preset apply on the body, recording interplay. All **NOT VERIFIED**.
- Touch interaction on a phone. The UI was rendered and one tap was tested in Robolectric only.
