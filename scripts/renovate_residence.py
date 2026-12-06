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
  if bid(at(x,8,z)) in air or bid(at(x,8,z)) in ('yuushya:slab_pale_bricks_1','minecraft:smooth_stone','yuushya:smooth_stonetile'):setb(x,8,z,cap)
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
  if bid(at(x,9,z))=='yuushya:embbed_stone_bricks' and bid(at(x,10,z)) in air:setb(x,10,z,cap)
# Route safety: close the exposed upper stair edge; protect the ladder exit.
# The two-wide stair and its entrance stay completely unobstructed.
setb(15,4,5,tile)
setb(15,5,5,rail)
setb(12,5,4,rail)
# Ensure the ladder has a continuous solid attachment surface (the old floor
# left an air block at x2,y4,z11). Do not replace any block entity.
for y in range(1,9):
 if bid(at(2,y,11)) in air:setb(2,y,11,tile)
# Small guarded roof ladder exit: the central climbing shaft stays open.
for z in (10,12):
 setb(1,8,z,tile)
 setb(1,9,z,rail)
# V3: rebuild public circulation, privacy, coherent facade and laundry court.
# The street is z=0. Use a transverse opening beneath the high end of the
# existing stair, not a tunnel beneath the first low tread.
for x in (12,13,14):
 for y in (1,2):setb(x,y,4,a)
for x in (13,14):
 for z in range(5,9):
  for y in (1,2):setb(x,y,z,a)
  setb(x,0,z,tile)
# Preserve solid stair underside above the two-block-high passage.
for x in (12,13,14):
 setb(x,0,4,tile)
# The north-facing toilet entrance opens from the public passage.
for y,half in ((1,'lower'),(2,'upper')):
 setb(13,y,9,idx('minecraft:spruce_door',half=half,facing='north',hinge='right',open='true'))
 setb(13,y,14,wall)
for y in (1,2,3):
 for z in range(9,14):setb(12,y,z,wall)
setb(14,3,14,wall)
# Relocate the decorative shower hook away from the central walking lane.
assert bid(at(13,2,10))=='minecraft:tripwire_hook'
setb(13,2,10,a)
setb(13,0,10,tile)
# Move the existing sign onto the north entrance wall; no new resource ID.
sign=at(14,3,15);assert bid(sign)=='yuushya:public_toilet_sign'
setb(14,3,15,a);setb(14,3,8,sign)
# Uniform full-block low parapet rather than isolated thin fence segments;
# keep the two stair arrivals open. Remove the leftover tall orphan pillar.
for x in range(2,13):
 setb(x,4,4,tile if x<12 else accent)
 setb(x,5,4,accent)
for y in (6,7):setb(2,y,4,a)
setb(2,5,5,accent)
setb(15,5,5,accent)
for x in (13,14):
 setb(x,4,6,tile)
 setb(x,5,6,accent)
# Sidewalls at the floor junction previously contained air behind exposed
# plank edges. Continuous matching facade band around the existing rooms.
for x in (2,12):
 for z in range(6,14):setb(x,4,z,accent)
for z in (6,13):
 for x in range(2,13):setb(x,4,z,accent)
# Align both clothesline supports with the actual hanging span. Preserve
# the original clothes/rod states at x3..10; no mixed, offset posts.
for x in (2,11):
 for y in (1,2,3):setb(x,y,15,accent)
# Group the useful laundry furniture in one corner; remove loose bucket.
washer=at(8,1,15);bin_state=at(10,1,15)
assert bid(washer)=='yuushya:washing_machine' and bid(bin_state)=='yuushya:recycle_bin_0'
setb(8,1,15,a);setb(9,1,15,washer)
setb(12,1,15,a)
for x in range(2,13):setb(x,0,15,tile)
# Use the actual locked Yuushya archive to discover a west-facing ladder
# variant. Only replace the vanilla climbable ladder if the resource also
# explicitly declares a climbable block tag; decoration alone is unsafe.
import io, urllib.request, zipfile
from nbtlib import String
ladder_id='minecraft:ladder'
ladder_check={'selected':ladder_id,'reason':'No verified climbable mod ladder variant'}
try:
 lock=json.loads(Path('viewer/aero-world/pack-lock.json').read_text())
 jar=next(e for e in lock['jars'] if 'yuushya' in e.get('mods',[]))
 with urllib.request.urlopen(urllib.request.Request(jar['url'],headers={'User-Agent':'MC-Studio-resource-audit/1.0'}),timeout=45) as res:raw=res.read()
 assert len(raw)==jar['size'] and hashlib.sha256(raw).hexdigest()==jar['sha256']
 with zipfile.ZipFile(io.BytesIO(raw)) as archive:
  names=archive.namelist()
  tags=set()
  for name in ('data/minecraft/tags/block/climbable.json','data/minecraft/tags/blocks/climbable.json'):
   if name in names:
    for item in json.loads(archive.read(name)).get('values',[]):
     tags.add(item if isinstance(item,str) else item['id'])
  candidates=[]
  for name in names:
   if not name.startswith('assets/yuushya/blockstates/') or not name.endswith('.json'):continue
   block='yuushya:'+name.removeprefix('assets/yuushya/blockstates/').removesuffix('.json')
   if block not in tags or block not in ('yuushya:iron_ladder','yuushya:ladder_gray_concrete','yuushya:ladder_light_gray_concrete'):continue
   for variant in json.loads(archive.read(name)).get('variants',{}):
    properties=dict(s.split('=',1) for s in variant.split(',') if '=' in s)
    if properties.get('facing')=='west' and properties.get('waterlogged','false')=='false':
     candidates.append((block,properties))
  ladder_check['available_ladder_ids']=[name.removeprefix('assets/yuushya/blockstates/').removesuffix('.json') for name in names if name.startswith('assets/yuushya/blockstates/') and 'ladder' in name and name.endswith('.json')]
  if candidates:
   ladder_id,properties=sorted(candidates,key=lambda v:(v[0]!='yuushya:iron_ladder',v[1].get('form','0')!='0',v[0]))[0]
   state=Compound({'Name':String(ladder_id),'Properties':Compound({k:String(v) for k,v in properties.items()})})
   if state not in palette:palette.append(state)
   for y in range(1,9):setb(1,y,11,palette.index(state))
   ladder_check.update(selected=ladder_id,reason='Locked JAR variant and explicit climbable tag verified',properties=properties)
