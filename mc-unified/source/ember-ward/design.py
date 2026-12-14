from pathlib import Path
import json, hashlib
from PIL import Image, ImageDraw
R=Path(__file__).parent/'src/main/resources'; J=Path(__file__).parent/'src/main/java/dev/godone/emberward'
spec=[]
def p(slot,part,name,x,y,z,w,h,d,mat):spec.append(dict(slot=slot,part=part,name=name,xyz=[x,y,z],whd=[w,h,d],material=mat))
def h(name,x,y,z,w,H,d,m):p('helm','head',name,x,y,z,w,H,d,m)
h('hammered crown',-4.5,-8.9,-4.65,9,2,9,'iron')
h('raised crown ridge',-1.5,-9.6,-3.8,3,1,7,'iron')
h('brow',-4.7,-7,-5.15,9.4,1.1,1,'brass')
h('lined rear',-4.5,-7,2.8,9,7.0,1.8,'iron')
h('central nose bar',-.55,-5.95,-5.18,1.1,3.45,.8,'brass')
for i,side in enumerate((-1,1)):
 x=-4.65 if side<0 else 3.35
 h('temple rail '+str(i),x,-7.1,-4.5,1.3,6.25,8,'iron')
 x=-4.21 if side<0 else 1.76
 h('stepped cheek '+str(i),x,-4.5,-5.0,2.45,4,1.1,'iron')
 h('lower bend '+str(i),x+(.4 if side<0 else 0),-.6,-4.9,2,1,.9,'brass')
 h('vent bar '+str(i),x+.46,-2.76,-5.14,1.27,.43,.2,'void')
 h('side rivet '+str(i),-4.87 if side<0 else 4.62,-5.6,-1.6,.25,.8,.8,'brass')
h('brow enamel',-1.8,-8.4,-4.85,3.6,1.35,.35,'teal')
def b(name,x,y,z,w,H,d,m):p('cuirass','body',name,x,y,z,w,H,d,m)
b('quilted liner',-4.35,.25,-2.37,8.7,11.6,4.74,'cloth')
b('rear shell',-3.95,.45,2.23,7.9,8.1,.81,'iron')
b('rear collar',-3.4,.1,2.8,6.8,1.3,.7,'brass')
b('front chest main',-4.1,.55,-3.15,8.2,5.0,1.15,'iron')
b('front chest bevel',-3.4,5.1,-2.98,6.8,2.3,.83,'iron')
b('front waist plate',-2.9,7.1,-2.72,5.8,2.35,.66,'iron')
b('short collar',-2.5,.37,-3.43,5,1,.45,'brass')
b('enamel badge plate',-1.9,2.1,-3.4,3.8,3.15,.37,'teal')
for sign in (-1,1):
 b('gate upright '+str(sign),-1.15 if sign<0 else .70,3.02,-3.61,.45,1.55,.28,'brass')
b('gate lintel',-1.15,2.54,-3.62,2.3,.52,.28,'brass')
b('gate crown',-.46,2.13,-3.65,.92,.48,.3,'brass')
b('waist belt',-4.5,9.37,-2.5,9,1.5,5,'leather')
b('belt front buckle',-1,9.35,-2.86,2,1.5,.4,'brass')
b('buckle center',-.62,9.74,-2.96,1.24,.64,.24,'void')
b('back folded hanging cloth',1.45,10.65,2.52,2.65,2.3,.55,'cloth')
for part,sgn in [('right_arm',-1),('left_arm',1)]:
 outer=-3.7 if sgn<0 else -.9
 p('cuirass',part,'main shoulder',outer,-2.5,-2.8,4.6,2.25,5.6,'iron')
 p('cuirass',part,'middle shoulder',outer+.23,-.47,-2.65,4.05,1.8,5.35,'iron')
 p('cuirass',part,'shoulder lower brass binding',outer+.47,1.14,-2.76,3.55,.72,5.35,'brass')
 p('cuirass',part,'elbow padded sleeve',-2.75 if sgn<0 else -1.3,1.55,-2.16,4.03,4.4,4.32,'cloth')
 p('cuirass',part,'three face bracer',-2.8 if sgn<0 else -1.35,5.4,-2.54,4.2,4.95,4.72,'iron')
 p('cuirass',part,'bracer edge',-2.8 if sgn<0 else -1.35,9.58,-2.62,4.2,.66,4.8,'brass')
 p('cuirass',part,'glove',-2.73 if sgn<0 else -1.22,9.9,-2.14,3.97,2.18,4.28,'leather')
