"""Rank terrain-only portal candidates, not buildable portal certification."""
import csv, json, math, sys
from pathlib import Path
p=Path(sys.argv[1])
cells={(int(q["x"]),int(q["z"])):(int(q["baseSolidFloor"]),int(q["baseSurface"])) for q in csv.DictReader(p.open(),delimiter="\t")}
start=(-8608,8994,238)
end=(-8824,12504,119)
rank=[]
for (x,z),(g,s) in cells.items():
    a,b=math.hypot(x-start[0],z-start[1]),math.hypot(end[0]-x,end[1]-z)
    if a<256 or b<256 or not start[1]<z<end[1] or abs(x+8608)>480 or s-g>1:continue
    begin,finish=abs(g+1-start[2])/a,abs(g+1-end[2])/b
    if max(begin,finish)>.055:continue
    samples= [cells.get((x+dx,z+dz)) for dx,dz in ((0,64),(0,-64),(64,0),(-64,0))]
    if any(v is None for v in samples):continue
    arr,dep,left,right=[v[0] for v in samples]
    # A portal should emerge onto ground tending to fall away toward the station,
    # with terrain actually covering the approaching bore.
    if dep<g+max(5,63*begin) or arr>g+2 or max(g-arr,dep-g)>60:continue
    score=2.8*max(begin,finish)*1000+.04*(a+b)+.13*a+abs(left-right)*.3
    rank.append(dict(x=x,z=z,surface_y=g,bed_y=g+1,from_bridge=round(a),to_mechanical=round(b),grade_from_bridge_pct=round(begin*100,2),grade_to_mechanical_pct=round(finish*100,2),cover_before=dep-g,drop_after=g-arr,score=round(score,2)))
rank.sort(key=lambda q:q["score"])
print(json.dumps(dict(cells=len(cells),grade_limit_pct=5.5,status="coarse candidates require full-resolution verification",candidates=rank[:8]),ensure_ascii=False,indent=2))
