"""Les personnages du roman : modèles Blockbench et textures.

    python tools/characters.py            # (re)crée les .bbmodel depuis les descriptions ci-dessous, puis les exporte
    python tools/characters.py --export   # exporte seulement les .bbmodel (après des retouches dans Blockbench)

Chaque personnage est un corps humanoïde du jeu (head, hat, body, bras, jambes : les animations de marche
et de combat du jeu s'y appliquent) auquel s'ajoutent des os propres : cheveux, chapeau, robe, oreilles...

- blockbench/characters/<id>.bbmodel : le modèle, à ouvrir et retoucher dans Blockbench (format « Entité
  moddée », UV en boîte). La texture y est intégrée.
- src/main/resources/assets/mushoku/character_models/<id>.json : ce que lit le jeu (os, pivots, cubes).
- src/main/resources/assets/mushoku/textures/entity/character/<id>.png : la texture.

Conventions de Blockbench pour les entités moddées (vérifiées sur son export Java) : X est inversé,
Y vaut 24 moins la hauteur Blockbench, et les rotations X et Y sont inversées.
Les textures sont du pixel art original, peint ici : jamais d'image reprise d'ailleurs.
"""
import base64
import io
import json
import math
import random
import sys
import uuid
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
BBMODELS = ROOT / "blockbench" / "characters"
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "mushoku"
MODELS = ASSETS / "character_models"
TEXTURES = ASSETS / "textures" / "entity" / "character"
SIZE = 128

FACES = ("right", "front", "left", "back", "top", "bottom")


# ---- Couleurs ---------------------------------------------------------------------------------

def rgb(hex_color, a=255):
    hex_color = hex_color.lstrip("#")
    return (int(hex_color[0:2], 16), int(hex_color[2:4], 16), int(hex_color[4:6], 16), a)


def shade(color, f):
    """Éclaircit (f > 1) ou assombrit (f < 1) une couleur."""
    r, g, b, a = color
    if f >= 1:
        k = f - 1
        return (int(r + (255 - r) * k), int(g + (255 - g) * k), int(b + (255 - b) * k), a)
    return (int(r * f), int(g * f), int(b * f), a)


# La lumière du jeu assombrit déjà les faces ; on ajoute un léger modelé pour donner du volume.
FACE_LIGHT = {"top": 1.06, "bottom": 0.8, "front": 1.0, "back": 0.92, "right": 0.95, "left": 0.95}


# ---- Les surfaces ---------------------------------------------------------------------------

class Surface:
    """Une face d'un cube, dans la texture : on y peint en coordonnées locales (0,0 en haut à gauche)."""

    def __init__(self, img, x, y, w, h, face, rng):
        self.img, self.x, self.y, self.w, self.h, self.face, self.rng = img, x, y, w, h, face, rng

    def set(self, px, py, color):
        if 0 <= px < self.w and 0 <= py < self.h and color is not None:
            self.img.putpixel((self.x + px, self.y + py), color)

    def get(self, px, py):
        return self.img.getpixel((self.x + px, self.y + py))

    def fill(self, color, noise=0.04, light=True):
        base = shade(color, FACE_LIGHT[self.face]) if light else color
        for py in range(self.h):
            for px in range(self.w):
                self.set(px, py, shade(base, 1 + (self.rng.random() - 0.5) * 2 * noise) if noise else base)

    def rect(self, x0, y0, x1, y1, color):
        for py in range(max(0, y0), min(self.h, y1 + 1)):
            for px in range(max(0, x0), min(self.w, x1 + 1)):
                self.set(px, py, color)

    def clear(self):
        self.rect(0, 0, self.w - 1, self.h - 1, (0, 0, 0, 0))


# ---- Les peintres ---------------------------------------------------------------------------
# Un peintre reçoit une Surface et la peint. On les combine par face dans les descriptions.

def solid(color, noise=0.04):
    return lambda s: s.fill(color, noise)


def gradient(top, bottom, noise=0.03):
    def paint(s):
        for py in range(s.h):
            t = py / max(1, s.h - 1)
            c = tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(4))
            c = shade(c, FACE_LIGHT[s.face])
            for px in range(s.w):
                s.set(px, py, shade(c, 1 + (s.rng.random() - 0.5) * 2 * noise))
    return paint


def hair(color, streak=0.82, shine=1.12, noise=0.03):
    """Des mèches : des traits verticaux plus sombres, un reflet clair près du haut."""
    def paint(s):
        s.fill(color, noise)
        dark = shade(color, streak)
        for px in range(s.w):
            if s.rng.random() < 0.35:
                start = s.rng.randrange(0, max(1, s.h))
                for py in range(start, min(s.h, start + s.rng.randrange(2, 6))):
                    s.set(px, py, shade(dark, FACE_LIGHT[s.face]))
        if s.face != "bottom" and s.h > 3:
            for px in range(s.w):
                if (px + s.rng.randrange(2)) % 3 == 0:
                    s.set(px, 1, shade(shade(color, shine), FACE_LIGHT[s.face]))
    return paint


def transparent():
    return lambda s: s.clear()


def chain(*painters):
    def paint(s):
        for p in painters:
            p(s)
    return paint


def trim(color, edges="bottom", width=1):
    """Une bordure (galon, ourlet) le long de certains bords."""
    def paint(s):
        c = shade(color, FACE_LIGHT[s.face])
        for e in edges.split(","):
            if e == "bottom":
                s.rect(0, s.h - width, s.w - 1, s.h - 1, c)
            elif e == "top":
                s.rect(0, 0, s.w - 1, width - 1, c)
            elif e == "left":
                s.rect(0, 0, width - 1, s.h - 1, c)
            elif e == "right":
                s.rect(s.w - width, 0, s.w - 1, s.h - 1, c)
    return paint


def band(color, y0, y1):
    """Une bande horizontale (ceinture, galon)."""
    return lambda s: s.rect(0, y0, s.w - 1, y1, shade(color, FACE_LIGHT[s.face]))


def stripe(color, x0, x1, y0=0, y1=99):
    return lambda s: s.rect(x0, y0, x1, min(y1, s.h - 1), shade(color, FACE_LIGHT[s.face]))