for part,sgn in [('right_leg',-1),('left_leg',1)]:
 def k(slot,n,x,y,z,w,hh,d,m):p(slot,part,n,x,y,z,w,hh,d,m)
 k('fauld','padded breech',-2.25,-.2,-2.36,4.5,8.1,4.72,'cloth')
 for j in range(3):
  k('fauld','overlap waist panel '+str(j),-2.35+j*.12,.15+j*1.06,-2.93+j*.07,4.6-j*.23,1.44,.85,'iron')
 k('fauld','outer strap',-2.43 if sgn<0 else 1.61,2.9,-2.73,.83,3.24,.43,'leather')
 k('fauld','round stud',-2.35 if sgn<0 else 1.72,3.3,-3.04,.52,.58,.32,'brass')
 k('fauld','thigh plate',-1.74,4.0,-2.68,3.48,3.8,.76,'iron')
 k('sabatons','steel ankle',-2.33,7.1,-2.36,4.66,4.4,4.65,'iron')
 k('sabatons','lower knee plate',-1.65,6.71,-2.78,3.3,2.2,.73,'iron')
 k('sabatons','toe box',-2.38,10.5,-3.28,4.76,1.61,5.64,'iron')
 k('sabatons','toe edging',-2.42,11.62,-3.34,4.84,.63,5.75,'brass')
 k('sabatons','ankle grip seam',-2.4,8.94,-2.5,4.8,.42,4.93,'leather')
# Original silhouette pass: segmented fauld on separate legs, narrow gorget,
# tapered brow / cheek edges, and one shoulder mantle held by a clasp.
h('upper bevel left',-4.42,-9.18,-3.87,1.22,1.1,7.42,'iron')
h('upper bevel right',3.20,-9.18,-3.87,1.22,1.1,7.42,'iron')
h('ear hinge left',-4.92,-4.45,1.23,.66,2.20,2.10,'iron')
h('ear hinge right',4.26,-4.45,1.23,.66,2.20,2.10,'iron')
h('closed cheek jaw left',-3.69,-.06,-4.71,1.93,.64,2.3,'iron')
h('closed cheek jaw right',1.77,-.06,-4.71,1.93,.64,2.3,'iron')
b('gorget wings',-3.32,-.27,-2.75,6.64,.75,5.41,'iron')
b('narrow stone enamel spine',-.44,2.02,3.02,.88,5.90,.23,'teal')
b('spine hardware',-.79,7.65,3.01,1.58,.73,.35,'brass')
b('asymmetric shoulder mantle',1.22,.29,2.88,2.75,9.14,.41,'cloth')
b('folded mantle panel',2.20,1.10,3.24,1.39,8.92,.24,'cloth')
b('mantle hem',1.22,9.07,3.07,2.75,.48,.32,'brass')
b('right breast clasp',2.3,1.34,-3.35,.94,.94,.42,'brass')
b('right breast enamel',2.51,1.55,-3.61,.52,.52,.21,'teal')
for q in spec:
 if 'shoulder' in q['name'] and q['part'] in ('right_arm','left_arm'):
  q['angleZ'] = (-1 if q['part']=='left_arm' else 1)*(6 if q['name']=='main shoulder' else 8)
 if 'stepped cheek' in q['name']:
  q['angleZ'] = 8 if '0' in q['name'] else -8
pal={'iron':((28,33,36),(47,55,60),(72,84,87),(107,118,115)),
     'brass':((65,48,29),(126,90,47),(169,126,65),(207,166,100)),
     'teal':((21,43,44),(38,83,80),(62,121,110),(101,147,130)),
     'cloth':((35,19,22),(70,32,39),(103,49,55),(125,68,68)),
     'leather':((30,23,20),(61,46,36),(91,66,45),(126,90,58)),
     'void':((9,12,13),(14,17,17),(20,23,22),(30,34,32))}
A=256;im=Image.new('RGBA',(A,A)); u=v=1; row=0
from math import ceil
for i,q in enumerate(spec):
 w,h,d=q['whd']; ww=ceil(2*(w+d))+3; hh=ceil(h+d)+3
 if u+ww>=A:u=1;v+=row;row=0
 if v+hh>=A:raise RuntimeError('armor atlas full')
 q['uv']=[u,v];row=max(row,hh)
 cols=pal[q['material']]
 for yy in range(hh):
  for xx in range(ww):
   mixed=((xx*11+yy*23+i*17)^(xx*yy*3))%27
   s=(float(yy)-d)/max(1,h)
   ix=2 if yy<=d else 1
   if s<.12 and q['material'] in {'iron','brass','teal'}:ix=min(3,ix+1)
   if s>.77:ix=max(0,ix-1)
   if mixed in (0,2) and q['material']!='void':ix=max(0,ix-1)
   if mixed in (4,6) and q['material'] in ('iron','teal'):ix=min(2,ix+1)
   im.putpixel((u+xx,v+yy),(*cols[ix],255))
 u+=ww
