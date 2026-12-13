"""Trace the real western bowl at a fixed elevation in the existing save."""
from pathlib import Path
from collections import Counter
import json,sys
import qicheng_west_contour as t

root=Path(sys.argv[1]);t.X0,t.X1,t.Z0,t.Z1=-4240,-4120,12240,12420
a={};d,w,_,_=t.scan(root/'saves/Qicheng/region',a)
surface=84
allowed={q:h for q,h in d.items() if h<surface and -4221<=q[0]<=-4137 and 12268<=q[1]<=12394}
already={q:h for q,h in w.items() if h<surface and -4221<=q[0]<=-4137 and 12268<=q[1]<=12394}
allowed.update(already)
seed=min(already,key=lambda q:(q[0]+4180)**2+(q[1]-12332)**2)
seen={seed};queue=[seed]
for x,z in queue:
    for q in ((x-1,z),(x+1,z),(x,z-1),(x,z+1)):
        if q in allowed and q not in seen:seen.add(q);queue.append(q)
assert 5000<len(seen)<5800 and len(seen&already.keys())>2700
rows=[(x,z,allowed[x,z],surface,int((x,z) in already)) for x,z in seen]
rows.sort(key=lambda r:(r[1]//16,r[0]//16,r[1],r[0]))
(root/'qicheng-lake.tsv').write_text(''.join('\t'.join(map(str,row))+'\n' for row in rows))
p=dict(candidate_columns=len(rows),existing_water_columns=len(seen&already.keys()),surfaceY=surface,
    native_boundaries=[min(x for x,z in seen),min(z for x,z in seen),max(x for x,z in seen),max(z for x,z in seen)],
    upper_bound_volume_blocks=sum(y-h for x,z,h,y,b in rows),stage='terrain plan, not yet flooded')
(root/'evidence/qicheng-lake-plan.json').write_text(json.dumps(p,indent=2)+'\n')
print(json.dumps(p))
