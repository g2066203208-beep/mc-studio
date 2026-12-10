"""Extract the revised kit and one of its two sticks from the Blender master.

The shared orchestra exporter is read-only. Load only its pure voxel helpers,
not its hard-coded 13-item export entry point.
"""
import ast
import bpy
import hashlib
from itertools import permutations, product
import json
from pathlib import Path
import struct
import zlib

HERE=Path(__file__).resolve().parent
SOURCE=Path(bpy.data.filepath).resolve()
assert SOURCE.name=="Aquatic-Orchestra-18.blend" and SOURCE.parent.name=="aquatic-orchestra-elegant"
HELPERS=HERE.parent/"aquatic-instruments-runtime"/"export_items.py"
CONV={"rangebox","merge","chunk","atlas","visible_face"}
CONSTANTS={"ORDERINGS","SIDES"}
parsed=ast.parse(HELPERS.read_text(encoding="UTF-8"))
selected=[
    q for q in parsed.body if (isinstance(q,ast.FunctionDef) and q.name in CONV)
    or (isinstance(q,ast.Assign) and any(isinstance(n,ast.Name) and n.id in CONSTANTS for n in q.targets))
]
assert len(selected)==len(CONV)+len(CONSTANTS)
exec(compile(ast.Module(body=selected,type_ignores=[]),str(HELPERS),"exec"),globals())

KEYS={
    "kick":"召唤贝鼓 · 底鼓",
    "snare":"召唤贝鼓 · 军鼓",
    "high_tom":"召唤贝鼓 · 高架嗵",
    "mid_tom":"召唤贝鼓 · 中架嗵",
    "floor_tom":"召唤贝鼓 · 落地嗵",
    "hi_hat":"召唤贝鼓 · 踩镲",
    "crash":"召唤贝鼓 · 碎音镲",
    "ride":"召唤贝鼓 · 叮叮镲",
    "hardware":"召唤贝鼓组｜独立鼓架与镲架",
    "pedals":"底鼓踏板与踩镲踏板",
    "stick":"手持双鼓槌",
}
ASSETS=HERE/"resources/assets/aquaticdrums"
STAGE=ASSETS/"kit.json"
MODELS=ASSETS/"models/item"
TEXTURES=ASSETS/"textures/item"
for d in (MODELS,TEXTURES):d.mkdir(parents=True,exist_ok=True)

def unpack(obj,only_right=False):
    raw=json.loads(obj["voxels_json"])
    assert len(raw)==obj["voxel_count"] and obj["pixel_unit"]==1
    pts={}
    for x,y,z,c in raw:
        if only_right and x>=0:continue
        assert all(type(p) is int for p in (x,y,z))
        pts[x,z,y]=c.upper()
    assert pts
    return pts

def bake(key,obj):
    stick=key=="stick"
    pixels=unpack(obj,stick)
    lo=[min(p[i] for p in pixels) for i in range(3)]
    hi=[max(p[i] for p in pixels)+1 for i in range(3)]
    dims=[hi[i]-lo[i] for i in range(3)]
    mid=[(a+b)*.5 for a,b in zip(lo,hi)]
    gain=14/max(dims)
    point=lambda p:[round(8+gain*(p[i]-mid[i]),5) for i in range(3)]
    uv=atlas(TEXTURES/(key+".png"),sorted(set(pixels.values())))
    cuboids=list(merge(pixels))
    assert {p:c for L,H,c in cuboids for p in rangebox(L,H)}==pixels
    elements=[]
    for L,H,c in cuboids:
        faces={side:{"uv":uv[c],"texture":"#swatch"} for side,(a,s) in SIDES.items()
               if visible_face(L,H,a,s,pixels)}
        if faces:elements.append({"from":point(L),"to":point(H),"faces":faces})
    model={"gui_light":"side","textures":{"swatch":f"aquaticdrums:item/{key}",
           "particle":f"aquaticdrums:item/{key}"},"elements":elements}
    if stick:
        model["display"]={
            "gui":{"rotation":[22,-27,-42],"scale":[.92]*3},
            "ground":{"translation":[0,2,0],"scale":[.60]*3},
            "fixed":{"rotation":[0,0,24],"scale":[1]*3},
            "thirdperson_righthand":{"rotation":[-66,8,4],"translation":[0,-1.6,0],"scale":[.77]*3},
            "firstperson_righthand":{"rotation":[-33,-18,23],"translation":[2,-2,-2],"scale":[.88]*3},
        }
    # ItemDisplay uses display context NONE and a server matrix that exactly
    # reverses the per-piece normalization. Blender center remains editable data.
    (MODELS/(key+".json")).write_text(json.dumps(model,separators=(",",":"))+"\n")
    return {
        "source_part":obj.name, "voxels":len(pixels), "elements":len(elements),
        "center":mid,"size":dims,"scale":1/gain,
        "upper_face":hi[1],"from":lo,"to":hi,
    }

root=[o for o in bpy.data.objects if o.get("instrument_id")=="drums"]
assert len(root)==1 and root[0].parent
objects={o.name:o for o in root[0].parent.children if o.get("aquatic_accessory")}
assert set(KEYS.values())<=objects.keys(), [n for n in KEYS.values() if n not in objects]
result={key:bake(key,objects[name]) for key,name in KEYS.items()}
STAGE.write_text(json.dumps({"source":SOURCE.name,"source_sha256":hashlib.sha256(SOURCE.read_bytes()).hexdigest(),
    "pieces":result},ensure_ascii=False,indent=2)+"\n")
print("DRUM_SOURCE_EXPORT", {k:(v["voxels"],v["elements"]) for k,v in result.items()})
