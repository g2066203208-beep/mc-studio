"""Read-only city-wide Qicheng foundation grading from the existing Anvil save."""
from argparse import ArgumentParser
from collections import Counter
from pathlib import Path
import json
import numpy as np
from scipy.ndimage import distance_transform_edt, gaussian_filter, maximum_filter, minimum_filter
from qicheng_closed_city_outline import inside
import qicheng_west_contour as terrain

RING=[(-4240,12288),(-4208,12288),(-4208,12192),(-3888,12192),(-3888,12384),
      (-3904,12384),(-3904,12464),(-4240,12464),(-4240,12288)]
X0,Z0=-4240,12192
WIDTH,DEPTH=352,272

def grade(region, wall_manifest):
    terrain.X0,terrain.X1,terrain.Z0,terrain.Z1=X0,X0+WIDTH-1,Z0,Z0+DEPTH-1
    top={}
    dry,wet,seen,status=terrain.scan(region,top)
    shape=(DEPTH,WIDTH)
    z,x=np.indices(shape); z+=Z0; x+=X0
    city=np.array([[inside((xx+.5,zz+.5),RING) for xx in range(X0,X0+WIDTH)]
                   for zz in range(Z0,Z0+DEPTH)])
    assert int(city.sum())==91392 and all((int(x[i,j]),int(z[i,j])) in seen for i,j in zip(*np.where(city)))
    def mask(points):
        a=np.zeros(shape,dtype=bool)
        for xx,zz in points:
            if X0<=xx<X0+WIDTH and Z0<=zz<Z0+DEPTH:a[zz-Z0,xx-X0]=True
        return a
    banks=distance_transform_edt(~mask(wet))<=10
    edges=set()
    for line in wall_manifest.read_text().splitlines():
        a,b,*_=map(int,line.split());edges.add((a,b))
    assert len(edges)==7344
    wall=distance_transform_edt(~mask(edges))<=7
    vegetation=distance_transform_edt(~mask(p for p,(_,t) in top.items()
         if t and ('_leaves' in t or '_log' in t or t in ('minecraft:bee_nest','minecraft:vine'))))<=4
    fauna=np.zeros(shape,dtype=bool)
    hard=mask(p for p,(_,t) in top.items() if t in ('minecraft:stone_bricks','minecraft:polished_andesite'))
    hall=((x>=-4131)&(x<=-4044)&(z>=12255)&(z<=12301))
    shelves=((x>=-4000)&(x<=-3932)&(z>=12368)&(z<=12433))
    # Keep both existing fields and their complete original separation. Also leave
    # the connected low southern outlet, western bowl, and exposed natural ravines.
    h=np.zeros(shape,dtype=np.int16)
    for (xx,zz),yy in dry.items():h[zz-Z0,xx-X0]=yy
    rough=(maximum_filter(h,size=5)-minimum_filter(np.where(h>0,h,2000),size=5))>5
    gullies=(h<=86) | ((x<-4130)&(z>=12262)&(z<=12434)&(h<=93))
    low=distance_transform_edt(~(gullies&city&(h>0)))<=4
    eligible=city&(h>=87)&~(banks|wall|vegetation|hall|shelves|hard|rough|low|fauna)
    # Extract the actual terrain's broad contour. Filter only dry land, never pull
    # the estimated design level down to an adjacent pond bottom.
    support=(h>=87)
    soft=gaussian_filter(h*support.astype(float),11)/np.maximum(.001,gaussian_filter(support.astype(float),11))
    # Repeated levels form contiguous 3-block-elevation benches. Purposeful wider
    # civic slope is used near the original public pad. Transition to reserves
    # and higher ground without running the grading plane right through them.
    anchors=np.select([
        (x<-4200)&(z>=12306)&(z<12432),
        (x>=-4124)&(x<-4037)&(z>=12247)&(z<12331),
        (x>-4028)&(z>=12215)&(z<12273),
        (x>-4008)&(z>=12312)&(z<12368),
        (x>=-4135)&(x<-4046)&(z>=12376)&(z<12448)],
        [98,95,98,90,93],default=0)
    levels=np.rint((soft-2)/3)*3+2
    for section in (90,93,95,98):
        zone=(anchors==section)
        weight=np.clip(distance_transform_edt(zone)/12,0,1)
        levels=levels*(1-weight)+weight*section
    distance=distance_transform_edt(eligible)
    blend=np.clip((distance-1)/8,0,1)
    delta=np.rint(np.clip(levels-h,-3,3)*blend).astype(np.int16)
    target=h+np.where(eligible,delta,0)
    # No new one-block ledge may become a two-block ledge at a transition. Existing
    # steep natural edges stay protected; constraints only reduce proposed earthwork.
    for _ in range(6):
        fix=np.zeros(shape,dtype=bool)
        for axis in (0,1):
            a,b=[slice(None)]*2,[slice(None)]*2
            a[axis]=slice(None,-1);b[axis]=slice(1,None)
            a,b=tuple(a),tuple(b)
            ha,hb=h[a],h[b];ta,tb=target[a],target[b]
            bad=(ha>0)&(hb>0)&(np.abs(ta-tb)>np.maximum(1,np.abs(ha-hb)))
            fix[a]|=bad&(ta!=ha);fix[b]|=bad&(tb!=hb)
        if not fix.any():break
        target[fix]-=np.sign(target[fix]-h[fix]).astype(np.int16)
    rows=[(int(x[i,j]),int(z[i,j]),int(h[i,j]),int(target[i,j]))
          for i,j in zip(*np.where(target!=h))]
    rows.sort(key=lambda r:(r[1]//16,r[0]//16,r[1],r[0]))
    summary={'footprint_columns':91392,'district_chunks':357,'scanner_status':dict(status),
        'water_columns_untouched':int((mask(wet)&city).sum()),'unchanged_wall_columns':7344,
        'can_grade_columns':int(eligible.sum()), 'proposed_earthwork_columns':len(rows),
        'grading_chunks':len({(a//16,b//16) for a,b,_,_ in rows}),
        'cut_fill':dict(sorted(Counter(t-o for _,_,o,t in rows).items())),
        'no_edits_outside_enclosure':True,'max_cut_fill':3,'implemented':False}
    return rows,summary

if __name__=='__main__':
    p=ArgumentParser(description=__doc__)
    for k in ('region','wall_manifest','plans','report'):p.add_argument(k,type=Path)
    a=p.parse_args(); rows,report=grade(a.region,a.wall_manifest)
    a.plans.write_text(''.join('\t'.join(map(str,row))+'\n' for row in rows))
    a.report.write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(report))
