# Icons

SCAI has its own set of 109 icons. They replace the Material icons that the app used before.

![All icons with their names and meanings](icons.svg)

## Drawing rules

- 24 × 24 grid, drawing area 3–21, line width 1.75, round ends and corners.
- One idea per icon and at most one addition (a plus, a small lens).
- The meaning of each function's icon is unchanged from the earlier app, so nothing has to be learned again.
- No emoji. Product marks are used only where they name the technology (USB, Wi-Fi, Bluetooth).
- An icon never stands alone without a name: rows and buttons have a visible label, icon buttons a spoken one.

## Three forms

| Form | Composable | Where |
|---|---|---|
| Glass tile | `GlassIcon` | start of a setting, empty states, the app mark; 34–72 dp |
| Glass button | `GlassIconButton` | actions and monitor tools; the glass lights up from inside when the tool is on; `onPicture = true` where it lies on a picture |
| Line | `ScaiIcon` | inside labelled buttons, chips, the tab bar and rows; 14–24 dp |

## The six layers of a glass icon

Each layer is drawn on its own (`glassIcon` in `ui/icons/Icon.kt`):

1. **Ambient shadow** — three soft shadows of different size. The tile itself is cut out, so clear glass does not
   turn grey.
2. **Outer shell** — a thin rim: bright towards the light, a trace of warm and cool colour where it leaves the glass.
3. **Frosted body** — gradient from light to clear, tinted with the icon's tone.
4. **Refraction** — a pool of the tone's colour gathering at the lower right, as light does in thick glass.
5. **Symbol** — a gradient from light to deep with its own depth line below it.
6. **Specular highlight** — a small light spot and a wide sheen at the top left.

**On a picture.** A button that lies directly on the live view, a photo or a video gets dark glass under layer 3
(`onPicture = true`). Clear glass takes on the brightness behind it: on a white sky the white symbol was left with a
contrast of 1.3 : 1. With the dark glass it is at least 3 : 1 in every tone, switched on or off (`OnPictureTest`).

**By size.** Below 34 dp layers 4 and the small spot of layer 6 are left out: they would only blur the symbol. Below
16 dp the line becomes slightly bolder. **Active** raises layers 3, 4 and 6 and gives the body the tone's colour.

Nothing here uses blur or a shader: a tile is a handful of gradients that are prepared once per size and colour and
then reused, so a row of ten tools over live view adds no pass per camera frame.

## Tones

`blue` camera and selection · `teal` wireless · `green` saved, in order · `orange` library, warnings · `red`
recording, errors · `violet` appearance, LUT · `neutral` tools at rest.

## Adding or changing an icon

1. Edit `tools/design/glyphs.mjs`. Name it after the thing it shows, not after the place where it is used.
2. Run `node tools/design/build.mjs`. This writes the Kotlin set, the Framer component, the launcher and
   notification icons and the sheet above.
3. Check it at 14, 24 and 40 dp in both appearances.
