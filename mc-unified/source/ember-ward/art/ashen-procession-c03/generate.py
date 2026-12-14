import json,math
from pathlib import Path
from PIL import Image,ImageDraw
P=Path(__file__).parent
# Chosen to match the reference's scale and five-step ramps, not its actual colours or pixels.
palette={
 'iron':['17161a','29252a','443a3e','685456','927270','b69584'],
 'gilt':['241714','4b3021','795033','a67446','c69a62','ebcf95'],
 'cloth':['200e18','3b1726','602333','863241','a84751','bb5c60'],
 'lining':['19141a','2c2027','472d36','5d3a46','79515b','aa7378'],
 'ivory':['534031','755943','987b55','b69e76','d5be91','f2dbad'],
 'void':['100c15','18131d','211924','2c202d','342632','40303a'],
}
def rgba(s): return tuple(bytes.fromhex(s))+(255,)
bones={}
def box(name,pivot,origin,size,mat,roll=(0,0,0),design='edge',parent=None):
 node=bones.setdefault(name,dict(name=name,pivot=list(pivot),cubes=[]))
 if parent:node['parent']=parent
 node['cubes'].append(dict(origin=list(origin),size=list(size),pivot=list(pivot),rotation=list(roll),mat=mat,design=design))
# Helmet: a shallow split sallet with a swept, three-leaf crest; negative Z is face side.
H=(0,24,0)
box('head',H,(-4.25,25.0,-4.40),(8.5,6.45,8.65),'iron',design='band')
box('head',(0,31.3,.10),(-3.82,30.83,-3.69),(7.64,1.54,7.9),'iron',(-9,0,0),'crown')
box('head',(0,27.8,-4.38),(-4.12,27.10,-4.56),(8.24,1.37,.52),'void',design='slit')
box('head',(0,29.16,-4.32),(-4.37,28.75,-4.80),(8.74,.82,1.04),'gilt',(0,0,0),'rib')
box('head',(0,27.9,-4.0),(-.39,25.9,-5.05),(.78,2.03,.94),'gilt',(13,0,0),'rib')
for s in (-1,1):
 x=(2.87 if s>0 else -4.57)
 box('head',(s*3.39,28.4,-3.75),(x,24.73,-4.82),(1.70,4.33,1.9),'gilt',(12,0,s*15),'etched')
 box('head',(s*3.5,28.2,2.53),(x,25.3,1.6),(1.65,3.3,2.7),'iron',(-9,0,s*14),'edge')
box('head',(1.85,30.94,.04),(.33,30.74,-.65),(2.12,4.91,.38),'ivory',(9,12,-33),'feather')
box('head',(2.02,31.20,.31),(1.18,31.20,.14),(1.72,5.67,.46),'ivory',(20,20,-43),'feather')
box('head',(2.28,31.46,.64),(1.84,30.86,.57),(1.33,4.07,.52),'gilt',(23,26,-56),'feather')
# Torso leaves overlap downward and converge into a raised center ridge.
B=(0,24,0)
box('body',B,(-4.14,12.0,-2.35),(8.28,12.05,4.68),'lining',design='cloth')
box('body',(0,21.0,1.7),(-3.79,15.2,1.99),(7.58,7.92,.84),'iron',(-2,0,0),'back')
for s in (-1,1):
 x=.04 if s>0 else -4.36
 for i,(y,w,ht,z) in enumerate([(19.47,4.24,3.80,-3.13),(17.30,3.85,2.83,-2.98),(15.48,3.43,2.22,-2.80)]):
  xx=x if s>0 else -w-.04
  box('body',(s*w*.50,y+ht*.50,z+.62),(xx,y,z),(w,ht,1.08),'gilt' if i==0 and s<0 else 'iron',(-4+i*3,s*11,s*(-9+i*2)),'crest' if i==0 else 'band')
box('body',(2.65,22.0,-2.61),(.82,18.01,-3.54),(1.70,5.63,.44),'cloth',(11,2,-22),'cloak')
box('body',(0,19.6,-2.81),(-.47,16.06,-3.31),(.94,6.43,.68),'gilt',(-6,0,0),'rib')
box('body',B,(-4.37,13.48,-2.65),(8.74,1.43,5.28),'iron',design='band')
box('body',B,(-.98,13.60,-2.94),(1.96,1.25,.42),'gilt',design='crown')
# Shallow caplet and three descending cloth folds, with an uneven flame-like hem.
box('cape',(2.78,22.92,2.45),(1.2,17.51,2.54),(3.20,5.45,.58),'cloth',(-14,0,-12),'cloak','body')
for i,(x,z,hgt,ang) in enumerate([(-1.1,3.47,13.8,5),(0.7,3.65,15.2,-4),(2.33,3.52,12.8,-12)]):
 box('cape',(x+1,22.5,2.8),(x,22.5-hgt,z),(1.88,hgt,.45),'cloth',(-14-i*3,0,ang),'cloak','body')
for s in (-1,1):
 n='arm_r' if s<0 else 'arm_l'
 A=(s*5,22,0)
 x=-8.11 if s<0 else 3.54
 box(n,A,(x-.05,12.3,-2.22),(4.65,11.80,4.44),'lining',design='cloth')
 for i in range(3 if s<0 else 2):
  w=(5.37 if s<0 else 4.38)-i*.54; cx=s*(6.45+i*.18);yy=(23.06 if s<0 else 22.40)-i*1.16
  box(n,(s*5.65,22.0,0),(cx-w/2,yy,-2.60+i*.16),(w,1.49,5.20-i*.32),'gilt' if i==0 and s<0 else 'iron',(-6,s*4,-s*(19+i*4)),'etched')
 box(n,(s*6,16.0,0),(x-.05,12.05,-2.40),(4.6,4.3,4.2),'iron',(-5,0,s*2),'band')
 box(n,(s*6,15.3,-1.5),(s*6-1.53,13.01,-2.59),(3.06,3.54,.51),'gilt',(-7,0,s*6),'rib')
 box(n,A,(x-.05,11.96,-2.22),(4.61,1.02,4.45),'gilt',design='edge')
