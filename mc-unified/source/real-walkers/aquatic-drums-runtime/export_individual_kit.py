"""Headless Blender export of the 22 separate hand-authored parts (1/64 m voxels)."""
from pathlib import Path
import ast, json, hashlib, math, struct, zlib
from itertools import permutations,product
from collections import defaultdict
import bpy
from mathutils import Vector

here=Path(__file__).resolve().parent
source=Path(bpy.data.filepath).resolve()
manifest=json.loads(source.with_name("Individual-Summon-Parts.json").read_text())
assets=here/"resources/assets/aquaticdrums"
helper=here.parent/"aquatic-instruments-runtime/export_items.py"
nodes=[n for n in ast.parse(helper.read_text()).body if isinstance(n,ast.FunctionDef) and n.name in
       {"rangebox","merge","atlas","visible_face","chunk"} or isinstance(n,ast.Assign) and
       any(isinstance(t,ast.Name) and t.id in {"ORDERINGS","SIDES"} for t in n.targets)]
exec(compile(ast.Module(body=nodes,type_ignores=[]),str(helper),"exec"),globals())

U=1/64
MID=.5 # Blender voxel centers are at integer; MC voxel indices refer to lower faces.
roots={o["asset_id"]:o for o in bpy.data.objects if o.type=="EMPTY" and o.get("independent_summon")}
assert roots.keys()==manifest.keys() and len(roots)==22
def axis(v): return (-v.x,v.z,-v.y)
def color(a):
    def s(v):
        return round(255*max(0,min(1,12.92*v if v<.0031308 else 1.055*v**(1/2.4)-.055)))
    return "".join(f"{s(v):02X}" for v in a[:3])
def child_vox(obj):
    pixels={}
    rays=defaultdict(list)
    for poly in obj.data.polygons:
        n=poly.normal
        a=max(range(3),key=lambda i:abs(n[i])); sig=1 if n[a]>0 else -1
        co=poly.center/U
        pt=list(round(v) for v in co);pt[a]=round(co[a]-sig*.5)
        pt=tuple(pt)
        col=color(obj.data.materials[poly.material_index].diffuse_color)
        pixels[pt]=col
        if a==0: rays[pt[1:]].append((pt[0],sig,col))
    for (y,z),events in rays.items():
        events.sort(); assert len(events)%2==0,(obj,len(events))
        for L,H in zip(events[::2],events[1::2]):
            assert L[1]==-1 and H[1]==1
            for x in range(L[0]+1,H[0]):pixels.setdefault((x,y,z),L[2])
    return pixels

def export(key,root,stage):
    vox={}
    rotation=root.rotation_euler.to_matrix()
    origin=Vector(manifest[key]["position_m"])/U if stage else Vector((0,0,0))
    for ob in sorted(root.children,key=lambda o:o.name):
        assert ob.type=="MESH" and abs(ob["one_voxel_m"]-U)<1e-9
        for p,c in child_vox(ob).items():
            q=origin+rotation@Vector(p);vox[tuple(round(k) for k in axis(q))]=c
    lo=[min(p[i] for p in vox) for i in range(3)]
    hi=[max(p[i] for p in vox)+1 for i in range(3)]
    dims=[h-l for h,l in zip(hi,lo)]
    center=[(h+l)/2-MID for h,l in zip(hi,lo)]
    gain=14/max(dims)
    point=lambda p:[round(8+gain*(p[i]-MID-center[i]),5) for i in range(3)]
    name={"hat_top":"hi_hat","stick_R":"stick"}.get(key,key.lower())
    tex=f"rebuilt_{name}"
    uv=atlas(assets/"textures/item"/(tex+".png"),sorted(set(vox.values())))
    elements=[]
    # Piece geometry is in original Blender meter coordinates; only rebased to the MC item-model range.
    for L,H,c in merge(vox):
        faces={side:{"uv":uv[c],"texture":"#swatch"} for side,(a,s) in SIDES.items()
               if visible_face(L,H,a,s,vox)}
        if faces:elements.append({"from":point(L),"to":point(H),"faces":faces})
    model={"gui_light":"side","textures":{"swatch":f"aquaticdrums:item/{tex}","particle":f"aquaticdrums:item/{tex}"},
           "elements":elements}
    if name=="stick":
        # Display transforms use the real stick's ~.398 m length rather than scaling to a full item cube.
        # The original v0.1 model is only used for held grip rotations, not geometry.
        transform=json.loads((assets/"models/item/stick_legacy.json").read_text())["display"]
        for kind,value in transform.items():
            if "hand" in kind:value["scale"]=[round(16*U/gain,5)]*3
        model["display"]=transform
    (assets/"models/item"/(tex+".json")).write_text(json.dumps(model,separators=(",",":"))+"\n")
    meta=manifest[key]
    result={"source_part":key,"voxels":len(vox),"elements":len(elements),"center":center,"size":dims,
            "scale":16*U/gain,"from":[v-MID for v in lo],"to":[v-MID for v in hi],"model":tex}
    if "hit_anchor_local_m" in meta:
        h=Vector(meta["hit_anchor_local_m"])/U
        inches=meta["reference_inches"][0]
        if key=="kick":
            # Its 90° mount turns the source Z axis horizontal. The batter plate is local Z−.
            h.z=-math.ceil(round(meta["reference_inches"][1]*.0254/U)/2)-.5
        elif key in {"hat_top","crash","ride"}:h.z=.5
        else:
            depth=round(meta["reference_inches"][1]*.0254/U)
            h.z=depth-math.ceil(depth/2)+.5
        result["hit"]=list(axis(origin+rotation@h))
        result["diameter"]=round(inches*.0254/U)-(2 if key not in {"hat_top","crash","ride"} else 0)
    return name,result
out=dict(export(key,roots[key],not key.startswith("stick_")) for key in manifest)
assert len(out)==22
(assets/"kit_rebuilt.json").write_text(json.dumps({"source":source.name,"source_sha256":hashlib.sha256(source.read_bytes()).hexdigest(),
    "pixel_m":U,"pieces":out},ensure_ascii=False,indent=2)+"\n")
print("REBUILT_KIT_EXPORT",[(k,v["voxels"],v["elements"]) for k,v in out.items()])
