"""Lecture et écriture du format NBT (fichiers de structure .nbt, compressés en gzip), sans dépendance.

Les valeurs lues sont des types Python simples ; pour écrire, on enveloppe ce qui n'a pas de type évident
(Byte, Short, Int, Long, Float, Double, IntArray) : un int Python seul s'écrit en Int, une liste en List du type
de son premier élément.
"""
import gzip
import io
import struct


class Tag:
    __slots__ = ("value",)

    def __init__(self, value):
        self.value = value

    def __repr__(self):
        return f"{type(self).__name__}({self.value!r})"

    def __eq__(self, other):
        return type(self) is type(other) and self.value == other.value


class Byte(Tag):
    id = 1


class Short(Tag):
    id = 2


class Int(Tag):
    id = 3


class Long(Tag):
    id = 4


class Float(Tag):
    id = 5


class Double(Tag):
    id = 6


class IntArray(Tag):
    id = 11


def _read(f, tid):
    if tid == 1:
        return Byte(struct.unpack(">b", f.read(1))[0])
    if tid == 2:
        return Short(struct.unpack(">h", f.read(2))[0])
    if tid == 3:
        return Int(struct.unpack(">i", f.read(4))[0])
    if tid == 4:
        return Long(struct.unpack(">q", f.read(8))[0])
    if tid == 5:
        return Float(struct.unpack(">f", f.read(4))[0])
    if tid == 6:
        return Double(struct.unpack(">d", f.read(8))[0])
    if tid == 7:
        n = struct.unpack(">i", f.read(4))[0]
        return bytes(f.read(n))
    if tid == 8:
        n = struct.unpack(">H", f.read(2))[0]
        return f.read(n).decode("utf-8")
    if tid == 9:
        et = f.read(1)[0]
        n = struct.unpack(">i", f.read(4))[0]
        return [_read(f, et) for _ in range(n)]
    if tid == 10:
        out = {}
        while True:
            t = f.read(1)[0]
            if t == 0:
                return out
            name = _read(f, 8)
            out[name] = _read(f, t)
    if tid == 11:
        n = struct.unpack(">i", f.read(4))[0]
        return IntArray(list(struct.unpack(f">{n}i", f.read(4 * n))))
    if tid == 12:
        n = struct.unpack(">i", f.read(4))[0]
        return list(struct.unpack(f">{n}q", f.read(8 * n)))
    raise ValueError(f"tag {tid}")


def _tid(v):
    if isinstance(v, Tag):
        return v.id
    if isinstance(v, bool):
        return 1
    if isinstance(v, int):
        return 3
    if isinstance(v, float):
        return 6
    if isinstance(v, bytes):
        return 7
    if isinstance(v, str):
        return 8
    if isinstance(v, list):
        return 9
    if isinstance(v, dict):
        return 10
    raise TypeError(type(v))


def _write(f, v):
    t = _tid(v)
    if isinstance(v, Tag):
        v = v.value
    if t == 1:
        f.write(struct.pack(">b", int(v)))
    elif t == 2:
        f.write(struct.pack(">h", v))
    elif t == 3:
        f.write(struct.pack(">i", v))
    elif t == 4:
        f.write(struct.pack(">q", v))
    elif t == 5:
        f.write(struct.pack(">f", v))
    elif t == 6:
        f.write(struct.pack(">d", v))
    elif t == 7:
        f.write(struct.pack(">i", len(v)) + v)
    elif t == 8:
        b = v.encode("utf-8")
        f.write(struct.pack(">H", len(b)) + b)
    elif t == 9:
        et = _tid(v[0]) if v else 0
        f.write(bytes([et]) + struct.pack(">i", len(v)))
        for e in v:
            _write(f, e)
    elif t == 10:
        for k, e in v.items():
            f.write(bytes([_tid(e)]))
            _write(f, k)
            _write(f, e)
        f.write(b"\0")
    elif t == 11:
        f.write(struct.pack(">i", len(v)) + struct.pack(f">{len(v)}i", *v))


def load(path):
    with gzip.open(path, "rb") as g:
        f = io.BytesIO(g.read())
    t = f.read(1)[0]
    _read(f, 8)
    return _read(f, t)


def save(path, root):
    buf = io.BytesIO()
    buf.write(b"\x0a")
    _write(buf, "")
    _write(buf, root)
    # mtime fixe : le fichier ne change pas d'un lancement à l'autre.
    with open(path, "wb") as out, gzip.GzipFile(fileobj=out, mode="wb", mtime=0) as g:
        g.write(buf.getvalue())
