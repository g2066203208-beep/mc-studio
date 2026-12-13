#!/usr/bin/env python3
"""Compile the single inward wall and separate exposed territory envelope."""
import csv,json,sys,math
from collections import Counter
from pathlib import Path
d=Path(sys.argv[1]);p=json.loads((d/'qicheng-mechanical-wall-centerline.json').read_text())
a=json.loads((d/'qicheng-mechanical-enclosure-plan.json').read_text())
ring=[tuple(v) for v in p['wall_loop']]
claim=set(map(tuple,a['chunks']))
h={}
for r in csv.DictReader((d/'qicheng-trade-fine.csv').open()):
 x,z,y=map(int,(r['x'],r['z'],r['solidFloorY']))
 if x%16==z%16==8:h[x,z]=y
def est(x,z):
 sx,sz=x//16*16+8,z//16*16+8
 vals=[(math.hypot(x-u,z-v),h[u,v]) for u in (sx-16,sx,sx+16) for v in (sz-16,sz,sz+16) if (u,v) in h]
 vals.sort()
 return round(sum(y/(k+4) for k,y in vals[:4])/sum(1/(k+4) for k,y in vals[:4]))
sites={}
def register(x,z,y,role):
 if (x//16,z//16) not in claim:return
 if -8684<=x<=-8676 and 12586<=z<=12615:return # verified east gate has its own geometry
 prev=sites.get((x,z))
 if prev is None or role>prev[1]:sites[x,z]=y,role
for i,(a0,b0) in enumerate(zip(ring,ring[1:])):
 x,z=a0;dx,dz=b0[0]-x,b0[1]-z
 u=x+(dx<0)*-1+(dz>0)*-1
 v=z+(dz<0)*-1+(dx<0)*-1+int(dx<0)
 # Pick the grid cell to the right of each directed exterior edge.
 if dx==1:u,v=x,z
 if dx==-1:u,v=x-1,z-1
 if dz==1:u,v=x-1,z
 if dz==-1:u,v=x,z-1
 y=est(u,v)+16
 if x>=-8688 and 12574<=z<=12630:y=min(y,132+abs(z-12600)//13)
 for depth in range(3):register(u-depth*dz,v+depth*dx,y,2 if depth in (0,2) else 1)
 if i%48==24 and not (x>=-8690 and 12572<=z<=12630):
  for a1 in range(-1,5):
   for b1 in range(-3,4):register(u-a1*dz+b1*dx,v+a1*dx+b1*dz,y+3,3)
assert len(ring)-1==1344 and len(sites)>3500
wall=d.parent/'mechanical-full-wall.tsv'
wall.write_text(''.join(f'{x}\t{z}\t{y}\t{r}\n' for (x,z),(y,r) in sorted(sites.items(),key=lambda q:(q[0][0]//16,q[0][1]//16,q[0]))))
b=d.parent/'mechanical-territory.edges'
assert len(a['outer_grid_edges'])==88
deg=Counter()
for x,z,xx,zz in a['outer_grid_edges']:
 assert x%16==z%16==xx%16==zz%16==0
 assert abs(x-xx)+abs(z-zz)==16
 deg[x,z]+=1;deg[xx,zz]+=1
assert set(deg.values())=={2}
b.write_text(''.join(f'{x} {z} {xx} {zz} f3aa36 f3aa36 faction_industry faction_industry\n' for x,z,xx,zz in a['outer_grid_edges']))
print(f'wall {len(ring)-1} blocks across {len(sites)} masonry columns; separate {len(deg)} territory edges of 16 blocks')
