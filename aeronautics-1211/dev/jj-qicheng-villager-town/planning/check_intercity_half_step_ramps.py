"""Check the seven-block ribbon for cross-neighbor steps and emit the smallest
candidate surface corrections. This does not modify the construction plan."""
from pathlib import Path
import json,sys
r=Path(sys.argv[1])
p={}
for l in (r/'planning/intercity-road-full.tsv').read_text().splitlines():
 x,z,h,e=map(int,l.split());p[x,z]=h,e
def next_to(q):
 a,b=q
 return [(x,z) for x,z in ((a+1,b),(a-1,b),(a,b+1),(a,b-1)) if (x,z) in p]
h={q:v[0] for q,v in p.items()}
pairs=[(q,v) for q in p for v in next_to(q) if q<v]
def violations():return [(q,v) for q,v in pairs if abs(h[q]-h[v])>1]
original=violations()
def penalty(q,new):
 edge=p[q][1];dist=abs(new-p[q][0])
 n=sum(max(0,abs(new-h[v])-1)**2 for v in next_to(q))
 return (n,dist+(0 if edge else .3))
for _ in range(16):
 bad=violations()
 if not bad:break
 for a,b in bad:
  if h[a]<h[b]:a,b=b,a
  if h[a]-h[b]<=1:continue
  candidates=[(penalty(a,h[a]-1),a,h[a]-1),(penalty(b,h[b]+1),b,h[b]+1)]
  _,q,y=min(candidates);h[q]=y
bad=violations()
changes=[dict(x=x,z=z,old_half_height=v,new_half_height=h[x,z],edge=e)
        for (x,z),(v,e) in p.items() if h[x,z]!=v]
result=dict(original_steps_over_half=len(original),recommended_cells=len(changes),
           unresolved_steps_over_half=len(bad),changes=changes)
(r/'evidence/intercity-ramp-width-fixes.json').write_text(json.dumps(result,indent=2)+'\n')
print(result)
