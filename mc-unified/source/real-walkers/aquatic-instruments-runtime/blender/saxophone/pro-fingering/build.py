import bpy, math, random
from pathlib import Path
from mathutils import Vector
from bpy_extras.object_utils import world_to_camera_view as proj
out=Path(__file__).resolve().parent
bpy.ops.wm.read_factory_settings(use_empty=True)
s=bpy.context.scene
s.render.engine='CYCLES';s.cycles.samples=20;s.cycles.use_denoising=False;s.render.image_settings.color_mode="RGB"
s.render.resolution_x=1280;s.render.resolution_y=720;s.render.resolution_percentage=100
s.render.image_settings.file_format='PNG'
s.view_settings.view_transform='Standard'
def mat(name,c,lit=.3,metal=.2):
 m=bpy.data.materials.new(name);m.diffuse_color=(*c,1);m.use_nodes=True
 p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Base Color'].default_value=(*c,1);p.inputs['Metallic'].default_value=metal;p.inputs['Roughness'].default_value=.38;p.inputs['Emission Color'].default_value=(*c,1);p.inputs['Emission Strength'].default_value=lit
 return m
gold=mat('Champagne brass',(.55,.30,.10),.33,.67); edge=mat('Cut brass rim',(.89,.59,.28),.68,.56); shade=mat('Inner blackened brass',(.045,.029,.021),.12,.75)
blue=mat('Reef enamel',(.018,.12,.14),.45); tide=mat('Ocean ceramic',(.018,.22,.26),.50)
foam=mat('Quiet foam',(.08,.38,.38),.55); ink=mat('Pearl engraving',(.54,.83,.81),.85); warm=mat('Active pitch',(.97,.52,.15),1.3)
black=mat('Graphite felt',(.007,.014,.017),.35); off=mat('Sea glass active teal',(.07,.68,.61),.72)
def apply(o,n,m):o.name=n;o.data.materials.append(m);return o
def cyl(n,x,y,z,r,d,m,N=16):
 bpy.ops.mesh.primitive_cylinder_add(vertices=N,radius=r,depth=d,location=(x,y,z),rotation=(math.pi/2,0,0));return apply(bpy.context.object,n,m)
def box(n,loc,d,m):
 bpy.ops.mesh.primitive_cube_add(size=1,location=loc);o=apply(bpy.context.object,n,m);o.dimensions=d;return o
def poly(n,coords,m,rad=.025):
 c=bpy.data.curves.new(n,'CURVE');c.dimensions='3D';c.resolution_u=1;c.bevel_depth=rad;c.bevel_resolution=0
 p=c.splines.new('POLY');p.points.add(len(coords)-1)
 for q,co in zip(p.points,coords):q.co=(*co,1)
 o=bpy.data.objects.new(n,c);s.collection.objects.link(o);o.data.materials.append(m);return o
def ring(n,x,y,z,r,m,rad=.025):
 return poly(n,[(x+r*math.cos(a*math.tau/32),y,z+r*math.sin(a*math.tau/32)) for a in range(33)],m,rad)
def label(n,body,x,y,z,size,m):
 c=bpy.data.curves.new(n,'FONT');c.body=body;c.size=size;c.align_x='CENTER';c.align_y='CENTER';c.extrude=.002
 o=bpy.data.objects.new(n,c);s.collection.objects.link(o);o.location=(x,y,z);o.rotation_euler.x=math.pi/2;o.data.materials.append(m);return o
def stage(cam,loc,target):
 cam.location=loc;cam.rotation_euler=(Vector(target)-cam.location).to_track_quat('-Z','Y').to_euler()
def camera(n,loc,target,lens):
 c=bpy.data.cameras.new(n);c.lens=lens;o=bpy.data.objects.new(n,c);s.collection.objects.link(o);stage(o,loc,target);return o