(Path(__file__).parent/'armor-spec.json').write_text(json.dumps(spec,indent=2)+'\n')
tex=R/'assets/emberward/textures/models/armor';tex.mkdir(parents=True,exist_ok=True)
for layer in (1,2):im.save(tex/f'ember_ward_layer_{layer}.png')
def f(x):return f'{x}f'
anchors={'head':(0,0,0),'hat':(0,0,0),'body':(0,0,0),'right_arm':(-5,2,0),'left_arm':(5,2,0),'right_leg':(-1.9,12,0),'left_leg':(1.9,12,0)}
out=['package dev.godone.emberward;','import net.minecraft.client.model.geom.PartPose;','import net.minecraft.client.model.geom.builders.*;','public final class WardGeometry {',
'  public static LayerDefinition createLayer() { return make("all"); }',
'  public static LayerDefinition make(String slot) {','    var mesh = new MeshDefinition();','    var root = mesh.getRoot();']
for part,at in anchors.items():
 out.append(f'    var {part} = CubeListBuilder.create();')
 rotated=[]
 for q in spec:
  if q['part']!=part:continue
  args=', '.join(f(n) for n in q['xyz']+q['whd'])
  if q.get('angleZ'): rotated.append(q)
  else: out.append(f'    if (slot.equals("all") || slot.equals("{q["slot"]}")) {part}.texOffs({q["uv"][0]}, {q["uv"][1]}).addBox({args});')
 out.append(f'    var node_{part} = root.addOrReplaceChild("{part}", {part}, PartPose.offset({", ".join(f(n) for n in at)}));')
 for i,q in enumerate(rotated):
  x,y,z=q['xyz'];w,hh,dd=q['whd']; px,py,pz=x+w/2,y+hh/2,z+dd/2
  args=', '.join(f(n) for n in (-w/2,-hh/2,-dd/2,w,hh,dd))
  out.append(f'    if (slot.equals("all") || slot.equals("{q["slot"]}")) node_{part}.addOrReplaceChild("plate_{i}", CubeListBuilder.create().texOffs({q["uv"][0]}, {q["uv"][1]}).addBox({args}), PartPose.offsetAndRotation({f(px)}, {f(py)}, {f(pz)}, 0f, 0f, (float)Math.toRadians({q["angleZ"]})));')
out+=['    return LayerDefinition.create(mesh, 256, 256);','  }','}']
J.mkdir(parents=True,exist_ok=True)
(J/'WardGeometry.java').write_text('\n'.join(out)+'\n')
# Hand-authored 16x16 inventory compositions, distinct from worn texture.
icons={
'helm':['    MMMMMMMM    ','   MHHHHHHHHM   ','  MHHHCTCHHHM  ','  MGGGGGGGGGM  ','  MMddddddMM   ','  MMdGddGdMM   ','  MGGGddGGGM   ','  MGGGddGGGM   ','   MGGddGGM    '],
'cuirass':['   GGG  GGG   ','  MHHMMMMHHM  ',' MMHHHHHHHHMM ','MMMMHHTTHHMMMM','MMMGHTGGTHGMMM',' MMMHTGGTHMMM ','   MHHHHHHM   ','   MHHHHHHM   ','   LLLGLLLL   '],
'fauld':['  LLGLGGLLL   ','  MHHLMHHHM   ','  MHHLMHHHM   ','  MGHLLHGGM   ','  MHMM MMHM   ','  RMRR RRMR   ','  MMRR RRMM   ','  MHHM MHHM   '],
'sabatons':['  MHHM  MHHM  ','  MHHM  MHHM  ','  MHMM  MHMM  ','  MMHM  MMHM  ','  MHHM  MHHM  ',' MHHHM  MHHHM ',' MHHHM  MHHHM ',' GGGGM  MGGGG ']}
colors={'M':(40,56,61),'H':(91,112,108),'G':(181,137,74),'C':(180,156,103),'T':(45,111,102),'d':(17,23,24),'L':(84,55,38),'R':(106,53,56)}
res=R/'assets/emberward'
for key,rows in icons.items():
 pic=Image.new('RGBA',(16,16))
 for j,line in enumerate(rows):
  for i,ch in enumerate(line):
   if ch in colors:pic.putpixel((i+(16-len(line))//2,2+j),(*colors[ch],255))
 t=res/'textures/item';t.mkdir(parents=True,exist_ok=True);pic.save(t/(key+'.png'))
 t=res/'models/item';t.mkdir(parents=True,exist_ok=True);(t/(key+'.json')).write_text(json.dumps({'parent':'minecraft:item/generated','textures':{'layer0':'emberward:item/'+key}},indent=2)+'\n')
langs={'en_us':['Ember Ward Helm','Ember Ward Cuirass','Ember Ward Fauld','Ember Ward Sabatons'],'zh_cn':['余烬誓甲·护盔','余烬誓甲·胸甲','余烬誓甲·裙甲','余烬誓甲·铁靴']}
for loc,strings in langs.items():
 t=res/'lang';t.mkdir(parents=True,exist_ok=True);(t/(loc+'.json')).write_text(json.dumps(dict(zip(['item.emberward.'+k for k in icons],strings)),ensure_ascii=False,indent=2)+'\n')
print(len(spec),'original armor pieces of geometry; atlas',im.getbbox())
