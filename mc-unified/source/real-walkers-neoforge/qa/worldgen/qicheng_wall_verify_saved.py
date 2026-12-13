"""Confirm the entire wall ring in the saved Anvil data and audit the live walking trace."""
import argparse,csv,gzip,math,struct,zlib,json
from collections import defaultdict
from pathlib import Path
from qicheng_west_surface_water import R,readbits

def verify(region,manifest,walk):
    chunks=defaultdict(list)
    for line in manifest.read_text().splitlines():
        x,z,depth,y,pier,crest=map(int,line.split())
        chunks[x//16,z//16].append((x,z,depth,pier,crest))
    counts=defaultdict(int)
    if not all(len(group)>0 for group in chunks.values()):raise ValueError('empty wall chunk')
    for (cx,cz),cells in chunks.items():
      f=region/f'r.{cx//32}.{cz//32}.mca'
      with f.open('rb') as fp:
        fp.seek(4*((cz%32)*32+cx%32));off=struct.unpack('>I',fp.read(4))[0]>>8
        if not off:raise ValueError('absent chunk')
        fp.seek(off*4096);size,mode=struct.unpack('>IB',fp.read(5));raw=fp.read(size-1)
      r=R({1:gzip.decompress,2:zlib.decompress,3:lambda b:b}[mode](raw))
      if r.n('B')!=10:raise ValueError('bad NBT')
      r.s();c=r.val(10)
      if c.get('Status') not in ('full','minecraft:full'):raise ValueError('incomplete saved chunk')
      sec={s['Y']:s.get('block_states') for s in c['sections']}
      def block(x,y,z):
        p=sec.get(y//16)
        if not p:return 'minecraft:air'
        pal=p['palette'];idx=0 if len(pal)==1 else readbits(p['data'],(y%16)*256+(z%16)*16+x%16,max(4,(len(pal)-1).bit_length()))
        return pal[idx]['Name']
      for x,z,d,pier,crest in cells:
        if block(x,116,z)!='minecraft:stone_bricks':raise ValueError(f'missing gallery at {x,z}')
        counts['wall_floor_columns']+=1
        if d==1:
            for y in range(117,120 if crest else 119):
                if block(x,y,z)!='minecraft:stone_bricks':raise ValueError(f'missing outer guard {x,y,z}')
            counts['outer_wall_columns']+=1
        elif d==6:
            if block(x,117,z)!='minecraft:stone_bricks':raise ValueError(f'missing inner guard {x,z}')
            counts['inner_guard_columns']+=1
        else:
            if any(block(x,y,z) not in ('minecraft:air','minecraft:cave_air') for y in (117,118)):
                raise ValueError(f'heads obstructed at {x,z}')
            counts['walk_clear_columns']+=1
    assert counts['wall_floor_columns']==7344
    if not walk.is_file():return dict(counts,lap_trace=False)
    with walk.open() as f:a=list(csv.DictReader(f))
    pts=[(float(p['x']),float(p['y']),float(p['z'])) for p in a]
    if not a:return dict(counts,lap_trace=False)
    ticks=[int(p['tick']) for p in a]
    ground=sum(p['grounded']=='true' for p in a)
    n=max(int(p['corner']) for p in a)
    span=math.dist(pts[0],pts[-1])
    return dict(counts,lap_trace=True,samples=len(a),groundedSamples=ground,lastRecordedGate=n,
        sampledDistance=round(sum(math.dist(p,q) for p,q in zip(pts,pts[1:])),2),
        maximumSampleGapTicks=max(b-a for a,b in zip(ticks,ticks[1:])) if len(ticks)>1 else 0,
        closureError=round(span,3),feetHeights=sorted({p[1] for p in pts}))

if __name__=='__main__':
    p=argparse.ArgumentParser()
    for n in ('region','manifest','walk','out'):p.add_argument(n,type=Path)
    a=p.parse_args();d=verify(a.region,a.manifest,a.walk);a.out.write_text(json.dumps(d,indent=2)+'\n');print(d)
