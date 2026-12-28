# SCAI design system (0.8.0-beta)

This replaces the look described in `docs/UI_DESIGN.md` (STEP 8). The functions, camera code and live-view
pipeline are the same; colours, icons, glass, type, motion, page layout and wording are new.

![Six screens of the app, dark](screens-dark.webp)

![The same screens, light](screens-light.webp)

Drawn by the app's own UI tests. The camera, its picture and its numbers in these images are test data, not results
from a real camera; the frame rate shown is that of the test computer.

## Where the design lives

| What | Source | Used by |
|---|---|---|
| 112 icons | `tools/design/glyphs.mjs` | app (`ui/icons/Glyph.kt`), Framer component, launcher and notification icon, `icons.svg` |
| Colours, glass, radii, motion, type | `tools/design/tokens.mjs` | app (`ui/theme/DesignTokens.kt`), Framer component, window colours |
| Boards (tokens, icons, dark and light screens, motion, photo frames) | `tools/design/framer/` | Framer project "SCAI · Liquid Glass" |

`node tools/design/build.mjs` writes every generated file; `--check` reports files that are out of date.
Generated files are not edited by hand, so the app and the design cannot drift apart.

**Why the app is not made of Framer output.** Framer produces websites. Showing its pages inside the app would
put a browser between the camera and the screen and slow live view down. The design was drawn in Framer and then
written natively in Jetpack Compose from the same source files.

## Idea

- **Dark, still page.** One gradient with three soft lights. Nothing in the background moves.
- **Glass carries content; blue leads.** Each page has one filled blue button. Everything else is quiet glass.
- **Live view stays black** in both appearances: a bright surround changes how exposure and colour are judged.
- **Colour means something.** Blue: camera and selection. Teal: wireless. Green: saved or in order. Orange:
  library and warnings. Red: recording and errors. Violet: appearance and LUT. Neutral: tools that are off.
- **What is chosen** has its own blue for letters (`accentLit`): deeper in the light appearance, almost white in the dark one, because it
  stands on lit glass or on a blue ground, not on the page.

## Material

One light from the top left, for icons, cards and buttons alike.

| Kind | Used for | Built from |
|---|---|---|
| Card, Tile | content on a page | gradient body, faint outline, light on the upper edge, one soft shadow; no blur |
| Bar | tab bar | the same with a 22 dp blur of what is behind (Android 12+); opaque where blur is unavailable |
| Overlay, Panel | read-outs, strips and tool panels over live view | always dark, and dense enough for a white sky behind it (`PICTURE` in the tokens); panels denser than read-outs, and all of them denser without blur |
| Sheet | dialogs and pickers | opaque, so text never competes with what is behind |
| Well | fields, segment tracks, chips | sunk into the surface |

Blur is used for a few large surfaces only: each one over live view costs a GPU pass for every camera frame. The
tab bar does not blur on the monitor for that reason.

**How clear.** The slider *Glass transparency* has the design in its middle (50 %). To the left it leads to opaque surfaces step by step, to
the right to clearer ones with less blur: cards keep 40 % of their fill, bars 62 %, read-outs 54 % and panels 64 % coverage. That is as far as
letters stay readable: at every step and over white, black, grey and strong colours their contrast is at least 4.5 : 1
(`GlassTransparencyTest`). Sheets and dialogs are always opaque.

**Fallbacks.** Android 10–11 has no blur: bars and panels use denser fills. *Reduce transparency* makes everything opaque.

## Components

`ui/components`: `GlassButton` (primary, soft, quiet, danger), `GlassIconButton`, `HoldButton`, `GlassChip`,
`GlassSegmented`, `LiquidSwitch`, `GlassSlider`, `GlassTextField`, `GlassCard`, `HeroCard`, `StatCard`,
`SettingRow`, `ToggleRow`, `StatusPill`, `EmptyState`, `Spinner`, `LiquidProgress`, `GlassSheet`, `GlassDialog`,
`ConfirmDialog`, `NameDialog`, `OptionPicker`, `Page`. Screens use these; they do not draw their own glass.

## Page rules

- Text column at most 680 dp wide, 16 dp margins, 14 dp between blocks.
- Content fades out under the status bar and behind the lower half of the tab bar, so it never runs into the
  clock or the phone's navigation buttons.
- Rows that scroll sideways fade at the end where more is hidden.
- Held sideways, and in windows lower than 480 dp (split screen), the tab bar becomes a rail at the side.
- Live View upright: photo, video and the last picture stand in one row under the picture, the larger button for what the camera's mode
  records. Sideways, everything beside the picture shares one axis: full screen, mode, the smaller button, the larger button, the last picture.
- Buttons keep their size. Where there is not enough height, the graphs get smaller, then make way (`ModeDialUiTest`).
- Monitor: the picture comes first. Upright, the tools panel leaves at least half of the picture visible. In low
  windows a panel takes the place of the camera strip or the scopes, never of the tool and shutter buttons. In split
  screen the scopes shrink and lie over a corner of the picture instead of squeezing it.

## Accessibility

- Text contrast at least 4.5 : 1 on every surface in both appearances, and on the glass over a picture even if the
  picture is pure white; symbols of the round buttons there at least 3 : 1 (`node tools/design/contrast.mjs --strict`,
  measured in the drawn app by `OnPictureTest`, and line by line on every page by `TextContrastTest`). What cannot be
  used at the moment is dimmed on purpose and says so to a screen reader.
- Every icon button has a spoken name; tabs, switches and segments report their state.
- Every control can be touched on an area of at least 44 × 44 dp, also where it is drawn smaller
  (`AccessibilityUiTest`, all tabs and the tools panel with a camera attached).
- Text up to 200 %: rows wrap or become two rows; nothing is cut off on purpose.
- Keyboard, D-pad and switch access: a line in the accent colour with a soft glow marks the control in focus
  (`focusRing`, one drawing for all controls), and the page scrolls so that it is never hidden behind the tab bar.
- Buttons that work while they are held (autofocus, burst) also work with Enter, Space and a screen reader, and always
  send the release to the camera, even if the phone is turned meanwhile (`HeldButtonsTest`).
- *Reduce motion*, in the app or in Android, removes movement and keeps short fades.

See also [ICONS.md](ICONS.md), [MOTION.md](MOTION.md) and [TEST_REPORT.md](TEST_REPORT.md). Wording rules:
[`docs/localization/`](../localization/).
