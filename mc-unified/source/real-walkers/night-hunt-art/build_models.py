"""Original wearable kits over Minecraft 1.21.1's Alex and Steve geometry.
Run from this directory's repository; vanilla skins are loaded from the local game only.
"""
from pathlib import Path
import math,sys,zipfile,tempfile
import bpy
from mathutils import Vector
jar,out=map(Path,sys.argv[sys.argv.index('--')+1:])
out.mkdir(parents=True,exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
s=bpy.context.scene
U=1/16
def coll(n):
 c=bpy.data.collections.new(n);s.collection.children.link(c);return c
stage=coll('00 | Lighting and cameras')
def empty(c,n,pos=(0,0,0),par=None):
 o=bpy.data.objects.new(n,None);c.objects.link(o);o.parent=par;o.location=pos;o.empty_display_size=.035;return o
def mat(n,col,metal=0):
 m=bpy.data.materials.new(n);m.diffuse_color=(*col,1);m.use_nodes=True
 q=m.node_tree.nodes.get('Principled BSDF');q.inputs['Base Color'].default_value=(*col,1);q.inputs['Metallic'].default_value=metal;q.inputs['Roughness'].default_value=.78
 return m
pal={n:mat(n,c,m) for n,c,m in [
 ('Ink wool',(.055,.039,.063),0),('Plum shadow',(.102,.042,.071),0),('Oxblood underlay',(.29,.055,.072),0),
 ('Crimson binding',(.44,.083,.105),0),('Old silver',(.55,.54,.52),.47),('Ivory teeth',(.84,.73,.55),0),
 ('Briar canvas',(.17,.188,.123),0),('Petrol canvas',(.07,.185,.181),0),('Dry leather',(.235,.105,.051),0),
 ('Burnished bronze',(.58,.315,.115),.43),('Compass glass',(.33,.64,.33),.15),('Charcoal boots',(.038,.05,.055),0),
 ('Linen',(.53,.45,.313),0),('Raven black',(.087,.074,.095),0),('Crimson pupils',(.45,.022,.037),0)]}
def tex(who,red):
 with zipfile.ZipFile(jar) as z,tempfile.TemporaryDirectory() as tmp:
  path='assets/minecraft/textures/entity/player/'+('slim/alex.png' if who=='Alex' else 'wide/steve.png')
  f=Path(tmp)/(who+'.png');f.write_bytes(z.read(path));i=bpy.data.images.load(str(f))
  i.name=who+(' | Crimson eyes' if red else ' | Vanilla reference')
  if red:
   pix=list(i.pixels[:]);W,H=map(int,i.size)
   # Verified local Minecraft 1.21.1 textures: both have pupil pixels on atlas row 12.
   y=12
   for x in (10,13):
    idx=((H-1-y)*W+x)*4
    pix[idx:idx+4]=[.68,.044,.084,1]
   i.pixels[:]=pix;i.save()
  i.pack()
 m=mat(i.name,(.4,.35,.28))
 p=m.node_tree.nodes.get('Principled BSDF');t=m.node_tree.nodes.new('ShaderNodeTexImage');t.image=i;t.interpolation='Closest'
 m.node_tree.links.new(t.outputs['Color'],p.inputs['Base Color'])
 if red:
  mask=bpy.data.images.new(who+' | Eye emissive mask, 2 pixels',64,64,alpha=False)
  mask.colorspace_settings.name='Non-Color'
  pixels=[c for _ in range(64*64) for c in (0.0,0.0,0.0,1.0)]
  for x in (10,13):
   idx=((63-12)*64+x)*4
   pixels[idx:idx+4]=[.68,.018,.03,1]
  mask.pixels[:]=pixels;mask.pack()
  emit=m.node_tree.nodes.new('ShaderNodeTexImage');emit.image=mask;emit.interpolation='Closest';emit.label='Only the two pupil pixels'
  m.node_tree.links.new(emit.outputs['Color'],p.inputs['Emission Color'])
  p.inputs['Emission Strength'].default_value=.85
 return m
def mesh(c,par,n,verts,faces,material,uvs=None):
 me=bpy.data.meshes.new(n);me.from_pydata(verts,[],faces);me.update();me.materials.append(material)
 if uvs:
  uv=me.uv_layers.new(name='Minecraft skin atlas')
  for f,coords in zip(me.polygons,uvs):
   for li,v in zip(f.loop_indices,coords):uv.data[li].uv=v
 o=bpy.data.objects.new(n,me);c.objects.link(o);o.parent=par;return o
def skinbox(c,par,n,x,y,z,w,d,h,u,v,material):
 # X across, Y into the set, Z upwards. Atlas net uses width, depth, height.
 vv=[(x,y,z),(x+w,y,z),(x+w,y+d,z),(x,y+d,z),(x,y,z+h),(x+w,y,z+h),(x+w,y+d,z+h),(x,y+d,z+h)]
 ff=[(5,4,0,1),(2,3,7,6),(0,4,7,3),(1,0,3,2),(5,1,2,6),(4,5,6,7)]
 # The net below matches the Java PlayerModel UV order.
 vv=[(x,y,z+h),(x+w,y,z+h),(x+w,y,z),(x,y,z),(x,y+d,z+h),(x+w,y+d,z+h),(x+w,y+d,z),(x,y+d,z)]
 fuv=[(u+d,v,u+d+w,v+d),(u+d+w,v+d,u+d+w+w,v),(u,v+d,u+d,v+d+h),
      (u+d,v+d,u+d+w,v+d+h),(u+d+w,v+d,u+d+w+d,v+d+h),(u+d+w+d,v+d,u+d+w+d+w,v+d+h)]
 uv=[[(X/64,1-Y0/64),(X0/64,1-Y0/64),(X0/64,1-Y/64),(X/64,1-Y/64)] for X0,Y0,X,Y in fuv]
 o=mesh(c,par,n,[tuple(q*U for q in v) for v in vv],ff,material,uv)
 o['body_units_pixels']=[w,h,d];return o
def box(c,parent,n,b,material):
 x,y,z,w,d,h=b
 a,b,k=x+w,y+d,z+h
 vv=[(x,y,z),(a,y,z),(a,b,z),(x,b,z),(x,y,k),(a,y,k),(a,b,k),(x,b,k)]
 return mesh(c,parent,n,[tuple(q*U for q in v) for v in vv],[(3,2,1,0),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7),(4,5,6,7)],pal[material] if isinstance(material,str) else material)