def face(skin, eye, hair_color, bangs=2, eye_y=4, sleepy=False, mouth=True, blush=False, white=(245, 245, 250, 255),
         sides=1, brows=None, lashes=None, fierce=False, male=False, mole=None, smile=False):
    """Un visage d'anime en 8x8, regardé de face (x = 0 : côté droit du personnage).

    Les yeux font 2 de large : un trait de cils sombre, puis l'iris clair avec son reflet blanc,
    puis le bas de l'iris plus foncé. fierce : sourcils froncés vers le nez ; sleepy : paupières
    mi-closes (Roxy) ; male : cils plus fins et bouche plus large."""
    lash = lashes or (shade(rgb("#2a1c1c"), 1.0) if not male else shade(hair_color, 0.5))

    def paint(s):
        s.fill(skin, 0.015)
        hc = hair_color
        # Les côtés du visage : les cheveux encadrent les joues.
        for py in range(s.h - 2):
            for k in range(sides):
                s.set(k, py, shade(hc, 0.9))
                s.set(s.w - 1 - k, py, shade(hc, 0.9))
        # La frange, en pointes inégales ; son ombre sur le front.
        for px in range(s.w):
            depth = bangs + (1 if px % 3 == 1 else 0) - (1 if px in (3, 4) and bangs > 1 else 0)
            for py in range(depth):
                s.set(px, py, shade(hc, 0.85 if py == depth - 1 else 1.0))
            if depth > 0 and depth < s.h:
                s.set(px, depth, shade(skin, 0.9))
        # Les yeux. Pour chacun : la colonne extérieure, puis l'intérieure (vers le nez).
        for outer, inner in ((1, 2), (s.w - 2, s.w - 3)):
            if sides > 1:
                outer, inner = (outer + 1, inner + 1) if outer < 4 else (outer - 1, inner - 1)
            if sleepy:
                s.set(outer, eye_y, lash)
                s.set(inner, eye_y, lash)
                s.set(outer, eye_y + 1, shade(eye, 1.15))
                s.set(inner, eye_y + 1, shade(eye, 0.8))
            else:
                s.set(outer, eye_y - 1, lash)
                s.set(inner, eye_y - 1, lash if not fierce else shade(lash, 0.8))
                s.set(outer, eye_y, white)
                s.set(inner, eye_y, shade(eye, 1.1))
                s.set(outer, eye_y + 1, shade(eye, 0.75))
                s.set(inner, eye_y + 1, shade(eye, 0.6))
            if fierce:
                # Le sourcil plonge vers le nez : regard dur.
                s.set(outer, eye_y - 2, brows or lash)
                s.set(inner, eye_y - 1, brows or lash)
            elif brows:
                s.set(outer, eye_y - 2, brows)
                s.set(inner, eye_y - 2, brows)
        # Le nez : une ombre d'un pixel.
        s.set(s.w // 2, eye_y + 2, shade(skin, 0.88))
        if blush:
            pink = rgb("#f2a0a0")
            s.set(1 if sides <= 1 else 2, eye_y + 2, pink)
            s.set(s.w - 2 if sides <= 1 else s.w - 3, eye_y + 2, pink)
        if mole:
            s.set(*mole, shade(skin, 0.55))
        if mouth:
            y = min(s.h - 1, eye_y + 3)
            dark = shade(rgb("#a04848"), 1.0) if smile else shade(skin, 0.72)
            s.set(s.w // 2, y, dark)
            if male or smile:
                s.set(s.w // 2 - 1, y, dark)
    return paint


def side_head(skin, hair_color, hair_rows=3, ear=True):
    """Le côté de la tête : cheveux en haut et vers l'arrière, l'oreille de peau devant."""
    def paint(s):
        hair(hair_color)(s)
        for py in range(hair_rows, s.h - 1):
            for px in range(0, 3 if s.face == "right" else 0):
                pass
        # Une zone de peau (joue, oreille) à l'avant de la tête.
        front_x = range(s.w - 3, s.w) if s.face == "right" else range(0, 3)
        for py in range(hair_rows + 1, s.h - 1):
            for px in front_x:
                s.set(px, py, shade(skin, FACE_LIGHT[s.face]))
        if ear:
            ex = s.w - 4 if s.face == "right" else 3
            s.set(ex, hair_rows + 2, shade(skin, 0.85))
            s.set(ex, hair_rows + 3, shade(skin, 0.85))
    return paint


def boots(color, height=3):
    def paint(s):
        s.rect(0, s.h - height, s.w - 1, s.h - 1, shade(color, FACE_LIGHT[s.face]))
        s.rect(0, s.h - height, s.w - 1, s.h - height, shade(color, FACE_LIGHT[s.face] * 1.15))
    return paint


def eyes_only(eye, eye_y=4, sides=1):
    """Des yeux sur une couche transparente (pour un masque, un visage caché)."""
    return face((0, 0, 0, 0), eye, (0, 0, 0, 0), bangs=0, eye_y=eye_y, mouth=False, sides=0)


def gem(color):
    """Une pierre précieuse : un point clair entouré de sombre."""
    def paint(s):
        s.fill(color, 0.02)
        s.set(s.w // 2, s.h // 2, shade(color, 1.5))
    return paint


# ---- Le corps et ses os ----------------------------------------------------------------------

class Model:
    def __init__(self, name, slim=True):
        self.name = name
        self.bones = []           # (name, parent, pivot java absolu, rotation radians)
        self.cubes = []           # dict
        self.slim = slim
        self._shelf = [0, 64, 0]  # x, y, hauteur de l'étagère courante (rangement des UV des ajouts)

    def bone(self, name, parent, pivot, rotation=(0, 0, 0)):
        self.bones.append((name, parent, pivot, rotation))
        return name

    def cube(self, bone, origin, size, paint, uv=None, inflate=0.0, mirror=False, name=None):
        """origin et size en coordonnées Java, relatives au pivot de l'os ; paint : peintre ou {face: peintre}."""
        w, h, d = size
        if uv is None:
            uv = self._place(math.ceil(w), math.ceil(h), math.ceil(d))
        self.cubes.append({"bone": bone, "origin": origin, "size": size, "uv": uv, "inflate": inflate, "mirror": mirror,
                           "paint": paint, "name": name or f"{bone}_{len(self.cubes)}"})

    def _place(self, w, h, d):
        """Range la boîte UV d'un ajout sous le corps de base (qui occupe le carré 64x64 en haut à gauche)."""
        need_w, need_h = 2 * (w + d), d + h
        x, y, shelf = self._shelf
        if x + need_w > SIZE:
            x, y, shelf = 0, y + shelf, 0
        if y + need_h > SIZE:
            # Plus de place sous le corps : la colonne de droite, à côté du carré de base.
            raise ValueError(f"{self.name} : plus de place dans la texture")
        self._shelf = [x + need_w, y, max(shelf, need_h)]
        return (x, y)

    def humanoid(self, skin, paint):
        """Le corps du jeu, aux places de texture habituelles. paint : {partie: peintre ou {face: peintre}}."""
        arm = 3 if self.slim else 4
        self.bone("head", None, (0, 0, 0))
        self.bone("hat", "head", (0, 0, 0))
        self.bone("body", None, (0, 0, 0))
        self.bone("right_arm", None, (-5, 2, 0))
        self.bone("left_arm", None, (5, 2, 0))
        self.bone("right_leg", None, (-1.9, 12, 0))
        self.bone("left_leg", None, (1.9, 12, 0))
        self.cube("head", (-4, -8, -4), (8, 8, 8), paint["head"], uv=(0, 0), name="head")
        self.cube("hat", (-4, -8, -4), (8, 8, 8), paint.get("hat", transparent()), uv=(32, 0), inflate=0.5, name="hat")
        self.cube("body", (-4, 0, -2), (8, 12, 4), paint["body"], uv=(16, 16), name="body")
        self.cube("right_arm", (-2 if self.slim else -3, -2, -2), (arm, 12, 4), paint["right_arm"], uv=(40, 16), name="right_arm")
        self.cube("left_arm", (-1, -2, -2), (arm, 12, 4), paint["left_arm"], uv=(32, 48), name="left_arm")
        self.cube("right_leg", (-2, 0, -2), (4, 12, 4), paint["right_leg"], uv=(0, 16), name="right_leg")
        self.cube("left_leg", (-2, 0, -2), (4, 12, 4), paint["left_leg"], uv=(16, 48), name="left_leg")

    # ---- Texture ----

    def texture(self, seed):
        img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        rng = random.Random(seed)
        for c in self.cubes:
            u, v = c["uv"]
            w, h, d = (math.ceil(x) for x in c["size"])
            rects = {
                "top": (u + d, v, w, d),
                "bottom": (u + d + w, v, w, d),
                "right": (u, v + d, d, h),
                "front": (u + d, v + d, w, h),
                "left": (u + d + w, v + d, d, h),
                "back": (u + 2 * d + w, v + d, w, h),
            }
            painter = c["paint"]
            for f in FACES:
                p = painter.get(f, painter.get("all")) if isinstance(painter, dict) else painter
                if p is None:
                    continue
                x, y, fw, fh = rects[f]
                if fw > 0 and fh > 0:
                    p(Surface(img, x, y, fw, fh, f, rng))
        return img

    # ---- Blockbench ----

    def bbmodel(self, img):
        """Le modèle au format de Blockbench (Entité moddée, UV en boîte, texture intégrée)."""
        absolute = {}
        for name, parent, pivot, rot in self.bones:
            px, py, pz = pivot
            if parent:
                ax, ay, az = absolute[parent]
                px, py, pz = ax + px, ay + py, az + pz
            absolute[name] = (px, py, pz)

        def bb_origin(name):
            x, y, z = absolute[name]
            return [-x, 24 - y, z]

        elements, by_bone = [], {}
        for c in self.cubes:
            o = bb_origin(c["bone"])
            jx, jy, jz = c["origin"]
            w, h, d = c["size"]
            to_x, to_y = o[0] - jx, o[1] - jy
            from_z = jz + o[2]
            el = {
                "name": c["name"], "box_uv": True, "rescale": False, "locked": False, "render_order": "default",
                "allow_mirror_modeling": True, "from": [to_x - w, to_y - h, from_z], "to": [to_x, to_y, from_z + d],
                "autouv": 0, "color": 0, "inflate": c["inflate"], "origin": o, "uv_offset": list(c["uv"]),
                "mirror_uv": c["mirror"], "faces": {f: {"uv": [0, 0, 0, 0], "texture": 0} for f in
                                                    ("north", "east", "south", "west", "up", "down")},
                "type": "cube", "uuid": str(uuid.uuid4()),
            }
            elements.append(el)
            by_bone.setdefault(c["bone"], []).append(el["uuid"])

        def group(name):
            rot = next(b[3] for b in self.bones if b[0] == name)
            children = by_bone.get(name, []) + [group(b[0]) for b in self.bones if b[1] == name]
            return {"name": name, "origin": bb_origin(name), "color": 0, "uuid": str(uuid.uuid4()), "export": True,
                    "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True, "autouv": 0,
                    "rotation": [-math.degrees(rot[0]), -math.degrees(rot[1]), math.degrees(rot[2])],
                    "children": children}

        buf = io.BytesIO()
        img.save(buf, "PNG")
        source = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()
        return {
            "meta": {"format_version": "5.0", "model_format": "modded_entity", "box_uv": True},
            "name": self.name, "model_identifier": self.name, "modded_entity_version": "1.17",
            "modded_entity_flip_y": True, "visible_box": [1, 2, 0], "variable_placeholders": "",
            "variable_placeholder_buttons": [], "unhandled_root_fields": {},
            "resolution": {"width": SIZE, "height": SIZE},
            "elements": elements,
            "outliner": [group(b[0]) for b in self.bones if b[1] is None],
            "textures": [{"path": "", "name": f"{self.name}.png", "folder": "", "namespace": "", "id": "0", "width": SIZE,
                          "height": SIZE, "uv_width": SIZE, "uv_height": SIZE, "particle": False, "use_as_default": True,
                          "layers_enabled": False, "sync_to_project": "", "render_mode": "default",
                          "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop", "frame_order": "",
                          "frame_interpolate": False, "visible": True, "internal": True, "saved": False,
                          "uuid": str(uuid.uuid4()), "relative_path": "", "source": source}],
        }


# ---- Export : du .bbmodel vers le jeu ----------------------------------------------------------

def export(path):
    """Lit un .bbmodel (éventuellement retouché dans Blockbench) et écrit le modèle et la texture du jeu."""
    bb = json.loads(path.read_text(encoding="utf-8"))
    name = path.stem
    elements = {e["uuid"]: e for e in bb["elements"]}
    tw, th = bb["resolution"]["width"], bb["resolution"]["height"]
    bones = []

    def walk(node, parent):
        o = node["origin"]
        rot = node.get("rotation", [0, 0, 0])
        if parent is None:
            pivot = [-o[0], 24 - o[1], o[2]]
        else:
            po = parent["origin"]
            pivot = [-(o[0] - po[0]), -(o[1] - po[1]), o[2] - po[2]]
        cubes = []
        for child in node["children"]:
            if isinstance(child, str):
                e = elements.get(child)
                if e is None or not e.get("export", True):
                    continue
                w = e["to"][0] - e["from"][0]
                h = e["to"][1] - e["from"][1]
                d = e["to"][2] - e["from"][2]
                cubes.append({
                    "uv": e.get("uv_offset", [0, 0]),
                    "origin": [round(-e["to"][0] + o[0], 4), round(-e["to"][1] + o[1], 4), round(e["from"][2] - o[2], 4)],
                    "size": [round(w, 4), round(h, 4), round(d, 4)],
                    "inflate": e.get("inflate", 0),
                    "mirror": bool(e.get("mirror_uv", False)),
                })
        bones.append({
            "name": node["name"], "parent": parent["name"] if parent else None,
            "pivot": [round(v, 4) for v in pivot],
            "rotation": [round(-math.radians(rot[0]), 5), round(-math.radians(rot[1]), 5), round(math.radians(rot[2]), 5)],
            "cubes": cubes,
        })
        for child in node["children"]:
            if isinstance(child, dict):
                walk(child, node)

    for node in bb["outliner"]:
        if isinstance(node, dict):
            walk(node, None)
    MODELS.mkdir(parents=True, exist_ok=True)
    (MODELS / f"{name}.json").write_text(json.dumps({"texture": [tw, th], "bones": bones}, indent=1), encoding="utf-8")
    src = bb["textures"][0]["source"]
    TEXTURES.mkdir(parents=True, exist_ok=True)
    Image.open(io.BytesIO(base64.b64decode(src.split(",", 1)[1]))).save(TEXTURES / f"{name}.png")
    print(f"exporté : {name}")


# ---- Les pièces communes ---------------------------------------------------------------------

def head(skin, hair_c, eye, back=None, **face_kw):
    """Une tête : visage d'anime devant, cheveux derrière et dessus, joues sur les côtés."""
    return {
        "front": face(skin, eye, hair_c, **face_kw),
        "right": side_head(skin, hair_c), "left": side_head(skin, hair_c),
        "back": back or hair(hair_c), "top": hair(hair_c), "bottom": solid(skin),
    }


def hair_shell(hair_c, bangs=2, sides=True, back=True, top=True):
    """La couche « chapeau » du jeu (gonflée d'un demi-pixel) : des cheveux en relief au-dessus de la tête.
    Devant, seule la frange est peinte (le visage reste visible) ; sur les côtés, les mèches couvrent le haut
    et l'arrière en laissant la joue et l'oreille."""
    t = transparent()

    def fringe(s):
        s.clear()
        for px in range(s.w):
            depth = max(0, bangs - 1 + (1 if px % 3 == 1 else 0) - (1 if px in (3, 4) else 0))
            for py in range(depth):
                s.set(px, py, shade(shade(hair_c, 1.05 if py == 0 else 0.92), FACE_LIGHT[s.face]))

    def side(s):
        hair(hair_c)(s)
        front_x = range(s.w - 4, s.w) if s.face == "right" else range(0, 4)
        for py in range(2, s.h):
            for px in front_x:
                s.set(px, py, (0, 0, 0, 0))
        for py in range(s.h - 2, s.h):
            for px in range(s.w):
                s.set(px, py, (0, 0, 0, 0))

    return {"front": fringe, "right": side if sides else t, "left": side if sides else t,
            "back": hair(hair_c) if back else t, "top": hair(hair_c) if top else t, "bottom": t}


def bust(m, paint, y=2.0, depth=1.2, width=6):
    """La poitrine : un volume sur le devant du buste, peint comme le haut de la tenue.

    Le bloc principal porte une ombre dessous et une ligne au milieu ; au-delà d'un pixel de relief, un
    second bloc plus étroit arrondit le haut, pour une poitrine forte (Ghislaine, Zenith, Eris, Lilia)."""
    def shaded(s):
        paint(s)
        if s.face == "front":
            s.rect(0, s.h - 1, s.w - 1, s.h - 1, shade(s.get(s.w // 2, 0), 0.8))
            s.set(s.w // 2 - 1 + s.w % 2, s.h - 2, shade(s.get(s.w // 2, 0), 0.85))
        elif s.face == "bottom":
            s.rect(0, 0, s.w - 1, s.h - 1, shade(s.get(0, 0), 0.7))
    height = 3.8 if depth > 1.2 else 2.6
    m.cube("body", (-width / 2, y, -2 - depth), (width, height, depth), shaded, name="bust")
    if depth > 1.2:
        # Le haut arrondi : un palier qui fait la transition avec le buste.
        m.cube("body", (-width / 2 + 0.5, y - 0.8, -2 - depth * 0.55), (width - 1, 0.8, depth * 0.55), paint, name="bust_top")


def arm_details(m, skin, cuff=None, glove=None, pauldron=None, slim=True, bracer=None):
    """Des bras finis : une main de peau (ou de gant) un peu plus large, un poignet de manche en relief,
    et, pour les guerriers, une épaulette. Les cubes sont posés sur les os des bras du jeu."""
    w = 3 if slim else 4
    for bone, x in (("right_arm", -2 if slim else -3), ("left_arm", -1)):
        m.cube(bone, (x, 8, -2), (w, 2, 4), chain(solid(glove or skin), band(shade(glove or skin, 0.85), 0, 0)),
               inflate=0.12, name=f"{bone}_hand")
        if cuff:
            m.cube(bone, (x, 6.5, -2), (w, 1.5, 4), chain(solid(cuff), band(shade(cuff, 1.15), 0, 0)), inflate=0.3,
                   name=f"{bone}_cuff")
        if bracer:
            m.cube(bone, (x, 4, -2), (w, 3, 4), chain(solid(bracer), band(shade(bracer, 1.2), 0, 0)), inflate=0.25,
                   name=f"{bone}_bracer")
        if pauldron:
            m.cube(bone, (x - 0.5 if bone == "right_arm" else x, -2.6, -2.5), (w + 0.5, 3, 5),
                   chain(solid(pauldron), trim(shade(pauldron, 1.25), "bottom")), inflate=0.2, name=f"{bone}_pauldron")


def long_hair(m, hair_c, length, width=8.5, name="hair_back", y=-7.5):
    """Une chevelure qui tombe dans le dos (os « hair_back » : elle ondule à la marche)."""
    b = m.bone(name, "head", (0, y, 4))
    m.cube(b, (-width / 2, 0, 0), (width, length, 1.5),
           chain(hair(hair_c), lambda s: s.rect(0, s.h - 1, s.w - 1, s.h - 1, shade(shade(hair_c, 0.8), FACE_LIGHT[s.face]))
                 if s.face in ("front", "back") else None), name=name)
    return b


def locks(m, hair_c, length, x=3.6, y=-4, z=-2.2, w=1.5, prefix="hair", rot=0.0, tie=None):
    """Deux mèches ou couettes de part et d'autre du visage (hair_right / hair_left) ; rot < 0 les écarte."""
    for side, sx in (("right", -1), ("left", 1)):
        b = m.bone(f"{prefix}_{side}", "head", (sx * x, y, z), (0, 0, sx * rot))
        m.cube(b, (-w / 2, 0, -w / 2), (w, length, w), hair(hair_c), name=f"{prefix}_{side}")
        if tie:
            m.cube(b, (-w / 2 - 0.25, 0, -w / 2 - 0.25), (w + 0.5, 1, w + 0.5), solid(tie), name=f"{prefix}_tie_{side}")


def skirt(m, color, length=5, flare=1.0, trim_c=None, front=None, y=11):
    """Une jupe ou robe qui s'évase sous la taille (os « skirt » : elle suit les jambes)."""
    m.bone("skirt", "body", (0, y, 0))
    top_paint = chain(solid(color), front) if front else solid(color)
    hem = [solid(color)] + ([front] if front else []) + ([trim(trim_c, "bottom")] if trim_c else [])
    m.cube("skirt", (-4.5, 0, -2.5), (9, length, 5), top_paint, name="skirt_top")
    m.cube("skirt", (-4.5 - flare / 2, length - 1, -2.5 - flare / 2), (9 + flare, length, 5 + flare), chain(*hem),
           name="skirt_hem")


def cape(m, color, length=14, lining=None, trim_c=None, collar=None):
    """Une cape ou les pans d'un manteau, dans le dos (os « cape » : elle flotte à la course)."""
    m.bone("cape", "body", (0, 0, 2.2), (0.06, 0, 0))
    paint = {"back": chain(solid(color), trim(trim_c, "bottom,left,right")) if trim_c else solid(color),
             "front": solid(lining or shade(color, 0.7)), "all": solid(color)}
    m.cube("cape", (-4.5, 0, 0), (9, length, 1), paint, name="cape")
    if collar:
        m.cube("body", (-4.5, -1.2, -2.5), (9, 2, 5), solid(collar), name="collar")


def ears(m, color, inner, beast=False):
    """Des oreilles : pointues d'elfe sur les côtés, ou de bête sur le dessus de la tête."""
    for side, sx in (("right", -1), ("left", 1)):
        if beast:
            b = m.bone(f"ear_{side}", "head", (sx * 2.8, -8, 0), (0, 0, sx * 0.2))
            m.cube(b, (-1.25, -3, -0.5), (2.5, 3, 1), {"front": chain(solid(color), stripe(inner, 1, 1, 1, 2)),
                                                    "all": solid(color)}, name=f"ear_{side}")
        else:
            b = m.bone(f"ear_{side}", "head", (sx * 4, -4, 0.5), (0, 0, sx * -0.35))
            m.cube(b, (0 if sx > 0 else -2, -1, -0.5), (2, 1.5, 1), solid(color), name=f"ear_{side}")
            m.cube(b, (2 if sx > 0 else -3, -1.5, -0.5), (1, 1, 1), solid(color), name=f"ear_tip_{side}")


def tail(m, color, tip=None, length=10):
    """Une queue de bête-folk (os « tail » : elle ondule toujours un peu)."""
    m.bone("tail", "body", (0, 10.5, 2), (0.75, 0, 0))
    m.cube("tail", (-0.75, 0, -0.75), (1.5, length, 1.5), chain(hair(color), band(tip, length - 2, length - 1)) if tip else hair(color),
           name="tail")


def outfit_arm(cloth, skin, cuff=None, glove=None, bare=False):
    if bare:
        return chain(solid(skin), band(glove, 9, 11)) if glove else solid(skin)
    p = [solid(cloth)]
    if cuff:
        p.append(band(cuff, 9, 9))
    p.append(band(glove, 10, 11) if glove else band(skin, 11, 11))
    return chain(*p)


def legs(pants, boot, boot_h=4):
    return chain(solid(pants), boots(boot, boot_h))


# ---- Les personnages -------------------------------------------------------------------------
# Les couleurs suivent le design de l'anime : peau, cheveux, yeux et tenue de chacun.

def muscles(skin, abs_=True):
    """Le modelé d'un torse nu : pectoraux et abdominaux en ombres douces."""
    def paint(s):
        if s.face != "front":
            return
        d = shade(skin, 0.86)
        for x in (1, 2, 5, 6):
            s.set(x, 3, d)
        s.set(3, 2, d)
        s.set(4, 2, d)
        if abs_:
            for y in (5, 7, 9):
                s.set(3, y, d)
                s.set(4, y, d)
            for y in range(4, 10):
                s.set(4 if y % 2 else 3, y, shade(skin, 0.92))
    return paint


def arm_shading(skin):
    """Un bras nu : l'ombre du biceps et du coude."""
    def paint(s):
        s.fill(skin, 0.015)
        if s.face in ("front", "back", "right", "left"):
            s.rect(0, 5, s.w - 1, 5, shade(skin, 0.9))
            s.rect(0, 2, 0, 4, shade(skin, 0.93))
    return paint


def roxy():
    """Roxy Migurdia : petite Migurd aux cheveux bleus en deux longues tresses, yeux bleus mi-clos,
    grand chapeau pointu de mage, robe de voyage brune à galons dorés sur une tenue claire, bottes."""
    m = Model("roxy", slim=True)
    skin, hair_c, eye = rgb("#f8e2d2"), rgb("#3a5ccc"), rgb("#3a64d0")
    robe, robe_dark, gold, cream = rgb("#5c4432"), rgb("#3f2d20"), rgb("#d8b060"), rgb("#e8dcc4")
    hat_c, boot = rgb("#4a3a2c"), rgb("#2e2420")
    top = chain(solid(robe), stripe(cream, 2, 5), stripe(gold, 1, 1), stripe(gold, 6, 6))
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, sleepy=True, sides=1, blush=True),
        "hat": hair_shell(hair_c, bangs=2, top=False),
        "body": {"front": chain(top, band(robe_dark, 7, 7), lambda s: [s.set(3, y, shade(gold, 1.1)) for y in (1, 3, 5)]),
                 "back": chain(solid(robe), band(gold, 7, 7)), "all": solid(robe)},
        "right_arm": solid(robe), "left_arm": solid(robe),
        "right_leg": chain(solid(rgb("#e0d2b8")), boots(boot, 4)),
        "left_leg": chain(solid(rgb("#e0d2b8")), boots(boot, 4)),
    })
    bust(m, chain(solid(cream), stripe(robe, 0, 0), stripe(robe, 5, 5)), depth=0.7, width=5)
    arm_details(m, skin, cuff=gold)
    # Le chapeau : un large bord, une calotte, une pointe qui retombe vers l'arrière.
    m.bone("hat_brim", "head", (0, -8, 0))
    m.cube("hat_brim", (-7, -1, -7), (14, 1, 14), chain(solid(hat_c), trim(robe_dark, "bottom,top,left,right")), name="brim")
    m.cube("hat_brim", (-4.5, -4, -4.5), (9, 3, 9), chain(solid(hat_c), band(gold, 2, 2)), name="crown")
    m.bone("hat_tip", "hat_brim", (0, -4, 0.5), (-0.35, 0, 0))
    m.cube("hat_tip", (-3, -3, -3), (6, 3, 6), solid(hat_c), name="tip")
    m.bone("hat_point", "hat_tip", (0, -3, 0.5), (-0.5, 0, 0.1))
    m.cube("hat_point", (-1.5, -3, -1.5), (3, 3, 3), solid(shade(hat_c, 0.9)), name="point")
    # Les deux tresses, qui partent derrière les oreilles et tombent sur la poitrine.
    for side, x in (("right", -3.4), ("left", 3.4)):
        b = m.bone(f"braid_{side}", "head", (x, -2.5, 0.5), (-0.3, 0, 0.1 if side == "right" else -0.1))
        m.cube(b, (-1, 0, -1), (2, 10, 2), chain(hair(hair_c), band(shade(hair_c, 0.75), 3, 3), band(shade(hair_c, 0.75), 6, 6)),
               name=f"braid_{side}")
        m.cube(b, (-0.75, 10, -0.75), (1.5, 1, 1.5), solid(gold), name=f"braid_tie_{side}")
    # La robe : une jupe longue qui s'évase.
    skirt(m, robe, length=5, flare=1.5, trim_c=gold, front=stripe(cream, 3, 5))
    # La capeline sur les épaules.
    m.cube("body", (-4.5, -0.2, -2.5), (9, 3, 5), chain(solid(robe_dark), trim(gold, "bottom")), inflate=0.1, name="capelet")
    return m


roxy.egg = ("#5c4432", "#3a5ccc")


# ---- La famille Greyrat ----------------------------------------------------------------------

def paul():
    """Paul Greyrat : épéiste aux cheveux châtain clair en bataille, yeux verts, grain de beauté sous l'œil
    gauche, gilet de cuir sur chemise claire, brassards et gants de cuir."""
    m = Model("paul", slim=False)
    skin, hair_c, eye = rgb("#f0d0b0"), rgb("#8a6640"), rgb("#4a8a4a")
    leather, shirt, pants, boot, belt = rgb("#6e4a2c"), rgb("#e2dccc"), rgb("#3a3c4a"), rgb("#2c221c"), rgb("#2a1e16")
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, male=True, brows=shade(hair_c, 0.7), mole=(6, 6),
                     back=chain(hair(hair_c), band(shade(hair_c, 0.85), 7, 7))),
        "hat": hair_shell(hair_c, bangs=3),
        "body": {"front": chain(solid(shirt), stripe(leather, 0, 2), stripe(leather, 5, 7), band(belt, 8, 8),
                                lambda s: s.set(4, 8, rgb("#c0a060")), lambda s: [s.set(3, y, shade(shirt, 0.88)) for y in (0, 1)],
                                lambda s: [s.set(1 + i // 2, i, shade(belt, 0.9)) for i in range(0, 8)]),
                 "all": chain(solid(leather), band(belt, 8, 8))},
        "right_arm": chain(solid(shirt), lambda s: s.rect(0, 5, s.w - 1, 5, shade(shirt, 0.9))),
        "left_arm": chain(solid(shirt), lambda s: s.rect(0, 5, s.w - 1, 5, shade(shirt, 0.9))),
        "right_leg": legs(pants, boot, 5), "left_leg": legs(pants, boot, 5),
    })
    arm_details(m, skin, glove=rgb("#5a3a22"), bracer=leather, slim=False)
    # Le fourreau au côté gauche, et une nuque en bataille.
    m.cube("body", (3.6, 7, -1), (1, 6, 2), chain(solid(rgb("#3a2a1e")), band(rgb("#b09050"), 0, 0)), name="scabbard")
    m.bone("hair_back", "head", (0, -2, 4), (0.15, 0, 0))
    m.cube("hair_back", (-4, 0, 0), (8, 2, 1), hair(hair_c), name="hair_back")
    return m


paul.egg = ("#6e4a2c", "#8a6640")


def zenith():
    """Zenith Greyrat : cheveux blonds ondulés, yeux bleus doux, robe blanche de soigneuse à galons bleus."""
    m = Model("zenith", slim=True)
    skin, hair_c, eye = rgb("#fae4d2"), rgb("#ecd27a"), rgb("#4a86d8")
    white, blue, boot = rgb("#eeeae2"), rgb("#4a6aa8"), rgb("#7a6250")
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, sides=1, blush=True, smile=True),
        "hat": hair_shell(hair_c, bangs=2),
        "body": {"front": chain(solid(white), stripe(blue, 3, 4), band(blue, 7, 7), lambda s: s.set(3, 1, rgb("#d8b060"))),
                 "all": chain(solid(white), band(blue, 7, 7))},
        "right_arm": solid(white), "left_arm": solid(white),
        "right_leg": legs(white, boot), "left_leg": legs(white, boot),
    })
    bust(m, chain(solid(white), stripe(blue, 2, 3)), depth=2.6, width=7)
    arm_details(m, skin, cuff=blue)
    long_hair(m, hair_c, 13, width=9)
    locks(m, hair_c, 7, x=4.3, y=-4, z=-1.6, w=1.3)
    skirt(m, white, length=5, flare=1.5, trim_c=blue, front=stripe(blue, 4, 4))
    return m


zenith.egg = ("#eeeae2", "#ecd27a")


def maid(m, skin, hair_c, eye, black, white, boot, bust_depth, **face_kw):
    """La tenue de servante de la maison Greyrat : robe noire, tablier blanc, coiffe, manchettes."""
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, **face_kw),
        "hat": hair_shell(hair_c, bangs=face_kw.get("bangs", 2)) | {
            "top": chain(hair(hair_c), stripe(white, 0, 7, 1, 2))},
        "body": {"front": chain(solid(black), stripe(white, 1, 6, 4, 11), band(white, 0, 0), lambda s: s.set(3, 1, rgb("#8a2a3a")),
                                lambda s: s.set(4, 1, rgb("#8a2a3a"))),
                 "back": chain(solid(black), band(white, 7, 7), stripe(white, 3, 4, 6, 8)), "all": solid(black)},
        "right_arm": solid(black), "left_arm": solid(black),
        "right_leg": legs(rgb("#f0f0ec"), boot, 3), "left_leg": legs(rgb("#f0f0ec"), boot, 3),
    })
    bust(m, chain(solid(black), stripe(white, 1, 4, 1, 2)), depth=bust_depth)
    arm_details(m, skin, cuff=white)
    # La coiffe de servante, en relief sur le dessus de la tête.
    m.cube("head", (-4, -8.8, -2), (8, 1, 2), chain(solid(white), trim(shade(white, 0.85), "bottom")), name="headdress")


