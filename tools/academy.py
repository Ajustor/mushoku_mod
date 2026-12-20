"""L'académie de magie : la grande académie isolée, et la petite école de magie des villages.

    python tools/academy.py

- L'académie (structure mushoku:magic_academy) : un bâtiment de pierre blanche à toit plat et sa tour d'entrée. Un
  couloir mène de la porte à la bibliothèque ; de part et d'autre, cinq salles de classe (une par école, chacune avec
  son professeur) et une salle d'étude. Au fond, la bibliothèque : des bibliothèques sculptées où sont rangés un tome
  de chaque sort du mod et tous les traités de théorie, une colonne par école, sous la bannière de sa couleur.
- L'école de magie des villages (mushoku:magic_school/<village>_<école>) : une salle de classe dans le style du village,
  un professeur, et deux bibliothèques sculptées avec les tomes débutants et intermédiaires de son école et les traités
  qui vont avec. Java l'ajoute aux maisons des villages (voir Academies).

Les sorts sont lus dans Spells.java : un sort ajouté au mod entre dans la bibliothèque à la prochaine génération (le test
AcademyTest vérifie qu'il n'en manque aucun).

Repère des modèles : x = profondeur (0 = le seuil, côté rue), y = hauteur (0 = le sol), z = largeur.
"""
import re
from pathlib import Path

import nbt
from nbt import Byte, Int
from guild_hall import DATA, STYLES, log, state, stairs, template, write_json

ROOT = Path(__file__).resolve().parent.parent
SPELLS_JAVA = ROOT / "src" / "main" / "java" / "com" / "ajustor" / "mushoku" / "magic" / "Spells.java"

# Les écoles des professeurs : leurs éléments, leurs traités, la couleur de leur bannière et de leur tapis.
SCHOOLS = {
    "fire": dict(elements=["FIRE"], theories=["fire"], color="red"),
    "water": dict(elements=["WATER"], theories=["water"], color="light_blue"),
    "wind": dict(elements=["WIND"], theories=["wind"], color="lime"),
    "earth": dict(elements=["EARTH"], theories=["earth"], color="brown"),
    "healing": dict(elements=["HEALING", "BARRIER", "DETOX"], theories=["healing", "barrier", "detox"], color="white"),
}
ATTACK = {"FIRE", "WATER", "WIND", "EARTH"}
THEORIES = ["introduction", "fire", "water", "wind", "earth", "healing", "barrier", "detox", "forms", "amplification"]
RANKS = ["BEGINNER", "INTERMEDIATE", "ADVANCED", "SAINT", "KING", "EMPEROR", "GOD", "RELIC"]


def spells():
    """Les sorts du mod, lus dans Spells.java : (id, élément, rang), triés par rang."""
    found = re.findall(r'add\("(\w+)", Element\.(\w+), SpellRank\.(\w+)', SPELLS_JAVA.read_text(encoding="utf-8"))
    return sorted(found, key=lambda s: RANKS.index(s[2]) if s[2] in RANKS else 99)


def tome(spell_id):
    return {"id": "mushoku:spell_tome", "count": Int(1), "components": {"mushoku:scroll_spell": spell_id}}


def theory(theory_id):
    return {"id": f"mushoku:theory_{theory_id}", "count": Int(1)}


def school_books(school, max_rank):
    """Les tomes d'une école jusqu'à ce rang, puis ses traités (l'introduction, les formes pour une école d'attaque)."""
    sc = SCHOOLS[school]
    books = [tome(i) for i, e, r in spells() if e in sc["elements"] and RANKS.index(r) <= RANKS.index(max_rank)]
    books.append(theory("introduction"))
    books += [theory(t) for t in sc["theories"]]
    if set(sc["elements"]) & ATTACK:
        books.append(theory("forms"))
    return books


def shelf(facing, books):
    """Une bibliothèque sculptée et ses six emplacements (l'état du bloc dit lesquels sont pleins)."""
    assert len(books) <= 6, books
    props = {f"slot_{i}_occupied": i < len(books) for i in range(6)}
    tag = {"id": "minecraft:chiseled_bookshelf", "last_interacted_slot": Int(-1),
           "Items": [dict(b, Slot=Byte(i)) for i, b in enumerate(books)]}
    return state("chiseled_bookshelf", facing=facing, **props), tag


def lantern(hanging=False):
    return state("lantern", hanging=hanging, waterlogged=False)


# ---- L'école de magie d'un village ------------------------------------------------------------

