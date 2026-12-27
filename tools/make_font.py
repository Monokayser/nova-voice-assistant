"""Cuts Google Sans down to what Nova needs: Latin and Bangla, in three weights.

Needs fonttools and the variable font from https://github.com/google/fonts/tree/main/ofl/googlesans
Usage: python tools/make_font.py <GoogleSans variable .ttf> app/src/main/res/font
"""
import pathlib
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

source, folder = sys.argv[1], pathlib.Path(sys.argv[2])
KEEP = [*range(0x20, 0x7F), *range(0xA0, 0x250), *range(0x300, 0x370), *range(0x964, 0x966), *range(0x980, 0xA00),
        *range(0x1E00, 0x1F00), *range(0x2000, 0x2070), *range(0x20A0, 0x20C1), 0x2122, 0x2190, 0x2191, 0x2192, 0x2193, 0x2212, 0x25CC]

for name, weight in (("regular", 400), ("medium", 500), ("semibold", 600)):
    font = instancer.instantiateVariableFont(TTFont(source), {"wght": weight, "opsz": 18, "GRAD": 0})
    options = subset.Options(layout_features=["*"], name_IDs=["*"], notdef_outline=True, hinting=False)
    cut = subset.Subsetter(options)
    cut.populate(unicodes=KEEP)
    cut.subset(font)
    font.save(folder / f"sans_{name}.ttf")
