"""Audit saved gate approaches from existing NeoForge Anvil terrain, with no writes to save."""
import csv, sys
from functools import lru_cache
from pathlib import Path
w=Path(sys.argv[1]);sys.path.insert(0,sys.argv[2])
from read_saved_block import read_chunk
@lru_cache(None)
def ch(cx,cz):
    p=read_chunk(w/'saves/Qicheng/region',cx,cz)
    if p.get('Status')!='minecraft:full':raise ValueError('chunk is not complete')
    return p
def value(c,key,x,z):
    m=c['Heightmaps'][key]; idx=(z%16)*16+x%16
    # JJ Qicheng height maps use 12-bit words, five cells per 64-bit long.
    if len(m)!=52:raise ValueError('not a JJ Qicheng 12-bit heightmap')
    i,o=divmod(idx,5)
    return c['yPos']*16+((m[i]>>(o*12))&0xfff)-1
with (w/'evidence/intercity-saved-gate-aprons.csv').open('w',newline='') as f:
    sheet=csv.writer(f)
    sheet.writerow(('x','z','solidFloorY','noLeavesTopY','worldSurfaceY'))
    for x1,z1,x2,z2 in ((-4128,12448,-4048,12536),(-8712,12472,-8624,12628)):
        for x in range(x1,x2+1,4):
            for z in range(z1,z2+1,4):
                c=ch(x//16,z//16)
                sheet.writerow((x,z,*(value(c,k,x,z) for k in ('OCEAN_FLOOR','MOTION_BLOCKING_NO_LEAVES','WORLD_SURFACE'))))
