#!/usr/bin/env python3
"""Copies the bundled Arabic caption fonts out of a checkout of github.com/google/fonts.

    python3 tools/import_fonts.py <path to the checkout>

Writes the font files and their licences under core-ui/src/main/assets, and the list the app
offers (BundledFonts.kt). The files are copied unchanged. Needs fontTools.
"""
import glob
import os
import pathlib
import shutil
import subprocess
import sys

from fontTools.ttLib import TTFont

# Every family there that covers Arabic, except: the five already bundled as resources, monospaced
# code faces, interface duplicates, colour fonts (their colours would ignore the caption's own) and
# Google Sans for its size.
FAMILIES = """
alansans alexandria alkalami almarai alyamama amiriquran arefruqaa badeendisplay baloobhaijaan2 beiruti
blaka blakahollow changa elmessiri estedad firjar fustat gulzar handjet harmattan ibmplexsansarabic
jomhuria katibeh kufam lateef lemonada mada marhey markazitext mirza notokufiarabic notonaskharabic
notonastaliqurdu notosansarabic oi parastoo playpensansarabic qahiri rakkas readexpro rubik ruwudu
scheherazadenew thabit vazirmatn vibes zain
""".split()

ARABIC = [0x0627, 0x0628, 0x0644, 0x0647, 0x0648, 0x064A, 0x0645, 0x0623, 0x0629, 0x0649, 0x0626]


def main() -> None:
    source = pathlib.Path(sys.argv[1])
    root = pathlib.Path(__file__).resolve().parent.parent
    assets = root / "core-ui/src/main/assets"
    fonts = assets / "fonts"
    licences = assets / "fontlicenses"
    fonts.mkdir(parents=True, exist_ok=True)
    licences.mkdir(parents=True, exist_ok=True)
    commit = subprocess.run(["git", "-C", str(source), "rev-parse", "HEAD"], capture_output=True, text=True,
                            check=True).stdout.strip()

    rows, notices, body = [], [], None
    for family in FAMILIES:
        folder = source / "ofl" / family
        files = sorted(glob.glob(str(folder / "*.ttf")))
        variable = [f for f in files if "[" in f and "Italic" not in f]
        if variable:
            regular, bold = variable[0], None
        else:
            stems = {os.path.basename(f)[:-4]: f for f in files}
            regular = next(f for s, f in stems.items() if s.endswith("-Regular") or "-" not in s)
            bold = next((f for s, f in stems.items() if s.endswith("-Bold")), None)
        font = TTFont(regular, lazy=True)
        assert all(c in font.getBestCmap() for c in ARABIC), f"{family} does not cover Arabic"
        assert not any(t in font for t in ("COLR", "SVG ", "CBDT", "sbix")), f"{family} is a colour font"
        name = font["name"].getDebugName(16) or font["name"].getDebugName(1)
        weight_axis = "fvar" in font and any(a.axisTag == "wght" for a in font["fvar"].axes)
        shutil.copyfile(regular, fonts / f"{family}.ttf")
        if bold:
            shutil.copyfile(bold, fonts / f"{family}-bold.ttf")
        licence = (folder / "OFL.txt").read_text(encoding="utf-8")
        shutil.copyfile(folder / "OFL.txt", licences / f"{family}.txt")
        head, marker, rest = licence.partition("This Font Software is licensed")
        assert marker, f"{family}: unexpected licence text"
        notices.append(f"{name}\n{head.strip()}\nhttps://github.com/google/fonts/tree/main/ofl/{family}")
        body = body or marker + rest
        rows.append((family, name, bool(bold), weight_axis))

    rows.sort(key=lambda r: r[1].lower())
    entries = "\n".join(
        f'    BundledFont("{i}", "{n}", hasBoldFile = {str(b).lower()}, hasWeightAxis = {str(w).lower()}),'
        for i, n, b, w in rows
    )
    (root / "core-ui/src/main/kotlin/com/montajpro/ui/BundledFonts.kt").write_text(
        "package com.montajpro.ui\n\n"
        "// Written by tools/import_fonts.py from github.com/google/fonts at\n"
        f"// {commit}\n\n"
        "/** A family shipped as a file under assets/fonts, under the SIL Open Font License. */\n"
        "internal data class BundledFont(\n"
        "    val id: String,\n"
        "    val label: String,\n"
        "    val hasBoldFile: Boolean,\n"
        "    val hasWeightAxis: Boolean,\n"
        ")\n\n"
        "internal val BUNDLED_FONTS = listOf(\n" + entries + "\n)\n",
        encoding="utf-8",
    )
    notices.sort(key=str.lower)
    (assets / "licenses/OFL-more-fonts.txt").write_text(
        f"{len(rows)} font families from github.com/google/fonts, each under the SIL Open Font License 1.1.\n\n"
        + "\n\n".join(notices) + "\n\n-----\n\n" + body.strip() + "\n",
        encoding="utf-8",
    )
    size = sum(f.stat().st_size for f in fonts.iterdir())
    print(f"{len(rows)} families, {len(list(fonts.iterdir()))} files, {size / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
