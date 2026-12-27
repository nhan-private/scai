# Photo frames

Library → **Frames** (Khung ảnh). A frame surrounds a photo with a border, the camera, the lens and the shooting details, and SCAI writes
the result as a new JPEG. SCAI is made for Sony cameras, so the frames know Sony's bodies and lenses and the ZEISS lenses for Sony mounts;
photos of other cameras get the text details without a picture.

## What it does

| Part | What |
|---|---|
| Gallery | All frames as cards with an example photograph or, after *Your photos*, with the person's own photos; favourites; groups; Popular and New |
| Editor | The photo itself, blurred, lies behind the page; a large preview; a strip of photos (up to 30); tabs Frame, Logo, Settings shown, Background, Drop shadow, Margins, Styles. A tab is missing when the frame has nothing to set there |
| Logo | SONY, α, G Master, G, ZEISS, Cinema Line, CineAlta, none, or a picture of one's own; camera, lens, both or none. The rows of cameras and lenses are grouped (Alpha · FX, FS · CineAlta · ZV · RX · others; G Master · G · ZEISS · E, FE · A-mount) and open at the camera or lens of the photo |
| Settings shown | Read from the file (EXIF); every one can be hidden or corrected by hand, per photo. **All words of a frame can be changed there too**: place, title (“Tốt nghiệp”, “Màu của nắng”, film subtitles), photographer. An empty word is not shown |
| Styles | The whole set-up under a name; fits every photo |
| Saving | This photo or all of them; full size as far as the phone's memory allows, otherwise smaller **with a note**; JPEG quality 95 |
| Entry points | Library → Frames; the selection bar of the library; the photo viewer |

The photo itself is only read. The new file is called `<name>_SCAI.jpg`, goes to the place set for transferred files, passes the same
checks as a transfer (length, JPEG start and end, stored size), and appears only when it is complete. No frame cuts the photo, except
*Wide screen*, whose format is 2.39:1.

EXIF: camera, lens, exposure, dates, artist and copyright are copied. **The location is not**: framed photos are made to be shown around.
The frame *Viewfinder* and a few others can show coordinates; they do so only when the photo holds them and Android passes them on
(Android removes the location from photos chosen with its photo picker).

RAW files: SCAI uses the finished JPEG that the camera stores inside the ARW file. Its size depends on the camera.

## The frames

