"""Les traités de théorie magique : leurs pages (FR/EN), leurs icônes, modèles et recettes.

Les mots-clés cités doivent rester ceux de magic/IncantationParser.java, et chaque exemple doit être une
incantation valide (le test unitaire TheoryBooksTest le vérifie).

    python tools/theory_books.py
"""
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "mushoku"
DATA = ROOT / "src" / "main" / "resources" / "data" / "mushoku"

B, R = "§l", "§r"

FR = {
    "introduction": ("Introduction à la magie", [
        f"{B}Introduction à la magie{R}\n\nToute magie naît du mana. L'incantation lui donne forme : on appelle une puissance, on nomme une école, on décrit une forme. Les sorts connus suivent ces règles. Vous pouvez inventer les vôtres.",
        f"{B}L'appel{R}\n\nSans appel, rien ne répond. Nommez une puissance :\n\nesprit(s), dieu(x), déesse, divin(e), mana, source, seigneur, ancien.\n\nEx. : « Ô esprit... »",
        f"{B}La structure{R}\n\n1. Un appel.\n2. Une école (son traité).\n3. Une forme (traité des formes).\n4. Le nom du sort, après la dernière virgule.\n\nDe 6 à 60 mots.",
        f"{B}Le coût{R}\n\nUne incantation longue et soignée coûte moins de mana qu'une courte. Il faut connaître déjà un sort de l'école.\n\nComposez vos sorts dans le grimoire : « Créer un sort ».",
    ]),
    "fire": ("Traité de l'école du feu", [
        f"{B}L'école du feu{R}\n\nLe feu est l'école de l'attaque : il brûle, explose et consume. C'est souvent la première que l'on apprend, et la plus redoutée.",
        f"{B}Mots du feu{R}\n\nfeu, flamme(s), brasier, braise(s), incendie.\n\nL'école la plus nommée dans l'incantation l'emporte : nommez le feu plus que tout le reste.",
        f"{B}Formes{R}\n\nboule (Boule de feu), lance, mur (Mur de feu), explosion (Flamme d'Exode).\n\nLe feu a besoin d'une forme : voyez le traité des formes.",
        f"{B}Exemple{R}\n\n« Ô esprit du feu, rassemble tes flammes en une boule ardente et frappe mon ennemi, Boule de Braise ! »",
    ]),
    "water": ("Traité de l'école de l'eau", [
        f"{B}L'école de l'eau{R}\n\nL'eau noie, gèle et transperce. Les Migurd y excellent : Roxy en est maîtresse. La glace et la foudre en sont les branches avancées.",
        f"{B}Mots de l'eau{R}\n\neau(x), glace, givre, onde(s), vague(s), océan, mer.",
        f"{B}Formes{R}\n\nboule (Boule d'eau), lance (Lance de glace), pluie (Cascade), explosion (Nova de givre).",
        f"{B}Exemple{R}\n\n« Ô déesse de l'eau, que les vagues se dressent en une lance de glace et transpercent l'ennemi, Lance de Givre ! »",
    ]),
    "wind": ("Traité de l'école du vent", [
        f"{B}L'école du vent{R}\n\nLe vent tranche et balaie. Invisible, rapide, il est l'école des mages qui ne tiennent pas en place.",
        f"{B}Mots du vent{R}\n\nvent(s), air, bourrasque, rafale, tempête, zéphyr, ciel.",
        f"{B}Formes{R}\n\nboule (Lame d'air), explosion (Bourrasque), pluie ou tourbillon (Tornade), lance.",
        f"{B}Exemple{R}\n\n« Esprits du vent, que la rafale se change en tourbillon et balaie la plaine, Zéphyr Tournoyant ! »",
    ]),
    "earth": ("Traité de l'école de la terre", [
        f"{B}L'école de la terre{R}\n\nLa terre frappe lourd et protège. Le Canon de pierre de Rudeus en est le plus célèbre exemple.",
        f"{B}Mots de la terre{R}\n\nterre, pierre(s), roche(s), rocher, sol, boue, montagne.",
        f"{B}Formes{R}\n\nboule (Balle de pierre), lance ou canon (Canon de pierre), mur (Mur de terre), pluie.",
        f"{B}Exemple{R}\n\n« Ô seigneur de la terre, que la roche s'arrache du sol en un canon et brise ce qui se dresse, Canon de Roche ! »",
    ]),
    "healing": ("Traité de l'école de la guérison", [
        f"{B}L'école de la guérison{R}\n\nLa guérison referme les plaies. C'est l'école de Zenith, et de tous ceux qui protègent leurs compagnons.",
        f"{B}Mots de la guérison{R}\n\nsoin(s), guérison, guérir, vie, santé, bénédiction.",
        f"{B}Forme{R}\n\nLa guérison n'a qu'une forme : elle soigne. Nul besoin du traité des formes.",
        f"{B}Exemple{R}\n\n« Ô déesse de la vie, que ta bénédiction referme ces blessures et rende la santé, Soin de Lumière ! »",
    ]),
    "barrier": ("Traité de l'école de la barrière", [
        f"{B}L'école de la barrière{R}\n\nLa barrière protège : un voile de mana arrête les coups et les sorts.",
        f"{B}Mots de la barrière{R}\n\nbarrière, protection, protéger, rempart, égide, forteresse.",
        f"{B}Forme{R}\n\nLa barrière n'a qu'une forme : elle protège.",
        f"{B}Exemple{R}\n\n« Esprits des anciens, dressez une barrière autour de moi, une égide contre tout mal, Égide d'Argent ! »",
    ]),
    "detox": ("Traité de l'école de la purification", [
        f"{B}L'école de la purification{R}\n\nLa purification chasse les poisons et les maux du corps.",
        f"{B}Mots de la purification{R}\n\npurification, purifier, pur(e), poison, venin, antidote.",
        f"{B}Forme{R}\n\nLa purification n'a qu'une forme : elle purifie.",
        f"{B}Exemple{R}\n\n« Ô source divine, chasse le venin qui ronge ce corps et rends-le pur, Souffle Pur ! »",
    ]),
    "forms": ("Traité des formes", [
        f"{B}Des formes{R}\n\nLes écoles d'attaque (feu, eau, vent, terre) doivent prendre une forme. Le premier mot de forme prononcé l'emporte.",
        f"{B}Boule{R} : boule, balle, sphère, orbe, projectile.\n\n{B}Lance{R} : lance, javelot, flèche, pique, dard, canon.",
        f"{B}Mur{R} : mur, muraille, paroi.\n\n{B}Pluie{R} : pluie, averse, déluge, cascade, tourbillon.\n\n{B}Explosion{R} : explosion, éclat, nova, déflagration.",
        f"{B}Bouclier{R} : bouclier, voile, armure. Dans une école d'attaque, il devient un mur.\n\nLes écoles de soutien n'ont qu'une forme.",
    ]),
    "amplification": ("De la grandeur des sorts", [
        f"{B}De la grandeur{R}\n\nChaque mot de grandeur élève la puissance du sort d'un degré, jusqu'à trois. Chaque mot de petitesse l'abaisse.",
        f"{B}Grandeur{R}\n\ngrand(e), puissant(e), immense, colossal(e), terrible, furieux, furieuse, suprême.\n\n{B}Petitesse{R}\n\npetit(e), faible, doux, douce.",
        f"{B}Le prix{R}\n\nPuissance 2 : plus du double de mana. Puissance 3 : quatre fois plus.\n\nIl faut connaître un sort intermédiaire de l'école pour la puissance 2, avancé pour la 3.",
        f"{B}Exemple{R}\n\n« Ô esprit du feu, que tes flammes forment une immense boule et réduisent tout en cendres, Grand Brasier ! »",
    ]),
}