except Exception as exc:
 # Do not publish a broken fake ladder just to match an aesthetic request.
 ladder_check['reason']='Mod ladder not verified: '+str(exc)
print('LADDER_AUDIT',json.dumps(ladder_check,ensure_ascii=False))

# Static full-height walking-cell reachability check. Conservative: furniture,
# closed doors, windows and railings are obstacles, not assumed passable.
from collections import deque
def props(x,y,z):return {str(k):str(v) for k,v in palette[at(x,y,z)].get('Properties',{}).items()}
def is_air(x,y,z):return bid(at(x,y,z)) in air
def passable(x,y,z):
 if not (0<=x<16 and 0<=y<16 and 0<=z<16):return False
 id=bid(at(x,y,z))
 return id in air or id in ('minecraft:ladder',ladder_id) or (id=='minecraft:spruce_door' and props(x,y,z).get('open')=='true') or id.startswith('yuushya:carpet_')
def floor(x,y,z):
 if y<0:return False
 id=bid(at(x,y,z))
 return id in {'minecraft:light_gray_concrete','minecraft:smooth_stone','minecraft:polished_andesite','minecraft:andesite','minecraft:cracked_stone_bricks','minecraft:stone_bricks','minecraft:exposed_copper_grate','yuushya:smooth_stonetile','yuushya:oak_framed_planks','yuushya:embbed_stone_bricks','yuushya:white_concrete_top','yuushya:white_worn_concrete','yuushya:light_gray_worn_concrete','createdeco:pearl_bricks','createdeco:cracked_pearl_bricks'} or ('slab_' in id and props(x,y,z).get('type') in ('top','double'))
def walkable(q):
 x,y,z=q
 return 0<=x<16 and 0<=z<16 and 1<=y<15 and floor(x,y-1,z) and passable(x,y,z) and passable(x,y+1,z)
def reach(start,public_only=False):
 assert walkable(start),('invalid start',start,bid(at(*start)))
 prev={start:None};q=deque([start])
 while q:
  x,y,z=q.popleft()
  for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
   k=(x+dx,y,z+dz)
   if public_only and 3<=k[0]<=11 and 6<=k[2]<=13:continue
   if k not in prev and walkable(k):prev[k]=(x,y,z);q.append(k)
 return prev
def route(prev,target,label):
 assert target in prev,('blocked route',label,target)
 result=[];q=target
 while q is not None:result.append(list(q));q=prev[q]
 return {'label':label,'cells':list(reversed(result)),'length':len(result)-1}
ground=reach((7,1,0));public=reach((7,1,0),public_only=True);upper=reach((13,5,5));roof=reach((2,9,11))
routes=[]
for label,target in [('一楼左户门口',(4,1,6)),('一楼左户室内',(4,1,7)),('一楼右户门口',(10,1,6)),('一楼右户室内',(10,1,7)),('左户后门',(6,1,13)),('右户后门',(8,1,13)),('后院',(7,1,14)),('屋顶检修梯入口',(1,1,11)),('主楼梯左入口',(13,1,0)),('主楼梯右入口',(14,1,0))]:
 routes.append(route(ground,target,label))
for label,target in [('楼梯下通道入口',(12,1,4)),('楼梯下通道',(13,1,4)),('公共卫浴正门',(13,1,9)),('公共卫浴内部',(13,1,10)),('公共后院',(7,1,14))]:
 routes.append(route(public,target,label))
