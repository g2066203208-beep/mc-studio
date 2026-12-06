#!/usr/bin/env python3
"""A real one-chunk restaurant, using pinned Kaleidoscope Cookery and Yuushya models."""
from pathlib import Path
from collections import Counter,deque
import hashlib,json,os,zipfile,urllib.request
import nbtlib
from nbtlib import Compound,List,Int,String
lock=json.loads(Path('viewer/aero-world/pack-lock.json').read_text())
temp=Path(os.environ.get('RUNNER_TEMP','/tmp'))/'restaurant-jars';temp.mkdir(parents=True,exist_ok=True)
assets={};language={}
for ns in ('yuushya','kaleidoscope_cookery','kaleidoscope_tavern'):
 j=next(j for j in lock['jars'] if ns in j['mods']);p=temp/j['name']
 if not p.exists():urllib.request.urlretrieve(j['url'],p)
 assert p.stat().st_size==j['size'] and hashlib.sha256(p.read_bytes()).hexdigest()==j['sha256']
 z=zipfile.ZipFile(p);assets[ns]=z
 for lang in ('en_us','zh_cn'):
  f=f'assets/{ns}/lang/{lang}.json'
  if f in z.namelist():language.update(json.loads(z.read(f)))
def blockstates(ns):
 z=assets[ns];prefix=f'assets/{ns}/blockstates/'
 return sorted(ns+':'+p[len(prefix):-5] for p in z.namelist() if p.startswith(prefix) and p.endswith('.json'))
def variants(id):
 ns,name=id.split(':');z=assets[ns]
 d=json.loads(z.read(f'assets/{ns}/blockstates/{name}.json'))
 return [dict(p.split('=',1) for p in k.split(',') if '=' in p) for k in d.get('variants',{})]
def actual(ns,preferences,keywords=(),exclude=()):
 ids=blockstates(ns)
 for p in preferences:
  if ns+':'+p in ids:return ns+':'+p
 for i in ids:
  name=i.split(':')[1]
  if any(e in name for e in exclude):continue
  if any(k in name for k in keywords):return i
 raise AssertionError(('no original block',ns,preferences,keywords,ids))
pal=[];keys={};used={}
def state(id,**props):
 if not id.startswith('minecraft:'):
  options=variants(id)
  if options:
   opts=[p for p in options if all(k not in p or p[k]==str(v) for k,v in props.items())]
   assert opts,('unsupported orientation',id,props)
   # Prefer non-waterlogged, non-powered, idle kitchen equipment.
   props=sorted(opts,key=lambda p:(sum(p.get(k,'false')=='true' for k in ('waterlogged','lit','powered','open','cooking')),sum(p.get(k)!=v for k,v in props.items()),p.get('form','0')!='0',str(p)))[0]
  used[id]=props
 key=(id,tuple(sorted(props.items())))
 if key not in keys:
  keys[key]=len(pal);c=Compound({'Name':String(id)})
  if props:c['Properties']=Compound({k:String(str(v)) for k,v in props.items()})
  pal.append(c)
 return keys[key]
air=state('minecraft:air');size=[16,9,16];cells={(x,y,z):air for x in range(16) for y in range(9) for z in range(16)}
def put(x,y,z,s):assert (x,y,z) in cells;cells[x,y,z]=s
def fill(x1,x2,y,z1,z2,s):
 for x in range(x1,x2+1):
  for z in range(z1,z2+1):put(x,y,z,s)
def ys(name,**p):return state('yuushya:'+name,**p)
def mc(name,**p):return state('minecraft:'+name,**p)
pave=ys('smooth_stonetile');tile=ys('cut_tile');white=ys('white_worn_concrete',facing='north');gray=ys('light_gray_worn_concrete',facing='north');cream=ys('pale_bricks_1')
slab=ys('slab_pale_bricks_1',type='top',waterlogged='false')
dark=mc('gray_concrete');terracotta=mc('terracotta');wood=mc('spruce_planks');light=mc('sea_lantern')
# 16x16 site: street front z=0; back service yard z=15; interior x=2..13,z=4..12.
fill(0,15,0,0,15,pave);fill(1,14,0,3,13,tile);fill(2,13,0,4,8,cream)
pane_x=mc('glass_pane',east='true',west='true',north='false',south='false',waterlogged='false')
pane_z=mc('glass_pane',east='false',west='false',north='true',south='true',waterlogged='false')
for y in (1,2,3):
 for x in range(1,15):put(x,y,13,white)
 for z in range(3,14):
  put(1,y,z,white);put(14,y,z,white)
 for x in range(2,14):put(x,y,3,dark if x in (2,6,10,13) else pane_x)
 for z in range(5,9):put(1,y,z,pane_z)
for x,hinge in ((7,'left'),(8,'right')):
 for y,half in ((1,'lower'),(2,'upper')):put(x,y,3,mc('birch_door',facing='north',half=half,hinge=hinge,open='true',powered='false'))
 put(x,3,3,pane_x)
