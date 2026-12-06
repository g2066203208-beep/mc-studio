#!/usr/bin/env python3
"""Independent 16x16 modern convenience store. Real 1.21.1 structure NBT."""
from pathlib import Path
from collections import deque,Counter
import json,hashlib,copy,zipfile,os
import nbtlib
from nbtlib import Compound,List,Int,String
source=Path('projects/aerogarage-townscape/pack/data/aerogarage/structure/townscape_20261206.nbt')
assert hashlib.sha256(source.read_bytes()).hexdigest()=='d131e555116e685b194c2aed8c2bcf9a16e78b730dffe6a7dc5f49866226ab09'
original=nbtlib.load(source)
palette=copy.deepcopy(original['palette'])
# The exact locked archive is already downloaded by prepare-blueprint-site.
asset_dir=Path(os.environ.get('RUNNER_TEMP','/tmp'))/'blueprint-original-jars'
lock=json.loads(Path('viewer/aero-world/pack-lock.json').read_text())
jar=next(j for j in lock['jars'] if 'yuushya' in j['mods'])
asset=asset_dir/jar['name']
assert asset.is_file(),('Missing pinned Yuushya archive',asset)
assert hashlib.sha256(asset.read_bytes()).hexdigest()==jar['sha256']
archive=zipfile.ZipFile(asset)
known=set(archive.namelist())
resolved={}
def resolve(name,props):
 if not name.startswith('yuushya:'):return props
 if name in resolved:variants=resolved[name]
 else:
  path='assets/yuushya/blockstates/'+name.split(':')[1]+'.json'
  assert path in known,('Unregistered Yuushya block',name)
  data=json.loads(archive.read(path))
  variants=[dict(t.split('=',1) for t in k.split(',') if '=' in t) for k in data.get('variants',{})]
  resolved[name]=variants
 if not variants:return props
 opts=[p for p in variants if all(p.get(k)==v for k,v in props.items())]
 if not opts:
  # An original variant may omit a supplied redundant property. Only accept
  # a compatible actual state, never a contradictory orientation.
  opts=[p for p in variants if all(k not in p or p[k]==v for k,v in props.items())]
 assert opts,('No compatible real variant',name,props)
 return sorted(opts,key=lambda p:(p.get('waterlogged','false')!='false',p.get('form','0')!='0',str(p)))[0]

def state(name,**props):
 props=resolve(name,props)
 for i,s in enumerate(palette):
  if str(s['Name'])==name and all(str(s.get('Properties',{}).get(k))==v for k,v in props.items()):return i
 s=Compound({'Name':String(name)})
 if props:s['Properties']=Compound({k:String(v) for k,v in props.items()})
 palette.append(s);return len(palette)-1
def id(i):return str(palette[i]['Name'])
def get(i,k):return str(palette[i].get('Properties',{}).get(k,''))
air=state('minecraft:air')
cells={(x,y,z):air for x in range(16) for y in range(12) for z in range(16)}
def put(x,y,z,i):
 assert (x,y,z) in cells,(x,y,z)
 cells[x,y,z]=i
def fill(x1,x2,y,z1,z2,i):
 for x in range(x1,x2+1):
  for z in range(z1,z2+1):put(x,y,z,i)
tile=state('yuushya:cut_tile')
pave=state('yuushya:smooth_stonetile')
cream=state('yuushya:pale_bricks_1')
wall=state('yuushya:white_worn_concrete',facing='north')
gray=state('yuushya:light_gray_worn_concrete',facing='north')
dark=state('minecraft:gray_concrete')
green=state('minecraft:green_concrete')
roof=state('yuushya:slab_pale_bricks',type='top',waterlogged='false')
trim=state('yuushya:slab_pale_bricks_1',type='top',waterlogged='false')
base=state('yuushya:slab_pale_bricks_1',type='bottom',waterlogged='false')
# 256 occupied foundation cells. Two-block street forecourt and rear service strip.
fill(0,15,0,0,15,pave)
fill(1,14,0,3,14,tile)
for x in range(1,15):put(x,0,2,cream)
# Full-height shop, 3 blocks clear interior, glazing on front and side.
for y in (1,2,3):
 for x in range(1,15):
  put(x,y,14,wall)
 for z in range(3,15):
  put(1,y,z,wall);put(14,y,z,wall)
