"""Raster seven-block paved road from the validated grade and keep terminal masonry."""
import json,math,sys
from pathlib import Path
root=Path(sys.argv[1]); out=root/'planning'
route=json.loads((root/'evidence/intercity-planned-gate-to-gate.json').read_text())['route']
road={}
for (d,x,yz,h),(dd,u,v,k) in zip(route,route[1:]):
 dx,dz=u-x,v-yz
 L=dx*dx+dz*dz
 for a in range(min(x,u)-4,max(x,u)+5):
  for b in range(min(yz,v)-4,max(yz,v)+5):
   f=min(1,max(0,((a-x)*dx+(b-yz)*dz)/L))
   r=math.hypot(a-x-dx*f,b-yz-dz*f)
   if r>3.5:continue
   chain=d+f*(dd-d)
   entry=(r,chain,round(2*(h+f*(k-h))),int(r>=2.6))
   key=a,b
   if key not in road or entry<road[key]:road[key]=entry
# Existing gate blocks, including both ornamental lintels, are not part of this pass.
whole=[(x,z,h,e,c) for (x,z),(r,c,h,e) in road.items() if (c>=50 or z>=12465) and 1.5<=c<=route[-1][0]-10]
whole.sort(key=lambda row:row[-1])
pilot=[row for row in whole if 12467<=row[1]<=12511 and -4091<=row[0]<=-4085 and 4<=row[-1]<=49]
assert 200<=len(pilot)<=315 and len(whole)>32000
for name,rows in [('intercity-road-pilot.tsv',pilot),('intercity-road-full.tsv',whole)]:
 (out/name).write_text(''.join(f'{x}\t{z}\t{h}\t{e}\n' for x,z,h,e,_ in rows))
 print(name,len(rows))
