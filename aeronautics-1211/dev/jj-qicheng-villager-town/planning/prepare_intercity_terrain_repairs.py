"""Use saved terrain to calculate a half-step, water-preserving deck and clear the headroom.
Does not modify the world or assume that protected tree trunks are removed."""
from collections import Counter
from functools import lru_cache
from pathlib import Path
import csv,heapq,json,sys
w=Path(sys.argv[1]);sys.path.insert(0,sys.argv[2])
from read_saved_block import read_chunk
e=w/'evidence'
if not (e/'intercity-road-full-proof.txt').is_file():raise SystemExit('wait for the full pass to save normally')
reg=w/'saves/Qicheng/region'
@lru_cache(96)
def c(x,z):
 return {s['Y']:s.get('block_states') for s in read_chunk(reg,x,z)['sections']}
def block(x,y,z):
 a=c(x//16,z//16).get(y//16)
 if not a:return {'Name':'minecraft:air'}
 p=a['palette']; n=max(4,(len(p)-1).bit_length())
 j,k=divmod((y%16)*256+(z%16)*16+x%16,64//n)
 return p[0 if len(p)==1 else (a['data'][j]>>(k*n))&((1<<n)-1)]
def wet(b):
 return b['Name'] in ('minecraft:water','minecraft:seagrass','minecraft:tall_seagrass','minecraft:bubble_column') or b.get('Properties',{}).get('waterlogged')=='true'
orig={}
for line in (w/'planning/intercity-road-full.tsv').read_text().splitlines():
 x,z,h,edge=map(int,line.split());orig[x,z]=(h,edge)
result={(int(r['x']),int(r['z'])):r['outcome'] for r in csv.DictReader((e/'intercity-road-full-audit.tsv').open(),delimiter='\t')}
if set(result)!=set(orig):raise SystemExit('audit does not account for each candidate column')
h={q:n for q,(n,edge) in orig.items()};water={}
for v in json.loads((e/'intercity-ramp-width-fixes.json').read_text())['changes']:
 q=(v['x'],v['z']);h[q]=v['new_half_height']
for (x,z),outcome in result.items():
 if outcome=='verified':continue
 y=(h[x,z]+1)//2
 level=max((k for k in range(y-8,y+5) if wet(block(x,k,z))),default=None)
 if level is not None:
  water[x,z]=level
  h[x,z]=max(h[x,z],2*level+1)
def neighbors(x,z):
 return ((x-1,z),(x+1,z),(x,z-1),(x,z+1))
queue=[(-y,p) for p,y in h.items()]
heapq.heapify(queue)
while queue:
 y,p=heapq.heappop(queue);y=-y
 if y!=h[p]:continue
 for q in neighbors(*p):
  if q not in h or h[q]>=y-1:continue
  h[q]=y-1
  heapq.heappush(queue,(-h[q],q))
assert all(abs(h[p]-h[q])<=1 for p in h for q in neighbors(*p) if q in h)
changes=[];stats=Counter()
for (x,z),(old,edge) in orig.items():
 q=x,z
 if result[q]=='verified' and old==h[q]:continue
 y=(h[q]+1)//2
 bridge=q in water or any(wet(block(x,k,z)) for k in range(y-5,y))
 owned=result[q]=='verified'
 changes.append((x,z,h[q],edge,int(bridge),int(owned)))
 stats['bridge' if bridge else 'dry']+=1
 if old!=h[q]:stats['grade_adjustment']+=1
 if not owned:stats['previously_protected']+=1
(w/'planning/intercity-road-repair.tsv').write_text(''.join('\t'.join(map(str,q))+'\n' for q in changes))
(e/'intercity-repair-summary.json').write_text(json.dumps(dict(
 candidates=len(changes),categories=stats,wet_actual_columns=len(water),
 wet_maximum_y=max(water.values(),default=0),full_surface_four_neighbor_max_half_step=1,
 status='repair candidates only; protected structures still require native checking'),indent=2)+'\n')
print(len(changes),stats)
