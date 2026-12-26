# Photo frames

Library → **Frames** (Khung ảnh). A frame surrounds a photo with a border, the camera, the lens and the shooting details, and SCAI writes
the result as a new JPEG. SCAI is made for Sony cameras, so the frames know Sony's bodies and lenses and the ZEISS lenses for Sony mounts;
photos of other cameras get the text details without a picture.

## What it does

| Part | What |
|---|---|
| Gallery | All frames as cards with an example picture or, after “Try all frames with your photos”, with the person's own photos; favourites; groups; Popular and New |
| Editor | Preview, strip of photos (up to 30), tabs Frame, Logo, Shooting details, Background, Drop shadow, Margins, Styles. A tab is missing when the frame has nothing to set there |
| Logo | Sony, α, G Master, G, ZEISS, Cinema Line, none, or a picture of one's own; camera, lens, both or none, each changeable; size |
| Shooting details | Read from the file (EXIF); every one can be hidden or corrected by hand, per photo. Place, title and photographer are written by hand |
| Styles | The whole set-up under a name; fits every photo |
| Saving | This photo or all of them; full size as far as the phone's memory allows, otherwise smaller **with a note**; JPEG quality 95 |
| Entry points | Library → Frames; the selection bar of the library; the photo viewer |

The photo itself is only read. The new file is called `<name>_SCAI.jpg`, goes to the place set for transferred files, passes the same
checks as a transfer (length, JPEG start and end, stored size), and appears only when it is complete.

EXIF: camera, lens, exposure, dates, artist and copyright are copied. **The location is not**: framed photos are made to be shown around.
The frame *Viewfinder* and a few others can show coordinates; they do so only when the photo holds them and Android passes them on
(Android removes the location from photos chosen with its photo picker).

RAW files: SCAI uses the finished JPEG that the camera stores inside the ARW file. Its size depends on the camera.

## The frames

62 frames in 16 groups. The groups, the arrangement of the gallery and the editor follow the app that the owner of SCAI showed as an
example (“光影边框APP”, screenshots and a screen recording). The drawings, texts, example pictures and code are SCAI's own; its logo, its
slogan and its sample photos are not used. Frames of that app named after other camera makers were replaced by Sony and ZEISS ones.

| Group | Number | Frames |
|---|---|---|
| Camera and lens | 6 | Camera and lens, Lens portrait, G Master stripe, ZEISS blue, Cinema Line, Alpha orange |
| White border | 4 | Border and details, Border only, Border and logo, Border and settings |
| Blurred background | 3 | Simple date, Blurred background, Blurred border |
| With the camera | 6 | Viewfinder, Camera below, Camera stand, Camera on the right, Camera on the left, Camera and settings |
| Picture frames | 3 | Classic space, In the picture, Gradient border |
| Liquid glass | 5 | Liquid glass, Travel glass, Minimal glass, Three columns, Glass palette |
| Information bar | 5 | Classic, two lines, Both sides, One line, Logo only, On the photo |
| Beside the photo | 5 | Frosted side, Space on the left, Logo left, settings right, Space on the right, Three boxes |
| Cards | 4 | Classic card, Card with logo, Card with settings, Card with camera name |
| Colours of the photo | 4 | Classic colours, Fine colours, Colour strip, Art colour card |
| Travel tickets | 2 | Old ticket, Train ticket |
| Light and colour | 2 | Four colours, Colour walk |
| In the corner | 4 | Top left, Top right, Bottom left, Bottom right |
| Film subtitles | 2 | Film subtitles, Wide screen |
| With your name | 5 | Name card, Name above, Simple name, Name in the photo, Blurred with name |
| Graduation | 2 | Graduation, handwritten, Graduation year |

Not taken over:

- **Video frames.** The contents of that app's video page were not visible in the material. A video would have to be decoded, framed and
  encoded again, which needs a new library (Media3 Transformer) and costs quality; not decided.
- **Live Photos.** Sony cameras do not take them.
- **Place names from coordinates.** That would send the location of a photo to a map service.

## Pictures of cameras and lenses

Three sources, chosen per camera and lens in the editor:

1. **SCAI's drawings** (`DrawnGear.kt`): plain shapes by kind of camera and by length and mark of the lens. Always there.
2. **Sony's product pictures**, fetched by the phone itself from `https://www.sony.jp/products/picture/<code>.jpg`.
3. **A picture of one's own**; a plain white background is removed on the phone (`CutOut` in `Effects.kt`).

### Why Sony's pictures are not part of SCAI

Sony Marketing (Japan)'s [terms of use](https://www.sony.jp/CorporateCruise/terms/) (revised 2021-04-01, read 2026-12-26) allow private use
and what the law allows; copying, changing, uploading or passing the contents on beyond that needs Sony's written permission. Therefore

- no product picture is in this repository or in the APK;
- nothing is loaded before the person has agreed in the editor or in the settings, where the source and “private use only” are named;
- the pictures stay in SCAI's own folder on the phone; Settings → Photo frames → *Delete Sony's pictures* removes them.

**Publishing** a framed photo that shows Sony's product picture may go beyond private use. The drawings and one's own pictures avoid the
question.

### Which products have a picture

Checked one by one on 2026-12-26:

| | |
|---|---|
| Bodies found under their own code | 71 |
| Under the code of a kit or a colour | ILCE-7C, ILCE-6400, ILCE-6000, ILME-FX2, ILME-FR7, four Action Cams (`GearSource.NAMES`) |
| Address taken from Sony's product page, **NOT VERIFIED by loading it** (`sony.scene7.com` was not reachable) | ILME-FX5, DSC-RX1RM3, DSC-RX10M5 |
| No such picture found | ZV-1A, DSC-HX95, DSC-HX80, FDR-AX43A, ILCA-68, DSLR-A850 |
| Lenses found | 126 of 127; not SAL1855 |
| ZEISS Batis, Loxia, Touit | not Sony products; zeiss.com was not reachable, no address known: drawing or own picture |

Some of Sony's pictures show two colours or a lens beside the camera (ILCE-7CM2, ILCE-7CR, SEL55210, SEL50F18 …). The cut-out separates
them and offers each. White barrels in front of the white ground are kept (SEL70200GM2, SEL600F40GM …); a small hole stays in SAL500F40G.

While SCAI is connected to a camera over Wi-Fi, the picture is fetched over another network such as mobile data.

## Names and marks

“SONY”, “α”, “G Master”, “Cinema Line” and the names of cameras and lenses are trademarks of Sony; “ZEISS” and the names of its lenses are
trademarks of Carl Zeiss AG. The frames show them only to say what took the photo. The marks are drawn by SCAI (the word SONY from
[simple-icons](https://github.com/simple-icons/simple-icons), CC0-1.0); they are not official artwork. ZEISS stands beside a
camera when Sony names a ZEISS lens in its specification or the badge is visible on the product picture (`ZEISS_CAMERAS` in `Gear.kt`).

Lens names in photos are matched against the list by family, focal lengths and f-number; when several fit and nothing decides, SCAI shows
the name from the file and no picture instead of guessing.

Typefaces: Inter and small versions of Playfair Display, Dancing Script, Chakra Petch, Space Mono and Oswald, all SIL Open Font License 1.1
(`res/raw/frame_fonts_license.txt`, also shown in the app).

## Limits

- Photos in Adobe RGB are converted to sRGB.
- HEIF photos are saved as JPEG (8 bit).
- The size is limited to 90 megapixels and to half of the free memory.
- NOT VERIFIED with photos of a real camera in this environment: the tests write their own JPEG and TIFF files with the EXIF fields that
  Sony cameras use.
