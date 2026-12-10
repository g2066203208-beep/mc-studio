"""Convert only the accepted Blender instruments to genuine voxel item models."""
import bpy
import hashlib
from itertools import permutations, product
import json
from pathlib import Path
import struct
import zlib

SRC=Path(__file__).resolve().parent
ASSETS=SRC/"resources/assets/aquaticorchestra"
DEFS=json.loads((SRC/"instruments.json").read_text())
SOURCE=Path(bpy.data.filepath).resolve()
assert SOURCE.name=="Aquatic-Orchestra-18.blend" and SOURCE.parent.name=="aquatic-orchestra-18"
assert len(DEFS)==13

ORDERINGS=tuple(permutations((0,1,2)))
SIDES={"west":(0,-1),"east":(0,1),"down":(1,-1),"up":(1,1),"north":(2,-1),"south":(2,1)}

def rangebox(lo,hi):
    return product(*(range(lo[i],hi[i]) for i in range(3)))

def merge(pixels):
    remaining=pixels.copy()
    while remaining:
        p=min(remaining)
        color=remaining[p]
        best=None
        for axes in ORDERINGS:
            hi=[n+1 for n in p]
            for a in axes:
                while True:
                    start=list(p);start[a]=hi[a]
                    end=hi.copy();end[a]+=1
                    if any(remaining.get(q)!=color for q in rangebox(start,end)): break
                    hi=end
            volume=(hi[0]-p[0])*(hi[1]-p[1])*(hi[2]-p[2])
            if best is None or volume>best[0]:best=(volume,hi)
        for q in rangebox(p,best[1]):del remaining[q]
        yield p,tuple(best[1]),color

def chunk(tag,body):
    return struct.pack(">I",len(body))+tag+body+struct.pack(">I",zlib.crc32(tag+body))

def atlas(P,color_order):
    # 8 padded texels per swatch; UVs remain strictly at the center,
    # filtering and mipmaps do not bleed on adjacent item parts.
    n=1
    while n*n<len(color_order):n*=2
    stride=8
    rows=[]
    for y in range(n):
        line=b"".join(bytes.fromhex(color_order[y*n+x]) * stride if y*n+x<len(color_order)
                      else bytes((255,255,255))*stride for x in range(n))
        rows.extend((b"\x00"+line,)*stride)
    size=n*stride
    P.write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",size,size,8,2,0,0,0))
                   +chunk(b"IDAT",zlib.compress(b"".join(rows),9))+chunk(b"IEND",b""))
    uv={}
    for i,c in enumerate(color_order):
        x,y=i%n,i//n
        uv[c]=[round(a*16/n,5) for a in (x+.375,y+.375,x+.625,y+.625)]
    return uv

def visible_face(lo,hi,axis,sign,pixels):
    start=list(lo);end=list(hi)
    if sign<0:start[axis]=lo[axis]-1;end[axis]=lo[axis]
    else:start[axis]=hi[axis];end[axis]=hi[axis]+1
    return any(p not in pixels for p in rangebox(start,end))

def display(kind,key):
    # GUI blocks and inventory in 3D; held contexts are resting grip
    # placeholders. Concert scale and hand animation belong to next module.
    group = {
        "string":([2,103,25],[1,2,0],[.95]*3,[1,90,21],[.85]*3),
        "wind":([0,94,-10],[1,2,0],[.77]*3,[0,88,-18],[.74]*3),
        "keys":([12,68,2],[0,2,0],[.85]*3,[15,76,0],[.82]*3),
        "stand":([0,70,0],[1,2,0],[.52]*3,[5,68,0],[.60]*3),
    }
    rot,trans,scale,persp,persp_scale=group[kind]
    return {
        "gui":{"rotation":[24,-33,0],"translation":[0,0,0],"scale":[1.08]*3},
        "ground":{"rotation":[0,0,0],"translation":[0,3,0],"scale":[.58]*3},
        "fixed":{"rotation":[0,180,0],"translation":[0,0,0],"scale":[1]*3},
        "thirdperson_righthand":{"rotation":rot,"translation":trans,"scale":scale},
        "firstperson_righthand":{"rotation":persp,"translation":[0,1.5,0],"scale":persp_scale}
    }