def fang(c,head,x):
 y=-4.18
 vs=[(x-.46,y,-6.43),(x+.46,y,-6.43),(x,y,-7.43),(x-.46,y+.24,-6.43),(x+.46,y+.24,-6.43),(x,y+.24,-7.43)]
 # Local face origin is the lower edge of the head. Convert the short downward prism.
 vs=[(a*U,b*U,(z+8)*U) for a,b,z in vs]
 mesh(c,head,'Small canine tooth',vs,[(0,2,1),(3,4,5),(0,1,4,3),(1,2,5,4),(2,0,3,5)],pal['Ivory teeth'])
def model(role,who,x):
 vamp=role=='Vampire'; slim=who=='Alex'; arms=3 if slim else 4
 c=coll(role+' / '+who); root=empty(c,role+' '+who+' / root',(x,0,0))
 root['body_style']='slim / 3 px arms' if slim else 'wide / 4 px arms'
 root['stage']='01 normal form';root['scale']='16 px = 1 block'
 m=tex(who,vamp)
 head=empty(c,'head • vanilla pivot',(0,0,24*U),root)
 torso=empty(c,'body • vanilla pivot',(0,0,24*U),root)
 skinbox(c,head,'Head • 8×8×8',-4,-4,0,8,8,8,0,0,m)
 skinbox(c,torso,'Torso • 8×12×4',-4,-2,-12,8,4,12,16,16,m)
 skirt='Ink wool' if vamp else 'Petrol canvas'
 for side in (-1,1):
  ar=empty(c,('right' if side==-1 else 'left')+'_arm • vanilla pivot',(side*5*U,0,(21.5 if slim else 22)*U),root)
  xx=-(arms-1) if side==-1 else -1; u,v=(40,16) if side==-1 else (32,48)
  skinbox(c,ar,'Vanilla arm',xx,-2,-10,arms,4,12,u,v,m)
  box(c,ar,'Independent sleeve',(xx-.12,-2.1,-7,arms+.24,4.2,9.25),skirt)
  box(c,ar,'Cuff trim',(xx-.19,-2.16,-7.12,arms+.38,4.33,.8),'Oxblood underlay' if vamp else 'Dry leather')
  le=empty(c,('right' if side==-1 else 'left')+'_leg • vanilla pivot',(side*1.9*U,0,12*U),root)
  u,v=(0,16) if side==-1 else (16,48)
  skinbox(c,le,'Vanilla leg',-2,-2,-12,4,4,12,u,v,m)
  box(c,le,'Trousers',(-2.10,-2.08,-8.5,4.2,4.17,8.55),'Raven black' if vamp else 'Briar canvas')
  box(c,le,'Boots',(-2.15,-2.3,-12,4.3,4.46,5),'Charcoal boots')
  box(c,le,'Boot seam',(-1.85,-2.34,-8.5,3.7,.09,.52),'Plum shadow' if vamp else 'Dry leather')
 box(c,torso,'Close-fitted jacket',(-4.10,-2.12,-12,8.2,4.24,12.24),skirt)
 if vamp:
  for i,x in enumerate((-3.4,3.4),1):
   smoke=empty(c,f'FX anchor {i} | back smoke', (x*U,2.9*U,-2.6*U),torso)
   smoke['contract']='attachment point only; runtime smoke not included in this scene'
  fang(c,head,-1.55);fang(c,head,1.55)
  for side in (-1,1):
   x=side
   box(c,torso,'Split lapel',(x*1.45-.45,-2.25,-5.8,1.1,.18,5.3),'Oxblood underlay')
   box(c,torso,'Collar wing',(-3.9 if x<0 else 3.0,.50,-.28,.9,2.35,3.4),'Plum shadow')
   box(c,torso,'Collar binding',(-3.95 if x<0 else 3.0,.5,2.95,.96,2.39,.22),'Crimson binding')
   box(c,torso,'Coat tail',(-3.85 if x<0 else .55,1.95,-15.6,3.3,.5,4.4),'Ink wool')
  cape=empty(c,'Independent short mantle',(0,2.7*U,-.3*U),torso)
  for j,(w,deep,thick) in enumerate([(10,0,.7),(10,1,.8),(10,2,.7),(9,3,.8),(9,4,.75),(8,5,.72)]):
   box(c,cape,'Mantle shell %d'%j,(-w/2,deep*.62,-2.0*(j+1),w,thick,2.13),'Plum shadow' if j%2==0 else 'Ink wool')
   box(c,cape,'Mantle lining %d'%j,(-w/2+.21,deep*.62-.19,-2.0*(j+1)+.04,w-.42,.22,1.99),'Oxblood underlay')
   if j==5:box(c,cape,'Hand-stitched hem',(-w/2,deep*.62+thick,-12.03,w,.13,.42),'Crimson binding')
  box(c,torso,'Silver clasp',(-.65,-2.46,-3.35,1.3,.32,1.02),'Old silver')
  for z in (-4.65,-6.1,-7.55):box(c,torso,'Small silver fastener',(-.24,-2.27,z,.48,.20,.42),'Old silver')
 else:
  box(c,torso,'Canvas shoulder mantle',(-4.25,-2.14,-2.5,8.5,4.33,2.63),'Briar canvas')
  for j in range(7):
   box(c,torso,'Stitched cross-body strap',(-3.25+j*.85,-2.33,-2-j*1.12,1.10,.23,1.36),'Dry leather')
  box(c,torso,'Waist belt',(-4.22,-2.27,-9.8,8.44,4.54,1.3),'Dry leather')
  box(c,torso,'Linen tabard',(-2.10,-2.23,-12,3,.14,2.1),'Linen')
  box(c,torso,'Field bag',(-3.68,2.05,-8.6,7.36,2.15,5.5),'Dry leather')
  box(c,torso,'Field bag flap',(-3.83,4.05,-6.15,7.66,.47,2.0),'Briar canvas')
  for x0 in (-2.47,1.95):
   box(c,torso,'Bag strap',(x0,4.37,-8.4,.64,.15,4.3),'Dry leather')
   box(c,torso,'Copper closure',(x0-.12,4.55,-6.3,.88,.27,.78),'Burnished bronze')
  box(c,torso,'Belt pouches',(1.9,-2.53,-12.3,2.15,.8,2.85),'Dry leather')
  box(c,torso,'Compass case',(-3.68,-2.99,-10.42,1.98,.72,1.7),'Burnished bronze')
  box(c,torso,'Compass face',(-3.43,-3.06,-10.2,1.5,.10,1.22),'Compass glass')
  box(c,torso,'Compass needle',(-2.78,-3.15,-10.05,.19,.10,.89),'Linen')
