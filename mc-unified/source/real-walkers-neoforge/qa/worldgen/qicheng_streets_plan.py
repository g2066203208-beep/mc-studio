"""Fit paved city streets and district courts to the existing Qicheng terrain."""
from pathlib import Path
from collections import Counter
import heapq,json,sys
import numpy as np
from scipy.ndimage import maximum_filter,minimum_filter,distance_transform_edt
from qicheng_city_foundations import RING,X0,Z0,WIDTH,DEPTH
from qicheng_closed_city_outline import inside
import qicheng_west_contour as terrain

root=Path(sys.argv[1])
terrain.X0,terrain.X1,terrain.Z0,terrain.Z1=X0,X0+WIDTH-1,Z0,Z0+DEPTH-1
tops={}; d,w,_,_=terrain.scan(root/'saves/Qicheng/region',tops)
h=np.full((DEPTH,WIDTH),-999,dtype=int)
for (x,z),y in d.items():
    if y>=85 and inside((x+.5,z+.5),RING):h[z-Z0,x-X0]=y
for (x,z),(y,b) in tops.items():
    if b=='minecraft:stone_bricks' and y==96 and -4100<=x<=-4040 and 12258<=z<=12303:h[z-Z0,x-X0]=96
for line in (root/'qicheng-wall-course.tsv').read_text().splitlines():
    x,z,*_=map(int,line.split());h[z-Z0,x-X0]=-999