def lilia():
    """Lilia : servante de la maison, cheveux roux (comme sa fille Aisha) tirés en chignon, regard calme mi-clos, robe noire et tablier."""
    m = Model("lilia", slim=True)
    skin, hair_c, eye = rgb("#f2d6c0"), rgb("#9c3c26"), rgb("#6a4a3a")
    maid(m, skin, hair_c, eye, rgb("#26262e"), rgb("#f2f2ee"), rgb("#1e1e22"), 2.4, bangs=2, sleepy=True)
    m.bone("hair_bun", "head", (0, -6, 4))
    m.cube("hair_bun", (-2, -1.5, 0), (4, 3, 2), hair(hair_c), name="hair_bun")
    skirt(m, rgb("#26262e"), length=5, flare=1.2, front=stripe(rgb("#f2f2ee"), 2, 6))
    return m


lilia.egg = ("#26262e", "#f2f2ee")


def norn():
    """Norn Greyrat : blonde aux yeux bleus comme sa mère, en uniforme de l'université de magie de Ranoa
    (veste bleu nuit, chemise blanche, ruban rouge)."""
    m = Model("norn", slim=True)
    skin, hair_c, eye = rgb("#fae4d4"), rgb("#f0d080"), rgb("#4a86d8")
    navy, white, red, boot = rgb("#2c3a5c"), rgb("#f4f4f0"), rgb("#c8343c"), rgb("#3a2a22")
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=3, sides=1, blush=True),
        "hat": hair_shell(hair_c, bangs=3),
        "body": {"front": chain(solid(navy), stripe(white, 2, 5, 0, 6), lambda s: s.rect(3, 1, 4, 2, shade(red, 1.0)),
                                stripe(shade(navy, 1.3), 1, 1), stripe(shade(navy, 1.3), 6, 6)),
                 "all": solid(navy)},
        "right_arm": solid(navy), "left_arm": solid(navy),
        "right_leg": legs(rgb("#26262c"), boot, 3), "left_leg": legs(rgb("#26262c"), boot, 3),
    })
    bust(m, chain(solid(white), stripe(navy, 0, 0), stripe(navy, 5, 5)), depth=0.6, width=6)
    arm_details(m, skin, cuff=white)
    long_hair(m, hair_c, 7)
    locks(m, hair_c, 5, x=4.3, y=-4, z=-1.6, w=1.2, tie=red)
    skirt(m, navy, length=4, flare=1.5, trim_c=shade(navy, 1.4))
    return m


