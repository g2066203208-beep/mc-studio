#!/usr/bin/env python3
"""Keep land claim boundary and the physical wall separate; plan only."""
import json,sys
from collections import Counter
from pathlib import Path
d=Path(sys.argv[1])
p=json.loads((d/'qicheng-mechanical-enclosure-plan.json').read_text())
chunks=set(map(tuple,p['chunks']))
filled={(16*a+i,16*b+j) for a,b in chunks for i in range(16) for j in range(16)}
# Erode the occupied polygon 8 columns inward in both axes; keep 16×16 ownership unchanged.
xinner={q for q in filled if all((q[0]+i,q[1]) in filled for i in (-8,8))}
inner={q for q in xinner if all((q[0],q[1]+i) in xinner for i in (-8,8))}
edges=set()
for x,z in inner:
    if (x+1,z) not in inner:edges.add(((x+1,z),(x+1,z+1)))
    if (x-1,z) not in inner:edges.add(((x,z+1),(x,z)))
    if (x,z+1) not in inner:edges.add(((x+1,z+1),(x,z+1)))
    if (x,z-1) not in inner:edges.add(((x,z),(x+1,z)))
assert len(edges)==sum(Counter(a for a,b in edges).values())
a0=min(a for a,b in edges)
heads={}
for a,b in edges:
    if a in heads:raise SystemExit(f'pinched wall corner {a}, refine enclosure before construction')
    heads[a]=b
loop=[a0];a=heads[a0]
while a!=a0 and len(loop)<=len(edges):
    loop.append(a);a=heads[a]
if len(loop)!=len(edges) or a!=a0:raise SystemExit("wall envelope is not one closed loop")
gates=[]
for x,z,y in p['east_gate_candidates']:
    wx=x-8
    if all(((wx,k),(wx,k+1)) in edges for k in range(z-5,z+5)):
        gates.append({'wall_gate_xzy':[wx,z,y],'territory_edge_x':x,'proposed_clear_width':9})
report={'status':'planned only; no terrain modified','wall_centerline_offset_blocks':8,'district_chunks':len(chunks),
        'territory_perimeter_blocks':p['perimeter_blocks'],'wall_loop_length_blocks':len(loop),
        'wall_gates':gates,'wall_loop':loop+[a0]}
(d/'qicheng-mechanical-wall-centerline.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps({k:v for k,v in report.items() if k!='wall_loop'}))
