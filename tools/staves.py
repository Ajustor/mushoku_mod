"""Les baguettes et bâtons inspirés de l'anime : modèles 3D sur la palette staff_parts.png.

Pour chaque objet, le script écrit le modèle du jeu (models/item/<id>.json), sa définition
(items/<id>.json) et la source Blockbench (blockbench/<id>.bbmodel), qu'on peut retoucher puis
réexporter depuis Blockbench. Il ajoute aussi à la palette les teintes qui lui manquent.

    python tools/staves.py
"""
import base64
import copy
import io
import json
import math
import random
import uuid
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "mushoku"
PALETTE = ASSETS / "textures" / "item" / "staff_parts.png"
BLOCKBENCH = ROOT / "blockbench"

# Les cases de la palette (coordonnées UV sur 16, chaque case fait 2×2).
SW = {
    "wood": (0, 0), "wood_dark": (2, 0), "leather": (4, 0), "ebony": (6, 0),
    "cream": (8, 0), "cream_dark": (10, 0), "silver": (12, 0), "silver_dark": (14, 0),
    "gold": (0, 2), "gold_dark": (2, 2), "red": (4, 2), "red_dark": (6, 2),
    "cyan": (8, 2), "cyan_light": (10, 2), "blue": (12, 2), "blue_light": (14, 2),
    "magenta": (0, 4), "pink": (2, 4), "white": (4, 4), "grey": (6, 4),
    # Nouvelles teintes.
    "sea": (8, 4), "aqua": (10, 4), "birch": (12, 4), "green": (14, 4),
    "root": (0, 6), "violet": (2, 6), "navy": (4, 6), "jade": (6, 6),
}
NEW_COLOURS = {
    "sea": (28, 63, 158), "aqua": (143, 240, 255), "birch": (216, 196, 154), "green": (79, 143, 58),
    "root": (74, 50, 34), "violet": (106, 63, 176), "navy": (44, 58, 92), "jade": (47, 184, 160),
}


def paint_palette():
    img = Image.open(PALETTE).convert("RGBA")
    rnd = random.Random(3)
    for name, colour in NEW_COLOURS.items():
        u, v = SW[name]
        for x in range(u * 2, u * 2 + 4):
            for y in range(v * 2, v * 2 + 4):
                k = 1 + (rnd.random() - 0.5) * 0.12
                img.putpixel((x, y), tuple(max(0, min(255, int(c * k))) for c in colour) + (255,))
    img.save(PALETTE)
    return img


def box(name, swatch, x0, y0, z0, x1, y1, z1, rot=None):
    """Un cube ; rot = (axe, angle, origine) pour l'incliner."""
    return {"name": name, "swatch": swatch, "from": [x0, y0, z0], "to": [x1, y1, z1], "rot": rot}


def col(name, swatch, r, y0, y1):
    """Un cube centré sur l'axe du bâton, de demi-largeur r."""
    return box(name, swatch, 8 - r, y0, 8 - r, 8 + r, y1, 8 + r)


def ring(prefix, swatch, cy, radius, thick, z0, z1, n=8):
    """Un anneau vertical (plan XY) de n segments, comme celui du bâton de mage."""
    out = []
    seg = 2 * radius * math.tan(math.pi / n) + thick * 0.4
    for i in range(n):
        a = 2 * math.pi * i / n
        cx, cyy = 8 + radius * math.cos(a), cy + radius * math.sin(a)
        deg = round(math.degrees(a)) % 180
        # Les segments sont dessinés horizontaux puis tournés vers leur place sur l'anneau.
        if deg in (0,):
            b = box(f"{prefix}_{i}", swatch, cx - thick / 2, cyy - seg / 2, z0, cx + thick / 2, cyy + seg / 2, z1)
        elif deg == 90:
            b = box(f"{prefix}_{i}", swatch, cx - seg / 2, cyy - thick / 2, z0, cx + seg / 2, cyy + thick / 2, z1)
        else:
            angle = 45 if deg == 135 else -45
            b = box(f"{prefix}_{i}", swatch, cx - seg / 2, cyy - thick / 2, z0, cx + seg / 2, cyy + thick / 2, z1,
                    rot=("z", angle, [cx, cyy, 8]))
        out.append(b)
    return out


# --- Baguettes -------------------------------------------------------------------------------