for role,who,x in [('Vampire','Steve',-1.77),('Vampire','Alex',-.62),('Hunter','Steve',.62),('Hunter','Alex',1.77)]:model(role,who,x)
def point(o,v):o.rotation_euler=(Vector(v)-o.location).to_track_quat('-Z','Y').to_euler()
floor=mat('Slate studio',(.104,.137,.167))
box(stage,None,'Slate ground',(-100,-100,-2,200,200,1),floor)
for x in (-1.77,-.62,.62,1.77):
 box(stage,None,'Matching voxel plinth',(x*16-7.4,-6.45,-1.2,14.8,12.9,1.2),mat('Basalt plinth',(.153,.174,.205)))
def label(name,x):
 cu=bpy.data.curves.new(name,'FONT');cu.body=name;cu.size=.15;cu.align_x='CENTER';cu.extrude=.0005;cu.materials.append(mat('Ivory text',(.55,.62,.67)))
 o=bpy.data.objects.new(name,cu);stage.objects.link(o);o.location=(x,-.68,.024);o.rotation_euler=(math.pi/2,0,0)
for name,x in [('STEVE',-1.77),('ALEX',-.62),('STEVE',.62),('ALEX',1.77)]:label(name,x)
def lamp(name,power,col,loc,size):
 ld=bpy.data.lights.new(name,'AREA');ld.energy=power;ld.color=col;ld.shape='DISK';ld.size=size
 o=bpy.data.objects.new(name,ld);stage.objects.link(o);o.location=loc;point(o,(0,0,.95))
