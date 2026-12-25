#!/usr/bin/env python3
"""Creates a chisel wood set by copying the oak plank resources and recolouring the textures.

usage: tool/add_woods.py <minecraft-client.jar>
"""
import io, json, re, sys, zipfile
from pathlib import Path
from PIL import Image

WOODS = {"mangrove": "Mangrove", "cherry": "Cherry", "pale_oak": "Pale Oak", "bamboo": "Bamboo"}
ROOT = Path(__file__).resolve().parent.parent / "common/src/main/resources"
ASSETS = ROOT / "assets/chisel"


def luma(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def palette(jar, wood):
    data = jar.read(f"assets/minecraft/textures/block/{wood}_planks.png")
    return sorted({p[:3] for p in Image.open(io.BytesIO(data)).convert("RGBA").getdata()}, key=luma)


def recolor(path, out, source, target):
    """Maps each pixel to the target plank palette by where its brightness sits in the oak one."""
    image = Image.open(path).convert("RGBA")
    low, high = luma(source[0]), luma(source[-1])
    low_out, high_out = luma(target[0]), luma(target[-1])
    pixels = []
    for r, g, b, a in image.getdata():
        if max(r, g, b) - min(r, g, b) < 20:  # grey fittings (nails, bands) stay grey
            pixels.append((r, g, b, a))
            continue
        t = (luma((r, g, b)) - low) / (high - low)
        wanted = low_out + t * (high_out - low_out)
        pos = max(0.0, min(1.0, t)) * (len(target) - 1)
        i = int(pos)
        j = min(i + 1, len(target) - 1)
        colour = [target[i][k] + (target[j][k] - target[i][k]) * (pos - i) for k in range(3)]
        scale = max(wanted, 0) / max(luma(colour), 1)  # keep shading darker/lighter than any plank pixel
        pixels.append(tuple(min(255, round(c * scale)) for c in colour) + (a,))
    image.putdata(pixels)
    image.save(out)


def is_oak(path):
    parts = path.relative_to(ROOT).parts
    return any(re.fullmatch(r"oak_planks(_\d)?(\.png|\.json|\.png\.mcmeta)?", p) for p in parts) or \
        re.fullmatch(r"[a-z_]*?(?<!dark_)(?<!pale_)oak_planks\.properties", path.name) is not None and "oak_planks" in parts


def main():
    with zipfile.ZipFile(sys.argv[1]) as jar:
        oak = palette(jar, "oak")
        palettes = {wood: palette(jar, wood) for wood in WOODS}
    sources = [p for p in ROOT.rglob("*") if p.is_file() and is_oak(p)]
    for wood, target in palettes.items():
        planks = f"{wood}_planks"
        for src in sources:
            out = ROOT / Path(*[re.sub(r"(?<![a-z])oak_planks", planks, p) for p in src.relative_to(ROOT).parts])
            out.parent.mkdir(parents=True, exist_ok=True)
            if src.suffix == ".png":
                recolor(src, out, oak, target)
            else:
                out.write_text(re.sub(r"(?<!dark_)(?<!pale_)oak_planks", planks, src.read_text()))

    styles = sorted(p.parent.name for p in (ASSETS / "blockstates").glob("*/oak_planks.json"))
    lang_path = ASSETS / "lang/en_us.json"
    lang = json.loads(lang_path.read_text())
    axe_path = ROOT / "data/minecraft/tags/block/mineable/axe.json"
    axe = json.loads(axe_path.read_text())
    for wood, name in WOODS.items():
        for style in styles:
            key = f"item.chisel.{style}.{wood}_planks"
            lang[key] = lang[f"item.chisel.{style}.oak_planks"].replace("Oak", name)
            block = f"chisel:{style}/{wood}_planks"
            if block not in axe["values"]:
                axe["values"].append(block)
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")
    axe_path.write_text(json.dumps(axe, indent=2) + "\n")

    register = ROOT.parent / "java/com/periut/chisel/block/GeneratedRegister.java"
    code = register.read_text()
    new = "".join(f'      Reg("{w}_planks", "{s}/{w}_planks");\n' for w in WOODS for s in styles
                  if f'"{s}/{w}_planks"' not in code)
    if new:
        head, tail = code.rsplit("   }\n", 1)
        register.write_text(head + new + "   }\n" + tail)
    print(len(sources), "template files,", len(styles), "styles")


main()
