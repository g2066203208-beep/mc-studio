#!/usr/bin/env python3
"""Original minimal materials for the public source build; no input from any JAR."""
from pathlib import Path
import random
import struct
import sys
import zlib

root = Path(sys.argv[1])

def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

def png(path, size, color):
    target = root / path
    target.parent.mkdir(parents=True, exist_ok=True)
    raster = b"".join(
        b"\0" + b"".join(bytes(color(x, y)) for x in range(size)) for y in range(size)
    )
    data = b"\x89PNG\r\n\x1a\n"
    data += chunk(b"IHDR", struct.pack(">2I5B", size, size, 8, 6, 0, 0, 0))
    data += chunk(b"IDAT", zlib.compress(raster, 9)) + chunk(b"IEND", b"")
    target.write_bytes(data)

# Wing mesh supplies per-face RGB; white preserves the authored vertex colors.
png("assets/realwalkers/textures/entity/angel_wing_palette.png", 1, lambda x,y: (255,255,255,255))

for kind, base in (("top",(244,240,239)),("side",(232,225,230)),("bottom",(218,213,226))):
    rng = random.Random(1211)
    def cloud(x,y):
        d = rng.randint(-3, 3) + ((x//4 + y//4) % 3 - 1)*2
        return tuple(v+d for v in base)+(255,)
    png(f"assets/angel_cloud_gate/textures/block/cloud_{kind}.png", 16, cloud)

rng = random.Random(1922)
def metal(x,y):
    sep = y in (1, 8, 18, 24) or x in (0, 9, 18, 27)
    n = rng.randint(-4,4)
    rgb = (86,91,98) if sep else (130,137,143)
    return tuple(c+n for c in rgb)+(255,)

png("assets/realwalkers/textures/entity/undead/sealed_armor.png", 32, metal)
