"""Candidate gate approaches from the saved world, not the rendered wall crest."""
import json,sys
from pathlib import Path
from qicheng_closed_city_outline import inside
from qicheng_city_foundations import RING
import qicheng_west_contour as t
root=Path(sys.argv[1])
t.X0,t.X1,t.Z0,t.Z1=-4276,-3850,12154,12502
top={};dry,wet,seen,stats=t.scan(root/'saves/Qicheng/region',top)
paved={'minecraft:polished_tuff','minecraft:tuff_bricks','minecraft:stone_bricks','minecraft:smooth_stone','minecraft:polished_andesite'}
h=dict(dry)
for q,(yy,b) in top.items():
    if b in paved and yy<112:h[q]=yy
course={}
for l in (root/'qicheng-wall-course.tsv').read_text().splitlines():
    x,z,_,yy,*_=map(int,l.split());course[x,z]=yy
h.update(course)
def plan(edge, x, z, nx, nz, width=9):
    rows=[]
    for inward in range(-18,28):
        cuts=[]
        for transverse in range(-(width//2),width//2+1):
            p=x+nx*inward+nz*transverse,z+nz*inward-nx*transverse
            if p not in h or p in wet or p not in seen:return None
            cuts.append(h[p])
        rows.append(cuts)
    state={};previous=[]
    for i,cuts in enumerate(rows):
        allowed=range(max(cuts)-3,min(cuts)+4)
        next_state={};prev={}; median=sorted(cuts)[len(cuts)//2]
        for yy in allowed:
            cost=sum((v-yy)**2 for v in cuts)
            if 17<=i<=26: cost+=2*abs(yy-median)
            if i==0:next_state[yy,5]=cost;continue
            for (prevY,after),back in state.items():
                change=abs(yy-prevY)
                if change>1 or change and (after<5 or 18<=i<=26):continue
                marker=yy,0 if change else min(5,after+1)
                total=back+cost+8*change
                if total<next_state.get(marker,1e9):
                    next_state[marker]=total;prev[marker]=(prevY,after)
        if not next_state:return None
        previous.append(prev);state=next_state
    k=min(state,key=state.get);score=state[k];profile=[k[0]]
    for prev in previous[:0:-1]:
        k=prev[k];profile.append(k[0])
    profile.reverse()
    return dict(side=edge,center=[x,z],chunkAligned=True,gateY=profile[18],
        exteriorY=profile[0],interiorY=profile[-1],platformWidth=width,
        approachLengths=[18,27],rawSlope=round((profile[-1]-profile[0])/45,3),
        maxCutFill=max(abs(a-y) for cuts,y in zip(rows,profile) for a in cuts),
        approximation='saved-surface cut/fill check; no protected utilities, gates, roads or actual traversal verified',
        score=int(score),profile=profile)
results={}
for name,seq in [
 ('north',[(x,12192,0,1) for x in range(-4192+8,-3904,16)]),
 ('east',[(-3889,z,-1,0) for z in range(12208+8,12368,16)]),
 ('south',[(x,12463,0,-1) for x in range(-4224+8,-3920,16)]),
 ('west',[(-4240,z,1,0) for z in range(12304+8,12448,16)])]:
    options=[q for x,z,nx,nz in seq if (q:=plan(name,x,z,nx,nz))]
    results[name]=sorted(options,key=lambda opt:opt['score'])[:3]
out=dict(areaChunks=357,areaBlocks=91392,span=[352,272],gateCandidates=results,
         workflow='Use seeded dry-connected chunks; pick entrances by natural slope and external routes; generate trunk routes first; partition enclosed parcels; run connectivity, width, grade and wet-area checks.')
(root/'evidence/qicheng-gate-approach-survey.json').write_text(json.dumps(out,indent=2)+'\n')
print({name:[(x['center'],x['gateY'],x['exteriorY'],x['interiorY'],x['score']) for x in v] for name,v in results.items()})

# Find whole-width, dry trunk alignments for the current city; independent
# topology, not an inherited drawing. Exact slopes still require construction.
import heapq
from functools import lru_cache
@lru_cache(None)
def corridor(x,z):
    if any((x+dx,z+dz) in wet or not inside((x+dx+.5,z+dz+.5),RING)
           for dx in range(-3,4) for dz in range(-3,4)):return None
    band=[h.get((x+dx,z+dz)) for dx in range(-3,4) for dz in range(-3,4)]
    if None in band or max(band)-min(band)>6:return None
    return sorted(band)[24],max(band)-min(band)
def anchor(p):
    return min(((x,z) for x in range(p[0]//4*4-20,p[0]//4*4+24,4)
                  for z in range(p[1]//4*4-20,p[1]//4*4+24,4) if corridor(x,z)),
               key=lambda a:(a[0]-p[0])**2+(a[1]-p[1])**2)
def route(start,end):
    steps=((1,0),(0,1),(-1,0),(0,-1))
    k=(*start,-1);todo=[(0,0,k)]; dist={k:0};after={}
    while todo:
        _,g,k=heapq.heappop(todo)
        if g!=dist.get(k):continue
        x,z,b=k
        if (x,z)==end:
            a=[(x,z)]
            while k in after:k=after[k];a.append(k[:2])
            return a[::-1]
        ov=corridor(x,z)[0]
        for i,(dx,dz) in enumerate(steps):
            seg=[(x+p*dx,z+p*dz) for p in range(1,5)]
            vv=[corridor(*n) for n in seg]
            if not all(vv) or abs(vv[-1][0]-ov)>2:continue
            n=(*seg[-1],i);cost=g+4+(b!=-1 and b!=i)*9+sum(v[1] for v in vv)//2+3*abs(vv[-1][0]-ov)
            if cost<dist.get(n,1e9):
                dist[n]=cost;after[n]=k;u,v=seg[-1]
                heapq.heappush(todo,(cost+abs(u-end[0])+abs(v-end[1]),cost,n))
    return []
chief=anchor((-4064,12316))
routes={};coverage=set()
for name,nx,nz,index in [('north',0,1,0),('east',-1,0,0),('south',0,-1,0),('west',1,0,1)]:
    q=results[name][index];x,z=q['center']
    approach=anchor((x+27*nx,z+27*nz))
    way=route(approach,chief)
    vox=set()
    for ((x1,z1),(x2,z2)) in zip(way,way[1:]):
        dx=(x2-x1)//4;dz=(z2-z1)//4
        for i in range(5):
            p=x1+i*dx,z1+i*dz
            vox.update((p[0]+j,p[1]+k) for j in range(-3,4) for k in range(-3,4))
    routes[name]={'gate':q['center'],'innerAnchor':approach,'hub':chief,'aligned':bool(way),
                  'width':7,'plannedDryCenterlineBlocks':4*max(0,len(way)-1),
                  'interiorTrunkColumns':len(vox),'points':way}
    if name!='west':coverage|=vox
out.update(dict(interiorTrunkCandidates=routes,
                threeMainTrunksOccupiedBlockColumns=len(coverage),
                threeMainTrunksTouchedChunks=len({(x//16,z//16) for x,z in coverage}),
                measuredFootprintStatus='read-only alignment, not built; gate approaches and courts counted separately'))
(root/'evidence/qicheng-gate-approach-survey.json').write_text(json.dumps(out,indent=2)+'\n')
print({n:{k:b for k,b in r.items() if k!='points'} for n,r in routes.items()},'occupied',len(coverage))
