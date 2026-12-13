"""Regrade a common transverse surface above the actual wet approaches."""
import sys,json,math,heapq
from collections import Counter
from functools import lru_cache
from pathlib import Path
w=Path(sys.argv[1]);e=w/'evidence';sys.path.insert(0,sys.argv[2])
from read_saved_block import read_chunk
route=json.loads((e/'intercity-planned-gate-to-gate.json').read_text())['route']
p={}
for line in (e/'intercity-verified-paving.tsv').read_text().splitlines():
 x,z,h=map(int,line.split());p[x,z]=h
basis={};depths={}
for (start,x,z,y),(end,a,b,h) in zip(route,route[1:]):
 dx,dz=a-x,b-z
 den=dx*dx+dz*dz
 for u in range(min(x,a)-7,max(x,a)+8):
  for v in range(min(z,b)-7,max(z,b)+8):
   if (u,v) not in p:continue
   f=max(0,min(1,((u-x)*dx+(v-z)*dz)/den))
   d=(u-x-f*dx)**2+(v-z-f*dz)**2
   if d>49:continue
   if (u,v) not in depths or d<depths[u,v]:
    depths[u,v]=d;basis[u,v]=int((start+(end-start)*f)//2)
count=int(route[-1][0]//2)+1
profile=[0]*count
for q,i in basis.items():
 profile[i]=max(profile[i],p[q])
# Half-block ramp transition spread over four blocks wherever possible.
# Finite max-envelope: a target one half higher every two buckets at most.
old=profile[:]
for i,h in enumerate(old):
 if h<=0:continue
 for k in range(max(0,i-12),min(count,i+13)):
  profile[k]=max(profile[k],h-((abs(k-i)+1)//2))
reg=w/'saves/Qicheng/region'
@lru_cache(120)
def c(x,z):
 return {s['Y']:s.get('block_states') for s in read_chunk(reg,x,z)['sections']}
def wet(x,y,z):
 a=c(x//16,z//16).get(y//16)
 if not a:return False
 p=a['palette']; n=max(4,(len(p)-1).bit_length())
 j,k=divmod((y%16)*256+(z%16)*16+x%16,64//n)
 v=p[0 if len(p)==1 else (a['data'][j]>>(k*n))&((1<<n)-1)]
 return v['Name'] in ('minecraft:water','minecraft:seagrass','minecraft:tall_seagrass') or v.get('Properties',{}).get('waterlogged')=='true'
edge={}
for line in (w/'planning/intercity-road-full.tsv').read_text().splitlines():
 x,z,h,f=map(int,line.split());edge[x,z]=f
rows=[];maxdelta=0
for (x,z),i in basis.items():
 h=min(profile[i],p[x,z]+max(0,min(x+8320,-6000-x)//3));delta=h-p[x,z]
 # Regrade only the wet-road system and existing turn trouble; never touch city.
 if not(-8320<=x<=-6000) or delta<=0:continue
 if delta>5:continue
 y=(h+1)//2
 bridge=any(wet(x,k,z) for k in range(y-7,y))
 rows.append((x,z,h,edge.get((x,z),1),int(bridge),1));maxdelta=max(maxdelta,delta)
assert 0<len(rows)<20000
(w/'planning/intercity-road-repair3.tsv').write_text(''.join('\t'.join(map(str,row))+'\n' for row in rows))
(e/'intercity-cross-level-plan.json').write_text(json.dumps(dict(cells=len(rows),maximum_half_steps_added=maxdelta,
    status='proposed transverse levels; actual terrain guard still applies'),indent=2)+'\n')
print(len(rows),maxdelta)
