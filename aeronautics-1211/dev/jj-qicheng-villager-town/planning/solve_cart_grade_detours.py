"""Find dry, graded bypasses on the target world's four-block probe lattice."""
import csv, heapq, itertools, json, math, sys
from pathlib import Path
d=Path(sys.argv[1])
m={(int(r['x']),int(r['z'])): (int(r['solidFloorY']),int(r['worldSurfaceY']))
   for r in csv.DictReader((d/'qicheng-cart-detours.csv').open())}
old={tuple(r['pos']):r['grade_y'] for r in
     json.loads((d/'qicheng-mechanical-road-grading.json').read_text())['proposed_grade']}
pairs=[((-6256,12432),(-6320,12416)),((-7144,12608),(-7272,12608)),((-8168,12544),(-8288,12544))]
steps=[(x,z) for x in (-4,0,4) for z in (-4,0,4) if x or z]
def solve(a,b):
    if a not in old or b not in old:return None
    initial=(*a,old[a],2,0,0)
    serial=itertools.count()
    queue=[(0,0,initial)]; costs={initial:0}; parents={}
    while queue:
        _,_,here=heapq.heappop(queue)
        x,z,y,cool,prevx,prevz=here
        if (x,z)==b and y==old[b]:
            p=[here[:3]]
            while here in parents:here=parents[here];p.append(here[:3])
            return p[::-1]
        for dx,dz in steps:
            if prevx*dx+prevz*dz<0:continue
            u,v=x+dx,z+dz
            points=[m.get((u+i,v+j)) for i in (-4,0,4) for j in (-4,0,4)]
            if any(a is None or a[0]<a[1] or a[0]<=62 for a in points):continue
            ground=[a[0] for a in points]
            for h in range(max(max(ground)-3,y-1),min(min(ground)+4,y+1)+1):
                if h!=y and cool<2:continue
                nxt=(u,v,h,0 if h!=y else min(2,cool+1),dx,dz)
                score=costs[here]+math.hypot(dx,dz)+sum(abs(h-a) for a in ground)*.14+1.8*((dx,dz)!=(prevx,prevz))
                if score>=costs.get(nxt,float('inf')):continue
                costs[nxt]=score;parents[nxt]=here
                heapq.heappush(queue,(score+math.hypot(u-b[0],v-b[1]),next(serial),nxt))
    return None
out=[]
for a,b in pairs:
    p=solve(a,b)
    n=round(sum(math.dist(x[:2],y[:2]) for x,y in zip(p,p[1:])),1) if p else None
    out.append(dict(start=a,end=b,length=n,nodes=p))
    print(a,b,n)
(d/'qicheng-cart-detours-routed.json').write_text(json.dumps(
   dict(scope='sampled engineering alignment; not built or traversed',detours=out),indent=2)+'\n')
