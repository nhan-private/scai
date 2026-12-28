# Phase 10 — Scope and LUT Accuracy Tests

All tests use exact synthetic images or generated `.cube` files whose correct output is known in
advance. Reference values come from double-precision maths in the tests (`TestPatterns.bt709Luma`,
`bt709CbCr`, and the generating function of each LUT), not from SCAI's own code.

**These tests verify the arithmetic. They do not verify colour accuracy with a camera, which is NOT
VERIFIED (see the Colour Processing Architecture §5).**

Files:
- `app/src/test/java/app/scai/core/analysis/Phase10ScopesLutTest.kt` (18 tests, plain JVM)
- `app/src/test/java/app/scai/core/analysis/Phase10LutLibraryTest.kt` (8 tests, Robolectric)
- `app/src/test/java/app/scai/ui/ScopesRenderTest.kt` (`phase10Scopes`, rendered image)

## 1. Waveform

| Test | Input | Check | Result |
|---|---|---|---|
| `singleChannelWaveformsPlotExactlyThatChannelOnColourBars` | 75 % bars, 7 × 40 px wide | R, G and B waveforms: each bar's column contains exactly one level, equal to that bar's channel code (191 or 0); every pixel is counted | pass, exact |
| `singleChannelWaveformOnRampIsTheDiagonal` | ramp 0–255 | the green waveform column for x contains only level x | pass, exact |
| `lumaWaveformUsesBt709LumaNotAChannel` | 75 % bars | luma level within 1 code of 0.2126R + 0.7152G + 0.0722B | pass |
| `paradeThirdsMatchTheSingleChannelWaveforms` | 75 % bars | every column of each parade third has exactly the same lit levels as the R, G and B waveform | pass, exact |
| `graticuleLabelsSitAtTheirCodeValues` | — | percent labels 0/25/50/75/100 at 0/0.25/…/1; code labels 0/64/128/191/255 at code ÷ 255 | pass |
| Phase 09 `MonitoringAccuracyTest` (unchanged) | ramp, patches | luma waveform levels and histogram counts | pass |

## 2. Vectorscope, hue and saturation

| Test | Input | Check | Result |
|---|---|---|---|
| `hueAndSaturationOfColourBarsMatchTheirComputedAnglesAndRadii` | 75 % bars | for each bar, the plane position agrees with exact BT.709 Cb/Cr within 1.2 % radius and 1.5° hue; hue and saturation histograms equal the expected bins exactly; white is excluded from hue only | pass |
| `neutralGreyHasNoHueAndZeroSaturation` | grey ramp | hue histogram empty; all pixels in saturation bin 0 | pass |
| `vectorscopeZoomOnlyMagnifiesTheDisplay` | 75 % bars, and low-saturation bars | accumulator and sample count identical at 1× and 2×; 75 % bars lit at 1×; each low-saturation colour lit at twice its distance at 2× and absent from its 1× place | pass |
| `nullOutputOnlyAccumulates` | grey patch | counts accumulated without rendering | pass |
| `hueSaturationScopeDataIsProducedOnlyWhenAsked` | bars | hue/saturation produced only with the panel on; vectorscope image not rendered when only the panel is on | pass |
| Phase 09 `MonitoringAccuracyTest` (unchanged) | 75 % bars | bars land on the drawn targets | pass |

Measured angles for 75 % bars (from the exact maths, 0° = +Cb, counter-clockwise; Cb/Cr in −0.5…0.5;
saturation in % of the scope radius, 0.5 = 100 %):

| Bar | Cb | Cr | Hue | Saturation |
|---|---|---|---|---|
| Yellow | −0.375 | +0.034 | 174.8° | 75.2 % |
| Cyan | +0.086 | −0.375 | 282.9° | 76.8 % |
| Green | −0.289 | −0.340 | 229.7° | 89.2 % |
| Magenta | +0.289 | +0.340 | 49.7° | 89.2 % |
| Red | −0.086 | +0.375 | 102.9° | 76.8 % |
| Blue | +0.375 | −0.034 | 354.8° | 75.2 % |

