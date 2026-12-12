#!/usr/bin/env python3
"""Read-only pilot city layout on full JJ terrain columns. World changes are separate QA."""
from collections import Counter
import heapq
import json
from pathlib import Path
import sys

DIRECTIONS=((0,1),(1,0),(0,-1),(-1,0))
# Packing only known snow/ice rock for the first JJ alpine survey.
STABLE={"snow_block","stone","packed_ice","ice","coal_ore"}
STRIDE=2
MAX_DECK_LIFT_HALF=6


def plan(data):
    district=set(map(tuple,data["district"]))
    raw={(x,z):(y,a,b) for x,z,y,a,b in data["columns"]}
    ground={(x,z): y-(a=="snow") for (x,z),(y,a,b) in raw.items()
            if (b if a=="snow" else a) in STABLE and b!="air"}
    owned=lambda x,z:(x//16,z//16) in district

    def footprint(x,z,r):
        return [(x+i,z+j) for i in range(-r,r+1) for j in range(-r,r+1)]

    def pads(x,z,r):
        pts=footprint(x,z,r)
        if not all(owned(a,b) and (a,b) in ground for a,b in pts):
            return None
        return min(ground[p] for p in pts),max(ground[p] for p in pts)

    corridors={}
    for x,z in sorted(ground):
        p=pads(x,z,1)
        if p:
            lo,hi=p
            levels=tuple(range(2*(hi+1)+1,2*(lo+1)+MAX_DECK_LIFT_HALF+1))
            if levels:
                corridors[(x,z)]=levels

    def search(start,finished):
        q=[(0,*start,0)]
        best={(*start,0):0}
        predecessor={(*start,0):None}
        while q:
            g,x,z,y,last=heapq.heappop(q)
            s=(x,z,y,last)
            if best[s]!=g:continue
            if finished(x,z,y):
                route=[]
                while s is not None:
                    route.append(s[:3])
                    s=predecessor[s]
                return route[::-1]
            for dx,dz in DIRECTIONS:
                nx,nz=x+dx,z+dz
                for h in corridors.get((nx,nz),()):
                    step=abs(h-y)
                    if step>1 or step and last:continue
                    state=(nx,nz,h,int(bool(step)))
                    cost=g+16+step*4+(h-2*(ground[(nx,nz)]+1))
                    if cost<best.get(state,10**10):
                        best[state]=cost
                        predecessor[state]=s
                        heapq.heappush(q,(cost,*state))

    hub=(830,1118)
    p=pads(*hub,4)
    if p is None or p[1]-p[0]>2:raise ValueError("pilot plaza is not on continuous surveyed ground")
    deck=(p[1]+2)*2
    # Use a flat platform inside the footprint; it needs at most 3 foundation blocks.
    start=(*hub,deck)
    if deck not in corridors.get(hub,()):raise ValueError("plaza stairhead does not tie to terrain")
    neighbors={}
    def gate(x,z,y):
        if abs(x-hub[0])+abs(z-hub[1])<16:return False
        for dx,dz in DIRECTIONS:
            # Stand inside the boundary with a passable surveyed exterior continuation.
            if owned(x+2*dx,z+2*dz):continue
            exterior=[(x+k*dx,z+k*dz) for k in range(1,5)]
            if all(p in ground for p in exterior):
                heights=[y]+[2*(ground[p]+1) for p in exterior]
                if all(abs(a-b)<=1 for a,b in zip(heights,heights[1:])):
                    neighbors[(x,z)]=exterior
                    return True
        return False

    trial=[("arrival",search(start,gate))]
    for name,tx,tz in (("shelter",831,1106),("terrace",799,1118)):
        p=pads(tx,tz,3)
        if p and p[1]-p[0]<=2:
            level=(p[1]+2)*2
            route=search(start,lambda x,z,y:(x,z,y)==(tx,tz,level))
            trial.append((name,route))
    return {"hub":start,"routes":{n:r for n,r in trial if r},"failed":[n for n,r in trial if not r],
            "outside":{str(k):v for k,v in neighbors.items()},"surveyed_columns":len(raw),
            "district_chunks":len(district),"scaled_y":"half blocks","world_edits":False}


if __name__=="__main__":
    report=plan(json.loads(Path(sys.argv[1]).read_text()))
    print(json.dumps(report))