norn.egg = ("#2c3a5c", "#f0d080")


def aisha():
    """Aisha Greyrat : petite servante surdouée, cheveux roux en queue de cheval, yeux verts, tenue de servante."""
    m = Model("aisha", slim=True)
    skin, hair_c, eye = rgb("#f8dcc8"), rgb("#9c3c26"), rgb("#4a9a6a")
    maid(m, skin, hair_c, eye, rgb("#2e2e3a"), rgb("#f2f2ee"), rgb("#1e1e22"), 0.6, bangs=2, sides=1, smile=True)
    m.bone("hair_tail", "head", (0, -7, 4.2), (0.35, 0, 0))
    m.cube("hair_tail", (-1.25, -0.5, 0), (2.5, 10, 2), hair(hair_c), name="hair_tail")
    m.cube("hair_tail", (-1.5, -0.75, -0.25), (3, 1, 2.5), solid(rgb("#e8c040")), name="hair_tail_tie")
    skirt(m, rgb("#2e2e3a"), length=4, flare=1.2, front=stripe(rgb("#f2f2ee"), 2, 6))
    return m


aisha.egg = ("#2e2e3a", "#9c3c26")


# ---- Les maîtres et compagnons ---------------------------------------------------------------

def ghislaine():
    """Ghislaine Dedoldia : grande guerrière bête-folk à la peau sombre, cheveux noirs, oreilles et queue de
    panthère, yeux dorés, cache-œil sur l'œil droit, corps musclé couvert de cicatrices, tenue de cuir et de fourrure."""
    m = Model("ghislaine", slim=False)
    skin, hair_c, eye = rgb("#6e4630"), rgb("#1e1a1c"), rgb("#e0b030")
    leather, fur, boot = rgb("#3e2a1e"), rgb("#9a8a7a"), rgb("#2a1e16")
    patch, scar = rgb("#141414"), shade(rgb("#6e4630"), 1.35)

    def eyepatch(s):
        s.rect(0, 3, 3, 5, patch)
        for x in range(3, 8):
            s.set(x, 3 - (x - 3) // 2, patch)

    def scars(s):
        if s.face == "front":
            s.set(1, 5, scar)
            s.set(2, 6, scar)
            s.set(6, 2, scar)
            s.set(7, 4, scar)

    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=1, fierce=True) | {
            "front": chain(face(skin, eye, hair_c, bangs=1, fierce=True), eyepatch, lambda s: s.set(5, 6, scar))},
        "hat": hair_shell(hair_c, bangs=1),
        "body": {"front": chain(solid(skin), muscles(skin), scars, band(leather, 9, 11), band(fur, 9, 9)),
                 "all": chain(solid(skin), band(leather, 1, 3), band(leather, 9, 11))},
        "right_arm": chain(arm_shading(skin), lambda s: s.set(1, 3, scar)), "left_arm": arm_shading(skin),
        "right_leg": chain(legs(leather, boot, 5), band(fur, 0, 0)), "left_leg": chain(legs(leather, boot, 5), band(fur, 0, 0)),
    })
    bust(m, chain(solid(leather), band(fur, 0, 0)), depth=3.0, width=7)
    arm_details(m, skin, glove=leather, bracer=leather, pauldron=fur, slim=False)
    long_hair(m, hair_c, 9, width=8.5)
    ears(m, hair_c, rgb("#a07a5a"), beast=True)
    tail(m, hair_c, length=12)
    return m


