"""Resolve post-settlement water levels and widen only around obstructing trunks."""
from collections import Counter
from functools import lru_cache
from pathlib import Path
import csv,heapq,json,sys
w=Path(sys.argv[1]);sys.path.insert(0,sys.argv[2])
from read_saved_block import read_chunk
e=w/'evidence'
assert (e/'intercity-road-repair-proof.txt').is_file()
reg=w/'saves/Qicheng/region'
@lru_cache(128)
def c(x,z):
 try:return {s['Y']:s.get('block_states') for s in read_chunk(reg,x,z)['sections']}
 except (ValueError,KeyError,OSError):return {}
def block(x,y,z):
 a=c(x//16,z//16).get(y//16)
 if not a:return {'Name':'minecraft:air'}
 p=a['palette']; n=max(4,(len(p)-1).bit_length())
 j,k=divmod((y%16)*256+(z%16)*16+x%16,64//n)
 return p[0 if len(p)==1 else (a['data'][j]>>(k*n))&((1<<n)-1)]
def wet(b):
 return b['Name'] in ('minecraft:water','minecraft:seagrass','minecraft:tall_seagrass','minecraft:bubble_column') or b.get('Properties',{}).get('waterlogged')=='true'
def audit(name):
 return {(int(q['x']),int(q['z'])):q for q in csv.DictReader((e/f'intercity-road-{name}-audit.tsv').open(),delimiter='\t')}
full=audit('full');last=audit('repair')
p={}
for line in (w/'planning/intercity-road-full.tsv').read_text().splitlines():
 x,z,h,edge=map(int,line.split());p[x,z]=[h,edge]
for line in (w/'planning/intercity-road-repair.tsv').read_text().splitlines():
 x,z,h,edge,_,_=map(int,line.split());p[x,z][0]=h

floor={};possible={};actual_water={};trunks=[]
air={'minecraft:air','minecraft:cave_air','minecraft:void_air'}
for (x,z),(h,edge) in p.items():
    y=(h+1)//2
    approved=[a for a in (last.get((x,z)),full.get((x,z))) if a and a['outcome']=='verified']
    floor[x,z]=h
    for a in approved:
        hh=int(a['floor2']);t=(hh+1)//2;slab=hh%2
        expected=('tuff_brick_slab' if slab else 'tuff_bricks') if edge else 'polished_andesite'+('_slab' if slab else '')
        actual=block(x,t,z)
        if actual['Name']=='minecraft:'+expected and (not slab or actual.get('Properties',{}).get('type')=='bottom'):
            possible[x,z]=(hh,all(block(x,k,z)['Name'] in air for k in range(t+1,t+4)))
            break
    if (x,z) in possible and possible[x,z]==(h,True):continue
    names=[block(x,k,z)['Name'] for k in range(y-2,y+4)]
    if any(n.endswith(('_log','_wood','_roots','_stem')) for n in names):trunks.append((x,z))
    fluid=max((k for k in range(y-7,y+6) if wet(block(x,k,z))),default=None)
    if fluid is not None:
        actual_water[x,z]=fluid;floor[x,z]=max(floor[x,z],2*fluid+1)
# Expand only local bends around trunks; leave any trunk or structure unchanged.
added=set()
for x,z in trunks:
    if not -8600<=x<=-4150:continue
    for dx in range(-3,4):
        for dz in range(-3,4):
            q=x+dx,z+dz
            if q in p or dx*dx+dz*dz>10:continue
            if not any((q[0]+a,q[1]+b) in p for a,b in ((1,0),(-1,0),(0,1),(0,-1))):continue
            p[q]=[floor[x,z],1];floor[q]=floor[x,z];added.add(q)
for x,z in added:
    y=(floor[x,z]+1)//2
    fluid=max((k for k in range(y-7,y+6) if wet(block(x,k,z))),default=None)
    if fluid is not None:actual_water[x,z]=fluid;floor[x,z]=max(floor[x,z],2*fluid+1)
def neighbors(x,z):return ((x-1,z),(x+1,z),(x,z-1),(x,z+1))
queue=[(-h,q)for q,h in floor.items()];heapq.heapify(queue)
while queue:
    y,q=heapq.heappop(queue);y=-y
    if y!=floor[q]:continue
    for v in neighbors(*q):
        if v not in floor or floor[v]>=y-1:continue
        floor[v]=y-1;heapq.heappush(queue,(-floor[v],v))
assert all(abs(h-floor[q])<=1 for p,h in floor.items() for q in neighbors(*p) if q in floor)
rows=[];stats=Counter()
for (x,z),(h,edge) in p.items():
    t=floor[x,z]
    if possible.get((x,z))==(t,True):continue
    if (x,z) in trunks:continue
    y=(t+1)//2
    bridge=(x,z) in actual_water or any(wet(block(x,k,z)) for k in range(y-6,y))
    owned=(x,z) in possible
    rows.append((x,z,t,edge,int(bridge),int(owned)))
    stats['wet_deck' if bridge else 'dry']+=1
    if (x,z) in added:stats['new_local_shoulders']+=1
(w/'planning/intercity-road-repair2.tsv').write_text(''.join('\t'.join(map(str,r))+'\n' for r in rows))
(e/'intercity-road-finish-plan-summary.json').write_text(json.dumps(dict(stats=stats,rows=len(rows),protected_trunks=len(trunks)),indent=2)+'\n')
print(len(rows),stats,len(trunks))