def geom(key):
    marked=[o for o in bpy.data.objects if o.get("instrument_id")==key]
    assert len(marked)==1
    primary=marked[0]
    nodes=[primary]+sorted((o for o in primary.parent.children if o!=primary and o.get("aquatic_accessory")),key=lambda o:o.name)
    pixels={}
    overlap=0
    for o in nodes:
        assert o.get("aquatic_accessory") and o.get("pixel_unit")==1
        vals=json.loads(o["voxels_json"])
        assert len(vals)==o["voxel_count"]
        for x,y,z,c in vals:
            q=(x,z,y) # Blender up -> Minecraft up; model-front remains -Z.
            assert isinstance(x,int) and isinstance(y,int) and isinstance(z,int) and len(c)==6
            if q in pixels and pixels[q]!=c.upper():overlap+=1
            pixels[q]=c.upper()
    assert pixels
    return pixels,nodes,overlap

def bake(key,kind):
    pixels,nodes,overlap=geom(key)
    lo=tuple(min(p[i] for p in pixels) for i in range(3))
    hi=tuple(max(p[i] for p in pixels)+1 for i in range(3))
    gain=14.0/max(hi[i]-lo[i] for i in range(3))
    midpoint=tuple((lo[i]+hi[i])/2 for i in range(3))
    point=lambda p:[round(8+gain*(p[i]-midpoint[i]),5) for i in range(3)]
    folder=ASSETS/"textures/item"
    folder.mkdir(parents=True,exist_ok=True)
    uv=atlas(folder/(key+".png"),sorted(set(pixels.values())))
    cuboids=list(merge(pixels))
    recovered={p:c for L,H,c in cuboids for p in rangebox(L,H)}
    assert recovered==pixels and sum(1 for L,H,c in cuboids for p in rangebox(L,H))==len(pixels)
    elements=[]
    for L,H,c in cuboids:
        faces={side:{"uv":uv[c],"texture":"#swatches"} for side,(a,s) in SIDES.items()
               if visible_face(L,H,a,s,pixels)}
        if faces:elements.append({"from":point(L),"to":point(H),"faces":faces})
    out=ASSETS/"models/item"
    out.mkdir(parents=True,exist_ok=True)
    model={"gui_light":"side",
           "textures":{"swatches":f"aquaticorchestra:item/{key}","particle":f"aquaticorchestra:item/{key}"},
           "display":display(kind,key),"elements":elements}
    (out/(key+".json")).write_text(json.dumps(model,separators=(",",":"))+"\n")
    return dict(source_parts=[n.name for n in nodes],voxels=len(pixels),box_count=len(cuboids),
           render_boxes=len(elements),render_faces=sum(len(e["faces"]) for e in elements),
           palette_swatches=len(uv),bounds=[lo,hi],equal_axis_scale=gain,
           overlapping_colored_cells=overlap)

def main():
    registry={}
    for key,(cn,en,kind) in DEFS.items():
        record=bake(key,kind)
        assert record["render_boxes"]>1
        registry[key]=record
        print(key,record["voxels"],record["render_boxes"],record["render_faces"],record["overlapping_colored_cells"])
    lang=ASSETS/"lang";lang.mkdir(parents=True,exist_ok=True)
    for locale,idx,tab in (("zh_cn",0,"水族乐器"),("en_us",1,"Aquatic Orchestra")):
        keys={"itemGroup.aquaticorchestra.instruments":tab}
        keys.update({f"item.aquaticorchestra.{k}":v[idx] for k,v in DEFS.items()})
        (lang/(locale+".json")).write_text(json.dumps(keys,ensure_ascii=False,indent=2)+"\n")
    (SRC/"export-manifest.json").write_text(json.dumps({"source":SOURCE.name,
       "source_sha256":hashlib.sha256(SOURCE.read_bytes()).hexdigest(), "items":registry},ensure_ascii=False,indent=2)+"\n")

main()