ghislaine.egg = ("#6e4630", "#1e1a1c")


def ruijerd():
    """Ruijerd Superdia : guerrier Superd au teint pâle et au crâne rasé, joyau rouge au milieu du front,
    cicatrice au visage, tunique claire et pantalon sombre, brassards ; sa lance blanche à trois pointes."""
    m = Model("ruijerd", slim=False)
    skin, eye = rgb("#ece2d4"), rgb("#c03a32")
    tunic, pants, boot = rgb("#cfc6ae"), rgb("#3e4656"), rgb("#2a241e")
    scar = shade(skin, 0.72)

    def scarred(s):
        # La cicatrice passe au-dessus et au-dessous de l'œil gauche, sans l'effacer.
        for x, y in ((6, 1), (6, 2), (6, 6), (5, 7)):
            s.set(x, y, scar)

    m.humanoid(skin, {
        "head": {"front": chain(face(skin, eye, skin, bangs=0, sides=0, male=True, fierce=True, brows=rgb("#4f6a52"),
                                     lashes=rgb("#3a2e2c")), scarred),
                 "right": solid(skin, 0.02), "left": solid(skin, 0.02), "back": solid(skin, 0.02),
                 # Le crâne rasé garde l'ombre verte des cheveux Superd.
                 "top": solid(rgb("#c4d2bc"), 0.05), "bottom": solid(skin)},
        "body": {"front": chain(solid(tunic), stripe(shade(tunic, 0.8), 3, 4), band(rgb("#6a4a30"), 8, 8),
                                lambda s: s.set(4, 8, rgb("#b09050"))),
                 "all": chain(solid(tunic), band(rgb("#6a4a30"), 8, 8))},
        "right_arm": solid(tunic), "left_arm": solid(tunic),
        "right_leg": legs(pants, boot, 4), "left_leg": legs(pants, boot, 4),
    })
    arm_details(m, skin, bracer=rgb("#5a4a3a"), slim=False)
    # Le joyau rouge du front, en relief : son troisième œil.
    m.cube("head", (-0.75, -7, -4.6), (1.5, 1.5, 0.6), gem(rgb("#e01c2c")), name="jewel")
    return m


ruijerd.egg = ("#cfc6ae", "#e01c2c")


def eris():
    """Eris Boreas Greyrat : épéiste aux longs cheveux rouge vif jusqu'à la taille, yeux rouges au regard
    farouche, tenue de voyage rouge et noire, gants et brassards."""
    m = Model("eris", slim=True)
    skin, hair_c, eye = rgb("#f8dcc8"), rgb("#d0242c"), rgb("#7a1c1e")
    red, black, boot, white = rgb("#a82a2e"), rgb("#26222a"), rgb("#2a1e1a"), rgb("#ece6dc")
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, sides=1, fierce=True),
        "hat": hair_shell(hair_c, bangs=2),
        "body": {"front": chain(solid(red), stripe(white, 3, 4, 0, 3), stripe(black, 2, 5, 5, 11), band(black, 8, 8),
                                lambda s: s.set(3, 8, rgb("#d8b060"))),
                 "all": chain(solid(red), band(black, 8, 8))},
        "right_arm": solid(red), "left_arm": solid(red),
        "right_leg": legs(black, boot, 5), "left_leg": legs(black, boot, 5),
    })
    bust(m, chain(solid(red), stripe(white, 2, 3)), depth=2.6, width=7)
    arm_details(m, skin, glove=black, bracer=black)
    long_hair(m, hair_c, 15, width=9)
    locks(m, hair_c, 6, x=4.3, y=-4, z=-1.6, w=1.3)
    skirt(m, black, length=3, flare=1.0, trim_c=red)
    return m


eris.egg = ("#a82a2e", "#d0242c")


def sylphie():
    """Sylphiette : quart d'elfe aux cheveux blancs (verts dans son enfance) coupés courts, yeux rouges,
    oreilles un peu pointues, tenue de mage blanche et verte."""
    m = Model("sylphie", slim=True)
    skin, hair_c, eye = rgb("#fbe6d8"), rgb("#e6eaf0"), rgb("#c03838")
    green, white, brown, boot = rgb("#3e7a52"), rgb("#f0f0e8"), rgb("#6a4e36"), rgb("#4a3626")
    # Le blanc se lit mal contre la peau : on souligne les mèches d'un gris bleuté.
    silver = lambda s: hair(hair_c, streak=0.78, shine=1.0)(s)
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, sides=1, blush=True, back=silver) | {"top": silver},
        "hat": hair_shell(hair_c, bangs=3),
        "body": {"front": chain(solid(white), stripe(green, 0, 1), stripe(green, 6, 7), band(brown, 8, 8)),
                 "all": chain(solid(green), band(brown, 8, 8))},
        "right_arm": solid(green), "left_arm": solid(green),
        "right_leg": legs(rgb("#3a3a44"), boot, 4), "left_leg": legs(rgb("#3a3a44"), boot, 4),
    })
    bust(m, chain(solid(white), stripe(green, 0, 0), stripe(green, 5, 5)), depth=0.6, width=6)
    arm_details(m, skin, cuff=white)
    long_hair(m, hair_c, 4)
    ears(m, skin, skin)
    skirt(m, green, length=4, flare=1.0, trim_c=white)
    return m


sylphie.egg = ("#3e7a52", "#e6eaf0")


def rudeus():
    """Rudeus Greyrat : mage aux cheveux châtains de son père, yeux verts, longue robe grise de mage
    à galons bruns sur une chemise claire, bottes de voyage."""
    m = Model("rudeus", slim=False)
    skin, hair_c, eye = rgb("#f0d4b8"), rgb("#7a5634"), rgb("#4a8a4a")
    robe, robe_dark, trim_c, shirt = rgb("#6c6e74"), rgb("#4a4c52"), rgb("#7a5a3a"), rgb("#e4ded0")
    pants, boot, belt = rgb("#3a3a44"), rgb("#2c221c"), rgb("#3a2a1e")
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, sides=1, male=True, brows=shade(hair_c, 0.7)),
        "hat": hair_shell(hair_c, bangs=3),
        "body": {"front": chain(solid(robe), stripe(shirt, 3, 4), stripe(trim_c, 2, 2), stripe(trim_c, 5, 5), band(belt, 8, 8)),
                 "back": chain(solid(robe), band(belt, 8, 8)), "all": solid(robe)},
        "right_arm": solid(robe), "left_arm": solid(robe),
        "right_leg": legs(pants, boot, 5), "left_leg": legs(pants, boot, 5),
    })
    arm_details(m, skin, cuff=trim_c, slim=False)
    # Le bas de la robe, ouvert devant, et le col sur les épaules.
    skirt(m, robe, length=5, flare=1.2, trim_c=trim_c, front=stripe(pants, 3, 4))
    m.cube("body", (-4.5, -0.2, -2.5), (9, 2, 5), chain(solid(robe_dark), trim(trim_c, "bottom")), inflate=0.1, name="collar")
    m.bone("hair_back", "head", (0, -2, 4), (0.15, 0, 0))
    m.cube("hair_back", (-4, 0, 0), (8, 2, 1), hair(hair_c), name="hair_back")
    return m


rudeus.egg = ("#6c6e74", "#7a5634")


# ---- Les puissants ---------------------------------------------------------------------------

