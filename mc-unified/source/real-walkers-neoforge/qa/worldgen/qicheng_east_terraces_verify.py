"""Audit newly graded field shelves from saved chunks, never writing chunk bytes."""
import argparse,gzip,json,struct,zlib
from collections import Counter,defaultdict
from pathlib import Path
from qicheng_west_surface_water import R,readbits

def audit(region,manifest):
    expected=defaultdict(list)
    for line in manifest.read_text().splitlines():
        x,z,old,y=map(int,line.split());expected[x//16,z//16].append((x,z,y))
    proven=Counter();mismatches=[]
    for (cx,cz),points in expected.items():
        f=region/f'r.{cx//32}.{cz//32}.mca'
        with f.open('rb') as file:
            file.seek(4*(32*(cz%32)+cx%32));pos=struct.unpack('>I',file.read(4))[0]>>8
            if not pos:raise ValueError('missing saved chunk')
            file.seek(pos*4096);n,k=struct.unpack('>IB',file.read(5));raw=file.read(n-1)
        b=R({1:gzip.decompress,2:zlib.decompress,3:lambda x:x}[k](raw));assert b.n('B')==10
        b.s();section={s['Y']:s.get('block_states') for s in b.val(10)['sections']}
        def block(x,y,z):
            s=section.get(y//16)
            if not s:return 'minecraft:air'
            p=s['palette']
            n=0 if len(p)==1 else readbits(s['data'],(y%16)*256+(z%16)*16+x%16,max(4,(len(p)-1).bit_length()))
            return p[n]['Name']
        for x,z,y in points:
            top=block(x,y,z);upper=block(x,y+1,z)
            if top not in ('minecraft:dirt','minecraft:grass_block') or upper not in ('minecraft:air','minecraft:cave_air'):
                mismatches.append([x,z,y,top,upper]);continue
            proven[y]+=1
    return {'completedColumnsByY':dict(proven),'mismatches':mismatches,
            'passed':proven=={91:1536,93:1536} and not mismatches}
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for n in ('region','manifest','out'):p.add_argument(n,type=Path)
    a=p.parse_args();d=audit(a.region,a.manifest);a.out.write_text(json.dumps(d,indent=2)+'\n');print({**d,'mismatches':d['mismatches'][:10]})
    if not d['passed']:raise SystemExit(1)
