# Motion

Motion answers a touch or explains a change. Nothing moves on its own, with three exceptions that carry
information: the recording light, a spinner while something is loading, and progress bars.

## Values

Source: `tools/design/tokens.mjs`; in the app: `Motion` in `ui/theme/Theme.kt`.

| Name | Value | Used for |
|---|---|---|
| press | 110 ms, ease-out | a control shrinks under the finger |
| release | spring, damping 0.60, stiffness 525 | it comes back and overshoots once |
| lens | spring 0.74 / 420 | the selection glides between tabs and segments and stretches with its speed |
| panel | spring 0.86 / 380 | panels, sheets and the tab bar entering |
| value | spring 0.80 / 700 | a camera value rolls up or down when it changes |
| calm | 200 ms | fades, colour changes, tab changes |
| settle | 300 ms | highlights that fade after a press |
| rise | 560 ms, 45 ms apart | first appearance of the blocks of a page |
| theme | 450 ms | light to dark as one cross-fade of the whole window |

Sizes when pressed: button 0.97, icon tile 0.92, symbol 0.88, card 0.985.

## States of a control

| State | What changes |
|---|---|
| Hover (mouse, stylus) | grows by 3 % |
| Press | shrinks at once, a light touch of vibration |
| Focus (keyboard, D-pad) | a line in the accent colour just inside the edge, with a soft glow around it (`focusRing`) |
| Active | the glass takes the tone's colour and lights up from inside |
| Busy | the symbol is replaced by a spinner until the camera answers |
| Off | dimmed; a tap explains why where there is a reason to give |

A control shows the new camera value only after the camera has confirmed it. The animation never pretends that a
change has happened.

## Reduced motion

*Reduce motion* in SCAI or *Remove animations* in Android: springs and movement become instant; short fades stay,
because they show that something changed without moving it. `MotionTest` checks both.

## Cost

- Movement runs in the drawing or layer phase, not by rebuilding the screen.
- No animation runs in the live-view frame loop, the scopes or the overlays.
- Changing the appearance fades one picture of the old window; colours are not animated one by one.
