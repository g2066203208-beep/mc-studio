"""Independent, closed-save re-read and protected surfaces audit for Qicheng."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import qicheng_west_contour as terrain
from qicheng_closed_city_outline import inside
from qicheng_city_foundations import RING,X0,Z0,WIDTH,DEPTH
from qicheng_wall_verify_saved import verify as verify_wall

def main(a):
    terrain.X0,terrain.X1,terrain.Z0,terrain.Z1=X0,X0+WIDTH-1,Z0,Z0+DEPTH-1
    floor={}
    dry,wet,allcols,status=terrain.scan(a.region,floor)
    waterbuf='\n'.join(f'{x},{z},{v}' for (x,z),v in sorted(wet.items()) if inside((x+.5,z+.5),RING))
    digest=hashlib.sha256(waterbuf.encode()).hexdigest()
    if a.baseline:
        a.baseline.write_text(digest+'\n');return
    assert digest==a.expected_water.read_text().strip(),'water column drift'
    wall=verify_wall(a.region,a.wall,Path('/dev/null/nonexistent'))
    expected={}
    for ln in a.plan.read_text().splitlines():
        x,z,old,y=map(int,ln.split());expected[x,z]=(old,y)
    counts=Counter();miss=[];readback=set();chunks=set();sectors=Counter()
    for ln in a.audit.read_text().splitlines():
        x,z,old,y,outcome,n=ln.split();x,z,old,y,n=map(int,(x,z,old,y,n))
        k=x,z; assert expected[k]==(old,y);assert k not in readback;readback.add(k)
        counts[outcome]+=1
        if outcome=='verified':
            counts['block_edits']+=n
            if dry.get(k)!=y or floor[k]!=(y,'minecraft:grass_block'):miss.append((k,y,dry.get(k),floor.get(k)))
            chunks.add((x//16,z//16));sectors[('north' if z<12302 else 'south')+('-west' if x<-4064 else '-east')]+=1
    result=dict(scoped_columns=91392,planned_columns=len(expected),verified_chunks=len(chunks),
        outcomes=dict(counts),missing_log_rows=len(set(expected)-readback),wrong_verified_surface_count=len(miss),
        first_wrong_surfaces=miss[:15],sector_counts=dict(sectors),water_digest=digest,wall=wall)
    a.report.write_text(json.dumps(result,indent=2)+'\n');print(json.dumps(result))
    if miss or len(expected)!=len(readback):raise SystemExit(1)

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('region',type=Path)
    for k in ('baseline','expected_water','wall','plan','audit','report'):p.add_argument('--'+k.replace('_','-'),type=Path)
    q=p.parse_args()
    if not q.baseline and not all(getattr(q,k) for k in ('expected_water','wall','plan','audit','report')):p.error('require a baseline or all verification files')
    main(q)
