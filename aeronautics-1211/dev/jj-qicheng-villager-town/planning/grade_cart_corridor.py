#!/usr/bin/env python3
"""Bound a candidate centerline against JNI native terrain samples.
This produces grades for design review, never places blocks."""
from pathlib import Path
import csv,json,math,sys
d=Path(sys.argv[1])
fine={}
for r in csv.DictReader((d/'qicheng-trade-fine.csv').open()):
    p=tuple(int(r[k]) for k in ('x','z'))
    fine[p]=tuple(int(r[k]) for k in ('solidFloorY','worldSurfaceY'))
a=json.loads((d/'qicheng-trade-corridor-ranked.json').read_text())['ranked'][0]
way=[(-4088,12512)]+[tuple(q) for q in a['waypoints']]
seq=[]
distance=0
for (x,z),(xx,zz) in zip(way,way[1:]):
    n=max(abs(x-xx),abs(z-zz))//8
    if n==0:continue
    dx=0 if xx==x else (1 if xx>x else -1)
    dz=0 if zz==z else (1 if zz>z else -1)
    run=math.dist((x,z),(xx,zz))
    for k in range(n+1):
        q=(round(x+(xx-x)*k/n),round(z+(zz-z)*k/n))
        row={fine[q[0]-o*dz,q[1]+o*dx] for o in (-5,0,5)}
        if seq and seq[-1][0]==q:seq[-1][2].update(row)
        else:seq.append((q,round(distance+k*run/n),row))
    distance+=run
# Finish short segments when the next station is not feasible and leave the rejected segment marked.
design=[]; breaks=[]; paths=[]
states={}
def flush():
    if not states:return
    q=min(states,key=states.get)
    rows=[]
    for i,options in paths[::-1]:
        rows.append((i,q)); q=options[q]
    for i,q in rows[::-1]:design.append({'pos':seq[i][0],'chainage':seq[i][1],'grade_y':q})
    paths.clear();states.clear()
for i,(q,dist,ground) in enumerate(seq):
    if any(y<s or y<=62 for y,s in ground):
        flush()
        breaks.append({'pos':q,'chainage':dist,'reason':'wet sample'})
        continue
    high=max(y for y,s in ground);lo=min(y for y,s in ground)
    legal=list(range(high-3,lo+5))
    if not legal:
        flush()
        breaks.append({'pos':q,'chainage':dist,'reason':'cut 3 / fill 4 insufficient'})
        continue
    current={}; ch={}
    for y in legal:
        candidates=[v for v in states if abs(y-v)<=1] if states else [None]
        if candidates:
            k=min(candidates,key=lambda v:states[v]+3*abs(v-y) if v is not None else 0)
            current[y]=(states[k]+3*abs(k-y) if k is not None else 0)+sum(abs(y-v)+2*max(0,v-y) for v,s in ground)
            ch[y]=k
    if not current:
        flush()
        breaks.append({'pos':q,'chainage':dist,'reason':'grade continuity exceeds 1 per sampled interval'})
        continue
    states=current
    paths.append((i,ch))
flush()
result={'status':'engineering estimate only; no road laid or tested','length_between_sampled_ends':round(distance),'sample_positions':len(seq),
        'graded_samples':len(design),'breaks_requiring_realign':len(breaks),'review_breaks':breaks,'proposed_grade':design}
(d/'qicheng-mechanical-road-grading.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps({k:v for k,v in result.items() if k not in ('proposed_grade','review_breaks')}))