def graduation_wand():
    """La baguette que le maître offre à l'élève qui a fini son apprentissage (Roxy en donne une à
    Rudeus) : bois clair, poignée de cuir, une pierre magique bleue dans une coupelle dorée."""
    return [
        col("pommel", "wood_dark", 0.7, 0, 1),
        col("grip", "leather", 0.6, 1, 5),
        col("grip_band", "gold", 0.68, 3, 3.4),
        col("collar", "gold", 0.7, 5, 5.5),
        col("shaft", "wood", 0.45, 5.5, 13),
        col("shaft_tip", "wood", 0.36, 13, 14.5),
        col("cup", "gold", 0.62, 14.5, 15),
        col("gem", "cyan", 0.52, 15, 16.3),
        col("gem_tip", "cyan_light", 0.3, 16.3, 17),
    ]


def ranoa_wand():
    """La baguette des élèves de l'université de magie de Ranoa : ébène, bagues d'argent, la
    pierre tenue par trois griffes."""
    parts = [
        col("pommel", "silver", 0.72, 0, 0.9),
        col("grip", "navy", 0.6, 0.9, 5),
        col("guard", "silver", 0.9, 5, 5.6),
        col("shaft", "ebony", 0.45, 5.6, 14),
        col("band_1", "silver", 0.55, 8, 8.4),
        col("band_2", "silver", 0.52, 11, 11.4),
        col("head", "silver", 0.6, 14, 14.6),
        col("gem", "blue", 0.55, 14.6, 16.2),
        col("gem_tip", "blue_light", 0.3, 16.2, 16.9),
    ]
    for k, (dx, dz) in enumerate(((0.75, 0), (-0.4, 0.65), (-0.4, -0.65))):
        parts.append(box(f"claw_{k}", "silver_dark", 8 + dx - 0.18, 14.4, 8 + dz - 0.18, 8 + dx + 0.18, 15.8,
                         8 + dz + 0.18))
    return parts


# --- Bâtons ----------------------------------------------------------------------------------

def aqua_heartia():
    """Aqua Heartia, le bâton offert à Rudeus pour ses dix ans par la famille Boreas : un bois
    sombre noueux dont les branches enserrent une grosse pierre magique d'un bleu profond."""
    parts = [
        col("butt", "root", 0.75, -3.5, -2.5),
        col("shaft", "wood_dark", 0.5, -2.5, 21),
        col("knot_1", "root", 0.62, 1, 1.8),
        col("grip", "leather", 0.72, 5, 10),
        col("grip_band_1", "silver", 0.8, 4.6, 5),
        col("grip_band_2", "silver", 0.8, 10, 10.4),
        col("knot_2", "root", 0.62, 14, 15),
        col("crown", "root", 0.85, 20, 21.2),
        col("gem", "sea", 1.45, 22.2, 26.4),
        col("gem_core", "aqua", 0.8, 22.9, 25.7),
        col("gem_tip", "blue_light", 0.55, 26.4, 27.6),
        col("gem_base", "sea", 0.7, 21.2, 22.2),
    ]
    # Quatre branches qui montent en s'écartant, puis se referment sur la pierre.
    for k, (sx, sz) in enumerate(((1, 0), (-1, 0), (0, 1), (0, -1))):
        def at(off, y0, y1, w=0.34):
            cx, cz = 8 + sx * off, 8 + sz * off
            return cx - w, y0, cz - w, cx + w, y1, cz + w
        parts.append(box(f"branch_{k}_low", "wood_dark", *at(1.15, 20.6, 23)))
        parts.append(box(f"branch_{k}_mid", "root", *at(1.75, 22.6, 25.6)))
        parts.append(box(f"branch_{k}_top", "wood_dark", *at(1.25, 25.4, 27.4, 0.3)))
    # Une gemme plus petite enchâssée en haut du manche.
    parts.append(box("inlay", "aqua", 7.6, 17, 7.35, 8.4, 18, 8.65))
    return parts


