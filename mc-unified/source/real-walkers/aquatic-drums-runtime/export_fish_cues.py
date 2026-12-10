"""Bake the approved Blender fish silhouettes/head-first swim into 1.21.1 item models."""
from pathlib import Path
import ast, json, math, struct, zlib
from itertools import permutations, product

here=Path(__file__).resolve().parent
root=here.parents[3]
source=root/"deliverables/aquatic-seven-rhythm/build.py"
swim=root/"deliverables/aquatic-fish-swim/build_swim.py"
helpers=here.parent/"aquatic-instruments-runtime/export_items.py"
assets=here/"resources/assets/aquaticdrums"

def subset(p,functions,variables):
    out=[n for n in ast.parse(p.read_text()).body if isinstance(n,ast.FunctionDef) and n.name in functions or
         isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id in variables for t in n.targets)]
    assert len(out)==len(functions)+len(variables),p
    exec(compile(ast.Module(body=out,type_ignores=[]),str(p),"exec"),globals())

subset(source,{"fish_l"},{"lengths","names"})
subset(swim,set(),{"pxshr"})
subset(helpers,{"rangebox","merge","atlas","chunk","visible_face"},{"ORDERINGS","SIDES"})
palette_ast=next(n.value.generators[0].iter for n in ast.parse(source.read_text()).body if isinstance(n,ast.Assign)
                 and any(isinstance(t,ast.Name) and t.id=="mats" for t in n.targets))
def srgb(v):return round(255*(12.92*v if v<.0031308 else 1.055*v**(1/2.4)-.055))
palette=["".join(f"{srgb(x):02X}" for x in c) for _,c in ast.literal_eval(palette_ast)]
swatches=assets/"textures/item/fish_cue.png"
uv=atlas(swatches,sorted(set(palette)))
modeldir=assets/"models/item"
framesdir=modeldir/"fish_cue"
framesdir.mkdir(exist_ok=True)
data=[]
for i,n in enumerate(lengths):
    d=fish_l(n,i) if i<6 else pxshr
    assert [min(x for x,y in d),max(x for x,y in d)]==[0,n-1]
    span=max(n,max(y for x,y in d)-min(y for x,y in d)+1+4)
    norm=14/span
    variants=[]
    for frame in range(8):
        vox={}
        for (axis,width),color in d.items():
            t=axis/(n-1)
            phase=math.tau*frame/8-(1.2+i*.24)*t+i*.7
            amp=min(7,1.45+n*.025)*(1-t)**1.4
            # Only the tail bends. The head tip stays locked to the scoring line.
            px=width+round(amp*math.sin(phase))
            pz=round(amp*.42*math.cos(phase))
            vox[px,n-1-axis,pz]=palette[color]
        elems=[]
        for low,high,color in merge(vox):
            pos=lambda v:[round(8+norm*(v[0]-.5),5),round(8+norm*(v[1]-n/2),5),round(8+norm*(v[2]-.5),5)]
            faces={side:{"uv":uv[color],"texture":"#ink"} for side,(a,sign) in SIDES.items()
                   if visible_face(low,high,a,sign,vox)}
            if faces:elems.append({"from":pos(low),"to":pos(high),"faces":faces,"shade":False})
        assert elems
        m={"textures":{"ink":"aquaticdrums:item/fish_cue","particle":"aquaticdrums:item/fish_cue"},
           "ambientocclusion":False,"gui_light":"front","elements":elems}
        if frame==0:
            m["overrides"]=[{"predicate":{"custom_model_data":j},
                             "model":f"aquaticdrums:item/fish_cue/{i}_{j}"} for j in range(1,8)]
            f=modeldir/f"fish_cue_{i}.json"
        else:f=framesdir/f"{i}_{frame}.json"
        f.write_text(json.dumps(m,separators=(",",":"))+"\n")
        variants.append(len(elems))
    data.append({"tier":i,"species":names[i],"length":n,"span":span,"frameElements":variants})
(assets/"fish_cues.json").write_text(json.dumps(data,ensure_ascii=False,indent=2)+"\n")
print("FISH_CUES_OK",[(d["length"],d["span"],max(d["frameElements"])) for d in data])
