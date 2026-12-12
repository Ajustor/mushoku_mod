"""Les traits des races pour Hearthborn : des parties du corps, portées par tout humain Hearthborn de la race (joueurs,
enfants, PNJ), et leurs versions atténuées pour les hybrides.

    python tools/hearthborn_parts.py

Même dessin que tools/races.py, mais les traits qui prennent une couleur du personnage sont peints en clair : Hearthborn
les teinte (« skin » : sa peau, « hair » : ses cheveux). Les tresses Migurd et le joyau Superd gardent leurs couleurs.

- src/main/resources/assets/mushoku/hearthborn/body_parts/<partie>.json (format Hearthborn : os, cubes, image, teinte)
- src/main/resources/assets/mushoku/textures/entity/hearthborn_parts/<partie>.png
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import characters as ch  # noqa: E402
from characters import rgb, shade, solid, chain  # noqa: E402
from races import body  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
BBMODELS = ROOT / "blockbench" / "hearthborn_parts"
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "mushoku"
PARTS = ASSETS / "hearthborn" / "body_parts"
TEXTURES = ASSETS / "textures" / "entity" / "hearthborn_parts"

# Les traits teintés sont peints presque blancs : la teinte de Hearthborn leur donne la couleur.
LIGHT = rgb("#f4f4f4")


def elf_ears(name, length):
    """Oreilles pointues, de la couleur de la peau ; les demi-elfes les ont plus courtes."""
    m = body(name)
    for side, sx in (("right", -1), ("left", 1)):
        bone = m.bone(f"ear_{side}", "head", (sx * 4, -4.5, -0.5), rotation=(0.45, sx * 0.7, 0))
        m.cube(bone, (-0.5, -1, 0), (1, 2, length), solid(LIGHT, 0.03))
        m.cube(bone, (-0.5, -1.6, length - 2), (1, 1, 2), solid(shade(LIGHT, 0.95), 0.03), name=f"ear_tip_{side}")
    return m


def dwarf_beard(name, full):
    """La barbe des nains, de la couleur des cheveux ; les demi-nains n'en ont que le haut."""
    m = body(name)

    def braided(s):
        s.fill(LIGHT, 0.04)
        for y in range(0, s.h, 2):
            for x in range(s.w):
                if (x + y // 2) % 3 == 0:
                    s.set(x, y, shade(LIGHT, 0.8))
    m.cube("head", (-4, -3, -4.7), (8, 3, 1), braided, name="beard")
    if full:
        m.cube("head", (-3, 0, -4.6), (6, 3, 1), braided, name="beard_low")
        m.cube("head", (-1.5, 3, -4.5), (3, 2, 1), braided, name="beard_tip")
    m.cube("head", (-4, -4, -4.7), (8, 1, 1), solid(shade(LIGHT, 0.88)), name="moustache")
    return m


def beast_ears(name, size):
    """Oreilles de félin, du pelage des cheveux, l'intérieur rosé."""
    m = body(name)
    for side, sx in (("right", -1), ("left", 1)):
        bone = m.bone(f"ear_{side}", "head", (sx * 2.6, -8, -0.5), rotation=(0, 0, sx * 0.15))
        m.cube(bone, (-size / 2, -size, -0.5), (size, size, 1),
               {"all": solid(LIGHT, 0.04), "front": chain(solid(LIGHT, 0.04), lambda s: s.set(s.w // 2, s.h - 2, rgb("#ffd0c8")))})
        m.cube(bone, (-0.5, -size - 1, -0.5), (1, 1, 1), solid(shade(LIGHT, 0.82)))
    return m


def beast_tail(name, length):
    """La queue, du pelage des cheveux, le bout plus clair."""
    m = body(name)
    tail = m.bone("tail", "body", (0, 11, 2), rotation=(-0.7, 0, 0))
    m.cube(tail, (-1, -1, 0), (2, 2, length), solid(shade(LIGHT, 0.92), 0.05))
    tip = m.bone("tail_tip", tail, (0, 0, length), rotation=(0.5, 0, 0))
    m.cube(tip, (-1, -1, 0), (2, 2, max(2, length - 2)), solid(LIGHT, 0.03))
    return m


def migurd_braids(name, length):
    """Les tresses bleues des Migurd ; les demi-Migurd les ont courtes."""
    m = body(name)
    blue = rgb("#3a6ad0")
    for side, sx in (("right", -1), ("left", 1)):
        bone = m.bone(f"braid_{side}", "head", (sx * 4.3, -3, -2.2), rotation=(-0.1, 0, sx * -0.08))
        m.cube(bone, (-1, 0, -1), (2, length, 2), chain(ch.hair(blue), lambda s: [s.set(x, y, shade(blue, 0.75))
                                                                                  for y in range(1, s.h, 3) for x in range(s.w)]))
        m.cube(bone, (-1, length, -1), (2, 1, 2), solid(rgb("#e8e8f0")), name=f"tie_{side}")
    return m


def superd_jewel(name, size):
    """Le joyau rouge du front ; plus petit chez les demi-Superd."""
    m = body(name)
    m.cube("head", (-size / 2, -7, -4.7), (size, size, 0.6), ch.gem(rgb("#e01c2c")), name="jewel")
    return m


# Partie : (fabrique, teinte). Les noms sont ceux que déclare MushokuHearthborn.
PARTS_LIST = {
    "elf_ears": (lambda: elf_ears("elf_ears", 5), "skin"),
    "elf_ears_short": (lambda: elf_ears("elf_ears_short", 3), "skin"),
    "dwarf_beard": (lambda: dwarf_beard("dwarf_beard", True), "hair"),
    "dwarf_beard_short": (lambda: dwarf_beard("dwarf_beard_short", False), "hair"),
    "beast_ears": (lambda: beast_ears("beast_ears", 3), "hair"),
    "beast_ears_small": (lambda: beast_ears("beast_ears_small", 2), "hair"),
    "beast_tail": (lambda: beast_tail("beast_tail", 6), "hair"),
    "beast_tail_short": (lambda: beast_tail("beast_tail_short", 3), "hair"),
    "migurd_braids": (lambda: migurd_braids("migurd_braids", 9), "none"),
    "migurd_braids_short": (lambda: migurd_braids("migurd_braids_short", 4), "none"),
    "superd_jewel": (lambda: superd_jewel("superd_jewel", 1.5), "none"),
    "superd_jewel_small": (lambda: superd_jewel("superd_jewel_small", 1), "none"),
}


def main():
    BBMODELS.mkdir(parents=True, exist_ok=True)
    ch.MODELS = PARTS
    ch.TEXTURES = TEXTURES
    PARTS.mkdir(parents=True, exist_ok=True)
    TEXTURES.mkdir(parents=True, exist_ok=True)
    for i, (name, (make, tint)) in enumerate(PARTS_LIST.items()):
        m = make()
        img = m.texture(300 + i)
        path = BBMODELS / f"{name}.bbmodel"
        path.write_text(json.dumps(m.bbmodel(img)), encoding="utf-8")
        ch.export(path)
        out = PARTS / f"{name}.json"
        part = json.loads(out.read_text(encoding="utf-8"))
        part["image"] = f"mushoku:textures/entity/hearthborn_parts/{name}.png"
        part["tint"] = tint
        out.write_text(json.dumps(part, indent=1), encoding="utf-8")
        print(f"partie : {name} ({tint})")


if __name__ == "__main__":
    main()
