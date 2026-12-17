#!/usr/bin/env python3
"""Build Godone's retro low-poly resource overlay from installed sprites (no textures copied).
Usage: python build_retro_items.py --vanilla <1.21.1 client jar> --resources <src/main/resources> --out <zip>
"""
import argparse, collections, gzip, io, json, re, zipfile
from pathlib import Path
from PIL import Image

FLAT={'item/generated','item/handheld','item/handheld_rod','item/handheld_mace','builtin/generated'}
WEAPON=re.compile(r'(^|_)(sword|axe|pickaxe|shovel|hoe|bow|crossbow|trident|mace|spear|blade|arrow)(_|$)')
FOOD=re.compile(r'(^|_)(apple|bread|carrot|potato|cookie|beef|chicken|salmon|cod|rabbit|kelp|mutton|pie|soup|stew|spider_eye|melon|berries|porkchop|flesh|cake|honey_bottle|chorus_fruit|tropical_fish|pufferfish)(_|$)')
LIQUID=re.compile(r'potion|remedy|bottle|essence|dragon_breath')
PAPER=re.compile(r'paper|_plan|_map|^map|notice|deed|photo|name_tag')
BOOK=re.compile(r'book|clinical_chart|knowledge')
SYMBOLS={'barrier','light','structure_void','debug_stick','air','missingno'}

def canonical(value,ns):
    return value if ':' in value else ns+':'+value

def greed(grid):
    """Cover a grid with non-overlapping boxes, starting at the top-left."""
    active=dict(grid)
    while active:
        x,y=min(active,key=lambda p:(p[1],p[0]))
        depth=active[x,y]
        w=1
        while active.get((x+w,y))==depth:w+=1
        h=1
        while all(active.get((x+i,y+h))==depth for i in range(w)):h+=1
        for ax in range(x,x+w):
            for ay in range(y,y+h):del active[ax,ay]
        yield x,y,w,h,depth

def params(name):
    if WEAPON.search(name):return ('held_weapon',1.0,2.9)
    if LIQUID.search(name):return ('vessel',1.7,5.8)
    if BOOK.search(name):return ('book',2.7,3.8)
    if PAPER.search(name):return ('paper',.55,1.1)
    if FOOD.search(name):return ('food',2.2,7.1)
    return ('item',1.25,4.35)

def pixels(img):
    return {(x,y) for y in range(img.height) for x in range(img.width) if img.getpixel((x,y))[3]>=128}

def part(x,y,w,h,depth,tint,layer,n):
    s=16/n
    u,v,wid,hei=(round(i*s,3) for i in (x,y,w,h))
    e,f=round(u+wid,3),round(v+hei,3)
    tex='#layer'+str(layer)
    def face(uv):
        d={'uv':uv,'texture':tex}
        if tint:d['tintindex']=layer
        return d
    ix=round(s*.85,3)
    return {'from':[u,round(16-f,3),round(8-depth*.5-layer*.04,3)],
            'to':[e,round(16-v,3),round(8+depth*.5+layer*.04,3)],
            'faces':{'south':face([u,v,e,f]),'north':face([e,v,u,f]),
                     'east':face([e-ix,v,e,f]),'west':face([u,v,u+ix,f]),
                     'up':face([u,v,e,v+ix]),'down':face([u,f-ix,e,f])}}

def boxes(img,name,layer,tint):
    mask=pixels(img); n=img.width
    if not mask:return []
    kind,edge,center=params(name)
    # Build volume from the original silhouette. Recess edges, round food in
    # depth with hard facets, and keep weapon blades visibly thinner than cores.
    grid={}
    for x,y in mask:
        inside=all((x+dx,y+dy) in mask for dx,dy in ((1,0),(-1,0),(0,1),(0,-1)))
        deep=inside and all((x+dx,y+dy) in mask for dx,dy in ((2,0),(-2,0),(0,2),(0,-2)))
        if not inside:depth=edge
        elif kind=='held_weapon':
            depth=center if y-x>=2 else 1.65
        else:depth=center if deep else (edge+center)/2
        grid[x,y]=round(depth,2)
    rect=list(greed(grid))
    # Hard upper limit for complex sprites: retain shape, simplify depth.
    if len(rect)>44:
        rect=list(greed({key:round((edge+center)*.5,2) for key in mask}))
    if len(rect)>54:return None
    return [part(*q,tint,layer,n) for q in rect]