SCHOOL_SIZE = (13, 10, 11)


def village_school(style, school):
    """La salle de classe d'un village : murs du style du village, tableau noir au fond, le professeur à son pupitre,
    deux rangs de pupitres d'élèves, deux bibliothèques sculptées."""
    s = style
    color = SCHOOLS[school]["color"]
    blocks = {}

    def put(x, y, z, st, tag=None):
        blocks[(x, y, z)] = (st, tag)

    for x in range(SCHOOL_SIZE[0]):
        for y in range(1, SCHOOL_SIZE[1]):
            for z in range(SCHOOL_SIZE[2]):
                put(x, y, z, state("air"))
    for x in range(1, 13):
        for z in range(1, 10):
            wall = x in (1, 12) or z in (1, 9)
            put(x, 0, z, state(s["base"] if wall else s["floor"]))

    posts = {(1, 1), (1, 9), (12, 1), (12, 9), (5, 1), (9, 1), (5, 9), (9, 9)}
    windows = {(3, 1), (7, 1), (11, 1), (3, 9), (7, 9), (11, 9), (1, 3), (1, 7)}
    for x in range(1, 13):
        for z in range(1, 10):
            if not (x in (1, 12) or z in (1, 9)):
                continue
            for y in range(1, 5):
                if (x, z) in posts:
                    put(x, y, z, log(s, "y"))
                elif y == 1:
                    put(x, y, z, state(s["base"]))
                elif y == 4:
                    put(x, y, z, log(s, "x" if z in (1, 9) else "z"))
                elif (x, z) in windows:
                    put(x, y, z, state("glass_pane"))
                else:
                    put(x, y, z, state(s["planks"]))
            if z in (1, 9):
                put(x, 5, z, state(s["planks"]))
    # Le tableau noir, au fond, derrière le professeur.
    for z in range(3, 8):
        for y in (2, 3):
            put(12, y, z, state("black_concrete"))
    # La porte, et la bannière de l'école au-dessus.
    put(1, 1, 5, state(s["wood"] + "_door", facing="east", half="lower", hinge="left", open=False, powered=False))
    put(1, 2, 5, state(s["wood"] + "_door", facing="east", half="upper", hinge="left", open=False, powered=False))
    put(1, 3, 5, state(s["planks"]))
    put(0, 4, 5, state(color + "_wall_banner", facing="west"))
    for x in (1, 12):
        for y in range(5, 9):
            for z in range(y - 4, 15 - y):
                put(x, y, z, state(s["planks"]))
        put(x, 6, 5, state("glass_pane"))
    for x in range(0, 13):
        for i in range(5):
            put(x, 5 + i, i, stairs(s["roof"], "south"))
            put(x, 5 + i, 10 - i, stairs(s["roof"], "north"))
        put(x, 9, 5, log(s, "x"))
    put(4, 8, 5, lantern(hanging=True))
    put(9, 8, 5, lantern(hanging=True))

    # L'allée, aux couleurs de l'école.
    for x in range(2, 9):
        put(x, 1, 5, state(color + "_carpet"))
    # Deux rangs de pupitres, de part et d'autre de l'allée ; les élèves regardent le tableau.
    for desk_x in (4, 7):
        for z in (3, 4, 6, 7):
            put(desk_x, 1, z, state(s["wood"] + "_slab", type="top", waterlogged=False))
            put(desk_x - 1, 1, z, stairs(s["wood"], "west"))
    # Le pupitre du professeur, et ses bibliothèques de part et d'autre.
    put(9, 1, 5, state("lectern", facing="east", has_book=False, powered=False))
    books = school_books(school, "INTERMEDIATE")
    put(10, 1, 2, *shelf("south", books[:6]))
    put(10, 1, 8, *shelf("north", books[6:12]))
    for z in (2, 8):
        put(11, 1, z, state("bookshelf"))
        put(10, 2, z, state("bookshelf"))
        put(11, 2, z, state("bookshelf"))
    put(11, 3, 2, lantern())

    # L'entrée : le bloc puzzle qui se branche sur la rue, remplacé par une marche.
    put(0, 0, 5, state("jigsaw", orientation="west_up"), {
        "joint": "aligned", "name": "minecraft:building_entrance", "pool": "minecraft:empty",
        "target": "minecraft:building_entrance", "id": "minecraft:jigsaw",
        "final_state": f"minecraft:{s['base_stairs']}[facing=east,half=bottom,shape=straight,waterlogged=false]"})
    return blocks, [(f"professor_{school}", (10.5, 1.0, 5.5), 90.0)]


