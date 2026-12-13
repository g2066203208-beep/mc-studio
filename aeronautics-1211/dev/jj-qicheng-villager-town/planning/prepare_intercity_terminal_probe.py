"""Read-only query for actual gate links and flats at the two suggested inns."""
from pathlib import Path
import json,sys
d=Path(sys.argv[1])
plan=json.loads((d/'evidence/qicheng-intercity-inn-candidates.json').read_text())
points=set()
def rect(x1,z1,x2,z2,step):
 x1=x1//step*step;z1=z1//step*step
 points.update((x,z) for x in range(x1,x2+step,step) for z in range(z1,z2+step,step))
# Start apron and the currently built mechanical gate approach, including
# an outside right-angle approach to avoid crossing the physical masonry.
rect(-4128,12444,-4048,12536,4)
rect(-8712,12528,-8624,12628,4)
for sites in plan['inns']:
 for q in sites[:2]:
  x,z=q['pad_center']
  rect(x-22,z-16,x+22,z+16,4)
assert len(points)<=4600
(d/'planning/intercity-terminal-native-probe.csv').write_text(''.join(f'{x},{z}\n' for x,z in sorted(points)))
print(len(points))
