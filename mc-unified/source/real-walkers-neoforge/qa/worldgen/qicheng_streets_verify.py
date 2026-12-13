"""Audit saved paved cross-sections, ramps, foundation bonds, and unchanged wall crest."""
from collections import Counter,defaultdict
import gzip,hashlib,json,struct,zlib,sys
from pathlib import Path
from qicheng_west_surface_water import R,readbits
from qicheng_wall_verify_saved import verify as verify_wall
from qicheng_city_foundations import X0,Z0,WIDTH,DEPTH,RING
from qicheng_closed_city_outline import inside
import qicheng_west_contour as terrain

root=Path(sys.argv[1]);anvil=root/'saves/Qicheng/region'
plan={(x,z):(h,y,k) for x,z,h,y,k in (map(int,a.split()) for a in (root/'qicheng-streets.tsv').read_text().splitlines())}
wall={}
for a in (root/'qicheng-wall-course.tsv').read_text().splitlines():
    x,z,d,h,p,c=map(int,a.split())
    if d==6:
        assert (x,z) not in plan
        wall[x,z]=(h,114,7)
plan.update(wall)
groups=defaultdict(list); rows=set(); counters=Counter(); skipped=[]; bad=[]; targets={}
for a in (root/'qicheng-streets-physical.tsv').read_text().splitlines():
    x,z,h,y,status,n,k=a.split();x,z,h,y,n,k=map(int,(x,z,h,y,n,k))
    assert (x,z) not in rows and plan[x,z]==(h,y,k)
    rows.add((x,z))
    if status!='verified':counters[status]+=1;skipped.append((x,z,k,status));continue
    groups[x//16,z//16].append((x,z,h,y,k,n))
    if k<7: targets[x,z]=y
assert len(plan)==len(rows)
stone={'minecraft:stone_bricks','minecraft:polished_andesite'}
ground={'minecraft:'+b for b in ('grass_block','dirt','coarse_dirt','stone','andesite','diorite','granite','tuff','calcite')}
air={'minecraft:air','minecraft:cave_air','minecraft:void_air'}
for (cx,cz),grp in groups.items():
    with (anvil/f'r.{cx//32}.{cz//32}.mca').open('rb') as f:
        f.seek(4*((cz%32)*32+cx%32))
        offset=struct.unpack('>I',f.read(4))[0]>>8
        assert offset
        f.seek(offset*4096);n,c=struct.unpack('>IB',f.read(5));raw=f.read(n-1)
    r=R({1:gzip.decompress,2:zlib.decompress,3:lambda b:b}[c](raw));r.n('B');r.s();data=r.val(10)
    sections={p['Y']:p['block_states'] for p in data['sections'] if 'block_states' in p}
    def block(x,y,z):
        s=sections.get(y//16)
        if s is None:return 'minecraft:air'
        pal=s['palette']; i=0 if len(pal)==1 else readbits(s['data'],(y%16)*256+(z%16)*16+x%16,max(4,(len(pal)-1).bit_length()))
        return pal[i]['Name']
    for x,z,h,y,k,n in grp:
        counters['blocks_written']+=n
        if k==7:
            counters['foundation_columns']+=1
            lo=115
            while lo>=h-3 and block(x,lo,z) in stone:lo-=1
            if lo< h-3 or block(x,lo,z) not in ground:bad.append((x,z,'footing discontinuity',lo));continue
            counters['foundation_edit_columns']+=n>0
            continue
        counters['road_columns' if k in (1,2,5,6) else 'floor_columns']+=1
        expected='minecraft:'+('polished_andesite' if k in (2,4,6) else 'stone_bricks' if k==3 else 'smooth_stone')
        if block(x,y,z)!=expected or block(x,y-1,z) in air or block(x,y+2,z) not in air:
            bad.append((x,z,'pavement',k,y,block(x,y,z))); continue
        if k in (5,6):
            if block(x,y+1,z)!='minecraft:polished_andesite_slab' or block(x,y+3,z) not in air:
                bad.append((x,z,'ramp',k,y))
            else:counters['ramps']+=1
        elif block(x,y+1,z) not in air:bad.append((x,z,'pavement obstruction',k,y))
basis=verify_wall(anvil,root/'qicheng-wall-course.tsv',Path('/dev/null/nonexistent'))
terrain.X0,terrain.X1,terrain.Z0,terrain.Z1=X0,X0+WIDTH-1,Z0,Z0+DEPTH-1
_,water,_,_=terrain.scan(anvil)
value='\n'.join(f'{x},{z},{h}' for (x,z),h in sorted(water.items()) if inside((x+.5,z+.5),RING))
water_unchanged=hashlib.sha256(value.encode()).hexdigest()==(root/'evidence/city-foundations-protected-water-before.sha256').read_text().strip()
p=json.loads((root/'evidence/qicheng-streets-whole-plan.json').read_text())
path_counts={}
for name,d in p['routes'].items():
    coverage=Counter(); prev=None
    for q,y in d['axis']:
        x,z=q
        if (x,z) in targets: coverage['checked_paving']+=1
        elif (x,z) not in plan:coverage['existing_or_outside_new_plan']+=1
        else:coverage['skipped']+=1
        if prev is not None and abs(y-prev)>1:coverage['height_gaps']+=1
        prev=y
    path_counts[name]=dict(coverage)
report={'counts':dict(counters),'water_unchanged':water_unchanged,'checked_wall':basis,'paths':path_counts,
        'unverified_examples':skipped[:60],'saved_mismatch_count':len(bad),'first_mismatches':bad[:20]}
(root/'evidence/qicheng-streets-saved-verification.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps(report))
assert not bad and water_unchanged
