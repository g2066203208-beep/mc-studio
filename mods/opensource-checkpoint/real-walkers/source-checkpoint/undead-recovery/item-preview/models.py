from pathlib import Path
from PIL import Image
import json,zipfile
r=Path('overlay/assets/realwalkers'); tex=r/'textures/item';tex.mkdir(parents=True,exist_ok=True)
mods=r/'models/item';mods.mkdir(parents=True,exist_ok=True)
lang=r/'lang';lang.mkdir(parents=True,exist_ok=True)
colors={'metal':(57,54,59,255),'lit':(174,133,89,255),'soul':(178,201,210,255)}
for k,c in colors.items():Image.new('RGBA',(16,16),c).save(tex/('recover_'+k+'.png'))
def box(a,b,mat):return {'from':a,'to':b,'faces':{f:{'uv':[0,0,16,16],'texture':'#'+mat} for f in ('north','south','east','west','up','down')}}
cage=[box([5,2,5],[11,3,11],'metal'),box([5,12,5],[11,13,11],'metal'),box([7.4,13,7.4],[8.6,16,8.6],'metal')]
for x in [5,10.3]:
 for z in [5,10.3]:cage.append(box([x,3,z],[x+.7,12,z+.7],'metal'))
for x,z in [(6.1,6.5),(8.9,8.2)]:
 cage.extend([box([x,8,z],[x+1.3,9.5,z+1.3],'soul'),box([x+.19,5.4,z+.16],[x+1.1,8,z+1.1],'lit')])
scythe=[box([6.2,-4,7.5],[7.4,21,8.5],'metal'),box([6.1,20.1,7.38],[11,21.7,8.62],'lit'),box([10.65,19.7,7.46],[14.35,21.1,8.54],'lit'),box([14.0,18.0,7.55],[16,20.2,8.45],'lit')]
for name,parts in [('recovered_soul_cage',cage),('recovered_reaper_scythe',scythe)]:
 display={'thirdperson_righthand':{'rotation':[90,0,0],'translation':[1,0,0],'scale':[.82]*3},
          'thirdperson_lefthand':{'rotation':[90,0,0],'translation':[-1,0,0],'scale':[.82]*3},
          'gui':{'rotation':[22,-24,-12],'translation':[0,0,0],'scale':[.55]*3}}
 model={'gui_light':'side','textures':{'particle':'realwalkers:item/recover_metal',**{k:'realwalkers:item/recover_'+k for k in colors}},'elements':parts,'display':display}
 (mods/(name+'.json')).write_text(json.dumps(model))
with zipfile.ZipFile('../output/real-walkers-undead-recovered-preview.jar') as base:
 for loc,names in [('en_us',['Soul Cage','Reaper Scythe']),('zh_cn',['引魂笼','死神镰刀'])]:
  key=f'assets/realwalkers/lang/{loc}.json'
  d=json.loads(base.read(key)) if key in base.namelist() else {}
  d['item.realwalkers.recovered_soul_cage'],d['item.realwalkers.recovered_reaper_scythe']=names
  (lang/(loc+'.json')).write_text(json.dumps(d,ensure_ascii=False))