def roxy_staff():
    """Le bâton de Roxy : un long bâton de bois clair dont la tête s'enroule en crosse autour
    d'une pierre magique bleue."""
    return [
        col("butt", "gold_dark", 0.7, -4, -3),
        col("shaft", "wood", 0.5, -3, 25),
        col("band_1", "gold", 0.62, 2, 2.5),
        col("grip", "leather", 0.68, 6, 11),
        col("band_2", "gold", 0.62, 16, 16.5),
        col("collar", "gold", 0.7, 20.5, 21.2),
        # La crosse : le bois monte, tourne vers la droite et redescend en spirale autour de la pierre.
        box("crook_1", "wood", 7.4, 25, 7.4, 8.6, 27.4, 8.6),
        box("crook_2", "wood", 8.2, 26.4, 7.45, 11.2, 27.6, 8.55),
        box("crook_3", "wood", 10.4, 23, 7.45, 11.6, 27, 8.55),
        box("crook_4", "wood_dark", 9.2, 22.2, 7.5, 11, 23.4, 8.5),
        box("crook_curl", "wood_dark", 9.0, 22.8, 7.55, 9.8, 24, 8.45),
        box("gem", "blue", 8.7, 23.8, 7.1, 10.5, 26.2, 8.9),
        box("gem_glow", "blue_light", 9.15, 24.4, 6.95, 9.9, 25.4, 9.05),
        # Un ruban noué sous la crosse.
        box("ribbon", "blue", 7.35, 19.6, 7.35, 8.65, 20.3, 8.65),
        box("ribbon_tail", "blue", 8.5, 17.6, 7.7, 8.9, 19.8, 8.3),
    ]


def healer_staff():
    """Un bâton de guérisseuse, comme celui de Zenith au temps des Crocs du Loup noir : bois
    blanc, bagues d'or, un anneau d'or autour d'une pierre de jade."""
    parts = [
        col("butt", "gold", 0.7, -3.5, -2.5),
        col("shaft", "cream", 0.5, -2.5, 20.5),
        col("band_1", "gold", 0.62, 3, 3.5),
        col("grip", "cream_dark", 0.68, 5, 10),
        col("band_2", "gold", 0.62, 10, 10.5),
        col("band_3", "gold", 0.62, 15.5, 16),
        col("collar", "gold", 0.78, 20, 21.2),
        col("gem", "jade", 1.0, 22.6, 25.4),
        col("gem_core", "white", 0.45, 23.4, 24.6),
        col("cross_v", "gold", 0.22, 27.6, 30),
        box("cross_h", "gold", 7.0, 28.6, 7.78, 9.0, 29.1, 8.22),
    ]
    parts += ring("ring", "gold", 24, 2.6, 0.7, 7.65, 8.35)
    return parts


# --- Objets d'étude ----------------------------------------------------------------------------

def magic_crystal():
    """Un cristal de mana : un grand prisme bleu clair à pointe, deux éclats penchés à ses pieds."""
    return [
        box("root", "blue", 7, 0, 7, 9, 1, 9),
        box("prism", "cyan", 6.5, 1, 6.5, 9.5, 10.5, 9.5),
        box("tip", "cyan_light", 7, 10.5, 7, 9, 12.5, 9),
        box("tip_point", "cyan_light", 7.5, 12.5, 7.5, 8.5, 13.6, 8.5),
        box("glint", "white", 7.1, 4, 9.5, 7.7, 9, 9.7),
        box("glint_back", "cyan_light", 8.3, 3, 6.3, 8.9, 8, 6.5),
        box("shard_left", "blue", 4.4, 0.5, 7.2, 6.2, 6.5, 8.8, rot=("z", 22.5, [5.3, 0.5, 8])),
        box("shard_left_tip", "cyan", 4.8, 6.5, 7.5, 5.8, 7.8, 8.5, rot=("z", 22.5, [5.3, 0.5, 8])),
        box("shard_right", "blue", 9.9, 0.5, 7.4, 11.4, 5, 8.6, rot=("z", -22.5, [10.6, 0.5, 8])),
        box("shard_right_tip", "cyan", 10.2, 5, 7.6, 11.1, 6, 8.4, rot=("z", -22.5, [10.6, 0.5, 8])),
    ]


def magic_textbook():
    """Le manuel de magie de la maison Greyrat, celui où Rudeus apprend seul : couverture de cuir
    bleu, tranche dorée, un sceau d'or serti d'une pierre et un fermoir."""
    parts = [
        box("cover_front", "sea", 3, 1, 8.8, 13, 15, 9.5),
        box("cover_back", "sea", 3, 1, 6.5, 13, 15, 7.2),
        box("spine", "navy", 2.4, 1, 6.5, 3.2, 15, 9.5),
        box("pages", "cream", 3.2, 1.5, 7.2, 12.6, 14.5, 8.8),
        box("pages_line", "cream_dark", 3.2, 1.5, 7.9, 12.65, 14.5, 8.1),
        box("seal", "gold", 6.4, 6.4, 9.5, 9.6, 9.6, 9.7),
        box("seal_gem", "cyan", 7.3, 7.3, 9.7, 8.7, 8.7, 9.85),
        box("clasp", "gold", 12.5, 7.2, 6.3, 13.5, 8.8, 9.7),
        box("spine_band_1", "gold", 2.2, 3, 6.4, 3.3, 3.6, 9.6),
        box("spine_band_2", "gold", 2.2, 12.4, 6.4, 3.3, 13, 9.6),
    ]
    for k, (x0, y0) in enumerate(((11.8, 13.8), (11.8, 1))):
        parts.append(box(f"corner_{k}", "gold", x0, y0, 9.5, 13, y0 + 1.2, 9.65))
    return parts


