#!/usr/bin/env python3
"""Independently audit the mechanical gate against the original Anvil files."""
import collections, functools, json, re, sys
from pathlib import Path
root=Path(sys.argv[1]); e=root/'evidence'
m=re.search(r'VERIFIED .* floor Y=(\d+), changed=(\d+), Create Deco=(\d+)',(e/'mechanical-east-gate-proof.txt').read_text())
assert m,m
y,total,deco=map(int,m.groups())
sys.path.insert(0,sys.argv[2])
from read_saved_block import read_chunk
@functools.lru_cache(None)
def chunk(cx,cz):
    return {s['Y']:s for s in read_chunk(root/'saves/Qicheng/region',cx,cz)['sections']}
def block(x,y,z):
    s=chunk(x//16,z//16).get(y//16,{}).get('block_states')
    if not s:return 'minecraft:air'
    p=s['palette']
    if len(p)==1:return p[0]['Name']
    bits=max(4,(len(p)-1).bit_length())
    w,o=divmod((y&15)*256+(z&15)*16+(x&15),64//bits)
    return p[(s['data'][w]>>(o*bits))&((1<<bits)-1)]['Name']
cnt=collections.Counter(); mismatches=[]
for line in (e/'mechanical-east-gate-changes.tsv').read_text().splitlines()[1:]:
    xs,ys,zs,_,new=line.split('\t')
    x,yy,z=map(int,(xs,ys,zs))
    expected=re.search(r'Block\{([^}]+)\}',new).group(1)
    observed=block(x,yy,z)
    cnt[observed]+=1
    if expected!=observed:mismatches.append((x,yy,z,expected,observed))
assert not mismatches,mismatches[:20]
assert sum(cnt.values())==total and sum(n for b,n in cnt.items() if b.startswith('createdeco:'))==deco,(cnt,total,deco)
gate_ok=all(block(x,y+k,z)=='minecraft:air' for x in range(-8688,-8671) for z in range(12596,12605) for k in range(1,9))
assert gate_ok
o={'status':'saved original Qicheng Anvil verified','gate_center_xz':[-8680,12600],'floor_y':y,'gate_clear_width':9,'gate_clear_height':8,'built_facade_span':30,'changes':total,'create_deco_blocks':deco,'palettes':dict(cnt)}
(e/'mechanical-east-gate-anvil-verified.json').write_text(json.dumps(o,indent=2)+'\n')
print(json.dumps(o))