EN = {
    "introduction": ("Introduction to Magic", [
        f"{B}Introduction to Magic{R}\n\nAll magic is born of mana. The incantation shapes it: call upon a power, name a school, describe a form. Known spells follow these rules. You can invent your own.",
        f"{B}The Call{R}\n\nWithout a call, nothing answers. Name a power:\n\nspirit(s), god(s), goddess, divinity, mana, source, lord, flow, essence, ancient.",
        f"{B}Structure{R}\n\n1. A call.\n2. A school (its treatise).\n3. A form (Treatise on Forms).\n4. The spell's name, after the last comma.\n\n6 to 60 words.",
        f"{B}Cost{R}\n\nA long, careful incantation costs less mana than a short one. You must already know a spell of the school.\n\nCompose spells in the grimoire: \"Create a spell\".",
    ]),
    "fire": ("Treatise on the School of Fire", [
        f"{B}The School of Fire{R}\n\nFire is the school of attack: it burns, explodes and consumes. Often the first one learned, and the most feared.",
        f"{B}Words of Fire{R}\n\nfire, flame(s), blaze, ember(s), inferno.\n\nThe school named most in the incantation wins: name fire more than anything else.",
        f"{B}Forms{R}\n\nball (Fireball), spear, wall (Fire Wall), burst (Exodus Flame).\n\nFire needs a form: see the Treatise on Forms.",
        f"{B}Example{R}\n\n\"O spirit of fire, gather your flames into a burning ball and strike my enemy, Ember Ball!\"",
    ]),
    "water": ("Treatise on the School of Water", [
        f"{B}The School of Water{R}\n\nWater drowns, freezes and pierces. The Migurd excel at it: Roxy is a master. Ice and lightning are its advanced branches.",
        f"{B}Words of Water{R}\n\nwater(s), ice, frost, wave(s), sea, tide.",
        f"{B}Forms{R}\n\nball (Water Ball), spear (Ice Lance), rain (Waterfall), burst (Frost Nova).",
        f"{B}Example{R}\n\n\"O goddess of water, let the waves rise into a spear of ice and pierce the enemy, Frost Spear!\"",
    ]),
    "wind": ("Treatise on the School of Wind", [
        f"{B}The School of Wind{R}\n\nWind cuts and sweeps. Invisible and swift, it is the school of restless mages.",
        f"{B}Words of Wind{R}\n\nwind(s), breath, gust, gale, tempest, sky.",
        f"{B}Forms{R}\n\nball (Air Slash), burst (Gale), rain or whirlwind (Tornado), spear.",
        f"{B}Example{R}\n\n\"Spirits of the wind, turn the gust into a whirlwind and sweep the plain, Spinning Gale!\"",
    ]),
    "earth": ("Treatise on the School of Earth", [
        f"{B}The School of Earth{R}\n\nEarth hits hard and protects. Rudeus's Stone Cannon is its most famous example.",
        f"{B}Words of Earth{R}\n\nearth, stone(s), rock(s), ground, mud, mountain.",
        f"{B}Forms{R}\n\nball (Stone Bullet), spear or cannon (Stone Cannon), wall (Earth Wall), rain.",
        f"{B}Example{R}\n\n\"O lord of the earth, tear the rock from the ground into a cannon and break what stands, Rock Cannon!\"",
    ]),
    "healing": ("Treatise on the School of Healing", [
        f"{B}The School of Healing{R}\n\nHealing closes wounds. It is Zenith's school, and that of all who protect their companions.",
        f"{B}Words of Healing{R}\n\nheal, healing, life, health, blessing, mend.",
        f"{B}Form{R}\n\nHealing has only one form: it heals. No need for the Treatise on Forms.",
        f"{B}Example{R}\n\n\"O goddess of life, let your blessing mend these wounds and restore health, Light Mending!\"",
    ]),
    "barrier": ("Treatise on the School of Barriers", [
        f"{B}The School of Barriers{R}\n\nA barrier protects: a veil of mana stops blows and spells.",
        f"{B}Words of Barriers{R}\n\nbarrier, protect, ward, aegis, fortress.",
        f"{B}Form{R}\n\nA barrier has only one form: it protects.",
        f"{B}Example{R}\n\n\"Ancient spirits, raise a barrier around me, an aegis against all harm, Silver Aegis!\"",
    ]),
    "detox": ("Treatise on the School of Purification", [
        f"{B}The School of Purification{R}\n\nPurification drives out poisons and ailments of the body.",
        f"{B}Words of Purification{R}\n\npurify, purity, cleanse, poison, venom, antidote, pure.",
        f"{B}Form{R}\n\nPurification has only one form: it purifies.",
        f"{B}Example{R}\n\n\"O divine source, drive out the venom gnawing this body and make it pure, Pure Breath!\"",
    ]),
    "forms": ("Treatise on Forms", [
        f"{B}On Forms{R}\n\nThe attack schools (fire, water, wind, earth) must take a form. The first form word spoken wins.",
        f"{B}Ball{R}: ball, orb, bullet.\n\n{B}Spear{R}: spear, javelin, arrow(s), spike, cannon.",
        f"{B}Wall{R}: wall(s), rampart.\n\n{B}Rain{R}: rain, shower, downpour, waterfall, whirlwind, torrent.\n\n{B}Burst{R}: burst, blast, explode.",
        f"{B}Shield{R}: shield, veil, armor. In an attack school it becomes a wall.\n\nSupport schools have only one form.",
    ]),
    "amplification": ("On the Greatness of Spells", [
        f"{B}On Greatness{R}\n\nEach word of greatness raises the spell's power by one degree, up to three. Each word of smallness lowers it.",
        f"{B}Greatness{R}\n\ngreat, greater, mighty, vast, huge, furious.\n\n{B}Smallness{R}\n\nsmall, little, gentle, weak.",
        f"{B}The Price{R}\n\nPower 2: more than twice the mana. Power 3: four times as much.\n\nYou need an intermediate spell of the school for power 2, an advanced one for power 3.",
        f"{B}Example{R}\n\n\"O spirit of fire, let your flames form a huge ball and reduce all to ashes, Great Blaze!\"",
    ]),
}

