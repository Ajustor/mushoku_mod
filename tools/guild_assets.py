"""Les ressources de la guilde des aventuriers : le tableau (bloc, modèle, textures), la carte d'aventurier,
la recette et le butin du tableau.

    python tools/guild_assets.py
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
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def board_texture():
    """Le panneau : du liège piqué d'avis de quêtes (papiers clairs aux lignes d'encre), punaisés de rouge."""
    rnd = random.Random(5)
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            k = 1 + (rnd.random() - 0.5) * 0.25
            img.putpixel((x, y), tuple(int(c * k) for c in (168, 120, 76)) + (255,))
    notes = [(1, 1, 6, 6), (8, 2, 14, 7), (2, 9, 7, 14), (9, 9, 14, 14)]
    for i, (x0, y0, x1, y1) in enumerate(notes):
        paper = (236, 226, 196) if i % 2 == 0 else (224, 210, 170)
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                img.putpixel((x, y), paper + (255,))
        for y in range(y0 + 2, y1, 2):
            for x in range(x0 + 1, x1):
                if rnd.random() < 0.8:
                    img.putpixel((x, y), (90, 76, 64, 255))
        img.putpixel(((x0 + x1) // 2, y0), (190, 40, 40, 255))
    return img


def frame_texture():
    """Le cadre et les pieds : du bois sombre."""
    rnd = random.Random(6)
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            k = 1 + (rnd.random() - 0.5) * 0.18 + (0.08 if y % 5 == 0 else 0)
            img.putpixel((x, y), tuple(int(c * k) for c in (96, 66, 40)) + (255,))
    return img


def card_texture():
    """La carte d'aventurier : une plaque de cuivre gravée, un blason d'épée."""
    img = Image.new("RGBA", (16, 16))
    edge, plate, light, dark = (110, 64, 34), (196, 124, 70), (228, 168, 110), (140, 84, 44)
    for x in range(2, 14):
        for y in range(3, 13):
            img.putpixel((x, y), plate + (255,))
    for x in range(2, 14):
        img.putpixel((x, 3), light + (255,))
        img.putpixel((x, 12), edge + (255,))
    for y in range(3, 13):
        img.putpixel((2, y), light + (255,))
        img.putpixel((13, y), edge + (255,))
    # L'épée gravée, et des lignes de texte.
    for y in range(5, 11):
        img.putpixel((5, y), dark + (255,))
    for x in (4, 6):
        img.putpixel((x, 9), dark + (255,))
    for y in (5, 7, 9):
        for x in range(8, 12):
            img.putpixel((x, y), dark + (255,))
    return img


def main():
    tex = ASSETS / "textures"
    (tex / "block").mkdir(parents=True, exist_ok=True)
    board_texture().save(tex / "block" / "guild_board.png")
    frame_texture().save(tex / "block" / "guild_board_frame.png")
    card_texture().save(tex / "item" / "adventurer_card.png")

    # Le tableau : deux pieds, un cadre, un panneau de liège face au joueur (vers le nord avant rotation).
    def cube(frm, to, faces):
        return {"from": frm, "to": to, "faces": faces}

    def all_faces(t, uv=None):
        return {d: ({"texture": t, "uv": uv} if uv else {"texture": t}) for d in ("north", "south", "east", "west", "up", "down")}

    board_faces = all_faces("#frame")
    board_faces["north"] = {"texture": "#board"}
    board_faces["south"] = {"texture": "#board"}
    write(ASSETS / "models" / "block" / "guild_board.json", {
        "parent": "minecraft:block/block",
        "textures": {"board": "mushoku:block/guild_board", "frame": "mushoku:block/guild_board_frame",
                     "particle": "mushoku:block/guild_board_frame"},
        "elements": [
            cube([1, 0, 7], [3, 16, 9], all_faces("#frame")),
            cube([13, 0, 7], [15, 16, 9], all_faces("#frame")),
            cube([0, 4, 7.25], [16, 16, 8.75], board_faces),
            cube([0, 3, 6.5], [16, 4, 9.5], all_faces("#frame")),
        ],
    })
    write(ASSETS / "blockstates" / "guild_board.json", {"variants": {
        "facing=north": {"model": "mushoku:block/guild_board"},
        "facing=east": {"model": "mushoku:block/guild_board", "y": 90},
        "facing=south": {"model": "mushoku:block/guild_board", "y": 180},
        "facing=west": {"model": "mushoku:block/guild_board", "y": 270},
    }})
    write(ASSETS / "items" / "guild_board.json", {"model": {"type": "minecraft:model", "model": "mushoku:block/guild_board"}})
    write(ASSETS / "models" / "item" / "adventurer_card.json",
          {"parent": "minecraft:item/generated", "textures": {"layer0": "mushoku:item/adventurer_card"}})
    write(ASSETS / "items" / "adventurer_card.json", {"model": {"type": "minecraft:model", "model": "mushoku:item/adventurer_card"}})

    write(DATA / "recipe" / "guild_board.json", {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "pattern": ["PPP", "SES", "S S"],
        "key": {"P": "minecraft:paper", "S": "minecraft:stick", "E": "minecraft:emerald"},
        "result": {"id": "mushoku:guild_board", "count": 1},
    })
    write(DATA / "loot_table" / "blocks" / "guild_board.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "mushoku:guild_board"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    })

    lang = {
        "fr_fr": {
            "block.mushoku.guild_board": "Tableau de la guilde des aventuriers",
            "item.mushoku.adventurer_card": "Carte d'aventurier",
            "guild.mushoku.title": "Guilde des aventuriers",
            "guild.mushoku.intro": "Bienvenue à la guilde des aventuriers ! Inscrivez-vous pour recevoir votre carte "
                                   "d'aventurier. Vous commencerez au rang F. Chaque jour, le tableau propose des quêtes "
                                   "de votre rang et du rang au-dessus : chasse ou récolte. Chaque quête rendue rapporte "
                                   "des émeraudes et des points pour monter de rang, jusqu'au rang S.",
            "guild.mushoku.register": "S'inscrire",
            "guild.mushoku.registered": "Vous voilà aventurier de rang F. Voici votre carte !",
            "guild.mushoku.rank": "Rang %s",
            "guild.mushoku.next_rank": "Vers le rang %s",
            "guild.mushoku.completed": "Quêtes accomplies : %s",
            "guild.mushoku.board": "Quêtes du jour",
            "guild.mushoku.mine": "Mes quêtes (%s/%s)",
            "guild.mushoku.none": "Aucune quête en cours.",
            "guild.mushoku.take": "Prendre",
            "guild.mushoku.turn_in": "Rendre",
            "guild.mushoku.pay": "%s ◆",
            "guild.mushoku.quest.hunt": "Abattre %s × %s",
            "guild.mushoku.quest.gather": "Rapporter %s × %s",
            "guild.mushoku.hunt_progress": "%s : %s/%s",
            "guild.mushoku.hunt_done": "%s : %s/%s, quête accomplie ! Allez la rendre à la guilde.",
            "guild.mushoku.missing": "Il vous manque des objets pour « %s ».",
            "guild.mushoku.reward": "Quête rendue : %s. Récompense : %s émeraudes.",
            "guild.mushoku.rank_up": "Promotion ! Vous passez au %s.",
            "guild.mushoku.card.name": "Aventurier : %s",
            "guild.mushoku.card.rank": "%s",
        },
        "en_us": {
            "block.mushoku.guild_board": "Adventurers' Guild Board",
            "item.mushoku.adventurer_card": "Adventurer Card",
            "guild.mushoku.title": "Adventurers' Guild",
            "guild.mushoku.intro": "Welcome to the Adventurers' Guild! Register to receive your adventurer card. You "
                                   "start at rank F. Every day, the board offers quests of your rank and the rank above: "
                                   "hunting or gathering. Every quest turned in pays emeralds and points to climb the "
                                   "ranks, up to rank S.",
            "guild.mushoku.register": "Register",
            "guild.mushoku.registered": "You are now a rank F adventurer. Here is your card!",
            "guild.mushoku.rank": "Rank %s",
            "guild.mushoku.next_rank": "Toward rank %s",
            "guild.mushoku.completed": "Quests completed: %s",
            "guild.mushoku.board": "Today's quests",
            "guild.mushoku.mine": "My quests (%s/%s)",
            "guild.mushoku.none": "No quest in progress.",
            "guild.mushoku.take": "Take",
            "guild.mushoku.turn_in": "Turn in",
            "guild.mushoku.pay": "%s ◆",
            "guild.mushoku.quest.hunt": "Slay %s × %s",
            "guild.mushoku.quest.gather": "Bring %s × %s",
            "guild.mushoku.hunt_progress": "%s: %s/%s",
            "guild.mushoku.hunt_done": "%s: %s/%s, quest complete! Turn it in at the guild.",
            "guild.mushoku.missing": "You are missing items for \"%s\".",
            "guild.mushoku.reward": "Quest turned in: %s. Reward: %s emeralds.",
            "guild.mushoku.rank_up": "Promotion! You are now %s.",
            "guild.mushoku.card.name": "Adventurer: %s",
            "guild.mushoku.card.rank": "%s",
        },
    }
    for code, entries in lang.items():
        f = ASSETS / "lang" / f"{code}.json"
        d = json.loads(f.read_text(encoding="utf-8"))
        d.update(entries)
        f.write_text(json.dumps(d, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("ok")


if __name__ == "__main__":
    main()