# ---- La grande académie -----------------------------------------------------------------------

ACADEMY_SIZE = (31, 19, 31)
WALL, PILLAR, PLINTH, ROOF = "calcite", "polished_deepslate", "stone_bricks", "deepslate_tiles"
# Les salles de classe : (école, x de début, côté) ; côté gauche z = 2..11, côté droit z = 19..28. La dernière salle
# de droite est la salle d'étude.
ROOMS = [("fire", 2, "left"), ("water", 8, "left"), ("wind", 14, "left"), ("earth", 2, "right"), ("healing", 8, "right"),
         (None, 14, "right")]


def academy():
    blocks = {}

    def put(x, y, z, st, tag=None):
        blocks[(x, y, z)] = (st, tag)

    X, Y, Z = ACADEMY_SIZE
    for x in range(X):
        for y in range(1, Y):
            for z in range(Z):
                put(x, y, z, state("air"))

    # Le sol : dalles dans le couloir, parquet dans les salles et la bibliothèque.
    for x in range(1, 30):
        for z in range(1, 30):
            outer = x in (1, 29) or z in (1, 29)
            floor = "polished_andesite" if 13 <= z <= 17 and x < 20 else ("spruce_planks" if x >= 20 else "dark_oak_planks")
            put(x, 0, z, state(PLINTH if outer else floor))

    def wall_column(x, z, top=6, window=False, pillar=False):
        for y in range(1, top + 1):
            if pillar:
                put(x, y, z, state(PILLAR, axis="y") if PILLAR.endswith("_log") else state(PILLAR))
            elif y == 1:
                put(x, y, z, state(PLINTH))
            elif y == top:
                put(x, y, z, state(PILLAR))
            elif window and 2 <= y <= 4:
                put(x, y, z, state("glass_pane"))
            else:
                put(x, y, z, state(WALL))

    # Les murs extérieurs : piliers sombres, fenêtres hautes.
    for x in range(1, 30):
        for z in range(1, 30):
            if not (x in (1, 29) or z in (1, 29)):
                continue
            along = z if x in (1, 29) else x
            pillar = along in (1, 7, 13, 19, 29) or (x in (1, 29) and along in (13, 17))
            window = along % 2 == 0 and along not in (14, 16) and not pillar
            wall_column(x, z, window=window, pillar=pillar)
    # Les murs intérieurs : entre le couloir et les salles (z = 12 et 18), entre les salles (x = 7, 13), et devant la
    # bibliothèque (x = 19), percés de portes.
    for x in range(2, 20):
        for z in (12, 18):
            wall_column(x, z, pillar=x in (7, 13, 19))
    for x in (7, 13, 19):
        for z in list(range(2, 12)) + list(range(19, 29)):
            wall_column(x, z)
    for x, z in [(4, 12), (10, 12), (16, 12), (4, 18), (10, 18), (16, 18)]:
        put(x, 1, z, state("air"))
        put(x, 2, z, state("air"))
    # Le couloir s'ouvre sur la bibliothèque par une grande arche.
    for z in range(13, 18):
        for y in range(1, 5):
            put(19, y, z, state("air"))
        put(19, 5, z, state(PILLAR))
        put(19, 6, z, state(PILLAR))

    # Le toit plat, ses créneaux.
    for x in range(1, 30):
        for z in range(1, 30):
            put(x, 7, z, state(ROOF))
            if (x in (1, 29) or z in (1, 29)) and (x + z) % 2 == 0:
                put(x, 8, z, state(ROOF))

    # La tour d'entrée, au-dessus de la porte, avec sa flèche.
    for y in range(8, 15):
        for x in range(1, 6):
            for z in range(13, 18):
                if x in (1, 5) or z in (13, 17):
                    corner = x in (1, 5) and z in (13, 17)
                    window = not corner and y in (10, 11) and (x == 3 or z == 15)
                    put(x, y, z, state(PILLAR if corner or y == 14 else ("glass_pane" if window else WALL)))
    for i, y in enumerate(range(15, 18)):
        for x in range(1 + i, 6 - i):
            for z in range(13 + i, 18 - i):
                edge = x in (1 + i, 5 - i) or z in (13 + i, 17 - i)
                if not edge:
                    put(x, y, z, state(ROOF))
                    continue
                facing = "east" if x == 1 + i else "west" if x == 5 - i else "south" if z == 13 + i else "north"
                put(x, y, z, stairs("deepslate_tile", facing))
    put(3, 18, 15, state("lightning_rod", facing="up", powered=False, waterlogged=False))
    put(0, 12, 15, state("blue_wall_banner", facing="west"))

    # L'entrée : une double porte sous une arche, deux bannières, deux lanternes.
    for z in (15, 16):
        put(1, 1, z, state("dark_oak_door", facing="east", half="lower", hinge="left" if z == 15 else "right", open=False,
                           powered=False))
        put(1, 2, z, state("dark_oak_door", facing="east", half="upper", hinge="left" if z == 15 else "right", open=False,
                           powered=False))
        put(1, 3, z, state("chiseled_stone_bricks"))
    put(1, 1, 14, state(PILLAR))
    put(1, 2, 14, state(PILLAR))
    put(0, 4, 14, state("blue_wall_banner", facing="west"))
    put(0, 4, 17, state("blue_wall_banner", facing="west"))
    for z in range(14, 18):
        put(0, 0, z, state("stone_brick_stairs", facing="east", half="bottom", shape="straight", waterlogged=False))

    # Le couloir : un tapis bleu jusqu'à la bibliothèque, des lanternes au plafond.
    for x in range(2, 20):
        put(x, 1, 15, state("blue_carpet"))
        put(x, 1, 16, state("blue_carpet"))
    for x in (4, 10, 16):
        put(x, 6, 15, lantern(hanging=True))

    people = []
    for school, x0, side in ROOMS:
        people += classroom(put, school, x0, side)
    library(put)
    return blocks, people