# Ce qu'il faut, avec un livre et un cristal magique, pour copier chaque traité à l'établi.
INGREDIENT = {
    "introduction": "minecraft:ink_sac", "fire": "minecraft:coal", "water": "minecraft:kelp", "wind": "minecraft:feather",
    "earth": "minecraft:clay_ball", "healing": "minecraft:apple", "barrier": "minecraft:iron_ingot",
    "detox": "minecraft:spider_eye", "forms": "minecraft:arrow", "amplification": "minecraft:glowstone_dust",
}
COLORS = {  # couverture, emblème (comme dans Theory.java)
    "introduction": ("#7a5a3a", "#e8d088"), "fire": ("#9a2a1a", "#ffa040"), "water": ("#1a3a8a", "#7fc8ff"),
    "wind": ("#2a6a4a", "#d0f0e0"), "earth": ("#5a4a2a", "#b0a070"), "healing": ("#2a7a3a", "#f0f0b0"),
    "barrier": ("#4a4a6a", "#c0d0ff"), "detox": ("#4a2a6a", "#b0f0a0"), "forms": ("#3a3a4a", "#d0d0e0"),
    "amplification": ("#6a1a4a", "#ffd35c"),
}


def rgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def book_icon(cover, emblem):
    """Un livre relié de face : couverture, dos plus sombre, tranche de pages, emblème de l'école."""
    img = Image.new("RGBA", (16, 16))
    c, e = rgb(cover), rgb(emblem)
    for x in range(3, 14):
        for y in range(1, 15):
            img.putpixel((x, y), c)
    for y in range(1, 15):
        img.putpixel((3, y), shade(c, 0.6))
        img.putpixel((4, y), shade(c, 0.8))
        img.putpixel((13, y), (236, 228, 204, 255))
    for x in range(4, 14):
        img.putpixel((x, 14), (236, 228, 204, 255))
        img.putpixel((x, 1), shade(c, 1.25))
    # L'emblème : un losange au centre, un cadre doré fin.
    for x, y in ((8, 5), (7, 6), (9, 6), (6, 7), (10, 7), (7, 8), (9, 8), (8, 9), (8, 7)):
        img.putpixel((x, y), e)
    for x in range(6, 12):
        img.putpixel((x, 3), shade(e, 0.8))
        img.putpixel((x, 11), shade(e, 0.8))
    return img


