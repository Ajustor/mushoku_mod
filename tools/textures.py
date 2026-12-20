"""Génère les textures 16x16 des objets et l'icône du mod (en attendant les modèles Blockbench).

    python tools/textures.py
"""
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent / "src" / "main" / "resources" / "assets" / "mushoku"
ITEMS = ROOT / "textures" / "item"
OUTLINE = (24, 18, 30, 255)


def canvas():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def outline(img):
    """Un contour sombre d'un pixel autour de toute forme, comme les objets du jeu."""
    src = img.copy()
    px = src.load()
    out = img.load()
    for x in range(16):
        for y in range(16):
            if px[x, y][3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and px[nx, ny][3] > 0 and px[nx, ny] != OUTLINE:
                        out[x, y] = OUTLINE
                        break
    return img


def textbook():
    img = canvas()
    d = ImageDraw.Draw(img)
    d.rectangle([3, 2, 12, 13], fill=(40, 70, 150, 255))      # couverture
    d.rectangle([3, 2, 4, 13], fill=(25, 45, 105, 255))       # dos
    d.rectangle([12, 3, 13, 13], fill=(235, 225, 200, 255))   # pages
    d.line([5, 3, 11, 3], fill=(70, 110, 200, 255))
    # Le cercle doré sur la couverture.
    for a in range(0, 360, 30):
        x = 8 + round(2.6 * math.cos(math.radians(a)))
        y = 8 + round(2.6 * math.sin(math.radians(a)))
        img.putpixel((x, y), (240, 200, 80, 255))
    img.putpixel((8, 8), (255, 235, 140, 255))
    return outline(img)


def scroll():
    img = canvas()
    d = ImageDraw.Draw(img)
    d.rectangle([4, 3, 11, 12], fill=(232, 214, 170, 255))
    d.rectangle([3, 2, 12, 3], fill=(196, 160, 110, 255))     # rouleau du haut
    d.rectangle([3, 12, 12, 13], fill=(196, 160, 110, 255))   # rouleau du bas
    for y in (5, 7, 9):
        d.line([5, y, 10, y], fill=(120, 90, 160, 255))       # lignes d'écriture
    d.rectangle([7, 10, 8, 11], fill=(190, 40, 50, 255))      # sceau
    return outline(img)


def tome():
    """Le tome de sort des bibliothèques de l'académie : reliure de cuir prune, coins dorés, une rune sur le plat."""
    img = canvas()
    d = ImageDraw.Draw(img)
    d.rectangle([3, 2, 12, 13], fill=(110, 40, 70, 255))      # couverture
    d.rectangle([3, 2, 4, 13], fill=(75, 25, 48, 255))        # dos
    d.rectangle([12, 3, 13, 13], fill=(235, 225, 200, 255))   # pages
    for x, y in ((5, 3), (11, 3), (5, 12), (11, 12)):         # coins dorés
        img.putpixel((x, y), (230, 190, 80, 255))
    # La rune : un losange doré et son cœur clair.
    for x, y in ((8, 5), (7, 6), (9, 6), (6, 7), (10, 7), (7, 8), (9, 8), (8, 9)):
        img.putpixel((x, y), (240, 200, 90, 255))
    img.putpixel((8, 7), (255, 240, 170, 255))
    d.line([5, 11, 11, 11], fill=(150, 60, 95, 255))          # le titre gravé
    return outline(img)


def blank_scroll():
    """Le parchemin vierge : roulé, tenu par un cordon, prêt à recevoir un sort."""
    img = canvas()
    d = ImageDraw.Draw(img)
    d.rectangle([4, 3, 11, 12], fill=(236, 220, 180, 255))
    d.rectangle([3, 2, 12, 3], fill=(196, 160, 110, 255))
    d.rectangle([3, 12, 12, 13], fill=(196, 160, 110, 255))
    d.line([4, 5, 11, 5], fill=(222, 204, 160, 255))           # le grain du papier
    d.line([4, 9, 11, 9], fill=(222, 204, 160, 255))
    d.line([4, 7, 11, 7], fill=(70, 110, 190, 255))            # le cordon bleu
    d.rectangle([7, 6, 8, 8], fill=(90, 135, 215, 255))        # son nœud
    return outline(img)


def crystal():
    img = canvas()
    d = ImageDraw.Draw(img)
    d.polygon([(8, 1), (12, 6), (8, 14), (4, 6)], fill=(70, 190, 230, 255))
    d.polygon([(8, 1), (12, 6), (8, 7)], fill=(150, 235, 255, 255))
    d.polygon([(4, 6), (8, 7), (8, 14)], fill=(40, 120, 190, 255))
    img.putpixel((7, 4), (255, 255, 255, 255))
    return outline(img)


def staff(wood, wood_dark, gem, gem_light, head):
    img = canvas()
    # Le manche en diagonale, du bas-gauche vers le haut-droite.
    for i in range(11):
        x, y = 2 + i, 14 - i
        img.putpixel((x, y), wood)
        if i % 3 == 0:
            img.putpixel((x, y), wood_dark)
    d = ImageDraw.Draw(img)
    # La tête : une monture et la pierre.
    if head:
        d.line([11, 1, 14, 4], fill=head)
        d.line([10, 2, 10, 4], fill=head)
        d.line([12, 5, 14, 5], fill=head)
    d.rectangle([12, 2, 13, 3], fill=gem)
    img.putpixel((12, 2), gem_light)
    return outline(img)


def ore(base, dark, light, seed):
    """Une roche bruitée, incrustée de trois éclats de cristal."""
    import random
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            r = rnd.random()
            c = dark if r < 0.22 else light if r > 0.85 else base
            img.putpixel((x, y), c + (255,))
    for cx, cy in ((4, 4), (11, 7), (6, 12)):
        for dx, dy, col in ((0, -1, (200, 245, 255)), (0, 0, (90, 200, 240)), (1, 0, (60, 150, 220)),
                            (-1, 0, (120, 220, 250)), (0, 1, (40, 110, 190)), (1, 1, (30, 80, 160))):
            img.putpixel((cx + dx, cy + dy), col + (255,))
    return img


def mud():
    """La boue du Bourbier : sombre, mouillée, avec des reflets et des bulles."""
    import random
    rnd = random.Random(7)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for x in range(16):
        for y in range(16):
            n = rnd.random()
            base = 0.8 + 0.25 * math.sin(x * 0.9 + y * 0.4) * math.cos(y * 0.7 - x * 0.3) + (n - 0.5) * 0.25
            px[x, y] = tuple(max(0, min(255, int(c * base))) for c in (74, 53, 36)) + (255,)
    # Des reflets mouillés, en traînées.
    for (x, y, length) in ((2, 3, 4), (9, 6, 3), (5, 11, 5), (11, 13, 3), (12, 2, 2)):
        for i in range(length):
            if x + i < 16:
                r, g, b, _ = px[x + i, y]
                px[x + i, y] = (min(255, r + 60), min(255, g + 48), min(255, b + 36), 255)
    # Des bulles : un anneau clair, le cœur sombre.
    for (cx, cy) in ((4, 7), (12, 9), (7, 14)):
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            r, g, b, _ = px[cx + dx, cy + dy]
            px[cx + dx, cy + dy] = (min(255, r + 40), min(255, g + 32), min(255, b + 24), 255)
        px[cx, cy] = (34, 24, 16, 255)
    return img


def icon():
    size = 128
    img = Image.new("RGBA", (size, size), (16, 14, 30, 255))
    d = ImageDraw.Draw(img)
    c = size / 2
    gold = (240, 200, 90, 255)
    blue = (90, 170, 255, 255)
    for r, color, w in ((56, gold, 3), (44, blue, 2), (20, gold, 2)):
        d.ellipse([c - r, c - r, c + r, c + r], outline=color, width=w)
    pts = [(c + 44 * math.cos(math.radians(-90 + k * 144)), c + 44 * math.sin(math.radians(-90 + k * 144)))
           for k in range(5)]
    d.line(pts + [pts[0]], fill=blue, width=2)
    for k in range(12):
        a = math.radians(k * 30)
        x, y = c + 50 * math.cos(a), c + 50 * math.sin(a)
        d.rectangle([x - 2, y - 2, x + 2, y + 2], fill=gold)
    return img


def main():
    ITEMS.mkdir(parents=True, exist_ok=True)
    textbook().save(ITEMS / "magic_textbook.png")
    scroll().save(ITEMS / "spell_scroll.png")
    tome().save(ITEMS / "spell_tome.png")
    blank_scroll().save(ITEMS / "blank_scroll.png")
    crystal().save(ITEMS / "magic_crystal.png")
    # Les bâtons sont des modèles 3D (blockbench/*.bbmodel) sur la palette staff_parts.png.
    blocks = ROOT / "textures" / "block"
    blocks.mkdir(parents=True, exist_ok=True)
    ore((125, 125, 125), (100, 100, 100), (150, 150, 150), 1).save(blocks / "magic_crystal_ore.png")
    ore((72, 72, 78), (52, 52, 58), (92, 92, 98), 2).save(blocks / "deepslate_magic_crystal_ore.png")
    mud().save(blocks / "quagmire.png")
    icon().save(ROOT / "icon.png")


if __name__ == "__main__":
    main()
