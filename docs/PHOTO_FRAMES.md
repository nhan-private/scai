# Photo frames

Library → **Frames** (Khung ảnh). A frame surrounds a photo or a video with a border, the camera, the lens and the shooting details, and
SCAI writes the result as a new file. SCAI is made for Sony cameras, so the frames know Sony's bodies and lenses, the E-mount lenses of
SIGMA, TAMRON, VILTROX and ZEISS, and the cine lenses of ZEISS and ARRI for the cinema cameras with a PL mount; photos of other cameras get
the text details without a picture.

What is special about videos (formats, the two ways of saving, quality) stands in [VIDEO_FRAMES.md](VIDEO_FRAMES.md).

## What it does

| Part | What |
|---|---|
| Gallery | All frames as cards with an example photograph or, after *Your photos*, with the person's own photos; favourites; groups; Popular and New |
| Editor | The photo itself, blurred, lies behind the page; a large preview; a strip of photos (up to 30); tabs Frame, Position, Device, Logo, Settings shown, Background, Drop shadow, Margins, Styles. A tab is missing when the frame has nothing to set there |
| Position | For the frames “Shot on”: nine places for the mark, and white or black letters or the choice of SCAI |
| Device | Another camera or another lens than the file names: name, picture and values change together ([below](#another-camera-or-lens)) |
| Logo | SONY, α, G Master, G, ZEISS, Cinema Line, CineAlta, none, or a picture of one's own; camera, lens, both or none. The rows of cameras and lenses are grouped (Alpha · FX, FS · CineAlta · ZV · RX · others; G Master · G · ZEISS · E, FE · SIGMA · TAMRON · VILTROX · ZEISS cine · ARRI · A-mount) and open at the camera or lens of the photo |
| Settings shown | Read from the file (EXIF); every one can be hidden or corrected by hand, per photo. **All words of a frame can be changed there too**: place, title (“Tốt nghiệp”, “Màu của nắng”, film subtitles), photographer. An empty word is not shown |
| Styles | The whole set-up under a name; fits every photo |
| Saving | This photo or all of them; full size as far as the phone's memory allows, otherwise smaller **with a note**; JPEG quality 95. In full size the photo is copied into the frame pixel by pixel, not resampled, also when it was held upright |
| Entry points | Library → Frames; the selection bar of the library; the photo viewer |

The photo itself is only read. The new file is called `<name>_SCAI.jpg`, goes to the place set for transferred files, passes the same
checks as a transfer (length, JPEG start and end, stored size), and appears only when it is complete. No frame cuts the photo, except
*Wide screen*, whose format is 2.39:1.

EXIF: camera, lens, exposure, dates, artist and copyright are copied. **The location is not**: framed photos are made to be shown around.
The frame *Viewfinder* and a few others can show coordinates; they do so only when the photo holds them and Android passes them on
(Android removes the location from photos chosen with its photo picker).

RAW files: SCAI uses the finished JPEG that the camera stores inside the ARW file. Its size depends on the camera.

## The frames

73 frames in 17 groups. The groups, the arrangement of the gallery and the editor follow the app that the owner of SCAI showed as an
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
| Shot on | 11 | Two lines, Logo and camera, Camera bar, One line, With lens and settings, With the camera, With your portrait, Time and date, Film credits, Recording data, Glass label |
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

### Tools

A frame offers only the tools that change it; `FrameTemplatesTest` tries every one of them on every frame.

- **Letters on the photo** can be white, black or chosen by SCAI: in the tab *Position*, *Glass* or *Settings shown*, and for a frame that writes
  only a logo in *Logo → Size*.
- **Margins** changes the border and, for the frames with a bar, its height.
- **Drop shadow and corners** begin at the value of the design; *As designed* leads back to it.
- In rows that can be pushed sideways the chosen item always moves into view.

### Letters on a photo

White letters need a darker ground on bright photos. The shade behind them has no shape of its own: it comes from the side of the photo that the
letters are nearest to, runs along the whole of it and fades out over at least two fifths of the photo. Its colour is a dark tone of
the photo itself there, so a blue sky gets deeper instead of grey. It is as strong as a contrast of 4 : 1 against the brightest third of the ground asks for, and
missing where the photo is dark enough.

### Glass

Six frames have a pane of glass over the picture: the five of *Liquid glass* and *Shot on → Glass label*. Their tab *Glass* has one slider:

- **50 %**, as designed: the picture behind is blurred, and the pane is tinted just enough for its letters. SCAI measures the picture there and
  chooses dark or light glass; both can also be set.
- **To the left** the pane gets milkier until it hides the picture.
- **To the right** it gets clearer: first a finer blur, then the picture itself, slightly enlarged as behind real glass. The tint gets weaker,
  and the letters get a soft edge of their own instead.

The contrast of the letters is at least 3 : 1 at every step, on white, black, grey, sky, sun, stripes and on videos (`ShotOnTest`). A video is
drawn by the graphics chip with the same steps; `MovieSheetTest` compares both ways.

### The person's own name and portrait

The card at the top of *Settings* takes a name and a portrait once. The frames of *With your name* and *Shot on → With your portrait* show them, in the
gallery already; without a portrait the first letter of the last word stands in the circle. In the editor both can still be changed in the tab
*Settings shown*. They are kept in SCAI's own folder on the phone and go nowhere else.

### “Shot on”

Eleven frames that name the camera, in the way DJI Mimo and the cameras of phones do. Ten write it onto the picture and leave the rest as it
is; one adds a light bar below. What the makers show and say about theirs:

- DJI, [page of Mimo](https://www.dji.com/mimo), “Live Photos & Device Watermarks”: “add a device watermark to highlight your refined taste in
  every detail”, for the Osmo Pocket 3, Action 4, Nano, 360 and later. Its two example pictures show the watermark itself: DJI's logo and the
  name of the model in capitals on **one line, in the middle below**, once in white on the picture and once in black on a light grey bar below it.
  The words “Shot on” are not there. Measured in those pictures (1,241 pixels wide): letters 19 pixels high, the whole line 27 % of the width,
  the bar 17 % of the height, its grey #ECECEC; the name medium, the number bold, “PRO” light.
  → *Logo and camera* and *Camera bar* follow this arrangement with the maker's mark and the names of Sony.
- DJI, [version history of Mimo](https://apps.apple.com/us/app/dji-mimo/id1431720653): for exported footage, Live frames and stickers, in
  2026 also with a portrait of one's own and for several files at once.
- [A photographer's guide](https://note.com/kawases/n/nc62d003c0485) with a picture of Mimo's export page: resolution (720p to 4K), frame rate,
  bitrate (lower, recommended, higher), 10-bit colour, watermark on or off, and the expected size of the file.
- [ZOL](https://dcdv.zol.com.cn/1105/11059193.html),
  [smzdm](https://post.smzdm.com/zz/p/agw36o26/), [smzdm 2026](https://post.smzdm.com/p/a262r8dp/): the styles combine the camera's name, the
  time and DJI's logo; the mark stands at the lower left or in the middle, as a sticker anywhere, and is part of the picture after saving.
- [Insta360](https://onlinemanual.insta360.com/app/en-us/operation-tutorial/file-export/watermarks): style and place are chosen once and stay.
- Apps with the same purpose: [Shot On Video Stamp Camera](https://play.google.com/store/apps/details?id=com.shotonvideostamp.shotonstampcameragallery),
  [ShotOn Video Watermark & Stamp](https://play.google.com/store/apps/details?id=com.akwebdesigner.shotonvideo) (nine places),
  [Shot On Camera Watermark Pro](https://play.google.com/store/apps/details?id=in.shotby.shoton),
  [ShotStamp](https://play.google.com/store/apps/details?id=com.ketchstudio.exifImage).

DJI's page, the guide and the version histories were read in full; the other sources only as search results, store pages and store pictures.
DJI's logo, typeface and pictures are not used, and the other nine layouts are SCAI's own.

- The letters are white, [with a shade from the edge of the picture](#letters-on-a-photo) where they need one; on a photo that is bright
  everywhere they become black. In a video the ground moves, so the letters stay white and always have a little shade.
- “Shot on” stands there only when a camera is known. For a file without a camera name (a photo from a messenger, many videos) the editor says so in every frame that shows a camera and offers the one that SCAI saw last.
- The sizes follow the shorter side of the picture, so an upright video for a phone gets a mark that can be read.

Not taken over:

- **Live Photos.** Sony cameras do not take them.
- **Place names from coordinates.** That would send the location of a photo to a map service.

## Another camera or lens

Tab **Device**: another camera or lens can be chosen than the one in the file, for example an α1 II with the FE 50–150 mm F2 GM instead of an
α7 III with the FE 50 mm F1.8. The name, the picture, the marks and the values change together: focal length and f-number move to what the
new lens can do, the editor says so, and one tap brings the values of the photo back. A name of one's own can be written, and the choice can
be used for all chosen photos.

Only the frame changes. The EXIF data of the new file still name the real camera and lens, and the original is not touched.

## Pictures of cameras and lenses

SCAI has no drawings of cameras or lenses. A frame shows **the maker's own product picture** or a picture of one's own; without one it is
laid out without a camera.

The phone fetches a Sony picture from the address that Sony's product pages use, when a frame or the gallery needs it, and keeps it in
SCAI's own folder:

- `https://www.sony.jp/products/picture/<name>.jpg`, white ground, mostly 626 × 470 pixels;
- `https://sony.scene7.com/is/image/sonyglobalsolutions/<name>`, transparent, up to 1320 × 1320 pixels, for the 12 products that have it there
  (α7 IV, α7S III, α6400, ZV-E10, ZV-1F and seven lenses) and for two that stand only there (RX1R III, RX10 V).

`CutOut` (`Effects.kt`) takes the white ground away on the phone: from the edge inwards, so white barrels stay white; the openings of cinema
cameras and the rings of the strap become clear; the shadow on the floor below VENICE, VENICE 2 and FR7 becomes a real shadow. Pictures that
show two colours are taken apart and offered one by one. The product itself is not changed.

### Seen on every ground

A black camera on a black ground, or a white lens on white, would disappear. `Lift.kt` compares the outline of each product with the ground
behind it, part by part: on a dark ground it lays a wide, soft light behind the product, on a light ground a soft shadow, and nothing where
the product stands out by itself. The product, the photo and the letters are not touched; the preview and the saved file are the same.

Checked with all 438 products that have a picture on 16 grounds (7,008 cases; black, white, paper, greys, colours, colour gradients, blurred
photos light and dark, the photo itself). Measured was the share of the outline that can be told from the ground. Before, 141 products showed
less than half of it on black; now the least is 57 % (ARRI Ensō 32–58 mm on black).

### Private use only

Sony Marketing (Japan)'s [terms of use](https://www.sony.jp/CorporateCruise/terms/) (revised 2021-04-01, read 2026-12-26) allow private use
and what the law allows; copying, changing, uploading or passing the contents on beyond that needs Sony's written permission. Therefore

- **no product picture is in this repository or in the APK**; each phone loads its own copy from Sony, like a browser;
- the source and “for private use” stand below the gallery and in the settings;
- Settings → Photo frames turns the loading off and deletes the pictures.

**Publishing** a framed photo that shows Sony's product picture may go beyond private use. Frames without a camera, or with a picture of
one's own, avoid the question.

### Other makers: only after a question

No picture of SIGMA, TAMRON, VILTROX, ZEISS or ARRI is loaded before the person has agreed once; Settings → Photo frames has a switch of its
own for them. What the makers say about their pictures (read 2026-12-27):

| Maker | Terms |
|---|---|
| [TAMRON](https://www.tamron.com/global/terms_of_use/) | “Reproduction, alteration, redistribution, republication, downloading, display, notification or transmission is forbidden in total or in part … without the express prior permission of Tamron Co., Ltd. or the copyright holder.” |
| [ZEISS](https://www.zeiss.com/legal-notice) | “Reproduction, rendition or playback of the whole or parts thereof is prohibited unless our written permission has been obtained in advance.” |
| [ARRI](https://www.arri.com/en/legal) | “Any duplication or use of such graphics … in any other electronic or printed publications shall not be permissible without the express consent of the owner.” |
| SIGMA | no terms for pictures found on its site |
| VILTROX | the page with the terms refuses automatic readers, so it was not read |

The permission for a published picture has to come from the maker; SCAI cannot give it.

### Which products have a picture

96 cameras and 450 lenses stand in the lists: 80 E-mount and 43 A-mount lenses of Sony, 16 ZEISS lenses with E-mount, 75 of SIGMA, 27 of
TAMRON, 40 of VILTROX, 74 cine lenses of ZEISS and 95 of ARRI. Checked one by one on 2026-12-26 and 27:

| | |
|---|---|
| No picture found | ZV-1A, DSC-HX95, DSC-HX80, FDR-AX43A, ILCA-68, DSLR-A850, SAL1855 |
| Only with a lens on it | ZV-E1, ZV-E10 II, FX6, α5000 and the cinema cameras |
| No picture of other makers | SIGMA 19 mm, 30 mm and 60 mm F2.8 DN Art; VILTROX AF 23 mm F1.4, 24 mm F1.8, 35 mm F1.8 and 50 mm F1.8 |
| Back of the camera (frame *Viewfinder*) | 27 cameras. Sony shows **no back of the FX30**. SCAI uses the one of the FX3: Sony's drawings give the same housing for both (129.7 × 77.8 × 84.5 mm), and no model name stands on it. Cameras without a back are shown from the front |

### Cinema cameras

FX2, FX3, FX30, FX5, FX6 and FR7 come from SCAI's camera database. **For the frames only** there are also FX9, FS7, FS7 II, FS5, FS5 II,
FS700R, FS100, F3 and CineAlta: VENICE 2, VENICE, BURANO, F55, F5. SCAI has no connection for these: they never appear among the cameras to
control. Their names and codes were read on Sony's pages: VENICE 2 is `MPC-3628` (8K) and `MPC-3626` (6K), VENICE `MPC-3610`, BURANO
`MPC-2610` ([sony.jp/ls-camera](https://www.sony.jp/ls-camera/), 2026-12-27). The picture of the VENICE 2 is the complete camera, not the one
with the sensor block taken out (`CBK-3610XS`).

Every lens can be chosen for every camera; those that fit come first: the cine lenses of ZEISS and ARRI for the cameras with a PL mount
(CineAlta and F3), the A-mount lenses for the α cameras with that mount. Some of the newer cine lenses have the **LPL** mount, not PL (ARRI Signature and Ensō,
ZEISS Horizon and Panoptes); the app says that the camera needs an LPL mount for them. Cine lenses are written with their T-stop.

While SCAI is connected to a camera over Wi-Fi, a picture is fetched over another network such as mobile data.

### Which mount the pictures of other makers show

SCAI takes the picture of the E-mount version wherever the maker shows one. Where it does not, the picture shows the same lens with another
mount; the difference is a few millimetres at the rear end of the barrel.

| Maker | Picture |
|---|---|
| SIGMA | E-mount version: 12 mm and 15 mm F1.4 DC, 50–120 mm cine. All others: L-mount or DSLR version, because SIGMA's sites show no other |
| TAMRON | E-mount version for all lenses; for the A057 the view hides the mount |
| VILTROX | E-mount version; EPIC 35/50/75 mm T2 1.33× show the PL version |
| ZEISS Batis, Loxia, Touit, Otus ML | E-mount version (for Otus ML concluded from the shape of the mount) |
| ZEISS and ARRI cine lenses | PL or LPL as sold |

For some focal lengths a maker shows only one picture of the line, or none. SCAI then uses the picture of the lens next to it in the same line
(for example ZEISS Supreme Prime 135 mm and 150 mm: the one of the 200 mm); the name in the frame is always the right one.

Names and data come from the makers' pages: [SIGMA E-mount](https://www.sigma-global.com/en/special/sigma_emount_lenses/),
[SIGMA cine](https://www.sigma-global.com/en/cine-lenses/), [TAMRON](https://www.tamron.com/global/consumer/lenses/),
[VILTROX E-mount](https://viltrox.com/collections/e-mount), [ARRI](https://www.arri.com/en/cine-lenses),
[ZEISS cine](https://www.zeiss.com/photonics-and-optics/en/cinematography/lenses.html) and
[ZEISS for mirrorless cameras](https://www.zeiss.com/photonics-and-optics/en/photography/products/lenses-for-mirrorless-system-cameras.html).
How cameras write these names into a file was compared with [ExifTool](https://github.com/exiftool/exiftool) and
[lensfun](https://github.com/lensfun/lensfun).

## Names and marks

“SONY”, “α”, “G Master”, “Cinema Line”, “CineAlta” and the names of cameras and lenses are trademarks of Sony; ZEISS, SIGMA, TAMRON,
VILTROX and ARRI are trademarks of the makers of these lenses. The frames show them only to say what took the photo. They are vector shapes (`Marks.kt`): the word
SONY from [simple-icons](https://github.com/simple-icons/simple-icons) (CC0-1.0); α, G, G Master, the ZEISS shield and CineAlta drawn after
the logos on Sony's own pages, the words MASTER and CineAlta with letters of Open Sans; SIGMA, TAMRON and ARRI after the logo files on their sites, VILTROX after its logo
picture. They are not official artwork.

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
