"""Combine the main path, actual gate approaches and proposed two-night schedule."""
import json,math,sys
from pathlib import Path
d=Path(sys.argv[1])
main=json.loads((d/'intercity-central-spine-graded.json').read_text())['stations_chainage_xyz']
ends=json.loads((d/'intercity-gate-links.json').read_text())
stops=json.loads((d/'qicheng-intercity-inn-candidates.json').read_text())['inns']
a,z=ends['village_outside'],ends['mechanical_outside']
n=next(i for i,row in enumerate(main) if row[1:]==z[0])
assert a[-1]==main[0][1:] and z[-1]==[-8672,12600,117]
points=[ends['village_gate_requires_opening']]+a+[v[1:] for v in main[1:n+1]]+z[1:]+[ends['mechanical_gate_existing']]
distance=0; route=[]
for i,a in enumerate(points):
    if i:
        prev=points[i-1]
        step=math.dist(a[:2],prev[:2])
        assert 0<step<=12 and abs(a[2]-prev[2])<=1
        distance+=step
    route.append([round(distance,2),*a])
anchors=[v[0] for v in stops]
for o in anchors:
    o['chainage_from_actual_gate_candidate']=next(row[0] for row in route if row[1:3]==o['road'])
days=[round(x,1) for x in [anchors[0]['chainage_from_actual_gate_candidate'],
  anchors[1]['chainage_from_actual_gate_candidate']-anchors[0]['chainage_from_actual_gate_candidate'],
  distance-anchors[1]['chainage_from_actual_gate_candidate']]]
out=dict(status='routing only; no paved road or inns or survival trip yet',
         length=round(distance,1), proposed_daily_walk=days, inns=anchors, route=route)
(d/'intercity-planned-gate-to-gate.json').write_text(json.dumps(out,separators=(',',':'))+'\n')
print({k:out[k] for k in ('length','proposed_daily_walk','inns')})
