"""Les monstres de l'œuvre : modèles Blockbench et textures, comme les personnages (tools/characters.py).

    python tools/monsters.py            # (re)crée les .bbmodel puis les exporte
    python tools/monsters.py --export   # exporte seulement les .bbmodel (après des retouches dans Blockbench)

- blockbench/monsters/<id>.bbmodel : le modèle, à retoucher dans Blockbench (Entité moddée, UV en boîte).
- src/main/resources/assets/mushoku/monster_models/<id>.json : ce que lit le jeu.
- src/main/resources/assets/mushoku/textures/entity/monster/<id>.png : la texture.

Les os portent des noms que le jeu anime (client/monster/MonsterModel) : head, jaw, tail, leg_<front|back>_<right|left>,
neck_<n> et head_<n> (les têtes de l'hydre), spine (les piquants qui frémissent).
Les animaux se tournent vers -Z (le « front » des textures est leur face avant). Pixel art original.
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import characters as ch  # noqa: E402
from characters import rgb, shade, solid, chain  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
BBMODELS = ROOT / "blockbench" / "monsters"
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "mushoku"
ch.MODELS = ASSETS / "monster_models"
ch.TEXTURES = ASSETS / "textures" / "entity" / "monster"


def beast(name):
    m = ch.Model(name)
    m._shelf = [0, 0, 0]
    return m


def fur(base, back=None, belly=None, noise=0.06):
    """Un pelage : le dos plus sombre, le ventre plus clair, et du grain."""
    back = back or shade(base, 0.78)
    belly = belly or shade(base, 1.2)

    def paint(s):
        s.fill(base, noise)
        if s.face == "top":
            for x in range(s.w):
                for y in range(s.h):
                    if s.w // 2 - 1 <= x <= s.w // 2:
                        s.set(x, y, shade(back, 0.92))
                    elif abs(x - s.w / 2) < s.w / 3:
                        s.set(x, y, back)
        elif s.face == "bottom":
            s.fill(belly, noise)
        elif s.face in ("right", "left"):
            for x in range(s.w):
                s.set(x, 0, back)
                if s.h > 3:
                    s.set(x, 1, shade(base, 0.9))
                s.set(x, s.h - 1, belly)
    return paint


def eyes(color, y=1, spread=1, pupil=None):
    """Deux yeux sur la face avant (front) d'une tête."""
    def paint(s):
        for x in (spread, s.w - 1 - spread):
            s.set(x, y, color)
            if pupil:
                s.set(x, y + 1, pupil)
    return paint


