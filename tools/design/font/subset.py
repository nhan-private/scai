#!/usr/bin/env python3
"""Builds app/src/main/res/font/inter.ttf from InterVariable.woff2 (npm package inter-ui, OFL-1.1).

    python3 tools/design/font/subset.py path/to/InterVariable.woff2

Keeps Latin with full Vietnamese, the punctuation, arrows and maths signs the app shows, tabular figures, and the
weight range 400-700 with the optical-size axis. Needs: pip install fonttools brotli
"""
import os, sys
from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

RANGES = ["20-7E", "A0-17F", "18F", "1A0-1A1", "1AF-1B0", "2BB-2BC", "2C6-2C7", "2D8-2DD", "300-301", "303", "309", "323", "394", "3A9",
          "3B1", "3BC", "3C0", "1E80-1E85", "1EA0-1EF9", "2009-200A", "2010-2015", "2018-201E", "2020-2022", "2026", "202F", "2030", "2032-2033",
          "2039-203A", "2044", "2070-2089", "20AB-20AC", "2116", "2122", "2190-2199", "2212", "2215", "221E", "2248", "2260", "2264-2265", "25CF"]
FEATURES = ["kern", "mark", "mkmk", "ccmp", "locl", "calt", "case", "tnum"]

src = sys.argv[1]
out = os.path.join(os.path.dirname(__file__), "../../../app/src/main/res/font/inter.ttf")
font = TTFont(src)
opt = Options()
opt.layout_features = FEATURES
opt.name_IDs = [0, 1, 2, 3, 4, 5, 6, 13, 14, 16, 17, 25]
opt.notdef_outline = True
opt.hinting = False
opt.glyph_names = False
s = Subsetter(opt)
s.populate(unicodes=[c for r in RANGES for c in range(int(r.split("-")[0], 16), int(r.split("-")[-1], 16) + 1)])
s.subset(font)
instantiateVariableFont(font, {"wght": (400, 400, 700)}, inplace=True)
font.flavor = None
font.save(out)
print(os.path.getsize(out) // 1024, "KB", len(font.getGlyphOrder()), "glyphs", [(a.axisTag, a.minValue, a.defaultValue, a.maxValue) for a in font["fvar"].axes])
