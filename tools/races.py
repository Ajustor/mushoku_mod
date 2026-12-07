"""L'apparence des races jouables : ce qui s'ajoute au skin du joueur selon la race choisie.

    python tools/races.py            # (re)crée les .bbmodel puis les exporte
    python tools/races.py --export   # exporte seulement les .bbmodel (après des retouches dans Blockbench)

Chaque modèle a les os du corps humanoïde du jeu (head, hat, body, bras, jambes), vides, qui suivent les
mouvements du joueur ; les traits de la race y sont accrochés :
- elfe : de longues oreilles pointues ;
- nain : une barbe fournie ;
- homme-bête (Dedoldia) : des oreilles de félin et une queue ;
- Migurd : deux tresses bleues, comme Roxy ;
- Superd : le joyau rouge du front, et les cheveux vert émeraude de leur peuple.
L'humain n'a rien en plus. Pixel art original.

- blockbench/races/<race>.bbmodel, src/main/resources/assets/mushoku/race_models/<race>.json,
  src/main/resources/assets/mushoku/textures/entity/race/<race>.png
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import characters as ch  # noqa: E402
from characters import rgb, shade, solid, chain  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
BBMODELS = ROOT / "blockbench" / "races"
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "mushoku"
ch.MODELS = ASSETS / "race_models"
ch.TEXTURES = ASSETS / "textures" / "entity" / "race"

SKIN = rgb("#e8c4a0")


def body(name):
    """Les os du corps du joueur, sans cubes : les traits s'y accrochent."""
    m = ch.Model(name)
    m._shelf = [0, 0, 0]
    m.bone("head", None, (0, 0, 0))
    m.bone("hat", "head", (0, 0, 0))
    m.bone("body", None, (0, 0, 0))
    m.bone("right_arm", None, (-5, 2, 0))
    m.bone("left_arm", None, (5, 2, 0))
    m.bone("right_leg", None, (-1.9, 12, 0))
    m.bone("left_leg", None, (1.9, 12, 0))
    return m


def elf():
    """Les oreilles sont peintes avec le skin du joueur (UV sur le côté de sa tête) : elles ont sa couleur de peau."""
    m = body("elf")
    for side, sx in (("right", -1), ("left", 1)):
        bone = m.bone(f"ear_{side}", "head", (sx * 4, -4.5, -0.5), rotation=(0.45, sx * 0.7, 0))
        m.cube(bone, (-0.5, -1, 0), (1, 2, 5), solid(SKIN, 0.03), uv=(9, 8))
        m.cube(bone, (-0.5, -1.6, 3), (1, 1, 2), solid(SKIN, 0.03), uv=(9, 8), name=f"ear_tip_{side}")
    return m


# Ces races se peignent avec le skin du joueur (texture 64x64) plutôt qu'avec leur propre texture.
SKIN_TEXTURED = {"elf"}


def dwarf():
    m = body("dwarf")
    beard = rgb("#8a5a32")

    def braided(s):
        s.fill(beard, 0.06)
        for y in range(0, s.h, 2):
            for x in range(s.w):
                if (x + y // 2) % 3 == 0:
                    s.set(x, y, shade(beard, 0.8))
    m.cube("head", (-4, -3, -4.7), (8, 3, 1), braided, name="beard")
    m.cube("head", (-3, 0, -4.6), (6, 3, 1), braided, name="beard_low")
    m.cube("head", (-1.5, 3, -4.5), (3, 2, 1), braided, name="beard_tip")
    m.cube("head", (-4, -4, -4.7), (8, 1, 1), solid(shade(beard, 0.9)), name="moustache")
    return m


def beastfolk():
    m = body("beastfolk")
    fur = rgb("#a8683a")
    for side, sx in (("right", -1), ("left", 1)):
        bone = m.bone(f"ear_{side}", "head", (sx * 2.6, -8, -0.5), rotation=(0, 0, sx * 0.15))
        m.cube(bone, (-1.5, -3, -0.5), (3, 3, 1), {"all": solid(fur, 0.05), "front": chain(solid(fur, 0.05),
                                                                                         lambda s: s.set(1, 1, rgb("#f0b0a0")))})
        m.cube(bone, (-0.5, -4, -0.5), (1, 1, 1), solid(shade(fur, 0.8)))
    tail = m.bone("tail", "body", (0, 11, 2), rotation=(-0.7, 0, 0))
    m.cube(tail, (-1, -1, 0), (2, 2, 6), solid(fur, 0.06))
    tip = m.bone("tail_tip", tail, (0, 0, 6), rotation=(0.5, 0, 0))
    m.cube(tip, (-1, -1, 0), (2, 2, 4), chain(solid(fur, 0.06), lambda s: s.rect(0, 0, s.w - 1, 1, rgb("#f4e8d8"))
                                               if s.face not in ("top", "bottom") else None))
    return m


def migurd():
    m = body("migurd")
    blue = rgb("#3a6ad0")
    for side, sx in (("right", -1), ("left", 1)):
        bone = m.bone(f"braid_{side}", "head", (sx * 4.3, -3, -2.2), rotation=(-0.1, 0, sx * -0.08))
        m.cube(bone, (-1, 0, -1), (2, 9, 2), chain(ch.hair(blue), lambda s: [s.set(x, y, shade(blue, 0.75))
                                                                             for y in range(1, s.h, 3) for x in range(s.w)]))
        m.cube(bone, (-1, 9, -1), (2, 1, 2), solid(rgb("#e8e8f0")), name=f"tie_{side}")
    return m


def superd():
    m = body("superd")
    m.cube("head", (-0.75, -7, -4.7), (1.5, 1.5, 0.6), ch.gem(rgb("#e01c2c")), name="jewel")
    return m


RACES = [elf, dwarf, beastfolk, migurd, superd]


def main():
    only = [a for a in sys.argv[1:] if not a.startswith("--")]
    BBMODELS.mkdir(parents=True, exist_ok=True)
    if "--export" not in sys.argv:
        for i, make in enumerate(RACES):
            if only and make.__name__ not in only:
                continue
            m = make()
            img = m.texture(200 + i)
            (BBMODELS / f"{m.name}.bbmodel").write_text(json.dumps(m.bbmodel(img)), encoding="utf-8")
            print(f"créé : {m.name}")
    for path in sorted(BBMODELS.glob("*.bbmodel")):
        if not only or path.stem in only:
            ch.export(path)
            if path.stem in SKIN_TEXTURED:
                out = ch.MODELS / f"{path.stem}.json"
                model = json.loads(out.read_text(encoding="utf-8"))
                model["texture"] = [64, 64]
                out.write_text(json.dumps(model, indent=1), encoding="utf-8")
                (ch.TEXTURES / f"{path.stem}.png").unlink(missing_ok=True)


if __name__ == "__main__":
    main()
