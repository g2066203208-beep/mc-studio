"""Rank surveyed inn approaches by distance, dry footprint and existing grade."""
import csv,json,math,sys
from pathlib import Path
d=Path(sys.argv[1])
g=json.loads((d/'qicheng-mechanical-road-grading.json').read_text())
rows=g['proposed_grade']; length=g['length_between_sampled_ends']
terrain={(int(r['x']),int(r['z'])):(int(r['solidFloorY']),int(r['worldSurfaceY']))
 for r in csv.DictReader((d/'qicheng-trade-fine.csv').open())}
def scan(target):
  options=[]
  for i,row in enumerate(rows[2:-2],2):
    k=row['chainage']
    if not target-250<=k<=target+250:continue
    x,z=row['pos']; before=rows[i-2:i+3]
    along=tuple(b-a for a,b in zip(before[0]['pos'],before[-1]['pos']))
    if along[1]!=0 or abs(along[0])!=32:continue
    for side in (-1,1):
      footprint=[terrain.get((q['pos'][0],z+side*5)) for q in before]
      if any(y is None or y[0]<y[1] or y[0]<=62 for y in footprint):continue
      y=[p[0] for p in footprint];relief=max(y)-min(y)
      if relief>4:continue
      options.append(dict(chainage=k,road=[x,z],pad_center=[x,z+side*14],
                          sampled_relief=relief,score=round(relief*3+abs(k-target)/40,2)))
  return sorted(options,key=lambda q:q['score'])[:6]
pos=[scan(length/3),scan(2*length/3)]
(d/'qicheng-intercity-inn-candidates.json').write_text(json.dumps(dict(
  scope='surveyed road approaches only; pads need a local preflight',
  estimated_route_blocks=length,inns=pos),indent=2)+'\n')
for a in pos:print(a[:2])
