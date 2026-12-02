"""Génère les textures des particules magiques (et leurs fichiers de définition).

    python tools/particles.py

Les lueurs (glow, spark, ember, flare, ring, rune) sont dessinées pour le mélange additif : la lumière
est dans la couleur (blanc au cœur, noir sur les bords) et l'alpha ne sert que de masque. Tout est en
niveaux de gris : la couleur de l'école est appliquée en jeu.
"""
import json
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent / "src" / "main" / "resources" / "assets" / "mushoku"
TEX = ROOT / "textures" / "particle"
DEFS = ROOT / "particles"


def light(size, value):
    """Une image additive : intensité 0..1 par pixel, alpha plein là où il y a de la lumière."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for x in range(size):
        for y in range(size):
            v = max(0.0, min(1.0, value((x + 0.5) / size * 2 - 1, (y + 0.5) / size * 2 - 1)))
            if v > 0.02:
                c = int(round(v * 255))
                px[x, y] = (c, c, c, 255)
    return img


def glow():
    return light(32, lambda x, y: (1 - min(1, math.hypot(x, y))) ** 2.2 * 1.15)


def spark():
    def f(x, y):
        d = math.hypot(x, y)
        core = (1 - min(1, d / 0.45)) ** 1.5
        ray = max(0, 1 - abs(x) / 0.12) * max(0, 1 - abs(y)) ** 2 + max(0, 1 - abs(y) / 0.12) * max(0, 1 - abs(x)) ** 2
        return core + ray * 0.8
    return light(16, f)


def ember():
    return light(16, lambda x, y: (1 - min(1, math.hypot(x, y) / 0.8)) ** 1.4 * 1.2)


def flare():
    def f(x, y):
        d = math.hypot(x, y)
        core = (1 - min(1, d / 0.5)) ** 2 * 1.3
        halo = (1 - min(1, d)) ** 3 * 0.6
        a = math.atan2(y, x)
        rays = 0.0
        for k, (width, length) in enumerate(((0.06, 1.0), (0.04, 0.6))):
            for i in range(4):
                ang = i * math.pi / 2 + k * math.pi / 4
                diff = abs((a - ang + math.pi) % (2 * math.pi) - math.pi)
                rays += max(0, 1 - diff / (width / max(d, 0.05))) * max(0, 1 - d / length)
        return core + halo + rays * 0.9
    return light(32, f)


def ring():
    def f(x, y):
        d = math.hypot(x, y)
        main = math.exp(-((d - 0.86) / 0.07) ** 2)
        inner = math.exp(-((d - 0.62) / 0.03) ** 2) * 0.45
        # Des encoches régulières sur l'anneau intérieur, comme des runes.
        a = math.atan2(y, x)
        notch = 0.5 + 0.5 * math.cos(a * 12)
        return main + inner * notch
    return light(32, f)


GLYPHS = [
    [((8, 2), (8, 14)), ((4, 5), (12, 5)), ((5, 11), (11, 11))],
    [((4, 3), (12, 13)), ((12, 3), (4, 13)), ((8, 2), (8, 6))],
    [((8, 2), (3, 13)), ((8, 2), (13, 13)), ((5, 9), (11, 9))],
    [((4, 3), (12, 3)), ((12, 3), (4, 13)), ((4, 13), (12, 13))],
    [((8, 2), (8, 14)), ((8, 6), (3, 3)), ((8, 6), (13, 3)), ((8, 11), (4, 14)), ((8, 11), (12, 14))],
    [((3, 8), (13, 8)), ((8, 3), (13, 8)), ((8, 13), (13, 8)), ((3, 3), (3, 13))],
    [((4, 4), (12, 4)), ((4, 4), (4, 12)), ((4, 12), (12, 12)), ((8, 2), (8, 14))],
    [((3, 13), (8, 3)), ((8, 3), (13, 13)), ((3, 6), (13, 6)), ((8, 10), (8, 14))],
]


def rune(strokes):
    big = Image.new("L", (64, 64), 0)
    d = ImageDraw.Draw(big)
    for (a, b) in strokes:
        d.line([(a[0] * 4, a[1] * 4), (b[0] * 4, b[1] * 4)], fill=255, width=5)
    halo = big.filter(ImageFilter.GaussianBlur(5))
    mix = Image.eval(Image.merge("RGB", (big, halo, halo)).split()[0], lambda v: v)
    lines = big.resize((16, 16), Image.LANCZOS)
    glow16 = halo.resize((16, 16), Image.LANCZOS)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    lp, gp = lines.load(), glow16.load()
    for x in range(16):
        for y in range(16):
            v = min(255, int(lp[x, y] * 1.1 + gp[x, y] * 0.55))
            if v > 6:
                px[x, y] = (v, v, v, 255)
    return img


def smoke(seed):
    rnd = random.Random(seed)
    size = 32
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    blobs = [(rnd.uniform(-0.35, 0.35), rnd.uniform(-0.35, 0.35), rnd.uniform(0.3, 0.55)) for _ in range(6)]
    for x in range(size):
        for y in range(size):
            u, v = (x + 0.5) / size * 2 - 1, (y + 0.5) / size * 2 - 1
            dens = 0.0
            for bx, by, br in blobs:
                dens += max(0, 1 - math.hypot(u - bx, v - by) / br) ** 1.6
            dens = min(1, dens) * (0.75 + rnd.random() * 0.25)
            if dens > 0.06:
                shade = int(170 + 85 * (1 - (v + 1) / 2) * dens)
                px[x, y] = (shade, shade, shade, int(dens * 220))
    return img


def shard(seed):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    pts = []
    n = rnd.randint(5, 7)
    for i in range(n):
        a = i / n * 2 * math.pi + rnd.uniform(-0.3, 0.3)
        r = rnd.uniform(4.5, 7.2)
        pts.append((8 + math.cos(a) * r, 8 + math.sin(a) * r))
    d.polygon(pts, fill=(200, 200, 200, 255))
    px = img.load()
    for x in range(16):
        for y in range(16):
            if px[x, y][3]:
                # Éclairé en haut à gauche, dans l'ombre en bas à droite, avec un peu de grain.
                s = 1.15 - (x + y) / 30 * 0.6 + rnd.uniform(-0.08, 0.08)
                c = max(0, min(255, int(215 * s)))
                px[x, y] = (c, c, c, 255)
    return img


def save(name, images):
    TEX.mkdir(parents=True, exist_ok=True)
    DEFS.mkdir(parents=True, exist_ok=True)
    names = []
    for i, img in enumerate(images):
        file = name if len(images) == 1 else f"{name}_{i}"
        img.save(TEX / f"{file}.png")
        names.append(f"mushoku:{file}")
    (DEFS / f"{name}.json").write_text(json.dumps({"textures": names}, indent=2) + "\n", encoding="utf-8")


def splash(seed):
    """Une giclée : une goutte épaisse aux bords irréguliers, plus claire en haut."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    lobes = [(rnd.uniform(-0.3, 0.3), rnd.uniform(-0.3, 0.3), rnd.uniform(0.35, 0.6)) for _ in range(3)]
    for x in range(16):
        for y in range(16):
            u, v = (x + 0.5) / 8 - 1, (y + 0.5) / 8 - 1
            d = min(math.hypot(u - lx, v - ly) / lr for lx, ly, lr in lobes)
            if d < 1:
                c = int(150 + 105 * (1 - (v + 1) / 2) * (1 - d * 0.5))
                px[x, y] = (c, c, c, 255)
    return img


def ripple():
    """Une ride : un anneau fin, opaque, aux bords adoucis."""
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = img.load()
    for x in range(32):
        for y in range(32):
            d = math.hypot((x + 0.5) / 16 - 1, (y + 0.5) / 16 - 1)
            a = math.exp(-((d - 0.85) / 0.07) ** 2)
            if a > 0.12:
                c = int(200 + 55 * a)
                px[x, y] = (c, c, c, int(min(1, a * 1.3) * 255))
    return img


if __name__ == "__main__":
    save("splash", [splash(s) for s in range(3)])
    save("ripple", [ripple()])
    save("glow", [glow()])
    save("spark", [spark()])
    save("ember", [ember()])
    save("flare", [flare()])
    save("ring", [ring()])
    save("rune", [rune(g) for g in GLYPHS])
    save("smoke", [smoke(s) for s in range(4)])
    save("shard", [shard(s) for s in range(4)])
    print("ok")
