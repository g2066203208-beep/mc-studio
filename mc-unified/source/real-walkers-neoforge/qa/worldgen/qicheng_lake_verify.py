"""Verify the completed lake has actual, connected source water and stays inside its bowl."""
from collections import defaultdict
import gzip,struct,zlib,sys,json
from pathlib import Path
from qicheng_west_surface_water import R,readbits
from qicheng_wall_verify_saved import verify as check_wall

root=Path(sys.argv[1]); region=root/'saves/Qicheng/region'; Y=84
target={tuple(map(int,l.split())) for l in (root/'qicheng-lake-actual-water.tsv').read_text().splitlines()}
expected={(a,b) for a,b,*_ in (map(int,l.split()) for l in (root/'qicheng-lake.tsv').read_text().splitlines())}
assert target<=expected and len(target)>=4700
data={}
def readchunk(cx,cz):
    if (cx,cz) in data:return data[cx,cz]
    with (region/f'r.{cx//32}.{cz//32}.mca').open('rb') as f:
        f.seek(4*((cz%32)*32+cx%32)); off=struct.unpack('>I',f.read(4))[0]>>8
        assert off
        f.seek(4096*off);n,mode=struct.unpack('>IB',f.read(5));raw=f.read(n-1)
    r=R({1:gzip.decompress,2:zlib.decompress,3:lambda b:b}[mode](raw));r.n('B');r.s();x=r.val(10)
    data[cx,cz]={s['Y']:s['block_states'] for s in x['sections'] if 'block_states' in s}
    return data[cx,cz]
def block(x,y,z):
    sec=readchunk(x//16,z//16).get(y//16)
    if not sec:return 'minecraft:air',{}
    pal=sec['palette'];i=0 if len(pal)==1 else readbits(sec['data'],(y%16)*256+(z%16)*16+x%16,max(4,(len(pal)-1).bit_length()))
    return pal[i]['Name'],pal[i].get('Properties',{})
bad=[];spill=[];actual=set()
for z in range(12264,12399):
    for x in range(-4228,-4131):
        states=[block(x,y,z) for y in (Y,Y+1)]
        name,props=states[0]
        if name=='minecraft:water':
            if props.get('level','0')=='0':actual.add((x,z))
            if (x,z) not in expected:spill.append((x,z,Y))
        if states[1][0]=='minecraft:water':spill.append((x,z,Y+1))
for x,z in sorted(target-actual):bad.append((x,z,block(x,Y,z)))
remaining=set(target&actual); basins=[]
while remaining:
    seed=remaining.pop();q=[seed]
    for x,z in q:
        for p in ((x+1,z),(x-1,z),(x,z+1),(x,z-1)):
            if p in remaining:remaining.remove(p);q.append(p)
    basins.append(len(q))
wall=check_wall(region,root/'qicheng-wall-course.tsv',Path('/dev/null/nonexistent'))
res=dict(real_source_surface_columns=len(target&actual),water_surfaceY=Y,
         largest_connected_surface=max(basins),component_sizes=sorted(basins,reverse=True)[:12],
         unexpected_water_at_lake_level_outside_approved_bowl=len(spill),mismatches=len(bad),
         first_spills=spill[:20],first_mismatches=bad[:20],unchanged_wall=wall)
(root/'evidence/qicheng-lake-verified.json').write_text(json.dumps(res,indent=2)+'\n')
print(json.dumps(res))
assert not bad and not spill and max(basins)>=.96*len(target)