def orsted():
    """Orsted, le Dieu Dragon : cheveux argentés, yeux dorés au regard perçant qui glace le sang,
    long manteau noir à col haut, gants noirs."""
    m = Model("orsted", slim=False)
    skin, hair_c, eye = rgb("#ece0d4"), rgb("#d4d8e0"), rgb("#e8b420")
    coat, inner, boot, trim_c = rgb("#1c1c24"), rgb("#3a3a48"), rgb("#141418"), rgb("#8a7a50")

    def sanpaku(s):
        # Des iris petits, du blanc tout autour : le regard qui fait peur à tout le monde.
        for outer, inner_x in ((1, 2), (6, 5)):
            s.set(outer, 4, rgb("#f0f0f4"))
            s.set(inner_x, 4, eye)
            s.set(outer, 5, rgb("#f0f0f4"))
            s.set(inner_x, 5, shade(eye, 0.6))

    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, sides=1, male=True, fierce=True, brows=shade(hair_c, 0.5)) | {
            "front": chain(face(skin, eye, hair_c, bangs=2, sides=1, male=True, fierce=True, brows=shade(hair_c, 0.5)), sanpaku)},
        "hat": hair_shell(hair_c, bangs=3),
        "body": {"front": chain(solid(coat), stripe(inner, 3, 4), stripe(trim_c, 2, 2), stripe(trim_c, 5, 5)),
                 "all": solid(coat)},
        "right_arm": solid(coat), "left_arm": solid(coat),
        "right_leg": legs(rgb("#26262e"), boot, 6), "left_leg": legs(rgb("#26262e"), boot, 6),
    })
    arm_details(m, skin, glove=rgb("#101014"), cuff=trim_c, slim=False)
    long_hair(m, hair_c, 6)
    cape(m, coat, length=18, lining=rgb("#4a1e24"), trim_c=trim_c, collar=coat)
    return m


orsted.egg = ("#1c1c24", "#d4d8e0")


def badigadi():
    """Badigadi, roi démon immortel : géant à la peau sombre, longs cheveux violets, six bras musclés,
    toujours hilare ; torse nu, ceinture rouge, bracelets d'or."""
    m = Model("badigadi", slim=False)
    skin, hair_c, eye = rgb("#4a4050"), rgb("#8a48c0"), rgb("#f0c030")
    pants, sash, boot, gold = rgb("#2a2a36"), rgb("#b0302c"), rgb("#1a1a1e"), rgb("#d8b040")

    def grin(s):
        for x in range(2, 6):
            s.set(x, 6, rgb("#f0ece4"))
        s.set(2, 7, rgb("#3a1a1a"))
        s.set(5, 7, rgb("#3a1a1a"))
        s.set(3, 7, rgb("#8a2a2a"))
        s.set(4, 7, rgb("#8a2a2a"))

    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=1, male=True, brows=hair_c, mouth=False) | {
            "front": chain(face(skin, eye, hair_c, bangs=1, male=True, brows=hair_c, mouth=False), grin)},
        "hat": hair_shell(hair_c, bangs=2),
        "body": {"front": chain(solid(skin), muscles(skin), band(sash, 10, 11)), "all": chain(solid(skin), band(sash, 10, 11))},
        "right_arm": arm_shading(skin), "left_arm": arm_shading(skin),
        "right_leg": legs(pants, boot, 3), "left_leg": legs(pants, boot, 3),
    })
    arm_details(m, skin, bracer=gold, slim=False)
    long_hair(m, hair_c, 14, width=9)
    # Deux paires de bras en plus : ils partent du dos, derrière les vrais bras, et s'écartent du corps.
    for row, y in ((1, 3.5), (2, 7)):
        for side, sx in (("right", -1), ("left", 1)):
            b = m.bone(f"extra_arm_{row}_{side}", "body", (sx * 4.5, y, 3), (0.15 * row, 0, -sx * (0.45 + 0.2 * row)))
            x = -2 if sx < 0 else -1
            m.cube(b, (x, -1, -1.5), (3, 9, 3), arm_shading(skin), name=f"extra_arm_{row}_{side}")
            m.cube(b, (x, 5, -1.5), (3, 1.5, 3), solid(gold), inflate=0.2, name=f"extra_bracer_{row}_{side}")
            m.cube(b, (x, 7.5, -1.5), (3, 2, 3), solid(shade(skin, 1.05)), inflate=0.15, name=f"extra_hand_{row}_{side}")
    return m


badigadi.egg = ("#4a4050", "#8a48c0")


def kishirika():
    """Kishirika Kishirisu, l'impératrice démon : toute petite, longues couettes violettes, petites cornes,
    yeux démoniaques dépareillés, tenue noire et rouge avec une cape."""
    m = Model("kishirika", slim=True)
    skin, hair_c = rgb("#f0e0e4"), rgb("#9a58d0")
    black, red, boot = rgb("#24202a"), rgb("#b02a3a"), rgb("#1a1a1e")

    def demon_eyes(s):
        # Un œil rouge, un œil doré : les yeux démoniaques qu'elle offre.
        for x, c in ((1, rgb("#e02a3a")), (2, rgb("#8a1018")), (5, rgb("#f0c030")), (6, rgb("#a07010"))):
            s.set(x, 5, c)
        s.set(1, 4, rgb("#f5f5fa"))
        s.set(2, 4, rgb("#c01a2a"))
        s.set(6, 4, rgb("#f5f5fa"))
        s.set(5, 4, rgb("#d8a020"))

    m.humanoid(skin, {
        "head": head(skin, hair_c, rgb("#c01a2a"), bangs=2, sides=1, smile=True) | {
            "front": chain(face(skin, rgb("#c01a2a"), hair_c, bangs=2, sides=1, smile=True), demon_eyes)},
        "hat": hair_shell(hair_c, bangs=2),
        "body": {"front": chain(solid(black), stripe(red, 3, 4), band(red, 7, 7)), "all": solid(black)},
        "right_arm": solid(black), "left_arm": solid(black),
        "right_leg": legs(black, boot, 3), "left_leg": legs(black, boot, 3),
    })
    arm_details(m, skin, cuff=red)
    locks(m, hair_c, 11, x=4.6, y=-7, z=1, w=2, rot=-0.35, tie=red)
    for side, sx in (("right", -1), ("left", 1)):
        b = m.bone(f"horn_{side}", "head", (sx * 2.5, -8, -1), (0.3, 0, sx * 0.4))
        m.cube(b, (-0.5, -2, -0.5), (1, 2, 1), solid(rgb("#e8dcc0")), name=f"horn_{side}")
    cape(m, black, length=12, lining=red, collar=red)
    skirt(m, black, length=3, flare=1.5, trim_c=red)
    return m


kishirika.egg = ("#24202a", "#9a58d0")


def perugius():
    """Perugius Dola, le Roi Dragon Cuirassé, seigneur de la forteresse céleste : longs cheveux argent,
    yeux dorés, robe blanche et or, épaulières et plastron dorés, diadème, grande cape."""
    m = Model("perugius", slim=False)
    skin, hair_c, eye = rgb("#f0e4d8"), rgb("#e0e0e8"), rgb("#e0b030")
    white, gold, boot = rgb("#eeeae0"), rgb("#d0a840"), rgb("#8a7a60")
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, sides=1, male=True, brows=shade(hair_c, 0.55)),
        "hat": hair_shell(hair_c, bangs=2),
        "body": {"front": chain(solid(white), stripe(gold, 3, 4), band(gold, 8, 8)), "all": chain(solid(white), band(gold, 8, 8))},
        "right_arm": solid(white), "left_arm": solid(white),
        "right_leg": legs(white, boot, 4), "left_leg": legs(white, boot, 4),
    })
    # Le plastron du Roi Dragon Cuirassé.
    m.cube("body", (-4, 0.5, -2), (8, 6, 4), {"front": chain(solid(gold), stripe(shade(gold, 1.25), 3, 4),
                                                                   lambda s: s.set(3, 2, rgb("#3a7ad8")), lambda s: s.set(4, 2, rgb("#3a7ad8"))),
                                               "all": solid(gold), "top": transparent(), "bottom": transparent()},
           inflate=0.3, name="breastplate")
    arm_details(m, skin, cuff=gold, glove=rgb("#e8e0d0"), pauldron=gold, slim=False)
    long_hair(m, hair_c, 15, width=8)
    m.cube("head", (-4.5, -6.5, -4.5), (9, 1, 9), {"front": chain(solid(gold), lambda s: s.set(4, 0, rgb("#3a7ad8"))),
                                                  "all": solid(gold), "top": transparent(), "bottom": transparent()},
           name="circlet")
    cape(m, white, length=19, lining=rgb("#c8b070"), trim_c=gold, collar=gold)
    skirt(m, white, length=5, flare=1.0, trim_c=gold)
    return m


perugius.egg = ("#eeeae0", "#e0e0e8")


# ---- Les peuples du continent démon ----------------------------------------------------------

def migurd():
    """Un Migurd, le peuple de Roxy : petit, cheveux bleus courts, yeux bleus, tunique de laine
    brune et écharpe bleue ; un bâton d'apprenti à la main."""
    m = Model("migurd", slim=True)
    skin, hair_c, eye = rgb("#f6e0d0"), rgb("#3a64c8"), rgb("#3a6ad8")
    wool, wool_dark, scarf, boot = rgb("#8a6a4a"), rgb("#6a4e34"), rgb("#4a7ad0"), rgb("#4a3626")
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, sides=1, blush=True),
        "hat": hair_shell(hair_c, bangs=2),
        "body": {"front": chain(solid(wool), stripe(wool_dark, 3, 4), band(scarf, 0, 1), band(wool_dark, 8, 8)),
                 "all": chain(solid(wool), band(scarf, 0, 1), band(wool_dark, 8, 8))},
        "right_arm": solid(wool), "left_arm": solid(wool),
        "right_leg": legs(rgb("#5a4a3a"), boot, 4), "left_leg": legs(rgb("#5a4a3a"), boot, 4),
    })
    arm_details(m, skin, cuff=wool_dark)
    # Le pan d'écharpe qui flotte dans le dos.
    m.bone("cape", "body", (0, 0.5, 2.2), (0.15, 0, 0))
    m.cube("cape", (-1.5, 0, 0), (3, 6, 0.6), chain(solid(scarf), band(shade(scarf, 0.8), 5, 5)), name="scarf_tail")
    return m


migurd.egg = ("#8a6a4a", "#3a64c8")


def demon_warrior():
    """Un guerrier démon : peau gris-bleu, cornes recourbées, yeux jaunes, cheveux noirs en catogan,
    armure de cuir sombre et épaulières de fer ; une hache à la main."""
    m = Model("demon_warrior", slim=False)
    skin, hair_c, eye = rgb("#7a8494"), rgb("#1e1c24"), rgb("#f0c838")
    leather, leather_dark, iron, boot = rgb("#4a3a32"), rgb("#2e241e"), rgb("#8a8e96"), rgb("#1e1a18")
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=1, sides=1, male=True, fierce=True, brows=hair_c),
        "hat": hair_shell(hair_c, bangs=1),
        "body": {"front": chain(solid(leather), stripe(leather_dark, 3, 4), band(iron, 8, 8),
                                lambda s: [s.set(x, 2, shade(leather, 1.2)) for x in (1, 6)]),
                 "all": chain(solid(leather), band(iron, 8, 8))},
        "right_arm": arm_shading(skin), "left_arm": arm_shading(skin),
        "right_leg": legs(leather_dark, boot, 5), "left_leg": legs(leather_dark, boot, 5),
    })
    arm_details(m, skin, bracer=leather_dark, pauldron=iron, slim=False)
    long_hair(m, hair_c, 5, width=3)
    for side, sx in (("right", -1), ("left", 1)):
        b = m.bone(f"horn_{side}", "head", (sx * 3.2, -7.5, -0.5), (0.5, 0, sx * 0.9))
        m.cube(b, (-0.75, -3, -0.75), (1.5, 3, 1.5), solid(rgb("#d8ccb0")), name=f"horn_{side}")
        m.cube(b, (-0.5, -4.5, -0.25), (1, 1.6, 1), solid(rgb("#b0a488")), name=f"horn_tip_{side}")
    return m


