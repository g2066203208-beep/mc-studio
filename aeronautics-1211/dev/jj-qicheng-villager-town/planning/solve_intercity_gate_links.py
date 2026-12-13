"""Constrain the paved approaches to the two actual city gates."""
from collections import defaultdict
import csv,heapq,itertools,json,math,sys
from pathlib import Path
d=Path(sys.argv[1])
a={(int(r['x']),int(r['z'])):(int(r['solidFloorY']),int(r['noLeavesTopY']))
   for r in csv.DictReader((d/'intercity-saved-gate-aprons.csv').open())}
wall=defaultdict(lambda:-99999)
for wx,wz in json.loads((d/'qicheng-mechanical-wall-centerline.json').read_text())['wall_loop']:wall[wz]=max(wx,wall[wz])
def solve(begin,goal,east):
  seq=itertools.count()
  origin=(*begin,2,0,0); queue=[(0,next(seq),origin)]; cost={origin:0}; prev={}
  while queue:
    _,_,here=heapq.heappop(queue)
    x,z,y,cool,px,pz=here
    if (x,z,y)==goal:
      nodes=[here[:3]]
      while here in prev:here=prev[here];nodes.append(here[:3])
      return nodes[::-1]
    for dx,dz in itertools.product((-4,0,4),repeat=2):
      if (dx==dz==0) or dx*px+dz*pz<0:continue
      xx,zz=x+dx,z+dz
      if east and xx-max(wall[k] for k in range(zz-4,zz+5))<7:continue
      if not east and zz<12464:continue
      # At the doorway line only sample the outside half: do not treat the
      # masonry above the planned doorway or lintel as terrain to grade.
      samples=[a.get((xx+h,zz+v)) for h,v in itertools.product((-4,0,4),repeat=2) if east or zz+v>=12464]
      if not samples or any(p is None or p[1]>p[0] for p in samples):continue
      hi,lo=max(p[0] for p in samples),min(p[0] for p in samples)
      for yy in range(max(y-1,hi-3),min(y+1,lo+4)+1):
        if yy!=y and cool<2:continue
        state=xx,zz,yy,0 if yy!=y else min(2,cool+1),dx,dz
        c=cost[here]+math.hypot(dx,dz)+.17*sum(abs(yy-p[0]) for p in samples)+1.7*((dx,dz)!=(px,pz))
        if c>=cost.get(state,float('inf')):continue
        cost[state]=c;prev[state]=here
        heapq.heappush(queue,(c+math.dist((xx,zz),goal[:2]),next(seq),state))
  return None
p=solve((-4088,12464,95),(-4088,12512,98),False)
q=solve((-8640,12480,125),(-8672,12600,117),True)
result=dict(village_outside=p,mechanical_outside=q,
      mechanical_gate_existing=[-8680,12600,117],village_gate_requires_opening=[-4088,12463,95],
      status='route on saved apron samples, not construction or traversal')
(d/'intercity-gate-links.json').write_text(json.dumps(result,indent=2)+'\n')
for s in (p,q):print(s and round(sum(math.dist(a[:2],b[:2]) for a,b in zip(s,s[1:])),1))