def classroom(put, school, x0, side):
    """Une salle de classe (x0..x0+4) : le professeur devant le tableau noir, du côté du mur extérieur, et deux rangs
    de pupitres tournés vers lui. La salle d'étude (school None) n'a que des tables."""
    left = side == "left"
    front, step = (1, 1) if left else (29, -1)      # le mur extérieur, et le sens qui s'en éloigne
    xc = x0 + 2
    put(xc, 6, front + 5 * step, lantern(hanging=True))
    if school is None:
        # La salle d'étude : deux tables, des bancs, des étagères.
        for z in (front + 3 * step, front + 7 * step):
            for x in (x0 + 1, x0 + 2, x0 + 3):
                put(x, 1, z, state("dark_oak_slab", type="top", waterlogged=False))
                put(x, 1, z - step, stairs("dark_oak", "north" if left else "south"))
                put(x, 1, z + step, stairs("dark_oak", "south" if left else "north"))
            put(x0 + 2, 2, z, lantern())
        for x in range(x0, x0 + 5):
            put(x, 1, front + step, state("bookshelf"))
            put(x, 2, front + step, state("bookshelf"))
        return []
    color = SCHOOLS[school]["color"]
    # Le tableau noir, dans le mur extérieur, et la bannière de l'école au-dessus.
    for x in range(xc - 1, xc + 2):
        for y in (2, 3):
            put(x, y, front, state("black_concrete"))
    put(xc, 5, front + step, state(color + "_wall_banner", facing="south" if left else "north"))
    # Le pupitre du professeur, un tapis à ses pieds.
    put(xc, 1, front + 2 * step, state("lectern", facing="north" if left else "south", has_book=False, powered=False))
    put(xc - 1, 1, front + step, state(color + "_carpet"))
    put(xc + 1, 1, front + step, state(color + "_carpet"))
    # Deux rangs de pupitres, une allée au milieu ; le dossier des chaises tourné vers le fond de la salle.
    for row in (4, 7):
        z = front + row * step
        for x in (x0, x0 + 1, x0 + 3, x0 + 4):
            put(x, 1, z, state("dark_oak_slab", type="top", waterlogged=False))
            put(x, 1, z + step, stairs("dark_oak", "south" if left else "north"))
        put(x0 + 2, 1, z, state(color + "_carpet"))
        put(x0 + 2, 1, z + step, state(color + "_carpet"))
    # Une étagère dans chaque coin du fond.
    for x in (x0, x0 + 4):
        put(x, 1, front + step, state("bookshelf"))
        put(x, 2, front + step, state("bookshelf"))
    yaw = 0.0 if left else 180.0
    return [(f"professor_{school}", (xc + 0.5, 1.0, front + step + 0.5), yaw)]