Values computed with double-precision BT.709 maths (the same formula as `TestPatterns.bt709CbCr`). The test
recomputes them and compares them with the tool's bins.

## 3. LUT parsing and processing

| Test | Check | Result |
|---|---|---|
| `commonSizesParseAndIdentityIsExact` | identity 17³, 33³ and 65³ parse (size, entry count) and leave every tested colour **unchanged** | pass, exact |
| `lutReproducesAKnownFunction` | 33³ LUT of gamma 1/2.2 with a red/blue swap, over 636,056 colours: max error **13.85 codes**, all near black (steep curve between the first two grid points); **≤ 2 codes** wherever every channel ≥ 32 | pass (documented limit, §4) |
| `lutIsExactAtGridPointsAndIntensityBlendsLinearly` | corners exact; 50 % intensity is the midpoint ±1 code; 0 % is a no-op; alpha is kept | pass |
| `bandedApplicationEqualsSinglePassFor1dAnd3d` | two threads on two row bands give the same output as one pass (1D and 3D, intensity 1 and 0.6); 1D tables equal the float reference; 3D fixed point within 1 code | pass |
| `fixedPoint3dPathMatchesFloatReference` | sizes 2, 17, 33 and 65; two functions, one with values outside 0–1; intensities 1 and 0.35: max difference **≤ 1 code**. Above 65³ (66³) output is identical to the float path | pass |
| `domainIsRespected` | DOMAIN 0–2: input 1.0 maps to the middle of the table (128) | pass |
| `invalidFilesAreRejectedWithTheRightReason` | empty, missing size, wrong count (too few, too many), size 1 and 300, duplicate keyword, unquoted title, combined 1D+3D, inverted domain, unknown keyword, keyword after data, non-numeric row, HTML file: **all refused** | pass |
| `LutBomTest` (earlier phase) | BOM and CRLF accepted | pass |

**First run of `fixedPoint3dPathMatchesFloatReference` failed** (difference of 10 codes at 35 %
intensity). The fixed-point path clamped the LUT output before blending, while the reference blends
first. This matters for LUTs with values outside 0–1. I fixed the code to blend before clamping, as the
reference does. I did not loosen the tolerance.

## 4. Known accuracy limits found by the tests

1. **Trilinear error near black on steep curves** (up to about 14 codes with 33 points). Expected for
   33-point trilinear interpolation; a 65-point LUT roughly halves it.
2. **Integer vectorscope position.** Within 1.2 % radius and 1.5° of the exact maths for 75 % bars, which
   is less than one plane cell (0.8 %).
3. **8-bit input.** Scope resolution is 1 code (0.4 %), and hue is undefined below 2 % saturation by design.

## 5. LUT library and pipeline (Robolectric)

| Test | Check | Result |
|---|---|---|
| `renameFavouriteAndCategoryPersistAndNeverTouchTheFile` | rename, favourite and category; favourites sorted first; stored file byte-identical; a new store instance (app restart) reads the same library; blank name restores the title; 60-character limit; unknown files ignored | pass |
| `searchMatchesNameFileTitleAndCategory` | case-insensitive search across all fields | pass |
| `deleteRemovesOnlyScaiCopyAndItsLibraryEntry` | SCAI's copy and metadata removed; the user's original file untouched; active LUT cleared | pass |
| `damagedLibraryFileLosesOnlyTheExtras` | corrupted library.json: LUT still listed, extras lost | pass |
| `invalidFileInTheFolderIsNotListed` | a broken file in storage is not offered | pass |
| `previewAppliesTheLutToTheGivenFrameOrTheReferenceChart` | preview of an inverting LUT on a frame and on the chart; input not modified | pass |
| `stepLutCyclesInLibraryOrderAndResetRestoresTheReceivedPicture` | previous/next with wrap; reset: LUT off, Rec.709, split off, sharpening off, selection kept | pass |
| `lutReplacesToneConversionAndOriginalIsKeptForCompare` | real `MonitorPipeline` and JPEG: LUT + S-Log3 gives a LUT-only result (±3 codes for JPEG); `original` is the untouched decoded frame; S-Log3 without LUT gives a different, tone-only result | pass |
