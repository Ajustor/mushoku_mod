"""Génère les textures 16x16 des machines de mana : le moteur de mana (compat Create) et la réserve.

    python tools/machine_textures.py

Le moteur reprend le modèle du moteur créatif de Create : la texture « moteur » suit la même disposition
(face du moteur en haut à gauche, petite plaque en haut à droite, bobine en bas), dessinée ici aux
couleurs du mana.
"""
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src" / "main" / "resources" / "assets" / "mushoku"
BLOCKS = ROOT / "textures" / "block"

STONE = [(38, 40, 58), (44, 46, 66), (34, 36, 52), (48, 50, 72)]
RIM = [(70, 120, 200), (86, 140, 220), (60, 104, 180)]
GLOW = [(120, 210, 255), (150, 225, 255), (100, 190, 245)]
DARK = (14, 16, 28)


def img():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def noise(px, box, palette, rng):
    x0, y0, x1, y1 = box
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            px[x, y] = palette[rng.randrange(len(palette))] + (255,)


def frame(px, box, palette, rng):
    x0, y0, x1, y1 = box
    for x in range(x0, x1 + 1):
        for y in (y0, y1):
            px[x, y] = palette[rng.randrange(len(palette))] + (255,)
    for y in range(y0, y1 + 1):
        for x in (x0, x1):
            px[x, y] = palette[rng.randrange(len(palette))] + (255,)


def casing():
    rng = random.Random(7)
    im = img()
    px = im.load()
    noise(px, (0, 0, 15, 15), STONE, rng)
    frame(px, (0, 0, 15, 15), RIM, rng)
    # Des runes gravées aux quatre coins, qui luisent.
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
        px[x, y] = GLOW[0] + (255,)
    return im


def motor():
    rng = random.Random(11)
    im = img()
    px = im.load()
    noise(px, (0, 0, 15, 15), STONE, rng)
    # La face du moteur : un cercle de mana dans un cadre.
    frame(px, (1, 1, 9, 9), RIM, rng)
    noise(px, (2, 2, 8, 8), [DARK], rng)
    for x, y in ((4, 3), (5, 3), (6, 4), (7, 5), (7, 6), (6, 7), (5, 7), (4, 7), (3, 6), (3, 5), (3, 4)):
        px[x, y] = GLOW[rng.randrange(3)] + (255,)
    px[5, 5] = (230, 250, 255, 255)
    # La petite plaque.
    frame(px, (11, 1, 14, 4), RIM, rng)
    noise(px, (12, 2, 13, 3), GLOW, rng)
    # La bobine de mana.
    noise(px, (0, 9, 13, 11), GLOW, rng)
    noise(px, (14, 9, 15, 11), STONE, rng)
    for x in range(0, 14):
        px[x, 12] = RIM[x % 3] + (255,)
    noise(px, (0, 13, 15, 15), STONE, rng)
    return im


def reserve():
    """Le cristal de réserve : des facettes bleues, plus claires au centre."""
    rng = random.Random(3)
    im = img()
    px = im.load()
    for x in range(16):
        for y in range(16):
            d = abs(x - 7.5) + abs(y - 7.5)
            if d > 9:
                c = STONE[rng.randrange(4)]
            elif d > 6:
                c = RIM[rng.randrange(3)]
            else:
                c = GLOW[rng.randrange(3)]
            px[x, y] = c + (255,)
    for i in range(3, 13):
        px[i, i] = (230, 250, 255, 255)
    return im


if __name__ == "__main__":
    BLOCKS.mkdir(parents=True, exist_ok=True)
    casing().save(BLOCKS / "mana_motor_casing.png")
    motor().save(BLOCKS / "mana_motor.png")
    reserve().save(BLOCKS / "mana_reserve.png")
    print("ok")