eye=camera('PLAYER EYE – facing forward',(0,0,2.8),(0,10,2.85),29);s.camera=eye
side=camera('SIDE PROOF – physical depth',(10,-5,6),(0,9,2.9),38)
world=bpy.data.worlds.new('Night reef');world.use_nodes=True;world.node_tree.nodes['Background'].inputs[0].default_value=(.008,.032,.041,1);world.node_tree.nodes['Background'].inputs[1].default_value=.45;s.world=world
def lamp(n,loc,target,power,col,size):
 d=bpy.data.lights.new(n,'AREA');d.energy=power;d.color=col;d.shape='DISK';d.size=size;o=bpy.data.objects.new(n,d);s.collection.objects.link(o);stage(o,loc,target)
lamp('Soft warm surface caustic',(-4,3,9),(0,9,3),1400,(1,.73,.48),7)
lamp('Teal water bounce',(4,8,5),(0,10,3),950,(.23,1,.92),6)
box('Dark distant seafloor',(0,20,-1.5),(65,64,.3),black)
box('Deep ocean gradient card',(0,25,5),(66,.15,32),mat('Dark turquoise blue',(.006,.033,.047),.6))
from math import sin,cos,pi
eye.data.lens=27
s.render.resolution_x=1440
s.render.resolution_y=900
s.cycles.samples=16
teal=mat('Active Mother of Pearl',(.03,.47,.35),1.0,.35)
mint=mat('Tourmaline Pearl Engraving',(.49,.96,.81),.75)
pale=mat('Quiet unpressed engraving',(.39,.57,.54),.6)
base=mat('Sea enamel key metal',(.029,.16,.17),.55,.56)
letter=mat("Black engraved lettering",(.002,.006,.007),.12,0);letter.node_tree.nodes.get("Principled BSDF").inputs["Specular IOR Level"].default_value=0
def title(body,x,z,size=.19,material=ink):return label(body,body,x,9.34,z,size,material)
def button(hand,name,x,z,r=.23,selected=False):
 y=9.8+.021*x*x+(.16 if r<.19 else 0)
 cyl(hand+' '+name+' brass seat',x,y,z,r*1.05,.40,gold)
 cyl(hand+' '+name+' inlay',x,y-.21,z,r*.87,.035,teal if selected else base)
 ring(hand+' '+name+' edge',x,y-.25,z,r*.9,edge if selected else foam,.015)
 tx=label(hand+' '+name+' key stamp',name,x,y-.27,z,.183 if r>=.19 else .123,letter if selected else pale)
 tx['saxophone_physical_key']=name;tx['engaged_in_D5']=selected
 return Vector((x,y,z))
title('S A X O P H O N E',0,5.42,.32)
title('FINGERING  /  TWO-HAND SCORE',0,5.02,.18)
title('LEFT HAND',-2.38,4.55,.25)
title('RIGHT HAND',2.38,4.55,.25)
title('D5',0,4.27,.46,warm); title('WRITTEN',0,3.95,.12)
title('OCT + B A G',0,3.49,.16,mint);title('F E D',0,3.22,.16,mint)
title('D4 = WITHOUT OCT',0,2.79,.13,pale); title('E4 = D4 MINUS RH D',0,2.52,.13,pale)
for x,hand,names in [(-2.38,'LH',['B','A','G']),(2.38,'RH',['F','E','D'])]:
 poly(hand+' brass stem',[(x,10.26,z) for z in (1.80,4.24)],gold,.078)
 for i,n in enumerate(names):
  z=3.93-.70*i
  button(hand,n,x,z,.282,True)
  for j in range(4):
   box('Fingering wave fleck',(x+(.38+.085*j)*(1 if x<0 else -1),9.98,z+.025*sin(j)),(.042,.048,.038),off)
button('LH','OCT',-3.01,4.03,.199,True)
button('LH','BIS Bb',-1.72,3.91,.194)
for hand,x,keys in [
 ('LH',-3.18,['P D','P Eb','P F']),
 ('LH',-1.62,['G#','LOW C#','LOW B','LOW Bb']),
 ('RH',3.18,['S Bb','S C','S E','HIGH F#']),
 ('RH',1.62,['LOW C','LOW Eb'])]:
 for i,n in enumerate(keys):button(hand,n,x,3.28-.43*i,.179)
