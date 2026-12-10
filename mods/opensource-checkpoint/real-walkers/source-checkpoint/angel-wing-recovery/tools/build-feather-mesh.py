#!/usr/bin/env python3
"""Author contiguous 1/16-grid feather silhouettes in the Real Walkers wing format."""
import gzip, struct, sys
from pathlib import Path

# (leading edge, trailing edge) by span, right wing mirrored for the left.
# The broad middle feathers overlap; only the trailing margin has notches.
PROFILES = (
    ((2,-4),(3,-6),(4,-7),(5,-9),(6,-10),(6,-12),(7,-13),(7,-14),
     (8,-12),(8,-13),(8,-14),(8,-15),(7,-13),(7,-14),(7,-15),(6,-13),
     (6,-12),(5,-13),(4,-11),(4,-10),(3,-9),(2,-7),(1,-5),(0,-3)),
    ((3,-4),(5,-4),(6,-4),(7,-5),(8,-5),(9,-6),(10,-5),(10,-6),
     (11,-7),(12,-7),(12,-6),(13,-6),(13,-5),(13,-4),(12,-3),(12,-2),
     (11,-1),(10,0),(9,1),(7,2),(6,3)),
    ((2,-4),(2,-6),(1,-8),(1,-9),(0,-10),(0,-11),(-1,-12),
     (-1,-11),(-2,-12),(-2,-13),(-3,-12),(-3,-13),(-4,-12),(-5,-11),(-6,-9)),
)
# Ranks retain their original asymmetric acquisition order.
ROOTS = ((-3,22,-5),(3,22,-5),(3,25,-8),(-3,25,-8),(-3,17,-11),(3,17,-11))
DIRS = ((1,0,0),(0,1,0),(0,0,1),(-1,0,0),(0,-1,0),(0,0,-1))
CORNERS = (((1,0,0),(1,1,0),(1,1,1),(1,0,1)),
           ((0,1,0),(0,1,1),(1,1,1),(1,1,0)),
           ((0,0,1),(1,0,1),(1,1,1),(0,1,1)),
           ((0,0,0),(0,0,1),(0,1,1),(0,1,0)),
           ((0,0,0),(1,0,0),(1,0,1),(0,0,1)),
           ((0,0,0),(0,1,0),(1,1,0),(1,0,0)))
PALETTE=((214,220,224),(229,232,230),(239,239,232),(246,246,239),(197,205,214))
def encode(wing):
    pair=wing//2
    side=-1 if ROOTS[wing][0]<0 else 1
    cells={}
    for u,(top,bottom) in enumerate(PROFILES[pair]):
        x=u if side>0 else -u-1
        base=-(u//7)
        for y in range(bottom,top+1):
            # Thick leading edge, one broad overlapping covert layer, narrow clean edge.
            cover=(top-y)*4 < (top-bottom)*2+(u//5)%2
            for z in range(base-(1 if cover else 0),base+2):
                tone=4 if z==base+1 else (3 if top-y<=1 else 2 if cover else 1 if y>bottom+1 else 0)
                cells[(x,y,z)] = tone
    seen={next(iter(cells))}
    todo=list(seen)
    for xyz in todo:
        for d in DIRS:
            q=tuple(a+b for a,b in zip(xyz,d))
            if q in cells and q not in seen:
                seen.add(q); todo.append(q)
    assert len(seen)==len(cells), 'every feather must connect to its wing'
    faces=[]
    for xyz,tone in cells.items():
        for d, corners in zip(DIRS,CORNERS):
            if tuple(a+b for a,b in zip(xyz,d)) in cells: continue
            r,g,b=PALETTE[tone]
            v=[(a+b)*16 for corner in corners for a,b in zip(xyz,corner)]
            faces.append(struct.pack('>Ibbb12h',0xff000000|(r<<16)|(g<<8)|b,*d,*v))
    identity=struct.pack('>H5f',1,0,0,0,0,1)
    return struct.pack('>bb3f',-1,wing,*(k/16 for k in ROOTS[wing]))+identity*2+struct.pack('>H',len(faces))+b''.join(faces)
Path(sys.argv[1]).write_bytes(gzip.compress(struct.pack('>IH',1398227253,6)+b''.join(map(encode,range(6))),mtime=0))
