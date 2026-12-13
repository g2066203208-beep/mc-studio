"""Build a checked whole-chunk wall and inner walk geometry manifest, before touching the world."""
import argparse,json
from pathlib import Path
from collections import Counter
import qicheng_west_contour as terrain

def inside(x,z,ring):
    return sum((b>z)!=(d>z) and x<(c-a)*(z-b)/(d-b)+a for (a,b),(c,d) in zip(ring,ring[1:]))%2

def course(region,plan):
    ring=[tuple(p) for p in plan['outline']]
    assert ring[0]==ring[-1] and len(ring)==9 and plan['holeCount']==0
    assert all(x%16==z%16==0 for x,z in ring)
    terrain.X0=min(x for x,z in ring)-2; terrain.X1=max(x for x,z in ring)+2
    terrain.Z0=min(z for x,z in ring)-2; terrain.Z1=max(z for x,z in ring)+2
    t={}; dry,wet,seen,st=terrain.scan(region,t)
    area={(x,z) for x in range(terrain.X0,terrain.X1+1) for z in range(terrain.Z0,terrain.Z1+1) if inside(x+.5,z+.5,ring)}
    assert len(area)==plan['enclosedChunks']*256
    level={}
    next_=area
    for depth in range(1,7):
        remaining={p for p in next_ if all((p[0]+dx,p[1]+dz) in next_
                     for dx in (-1,0,1) for dz in (-1,0,1))}
        for p in next_-remaining:level[p]=depth
        next_=remaining
    assert not (set(level)&set(wet)), 'wall footprint crosses surface water'
    assert all(p in t and 65<=t[p][0]<=113 for p in level),'missing or excessive terrain in wall band'
    # Start at south-west long stretch across flat meadow. Offset both incoming and outgoing
    # segments towards the reserved interior. The half block center eliminates edge contact.
    mids=[];n=len(ring)-1
    for j in range(n):
        a,b,c=ring[(j-1)%n],ring[j],ring[(j+1)%n]
        sign=lambda x:(x>0)-(x<0)
        dx,dz=sign(b[0]-a[0]),sign(b[1]-a[1]);ex,ez=sign(c[0]-b[0]),sign(c[1]-b[1])
        off=lambda n:3 if n>0 else -4 if n<0 else 0
        mids.append((b[0]+off(-dz)+off(-ez),b[1]+off(dx)+off(ex)))
    pts=mids[6:]+mids[:6];pts.append(pts[0])
    for (x,z),(xx,zz) in zip(pts,pts[1:]):
        assert (x==xx)!=(z==zz)
        dx=(xx>x)-(xx<x);dz=(zz>z)-(zz<z)
        while (x,z)!=(xx,zz):
            assert 2<=level.get((x,z),0)<=5, (x,z)
            x+=dx;z+=dz
    specs=[]
    for (x,z),depth in sorted(level.items(),key=lambda it:(it[0][0]//16,it[0][1]//16,it[0][1],it[0][0])):
        top=t[x,z][0]
        assert (x,z) in area
        rib=(x%8==0 if (x-1,z) in area and (x+1,z) in area and
             any((x,z+k) not in area for k in range(-6,7)) else z%8==0)
        pier=depth<=3 or rib
        crest=depth==1 and (x+z)%4 in (0,1)
        specs.append((x,z,depth,top,int(pier),int(crest)))
    return specs,pts,{'realLandColumns':len(area),'wallFootprintColumns':len(specs),'surfaceTypeGroups':dict(Counter(t[x,z][1] for x,z in level)),
        'pathL1Length':sum(abs(x-a)+abs(z-b) for (x,z),(a,b) in zip(pts,pts[1:])),
        'bootY':117,'naturalFootprintHeights':[min(t[p][0] for p in level),max(t[p][0] for p in level)],
        'outline':ring,'outerCourseBuilt':False}
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for name in ('region','plan','out','waypoints','summary'):p.add_argument(name,type=Path)
    a=p.parse_args();s,w,v=course(a.region,json.loads(a.plan.read_text()))
    a.out.write_text(''.join('\t'.join(map(str,r))+'\n' for r in s))
    a.waypoints.write_text(''.join(f'{x}\t{z}\n' for x,z in w))
    a.summary.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n');print(v)