def arrow(n,p,ang,l,m):
 x,y,z=p
 pts=[(x-l*cos(ang-.54),y,z-l*sin(ang-.54)),(x,y,z),(x-l*cos(ang+.54),y,z-l*sin(ang+.54))]
 poly(n,pts,m,.022)
for side,x0,x1 in [('LEFT',-4.31,-3.46),('RIGHT',4.31,3.46)]:
 points=[]
 for j in range(25):
  u=j/24; x=x0+(x1-x0)*u; z=3.82+.16*sin(pi*u)
  points.append((x,10.22,z))
 poly('Fish approach rail '+side,points,tide,.035)
 arrow('Cue movement head '+side,points[-1],0 if side=='LEFT' else pi,.12,mint)
 title('D5',x0,3.38,.165,mint)
import random
rng=random.Random(7)
for i in range(60):
 x=rng.uniform(-4.72,4.72);z=rng.choice([3.74,1.76])+rng.uniform(-.13,.13)
 if abs(x)<3.47 and z>2: continue
 box('Pixel sea foam',(x,10.27+rng.uniform(0,.44),z),(rng.uniform(.027,.079),.04,.025),foam)
source=out.parent/'aquatic-seven-rhythm/Seven-Ocean-Notes.blend'
with bpy.data.libraries.load(str(source),link=False) as (avail,load):
 load.objects=[next(n for n in avail.objects if n.startswith(a+' · ')) for a in ('小丑鱼',)]
template=load.objects[0]
for i,f in enumerate((template.copy(),template.copy())):
 s.collection.objects.link(f);f.name=('LH','RH')[i]+' fingering cue · voxel fish'
 f.data=f.data.copy()
 f.animation_data_clear()
 pts=[v.co.copy() for v in f.data.vertices]
 span=[(min(v[c] for v in pts),max(v[c] for v in pts)) for c in range(3)]
 q=.66/(span[0][1]-span[0][0])
 for v,p in zip(f.data.vertices,pts):
  v.co=((p.x-sum(span[0])/2)*q*(1 if i==0 else -1),p.z*q*1.3,(p.y-sum(span[1])/2)*q)
 for fr,dx in [(1,0),(20,.35),(40,.66)]:
  f.location=((-4.11+dx if i==0 else 4.11-dx),9.85,3.84+.14*sin(fr*.066))
  f.keyframe_insert('location',frame=fr)
 f['cue_written_note']='D5';f['handoff']='Approaches its own active key group.'
# A small visible round pointer guide for the chart's current technique instruction.
gx,gy,gz=0,9.45,1.66
for i in range(15):
 t=i*2*pi/15
 a=.034 if i%5 else .048
 box('Dotted mouse circle pin',(gx+.37*cos(t),gy,gz+.37*sin(t)),(a,.065,a),foam)
for t in (pi*.17,pi*1.33):
 arrow('Clockwise circle direction',(gx+.37*cos(t),gy-.047,gz+.37*sin(t)),t-pi/2,.11,warm)
title('TRACE',0,1.70,.13,mint)
title('CIRCLE',0,1.54,.13,mint)
title('VIBRATO  /  MOUSE SHAKE',3.00,1.30,.139,pale)
title('CROUCH  /  SOFT',-2.8,1.44,.145,pale)
title('STAND  /  STRONG',-2.8,1.17,.145,pale)
title('P  PALM     /     S  SIDE',3.0,1.02,.115,pale)
title('GUIDE APPEARS WHEN THE SCORE CALLS FOR THE GESTURE',0,.78,.115,ink)
s['note']='D5 example chart; fingers follow real key combination, not a grid of pitch pads. Not a manufacturer key inventory.'
s['controls']='Crouch soft, stand strong, mouse shake vibrato; prompted circle follow visible guide.'
s.frame_end=40;s.render.fps=24;s.frame_set(1);bpy.context.view_layer.update()
for o in s.objects:
 if o.type!='FONT': continue
 p=proj(s,eye,o.location)
 assert 0.06<=p.x<=.94 and .06<=p.y<=.94,(o.name,p[:])
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Saxophone-Real-Fingering.blend'))
s.render.filepath=str(out/'Saxophone-Real-Fingering.png');bpy.ops.render.render(write_still=True)