def nose(color):
    def paint(s):
        s.set(s.w // 2, 0, color)
        if s.w > 2:
            s.set(s.w // 2 - 1, 0, color)
    return paint


def legs(m, coat, paw, x, front_z, back_z, top, length, w=2):
    for side, sx in (("right", -x), ("left", x)):
        for end, z in (("front", front_z), ("back", back_z)):
            bone = m.bone(f"leg_{end}_{side}", None, (sx, top, z))
            m.cube(bone, (-w / 2, 0, -w / 2), (w, length, w),
                   chain(fur(coat), lambda s, p=paw: s.rect(0, s.h - 2, s.w - 1, s.h - 1, shade(p, ch.FACE_LIGHT[s.face]))
                         if s.face not in ("top", "bottom") else None))


def canine(name, coat, eye, *, size=1.0, spikes=None, drool=None):
    """Un canidé : le coyote Pax et le loup acide partagent ce corps. size n'agit que sur les proportions
    (la taille finale se règle au rendu)."""
    m = beast(name)
    dark = shade(coat, 0.6)
    m.bone("body", None, (0, 13, 1))
    m.cube("body", (-3, -3, -7), (6, 6, 14), fur(coat))
    # Le poitrail, plus épais : l'allure d'un fauve.
    m.cube("body", (-3.5, -3.5, -8), (7, 7, 5), fur(coat))
    m.bone("head", None, (0, 10.5, -7))
    m.cube("head", (-3, -3.5, -5), (6, 6, 5), {"all": fur(coat), "front": chain(solid(coat, 0.05), eyes(eye, 1, 1, dark))})
    m.cube("head", (-1.5, -0.5, -9), (3, 2, 4), {"all": solid(shade(coat, 1.12), 0.04), "front": chain(solid(shade(coat, 1.1)), nose(rgb("#1c1416")))})
    m.bone("jaw", "head", (0, 1.5, -5))
    m.cube("jaw", (-1.5, 0, -4), (3, 1, 4), {"all": solid(shade(coat, 0.95)), "top": solid(rgb("#b84a4a"))})
    for side, sx in (("right", -2), ("left", 2)):
        m.bone(f"ear_{side}", "head", (sx, -3.5, -2))
        m.cube(f"ear_{side}", (-1, -2.5, -0.5), (2, 3, 1), {"all": solid(dark), "front": solid(shade(coat, 1.25))})
    m.bone("tail", None, (0, 11, 7), rotation=(-0.55, 0, 0))
    m.cube("tail", (-1, -1, 0), (2, 2, 9), chain(fur(coat), lambda s: s.rect(0, 0, s.w - 1, s.h - 1, shade(coat, 1.3)) if s.face == "back" else None))
    legs(m, coat, dark, 2, -5, 6, 16, 8)
    if spikes:
        # Une crête de piquants osseux le long de l'échine.
        m.bone("spine", "body", (0, -3, 0))
        for i, z in enumerate((-6, -3, 0, 3)):
            m.cube("spine", (-0.5, -2 - (i % 2), z), (1, 2 + (i % 2), 2), solid(spikes, 0.05), name=f"spike_{i}")
    if drool:
        # L'acide qui suinte des babines.
        m.cube("jaw", (-1, 1, -3.5), (2, 1, 1), solid(drool, 0.02), name="drool")
    return m


def pax_coyote():
    """Le coyote Pax : un canidé du continent démon d'environ deux mètres, qui chasse en meutes de
    dizaines de bêtes. Pelage fauve et poussiéreux, dos brun, yeux jaunes."""
    return canine("pax_coyote", rgb("#b08a5a"), rgb("#f0c040"))


def acid_wolf():
    """Le loup acide (rang C) : un grand loup de plus de trois mètres qui crache un liquide corrosif.
    Pelage gris-vert sombre, piquants d'os sur l'échine, yeux et bave d'un vert acide."""
    return canine("acid_wolf", rgb("#4a5648"), rgb("#9cff3c"), spikes=rgb("#d8d0b8"), drool=rgb("#9cff3c"))


def rock_turtle():
    """La tortue de roche géante : une carapace de pierre couverte de mousse, où l'on trouve de petites
    pierres magiques. Lente, presque impossible à percer."""
    m = beast("rock_turtle")
    stone, moss, skin = rgb("#7a7670"), rgb("#5f7a3a"), rgb("#8a7a5a")
    crystal = rgb("#5ad0f0")

    def rocky(s):
        s.fill(stone, 0.12)
        for x in range(0, s.w, 3):
            for y in range(0, s.h, 3):
                if (x * 7 + y * 3) % 5 == 0:
                    s.set(x, y, shade(stone, 0.7))
        if s.face == "top":
            for x in range(s.w):
                for y in range(s.h):
                    if (x * 5 + y * 11) % 7 < 2:
                        s.set(x, y, shade(moss, 1 + ((x + y) % 3) * 0.06))
    m.bone("shell", None, (0, 13, 0))
    m.cube("shell", (-8, -5, -9), (16, 7, 18), rocky)
    m.cube("shell", (-6, -8, -7), (12, 3, 14), rocky)
    m.cube("shell", (-3, -10, -4), (6, 2, 8), rocky)
    # Les pierres magiques qui percent la carapace.
    for i, (x, z, h) in enumerate(((-5, -4, 3), (3, 2, 4), (-2, 5, 2))):
        m.cube("shell", (x, -8 - h, z), (2, h, 2), {"all": solid(crystal, 0.05), "top": solid(shade(crystal, 1.3))},
               name=f"crystal_{i}")
    m.bone("belly", None, (0, 15, 0))
    m.cube("belly", (-7, 0, -8), (14, 2, 16), solid(rgb("#c8b890"), 0.05))
    m.bone("head", None, (0, 15, -9))
    m.cube("head", (-2.5, -2, -6), (5, 4, 6), {"all": solid(skin, 0.08), "front": chain(solid(skin, 0.06), eyes(rgb("#1a1410"), 1, 1))})
    m.cube("head", (-2, -3, -4), (4, 1, 3), solid(stone, 0.1))  # un casque de pierre
    m.bone("jaw", "head", (0, 2, -2))
    m.cube("jaw", (-2, 0, -4), (4, 1, 4), solid(shade(skin, 0.85)))
    m.bone("tail", None, (0, 15, 9), rotation=(-0.3, 0, 0))
    m.cube("tail", (-1, -1, 0), (2, 2, 4), solid(skin, 0.08))
    legs(m, skin, shade(skin, 0.7), 5.5, -6, 6, 17, 7, w=4)
    return m


def manatite_hydra():
    """L'hydre de manatite, gardienne du labyrinthe de téléportation : un corps massif aux écailles de
    manatite, qui absorbent la magie, et neuf têtes qui repoussent si l'on ne cautérise pas la plaie."""
    m = beast("manatite_hydra")
    scale, sheen, belly = rgb("#3c4a5c"), rgb("#8a6ad8"), rgb("#8a9aa8")

    def scales(s):
        s.fill(scale, 0.06)
        for x in range(s.w):
            for y in range(s.h):
                if (x + 2 * y) % 4 == 0:
                    s.set(x, y, shade(scale, 0.8))
                elif (x * 3 + y * 5) % 11 == 0:
                    s.set(x, y, sheen)
        if s.face == "bottom":
            s.fill(belly, 0.05)
    m.bone("body", None, (0, 13, 2))
    m.cube("body", (-8, -6, -10), (16, 11, 20), scales)
    m.bone("tail", None, (0, 11, 12), rotation=(-0.25, 0, 0))
    m.cube("tail", (-3, -3, 0), (6, 6, 10), scales)
    m.bone("tail_tip", "tail", (0, 0, 10))
    m.cube("tail_tip", (-1.5, -1.5, 0), (3, 3, 8), scales)
    legs(m, scale, shade(scale, 0.6), 6, -5, 8, 18, 6, w=5)
    # Neuf longs cous en éventail, chacun avec sa tête.
    eye = rgb("#ffd24a")
    for i in range(9):
        k = i - 4
        x = k * 1.7
        bone = m.bone(f"neck_{i}", None, (x, 9, -8),
                      rotation=(0.3 + (4 - abs(k)) * 0.05, 0, k * 0.21))
        m.cube(bone, (-1.25, -14, -1.25), (2.5, 14, 2.5), scales)
        head = m.bone(f"head_{i}", bone, (0, -14, 0), rotation=(-0.35, 0, -k * 0.16))
        m.cube(head, (-2, -2.5, -5), (4, 4, 6), {"all": scales, "front": chain(solid(scale, 0.06), eyes(eye, 0, 0))})
        m.cube(head, (-1.5, 1.5, -5), (3, 1, 4), solid(shade(scale, 0.75)))
    return m


MONSTERS = [pax_coyote, acid_wolf, rock_turtle, manatite_hydra]
EGGS = {"pax_coyote": ("#b08a5a", "#5a4026"), "acid_wolf": ("#4a5648", "#9cff3c"),
        "rock_turtle": ("#7a7670", "#5ad0f0"), "manatite_hydra": ("#3c4a5c", "#8a6ad8")}


def main():
    only = [a for a in sys.argv[1:] if not a.startswith("--")]
    BBMODELS.mkdir(parents=True, exist_ok=True)
    if "--export" not in sys.argv:
        for i, make in enumerate(MONSTERS):
            if only and make.__name__ not in only:
                continue
            m = make()
            img = m.texture(100 + i)
            (BBMODELS / f"{m.name}.bbmodel").write_text(json.dumps(m.bbmodel(img)), encoding="utf-8")
            print(f"créé : {m.name}")
            ch.spawn_egg(m.name, *EGGS[m.name])
    for path in sorted(BBMODELS.glob("*.bbmodel")):
        if not only or path.stem in only:
            ch.export(path)


if __name__ == "__main__":
    main()