def main():
    for code, book in (("fr_fr", FR), ("en_us", EN)):
        f = ASSETS / "lang" / f"{code}.json"
        d = json.loads(f.read_text(encoding="utf-8"))
        for tid, (title, pages) in book.items():
            assert len(pages) == 4, tid
            d[f"theory.mushoku.{tid}.title"] = title
            d[f"item.mushoku.theory_{tid}"] = title
            for i, page in enumerate(pages):
                d[f"theory.mushoku.{tid}.page.{i}"] = page
        if code == "fr_fr":
            d["theory.mushoku.learned"] = "Vous avez étudié : %s. Vous pouvez composer des sorts qui en dépendent, dans le grimoire."
            d["theory.mushoku.tooltip"] = "Clic droit pour lire et étudier"
            d["theory.mushoku.gift"] = "Tiens, prends ce traité : %s. Lis-le avant d'inventer tes propres sorts."
            d["create.mushoku.error.theory"] = "Il vous manque la théorie : lisez « %s »."
        else:
            d["theory.mushoku.learned"] = "You have studied: %s. You can now compose spells that depend on it, in the grimoire."
            d["theory.mushoku.tooltip"] = "Right-click to read and study"
            d["theory.mushoku.gift"] = "Here, take this treatise: %s. Read it before inventing your own spells."
            d["create.mushoku.error.theory"] = "You lack the theory: read \"%s\"."
        f.write_text(json.dumps(d, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    for tid, (cover, emblem) in COLORS.items():
        name = f"theory_{tid}"
        book_icon(cover, emblem).save(ASSETS / "textures" / "item" / f"{name}.png")
        (ASSETS / "models" / "item" / f"{name}.json").write_text(json.dumps(
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"mushoku:item/{name}"}}, indent=2), encoding="utf-8")
        (ASSETS / "items" / f"{name}.json").write_text(json.dumps(
            {"model": {"type": "minecraft:model", "model": f"mushoku:item/{name}"}}, indent=2), encoding="utf-8")
        ingredients = ["minecraft:book", "mushoku:magic_crystal", INGREDIENT[tid]]
        if tid == "amplification":
            ingredients.append("mushoku:magic_crystal")
        (DATA / "recipe" / f"{name}.json").write_text(json.dumps({
            "type": "minecraft:crafting_shapeless", "category": "misc",
            "ingredients": ingredients, "result": {"id": f"mushoku:{name}", "count": 1}}, indent=2), encoding="utf-8")

    # Les exemples, pour le test unitaire.
    examples = {code: {tid: pages[3].split("\n\n", 1)[1] for tid, (_, pages) in book.items()
                    if tid not in ("introduction", "forms")} for code, book in (("fr", FR), ("en", EN))}
    out = ROOT / "src" / "test" / "resources" / "theory_examples.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(examples, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("ok")


if __name__ == "__main__":
    main()
