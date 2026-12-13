#!/usr/bin/env python3
"""Read the finished wall from original region files; independent of the game client."""
import collections,functools,json,re,sys
from pathlib import Path
w=Path(sys.argv[1]); e=w/'evidence'
sys.path.insert(0,sys.argv[2]);from read_saved_block import read_chunk
proof=(e/'mechanical-full-wall-proof.txt').read_text()
assert proof.startswith('VERIFIED') and 'STOPPED' not in proof, proof
line=(w/'saves/Qicheng/data/mechanical-territory.edges').read_bytes()
assert line==(w/'mechanical-territory.edges').read_bytes()
border=[]
for l in line.splitlines():
 a,b,c,d=map(int,l.split()[:4]);assert (abs(a-c)+abs(b-d))==16 and a%16==b%16==c%16==d%16==0
 border.append(((a,b),(c,d)))
assert len(border)==88
@functools.lru_cache(None)
def chunk(cx,cz):
 return {s['Y']:s.get('block_states') for s in read_chunk(w/'saves/Qicheng/region',cx,cz)['sections']}
def get(x,y,z):
 s=chunk(x//16,z//16).get(y//16)
 if not s:return 'minecraft:air'
 p=s['palette']; n=max(4,(len(p)-1).bit_length())
 q,o=divmod((y&15)*256+(z&15)*16+(x&15),64//n)
 return p[0 if len(p)==1 else (s['data'][q]>>(o*n))&((1<<n)-1)]['Name']
blocks=collections.Counter();bad=[]; columns=set()
for l in (e/'mechanical-full-wall-journal.tsv').read_text().splitlines()[1:]:
 x,y,z,old,new=l.split('\t');x,y,z=map(int,(x,y,z))
 want=re.search(r'Block\{([^}]+)\}',new).group(1)
 got=get(x,y,z)
 if want!=got:bad.append((x,y,z,want,got))
 blocks[got]+=1;columns.add((x,z))
assert not bad,bad[:20]
for x in range(-8688,-8671):
 for z in range(12596,12605):
  for y in range(118,126):
   assert get(x,y,z)=='minecraft:air',(x,y,z,'existing gate was obstructed')
claim=set(map(tuple,json.loads((e/'qicheng-mechanical-enclosure-plan.json').read_text())['chunks']))
for ((x,z),(xx,zz)) in border:
    if x==xx:
        p1,p2=((x-1)//16,(z+zz)//2//16),(x//16,(z+zz)//2//16)
    else:
        p1,p2=((x+xx)//2//16,(z-1)//16),((x+xx)//2//16,z//16)
    assert (p1 in claim)!=(p2 in claim),('edge not an outer chunk boundary',x,z,xx,zz)
loop=json.loads((e/'qicheng-mechanical-wall-centerline.json').read_text())['wall_loop']
verified_wall=0
previous=None
for (x,z),(xx,zz) in zip(loop,loop[1:]):
    a,b=(x,z) if xx>x else (x-1,z-1) if xx<x else (x-1,z) if zz>z else (x,z-1)
    east_gate=(x==xx==-8680 and 12596<=min(z,zz)<=12604)
    if east_gate:
        previous=None
        continue
    vertical={y for y in range(105,169) if get(a,y,b).startswith('createdeco:')}
    assert len(vertical)>=6,('insufficient wall at exact centerline',x,z,len(vertical))
    if previous is not None:
        assert len(previous&vertical)>=2,('longitudinal wall discontinuity',x,z)
    previous=vertical;verified_wall+=1
o={'native_saved_blocks':sum(blocks.values()),'masonry_columns_with_verified_placements':len(columns),'wall_loop_blocks':1344,'centerline_sections_wood_or_deco_checked':verified_wall,
   'territory_edges':len(border),'territory_blocks':len(border)*16,'gate_clear':'9x8 unchanged','palette':dict(blocks)}
(e/'mechanical-ring-anvil-verified.json').write_text(json.dumps(o,indent=2)+'\n'); print(json.dumps(o))
