#!/usr/bin/env python3
"""Pick one contiguous mechanical city chunk envelope from native JJ estimated terrain."""
from collections import deque
import csv,json,math,sys
from pathlib import Path
d=Path(sys.argv[1])
coarse=json.loads((d/'qicheng-trade-corridor-ranked.json').read_text())['ranked'][0]
cx,cz=coarse['center']
terrain={}
for a in csv.DictReader((d/'qicheng-trade-fine.csv').open()):
    x,z,y,s=map(int,(a['x'],a['z'],a['solidFloorY'],a['worldSurfaceY']))
    terrain[x,z]=(y,s,a['biome'])
local={(x//16,z//16):v for (x,z),v in terrain.items() if abs(x-cx)<=192 and abs(z-cz)<=192 and x%16==z%16==8}
D=((1,0),(0,1),(-1,0),(0,-1))
def adj(p):
    return [(p[0]+a,p[1]+b) for a,b in D]
def dry(v):
    return v is not None and v[0]==v[1] and v[0]>=76 and not any(s in v[2] for s in ('ocean','river'))
def valid(p):
    v=local.get(p)
    return dry(v) and sum(dry(local.get(q)) and abs(local[q][0]-v[0])<=5 for q in adj(p))>=2
center=(cx//16,cz//16)
seed=min((q for q in local if valid(q)),key=lambda p:math.dist(p,center))
selected={seed}
eligible={p for p in local if valid(p)}
target=392
yp=local[seed][0]
while len(selected)<target:
    front={p for q in selected for p in adj(q) if p not in selected and p in eligible}
    if not front:break
    def rank(p):
        neighbours=[q for q in adj(p) if q in selected]
        step=min(abs(local[p][0]-local[q][0]) for q in neighbours)
        if step>6:return (1e6,p)
        a,b=p[0]-seed[0],p[1]-seed[1]
        out=math.hypot(a*.95,b*1.05)
        return (out+step*.8+.13*abs(local[p][0]-yp)-len(neighbours)*.9+(.9 if 'swamp' in local[p][2] else 0),p)
    q=min(front,key=rank)
    if rank(q)[0]>=1e6:break
    selected.add(q)
bounds=[min(p[i] for p in selected)-1 for i in (0,1)]+[max(p[i] for p in selected)+1 for i in (0,1)]
x0,z0,x1,z1=bounds
outside=set()
todo=deque([(x0,z0)])
while todo:
    q=todo.popleft()
    if q in outside or q in selected or not (x0<=q[0]<=x1 and z0<=q[1]<=z1):continue
    outside.add(q);todo.extend(adj(q))
holes={(x,z) for x in range(x0,x1+1) for z in range(z0,z1+1)}-selected-outside
if any(q not in eligible for q in holes):raise SystemExit(f'Unsafe sampled enclosed holes: {sorted(holes)}')
selected|=holes
edges=[]
gates=[]
for x,z in sorted(selected):
    y=local[x,z][0]
    if (x+1,z) not in selected:
        edges.append((16*(x+1),16*z,16*(x+1),16*(z+1)))
        a,b=local.get((x+1,z)),local.get((x+2,z))
        if dry(a) and dry(b) and abs(y-a[0])<=3 and abs(a[0]-b[0])<=4 and (x-1,z) in selected and abs(local[x-1,z][0]-y)<=3:
            gx,gz=16*(x+1),16*z+8
            gates.append((math.dist((gx,gz),coarse['gate'])+8*(abs(y-a[0])+abs(a[0]-b[0])),gx,gz,y))
    if (x-1,z) not in selected:edges.append((16*x,16*z,16*x,16*(z+1)))
    if (x,z+1) not in selected:edges.append((16*x,16*(z+1),16*(x+1),16*(z+1)))
    if (x,z-1) not in selected:edges.append((16*x,16*z,16*(x+1),16*z))
assert len(set(edges))==len(edges)
stats={"status":"chunk layout and door candidate only, native generator estimates, no construction",
       "center":(cx,cz),"chunk_count":len(selected),"horizontal_area":len(selected)*256,
       "sampled_height_range":[min(local[p][0] for p in selected),max(local[p][0] for p in selected)],
       "perimeter_blocks":len(edges)*16,"east_gate_candidates":[a[1:] for a in sorted(gates)[:4]],
       "chunks":sorted(selected),"outer_grid_edges":edges}
(d/'qicheng-mechanical-enclosure-plan.json').write_text(json.dumps(stats,indent=2)+'\n')
print(json.dumps({k:v for k,v in stats.items() if k not in ('chunks','outer_grid_edges')}))
