"""Le hall de la guilde des aventuriers : un modèle de structure (.nbt) par style de village, et la version isolée.

    python tools/guild_hall.py

Le hall s'ouvre sur la rue par un bloc puzzle « building_entrance », comme les maisons des villages (Java l'ajoute à
leurs pools, voir GuildHalls). Dedans : un comptoir et sa réceptionniste, des étagères, le tableau des quêtes, deux
tables d'aventuriers. Le même modèle sert seul, dans les biomes des villages (structures mushoku:guild_hall_<village>).

Repère du modèle : x = profondeur (0 = le seuil, côté rue ; murs de 1 à 12), y = hauteur (0 = le sol), z = largeur
(murs en 1 et 9, débord du toit en 0 et 10). Le bloc puzzle est en (0, 0, 5) et regarde vers -x.
"""
import json
from pathlib import Path

import nbt
from nbt import Byte, Double, Float, Int

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src" / "main" / "resources" / "data" / "mushoku"
DATA_VERSION = 5023  # Minecraft 26.3
SIZE = (13, 10, 11)

STYLES = {
    "plains": dict(log="oak_log", planks="oak_planks", floor="spruce_planks", roof="spruce", base="cobblestone",
                   base_stairs="cobblestone_stairs", wood="oak", carpet="red", processors="minecraft:mossify_10_percent"),
    "desert": dict(log="cut_sandstone", planks="smooth_sandstone", floor="jungle_planks", roof="smooth_sandstone",
                   base="sandstone", base_stairs="sandstone_stairs", wood="jungle", carpet="orange", processors="minecraft:empty"),
    "savanna": dict(log="acacia_log", planks="acacia_planks", floor="oak_planks", roof="acacia", base="cobblestone",
                    base_stairs="cobblestone_stairs", wood="acacia", carpet="yellow", processors="minecraft:empty"),
    "snowy": dict(log="spruce_log", planks="spruce_planks", floor="spruce_planks", roof="spruce", base="stone_bricks",
                  base_stairs="stone_brick_stairs", wood="spruce", carpet="light_blue", processors="minecraft:empty"),
    "taiga": dict(log="spruce_log", planks="spruce_planks", floor="spruce_planks", roof="dark_oak", base="cobblestone",
                  base_stairs="cobblestone_stairs", wood="spruce", carpet="green", processors="minecraft:mossify_10_percent"),
}


def state(block, **props):
    return ("minecraft:" + block if ":" not in block else block, tuple(sorted((k, str(v).lower()) for k, v in props.items())))


def log(style, axis):
    """Un poteau ou une poutre ; un bloc sans axe (grès taillé) reste tel quel."""
    return state(style["log"], axis=axis) if style["log"].endswith("_log") else state(style["log"])


def stairs(name, facing, half="bottom"):
    return state(name + "_stairs" if not name.endswith("_stairs") else name, facing=facing, half=half, shape="straight",
                 waterlogged="false")


