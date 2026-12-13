"""Emit the village's exact exposed chunk edges and an original 64px emerald tile."""
import json
from pathlib import Path
from PIL import Image,ImageDraw
import sys

run,resources=map(Path,sys.argv[1:3])
plan=json.loads(Path(__file__).with_name('qicheng-village-outline.json').read_text())
poly=[tuple(v) for v in plan['outline']]
assert poly[0]==poly[-1] and all(x%16==z%16==0 for x,z in poly)
assert all(x1==x2 or z1==z2 for (x1,z1),(x2,z2) in zip(poly,poly[1:]))
def inside(x,z):
    return sum((z1>z)!=(z2>z) and x<x1 for (x1,z1),(x2,z2) in zip(poly,poly[1:]))%2
occupied={(x,z) for x in range(min(x for x,_ in poly),max(x for x,_ in poly),16)
                for z in range(min(z for _,z in poly),max(z for _,z in poly),16) if inside(x+8,z+8)}
assert len(occupied)==plan['enclosedChunks']==357
edges=set()
for x,z in occupied:
    for neighbor,a,b in [
        ((x-16,z),(x,z),(x,z+16)),((x+16,z),(x+16,z),(x+16,z+16)),
        ((x,z-16),(x,z),(x+16,z)),((x,z+16),(x,z+16),(x+16,z+16))
    ]:
        if neighbor not in occupied: edges.add((a,b))
assert len(edges)*16==plan['nominalPerimeterBlocks']==1248
assert all(sum(v in e for e in edges)==2 for e in edges for v in e)
def emit(p,text):
    tmp=p.with_suffix(p.suffix+'.new')
    tmp.write_text(text,encoding='utf-8')
    tmp.replace(p)
emit(run/'saves/Qicheng/data/village-territory.edges',''.join(
    f'{x} {z} {u} {v} 45f88b 45f88b faction_village_emerald faction_village_emerald\n'
    for (x,z),(u,v) in sorted(edges)))

im=Image.new('RGBA',(64,64),(0,0,0,0)); d=ImageDraw.Draw(im)
def poly_alpha(points,a,value=255): d.polygon(points,fill=(value,value,value,a))
# Octagonal Minecraft-style cut gem: stepped outer silhouette and distinct facets.
rim=[(25,12),(38,12),(46,20),(46,42),(38,51),(25,51),(17,42),(17,20)]
poly_alpha(rim,225,105)
poly_alpha([(25,14),(38,14),(44,21),(38,25),(26,25),(19,21)],250)
poly_alpha([(19,22),(26,26),(26,39),(20,44),(18,41),(18,23)],205,225)
poly_alpha([(44,22),(45,23),(45,41),(42,44),(37,39),(37,26)],210,167)
poly_alpha([(27,25),(36,25),(39,29),(39,36),(35,40),(28,40),(24,36),(24,29)],185,233)
poly_alpha([(20,43),(26,39),(37,39),(43,43),(37,49),(25,49)],220,156)
d.line((26,24,36,24),fill=(255,255,255,235),width=1)
d.line((25,27,25,35),fill=(255,255,255,220),width=1)
for xoff in (0,32):
    for y in (6,57):
        d.line((xoff,y,xoff+31,y),fill=(210,240,225,80),width=1)
        poly_alpha([(xoff+8,y-2),(xoff+10,y),(xoff+8,y+2),(xoff+6,y)],175)
for x in (5,58):
    poly_alpha([(x,27),(x+2,31),(x,35),(x-2,31)],120,240)
im.save(resources/'assets/realwalkers/textures/boundary/faction_village_emerald.png')
print(f'{len(occupied)} chunks; {len(edges)} external edges; {len(edges)*16} blocks, separate emerald motif')
