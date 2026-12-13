"""Summarize physically verified columns and unresolved continuity, not a walk test."""
from collections import Counter
from pathlib import Path
import csv,json,sys
e=Path(sys.argv[1]); path=e/'intercity-road-full-audit.tsv'
rows={}
for r in csv.DictReader(path.open(),delimiter='\t'):
    try: rows[int(r['x']),int(r['z'])]=r['outcome']
    except (TypeError,ValueError,KeyError):break
route=json.loads((e/'intercity-planned-gate-to-gate.json').read_text())['route']
center=[]
for (i,x,z,y),(j,a,b,k) in zip(route,route[1:]):
    n=max(abs(a-x),abs(b-z))
    for t in range(n):
       p=(round(x+(a-x)*t/n),round(z+(b-z)*t/n))
       if not center or center[-1][1]!=p:center.append((round(i+(j-i)*t/n,2),p))
pending=[];gaps=[]
for chain,p in center:
    if chain<2 or chain>route[-1][0]-11:continue
    stage=rows.get(p)
    if stage is None:pending.append([chain,*p])
    elif stage!='verified':gaps.append([chain,*p,stage])
out={'verified_columns':sum(v=='verified' for v in rows.values()),'outcomes':dict(Counter(rows.values())),
     'planned_blocks':route[-1][0],'unobserved_center_blocks':len(pending),'first_unobserved_center':pending[:1],
     'blocked_center_blocks':len(gaps),'center_block_examples':gaps[:20],
     'full_survival_walk_verified':False}
print(json.dumps(out,ensure_ascii=False,indent=2))
