#!/usr/bin/env python3
"""Bound the surveyed mountain shoulder and valley works as one chunk-aligned territory."""
from collections import Counter, deque
from pathlib import Path
import argparse, json

# Survey-guided shoulder and valley breakpoints. Northern tip is the first massif,
# not the higher beyond-saddle mountains along the cable-car route.
POLY = [
 (-8752,7584),(-8608,7552),(-8480,7592),(-8384,7696),(-8320,7808),
 (-8304,7944),(-8240,8072),(-8288,8232),(-8256,8400),(-8310,8552),
 (-8320,8704),(-8400,8880),(-8448,9008),(-8528,9056),(-8688,9056),
 (-8776,9024),(-8832,8936),(-8880,8816),(-8848,8656),(-8960,8496),
 (-9032,8320),(-9056,8048),(-9016,7880),(-8960,7728),(-8848,7624)
]
def in_poly(x,z):
    value=False
    for (a,b),(c,d) in zip(POLY,POLY[1:]+POLY[:1]):
        if (b>z)!=(d>z) and x < a+(c-a)*(z-b)/(d-b):
            value=not value
    return value

N=((-1,0),(1,0),(0,-1),(0,1))
def neighbors(k):
    x,z=k
    return {(x+i,z+j) for i,j in N}
def flood(seeds, allowed):
    seen=set(seeds); todo=deque(seen)
    while todo:
        for n in neighbors(todo.popleft()) & allowed - seen:
            seen.add(n); todo.append(n)
    return seen

def decode(lines):
    rows={}
    for line in lines:
        if not line.strip():continue
        x,z,a,b=map(int,line.split()[:4])
        assert all(t%16==0 for t in (x,z,a,b)) and abs(x-a)+abs(z-b)==16
        if x==a:rows.setdefault(min(z,b)//16,[]).append(x//16)
    area=set()
    for z,xs in rows.items():
        xs.sort();assert len(xs)%2==0
        for a,b in zip(xs[::2],xs[1::2]):area.update((x,z) for x in range(a,b))
    return area

def build(data):
    loX=min(x for x,z in POLY)//16-1; hiX=max(x for x,z in POLY)//16+1
    loZ=min(z for x,z in POLY)//16-1; hiZ=max(z for x,z in POLY)//16+1
    square={(x,z) for x in range(loX,hiX+1) for z in range(loZ,hiZ+1)}
    land={k for k in square if in_poly(k[0]*16+8,k[1]*16+8)}
    keys={'city':(-8608,8864),'north_ridge':(-8576,7808),'dwarf_station':(-8564,8880),
          'cable_A':(-8564,8854),'cable_B':(-8564,8764),'mine_north':(-8608,8733),'mine_south':(-8608,8995)}
    key=lambda x,z:(x//16,z//16)
    assert all(key(*v) in land for v in keys.values())
    for x in range(-8746,-8469,8):
        for z in range(8733,8996,8):
            if ((x+8608)/138)**2+((z-8864)/131)**2<=1:
                assert key(x,z) in land
    assert flood({key(*keys['city'])},land)==land, 'disconnected territory'
    out=square-land
    outside=flood({k for k in out if k[0] in (loX,hiX) or k[1] in (loZ,hiZ)},out)
    assert out==outside, 'unintentional holes'
    for a in ('mechanical-territory.edges','village-territory.edges'):
        assert not (land & decode((data/a).read_text().splitlines())), f'overlap with {a}'
    edges=set()
    for x,z in land:
        for nx,nz,e in ((x-1,z,(x,z,x,z+1)),(x+1,z,(x+1,z,x+1,z+1)),(x,z-1,(x,z,x+1,z)),(x,z+1,(x,z+1,x+1,z+1))):
            if (nx,nz) not in land:edges.add(tuple(t*16 for t in e))
    degree=Counter((x,z) for a,b,c,d in edges for x,z in ((a,b),(c,d)))
    assert set(degree.values())=={2}, 'ambiguous corner or open ring'
    anchor=min(degree); connected={anchor}; seg=deque([anchor]); adj={}
    for a,b,c,d in edges:
        adj.setdefault((a,b),set()).add((c,d));adj.setdefault((c,d),set()).add((a,b))
    while seg:
        for v in adj[seg.popleft()]-connected:
            connected.add(v);seg.append(v)
    assert connected==set(degree), 'not a single loop'
    lines=[f'{a} {b} {c} {d} ffffff ffffff faction_dwarf_anvil faction_dwarf_anvil' for a,b,c,d in sorted(edges)]
    assert decode(lines)==land
    return lines,{'chunks':len(land),'edges':len(edges),'closed_loops':1,'blocks_per_edge':16,'anchored_works':keys,
                  'overlaps':0,'scope':'survey-guided mountain and valley, not later cable peaks'}
def main():
    a=argparse.ArgumentParser();a.add_argument('world_data',type=Path);a.add_argument('out',type=Path);args=a.parse_args()
    lines,stats=build(args.world_data);args.out.write_text('\n'.join(lines)+'\n')
    print(json.dumps(stats,ensure_ascii=False))
if __name__=='__main__':main()