protected=(distance_transform_edt(h>=85)<4)
# Do not pave the two existing crop shelves, their separation, or adjacent natural channel.
h[12367-Z0:12434-Z0,-4003-X0:-3930-X0]=-999
v=(h>=85)&~protected
vi=(minimum_filter(v,size=7,mode='constant')>0)
lo=minimum_filter(np.where(h>0,h,999),size=7)
hi=maximum_filter(h,size=7)
vi &= (hi-lo<=7)
step=4
dirs=((1,0),(0,1),(-1,0),(0,-1))
def value(a,p):return a[p[1]-Z0,p[0]-X0]
def valid(p):return 4<=p[0]-X0<WIDTH-4 and 4<=p[1]-Z0<DEPTH-4 and value(vi,p)
def snap(p, radius=32):
    x,z=p
    return min(((x1,z1) for x1 in range((x-radius)//4*4,(x+radius)//4*4+4,4)
               for z1 in range((z-radius)//4*4,(z+radius)//4*4+4,4) if valid((x1,z1))),
               key=lambda q:((q[0]-x)**2+(q[1]-z)**2, value(hi,q)-value(lo,q)))
def route(a,b):
    begin=(*a,-1);best={begin:0};parent={};queue=[(0,0,begin)]
    while queue:
        _,g,s=heapq.heappop(queue)
        if best.get(s)!=g:continue
        x,z,old=s
        if (x,z)==b:
            ends=[]
            while s in parent: ends.append(s[:2]);s=parent[s]
            way=[a]+ends[::-1];found=[]
            for (x,z),(u,vv) in zip(way,way[1:]):
                dx=(u-x)//step;dz=(vv-z)//step
                found += [(x+dx*i,z+dz*i) for i in range(step)]
            return found+[b]
        for turn,(dx,dz) in enumerate(dirs):
            if old>=0 and (old-turn)%4==2:continue
            seg=[(x+dx*i,z+dz*i) for i in range(1,step+1)]
            if not all(map(valid,seg)):continue
            p=seg[-1]
            if abs(value(h,p)-value(h,(x,z)))>3:continue
            n=(*p,turn)
            cost=step+(9 if old>=0 and old!=turn else 0)+sum((value(hi,q)-value(lo,q))*.12 for q in seg)
            cost+=abs(value(h,p)-value(h,(x,z)))*.7
            if g+cost<best.get(n,1e9):
                best[n]=g+cost;parent[n]=s
                heapq.heappush(queue,(g+cost+abs(p[0]-b[0])+abs(p[1]-b[1]),g+cost,n))
    raise RuntimeError(f'no protected route {a} to {b}')
def profile(path,paved):
    # Height DP; prefer native and make vertical transitions at least four cells apart.
    old={};parents=[]
    for i,p in enumerate(path):
        base=int(value(h,p));want=paved.get(p)
        vals=range(max(int(value(hi,p))-4,base-4),min(int(value(lo,p))+4,base+4)+1)
        if want is not None:vals=[y for y in vals if y==want[1]]
        if not i:
            old={(y,4):abs(y-base)**2 for y in vals};parents.append({});continue
        new={};prev={}
        for y in vals:
            for (yp,hold),cost in old.items():
                dh=abs(yp-y)
                if dh>1 or dh and hold<4:continue
                k=y,(0 if dh else min(4,hold+1))
                cost=cost+abs(y-base)**2+dh*5
                if cost<new.get(k,1e9):new[k]=cost;prev[k]=(yp,hold)
        if not new:raise RuntimeError(f'no safe longitudinal profile at {p} {want}')
        parents.append(prev);old=new
    p=min(old,key=old.get);s=[p[0]]
    for prev in parents[:0:-1]:
        p=prev[p];s.append(p[0])
    return s[::-1]

P={};routes={}
a=snap((-4068,12276)); north=snap((-4072,12207)); south=snap((-4068,12445))
east=snap((-3906,12290)); southeast=snap((-3921,12444)); west=snap((-4180,12247))
lake=snap((-4134,12343)); southwest=snap((-4200,12432))
spec=[('north',a,north),('south',a,south),('east',a,east),('northwest',a,west),
      ('west_basin',a,lake),('southeast',south,southeast),('southwest',south,southwest)]
# Priority assignment at junctions: preserve the first street's elevation; subsequent
# lines run to the same junction and inherit its measured elevation.
for name,p,q in spec:
    axis=route(p,q)
    try:y=profile(axis,{k:v for k,v in P.items() if v[2] in (1,2)})
    except RuntimeError:y=profile(axis,{p:P[p]} if p in P else {})
    local={}
    for (x,z),yy in zip(axis,y):
        for dx in range(-3,4):
            for dz in range(-3,4):
                dist=max(abs(dx),abs(dz));v2=(x+dx,z+dz);orig=value(h,v2)
                if orig<85 or abs(int(orig)-yy)>4:continue
                if v2 not in local or dist<local[v2][0]:local[v2]=(dist,yy,2 if dist==3 else 1)
    for k,v2 in local.items():
        if k not in P or v2[0]<P[k][0] and abs(v2[1]-P[k][1])<=1:P[k]=v2
    routes[name]={'start':p,'end':q,'centerline':len(axis),'minY':min(y),'maxY':max(y),'axis':list(zip(axis,y))}
# Width-controlled courts: fit real enough flat space next to route terminals.
courts={}
north_yard=routes['north']['axis'][-22][0]
for label,anchor in [('北区地板',north_yard),('东区地板',east),('西区地板',west),('南区地板',south),('东南区地板',southeast),('西南区地板',southwest),('水岸上层地板',lake)]:
    x,z=anchor;y=P[anchor][1];best=None
    for dx in range(-14,15,2):
      for dz in range(-14,15,2):
        for rx,rz in ((11,8),(8,11),(8,8),(6,6)):
            a0,b0=x+dx-rx,z+dz-rz;a1,b1=a0+2*rx,b0+2*rz
            if not (a0<=x<=a1 and b0<=z<=b1 and X0<=a0<=a1<X0+WIDTH and Z0<=b0<=b1<Z0+DEPTH):continue
            pix=h[b0-Z0:b1-Z0+1,a0-X0:a1-X0+1]
            if int(pix.min())<85 or np.max(np.abs(pix-y))>4:continue
            K={(xx,zz) for zz in range(b0,b1+1) for xx in range(a0,a1+1)}
            if sum(k in P for k in K)>.55*len(K) or sum(k in P and P[k][1]!=y for k in K)>8:continue
            score=(len(K),-np.sum(np.abs(pix-y)))
            if best is None or score>best[0]:best=score,K,(a0,b0,a1,b1)
    if best:
        _,K,b=best; n=0
        for k in K:
            if k not in P:
                P[k]=(0,y,4 if k[0] in (b[0],b[2]) or k[1] in (b[1],b[3]) else 3);n+=1
        courts[label]={'columns':n,'bounds':b,'height':y}

# Existing plaza remains exactly as built. Its stone joins adjacent new paving.
out=[]
for (x,z),(_,y,kind) in P.items():
    orig=int(value(h,(x,z)))
    if tops.get((x,z))==(96,'minecraft:stone_bricks'):continue
    if not inside((x+.5,z+.5),RING) or orig<85 or abs(y-orig)>4:raise RuntimeError('out of scope')
    out.append((x,z,orig,y,kind))
known={(a,b):(old,y,k) for a,b,old,y,k in out}
center={tuple(p) for data in routes.values() for p,y in data['axis']}
for (x,z),(old,y,k) in list(known.items()):
    neigh=[((a,b),known[a,b]) for a,b in ((x-1,z),(x+1,z),(x,z-1),(x,z+1)) if (a,b) in known]
    for q,(nh,ny,nk) in neigh:
        if y-ny>1 and (x,z) not in center and abs(old-(y-1))<=4:
            known[x,z]=(old,y-1,k);y-=1
out=[]
for (x,z),(old,y,kind) in known.items():
    if kind in (1,2) and any(known.get((a,b),(0,-999,0))[1]==y+1
                               for a,b in ((x-1,z),(x+1,z),(x,z-1),(x,z+1))):kind+=4
    out.append((x,z,old,y,kind))
out.sort(key=lambda p:(p[1]//16,p[0]//16,p[1],p[0]))
(root/'qicheng-streets.tsv').write_text(''.join('\t'.join(map(str,r))+'\n' for r in out))
plan={'traffic_width':7,'yards':courts,'routes':routes,'columns':dict(Counter(r[4] for r in out))}
(root/'evidence/qicheng-streets-whole-plan.json').write_text(json.dumps(plan,ensure_ascii=False,indent=2))
print(sum(plan['columns'].values()),plan['columns'],{n:r['centerline'] for n,r in routes.items()},courts)
