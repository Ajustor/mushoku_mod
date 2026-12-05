"""Le continent démon : une dimension à part, avec ses biomes, son sol et ses habitants.

Le script écrit les données du monde dans src/main/resources/data/mushoku :
    dimension/demon_continent.json             la dimension et la répartition des biomes
    dimension_type/demon_continent.json        son ciel et ses règles (copiés de l'Overworld)
    worldgen/noise_settings/demon_continent.json  le relief de l'Overworld, avec le sol du continent
    worldgen/material_rule/demon_continent*.json  le sol de chaque biome
    worldgen/biome/demon_*.json                les cinq biomes

    python tools/demon_continent.py
"""
import copy
import json
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src" / "main" / "resources" / "data" / "mushoku"
JAR = next((ROOT / ".gradle" / "loom-cache" / "minecraftMaven" / "net" / "minecraft").glob("minecraft-common-*/*/*.jar"))


def vanilla(path):
    with zipfile.ZipFile(JAR) as z:
        return json.loads(z.read("data/minecraft/" + path))


def write(path, data):
    f = DATA / path
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


# --- Le sol --------------------------------------------------------------------------------------

def block(name):
    return {"type": "minecraft:block", "result_state": name}


def cond(if_true, then_run):
    return {"type": "minecraft:condition", "if_true": if_true, "then_run": then_run}


def seq(*rules):
    return {"type": "minecraft:sequence", "sequence": list(rules)}


def biome_is(*names):
    return {"type": "minecraft:biome", "biome_is": [f"mushoku:{n}" for n in names]}


def noise(lo, hi):
    return {"type": "minecraft:noise_threshold", "noise": "minecraft:surface", "min_threshold": lo, "max_threshold": hi}


def material_rules():
    # Le dessus du sol, biome par biome.
    floor = seq(
        # Les terres désolées : sable rouge, terre stérile et argile cuite, en bandes.
        cond(biome_is("demon_wastes"), seq(
            cond(noise(-0.3, 0.1), block("minecraft:coarse_dirt")),
            cond(noise(0.45, 0.9), block("minecraft:terracotta")),
            cond("minecraft:not_underwater", block("minecraft:red_sand")),
            block("minecraft:gravel"))),
        # Les hauts plateaux : roche volcanique nue.
        cond(biome_is("demon_highlands"), seq(
            cond(noise(-0.2, 0.25), block("minecraft:blackstone")),
            cond(noise(0.5, 1.0), block("minecraft:basalt")),
            block("minecraft:tuff"))),
        # La forêt démoniaque : humus et mousse sous les arbres sombres.
        cond(biome_is("demon_forest"), seq(
            cond("minecraft:not_underwater", seq(
                cond(noise(0.3, 1.0), block("minecraft:podzol")),
                block("minecraft:grass_block"))),
            block("minecraft:dirt"))),
        # La mer et ses rivages.
        cond(biome_is("demon_sea"), seq(
            cond(noise(-0.2, 0.3), block("minecraft:sand")),
            block("minecraft:gravel"))),
        # Le royaume démoniaque et tout le reste : de l'herbe.
        cond("minecraft:not_underwater", block("minecraft:grass_block")),
        block("minecraft:dirt"),
    )
    # Juste en dessous.
    under = seq(
        cond(biome_is("demon_wastes"), seq(
            cond(noise(-0.5, 0.0), block("minecraft:red_terracotta")),
            block("minecraft:terracotta"))),
        cond(biome_is("demon_highlands"), block("minecraft:tuff")),
        cond(biome_is("demon_sea"), block("minecraft:sand")),
        block("minecraft:dirt"),
    )
    surface = seq(
        cond("minecraft:on_floor", floor),
        cond("minecraft:under_floor", under),
    )
    write("worldgen/material_rule/demon_continent/surface.json", surface)
    write("worldgen/material_rule/demon_continent.json", seq(
        "minecraft:bedrock_floor",
        cond({"type": "minecraft:above_preliminary_surface"}, "mushoku:demon_continent/surface"),
        "minecraft:overworld/underground",
    ))


# --- Les biomes ----------------------------------------------------------------------------------

