#!/usr/bin/env python3
"""Rank Qicheng city sites and cart corridors on 64-block worldgen samples.
This is a reconnaissance product. No block edits, fine terrain or traversability proof.
"""
import csv, heapq, json, math, statistics, sys
from pathlib import Path
p=Path(sys.argv[1])
rows={}
for a in csv.DictReader(p.open()):
    x,z,y,h=map(int,(a['x'],a['z'],a['solidFloorY'],a['worldSurfaceY']))
    rows[x,z]=(y,h,a['biome'].split(':')[-1])
def dry(a):
    return a is not None and a[0]==a[1] and a[0]>=68 and not any(s in a[2] for s in ('ocean','river'))
def op(a):
    return dry(a) and any(s in a[2] for s in ('plain','savanna','meadow'))
step=64
start=(-4224,12544)  # Outside the walls, preferred South gate sample is a separate approach.
source=(-4088,12463)
dirs=[(a,b) for a in (-1,0,1) for b in (-1,0,1) if a or b]
if start not in rows or not dry(rows[start]):
    start=min((q for q,a in rows.items() if dry(a) and q[0]>=-4480 and q[1]>=12480),key=lambda q:math.dist(q,source))
dist={start:0}
pred={}
heap=[(0,start)]
while heap:
    d,u=heapq.heappop(heap)
    if d!=dist[u]:continue
    for a,b in dirs:
        v=(u[0]+step*a,u[1]+step*b)
        n=rows.get(v)
        if not dry(n):continue
        if a and b and (not dry(rows.get((v[0],u[1]))) or not dry(rows.get((u[0],v[1])))):continue
        run=math.dist(u,v);dy=abs(rows[u][0]-n[0])
        if dy>run*.16:continue
        cost=run+11*dy+(0 if op(n) else 20)+(36 if 'swamp' in n[2] else 0)
        if d+cost<dist.get(v,float('inf')):
            dist[v]=d+cost;pred[v]=u;heapq.heappush(heap,(d+cost,v))
results=[]
for (x,z),mid in rows.items():
    if not -9984<=x<=-8832 or not 12224<=z<=12992 or not op(mid):continue
    area=[rows.get((x+step*a,z+step*b)) for a in range(-3,4) for b in range(-3,4)]
    coverage=sum(dry(a) for a in area);opens=sum(op(a) for a in area)
    if coverage<44 or opens<33:continue
    heights=sorted(a[0] for a in area if dry(a))
    relief=heights[-1]-heights[0]
    interquartile=heights[len(heights)*3//4]-heights[len(heights)//4]
    if relief>40 or interquartile>14:continue
    gate=min(((x+128,z+step*k) for k in (-2,-1,0,1,2) if (x+128,z+step*k) in dist),key=dist.get,default=None)
    if gate is None:continue
    way=[gate]
    while way[-1]!=start:way.append(pred[way[-1]])
    way.reverse()
    length=sum(math.dist(a,b) for a,b in zip(way,way[1:]))+math.dist(source,start)
    if not 4700<=length<=7400:continue
    s=opens*8+coverage*3-relief*4-interquartile*4-abs(length-6000)*.07-(dist[gate]-length)*.02
    rests=[]
    for target in (length/3,length*2/3):
        d=math.dist(source,start)
        ranked=[]
        for j,q in enumerate(way):
            if j:d+=math.dist(way[j-1],q)
            if abs(d-target)<=480 and all(dry(rows.get((q[0]+ox,q[1]+oz))) for ox,oz in ((0,0),(64,0),(-64,0),(0,64),(0,-64))):
                grade=max(abs(rows[q][0]-rows[q[0]+ox,q[1]+oz][0]) for ox,oz in ((64,0),(-64,0),(0,64),(0,-64)))
                ranked.append((abs(d-target)+25*grade,q,round(d)))
        if ranked:
            _,q,d=min(ranked);rests.append({'center':q,'distance':d,'height':rows[q][0]})
    results.append({'center':(x,z),'height':mid[0],'gate':gate,'dry_samples':coverage,'open_samples':opens,'height_range':(heights[0],heights[-1]),'interquartile_y':interquartile,'distance_blocks':round(length),'waypoints':way,'overnight_candidates':rests,'score':round(s,1)})
best=[]
for r in sorted(results,key=lambda x:-x['score']):
    if all(math.dist(r['center'],s['center'])>=256 for s in best):best.append(r)
    if len(best)==4:break
output={'seed':162601,'samples':len(rows),'step':step,'status':'native generator reconnaissance only; not constructed or traversed','start_area':start,'first_gate_proposal':source,'ranked':best}
Path(sys.argv[2]).write_text(json.dumps(output,indent=2)+'\n')
print(json.dumps({**output,'ranked':[{k:v for k,v in r.items() if k!='waypoints'} for r in best]},ensure_ascii=False))
