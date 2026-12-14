"""Independent saved-world audit for the bounded Qicheng starter; never writes."""
import collections
import functools
import sys
from pathlib import Path
from read_saved_block import read_chunk

region = Path(sys.argv[1])

@functools.cache
def chunk(cx,cz):
    return {s['Y']: s.get('block_states') for s in read_chunk(region,cx,cz)['sections']}

def state(x,y,z):
    s=chunk(x//16,z//16).get(y//16)
    if s is None:
        return {'Name':'minecraft:air'}
    palette=s['palette']
    bits=max(4,(len(palette)-1).bit_length())
    q,r=divmod((y%16)*256+(z%16)*16+x%16,64//bits)
    return palette[0 if len(palette)==1 else (s['data'][q]>>(r*bits))&((1<<bits)-1)]

blocks=collections.Counter()
for x in range(-4224,-4192):
    for z in (12413,12419):
        assert state(x,98,z)['Name']=='minecraft:polished_tuff', (x,z,'support')
        rail=state(x,99,z)
        assert rail['Name']=='create:track' and rail['Properties']['shape']=='xo', (x,z,rail)
        blocks[z]+=1
    for z in range(12411,12422):
        for y in range(99,105):
            if y==99 and z in (12413,12419):
                continue
            assert state(x,y,z)['Name'] in ('minecraft:air','minecraft:cave_air'),(x,y,z,'clearance')
assert list(blocks.values())==[32,32]
print("SAVED RAIL PASS",dict(blocks),"shape=xo ground=unchanged width=6")
