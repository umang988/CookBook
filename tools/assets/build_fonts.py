"""Builds the app's bundled fonts from Google Fonts' variable sources.

Fraunces (titles) and Inter (text) are instanced to the few static styles the app uses and
subset to Latin plus the symbols recipes need (fractions, rupee, arrows), keeping the APK small.

Needs fontTools:  python -m pip install --target <dir> fonttools ; PYTHONPATH=<dir> python tools/assets/build_fonts.py
"""
import pathlib
import tempfile
import urllib.request

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

ROOT = pathlib.Path(__file__).resolve().parents[2]
FONT_DIR = ROOT / "app/src/main/res/font"
LICENSE_DIR = ROOT / "app/src/main/assets/licenses"
BASE = "https://github.com/google/fonts/raw/main/ofl/"

SOURCES = {
    "fraunces": "fraunces/Fraunces%5BSOFT,WONK,opsz,wght%5D.ttf",
    "inter": "inter/Inter%5Bopsz,wght%5D.ttf",
}

# output name -> (source, axis positions)
STYLES = {
    "fraunces_display": ("fraunces", {"wght": 500, "opsz": 144, "SOFT": 0, "WONK": 0}),
    "fraunces_text": ("fraunces", {"wght": 500, "opsz": 36, "SOFT": 0, "WONK": 0}),
    "inter_regular": ("inter", {"wght": 400, "opsz": 14}),
    "inter_medium": ("inter", {"wght": 500, "opsz": 14}),
    "inter_semibold": ("inter", {"wght": 600, "opsz": 14}),
}

UNICODES = (
    list(range(0x20, 0x180))  # Basic Latin, Latin-1, Latin Extended-A
    + list(range(0x2000, 0x2070))  # general punctuation: dashes, quotes, ellipsis, thin spaces
    + [0x20B9]  # rupee
    + list(range(0x2150, 0x2160))  # vulgar fractions
    + list(range(0x2190, 0x2194))  # arrows
    + [0x2212, 0x00D7]  # minus, multiplication
)


def download(url: str, target: pathlib.Path) -> pathlib.Path:
    with urllib.request.urlopen(url) as response:
        target.write_bytes(response.read())
    return target


def main() -> None:
    FONT_DIR.mkdir(parents=True, exist_ok=True)
    LICENSE_DIR.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        tmp_dir = pathlib.Path(tmp)
        sources = {name: download(BASE + path, tmp_dir / f"{name}.ttf") for name, path in SOURCES.items()}
        for family in SOURCES:
            license_name = f"OFL-{family.capitalize()}.txt"
            download(f"{BASE}{family}/OFL.txt", LICENSE_DIR / license_name)

        for out_name, (source, axes) in STYLES.items():
            font = TTFont(sources[source])
            # Android picks fonts by resource, not by internal name, so the names are left as they are.
            static = instancer.instantiateVariableFont(font, axes)
            options = subset.Options()
            options.layout_features = ["kern", "liga", "tnum", "frac", "numr", "dnom"]
            options.name_IDs = ["*"]
            options.notdef_outline = True
            subsetter = subset.Subsetter(options)
            subsetter.populate(unicodes=UNICODES)
            subsetter.subset(static)
            target = FONT_DIR / f"{out_name}.ttf"
            static.save(target)
            print(f"{target.relative_to(ROOT)}  {target.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