ORES = vanilla("worldgen/biome/badlands.json")["features"][6] + ["mushoku:ore_magic_crystal", "mushoku:ore_magic_crystal_deep"]


def spawns(monsters, creatures=()):
    def entry(kind, weight, lo, hi):
        return {"type": kind, "weight": weight, "count": lo if lo == hi else
                {"type": "minecraft:uniform", "min_inclusive": lo, "max_inclusive": hi}}
    return {
        "argument": {
            "spawn_costs": {},
            "spawns_by_category": {
                "ambient": [entry("minecraft:bat", 10, 8, 8)],
                "creature": [entry(*c) for c in creatures],
                "monster": [entry(*m) for m in monsters],
            },
        },
        "modifier": "overlay",
    }


COMMON_MONSTERS = [
    ("minecraft:spider", 80, 2, 4), ("minecraft:zombie", 60, 2, 4), ("minecraft:skeleton", 80, 2, 4),
    ("minecraft:enderman", 10, 1, 2), ("mushoku:demon_brute", 60, 1, 2),
]


def biome(name, *, temperature, downfall, sky, fog, water, grass=None, foliage=None, vegetation, monsters,
          creatures=(), particles=None, precipitation=False, music="minecraft:music.overworld.badlands"):
    features = [[], ["minecraft:lake_lava_underground", "minecraft:lake_lava_surface"], ["minecraft:amethyst_geode"],
                ["minecraft:monster_room", "minecraft:monster_room_deep"], [], [], ORES, [],
                ["minecraft:spring_water", "minecraft:spring_lava"], vegetation, ["minecraft:freeze_top_layer"]]
    effects = {"water_color": water}
    if grass:
        effects["grass_color"] = grass
    if foliage:
        effects["foliage_color"] = foliage
        effects["dry_foliage_color"] = foliage
    attributes = {
        "minecraft:audio/background_music": {"default": {"max_delay": 24000, "min_delay": 12000, "sound": music}},
        "minecraft:gameplay/creature_world_gen_spawn_probability": 0.05,
        "minecraft:gameplay/natural_mob_spawns": spawns(monsters, creatures),
        "minecraft:visual/sky_color": sky,
        "minecraft:visual/fog_color": fog,
        "minecraft:visual/water_fog_color": "#1a1030",
    }
    if particles:
        attributes["minecraft:visual/ambient_particles"] = {
            "argument": [{"particle": {"type": particles[0]}, "probability": particles[1]}], "modifier": "append"}
    write(f"worldgen/biome/{name}.json", {
        "attributes": attributes,
        "carvers": ["minecraft:cave", "minecraft:cave_extra_underground", "minecraft:canyon"],
        "downfall": downfall,
        "effects": effects,
        "features": features,
        "has_precipitation": precipitation,
        "temperature": temperature,
    })


