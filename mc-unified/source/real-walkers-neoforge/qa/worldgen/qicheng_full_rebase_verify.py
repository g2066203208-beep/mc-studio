"""Closed-save verification of rebuilt terrace caps, bearing, and preserved water/wall."""
from collections import Counter,defaultdict
from pathlib import Path
import gzip,hashlib,json,struct,sys,zlib
from qicheng_west_surface_water import R, readbits
from qicheng_wall_verify_saved import verify as verify_wall
from qicheng_closed_city_outline import inside
from qicheng_city_foundations import RING,X0,Z0,WIDTH,DEPTH
import qicheng_west_contour as terrain

game=Path(sys.argv[1]);region=game/'saves/Qicheng/region'
planned={(x,z):(a,b,s) for x,z,a,b,s in (map(int,l.split())
    for l in (game/'qicheng-full-rebase.tsv').read_text().splitlines())}
by_chunk=defaultdict(list);seen=set(); counts=Counter();notes=[]
for line in (game/'qicheng-full-rebase-physical.tsv').read_text().splitlines():
    x,z,a,b,status,n,style=line.split();x,z,a,b,n,style=map(int,(x,z,a,b,n,style))
    assert (x,z) not in seen and planned[x,z]==(a,b,style)
    seen.add((x,z));counts[status]+=1
    if status=='verified':
        by_chunk[x//16,z//16].append((x,z,b,style))
        counts['physical_block_edits']+=n
    elif len(notes)<40:notes.append((x,z,status))
assert len(seen)==len(planned)
problems=[];levels=Counter();old=set()
for fn in ('qicheng-streets-physical.tsv','qicheng-streets-repair-physical.tsv','qicheng-streets-district-physical.tsv'):
    for l in (game/fn).read_text().splitlines():
        x,z,a,b,status,n,k=l.split()
        if status=='verified' and k!='7':old.add((int(x),int(z)))
for (cx,cz),rows in by_chunk.items():
    rf=region/f'r.{cx//32}.{cz//32}.mca'
    with rf.open('rb') as f:
        f.seek(4*((cz%32)*32+cx%32));offset=struct.unpack('>I',f.read(4))[0]>>8
        assert offset
        f.seek(offset*4096);n,mode=struct.unpack('>IB',f.read(5));raw=f.read(n-1)
    r=R({1:gzip.decompress,2:zlib.decompress,3:lambda x:x}[mode](raw))
    r.n('B');r.s();data=r.val(10)
    assert data['Status'] in ('full','minecraft:full')
    sections={s['Y']:s['block_states'] for s in data['sections'] if 'block_states' in s}
    def block(x,y,z):
        sec=sections.get(y//16)
        if sec is None:return 'minecraft:air'
        palette=sec['palette']
        idx=0 if len(palette)==1 else readbits(sec['data'],(y%16)*256+(z%16)*16+x%16,max(4,(len(palette)-1).bit_length()))
        return palette[idx]['Name']
    air={'minecraft:air','minecraft:cave_air','minecraft:void_air'}
    for x,z,y,style in rows:
        expected='minecraft:polished_tuff' if style==1 else 'minecraft:tuff_bricks'
        if not (block(x,y,z)==expected and block(x,y-1,z) not in air and all(block(x,y+i,z) in air for i in (1,2))):
            problems.append((x,z,y,block(x,y,z),block(x,y-1,z),block(x,y+1,z)))
        else:levels[y]+=1; counts['verified_replaced_earlier_street_or_floor']+=(x,z) in old
terrain.X0,terrain.X1,terrain.Z0,terrain.Z1=X0,X0+WIDTH-1,Z0,Z0+DEPTH-1
_,wet,_,_=terrain.scan(region)
water='\n'.join(f'{x},{z},{h}' for (x,z),h in sorted(wet.items()) if inside((x+.5,z+.5),RING))
unchanged=hashlib.sha256(water.encode()).hexdigest()==(game/'evidence/city-foundations-protected-water-before.sha256').read_text().strip()
wall=verify_wall(region,game/'qicheng-wall-course.tsv',Path('/dev/null/nonexistent'))
result=dict(complete_manifest_rows=len(seen),surface_counts=dict(counts),verified_surface_levels=dict(sorted(levels.items())),
            verified_chunks=len(by_chunk),untouched_water=unchanged,wall=wall,
            mismatches=len(problems),exceptions=notes,first_errors=problems[:20])
(game/'evidence/qicheng-full-rebase-verified.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result))
assert not problems and unchanged
