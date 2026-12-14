"""Rank north-ridge cable options from native base terrain. No save writes."""
from pathlib import Path
import csv,json,math,sys,heapq
S=64
with Path(sys.argv[1]).open() as f:
    surface={(int(r["x"]),int(r["z"])):(int(r["baseSolidFloor"]),int(r["baseSurface"])) for r in csv.DictReader(f,delimiter="\t")}
xgrid=sorted({x for x,z in surface}) 
zgrid=sorted({z for x,z in surface})
def base_at(x,z):
    x0=xgrid[0]+math.floor((x-xgrid[0])/S)*S
    z0=zgrid[0]+math.floor((z-zgrid[0])/S)*S
    ring=[sheet for p in ((x0,z0),(x0+S,z0),(x0,z0+S),(x0+S,z0+S)) if (sheet:=surface.get(p))]
    if len(ring)<4:return surface.get((round(x/64)*64,round(z/64)*64),(10_000,10_000))[1]
    u=(x-x0)/S;v=(z-z0)/S
    return sum(q[1]*k for q,k in zip(ring,[(1-u)*(1-v),u*(1-v),(1-u)*v,u*v]))
def min_head(x,z):return surface[(x,z)][1]+17
def saddles():
    out=[]
    for (x,z),(y,g) in surface.items():
        if not (4224<=z<=4864 and y>=1050 and (g-y)<=1):continue
        for ax in ((1,0),(0,1)):
            dx,dz=ax; sight=[surface.get((x+sign*S*step*dx,z+sign*S*step*dz)) for sign in [-1,1] for step in [1,2]]
            orth=[surface.get((x+sign*S*step*dz,z+sign*S*step*dx)) for sign in [-1,1] for step in [1,2]]
            if any(v is None for v in sight+orth):continue
            high=min(max(sight[0][0],sight[1][0]),max(sight[2][0],sight[3][0]))-y
            throat=y-min(v[0] for v in orth)
            grade=max(abs(v[0]-y) for v in (sight[0],sight[2],orth[0],orth[2]))
            if 8<=high and throat>-15 and grade<85:
                out.append((grade-0.35*high-0.1*throat,x,z,y))
                break
    return sorted(out)
def route(end):
    start=(-8576,8768,458)
    # Nominal default wheel span max 256; reserve margin for detailed ground variations.
    dist={start:0.0};back={};q=[(0,start)]
    while q:
        c,u=heapq.heappop(q)
        if c!=dist.get(u):continue
        if u[:2]==end[:2]:
            result=[]
            while u in back:
                result.append((u,round(math.dist(back[u],u),1)));u=back[u]
            return list(reversed([(u,0)]+result)),dist.get((end[0],end[1],end[2]+17),c)
        x,z,y=u
        if z<=end[1]:continue
        for dz in [-64,-128,-192]:
            nz=z+dz
            if nz<end[1]:continue
            for dx in [-128,-64,0,64,128]:
                nx=x+dx
                if (nx,nz) not in surface:continue
                if nz==end[1] and nx!=end[0]:continue
                for extra in ([0] if nz==end[1] else [0,18,36,55]):
                    v=(nx,nz,min_head(nx,nz)+extra)
                    length=math.dist(u,v)
                    if not 20<=length<=243 or abs(v[2]-y)>145: continue
                    if any(y+(v[2]-y)*a<base_at(x+dx*a,z+dz*a)+11 for a in [.15,.3,.45,.6,.75,.9]):continue
                    score=c+length+26+extra*.22+abs(dx)*.13+abs(v[2]-y)*.08
                    if score<dist.get(v,1e18):
                        dist[v]=score;back[v]=u;heapq.heappush(q,(score,v))
    return None
ends=saddles()
out=[]
for quality,x,z,y in ends[:22]:
    q=route((x,z,y))
    if not q:continue
    nodes,c=q;out.append(dict(saddle=[x,y,z],rank=round(c+quality,2),nodes=[dict(x=p[0],y=p[2],z=p[1],span=l) for p,l in nodes]))
out.sort(key=lambda r:r['rank'])
print(json.dumps(dict(samples=len(surface),saddle_candidates=len(ends),coarse_routes=out[:3],note="Terrain generator only, not a surveyed catenary or placed route; actual detailed ground clearance, support and powered motion required."),ensure_ascii=False,indent=2))