def biomes():
    # Les terres désolées : un ciel rouille, la poussière dans l'air, des démons partout.
    biome("demon_wastes", temperature=2.0, downfall=0.0, sky="#b07a6a", fog="#c89a80", water="#6a3a5a",
          grass="#8a6a4a", foliage="#7a5a3a",
          vegetation=["minecraft:forest_rock", "minecraft:patch_dead_bush_badlands", "minecraft:patch_dry_grass_badlands",
                      "minecraft:patch_grass_badlands"],
          monsters=COMMON_MONSTERS + [("minecraft:husk", 80, 2, 4)],
          creatures=[("mushoku:demon_warrior", 4, 1, 2)],
          particles=("minecraft:white_ash", 0.02))
    # Les hauts plateaux : roche noire, vent froid.
    biome("demon_highlands", temperature=0.6, downfall=0.2, sky="#8a7aa0", fog="#9a90b0", water="#4a3a6a",
          grass="#6a7a5a", foliage="#5a6a4a",
          vegetation=["minecraft:forest_rock", "minecraft:patch_dead_bush_2", "minecraft:patch_grass_badlands",
                      "minecraft:trees_badlands"],
          monsters=COMMON_MONSTERS,
          creatures=[("mushoku:demon_warrior", 3, 1, 2)],
          particles=("minecraft:ash", 0.01), music="minecraft:music.overworld.stony_peaks")
    # La forêt démoniaque : arbres sombres, champignons géants, feuillage violet.
    biome("demon_forest", temperature=0.7, downfall=0.8, sky="#7a6a9a", fog="#6a5a8a", water="#3a2a6a",
          grass="#5a4a7a", foliage="#6a3a8a", precipitation=True,
          vegetation=["minecraft:glow_lichen", "minecraft:dark_forest_vegetation", "minecraft:patch_grass_forest",
                      "minecraft:brown_mushroom_normal", "minecraft:red_mushroom_normal"],
          monsters=COMMON_MONSTERS,
          creatures=[("mushoku:migurd", 6, 2, 4)],
          particles=("minecraft:spore_blossom_air", 0.004), music="minecraft:music.overworld.forest")
    # Le royaume démoniaque : des prairies mauves où vivent les Migurd et les guerriers démons.
    biome("demon_kingdom", temperature=0.8, downfall=0.4, sky="#9a8ac0", fog="#b0a0d0", water="#4a4a9a",
          grass="#7a6aa0", foliage="#7a5aa0", precipitation=True,
          vegetation=["minecraft:patch_tall_grass_2", "minecraft:trees_plains", "minecraft:flower_plains",
                      "minecraft:patch_grass_plain", "minecraft:patch_berry_common"],
          monsters=COMMON_MONSTERS,
          creatures=[("mushoku:migurd", 10, 2, 4), ("mushoku:demon_warrior", 6, 1, 3)],
          music="minecraft:music.overworld.meadow")
    # La mer qui entoure le continent.
    biome("demon_sea", temperature=0.6, downfall=0.5, sky="#8a8ab0", fog="#8a8ab0", water="#2a2a6a", precipitation=True,
          vegetation=["minecraft:seagrass_cold", "minecraft:kelp_cold"],
          monsters=[("minecraft:drowned", 100, 1, 1)], music="minecraft:music.overworld.badlands")


# --- La dimension --------------------------------------------------------------------------------

def point(biome_name, temperature=(-1, 1), humidity=(-1, 1), continentalness=(-0.19, 1), erosion=(-1, 1)):
    return {"biome": f"mushoku:{biome_name}", "parameters": {
        "temperature": list(temperature), "humidity": list(humidity), "continentalness": list(continentalness),
        "erosion": list(erosion), "weirdness": [-1, 1], "depth": 0, "offset": 0}}


def dimension():
    dim_type = vanilla("dimension_type/overworld.json")
    attrs = dim_type["attributes"]
    attrs["minecraft:visual/sky_color"] = "#9a8ac0"
    attrs["minecraft:visual/fog_color"] = "#b0a0d0"
    attrs["minecraft:visual/cloud_color"] = "#ccd8c0e8"
    attrs["minecraft:gameplay/nether_portal_spawns_piglin"] = False
    write("dimension_type/demon_continent.json", dim_type)

    settings = copy.deepcopy(vanilla("worldgen/noise_settings/overworld.json"))
    settings["material_rule"] = "mushoku:demon_continent"
    write("worldgen/noise_settings/demon_continent.json", settings)

    land = (-0.19, 1)
    write("dimension/demon_continent.json", {
        "type": "mushoku:demon_continent",
        "generator": {
            "type": "minecraft:noise",
            "settings": "mushoku:demon_continent",
            "biome_source": {"type": "minecraft:multi_noise", "biomes": [
                point("demon_sea", continentalness=(-1.2, -0.19)),
                # Les reliefs les plus marqués (érosion faible) : les hauts plateaux.
                point("demon_highlands", continentalness=land, erosion=(-1, -0.4)),
                # Chaud et sec : les terres désolées.
                point("demon_wastes", temperature=(0.1, 1), humidity=(-1, 0.2), continentalness=land, erosion=(-0.4, 1)),
                # Humide : la forêt.
                point("demon_forest", humidity=(0.2, 1), continentalness=land, erosion=(-0.4, 1)),
                # Tempéré et sec : le royaume.
                point("demon_kingdom", temperature=(-1, 0.1), humidity=(-1, 0.2), continentalness=land, erosion=(-0.4, 1)),
            ]},
        },
    })


if __name__ == "__main__":
    material_rules()
    biomes()
    dimension()
    print("ok")
