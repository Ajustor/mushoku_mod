"""Les créatures de fantasy et le camp gobelin : le totem (bloc, modèle, textures), la génération du camp,
le butin du camp et des créatures, et les noms.

    python tools/goblin_camp.py

Les modèles des créatures viennent de tools/monsters.py. Pixel art original.
"""
import json
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "mushoku"
DATA = ROOT / "src" / "main" / "resources" / "data" / "mushoku"


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes((json.dumps(data, indent=2, ensure_ascii=False) + "\n").encode("utf-8"))


def px(img, x, y, c):
    img.putpixel((x, y), tuple(c) + (255,))


def totem_wood():
    """Le bois du totem : du bois sombre et usé, des bandes de peinture verte et rouge."""
    rnd = random.Random(41)
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            k = 1 + (rnd.random() - 0.5) * 0.2 - (0.12 if x % 4 == 0 else 0)
            px(img, x, y, [int(c * k) for c in (92, 64, 40)])
    for y in (3, 4):
        for x in range(16):
            px(img, x, y, (70, 120, 50) if (x + y) % 5 else (50, 90, 36))
    for x in range(16):
        px(img, x, 11, (150, 40, 32))
    return img


def totem_face():
    """La face du totem : une tête de gobelin peinte en vert, des yeux rouges, des dents pointues."""
    img = totem_wood()
    green, dark, eye, tooth = (84, 130, 56), (44, 70, 30), (220, 40, 30), (230, 222, 196)
    for x in range(3, 13):
        for y in range(2, 14):
            px(img, x, y, green if (x * 3 + y) % 7 else (74, 118, 50))
    for x in range(3, 13):
        px(img, x, 5, dark)
    for x in (5, 10):
        px(img, x, 6, eye)
        px(img, x - 1 if x == 5 else x + 1, 6, eye)
    for x in (7, 8):
        px(img, x, 8, dark)
    for x in range(4, 12):
        px(img, x, 11, (50, 20, 16))
    for x in range(4, 12, 2):
        px(img, x, 10, tooth)
        px(img, x + 1, 12, tooth)
    # Les oreilles pointues, de part et d'autre.
    for y in (6, 7):
        px(img, 2, y, green)
        px(img, 13, y, green)
    px(img, 1, 6, green)
    px(img, 14, 6, green)
    return img


def entity_loot(pools):
    def pool(item, lo, hi, chance=None, player=False):
        p = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": item, "modifier": [
            {"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}},
            {"type": "minecraft:enchanted_count_increase", "enchantment": "minecraft:looting",
             "count": {"type": "minecraft:uniform", "min": 0, "max": 1}}]}]}
        conds = []
        if player:
            conds.append({"type": "minecraft:killed_by_player"})
        if chance:
            conds.append({"type": "minecraft:random_chance", "chance": chance})
        if conds:
            p["condition"] = conds[0] if len(conds) == 1 else {"type": "minecraft:all_of", "terms": conds}
        return p
    return {"type": "minecraft:entity", "pools": [pool(*p[:3], **p[3]) if len(p) > 3 else pool(*p) for p in pools]}


LOOT = {
    "goblin": [("minecraft:rotten_flesh", 0, 2), ("minecraft:stick", 0, 2), ("minecraft:gold_nugget", 0, 2, {"chance": 0.4})],
    "goblin_archer": [("minecraft:arrow", 0, 3), ("minecraft:string", 0, 2), ("minecraft:gold_nugget", 0, 2, {"chance": 0.3})],
    "goblin_shaman": [("minecraft:bone", 0, 2), ("minecraft:feather", 0, 2), ("minecraft:blaze_powder", 1, 1, {"chance": 0.3, "player": True}),
                      ("mushoku:magic_crystal", 1, 1, {"chance": 0.3, "player": True})],
    "hobgoblin": [("minecraft:iron_ingot", 1, 3), ("minecraft:emerald", 1, 3, {"player": True}), ("minecraft:rotten_flesh", 0, 2)],
    "treant": [("minecraft:oak_log", 2, 4), ("minecraft:stick", 1, 4), ("minecraft:oak_sapling", 0, 2),
               ("minecraft:apple", 0, 2), ("mushoku:magic_crystal", 1, 1, {"chance": 0.2, "player": True})],
    "ogre": [("minecraft:leather", 1, 3), ("minecraft:bone", 1, 3), ("minecraft:gold_ingot", 0, 2, {"player": True}),
             ("minecraft:emerald", 1, 2, {"chance": 0.5, "player": True})],
}