# Back staff/service door, with solid privacy screen to kitchen.
for y,half in ((1,'lower'),(2,'upper')):put(12,y,13,mc('iron_door',facing='south',half=half,hinge='left',open='false',powered='false'))
# Flat roof and slender slab canopy. Terracotta fascia distinguishes cafe from convenience store.
fill(1,14,4,3,13,slab);fill(1,14,4,1,2,slab)
for x in range(1,15):put(x,4,3,terracotta if 2<=x<=13 else dark);put(x,5,3,slab);put(x,5,13,slab)
for z in range(4,13):put(1,5,z,slab);put(14,5,z,slab)
# Thin trim, original Yuushya shop sign, roof ventilation.
put(7,5,2,ys('shop_sign',facing='north',waterlogged='false'))
put(12,5,11,ys('air_conditioner',facing='south',waterlogged='false'))
for x in (4,8,12):
 for z in (5,8,11):put(x,4,z,light)
# Dining room: two 4-seat tables with clear 2-cell center aisle.
table=ys('raw_spruce_table',facing='north');chair_n=ys('classroom_chair',facing='north',waterlogged='false');chair_s=ys('classroom_chair',facing='south',waterlogged='false')
for x in (4,11):
 for z in (5,7):put(x,1,z,table)
 for z,s in ((4,chair_s),(6,chair_n),(8,chair_n)):put(x,1,z,s)
# L-shaped service counter, pass-through, separate access at x=12.
for x in range(2,11):put(x,1,9,table)
put(2,2,9,ys('checkout_computer',facing='south',waterlogged='false'))
put(5,2,9,ys('bread_with_egg',facing='north',waterlogged='false'))
put(8,2,9,ys('small_soda',facing='north',waterlogged='false'))
# Kitchen: actual Cookery equipment, working faces point toward staff aisle z=11.
ns='kaleidoscope_cookery'
devices={
 'stove':actual(ns,['stove','cooking_stove'],('stove',),('chimney','hood')),
 'wok':actual(ns,['pot','wok'],('wok',),()),
 'stockpot':actual(ns,['stockpot'],('stockpot',),('lid',)),
 'cutting':actual(ns,['cutting_board','chopping_board'],('cutting_board','chopping_board'),('food',)),
 'sink':'minecraft:water_cauldron',
}
print('COOKERY_ASSETS',json.dumps(devices,ensure_ascii=False))
# Stove at y1, pot directly on it. Preparation and wash on separate countertop.
put(3,1,12,state(devices['stove'],facing='north'))
put(3,2,12,state(devices['wok'],facing='north'))
put(4,1,12,state(devices['stove'],facing='north'));put(4,2,12,state(devices['stockpot'],facing='north'))
put(5,1,12,table);put(5,2,12,state(devices['cutting'],facing='north'))
put(7,1,12,state(devices['sink'],level='3'))
put(9,1,12,ys('refrigerator',facing='north',pos='bottom',waterlogged='false'));put(9,2,12,ys('refrigerator',facing='north',pos='top',waterlogged='false'))
put(11,1,12,mc('barrel',facing='north',open='false'))
put(2,1,1,mc('potted_azalea_bush'));put(13,1,1,mc('potted_fern'))
# Conservative open-cell route: no guest route through seating or counter.
def bid(i):return str(pal[i]['Name'])
def walk(x,z):
 if not 0<=x<16 or not 0<=z<16 or cells[x,0,z]==air:return False
 return all(cells[x,y,z]==air or (bid(cells[x,y,z])=='minecraft:birch_door' and str(pal[cells[x,y,z]]['Properties']['open'])=='true') for y in (1,2))
q=deque([(7,1)]);seen={(7,1)}
while q:
 x,z=q.popleft()
 for p in ((x+1,z),(x-1,z),(x,z+1),(x,z-1)):
  if p not in seen and walk(*p):seen.add(p);q.append(p)
targets={'main_door':(7,3),'second_door':(8,3),'guest_aisle':(7,7),'left_table':(5,5),'right_table':(12,5),'checkout':(3,8),'service_pass':(12,9),'cook':(3,11),'prep':(5,11),'wash':(7,11),'cold_storage':(9,11),'staff_storage':(11,11)}
for label,p in targets.items():assert p in seen,('blocked route',label,p)
assert all(cells[x,0,z]!=air for x in range(16) for z in range(16))
out=Path('projects/minecraft-buildings/library');out.mkdir(parents=True,exist_ok=True)
id='small_restaurant';file=out/(id+'.nbt')
n=nbtlib.File({'DataVersion':Int(3955),'size':List[Int](size),'palette':List[Compound](pal),'blocks':List[Compound]([Compound({'pos':List[Int](p),'state':Int(s)}) for p,s in cells.items()]),'entities':List[Compound]([])},gzipped=True);n.save(file)
assert nbtlib.load(file)['blocks']==n['blocks']
meta={'name':'森罗物语 · 邻里小餐馆','tag':'餐饮 · 1区块'}
(out/(id+'.json')).write_text(json.dumps(meta,ensure_ascii=False))
report={'size':size,'non_air':sum(v!=air for v in cells.values()),'foundation':256,'cookery_devices':devices,'states':used,'routes':targets,'reachable':len(seen),'sha256':hashlib.sha256(file.read_bytes()).hexdigest(),'limitations':['Static routes and browser model rendering only; actual cooking interaction requires native game validation.']}
e=Path('showroom-qa/restaurant');e.mkdir(parents=True,exist_ok=True);(e/'report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2));print('RESTAURANT_AUDIT',json.dumps(report,ensure_ascii=False))
