"""Replace the rejected Qicheng layout with full-width, bearing-supported city terraces."""
from pathlib import Path
from argparse import ArgumentParser
from collections import Counter
import numpy as np
from scipy.ndimage import distance_transform_edt,gaussian_filter,maximum_filter,minimum_filter,label
import qicheng_west_contour as terrain
from qicheng_city_foundations import RING,X0,Z0,WIDTH,DEPTH
from qicheng_closed_city_outline import inside
import json

def make(root):
    terrain.X0,terrain.X1,terrain.Z0,terrain.Z1=X0,X0+WIDTH-1,Z0,Z0+DEPTH-1
    tops={}
    d,w,scan,_=terrain.scan(root/'saves/Qicheng/region',tops)
    city=np.array([[inside((x+.5,z+.5),RING) for x in range(X0,X0+WIDTH)] for z in range(Z0,Z0+DEPTH)])
    assert city.sum()==91392 and all((x+X0,z+Z0) in scan for z,x in zip(*np.where(city)))
    shape=city.shape
    def mask(seq):
        a=np.zeros(shape,dtype=bool)
        for x,z in seq:
            if X0<=x<X0+WIDTH and Z0<=z<Z0+DEPTH:a[z-Z0,x-X0]=1
        return a
    prior={}
    for filename in ('qicheng-streets-physical.tsv','qicheng-streets-repair-physical.tsv','qicheng-streets-district-physical.tsv'):
        for line in (root/filename).read_text().splitlines():
            x,z,old,goal,status,n,k=line.split()
            if status=='verified' and int(k)!=7:prior[int(x),int(z)]=int(goal)
    # Existing grade-specific paving and old stone plaza are genuinely replaced, not hidden by symbols.
    for (x,z),(y,b) in tops.items():
        if b=='minecraft:stone_bricks' and y==96 and -4100<=x<=-4040 and 12258<=z<=12303:
            prior[x,z]=y
    for line in (root/'qicheng-east-terraces.tsv').read_text().splitlines():
        x,z,h,y=map(int,line.split())
        if d.get((x,z))==y:prior[x,z]=y
    h=np.full(shape,0,dtype=np.int16)
    for (x,z),y in d.items():
        if 75<=y<=111:h[z-Z0,x-X0]=y
    for (x,z),y in prior.items():
        if 75<=y<=111:h[z-Z0,x-X0]=y
    wallpts=set()
    for line in (root/'qicheng-wall-course.tsv').read_text().splitlines():
        x,z,*_=map(int,line.split());wallpts.add((x,z))
    outside=distance_transform_edt(city)
    wall=(distance_transform_edt(~mask(wallpts))<=5)|(outside<=8)
    tree=distance_transform_edt(~mask(p for p,(_,b) in tops.items()
      if b and ('_leaves' in b or '_log' in b or b in {'minecraft:bee_nest','minecraft:vine'})))<=4
    shore=distance_transform_edt(~mask(w))<=8
    z,x=np.indices(shape);z+=Z0;x+=X0
    ravine=(h<=85)|((x<-4135)&(z>=12262)&(z<=12425)&(h<=91))
    rough=(maximum_filter(h,size=5)-minimum_filter(np.where(h>=75,h,2000),size=5))>8
    old=mask(prior)
    hard=wall|shore|tree|(h==0)
    # Leave the low swales and ravines unless an earlier man-made pad already occupies that cell.
    preliminary=city&~hard&(~(ravine|rough)|old)
    connected,ng=label(preliminary)
    group_sizes=np.bincount(connected.ravel())
    can_resurface=mask((x,z) for (x,z),y in prior.items()
        if (tops.get((x,z),(0,''))[1] in ('minecraft:stone_bricks','minecraft:smooth_stone',
            'minecraft:polished_andesite','minecraft:polished_andesite_slab') or
            -3998<=x<=-3935 and 12370<=z<=12431 and d.get((x,z))==y)
    )
    # Old paved verges are already man-made; replace the same bearing surface in
    # place where it lies adjacent to a reserve, with no new excavation there.
    verge=city&can_resurface&~wall&~mask(w)&(h>0)
    large=(preliminary&((group_sizes[connected]>=160)|old))|verge
    dry=(h>=86)&city&~shore
    soft=gaussian_filter(h*dry.astype(float),12)/np.maximum(.001,gaussian_filter(dry.astype(float),12))
    # Four real terrace families from the measured contour, not a single elevation.
    level=np.rint((soft-2)/4)*4+2
    border=distance_transform_edt(large)
    taper=np.clip((border-1)/5,0,1)
    heights=(h+np.rint(np.clip(level-h,-4,4)*taper)).astype(int)
    heights[verge&hard]=h[verge&hard]
    # Do not introduce new gaps or high steps against the preserved terrain.
    for _ in range(7):
        fix=np.zeros(shape,dtype=bool)
        for ax in (0,1):
            a,b=[slice(None)]*2,[slice(None)]*2
            a[ax]=slice(None,-1);b[ax]=slice(1,None);a,b=tuple(a),tuple(b)
            ha,hb=h[a],h[b];ta,tb=heights[a],heights[b]
            bad=(ha>0)&(hb>0)&(np.abs(ta-tb)>np.maximum(1,np.abs(ha-hb)))
            fix[a]|=bad&(ta!=ha);fix[b]|=bad&(tb!=hb)
        if not fix.any():break
        heights[fix]-=np.sign(heights[fix]-h[fix]).astype(int)
    rows=[]
    for iz,ix in zip(*np.where(large)):
        xx,zz=int(x[iz,ix]),int(z[iz,ix]); yy=int(heights[iz,ix]); before=int(h[iz,ix])
        if not inside((xx+.5,zz+.5),RING) or abs(yy-before)>4:raise ValueError('out of bound')
        edge=border[iz,ix]<1.5 or any(abs(heights[j,k]-yy)==1 and large[j,k] for j,k in
             ((iz-1,ix),(iz+1,ix),(iz,ix-1),(iz,ix+1)))
        rows.append((xx,zz,before,yy,2 if edge else 1))
    rows.sort(key=lambda a:(a[1]//16,a[0]//16,a[1],a[0]))
    doneSet={(x,z) for x,z,_,_,_ in rows}
    return rows,{
       'whole_wall_interior_columns':91392,'proposed_replacement_columns':len(rows),'candidate_terrace_chunks':len({(x//16,z//16) for x,z in doneSet}),
       'previous_paving_and_shelf_columns':len(prior),'old_columns_in_replacement':len(set(prior)&doneSet),
       'old_columns_retained_around_protected_features':len(set(prior)-doneSet),
       'terrace_elevation_histogram':dict(sorted(Counter(y for _,_,_,y,_ in rows).items())),
       'cuts_and_fills':dict(sorted(Counter(y-h for _,_,h,y,_ in rows).items())),
       'wall_columns_protected':len(wallpts),'built':False}

if __name__=='__main__':
    p=ArgumentParser(description=__doc__);p.add_argument('game',type=Path);a=p.parse_args()
    rows,summary=make(a.game)
    assert 30000<=len(rows)<=75000
    (a.game/'qicheng-full-rebase.tsv').write_text(''.join('\t'.join(map(str,r))+'\n' for r in rows))
    (a.game/'evidence/qicheng-full-rebase-plan.json').write_text(json.dumps(summary,indent=2)+'\n')
    print(json.dumps(summary))
