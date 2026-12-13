"""Check Anvil allocation independently of Voxy's occlusion and GPU data."""
from collections import Counter
from functools import lru_cache
from pathlib import Path
import json,math,sys
r=Path(sys.argv[1])
@lru_cache(None)
def header(rx,rz):
    try:
        with (r/f'r.{rx}.{rz}.mca').open('rb') as f:return f.read(4096)
    except FileNotFoundError:return b''
def allocated(x,z):
    h=header(x//32,z//32)
    j=4*((z%32)*32+x%32)
    return len(h)==4096 and int.from_bytes(h[j:j+3],'big')>=2 and h[j+3]>0
status={}
for name,cx,cz in (('mechanical',-8830,12487),('qicheng',-4064,12329)):
    x,z=cx//16,cz//16
    data=Counter();sample={}
    for dx in range(-28,29):
        for dz in range(-28,29):
            dist=math.hypot(dx,dz)
            if not dist<=28:continue
            sector=('S' if dz>=0 else 'N')+('E' if dx>=0 else 'W')
            band='0–12' if dist<=12 else '12–20' if dist<=20 else '20–28'
            a=allocated(x+dx,z+dz)
            data[band,sector,a]+=1
            if not a:sample.setdefault((band,sector),[]).append((x+dx,z+dz))
    status[name]=[{ 'radius_chunks':k,'sector':s,'allocated':data[k,s,True],
        'unallocated':data[k,s,False], 'unallocated_example':sample.get((k,s),[])[:2]}
        for k in ('0–12','12–20','20–28') for s in ('NE','NW','SE','SW')]
print(json.dumps(status,indent=2,ensure_ascii=False))
# Optional independent status pass. Some allocated entries only store light,
# noise or carvers. Do not infer renderable full terrain from a sector header.
if len(sys.argv)>2:
    sys.path.insert(0,sys.argv[2])
    from read_saved_block import read_chunk
    stage={}
    for name,cx,cz in (('mechanical',-8830,12487),('qicheng',-4064,12329)):
        bands={b:Counter() for b in ('0-12','12-20','20-28')}; incomplete=[]
        for dx in range(-28,29):
            for dz in range(-28,29):
                h=math.hypot(dx,dz)
                if h>28:continue
                x,z=cx//16+dx,cz//16+dz
                if not allocated(x,z):state='unallocated'
                else:
                    try:state=read_chunk(r,x,z).get('Status','unknown')
                    except (OSError,ValueError,KeyError):state='unreadable'
                bands['0-12' if h<=12 else '12-20' if h<=20 else '20-28'][state]+=1
                if state!='minecraft:full':incomplete.append((x,z,state))
        stage[name]={'bands':bands,'unfinished':incomplete}
    if len(sys.argv)==4:
        Path(sys.argv[3]).write_text(json.dumps(stage,indent=2)+'\n')
    else:
        print(json.dumps(stage,indent=2),file=sys.stderr)