def chest_loot():
    def e(item, w, lo, hi):
        return {"type": "minecraft:item", "name": item, "weight": w,
                "modifier": {"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}}
    return {"type": "minecraft:chest", "pools": [
        {"rolls": {"type": "minecraft:uniform", "min": 4, "max": 7}, "entries": [
            e("minecraft:bread", 10, 1, 3), e("minecraft:rotten_flesh", 10, 2, 6), e("minecraft:arrow", 8, 4, 12),
            e("minecraft:gold_nugget", 8, 2, 8), e("minecraft:iron_nugget", 8, 2, 8), e("minecraft:leather", 6, 1, 4),
            e("minecraft:emerald", 5, 1, 4), e("minecraft:string", 6, 1, 4), e("minecraft:bone", 6, 1, 4),
            e("mushoku:magic_crystal", 3, 1, 2)]},
        {"rolls": 1, "entries": [
            {"type": "minecraft:empty", "weight": 6},
            {"type": "minecraft:item", "name": "minecraft:iron_sword", "weight": 2},
            {"type": "minecraft:item", "name": "minecraft:bow", "weight": 2},
            {"type": "minecraft:item", "name": "minecraft:golden_apple", "weight": 1}]},
    ]}


NAMES = {
    "goblin": ("Gobelin", "Goblin"),
    "goblin_archer": ("Archer gobelin", "Goblin Archer"),
    "goblin_shaman": ("Chaman gobelin", "Goblin Shaman"),
    "hobgoblin": ("Hobgobelin", "Hobgoblin"),
    "treant": ("Tréant", "Treant"),
    "ogre": ("Ogre", "Ogre"),
}
EGG_FR = {"goblin": "de gobelin", "goblin_archer": "d'archer gobelin", "goblin_shaman": "de chaman gobelin",
          "hobgoblin": "de hobgobelin", "treant": "de tréant", "ogre": "d'ogre"}


def main():
    tex = ASSETS / "textures" / "block"
    tex.mkdir(parents=True, exist_ok=True)
    totem_wood().save(tex / "goblin_totem.png")
    totem_face().save(tex / "goblin_totem_face.png")

    def faces(t, front=None):
        f = {d: {"texture": t} for d in ("north", "south", "east", "west", "up", "down")}
        if front:
            f["north"] = {"texture": front}
        return f

    # Le totem : un pieu, une traverse aux plumes, et la tête sculptée en haut, tournée vers le nord.
    write(ASSETS / "models" / "block" / "goblin_totem.json", {
        "parent": "minecraft:block/block",
        "textures": {"wood": "mushoku:block/goblin_totem", "face": "mushoku:block/goblin_totem_face",
                     "particle": "mushoku:block/goblin_totem"},
        "elements": [
            {"from": [6, 0, 6], "to": [10, 9, 10], "faces": faces("#wood")},
            {"from": [1, 6, 7], "to": [15, 8, 9], "faces": faces("#wood")},
            {"from": [4.5, 8, 4.5], "to": [11.5, 16, 11.5], "faces": faces("#wood", "#face")},
        ],
    })
    write(ASSETS / "blockstates" / "goblin_totem.json", {"variants": {"": {"model": "mushoku:block/goblin_totem"}}})
    write(ASSETS / "items" / "goblin_totem.json", {"model": {"type": "minecraft:model", "model": "mushoku:block/goblin_totem"}})

    write(DATA / "worldgen" / "feature" / "goblin_camp.json", {"type": "mushoku:goblin_camp"})
    write(DATA / "worldgen" / "placed_feature" / "goblin_camp.json", {"feature": "mushoku:goblin_camp", "placement": [
        {"type": "minecraft:rarity_filter", "chance": 160},
        {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"},
        {"type": "minecraft:biome"},
    ]})
    write(DATA / "loot_table" / "chests" / "goblin_camp.json", chest_loot())
    for name, pools in LOOT.items():
        write(DATA / "loot_table" / "entities" / f"{name}.json", entity_loot(pools))

    lang = {"fr_fr": {"block.mushoku.goblin_totem": "Totem gobelin"},
            "en_us": {"block.mushoku.goblin_totem": "Goblin Totem"}}
    for name, (fr, en) in NAMES.items():
        lang["fr_fr"][f"entity.mushoku.{name}"] = fr
        lang["en_us"][f"entity.mushoku.{name}"] = en
        lang["fr_fr"][f"item.mushoku.{name}_spawn_egg"] = f"Œuf d'apparition {EGG_FR[name]}"
        lang["en_us"][f"item.mushoku.{name}_spawn_egg"] = f"{en} Spawn Egg"
    for code, entries in lang.items():
        f = ASSETS / "lang" / f"{code}.json"
        raw = f.read_bytes().decode("utf-8")
        crlf = "\r\n" in raw
        d = json.loads(raw)
        d.update(entries)
        out = json.dumps(d, ensure_ascii=False, indent=2) + "\n"
        f.write_bytes((out.replace("\n", "\r\n") if crlf else out).encode("utf-8"))
    print("ok")


if __name__ == "__main__":
    main()
