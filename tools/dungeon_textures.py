"""Textures du portail ancien (16x16) : pierre des abîmes gravée, cercle de téléportation à demi effacé.
Une couleur par rang de donjon : vert (débutant), cyan (intermédiaire), violet (avancé), or (saint)."""
import math
import random
from PIL import Image

OUT = "src/main/resources/assets/mushoku/textures/block/"
STONE = [(54, 54, 62), (62, 62, 70), (46, 46, 54), (70, 68, 78)]
RANKS = {
    "beginner": ((127, 255, 170), (50, 130, 90)),
    "intermediate": ((127, 224, 255), (60, 120, 150)),
    "advanced": ((200, 150, 255), (100, 70, 150)),
    "saint": ((255, 215, 110), (150, 110, 40)),
}


def stone(rng):
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = rng.choice(STONE)
            # Joints des briques : une rangée sur quatre, décalés une fois sur deux.
            if y % 4 == 3 or (x + (4 if (y // 4) % 2 else 0)) % 8 == 7:
                c = (34, 34, 40)
            img.putpixel((x, y), c + (255,))
    return img


def side(rank, GLOW, DIM):
    rng = random.Random(7)
    img = stone(rng)
    # Une rune verticale qui luit au centre de chaque face.
    for y in range(3, 13):
        img.putpixel((7, y), GLOW + (255,))
        img.putpixel((8, y), DIM + (255,))
    for x in (5, 6, 9, 10):
        img.putpixel((x, 5), DIM + (255,))
        img.putpixel((x, 10), DIM + (255,))
    img.save(OUT + f"dungeon_gate_{rank}.png")


def top(rank, GLOW, DIM):
    rng = random.Random(11)
    img = stone(rng)
    for a in range(0, 360, 6):
        # Le cercle est à demi effacé : il manque des arcs.
        if 200 < a < 250 or 20 < a < 45:
            continue
        r = math.radians(a)
        for radius, color in ((6.2, GLOW), (4.0, DIM)):
            x = int(round(7.5 + radius * math.cos(r)))
            y = int(round(7.5 + radius * math.sin(r)))
            img.putpixel((x, y), color + (255,))
    for d in range(-2, 3):
        img.putpixel((7 + d, 7 - d), GLOW + (255,))
    img.save(OUT + f"dungeon_gate_top_{rank}.png")


for name, (glow, dim) in RANKS.items():
    side(name, glow, dim)
    top(name, glow, dim)
