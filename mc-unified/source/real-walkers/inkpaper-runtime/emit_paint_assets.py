#!/usr/bin/env python3
"""Original 16×16 transparent item sprites; generate to a candidate staging area."""
import json
from pathlib import Path
import struct
import sys
import zipfile
import zlib

src, staging = map(Path, sys.argv[1:])
root = staging / "assets/realwalkers"
models = root / "models/item"
textures = root / "textures/item"
lang = root / "lang"
for p in (models, textures, lang):
    p.mkdir(parents=True, exist_ok=True)

def chunk(kind, data):
    return struct.pack("!I", len(data)) + kind + data + struct.pack("!I", zlib.crc32(kind + data))

def put(name, pixels, colors, held):
    assert len(pixels) == 16 and all(len(row) == 16 for row in pixels)
    rgba = lambda c: bytes.fromhex(colors[c]) if c in colors else bytes(4)
    raw = b"".join(b"\0"+b"".join(map(rgba, row)) for row in pixels)
    png = b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack("!IIBBBBB",16,16,8,6,0,0,0))
    png += chunk(b"IDAT",zlib.compress(raw,9)) + chunk(b"IEND",b"")
    (textures / (name + ".png")).write_bytes(png)
    model = {"parent": "minecraft:item/handheld" if held else "minecraft:item/generated",
             "textures": {"layer0": f"realwalkers:item/{name}"}}
    (models / (name + ".json")).write_text(json.dumps(model, indent=2)+"\n")

put("ink_brush", [
 "................","................","............ikk.","...........ikkk.","..........ikkkc.",
 ".........iikkc..",".........sscc...","........sWS.....",".......dWS......","......dWD.......",
 ".....dWD........","....dWD.........","...dWD..........","..dWD...........","..DD............","................",
], {"i":"16334aff", "k":"2f6476ff", "c":"5ab1acff","s":"7f7158ff","W":"ddc6a7ff","S":"aaa092ff",
    "d":"71452eff","D":"a67347ff"}, True)
put("pigment_palette", [
 "................","................",".....dddd.......","...ddwwwwdd.....","..dwwrrwbbwd....",
 ".dwwRrwwBbwwd...", ".dwgwgwwywYwd...", ".dwGgwwyYwwd....","..dwwwppwd.d....",
 "..dwwpPww..d....","...dwwwwd..d....","....dwwwddd.....",".....dddd.......",
 "................","................","................",
], {"d":"754735ff","w":"c69260ff","r":"b54d55ff","R":"e98677ff","b":"35699eff","B":"63acccff",
    "g":"3c7558ff","G":"7dbb83ff","y":"ba883cff","Y":"f6cf65ff","p":"6b4e8eff","P":"be82b7ff"}, False)
with zipfile.ZipFile(src) as z:
    for locale, names in {"zh_cn":["画笔","颜料调色板"], "en_us":["Ink Brush","Pigment Palette"]}.items():
        entry=f"assets/realwalkers/lang/{locale}.json"
        previous=json.loads(z.read(entry)) if entry in z.namelist() else {}
        previous.update(zip(("item.realwalkers.ink_brush", "item.realwalkers.pigment_palette"),names))
        (lang / f"{locale}.json").write_text(json.dumps(previous, ensure_ascii=False, indent=2)+"\n")
