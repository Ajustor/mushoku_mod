"""Les progrès du mod : un arbre qui guide le joueur de sa naissance au rang de Saint.

Les critères « done » sont accordés par le code (registry/MkAdvancements) ; seul le continent démon
utilise un déclencheur du jeu.

    python tools/advancements.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src" / "main" / "resources" / "data" / "mushoku" / "advancement"
LANG = ROOT / "src" / "main" / "resources" / "assets" / "mushoku" / "lang"

# id : (parent, icône, cadre, FR titre, FR description, EN titre, EN description)
TREE = {
    "root": (None, "mushoku:apprentice_staff", "task",
             "Mushoku Tensei", "Une seconde vie commence. Cette fois, vous ne la gâcherez pas.",
             "Mushoku Tensei", "A second life begins. This time, you won't waste it."),
    "choose_race": ("root", "minecraft:player_head", "task",
                    "Né de nouveau", "Choisissez votre race",
                    "Born Again", "Choose your race"),
    "first_spell": ("choose_race", "mushoku:magic_crystal", "task",
                    "Premier sort", "Lancez un sort en récitant son incantation",
                    "First Spell", "Cast a spell by reciting its incantation"),
    "student": ("first_spell", "mushoku:roxy_staff", "task",
                "Un maître", "Recevez l'enseignement de Roxy, Zenith, Sylphie ou Rudeus",
                "A Master", "Be taught by Roxy, Zenith, Sylphie or Rudeus"),
    "graduate": ("student", "mushoku:graduation_wand", "goal",
                 "Diplômé", "Terminez le programme d'un maître",
                 "Graduate", "Finish a master's curriculum"),
    "silent_cast": ("first_spell", "minecraft:amethyst_shard", "goal",
                    "Muei", "Lancez un sort sans incantation",
                    "Silent Casting", "Cast a spell without an incantation"),
    "mastered": ("silent_cast", "minecraft:enchanted_book", "goal",
                 "Maîtrise parfaite", "Maîtrisez entièrement un sort",
                 "Perfect Mastery", "Fully master a spell"),
    "saint_spell": ("mastered", "mushoku:saint_staff", "challenge",
                    "Rang de Saint", "Lancez un sort de rang Saint ou plus",
                    "Saint Rank", "Cast a Saint-rank spell or higher"),
    "theory": ("first_spell", "mushoku:theory_introduction", "task",
               "Théorie", "Étudiez un traité de magie",
               "Theory", "Study a magic treatise"),
    "create_spell": ("theory", "minecraft:writable_book", "goal",
                     "Inventeur", "Composez votre propre sort dans le grimoire",
                     "Inventor", "Compose your own spell in the grimoire"),
    "circle": ("theory", "mushoku:amplification_circle", "task",
               "Cercle magique", "Faites agir un cercle magique",
               "Magic Circle", "Make a magic circle work"),
    "teleport": ("circle", "mushoku:teleport_circle", "goal",
                 "Ailleurs", "Traversez un cercle de téléportation",
                 "Elsewhere", "Travel through a teleportation circle"),
    "scribe": ("create_spell", "mushoku:blank_scroll", "goal",
               "Transmettre", "Transcrivez un sort sur un parchemin pour le partager",
               "Passing It On", "Transcribe a spell onto a scroll to share it"),
    "adventurer": ("choose_race", "mushoku:adventurer_card", "task",
                   "Aventurier", "Inscrivez-vous à la guilde des aventuriers",
                   "Adventurer", "Register at the Adventurers' Guild"),
    "rank_a": ("adventurer", "mushoku:aqua_heartia", "challenge",
               "Rang A", "Atteignez le rang A à la guilde",
               "Rank A", "Reach rank A at the guild"),
    "swordsman": ("choose_race", "minecraft:iron_sword", "task",
                  "Escrimeur", "Apprenez une technique d'épée auprès d'un maître",
                  "Swordsman", "Learn a sword technique from a master"),
    "sword_of_light": ("swordsman", "minecraft:diamond_sword", "challenge",
                       "Épée de lumière", "Touchez un ennemi avec l'Épée de lumière",
                       "Sword of Light", "Hit an enemy with the Sword of Light"),
    "demon_continent": ("adventurer", "mushoku:ship_ticket", "goal",
                        "Continent démon", "Traversez la mer jusqu'au continent démon",
                        "Demon Continent", "Cross the sea to the Demon Continent"),
    "story": ("choose_race", "minecraft:writable_book", "task",
              "Une histoire à raconter", "Menez à bien une quête confiée par un personnage",
              "A Tale to Tell", "Complete a quest given by a character"),
    "labyrinth": ("story", "mushoku:manatite_hydra_spawn_egg", "challenge",
                  "Le labyrinthe de téléportation", "Abattez l'hydre de manatite pour Paul",
                  "The Teleport Labyrinth", "Slay the Manatite Hydra for Paul"),
    "demon_eye": ("demon_continent", "minecraft:ender_eye", "challenge",
                  "Œil démoniaque", "Recevez un œil démoniaque de Kishirika",
                  "Demon Eye", "Receive a demon eye from Kishirika"),
}


def main():
    fr_path, en_path = LANG / "fr_fr.json", LANG / "en_us.json"
    fr = json.loads(fr_path.read_text(encoding="utf-8"))
    en = json.loads(en_path.read_text(encoding="utf-8"))
    for aid, (parent, icon, frame, frt, frd, ent, end) in TREE.items():
        key = f"advancements.mushoku.{aid}"
        fr[key + ".title"], fr[key + ".description"] = frt, frd
        en[key + ".title"], en[key + ".description"] = ent, end
        if aid == "root":
            criteria = {"done": {"trigger": "minecraft:tick"}}
        elif aid == "demon_continent":
            criteria = {"done": {"trigger": "minecraft:changed_dimension", "conditions": {"to": "mushoku:demon_continent"}}}
        else:
            criteria = {"done": {"trigger": "minecraft:impossible"}}
        display = {
            "icon": {"id": icon},
            "title": {"translate": key + ".title"},
            "description": {"translate": key + ".description"},
            "frame": frame,
            "show_toast": aid != "root",
            "announce_to_chat": aid != "root",
        }
        adv = {"criteria": criteria, "display": display, "requirements": [["done"]]}
        if parent is None:
            display["background"] = "minecraft:gui/advancements/backgrounds/stone"
        else:
            adv = {"parent": f"mushoku:{parent}", **adv}
        DATA.mkdir(parents=True, exist_ok=True)
        (DATA / f"{aid}.json").write_text(json.dumps(adv, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    fr_path.write_text(json.dumps(fr, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    en_path.write_text(json.dumps(en, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("ok", len(TREE))


if __name__ == "__main__":
    main()