assert all(bid(at(12,y,z))=='yuushya:white_worn_concrete' for y in (1,2,3) for z in range(9,14))
assert props(13,1,9).get('facing')=='north' and bid(at(13,1,14))=='yuushya:white_worn_concrete'
assert all(floor(x,5,4) for x in range(2,13)) and floor(2,5,5) and floor(15,5,5)
assert all(floor(x,4,z) for x in (2,12) for z in range(6,14))
assert all(floor(x,y,15) for x in (2,11) for y in (1,2,3))
for label,target in [('二楼左户门口',(4,5,6)),('二楼左户室内',(4,5,7)),('二楼右户门口',(10,5,6)),('二楼右户室内',(10,5,7)),('二楼平台右侧',(14,5,5))]:
 routes.append(route(upper,target,label))
for label,target in [('屋顶中央',(7,9,10)),('屋顶设备旁',(8,9,10))]:
 routes.append(route(roof,target,label))
# Door pairs must remain present and in agreement.
doors=0
for (x,y,z),b in blocks.items():
 if bid(int(b['state']))=='minecraft:spruce_door' and props(x,y,z).get('half')=='lower':
  assert bid(at(x,y+1,z))=='minecraft:spruce_door' and props(x,y+1,z).get('half')=='upper'
  assert props(x,y,z).get('open')==props(x,y+1,z).get('open')=='true'
  doors+=1
assert doors==7
# Verify complete room floors and main gallery. Edge voids outside the building
# footprint are intentional, never classified as missing room floor.
holes=[]
for y in (0,4):
 for x in list(range(3,7))+list(range(8,12)):
  for z in range(7,13):
   if not floor(x,y,z):holes.append([x,y,z])
for x in range(3,15):
 if not floor(x,4,5):holes.append([x,4,5])
assert not holes,('floor gaps',holes)
for y in range(1,9):
 assert bid(at(1,y,11))==ladder_id
 assert not is_air(2,y,11),('ladder support missing',y)
assert is_air(1,9,11) and is_air(1,10,11) and walkable((2,9,11))
route_report={'method':'conservative block-cell walkability with explicit stair and ladder checks; not native collision physics','routes':routes,'reachable_ground_cells':len(ground),'reachable_upper_cells':len(upper),'reachable_roof_cells':len(roof),'room_and_gallery_floor_holes':holes,'door_pairs':doors,'ladder_segments':8,'stair_lanes':2,'guarded_edges':[[x,5,4] for x in range(2,13)]+[[2,5,5],[15,5,5],[13,5,6],[14,5,6],[1,9,10],[1,9,12]],'public_route_excludes_private_rooms':True,'toilet_privacy_wall':True,'ladder_resource':ladder_check}
print('ROUTE_AUDIT',json.dumps({k:v for k,v in route_report.items() if k!='routes'},ensure_ascii=False))
for r in routes:print('ROUTE_PASS',r['label'],r['length'],r['cells'][-1])

# Keep all furniture, beds, utility block entities and original room layouts outside edit envelope.
for q,b in original.items():
 if 'nbt' in b:assert blocks[q]==b,('block entity changed',q)
assert sum('nbt'in b for b in blocks.values())==15
assert all(bid(at(x,0,z)) not in air for x in range(16) for z in range(16))
for x in (13,14):
 for z in range(1,5):
  assert at(x,z,z)==stair and all(bid(at(x,y,z)) in air for y in (z+1,z+2))
 assert bid(at(x,4,5)) not in air and all(bid(at(x,y,5)) in air for y in (5,6,7))
assert all(bid(at(x,4,5)) not in air and bid(at(x,5,5)) in air for x in (11,12,13,14))
# Preserve all source metadata and typed palette. Verify on re-read.
n['size']=List[Int]([16,16,16]);n['blocks']=List[Compound]([blocks[q] for q in original])
out=Path('projects/minecraft-buildings/library');out.mkdir(parents=True,exist_ok=True)
file=out/'aerogarage_residence_v2.nbt';n.save(file,gzipped=True)
(out/'aerogarage_residence_v2.json').write_text(json.dumps({'name':'方块小镇 · 独立老公寓','tag':'住宅 · 1区块'},ensure_ascii=False))
v=nbtlib.load(file);assert list(map(int,v['size']))==[16,16,16] and v['blocks']==n['blocks']
report={'source_sha256':hashlib.sha256(src.read_bytes()).hexdigest(),'size':[16,16,16],'ground':256,'non_air':sum(bid(int(b['state'])) not in air for b in blocks.values()),'block_entities':15,'modified_positions':len(changes),'stair':{'width':2,'rise':4,'direction':'south','entry':[13,0,0],'landing':[13,4,5],'head_clearance_blocks':2},'materials':dict(Counter(bid(i) for i in changes.values())),'sha256':hashlib.sha256(file.read_bytes()).hexdigest(),'limitations':['Geometry and typed NBT validation only; real player collision and mod neighbor updates require native Minecraft testing.','The apartment is a private construction draft, not a public gallery listing.']}
evidence=Path('showroom-qa/residence');evidence.mkdir(parents=True,exist_ok=True)
(evidence/'route-audit.json').write_text(json.dumps(route_report,ensure_ascii=False,indent=2))
report['route_audit']={k:v for k,v in route_report.items() if k!='routes'}
(evidence/'renovation-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
print('RESIDENCE_RENOVATION',json.dumps(report,ensure_ascii=False))