lamp('Warm softbox',570,(1,.82,.67),(-4,-4,6),5)
lamp('Soft blue fill',410,(.72,.85,1),(4,-3,4),4)
lamp('Back rim',560,(.75,.84,1),(0,4,5),3)
s.world=bpy.data.worlds.new('Blue hour');s.world.use_nodes=True
s.world.node_tree.nodes['Background'].inputs[0].default_value=(.22,.24,.29,1)
s.world.node_tree.nodes['Background'].inputs[1].default_value=.45
def camera(n,loc,aim,scale):
 cd=bpy.data.cameras.new(n);cd.type='ORTHO';cd.ortho_scale=scale;o=bpy.data.objects.new(n,cd);stage.objects.link(o);o.location=loc;point(o,aim);return o
front=camera('01 / Front',(.25,-11,4.1),(0,0,.93),5.16)
back=camera('02 / Rear',(2,10,4.6),(0,0,.95),5.22)
detail=camera('03 / Vampire face close',(-.95,-7,2.7),(-1.20,0,1.54),2.25)
s.camera=front;s.render.engine='CYCLES';s.cycles.samples=24;s.cycles.use_denoising=False
s.render.resolution_x=1400;s.render.resolution_y=840;s.render.resolution_percentage=100
s.render.threads_mode='FIXED';s.render.threads=8
for scr in bpy.data.screens:
 for a in scr.areas:
  if a.type=='VIEW_3D':a.spaces.active.region_3d.view_perspective='CAMERA'
bpy.context.preferences.filepaths.save_version=0
s['Geometry contract']='Six native Steve/Alex pivots, 8×8×8 heads, 4/3 px arms; editable clothing modules.'
bpy.ops.wm.save_as_mainfile(filepath=str(out/'吸血鬼与猎人-Steve与Alex.blend'),compress=True)
for cam,n in [(front,'四人正面'),(back,'四人背面'),(detail,'红瞳与尖牙特写')]:
 s.camera=cam;s.render.filepath=str(out/(n+'.png'));bpy.ops.render.render(write_still=True)
