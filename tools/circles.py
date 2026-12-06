"""Les cercles magiques : textures (pixel art original), modèles, états, butins, recettes et textes.

    python tools/circles.py
"""
import json
import math
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "mushoku"
DATA = ROOT / "src" / "main" / "resources" / "data" / "mushoku"

CIRCLES = {  # id : couleur, ingrédients en plus de la craie et du cristal, nombre obtenu
    "amplification_circle": ((255, 211, 92), ["minecraft:gold_ingot", "mushoku:magic_crystal"], 1),
    "seal_circle": ((255, 106, 122), ["minecraft:paper", "minecraft:redstone"], 1),
    "teleport_circle": ((127, 224, 255), ["minecraft:ender_pearl", "mushoku:magic_crystal"], 2),
}

TEXTS = {
    "fr_fr": {
        "item.mushoku.magic_chalk": "Craie magique",
        "block.mushoku.amplification_circle": "Cercle d'amplification",
        "block.mushoku.seal_circle": "Cercle de scellement",
        "block.mushoku.teleport_circle": "Cercle de téléportation",
        "circle.mushoku.amplification": "Les sorts lancés au centre de ce cercle sont plus forts et coûtent moins de mana.",
        "circle.mushoku.sealed": "%s est scellé dans le cercle. Touchez-le pour le libérer.",
        "circle.mushoku.seal_empty": "Le cercle est vide : lancez un sort en son centre pour l'y sceller.",
        "circle.mushoku.teleport_ready": "Tenez-vous au centre du cercle pour rejoindre son jumeau.",
        "circle.mushoku.teleport_unlinked": "Ce cercle n'a pas de jumeau : reliez-le à un autre avec une craie magique.",
        "circle.mushoku.link_first": "Cercle noté dans la craie. Touchez maintenant son jumeau avec la même craie.",
        "circle.mushoku.linked": "Les deux cercles sont reliés.",
        "circle.mushoku.link_lost": "Le cercle jumeau a disparu.",
    },
    "en_us": {
        "item.mushoku.magic_chalk": "Magic Chalk",
        "block.mushoku.amplification_circle": "Amplification Circle",
        "block.mushoku.seal_circle": "Sealing Circle",
        "block.mushoku.teleport_circle": "Teleportation Circle",
        "circle.mushoku.amplification": "Spells cast at the center of this circle are stronger and cost less mana.",
        "circle.mushoku.sealed": "%s is sealed in the circle. Touch it to release it.",
        "circle.mushoku.seal_empty": "The circle is empty: cast a spell at its center to seal it inside.",
        "circle.mushoku.teleport_ready": "Stand at the center of the circle to reach its twin.",
        "circle.mushoku.teleport_unlinked": "This circle has no twin: link it to another with magic chalk.",
        "circle.mushoku.link_first": "Circle noted in the chalk. Now touch its twin with the same chalk.",
        "circle.mushoku.linked": "The two circles are linked.",
        "circle.mushoku.link_lost": "The twin circle is gone.",
    },
}


def circle_texture(rgb):
    """Le centre du cercle, vu de dessus : un anneau de craie et une étoile, teintés de la couleur du cercle."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    chalk = (236, 232, 222, 255)
    tint = rgb + (255,)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if 6.2 <= d <= 7.4:
                img.putpixel((x, y), chalk)
            elif 3.0 <= d <= 3.8:
                img.putpixel((x, y), tint)
    for i in range(6):
        a = i * math.pi / 3
        for t in range(4, 7):
            x, y = round(7.5 + math.cos(a) * t), round(7.5 + math.sin(a) * t)
            img.putpixel((x, y), tint)
    img.putpixel((7, 7), tint)
    img.putpixel((8, 8), tint)
    return img


def chalk_texture():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    body, shade, tip = (240, 238, 230, 255), (200, 196, 186, 255), (150, 210, 255, 255)
    for i in range(9):
        x, y = 3 + i, 12 - i
        for dx, dy, col in ((0, 0, body), (1, 0, body), (0, -1, body), (1, 1, shade), (2, 0, shade)):
            if 0 <= x + dx < 16 and 0 <= y + dy < 16:
                img.putpixel((x + dx, y + dy), col)
    for x, y in ((11, 4), (12, 3), (12, 4), (13, 3)):
        img.putpixel((x, y), tip)
    return img


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def main():
    chalk_texture().save(ASSETS / "textures" / "item" / "magic_chalk.png")
    write(ASSETS / "models" / "item" / "magic_chalk.json",
          {"parent": "minecraft:item/generated", "textures": {"layer0": "mushoku:item/magic_chalk"}})
    write(ASSETS / "items" / "magic_chalk.json", {"model": {"type": "minecraft:model", "model": "mushoku:item/magic_chalk"}})
    write(DATA / "recipe" / "magic_chalk.json", {
        "type": "minecraft:crafting_shapeless", "category": "misc",
        "ingredients": ["minecraft:bone_meal", "minecraft:clay_ball", "mushoku:magic_crystal"],
        "result": {"id": "mushoku:magic_chalk", "count": 4}})

    for cid, (rgb, extra, count) in CIRCLES.items():
        circle_texture(rgb).save(ASSETS / "textures" / "block" / f"{cid}.png")
        write(ASSETS / "models" / "block" / f"{cid}.json", {
            "parent": "minecraft:block/carpet", "textures": {"wool": f"mushoku:block/{cid}", "particle": f"mushoku:block/{cid}"}})
        write(ASSETS / "models" / "item" / f"{cid}.json",
              {"parent": "minecraft:item/generated", "textures": {"layer0": f"mushoku:block/{cid}"}})
        write(ASSETS / "items" / f"{cid}.json", {"model": {"type": "minecraft:model", "model": f"mushoku:item/{cid}"}})
        write(ASSETS / "blockstates" / f"{cid}.json", {"variants": {"": {"model": f"mushoku:block/{cid}"}}})
        write(DATA / "loot_table" / "blocks" / f"{cid}.json", {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"mushoku:{cid}"}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        write(DATA / "recipe" / f"{cid}.json", {
            "type": "minecraft:crafting_shapeless", "category": "misc",
            "ingredients": ["mushoku:magic_chalk", "mushoku:magic_crystal"] + extra,
            "result": {"id": f"mushoku:{cid}", "count": count}})

    for code, texts in TEXTS.items():
        f = ASSETS / "lang" / f"{code}.json"
        d = json.loads(f.read_text(encoding="utf-8"))
        d.update(texts)
        f.write_text(json.dumps(d, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("ok")


if __name__ == "__main__":
    main()