demon_warrior.egg = ("#4a3a32", "#7a8494")


def demon_brute():
    """Une brute démoniaque : géant à la peau rouge sombre, quatre yeux, crocs, grandes cornes,
    torse nu couturé de cicatrices, pagne de fourrure et chaînes."""
    m = Model("demon_brute", slim=False)
    skin, eye = rgb("#7a2e2a"), rgb("#f8e040")
    fur, chain_c, boot = rgb("#4a3a2a"), rgb("#6a6a72"), rgb("#2a1e1a")

    def four_eyes(s):
        # Deux paires d'yeux, des crocs.
        for y in (3, 5):
            for x in (1, 2, 5, 6):
                s.set(x, y, eye if x in (2, 5) else rgb("#1a0a08"))
        for x in (2, 5):
            s.set(x, 7, rgb("#f0ece0"))
        for x in (3, 4):
            s.set(x, 7, rgb("#2a0a08"))

    scars = lambda s: [s.set(2 + (y % 3), y, shade(skin, 0.7)) for y in range(2, 9)]
    m.humanoid(skin, {
        "head": {"front": chain(solid(skin, 0.03), four_eyes), "right": solid(skin, 0.03), "left": solid(skin, 0.03),
                 "back": solid(shade(skin, 0.9), 0.03), "top": solid(shade(skin, 0.85), 0.03), "bottom": solid(skin)},
        "body": {"front": chain(solid(skin), muscles(skin), scars, band(fur, 10, 11)),
                 "all": chain(solid(skin), band(fur, 10, 11))},
        "right_arm": arm_shading(skin), "left_arm": arm_shading(skin),
        "right_leg": legs(fur, boot, 2), "left_leg": legs(fur, boot, 2),
    })
    arm_details(m, skin, bracer=chain_c, slim=False)
    # Une chaîne en bandoulière.
    m.cube("body", (-4.2, 2.5, -2.4), (8.4, 1, 0.5), solid(chain_c), name="chain")
    for side, sx in (("right", -1), ("left", 1)):
        b = m.bone(f"horn_{side}", "head", (sx * 3.5, -7, -1), (0.2, 0, sx * 1.1))
        m.cube(b, (-1, -4, -1), (2, 4, 2), solid(rgb("#2a2420")), name=f"horn_{side}")
        m.cube(b, (-0.6, -6, -0.6), (1.2, 2, 1.2), solid(rgb("#4a4038")), name=f"horn_tip_{side}")
    skirt(m, fur, length=3, flare=0.6)
    return m


demon_brute.egg = ("#7a2e2a", "#2a2420")


# ---- La guilde des aventuriers ---------------------------------------------------------------

def guild_receptionist():
    """La réceptionniste de la guilde : cheveux châtains en queue basse, yeux verts, sourire de comptoir,
    chemisier blanc, corsage vert sombre à boutons dorés, ruban rouge au col, longue jupe."""
    m = Model("guild_receptionist", slim=True)
    skin, hair_c, eye = rgb("#f6dcc8"), rgb("#7a4a2a"), rgb("#3a8a5a")
    white, green, gold, red, skirt_c, boot = (rgb("#f2efe6"), rgb("#2e5a3e"), rgb("#d8b060"), rgb("#b8343c"),
                                              rgb("#3a3240"), rgb("#2a2020"))
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, sides=1, smile=True, blush=True),
        "hat": hair_shell(hair_c, bangs=2),
        "body": {"front": chain(solid(white), stripe(green, 0, 1, 3, 11), stripe(green, 6, 7, 3, 11), band(green, 7, 11),
                                lambda s: s.rect(3, 0, 4, 1, red), lambda s: [s.set(x, 8, gold) for x in (2, 5)]),
                 "back": chain(solid(white), band(green, 3, 11)), "all": chain(solid(white), band(green, 4, 11))},
        "right_arm": chain(solid(white), band(green, 10, 10)), "left_arm": chain(solid(white), band(green, 10, 10)),
        "right_leg": legs(skirt_c, boot, 3), "left_leg": legs(skirt_c, boot, 3),
    })
    bust(m, chain(solid(white), stripe(green, 0, 0), stripe(green, 5, 5)), depth=1.0, width=6)
    arm_details(m, skin, cuff=white)
    m.bone("hair_tail", "head", (0, -3, 4.2), (0.2, 0, 0))
    m.cube("hair_tail", (-1.25, 0, 0), (2.5, 8, 1.5), hair(hair_c), name="hair_tail")
    m.cube("hair_tail", (-1.5, -0.25, -0.25), (3, 1, 2), solid(red), name="hair_tail_tie")
    skirt(m, skirt_c, length=5, flare=1.2, trim_c=gold)
    return m


guild_receptionist.egg = ("#2e5a3e", "#7a4a2a")


def adventurer_swordsman():
    """Un épéiste aventurier : cheveux bruns courts, yeux noisette, cicatrice sur la joue, brigandine de cuir
    sur une chemise grise, épaulière de fer, écharpe rouge, fourreau au côté."""
    m = Model("adventurer_swordsman", slim=False)
    skin, hair_c, eye = rgb("#e8c4a0"), rgb("#4a3424"), rgb("#8a6a3a")
    leather, leather_dark, shirt, iron, scarf, pants, boot = (rgb("#6a4a30"), rgb("#4a3220"), rgb("#8a8a90"),
                                                             rgb("#9a9ea6"), rgb("#a8323a"), rgb("#4a4440"), rgb("#2a1e16"))
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=2, male=True, brows=shade(hair_c, 0.7), mole=(1, 6)),
        "hat": hair_shell(hair_c, bangs=2),
        "body": {"front": chain(solid(leather), stripe(leather_dark, 3, 4), band(scarf, 0, 1), band(leather_dark, 8, 8),
                                lambda s: [s.set(x, y, shade(leather, 1.15)) for x in (1, 6) for y in (3, 5)]),
                 "all": chain(solid(leather), band(scarf, 0, 1), band(leather_dark, 8, 8))},
        "right_arm": chain(solid(shirt), lambda s: s.rect(0, 5, s.w - 1, 5, shade(shirt, 0.9))),
        "left_arm": chain(solid(shirt), lambda s: s.rect(0, 5, s.w - 1, 5, shade(shirt, 0.9))),
        "right_leg": legs(pants, boot, 5), "left_leg": legs(pants, boot, 5),
    })
    arm_details(m, skin, glove=leather_dark, bracer=leather, slim=False)
    m.cube("left_arm", (-1.5, -2.6, -2.5), (4.5, 3, 5), chain(solid(iron), trim(shade(iron, 1.25), "bottom")), inflate=0.2,
           name="pauldron")
    m.cube("body", (3.6, 7, -1), (1, 6, 2), chain(solid(rgb("#3a2a1e")), band(rgb("#b09050"), 0, 0)), name="scabbard")
    m.bone("cape", "body", (0, 0.5, 2.2), (0.15, 0, 0))
    m.cube("cape", (-1.5, 0, 0), (3, 6, 0.6), chain(solid(scarf), band(shade(scarf, 0.8), 5, 5)), name="scarf_tail")
    return m


adventurer_swordsman.egg = ("#6a4a30", "#a8323a")


def adventurer_mage():
    """Une mage aventurière : longs cheveux gris cendré, yeux violets, robe de voyage prune à galons argentés,
    courte cape grise, ceinture de cuir et sacoche."""
    m = Model("adventurer_mage", slim=True)
    skin, hair_c, eye = rgb("#f6e2d6"), rgb("#b8b4bc"), rgb("#8a4ac0")
    robe, robe_dark, silver, cloak, belt, boot = (rgb("#5a2e4a"), rgb("#3e1e32"), rgb("#c8ccd4"), rgb("#5a5e66"),
                                                  rgb("#4a3020"), rgb("#2a2024"))
    m.humanoid(skin, {
        "head": head(skin, hair_c, eye, bangs=3, sides=1, sleepy=True),
        "hat": hair_shell(hair_c, bangs=3),
        "body": {"front": chain(solid(robe), stripe(silver, 3, 4, 0, 7), band(belt, 7, 7), lambda s: s.set(5, 7, rgb("#c0a060"))),
                 "all": chain(solid(robe), band(belt, 7, 7))},
        "right_arm": solid(robe), "left_arm": solid(robe),
        "right_leg": legs(robe_dark, boot, 4), "left_leg": legs(robe_dark, boot, 4),
    })
    bust(m, chain(solid(robe), stripe(silver, 2, 3)), depth=0.9, width=6)
    arm_details(m, skin, cuff=silver)
    long_hair(m, hair_c, 11, width=8.5)
    skirt(m, robe, length=5, flare=1.4, trim_c=silver)
    cape(m, cloak, length=8, lining=robe_dark, collar=cloak)
    m.cube("body", (-4.6, 7.5, -1), (1, 2, 2), chain(solid(belt), band(shade(belt, 1.2), 0, 0)), name="satchel")
    return m


adventurer_mage.egg = ("#5a2e4a", "#b8b4bc")


# ---- L'académie de magie ---------------------------------------------------------------------
# Un professeur par école ; tous portent la toge de Ranoa (bleu nuit, galons dorés) aux couleurs de leur école.

def academy_robe(m, skin, heads, robe, robe_dark, school, gold, slim, bust_depth=0.0):
    """La toge de professeur : longue robe bleu nuit, étole de la couleur de l'école, col doré."""
    m.humanoid(skin, {
        "body": {"front": chain(solid(robe), stripe(school, 2, 2), stripe(school, 5, 5), band(gold, 8, 8)),
                 "back": chain(solid(robe), band(gold, 8, 8)), "all": solid(robe)},
        "right_arm": solid(robe), "left_arm": solid(robe),
        "right_leg": legs(robe_dark, rgb("#2a2024"), 4), "left_leg": legs(robe_dark, rgb("#2a2024"), 4),
    } | heads)
    if bust_depth:
        bust(m, chain(solid(robe), stripe(school, 1, 1), stripe(school, 4, 4)), depth=bust_depth, width=6)
    arm_details(m, skin, cuff=school, slim=slim)
    skirt(m, robe, length=6, flare=1.4, trim_c=gold, front=stripe(school, 4, 4))
    m.cube("body", (-4.5, -0.2, -2.5), (9, 2, 5), chain(solid(robe_dark), trim(gold, "bottom")), inflate=0.1, name="collar")