def run(vanilla,resources,out,report,bundle):
    base=zipfile.ZipFile(vanilla)
    models={}
    for path in base.namelist():
        if path.startswith('assets/minecraft/models/item/') and path.endswith('.json'):
            key='minecraft:item/'+Path(path).stem;models[key]=json.loads(base.read(path))
    for ns in ('realwalkers','angel_cloud_gate'):
        d=resources/'assets'/ns/'models/item'
        for path in sorted(d.glob('*.json')):models[ns+':item/'+path.stem]=json.loads(path.read_text())
    def model(k):
        if k in models:return models[k]
        ns,p=k.split(':',1)
        try:return json.loads(base.read(f'assets/{ns}/models/{p}.json'))
        except KeyError:return {}
    def lineage(k):
        result=[];seen=set()
        while k and k not in seen:
            seen.add(k);m=model(k);result.append(m)
            ns=k.split(':')[0];p=m.get('parent')
            if not p or p in ('builtin/entity','builtin/generated'):return result,p
            k=canonical(p,ns)
            if k.split(':')[1] in FLAT:
                result.append(model(k));return result,k.split(':')[1]
        return result,None
    def sprite(location):
        ns,p=location.split(':',1);path=f'assets/{ns}/textures/{p}.png'
        try:data=base.read(path) if ns=='minecraft' else (resources/path).read_bytes()
        except (KeyError,FileNotFoundError):return None
        im=Image.open(io.BytesIO(data)).convert('RGBA')
        if im.width not in (16,32) or im.width!=im.height:return None
        return im
    reps={};outputs={};reason=collections.Counter()
    for key,m in sorted(models.items()):
        ns,name=key.split(':item/');parents,last=lineage(key)
        if name in SYMBOLS or last not in FLAT:
            reason['special-or-already-3d']+=1;continue
        if any('elements' in p for p in parents):
            reason['existing-geometry']+=1;continue
        layers={};display={}
        # Resource locations on an inherited field belong to the author of the
        # model, which here is either Minecraft, or a Godone explicit reference.
        for obj in reversed(parents):
            display.update(obj.get('display',{}));layers.update(obj.get('textures',{}))
        layer_map={k:canonical(v,ns) for k,v in layers.items() if re.fullmatch(r'layer[0-4]',k) and not v.startswith('#')}
        if not layer_map or 'layer0' not in layer_map:
            reason['unresolved-sprite']+=1;continue
        # Don't double-render alpha overlays, armor trims or animated fluids.
        if len(layer_map)!=1:
            reason['layered-preserved']+=1;continue
        im=sprite(layer_map['layer0'])
        if im is None:
            reason['sprite-size-or-animation']+=1;continue
        data=boxes(im,name,0,True)
        if not data:
            reason['over-budget-or-empty']+=1;continue
        kind,_,_=params(name)
        # Keep original hand placement/state transitions; inventory preview
        # remains face-on, only physical contexts are visibly angled.
        display.setdefault('gui',{'rotation':[0,0,0],'scale':[.95,.95,.95]})
        for hand,rot in [('firstperson_righthand',[0,-28,5]),('firstperson_lefthand',[0,28,-5]),
                         ('thirdperson_righthand',[6,-27,0]),('thirdperson_lefthand',[6,27,0])]:
            display.setdefault(hand,{'rotation':rot,'translation':[0,2,0],'scale':[.63,.63,.63]})
        if kind in ('food','vessel','item','book','paper') and 'handheld' not in (last or '') and not m.get('display'):
            display['firstperson_righthand']={'rotation':[8,-28,7],'translation':[0,1.7,0],'scale':[.68,.68,.68]}
            display['firstperson_lefthand']={'rotation':[8,28,-7],'translation':[0,1.7,0],'scale':[.68,.68,.68]}
        display.setdefault('fixed',{'rotation':[0,180,0],'scale':[.82,.82,.82]})
        display.setdefault('ground',{'translation':[0,2,0],'scale':[.5,.5,.5]})
        model_out={'gui_light':m.get('gui_light','front'),'ambientocclusion':False,
                   'textures':{'particle':layer_map['layer0'],**layer_map},'elements':data,'display':display}
        if 'overrides' in m:model_out['overrides']=m['overrides']
        outputs[f'assets/{ns}/models/item/{name}.json']=model_out
        reps[key]={'kind':kind,'elements':len(data),'depth_max':max(round(e['to'][2]-e['from'][2],2) for e in data)}
    stamp=(2020,1,1,0,0,0)
    with zipfile.ZipFile(out,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=9) as zipout:
        def write(path,obj):
            info=zipfile.ZipInfo(path,stamp);info.compress_type=zipfile.ZIP_DEFLATED
            zipout.writestr(info,json.dumps(obj,ensure_ascii=False,separators=(',',':')),compresslevel=9)
        write('pack.mcmeta',{'pack':{'pack_format':34,'description':'Godone retro hard-edge items · original texture references'}})
        for path,item in outputs.items():write(path,item)
    if bundle:
        # Compact source archive: reconstructed sides in the client from UVs.
        catalog={}
        for path,m in outputs.items():
            rects=[]
            for e in m['elements']:
                rects.append([e['from'],e['to'],e['faces']['south']['uv'],
                              round(e['faces']['west']['uv'][2]-e['faces']['west']['uv'][0],3)])
            head={k:v for k,v in m.items() if k!='elements'}
            catalog[path]=[head,rects]
        bundle.write_bytes(gzip.compress(json.dumps(catalog,separators=(',',':')).encode(),compresslevel=9,mtime=0))
    summary={'covered':len(outputs),'namespaces':dict(collections.Counter(k.split(':')[0] for k in reps)),
        'profiles':dict(collections.Counter(x['kind'] for x in reps.values())),
        'retained':dict(reason),'models':reps}
    report.write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n')
    print({k:v for k,v in summary.items() if k!='models'})

if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument('--vanilla',type=Path,required=True);p.add_argument('--resources',type=Path,required=True)
    p.add_argument('--out',type=Path,required=True);p.add_argument('--report',type=Path,required=True)
    p.add_argument('--bundle',type=Path); a=p.parse_args();run(a.vanilla,a.resources,a.out,a.report,a.bundle)