62 frames in 16 groups. The groups, the arrangement of the gallery and the editor follow the app that the owner of SCAI showed as an
example, 光影边框 ([official site](https://www.dzbqb.com/index.html), [App Store](https://apps.apple.com/cn/app/id6446897199),
[web version](https://web.dzbqb.com/), [post of its developer](https://meta.appinn.net/t/topic/98048); its screenshots and a screen
recording by the owner). Compared with it were also
[光影印记](https://apps.apple.com/cn/app/id6745937404), [一行水印](https://apps.apple.com/cn/app/id6476151887),
[Shutternote](https://apps.apple.com/us/app/id6757407209), [Exiframe](https://apps.apple.com/us/app/id6738852892) and
[TMPLT](https://apps.apple.com/us/app/id6477828826). Layouts were followed closely; the code, texts, example photographs and drawings are
SCAI's own or free, and that app's logo, slogan and pictures are not used. Its frames named after other camera makers were replaced by
Sony and ZEISS ones.

| Group | Number | Frames |
|---|---|---|
| Cameras and lenses | 6 | Camera with its lens, Lens portrait, G Master stripe, ZEISS blue, Cinema camera, Alpha |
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

SCAI has no drawings of cameras or lenses. A frame shows **Sony's own product picture** or a picture of one's own; without one it is laid
out without a camera.

The phone fetches a product picture from the address that Sony's product pages use, when a frame or the gallery needs it, and keeps it in
SCAI's own folder:

- `https://www.sony.jp/products/picture/<name>.jpg`, white ground, mostly 626 × 470 pixels;
- `https://sony.scene7.com/is/image/sonyglobalsolutions/<name>`, transparent, up to 1320 × 1320 pixels, for the 12 products that have it there
  (α7 IV, α7S III, α6400, ZV-E10, ZV-1F and seven lenses) and for two that stand only there (RX1R III, RX10 V).

`CutOut` (`Effects.kt`) takes the white ground away on the phone: from the edge inwards, so white barrels stay white; the openings of cinema
cameras and the rings of the strap become clear; the shadow on the floor below VENICE, VENICE 2 and FR7 becomes a real shadow. Pictures that
show two colours are taken apart and offered one by one. The product itself is not changed.

### Private use only

Sony Marketing (Japan)'s [terms of use](https://www.sony.jp/CorporateCruise/terms/) (revised 2021-04-01, read 2026-12-26) allow private use
and what the law allows; copying, changing, uploading or passing the contents on beyond that needs Sony's written permission. Therefore

- **no product picture is in this repository or in the APK**; each phone loads its own copy from Sony, like a browser;
- the source and “for private use” stand below the gallery and in the settings;
- Settings → Photo frames turns the loading off and deletes the pictures.

**Publishing** a framed photo that shows Sony's product picture may go beyond private use. Frames without a camera, or with a picture of
one's own, avoid the question.

### Which products have a picture

96 cameras, 80 E-mount and 43 A-mount lenses of Sony, and 13 ZEISS lenses (Batis, Loxia, Touit) stand in the lists. Checked one by one on
2026-12-26 and 27:

| | |
|---|---|
| No picture found | ZV-1A, DSC-HX95, DSC-HX80, FDR-AX43A, ILCA-68, DSLR-A850, SAL1855 |
| Only with a lens on it | ZV-E1, ZV-E10 II, FX6, α5000 and the cinema cameras |
| ZEISS Batis, Loxia, Touit | not Sony products, no address known: a picture of one's own can be used |
| Back of the camera (frame *Viewfinder*) | 27 cameras. Sony shows **no back of the FX30**. SCAI uses the one of the FX3: Sony's drawings give the same housing for both (129.7 × 77.8 × 84.5 mm), and no model name stands on it. Cameras without a back are shown from the front |

### Cinema cameras

FX2, FX3, FX30, FX5, FX6 and FR7 come from SCAI's camera database. **For the frames only** there are also FX9, FS7, FS7 II, FS5, FS5 II,
FS700R, FS100, F3 and CineAlta: VENICE 2, VENICE, BURANO, F55, F5. SCAI has no connection for these: they never appear among the cameras to
control. Their names and codes were read on Sony's pages: VENICE 2 is `MPC-3628` (8K) and `MPC-3626` (6K), VENICE `MPC-3610`, BURANO
`MPC-2610` ([sony.jp/ls-camera](https://www.sony.jp/ls-camera/), 2026-12-27). The picture of the VENICE 2 is the complete camera, not the one
with the sensor block taken out (`CBK-3610XS`).

While SCAI is connected to a camera over Wi-Fi, a picture is fetched over another network such as mobile data.

## Names and marks

“SONY”, “α”, “G Master”, “Cinema Line”, “CineAlta” and the names of cameras and lenses are trademarks of Sony; “ZEISS” and the names of its
lenses are trademarks of Carl Zeiss AG. The frames show them only to say what took the photo. They are vector shapes (`Marks.kt`): the word
SONY from [simple-icons](https://github.com/simple-icons/simple-icons) (CC0-1.0); α, G, G Master, the ZEISS shield and CineAlta drawn after
the logos on Sony's own pages, the words MASTER and CineAlta with letters of Open Sans. They are not official artwork.

α is black on light and white on dark grounds. ZEISS stands beside a camera when Sony names a ZEISS lens in its specification or the badge
is visible on the product picture (`ZEISS_CAMERAS` in `Gear.kt`). *Cinema camera* writes CineAlta for the CineAlta cameras, Cinema Line for
the FX series and FR7, SONY for all others.

Lens names in photos are matched against the list by family, focal lengths and f-number; when several fit and nothing decides, SCAI shows
the name from the file and no picture instead of guessing.

Typefaces: Inter and small versions of Cormorant Garamond, Corinthia, Chakra Petch, JetBrains Mono and Oswald, all SIL Open Font License 1.1
(`res/raw/frame_fonts_license.txt`, also shown in the app).

## Example photographs

The 21 photographs in the gallery (`res/drawable-nodpi/sample_*.webp`) are real photographs under CC0, taken from collections that state it.
Their shooting details are **made up** to show the frames; the gallery says so.

| Collection | Statement | Photographs |
|---|---|---|
| [UbuntuBudgie/budgie-wallpapers](https://github.com/UbuntuBudgie/budgie-wallpapers), `debian/copyright` | `License: CC0` for each file | forest, rose (Monika Murren), pool, coffee (Brodie Vissers), sea (Ryan McGilchrist), pastel (Didier Baertschiger), grass (Matt Hoffman), tunnel (Mitul Shah), fruit (Erwan Hesry), gull (Atlantios), hikers (Aatlas), fisher, boats (Quangpraha) |
| [pop-os/wallpapers](https://github.com/pop-os/wallpapers), `README.md` | “Unsplash photos are in the public domain” (uploaded before 8 June 2017, when Unsplash used CC0) | dunes (Jared Evans), lake (Sean Afnan), canyon (Jad Limcaco), moon (Tim McCartney), bridge (Tony Webster) |
| [elementary/wallpapers](https://github.com/elementary/wallpapers), branch `deb-packaging`, `debian/copyright` | “Unsplash photos published before June 8, 2017 are CC0” | pier, ridge, rock (Ashim D'Silva) |

## Limits

- Photos in Adobe RGB are converted to sRGB.
- HEIF photos are saved as JPEG (8 bit).
- The size is limited to 90 megapixels and to half of the free memory.
- NOT VERIFIED with photos of a real camera in this environment: the tests write their own JPEG and TIFF files with the EXIF fields that
  Sony cameras use.