for s in (-1,1):
 n='leg_r' if s<0 else 'leg_l';m='boot_r' if s<0 else 'boot_l';x=-4.17 if s<0 else -.05
 Q=(s*1.9,12,0)
 box(n,Q,(x,2.7,-2.12),(4.22,9.54,4.24),'lining',design='cloth')
 if s>0:
  box(n,(s*2,11,-1),(x-.07,3.65,-2.78),(3.9,7.78,.5),'cloth',(5,0,-8),'cloak')
  box(n,(s*2,10,-1),(x+2.0,4.91,-2.99),(1.69,6.25,.35),'cloth',(8,0,11),'cloak')
 for i in range(3 if s<0 else 1):
  box(n,(s*2,12.0,0),(x-.08+i*.10,11.35-i*1.43,-2.70+i*.12),(4.35-i*.22,1.78,.95),'gilt' if i==0 else 'iron',(9,0,-s*(9+i*2)),'etched')
 box(n,(s*2,7,-1.5),(x+.27,5.06,-2.61),(3.69,2.98,.88),'gilt',(-14,0,s*5),'crest')
 box(m,Q,(x-.11,.06,-2.37),(4.42,4.23,4.51),'iron',design='band')
 for i in range(3):
  box(m,(s*2,1.25,-2.50),(x-.12,.34+i*.48,-3.24+i*.29),(4.44,.57,1.25),'gilt' if i==0 else 'iron',(-9+i*3,0,0),'rib')
# Artwork atlas: selected faces have their own chisel marks instead of identical noise on every surface.
atlas=Image.new('RGBA',(256,256)); d=ImageDraw.Draw(atlas); U=V=1; row=0
for bone in bones.values():
 for c in bone['cubes']:
  w,h,dep=c['size']; pal=list(map(rgba,palette[c.pop('mat')])); style=c.pop('design')
  c['uv']={}
  for side,dims in [('north',(w,h)),('south',(w,h)),('east',(dep,h)),('west',(dep,h)),('up',(w,dep)),('down',(w,dep))]:
   X,Y=(max(1,math.ceil(n*1.35)) for n in dims)
   if U+X+2>255:U=1;V+=row;row=0
   if V+Y+2>255:raise ValueError('atlas full')
   start=(U,V)
   c['uv'][side]={'uv':[U,V],'uv_size':[X,Y]}
   img=Image.new('RGBA',(X,Y),pal[2]);g=ImageDraw.Draw(img)
   for yy in range(Y):
    for xx in range(X):
     # stepped highlight pools follow the plate and silhouette, not grain scattered by random noise.
     z=yy/max(1,Y-1);u=xx/max(1,X-1)
     if style in ('cloak','cloth'):
      fold=[1,2,4,3,2,1,2,3,2,1];ix=fold[min(9,int(u*10))]
      if z>.78:ix=max(0,ix-1)
      if style=='cloak' and yy>=Y-3 and (xx+yy)%5<=2:ix=min(5,ix+1)
     elif style=='slit':ix=0 if yy<Y-1 else 1
     elif style=='feather':
      ix=4 if yy<Y*.58 else 3
      if xx==0 or (yy+xx*2)%6==0:ix=max(1,ix-2)
      elif (yy+xx)//2%3==0:ix=min(5,ix+1)
     else:
      ix=4 if z<.18 else 3 if z<.48 else 2 if z<.81 else 1
      if side in ('east','south'):ix=max(1,ix-1)
      if side=='up':ix=min(5,ix+1)
      if side=='down':ix=max(0,ix-2)
      if xx==0:ix=max(0,ix-1)
      if xx==X-1:ix=max(0,ix-2)
      if yy==0 and style in ('etched','rib','band','crown'):ix=min(5,ix+1)
      if xx in (1,X-2) and yy==Y-2 and style in ('etched','crest') and X>3:ix=5
      if yy==Y-1 and X>2:ix=max(0,ix-1)
     img.putpixel((xx,yy),pal[ix])
   if style=='feather' and side in ('north','south','east','west'):
    for y0 in range(Y):
     for x0 in range(X):
      if (y0<max(1,Y//4) and x0<(X//2 if y0==0 else 1)) or (y0<Y//2 and (y0+x0*2)%5==0 and x0==X-1):g.point((x0,y0),fill=(0,0,0,0))
   if style in ('crest','crown') and side=='north' and X>=4 and Y>=3:
    # Original broken-chevron motif, sized to each plate face and broken by the crease.
    m=X//2
    for j in range(min(3,(X-1)//2)):
     q=1+j
     if q<Y-1:
      g.point((m-j,q),fill=pal[5]);g.point((min(X-1,m+j),q),fill=pal[4])
    if X>=6 and Y>=5:g.point((m,Y-2),fill=pal[0])
   atlas.alpha_composite(img,start)
   U+=X+2;row=max(row,Y+2)
atlas.save(P/'ashen-procession.png')
doc={'format_version':'1.12.0','minecraft:geometry':[{'description':{'identifier':'geometry.godone.ashen_procession','texture_width':256,'texture_height':256,'visible_bounds_width':2,'visible_bounds_height':3,'visible_bounds_offset':[0,1,0]},'bones':list(bones.values())}]}
(P/'ashen-procession.geo.json').write_text(json.dumps(doc,indent=2)+'\n')
print(sum(len(x['cubes']) for x in bones.values()),'pieces, atlas occupancy',atlas.getbbox())