# Les colonnes de la bibliothèque, le long du mur du fond : (z, bannière, livres).
def library_columns():
    by_element = {}
    for i, e, r in spells():
        by_element.setdefault(e, []).append(tome(i))
    healing = by_element.get("HEALING", []) + by_element.get("BARRIER", []) + by_element.get("DETOX", [])
    theories = [theory(t) for t in THEORIES]
    columns = [
        (4, "red", by_element.get("FIRE", [])),
        (8, "light_blue", by_element.get("WATER", [])),
        (12, "lime", by_element.get("WIND", [])),
        (15, "purple", theories[:6] + [{"id": "mushoku:magic_textbook", "count": Int(1)}] + theories[6:]),
        (18, "brown", by_element.get("EARTH", [])),
        (22, "white", healing),
    ]
    known = {"FIRE", "WATER", "WIND", "EARTH", "HEALING", "BARRIER", "DETOX"}
    others = [tome(i) for i, e, r in spells() if e not in known]
    if others:
        columns.append((26, "gray", others))
    return columns


def library(put):
    """La bibliothèque : des bibliothèques sculptées au fond (une colonne par école, douze livres chacune au plus), des
    étagères sur les côtés, des tables de lecture."""
    for z in range(2, 29):
        for y in (1, 2, 3):
            put(28, y, z, state("bookshelf"))
    for x in range(20, 28):
        for z in (2, 28):
            for y in (1, 2, 3):
                put(x, y, z, state("bookshelf"))
    for z, banner, books in library_columns():
        assert len(books) <= 12, (z, len(books))
        put(28, 1, z, *shelf("west", books[:6]))
        put(28, 2, z, *shelf("west", books[6:12]))
        put(28, 4, z, state(banner + "_wall_banner", facing="west"))
    # Des rayonnages au milieu.
    for z0 in (5, 21):
        for z in range(z0, z0 + 4):
            for y in (1, 2):
                put(23, y, z, state("bookshelf"))
    # Les tables de lecture, et l'allée centrale.
    for z0 in (5, 21):
        for z in range(z0, z0 + 4):
            put(25, 1, z, state("spruce_slab", type="top", waterlogged=False))
            put(26, 1, z, stairs("spruce", "east"))
        put(25, 2, z0 + 1, lantern())
        put(25, 2, z0 + 3, state("candle", candles=3, lit=True, waterlogged=False))
    for x in range(20, 28):
        put(x, 1, 15, state("purple_carpet"))
    for x, z in [(21, 5), (21, 10), (21, 20), (21, 25), (25, 10), (25, 20), (24, 15)]:
        put(x, 6, z, lantern(hanging=True))


def main():
    out = DATA / "structure" / "magic_school"
    out.mkdir(parents=True, exist_ok=True)
    for village, style in STYLES.items():
        for school in SCHOOLS:
            nbt.save(out / f"{village}_{school}.nbt", nbt_template(*village_school(style, school), SCHOOL_SIZE))
        print(f"école : {village}")
    nbt.save(DATA / "structure" / "magic_academy.nbt", nbt_template(*academy(), ACADEMY_SIZE))
    write_json(DATA / "worldgen" / "template_pool" / "magic_academy.json", {
        "fallback": "minecraft:empty",
        "elements": [{"weight": 1, "element": {
            "element_type": "minecraft:legacy_single_pool_element", "location": "mushoku:magic_academy",
            "processors": "minecraft:empty", "projection": "rigid"}}],
    })
    write_json(DATA / "worldgen" / "structure" / "magic_academy.json", {
        "type": "minecraft:jigsaw",
        "biomes": "#mushoku:has_structure/magic_academy",
        "max_distance_from_center": 80,
        "project_start_to_heightmap": "WORLD_SURFACE_WG",
        "size": 1,
        "spawn_overrides": {},
        "start_height": {"absolute": 0},
        "start_pool": "mushoku:magic_academy",
        "step": "surface_structures",
        "terrain_adaptation": "beard_thin",
        "use_expansion_hack": False,
    })
    write_json(DATA / "worldgen" / "structure_set" / "magic_academies.json", {
        "structures": [{"structure": "mushoku:magic_academy", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 64, "separation": 24, "salt": 1273845921},
    })
    write_json(DATA / "tags" / "worldgen" / "biome" / "has_structure" / "magic_academy.json", {
        "values": ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:forest",
                   "minecraft:flower_forest", "minecraft:birch_forest"],
    })
    print("académie")


def nbt_template(blocks, people, size):
    t = template(blocks, people)
    t["size"] = [Int(v) for v in size]
    return t


if __name__ == "__main__":
    main()