SMALL_DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, -25, 0], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
    "firstperson_lefthand": {"rotation": [0, -25, 0], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
    "ground": {"translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "gui": {"rotation": [20, -30, 0], "scale": [1, 1, 1]},
    "head": {"translation": [0, 13, 7], "scale": [1, 1, 1]},
    "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
}

WAND_DISPLAY = json.load(open(ASSETS / "models" / "item" / "wand.json"))["display"]
STAFF_DISPLAY = json.load(open(ASSETS / "models" / "item" / "mage_staff.json"))["display"]

ITEMS = {
    "graduation_wand": (graduation_wand, WAND_DISPLAY),
    "ranoa_wand": (ranoa_wand, WAND_DISPLAY),
    "aqua_heartia": (aqua_heartia, STAFF_DISPLAY),
    "roxy_staff": (roxy_staff, STAFF_DISPLAY),
    "healer_staff": (healer_staff, STAFF_DISPLAY),
    "magic_crystal": (magic_crystal, SMALL_DISPLAY),
    "magic_textbook": (magic_textbook, SMALL_DISPLAY),
}


def r5(v):
    return round(v, 5)


def faces(swatch, bb):
    u, v = SW[swatch]
    face = {"uv": [u, v, u + 2, v + 2], "texture": 0 if bb else "#0"}
    return {d: dict(face) for d in ("north", "east", "south", "west", "up", "down")}


def java_model(parts, display):
    elements = []
    for p in parts:
        e = {"name": p["name"], "from": [r5(x) for x in p["from"]], "to": [r5(x) for x in p["to"]]}
        if p["rot"]:
            axis, angle, origin = p["rot"]
            e["rotation"] = {"angle": angle, "axis": axis, "origin": [r5(x) for x in origin]}
        e["faces"] = faces(p["swatch"], False)
        elements.append(e)
    return {"credit": "Made with Blockbench",
            "textures": {"0": "mushoku:item/staff_parts", "particle": "mushoku:item/staff_parts"},
            "elements": elements, "display": display}


def bb_model(name, parts, display, palette_png):
    template = json.load(open(BLOCKBENCH / "wand.bbmodel"))
    base = template["elements"][0]
    model = copy.deepcopy(template)
    model["name"] = name
    model["elements"] = []
    model["outliner"] = []
    for p in parts:
        e = copy.deepcopy(base)
        e["name"] = p["name"]
        e["from"] = [r5(x) for x in p["from"]]
        e["to"] = [r5(x) for x in p["to"]]
        if p["rot"]:
            axis, angle, origin = p["rot"]
            e["rotation"] = [0, 0, 0]
            e["rotation"]["xyz".index(axis)] = angle
            e["origin"] = [r5(x) for x in origin]
        else:
            e.pop("rotation", None)
            e["origin"] = [8, 8, 8]
        e["faces"] = faces(p["swatch"], True)
        e["uuid"] = str(uuid.uuid4())
        model["elements"].append(e)
        model["outliner"].append(e["uuid"])
    model["display"] = display
    for t in model["textures"]:
        if "source" in t:
            t["source"] = palette_png
    return model


def main():
    img = paint_palette()
    buf = io.BytesIO()
    img.save(buf, "PNG")
    palette_png = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()
    for name, (build, display) in ITEMS.items():
        parts = build()
        (ASSETS / "models" / "item" / f"{name}.json").write_text(
            json.dumps(java_model(parts, display), indent="\t"), encoding="utf-8")
        (ASSETS / "items" / f"{name}.json").write_text(json.dumps(
            {"model": {"type": "minecraft:model", "model": f"mushoku:item/{name}"}}, indent=2) + "\n", encoding="utf-8")
        (BLOCKBENCH / f"{name}.bbmodel").write_text(json.dumps(bb_model(name, parts, display, palette_png)),
                                                     encoding="utf-8")
        print(name, len(parts), "cubes")


if __name__ == "__main__":
    main()
