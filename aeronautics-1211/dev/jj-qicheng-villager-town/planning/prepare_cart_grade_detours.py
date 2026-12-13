#!/usr/bin/env python3
"""Convert the known narrow-profile grade breaks to bounded native reroute surveys."""
import json,sys
from pathlib import Path
d=Path(sys.argv[1])
r=json.loads((d/'qicheng-mechanical-road-grading.json').read_text())
groups=[]
for s in r['review_breaks']:
    if not groups or s['chainage']-groups[-1][-1]['chainage']>80:groups.append([])
    groups[-1].append(s)
points=set();zones=[]
for g in groups:
    keep=[s['pos'] for s in g]
    x0=min(x for x,z in keep)-64;x1=max(x for x,z in keep)+64
    z0=min(z for x,z in keep)-48;z1=max(z for x,z in keep)+48
    cells={(x,z) for x in range(x0,x1+1,4) for z in range(z0,z1+1,4)}
    points.update(cells)
    zones.append({'extent':[x0,z0,x1,z1],'centerline_stations':[g[0]['chainage'],g[-1]['chainage']], 'unresolved_samples':len(g),'probe_positions':len(cells)})
assert len(points)<=4600
(d.parent/'planning/cart-grade-detour-native-probe.csv').write_text(''.join(f'{x},{z}\n' for x,z in sorted(points)))
(d/'qicheng-cart-detour-probe-summary.json').write_text(json.dumps({'status':'probe input only; no terrain or roads modified','zones':zones,'total_probe_positions':len(points),'grid_step':4},indent=2)+'\n')
print(zones,'total',len(points))