# Continuous glazed front; low-profile thin panels connect horizontally.
pane_x=state('minecraft:glass_pane',east='true',west='true',north='false',south='false',waterlogged='false')
pane_z=state('minecraft:glass_pane',east='false',west='false',north='true',south='true',waterlogged='false')
for x in range(2,14):
 for y in (1,2,3):put(x,y,3,pane_x if x not in (2,7,10,13) else dark)
# Entry at x8,9; double doors opened with opposite hinges, no central column.
for x,hinge in ((8,'left'),(9,'right')):
 for y,half in ((1,'lower'),(2,'upper')):
  put(x,y,3,state('minecraft:birch_door',facing='north',half=half,hinge=hinge,open='true',powered='false'))
 put(x,3,3,pane_x)
# Left window strip lets the shop read as a street-corner building.
for z in range(5,10):
 for y in (1,2,3):put(1,y,z,pane_z if z not in (5,9) else dark)
# Fascia and shallow slab canopy. Green accent limited to a single horizontal band.
fill(1,14,4,3,14,roof)
for x in range(1,15):
 put(x,4,3,gray);put(x,4,2,trim);put(x,4,1,trim)
 put(x,5,3,green if 3<=x<=12 else dark)
for z in range(4,15):
 put(1,4,z,gray);put(14,4,z,gray)
 put(1,5,z,trim);put(14,5,z,trim)
for x in range(2,14):put(x,5,14,trim)
# Recessed roof equipment. Original Yuushya air conditioner state, not giant fake machines.
# Use a known native ventilation block if the requested Mod asset is absent.
for name in ('yuushya:air_conditioner','yuushya:air_conditioner_0'):
 if 'assets/yuushya/blockstates/'+name.split(':')[1]+'.json' in known:
  put(12,5,12,state(name,facing='south',waterlogged='false'));break
else:put(12,5,12,state('minecraft:iron_trapdoor',facing='south',half='top',open='false',powered='false',waterlogged='false'))
# Original Yuushya wall sign facing the street. Add support wall behind it.
for x in (7,8,9,10):put(x,5,3,green)
put(8,5,2,state('yuushya:shop_sign',facing='north',waterlogged='false'))
# Ceiling lighting with real vanilla luminous blocks; no dangling collision in the aisles.
for x in (4,8,12):
 for z in (6,10,13):put(x,4,z,state('minecraft:sea_lantern'))
# Two rows of product shelving, products face the central browsing aisle.
for x,z,name,props in [
 (6,6,'goods_shelf_soft_drink',{'facing':'east'}),(6,7,'goods_shelf_potatochip',{'facing':'east','form':'0'}),
 (6,8,'goods_shelf_snack',{'facing':'east','form':'1'}),(6,9,'goods_shelf_soft_drink',{'facing':'east'}),
 (9,6,'goods_shelf_milk',{'facing':'west'}),(9,7,'goods_shelf_jam',{'facing':'west','form':'0'}),
 (9,8,'goods_shelf_shampoo',{'facing':'west'}),(9,9,'goods_shelf_mini_boxes',{'facing':'west','form':'0'})]:
 put(x,1,z,state('yuushya:'+name,waterlogged='false',**props))
# Four two-part cold cabinets face the main aisle, clear of the back wall.
for x in (3,5,7,9):
 for y,pos in ((1,'bottom'),(2,'top')):put(x,y,13,state('yuushya:refrigerator',facing='north',pos=pos,waterlogged='false'))
# Select a real furniture state already present in the native shop palette.
# Prefer Yuushya tables; use the original Create seat if no chair asset exists.
def furniture(names,default,**props):
 for name in names:
  if 'assets/yuushya/blockstates/'+name.split(':')[1]+'.json' in known:
   try:return state(name,**props)
   except AssertionError:continue
 return state(default)
