#!/usr/bin/env python3
"""Native NBT renovation: 16x16 residence, coherent 2-wide stair and coordinated Yuushya finishes.
All state templates originate from the source palette. No block entity may be overwritten.
"""
from pathlib import Path
from collections import Counter
import copy, hashlib, json
import nbtlib
from nbtlib import Compound, List, Int
root=Path('projects/aerogarage-townscape')
src=root/'pack/data/aerogarage/structure/townscape_20261206.nbt'
assert hashlib.sha256(src.read_bytes()).hexdigest()=='d131e555116e685b194c2aed8c2bcf9a16e78b730dffe6a7dc5f49866226ab09'
n=nbtlib.load(src);assert list(map(int,n['size']))==[32,16,16]
palette=n['palette'];air={'minecraft:air','minecraft:cave_air','minecraft:void_air'}
def p(b):return tuple(map(int,b['pos']))
def bid(i):return str(palette[i]['Name'])
def idx(id,**props):
 matches=[i for i,s in enumerate(palette) if str(s['Name'])==id and all(str(s.get('Properties',{}).get(k))==v for k,v in props.items())]
 assert matches,(id,props);return matches[0]
original={p(b):copy.deepcopy(b) for b in n['blocks'] if p(b)[0]<16}
assert len(original)==4096
blocks=copy.deepcopy(original);changes={}
def setb(x,y,z,i):
 q=(x,y,z);assert all(0<=v<16 for v in q),q
 old=blocks[q]
 assert 'nbt' not in old or int(old['state'])==i,('protected block entity',q,bid(int(old['state'])))
 if int(old['state'])==i:return
 old['state']=Int(i);changes[q]=i
def at(x,y,z):return int(blocks[x,y,z]['state'])
a=idx('minecraft:air');tile=idx('yuushya:smooth_stonetile')
wall=idx('yuushya:white_worn_concrete',facing='north')
accent=idx('yuushya:light_gray_worn_concrete',facing='north')
dark=idx('yuushya:embbed_stone_bricks')
cap=idx('yuushya:slab_pale_bricks_1',type='top')
stair=idx('yuushya:stairs_smooth_dark_stonetile',facing='south',half='bottom',shape='straight',waterlogged='false')
rail=idx('yuushya:stone_fence',facing='east',pos='none',waterlogged='false')
pane=idx('minecraft:glass_pane')
# Original stair only: x11..15, z0..4. Keep the room wall at z6 and original gallery at z5.
for x in range(11,16):
 for z in range(5):
  for y in range(1,8):
   if 'nbt' not in blocks[x,y,z]:setb(x,y,z,a)
# Straight stair runs south from front path z0, steps z1..4, landing z5.
for x in (13,14):
 for z in range(1,5):
  for y in range(1,z):setb(x,y,z,tile)
  setb(x,z,z,stair)
  for y in (z+1,z+2):setb(x,y,z,a)
 setb(x,4,5,tile)
 for y in (5,6,7):setb(x,y,5,a)
# Side stringer walls, matched rail and narrow pillars within plot boundary.
for x in (12,15):
 for z in range(1,5):
  for y in range(1,z+1):setb(x,y,z,accent if y==z else dark)
  setb(x,z+1,z,rail)
# Upper landing joins existing gallery at x12,z5.
for x in (11,12):
 setb(x,4,5,tile)
 for y in (5,6,7):setb(x,y,5,a)
# Clear street approach; coordinate ground material rather than patchwork.
for x in range(12,16):
 for z in range(5):
  setb(x,0,z,tile if x in (13,14) else dark)
# Repair roof lip on the right above the stair; match original Yuushya top-slab trim.
for x in range(12,16):
 for z in (3,4):
  if bid(at(x,8,z)) in AIR or bid(at(x,8,z)) in ('yuushya:slab_pale_bricks_1','minecraft:smooth_stone','yuushya:smooth_stonetile'):setb(x,8,z,cap)
# Restrained architectural accents on existing facade wall cells only; do not close doors/windows.
full={'yuushya:white_worn_concrete','yuushya:white_concrete_top','yuushya:light_gray_worn_concrete','minecraft:smooth_stone','yuushya:smooth_stonetile'}
for z in (6,13):
 for x in (2,7,12):
  for y in (1,2,3,5,6,7):
   if bid(at(x,y,z)) in full:setb(x,y,z,accent)
 for x in range(2,13):
  for y in (4,8):
   if bid(at(x,y,z)) in full:setb(x,y,z,tile)
# Roof parapet: existing full stone rim remains, capped at its unoccupied top.
for x in range(2,13):
 for z in range(6,14):
  if x not in (2,12) and z not in (6,13):continue
  if bid(at(x,9,z))=='yuushya:embbed_stone_bricks' and bid(at(x,10,z)) in AIR:setb(x,10,z,cap)
# Keep all furniture, beds, utility block entities and original room layouts outside edit envelope.
for q,b in original.items():
 if 'nbt' in b:assert blocks[q]==b,('block entity changed',q)
assert sum('nbt'in b for b in blocks.values())==15
assert all(bid(at(x,0,z)) not in AIR for x in range(16) for z in range(16))
for x in (13,14):
 for z in range(1,5):
  assert at(x,z,z)==stair and all(bid(at(x,y,z)) in AIR for y in (z+1,z+2))
 assert bid(at(x,4,5)) not in AIR and all(bid(at(x,y,5)) in AIR for y in (5,6,7))
assert all(bid(at(x,4,5)) not in AIR and bid(at(x,5,5)) in AIR for x in (11,12,13,14))
# Preserve all source metadata and typed palette. Verify on re-read.
n['size']=List[Int]([16,16,16]);n['blocks']=List[Compound]([blocks[q] for q in original])
out=Path('projects/minecraft-buildings/library');out.mkdir(parents=True,exist_ok=True)
file=out/'aerogarage_residence_v2.nbt';n.save(file,gzipped=True)
(out/'aerogarage_residence_v2.json').write_text(json.dumps({'name':'方块小镇 · 独立老公寓','tag':'住宅 · 1区块'},ensure_ascii=False))
v=nbtlib.load(file);assert list(map(int,v['size']))==[16,16,16] and v['blocks']==n['blocks']
report={'source_sha256':hashlib.sha256(src.read_bytes()).hexdigest(),'size':[16,16,16],'ground':256,'non_air':sum(bid(int(b['state'])) not in AIR for b in blocks.values()),'block_entities':15,'modified_positions':len(changes),'stair':{'width':2,'rise':4,'direction':'south','entry':[13,0,0],'landing':[13,4,5],'head_clearance_blocks':2},'materials':dict(Counter(bid(i) for i in changes.values())),'sha256':hashlib.sha256(file.read_bytes()).hexdigest(),'limitations':['Geometry and typed NBT validation only; real player collision and mod neighbor updates require native Minecraft testing.','The apartment is a private construction draft, not a public gallery listing.']}
evidence=Path('showroom-qa/residence');evidence.mkdir(parents=True,exist_ok=True)
(evidence/'renovation-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
print('RESIDENCE_RENOVATION',json.dumps(report,ensure_ascii=False))