def professor_fire():
    """Le professeur de feu : cheveux roux en bataille, yeux ambre, barbe courte, toge à étole écarlate,
    et un chapeau pointu de mage cerclé de rouge."""
    m = Model("professor_fire", slim=False)
    skin, hair_c, eye = rgb("#f0cca8"), rgb("#b8401e"), rgb("#e09020")
    robe, robe_dark, school, gold = rgb("#2a3458"), rgb("#1c2440"), rgb("#c8302a"), rgb("#d8b060")
    beard = lambda s: s.rect(1, 6, 6, 7, shade(hair_c, 0.85)) if s.face == "front" else None
    heads = {"head": head(skin, hair_c, eye, bangs=2, male=True, brows=shade(hair_c, 0.7), fierce=True) | {
        "front": chain(face(skin, eye, hair_c, bangs=2, male=True, brows=shade(hair_c, 0.7), fierce=True), beard)},
        "hat": hair_shell(hair_c, bangs=2, top=False)}
    academy_robe(m, skin, heads, robe, robe_dark, school, gold, slim=False)
    hat_c = rgb("#3a2a40")
    m.bone("hat_brim", "head", (0, -8, 0))
    m.cube("hat_brim", (-6, -1, -6), (12, 1, 12), chain(solid(hat_c), trim(school, "bottom,top,left,right")), name="brim")
    m.cube("hat_brim", (-4, -4, -4), (8, 3, 8), chain(solid(hat_c), band(school, 2, 2)), name="crown")
    m.bone("hat_tip", "hat_brim", (0, -4, 0.5), (-0.3, 0, 0))
    m.cube("hat_tip", (-2.5, -3, -2.5), (5, 3, 5), solid(hat_c), name="tip")
    m.bone("hat_point", "hat_tip", (0, -3, 0.5), (-0.45, 0, -0.1))
    m.cube("hat_point", (-1.25, -3, -1.25), (2.5, 3, 2.5), solid(shade(hat_c, 0.9)), name="point")
    return m


professor_fire.egg = ("#2a3458", "#c8302a")


def professor_water():
    """La professeure d'eau : longs cheveux bleu glacier, yeux bleus, lunettes, toge à étole bleu clair."""
    m = Model("professor_water", slim=True)
    skin, hair_c, eye = rgb("#f8e4d8"), rgb("#7ab4e0"), rgb("#2a6ac8")
    robe, robe_dark, school, gold = rgb("#2a3458"), rgb("#1c2440"), rgb("#5ab0f0"), rgb("#d8b060")
    glasses = lambda s: [s.set(x, 4, rgb("#c0c4cc")) for x in (0, 3, 4, 7)] if s.face == "front" else None
    heads = {"head": head(skin, hair_c, eye, bangs=2, sides=1) | {
        "front": chain(face(skin, eye, hair_c, bangs=2, sides=1), glasses)}, "hat": hair_shell(hair_c, bangs=2)}
    academy_robe(m, skin, heads, robe, robe_dark, school, gold, slim=True, bust_depth=1.0)
    long_hair(m, hair_c, 12, width=8.5)
    return m


professor_water.egg = ("#2a3458", "#5ab0f0")


def professor_wind():
    """La professeure de vent, une elfe : cheveux vert pâle en longue tresse, yeux émeraude, oreilles
    pointues, toge à étole vert tendre."""
    m = Model("professor_wind", slim=True)
    skin, hair_c, eye = rgb("#fbeadc"), rgb("#b8dca0"), rgb("#2a9a5a")
    robe, robe_dark, school, gold = rgb("#2a3458"), rgb("#1c2440"), rgb("#7ad070"), rgb("#d8b060")
    heads = {"head": head(skin, hair_c, eye, bangs=2, sides=1, smile=True), "hat": hair_shell(hair_c, bangs=2)}
    academy_robe(m, skin, heads, robe, robe_dark, school, gold, slim=True, bust_depth=0.8)
    ears(m, skin, skin)
    m.bone("hair_tail", "head", (0, -3, 4.2), (0.15, 0, 0))
    m.cube("hair_tail", (-1.25, 0, 0), (2.5, 12, 1.5), chain(hair(hair_c), band(shade(hair_c, 0.8), 4, 4),
                                                             band(shade(hair_c, 0.8), 8, 8)), name="hair_tail")
    m.cube("hair_tail", (-1.5, 11.5, -0.25), (3, 1, 2), solid(gold), name="hair_tail_tie")
    return m


professor_wind.egg = ("#2a3458", "#7ad070")


def professor_earth():
    """Le professeur de terre, un nain : trapu, crâne dégarni, grande barbe brune tressée, yeux noirs,
    toge à étole ocre."""
    m = Model("professor_earth", slim=False)
    skin, hair_c, eye = rgb("#e0b48c"), rgb("#6a4424"), rgb("#2a2420")
    robe, robe_dark, school, gold = rgb("#2a3458"), rgb("#1c2440"), rgb("#b08040"), rgb("#d8b060")
    beard = lambda s: s.rect(0, 5, 7, 7, shade(hair_c, 0.95)) if s.face == "front" else None
    heads = {"head": head(skin, hair_c, eye, bangs=0, male=True, brows=shade(hair_c, 0.8)) | {
        "front": chain(face(skin, eye, hair_c, bangs=0, male=True, brows=shade(hair_c, 0.8), mouth=False), beard),
        "top": solid(skin)}, "hat": hair_shell(hair_c, bangs=0, top=False)}
    academy_robe(m, skin, heads, robe, robe_dark, school, gold, slim=False)
    m.bone("beard", "head", (0, 0, -4.2), (-0.1, 0, 0))
    m.cube("beard", (-3.5, 0, -1), (7, 6, 1.5), hair(hair_c), name="beard")
    m.cube("beard", (-1, 6, -1), (2, 3, 1.5), chain(hair(hair_c), band(gold, 2, 2)), name="beard_braid")
    return m


professor_earth.egg = ("#2a3458", "#b08040")


def professor_healing():
    """La professeure de soin : cheveux blond miel en chignon, yeux verts doux, toge à étole blanche
    brodée d'or, et un voile court."""
    m = Model("professor_healing", slim=True)
    skin, hair_c, eye = rgb("#f8e2d0"), rgb("#e0bc6a"), rgb("#5aa06a")
    robe, robe_dark, school, gold = rgb("#2a3458"), rgb("#1c2440"), rgb("#f0ece0"), rgb("#d8b060")
    heads = {"head": head(skin, hair_c, eye, bangs=2, sides=1, smile=True, blush=True),
                      "hat": hair_shell(hair_c, bangs=2)}
    academy_robe(m, skin, heads, robe, robe_dark, school, gold, slim=True, bust_depth=1.4)
    m.bone("hair_bun", "head", (0, -6, 4))
    m.cube("hair_bun", (-2, -1, 0), (4, 3, 2.5), hair(hair_c), name="hair_bun")
    m.bone("hair_back", "head", (0, -7.5, 4.3), (0.1, 0, 0))
    m.cube("hair_back", (-4.5, 0, 0), (9, 5, 0.6), chain(solid(school), trim(gold, "bottom")), name="veil")
    return m


professor_healing.egg = ("#2a3458", "#f0ece0")


CHARACTERS = [roxy, paul, zenith, lilia, norn, aisha, ghislaine, ruijerd, eris, sylphie, rudeus, orsted, badigadi, kishirika, perugius,
              migurd, demon_warrior, demon_brute, guild_receptionist, adventurer_swordsman, adventurer_mage,
              professor_fire, professor_water, professor_wind, professor_earth, professor_healing]

EGG = [
    "......####......",
    ".....#oooo#.....",
    "....#oooooo#....",
    "...#oo**oooo#...",
    "...#oo**oooo#...",
    "..#oooooooo*#...",
    "..#oooooo**oo#..",
    "..#o**oooo*oo#..",
    "..#o**ooooooo#..",
    "..#ooooooo**o#..",
    "..#oo*ooooo*o#..",
    "...#ooooooooo#..",
    "...#oooo**oo#...",
    "....#ooooooo#...",
    ".....#######....",
    "................",
]


def spawn_egg(name, base_hex, spots_hex):
    """L'œuf d'apparition : couleur de la tenue, taches de la couleur des cheveux ; plus son modèle d'objet."""
    base, spots = rgb(base_hex), rgb(spots_hex)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(EGG):
        for x, ch in enumerate(row):
            if ch == "#":
                img.putpixel((x, y), shade(base, 0.45))
            elif ch == "o":
                img.putpixel((x, y), shade(base, 1.25 if (x < 6 and y < 8) else (0.85 if x > 10 or y > 12 else 1.0)))
            elif ch == "*":
                img.putpixel((x, y), shade(spots, 1.1 if x < 7 else 0.9))
    (ASSETS / "textures" / "item").mkdir(parents=True, exist_ok=True)
    img.save(ASSETS / "textures" / "item" / f"{name}_spawn_egg.png")
    (ASSETS / "models" / "item" / f"{name}_spawn_egg.json").write_text(json.dumps(
        {"parent": "minecraft:item/generated", "textures": {"layer0": f"mushoku:item/{name}_spawn_egg"}}, indent=2), encoding="utf-8")
    (ASSETS / "items" / f"{name}_spawn_egg.json").write_text(json.dumps(
        {"model": {"type": "minecraft:model", "model": f"mushoku:item/{name}_spawn_egg"}}, indent=2), encoding="utf-8")


def main():
    """Sans argument : (re)crée tous les personnages. Avec des noms : seulement ceux-là (les autres .bbmodel,
    peut-être retouchés dans Blockbench, ne sont pas écrasés). --export : n'exporte que les .bbmodel existants."""
    BBMODELS.mkdir(parents=True, exist_ok=True)
    names = [a for a in sys.argv[1:] if not a.startswith("--")]
    if "--export" not in sys.argv:
        for make in CHARACTERS:
            if names and make.__name__ not in names:
                continue
            m = make()
            img = m.texture(seed=m.name)
            (BBMODELS / f"{m.name}.bbmodel").write_text(json.dumps(m.bbmodel(img)), encoding="utf-8")
            spawn_egg(m.name, *make.egg)
            print(f"créé : {m.name}")
    for path in sorted(BBMODELS.glob("*.bbmodel")):
        export(path)


if __name__ == "__main__":
    main()