table=furniture(('yuushya:raw_spruce_table','yuushya:table_raw_spruce_wood','yuushya:table_raw_oak_wood'),'minecraft:smooth_stone',facing='north')
chair=furniture(('yuushya:classroom_chair','yuushya:chair_raw_oak_wood'),'minecraft:spruce_stairs',facing='north',waterlogged='false')
if id(chair)=='minecraft:spruce_stairs':chair=state('minecraft:spruce_stairs',facing='north',half='bottom',shape='straight',waterlogged='false')
# Staff checkout: shallow original table and terminal, cashiers stand behind it.
for z in (5,6,7):put(12,1,z,table)
put(12,2,6,state('yuushya:checkout_computer',facing='east',waterlogged='false'))
put(12,2,5,state('yuushya:small_soda',facing='north',waterlogged='false'))
put(12,2,7,state('yuushya:bread_with_egg',facing='north',waterlogged='false'))
# Window-side eating ledge, stools and plants. No obstacle in the public aisle.
for z in (6,8):
 put(2,1,z,state('yuushya:raw_spruce_table',facing='north'))
 put(3,1,z,chair)
put(2,1,11,state('minecraft:potted_fern'))
put(13,1,12,state('minecraft:barrel',facing='north',open='false'))
put(13,1,13,state('minecraft:barrel',facing='north',open='false'))
put(2,1,1,state('minecraft:potted_azalea_bush'))
put(13,1,1,state('yuushya:recycle_bin_0',facing='north',form='0',waterlogged='false'))
# Continuous public route and two-block clearance. No crossing display furniture.
def open_cell(x,z):
 if not (0<=x<16 and 0<=z<16):return False
 if cells[x,0,z]==air:return False
 for y in (1,2):
  i=cells[x,y,z]
  if i!=air and not (id(i)=='minecraft:birch_door' and get(i,'open')=='true'):return False
 return True
start=(8,1);prev={start:None};q=deque([start])
while q:
 x,z=q.popleft()
 for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
  p=x+dx,z+dz
  if p not in prev and open_cell(*p):prev[p]=(x,z);q.append(p)
targets={'入口左':(8,3),'入口右':(9,3),'主货架通道':(7,7),'左侧货架':(7,8),'右侧货架':(8,8),'冷柜':(7,12),'结账顾客侧':(11,6),'收银员侧':(13,6),'用餐区':(4,6),'后排通道':(10,11)}
for label,p in targets.items():assert p in prev,('blocked route',label,p)
assert all(cells[x,0,z]!=air for x in range(16) for z in range(16))
# Use actual NBT state palette. No copied shop owner, UUID, network or merchant NBT.
used=sorted(set(cells.values()));remap={k:i for i,k in enumerate(used)}
n=nbtlib.File({'DataVersion':Int(3955),'size':List[Int]([16,12,16]),'palette':List[Compound]([palette[i] for i in used]),'blocks':List[Compound]([Compound({'pos':List[Int](p),'state':Int(remap[i])}) for p,i in cells.items()]),'entities':List[Compound]([])},gzipped=True)
out=Path('projects/minecraft-buildings/library');out.mkdir(parents=True,exist_ok=True)
file=out/'modern_convenience_store.nbt';n.save(file)
reloaded=nbtlib.load(file);assert reloaded['blocks']==n['blocks']
meta={'name':'方块小镇 · 现代便利店','tag':'商业 · 1区块'}
(out/'modern_convenience_store.json').write_text(json.dumps(meta,ensure_ascii=False))
report={'id':'modern_convenience_store','size':[16,12,16],'non_air':sum(i!=air for i in cells.values()),'ground':256,'sha256':hashlib.sha256(file.read_bytes()).hexdigest(),'route_targets':targets,'reachable_cells':len(prev),'verified_mod_blockstates':len(resolved),'materials':dict(Counter(id(i) for i in cells.values() if i!=air)),'limitations':['Static cell route checks; native collision and trading not yet tested.','Checkout is decorative; no copied player ownership or Create network.']}
e=Path('showroom-qa/store');e.mkdir(parents=True,exist_ok=True);(e/'renovation-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
print('STORE_AUDIT',json.dumps(report,ensure_ascii=False))