def build(style):
    s = style
    blocks = {}  # (x, y, z) -> (état, nbt de bloc ou None)

    def put(x, y, z, st, tag=None):
        blocks[(x, y, z)] = (st, tag)

    # De l'air dans tout le volume au-dessus du sol : le terrain et la végétation s'effacent.
    for x in range(SIZE[0]):
        for y in range(1, SIZE[1]):
            for z in range(SIZE[2]):
                put(x, y, z, state("air"))

    # Le sol : fondation sous les murs, plancher dedans.
    for x in range(1, 13):
        for z in range(1, 10):
            wall = x in (1, 12) or z in (1, 9)
            put(x, 0, z, state(s["base"] if wall else s["floor"]))

    # Les murs : soubassement de pierre, colombages, fenêtres, une poutre en haut.
    posts = {(1, 1), (1, 9), (12, 1), (12, 9), (5, 1), (9, 1), (5, 9), (9, 9), (12, 5)}
    windows = {(3, 1), (7, 1), (11, 1), (3, 9), (7, 9), (11, 9), (12, 3), (12, 7), (1, 3), (1, 7)}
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
    # La porte, et la bannière de la guilde au-dessus.
    put(1, 1, 5, state(s["wood"] + "_door", facing="east", half="lower", hinge="left", open="false", powered="false"))
    put(1, 2, 5, state(s["wood"] + "_door", facing="east", half="upper", hinge="left", open="false", powered="false"))
    put(1, 3, 5, state(s["planks"]))
    put(0, 4, 5, state(s["carpet"] + "_wall_banner", facing="west"))

    # Les pignons, jusque sous le faîte, avec un œil-de-bœuf.
    for x in (1, 12):
        for y in range(5, 9):
            for z in range(y - 4, 15 - y):
                put(x, y, z, state(s["planks"]))
        put(x, 6, 5, state("glass_pane"))
    # Le toit à deux pans, qui déborde sur le seuil.
    for x in range(0, 13):
        for i in range(5):
            put(x, 5 + i, i, stairs(s["roof"], "south"))
            put(x, 5 + i, 10 - i, stairs(s["roof"], "north"))
        put(x, 9, 5, log(s, "x"))

    # Un chemin de tapis de la porte au comptoir.
    for x in range(2, 8):
        put(x, 1, 5, state(s["carpet"] + "_carpet"))
    # Le comptoir, ouvert au bout pour la réceptionniste ; une lanterne dessus.
    counter = state("stripped_" + s["log"], axis="z") if s["log"].endswith("_log") else state(s["log"])
    for z in range(2, 8):
        put(8, 1, z, counter)
    put(8, 2, 2, state("lantern", hanging="false", waterlogged="false"))
    # Derrière : étagères, un tonneau et sa lanterne.
    for z in (2, 3, 4, 6, 7, 8):
        for y in (1, 2):
            put(11, y, z, state("bookshelf"))
    put(11, 1, 5, state("barrel", facing="west", open="false"))
    put(11, 2, 5, state("lantern", hanging="false", waterlogged="false"))
    # Le tableau des quêtes, face à l'entrée.
    put(7, 1, 2, state("mushoku:guild_board", facing="west"))
    # Deux tables d'aventuriers, leurs chaises, leurs lanternes.
    for z in (3, 7):
        put(3, 1, z, state(s["wood"] + "_slab", type="top", waterlogged="false"))
        put(2, 1, z, stairs(s["wood"], "west"))
        put(4, 1, z, stairs(s["wood"], "east"))
        put(3, 2, z, state("lantern", hanging="false", waterlogged="false"))

    # L'entrée : le bloc puzzle qui se branche sur la rue, remplacé par une marche.
    put(0, 0, 5, state("jigsaw", orientation="west_up"), {
        "joint": "aligned", "name": "minecraft:building_entrance", "pool": "minecraft:empty",
        "target": "minecraft:building_entrance", "id": "minecraft:jigsaw",
        "final_state": f"minecraft:{s['base_stairs']}[facing=east,half=bottom,shape=straight,waterlogged=false]"})

    # Le personnel : la réceptionniste derrière son comptoir, deux aventuriers près des tables.
    people = [("guild_receptionist", (10.5, 1.0, 4.5), 90.0), ("adventurer_swordsman", (5.5, 1.0, 3.5), 200.0),
              ("adventurer_mage", (5.5, 1.0, 7.5), 340.0)]
    return blocks, people


def template(blocks, people):
    palette, index = [], {}
    out = []
    for pos in sorted(blocks, key=lambda p: (p[1], p[2], p[0])):
        st, tag = blocks[pos]
        if st not in index:
            index[st] = len(palette)
            entry = {"id": st[0]}
            if st[1]:
                entry["properties"] = dict(st[1])
            palette.append(entry)
        b = {"pos": [Int(v) for v in pos], "state": Int(index[st])}
        if tag:
            b["nbt"] = tag
        out.append(b)
    entities = []
    for kind, (x, y, z), yaw in people:
        entities.append({
            "pos": [Double(x), Double(y), Double(z)],
            "blockPos": [Int(int(x)), Int(int(y)), Int(int(z))],
            "nbt": {"id": f"mushoku:{kind}", "PersistenceRequired": Byte(1), "Rotation": [Float(yaw), Float(0.0)],
                    "Pos": [Double(x), Double(y), Double(z)]},
        })
    return {"size": [Int(v) for v in SIZE], "entities": entities, "blocks": out, "palette": palette,
            "DataVersion": Int(DATA_VERSION)}


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


def main():
    (DATA / "structure" / "guild_hall").mkdir(parents=True, exist_ok=True)
    for village, style in STYLES.items():
        nbt.save(DATA / "structure" / "guild_hall" / f"{village}.nbt", template(*build(style)))
        # La version isolée : une structure d'une seule pièce, le hall de ce village.
        write_json(DATA / "worldgen" / "template_pool" / "guild_hall" / f"{village}.json", {
            "fallback": "minecraft:empty",
            "elements": [{"weight": 1, "element": {
                "element_type": "minecraft:legacy_single_pool_element", "location": f"mushoku:guild_hall/{village}",
                "processors": style["processors"], "projection": "rigid"}}],
        })
        write_json(DATA / "worldgen" / "structure" / f"guild_hall_{village}.json", {
            "type": "minecraft:jigsaw",
            "biomes": f"#minecraft:has_structure/village_{village}",
            "max_distance_from_center": 80,
            "project_start_to_heightmap": "WORLD_SURFACE_WG",
            "size": 1,
            "spawn_overrides": {},
            "start_height": {"absolute": 0},
            "start_pool": f"mushoku:guild_hall/{village}",
            "step": "surface_structures",
            "terrain_adaptation": "beard_thin",
            "use_expansion_hack": False,
        })
        print(f"hall : {village}")
    write_json(DATA / "worldgen" / "structure_set" / "guild_halls.json", {
        "structures": [{"structure": f"mushoku:guild_hall_{v}", "weight": 1} for v in STYLES],
        "placement": {"type": "minecraft:random_spread", "spacing": 40, "separation": 12, "salt": 1844157236},
    })


if __name__ == "__main__":
    main()
