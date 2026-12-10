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
positions=[i*1.14-3.42 for i in range(7)]
def arc(x):return 9.9+.026*x*x
for j in range(4):
 pts=[]
 for i in range(100):
  x=-4.18+8.36*i/99;y=arc(x)+.39+j*.27;z=1.36+j*.62+.105*math.sin(x*.84+j)
  pts.append((x,y,z))
 poly('Wave filigree %d'%j,pts,tide if j%2 else blue,.025 if j else .045)
rng=random.Random(4)
for i in range(82):
 x=rng.uniform(-4.05,4.05);z=rng.choice([1.75,3.40])+rng.uniform(-.15,.15)
 if rng.random()<.55 and abs(x)<2.65: continue
 o=box('Sparse voxel foam',(x,arc(x)+.9,z),(rng.uniform(.028,.10),.035,.030),foam)
def cup(note,x,z,raised):
 dep=.28 if raised else 0;y=arc(x)-dep;r=.303 if raised else .375; active=note=='C#'
 cyl(note+' rear brass barrel',x,y,z,r*1.02,.49,gold)
 cyl(note+' front cavity',x,y-.251,z,r*.83,.018,shade)
 ring(note+' bevel',x,y-.265,z,r*.95,warm if active else edge,.042)
 ring(note+' countersink',x,y-.273,z,r*.69,off if active else blue,.014)
 label(note+' stamp',note+'4',x,y-.287,z,.217 if raised else .233,warm if active else ink)
 box(note+' brace',(x,y+.17,z-.35),(.13,.44,.41),tide)
 h=bpy.context.scene.objects.get(note+' rear brass barrel');h['written_pitch']=note+'4';h['raised_accidental']=raised
 return (x,y,z)
for i,n in enumerate('C D E F G A B'.split()):cup(n,positions[i],2.48,False)
for i,n in [(0,'C#'),(1,'D#'),(3,'F#'),(4,'G#'),(5,'A#')]:cup(n,(positions[i]+positions[i+1])/2,3.20,True)
label('Saxophone title','S A X O P H O N E',0,10.18,4.21,.32,ink)
label('Written tuning indication','CHROMATIC   /   WRITTEN PITCH',0,10.14,3.79,.155,ink)
label('Active octave marker','OCTAVE   4',0,10.14,1.88,.19,ink)
label('Control line 1','WHEEL  /  OCTAVE      +      HOLD LMB  /  BREATH',0,10.06,1.22,.181,ink)
label('Control line 2','AIM TO CHANGE NOTES     /     RELEASE & HOLD TO RE-ARTICULATE',0,10.06,.90,.145,ink)
# Euclidean reach cursor lies on camera→C# ray, slightly closer than the cup.
loc=Vector((positions[0]+.57,arc(positions[0]+.57)-.64,3.20))
ray=loc-eye.location
c=eye.location+ray*.92
for a,b in [(0,47),(90,137),(180,227),(270,317)]:
 p=[(c.x+.43*math.cos(math.radians(t)),c.y,c.z+.43*math.sin(math.radians(t))) for t in range(a,b+1,4)]
 poly('Breath target aperture',p,warm,.017)
source=out.parent/'aquatic-seven-rhythm/Seven-Ocean-Notes.blend'
if source.exists():
 with bpy.data.libraries.load(str(source),link=False) as (avail,load):
  load.objects=[next(n for n in avail.objects if n.startswith('小丑鱼 · '))]
 f=load.objects[0];s.collection.objects.link(f);f.name='Selected C#4 breath – approved voxel fish'
 f.animation_data_clear(); coords=[v.co.copy() for v in f.data.vertices]
 lo=[min(v[i] for v in coords) for i in range(3)];hi=[max(v[i] for v in coords) for i in range(3)]
 q=.65/(hi[0]-lo[0])
 for v,v0 in zip(f.data.vertices,coords):v.co=((v0.x-(lo[0]+hi[0])/2)*q,v0.z*q*1.4,(v0.y-(lo[1]+hi[1])/2)*q)
 f.location=(loc.x+.03,loc.y-.35,3.68)
 for fr,delta,tilt in [(1,0,0),(24,.13,.1),(48,0,0),(72,-.13,-.10),(96,0,0)]:
  f.location.z=3.68+delta; f.rotation_euler.y=tilt
  f.keyframe_insert('location',frame=fr);f.keyframe_insert('rotation_euler',frame=fr)
s['spec']='Seven natural + five raised chromatic accidentals, directly ahead in 3D; written pitch C#4; one octave at a time.'
s['controls']='Mouse wheel octave, hold LMB breath, change aim legato, release & hold rearticulate'
s.frame_end=96;s.render.fps=24;s.frame_set(1);bpy.context.view_layer.update()
for obj in [o for o in s.objects if ' stamp' in o.name]:
 p=proj(s,eye,obj.location);assert .06<p.x<.94 and .11<p.y<.9,(obj.name,p[:])
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Aquatic-Saxophone-Panel.blend'))
s.render.filepath=str(out/'Saxophone-Player-Eye.png');bpy.ops.render.render(write_still=True)
s.camera=side;s.render.resolution_percentage=65;s.render.filepath=str(out/'Saxophone-Depth-Proof.png');bpy.ops.render.render(write_still=True)
