"""Flag unsuitable segments before laying a road in the original save."""
import csv,json,math,sys
from pathlib import Path
d=Path(sys.argv[1])
route=json.loads((d/'qicheng-trade-corridor-ranked.json').read_text())['ranked'][0]
way=[(-4088,12512)]+[tuple(q) for q in route['waypoints']]
ground={}
for a in csv.DictReader((d/'qicheng-trade-fine.csv').open()):
    x,z,y,s=map(int,(a['x'],a['z'],a['solidFloorY'],a['worldSurfaceY']))
    ground[x,z]=y,s
checks=[]
dist=0
for (a,b),(c,e) in zip(way,way[1:]):
    n=max(abs(c-a),abs(e-b))//8
    if not n:continue
    dx=0 if c==a else (1 if c>a else -1)
    dz=0 if e==b else (1 if e>b else -1)
    prev=None
    ds=math.dist((a,b),(c,e))/n
    for k in range(n+1):
        x,z=round(a+(c-a)*k/n),round(b+(e-b)*k/n)
        vals=[ground[(x-v*dz,z+v*dx)] for v in (-5,0,5)]
        base=vals[1][0]
        checks.append({'x':x,'z':z,'km_block':round(dist+k*ds),'surface':base,'wet':any(y<s or y<=62 for y,s in vals),
                       'crossfall':max(y for y,s in vals)-min(y for y,s in vals),'longitudinal_rise':round(abs(base-prev)/ds,3) if prev is not None else None})
        prev=base
    dist+=math.dist((a,b),(c,e))
bad=[q for q in checks if q['wet'] or q['crossfall']>3 or (q['longitudinal_rise'] or 0)>.15]
out={'status':'native estimate for engineering screening; route has not been built or traversed',
     'distance_between_measured_ends':round(dist),'sections':len(checks),
     'wet_sections':sum(q['wet'] for q in checks),'lateral_cut_fill_sections':sum(q['crossfall']>3 for q in checks),
     'steep_sections':sum((q['longitudinal_rise'] or 0)>.15 for q in checks),'sections_to_realign_or_grade':len(bad),
     'hotspots':bad}
(d/'qicheng-mechanical-corridor-check.json').write_text(json.dumps(out,indent=2)+'\n')
print(json.dumps({k:v for k,v in out.items() if k!='hotspots'}))
