"""Only raise lower edges where audited pavement neighbors exceed one half-block."""
import heapq,json,sys,csv
from pathlib import Path
from functools import lru_cache
w=Path(sys.argv[1]);e=w/'evidence'
sys.path.insert(0,sys.argv[2]);from read_saved_block import read_chunk
p={}
for l in (e/'intercity-verified-paving.tsv').read_text().splitlines():
 x,z,h=map(int,l.split());p[x,z]=h
h=p.copy();edges={}
for name in ('full','repair','repair2','repair3','repair4'):
 f=e/f'intercity-road-{name}-audit.tsv'
 if not f.exists():continue
 for r in csv.DictReader(f.open(),delimiter='\t'):
  if r['outcome']=='verified':edges[int(r['x']),int(r['z'])]=int(r['border'])
@lru_cache(80)
def c(x,z):
 return {s['Y']:s.get('block_states') for s in read_chunk(w/'saves/Qicheng/region',x,z)['sections']}
def wet(x,y,z):
 a=c(x//16,z//16).get(y//16)
 if not a:return False
 p=a['palette']; n=max(4,(len(p)-1).bit_length())
 j,k=divmod((y%16)*256+(z%16)*16+x%16,64//n)
 q=p[0 if len(p)==1 else (a['data'][j]>>(k*n))&((1<<n)-1)]
 return q['Name'] in ('minecraft:water','minecraft:seagrass','minecraft:tall_seagrass') or q.get('Properties',{}).get('waterlogged')=='true'
def nn(q):
 x,z=q;return ((x-1,z),(x+1,z),(x,z-1),(x,z+1))
seed=[(-v,q) for q,v in h.items()];heapq.heapify(seed)
while seed:
 y,q=heapq.heappop(seed);y=-y
 if y!=h[q]:continue
 for v in nn(q):
  if v in h and h[v]<y-1:
   h[v]=y-1;heapq.heappush(seed,(-h[v],v))
assert all(abs(v-h[a])<=1 for q,v in h.items() for a in nn(q) if a in h)
changed=[]
for (x,z),v in h.items():
 if v==p[x,z]:continue
 y=(v+1)//2; deck=int(any(wet(x,k,z) for k in range(y-8,y)))
 changed.append((x,z,v,edges[x,z],deck,1))
assert 0<len(changed)<3500 and max(v-p[x,z] for x,z,v,*_ in changed)<=5
(w/'planning/intercity-road-repair4.tsv').write_text(''.join('\t'.join(map(str,r))+'\n' for r in changed))
(e/'intercity-saved-level-envelope.tsv').write_text(''.join(f'{x}\t{z}\t{v}\n'for (x,z),v in h.items()))
print('Verified paving cells',len(p),'joint cells to raise',len(changed),'deck cells',sum(a[4] for a in changed))
