import bpy,math
from mathutils import Vector
from pathlib import Path
D=Path(__file__).resolve().parent
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene;s.render.engine='CYCLES';s.cycles.samples=14;s.cycles.transparent_max_bounces=12;s.cycles.use_denoising=False
s.render.resolution_x=1040;s.render.resolution_y=800;s.render.resolution_percentage=100;s.render.threads_mode='FIXED';s.render.threads=6
s.view_settings.view_transform='AgX'
s.world.use_nodes=True;bg=s.world.node_tree.nodes.get('Background');bg.inputs[0].default_value=(.064,.093,.14,1);bg.inputs[1].default_value=.55
unit=.079
def skinmat(name,layer):
 mat=bpy.data.materials.new(name+('｜外层灵雾' if layer else '｜原皮内层'));mat.use_nodes=True
 t=mat.node_tree;t.nodes.clear();link=t.links.new
 def num(op,a,b=None):
  n=t.nodes.new('ShaderNodeMath');n.operation=op
  for p,val in enumerate((a,b)):
   if val is not None:
    if isinstance(val,(float,int)):n.inputs[p].default_value=val
    else:link(val,n.inputs[p])
  return n.outputs[0]
 o=t.nodes.new('ShaderNodeOutputMaterial');tex=t.nodes.new('ShaderNodeTexImage');tex.interpolation='Closest'
 image=bpy.data.images.get(name.lower()+'.png') or bpy.data.images.load(str(D/(name.lower()+'.png')))
 if not image.packed_file:image.pack()
 tex.image=image
 g=t.nodes.new('ShaderNodeNewGeometry')
 pos=t.nodes.new('ShaderNodeSeparateXYZ');link(g.outputs['Position'],pos.inputs[0])
 fade=t.nodes.new('ShaderNodeMapRange');fade.clamp=True;fade.interpolation_type='SMOOTHERSTEP'
 link(pos.outputs['Z'],fade.inputs['Value'])
 for k,v in [('From Min',.03),('From Max',2.05),('To Min',.34),('To Max',.81 if not layer else .63)]:fade.inputs[k].default_value=v
 facing=t.nodes.new('ShaderNodeLayerWeight');facing.inputs['Blend'].default_value=.44
 rim=num('POWER',facing.outputs['Facing'],3.3)
 body=num('ADD',fade.outputs[0],num('MULTIPLY',rim,.12 if not layer else .20))
 above=num('MULTIPLY',tex.outputs['Alpha'],num('SUBTRACT',1,g.outputs['Backfacing']))
 alpha=num('MULTIPLY',body,above)
 tint=t.nodes.new('ShaderNodeMixRGB');tint.inputs[0].default_value=.18;link(tex.outputs['Color'],tint.inputs[1]);tint.inputs[2].default_value=(.21,.71,.80,1)
 col=t.nodes.new('ShaderNodeMixRGB');col.inputs[2].default_value=(.25,.88,1.,1)
 link(tint.outputs[0],col.inputs[1]);link(num('MULTIPLY',rim,.60),col.inputs[0])
 glow=t.nodes.new('ShaderNodeEmission');link(col.outputs[0],glow.inputs['Color'])
 link(num('ADD',.74,num('MULTIPLY',rim,1.15)),glow.inputs['Strength'])
 trans=t.nodes.new('ShaderNodeBsdfTransparent');mix=t.nodes.new('ShaderNodeMixShader')
 link(alpha,mix.inputs[0]);link(trans.outputs[0],mix.inputs[1]);link(glow.outputs[0],mix.inputs[2]);link(mix.outputs[0],o.inputs[0])
 return mat,image
def solid(n,rgb,emit=0):
 m=bpy.data.materials.new(n);m.use_nodes=True;p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Base Color'].default_value=(*rgb,1);p.inputs['Roughness'].default_value=.66
 p.inputs['Emission Color'].default_value=(*rgb,1);p.inputs['Emission Strength'].default_value=emit
 return m
cap=solid('裂面 · 微亮青灰',(.10,.43,.52),.14)
nt=cap.node_tree;out=nt.nodes.get('Material Output');old=nt.nodes.get('Principled BSDF')
tr=nt.nodes.new('ShaderNodeBsdfTransparent');mm=nt.nodes.new('ShaderNodeMixShader');mm.inputs[0].default_value=.22
nt.links.new(tr.outputs[0],mm.inputs[1]);nt.links.new(old.outputs[0],mm.inputs[2]);nt.links.new(mm.outputs[0],out.inputs[0]);floor=solid('环境 · 深雾蓝',(.019,.029,.046))
SIDES=((-1,0,0),(0,-1,0),(1,0,0),(0,1,0),(0,0,1),(0,0,-1))
CORNERS=(
 ((0,0,0),(0,0,1),(0,1,1),(0,1,0)),
 ((0,0,0),(1,0,0),(1,0,1),(0,0,1)),
 ((1,0,0),(1,1,0),(1,1,1),(1,0,1)),
 ((0,1,0),(0,1,1),(1,1,1),(1,1,0)),
 ((0,0,1),(1,0,1),(1,1,1),(0,1,1)),
 ((0,0,0),(0,1,0),(1,1,0),(1,0,0)))
def partmesh(name,pos,dim,origin,skin,clipped,mirror,outer=False):
 w,d,h=dim;u,v=origin
 # Irregular partial edge recession only. The center of each hand/boot stays attached.
 def stop(x,y):
  if not clipped:return 0
  xx=w-1-x if mirror else x
  if clipped=='hand':return ((3,2,1,0) if xx==0 else (1,0,0,0) if xx==1 else (0,0,0,2))[y]
  return ((2,2,1,0) if xx==0 else (1,0,0,0) if xx==1 else (0,0,0,1))[y]
 cells={(x,y,z) for x in range(w) for y in range(d) for z in range(stop(x,y),h)}
 vs=[];fs=[];tex=[];mi=[]
 img=skin[1].pixels[:]
 def uv(k,x,y,z):
  if k==0:return u+d-y,v+d+h-z
  if k==1:return u+d+x,v+d+h-z
  if k==2:return u+d+w+y,v+d+h-z
  if k==3:return u+2*d+w+w-x,v+d+h-z
  if k==4:return u+d+x,v+d-y
  return u+d+w+x,v+y
 for x,y,z in sorted(cells):
  for k,(a,b,c) in enumerate(SIDES):
   adj=(x+a,y+b,z+c)
   if adj in cells:continue
   cut=0<=adj[0]<w and 0<=adj[1]<d and 0<=adj[2]<h
   if outer and cut:continue
   corners=[(x+dx,y+dy,z+dz) for dx,dy,dz in CORNERS[k]]
   mapped=[uv(k,*q) for q in corners]
   if outer:
    px=min(i for i,j in mapped);py=min(j for i,j in mapped)
    if img[4*((63-py)*64+px)+3]<.5:continue
   margin=.17 if outer else 0
   j=len(vs)
   for xx,yy,zz in corners:vs.append(((xx-w/2+a*margin)*unit,(yy-d/2+b*margin)*unit,(zz-h/2+c*margin)*unit))
   fs.append((j,j+1,j+2,j+3));tex.append(mapped);mi.append(int(cut))
 mesh=bpy.data.meshes.new(name);mesh.from_pydata(vs,[],fs);mesh.update()
 ob=bpy.data.objects.new(name,mesh);s.collection.objects.link(ob);ob.location=pos;ob.visible_shadow=False
 mesh.materials.append(skin[0]);mesh.materials.append(cap)
 uvmap=mesh.uv_layers.new()
 for p,coords,m in zip(mesh.polygons,tex,mi):
  p.material_index=m
  for li,(xx,yy) in zip(p.loop_indices,coords):uvmap.data[li].uv=(xx/64,1-yy/64)

def node(n,loc):
 o=bpy.data.objects.new(n,None);s.collection.objects.link(o);o.location=loc;return o
def figure(label,name,loc,scale,main=False):
 j=1 if name=='Alex' else 0;arm=4-j;off=(4+arm/2)*unit
 group=node(label,loc);group.scale=(scale,)*3
 skins=[skinmat(name,False),skinmat(name,True)]
 for part,pos,sz,uv,ouv in [
  ('Head',(0,0,28*unit),(8,8,8),(0,0),(32,0)),('Body',(0,0,18*unit),(8,4,12),(16,16),(16,32)),
  ('Right arm',(-off,0,18*unit),(arm,4,12),(40,16),(40,32)),('Left arm',(off,0,18*unit),(arm,4,12),(32,48),(48,48)),
  ('Right leg',(-2*unit,0,6*unit),(4,4,12),(0,16),(0,32)),('Left leg',(2*unit,0,6*unit),(4,4,12),(16,48),(0,48))]:
  anchor=node(label+' · '+part,pos);anchor.parent=group
  for k in range(2):
   n=label+' / '+part+f' / {k}';partmesh(n,(0,0,0),sz,ouv if k else uv,skins[k],None,False,bool(k))
   bpy.data.objects[n].parent=anchor
  for f in (1,13,25,37,49,61,73):
   p=math.tau*(f-1)/72;sign=-1 if part.startswith('Right') else 1
   if main:
    if part=='Right arm':
     anchor.rotation_euler=(.27,.04,-.10)
    elif part=='Head':anchor.rotation_euler=(.035,.03*math.sin(p),-.06)
    else:anchor.rotation_euler=(0,0,0)
   else:
    if part=='Head':anchor.rotation_euler=(.17*math.sin(p+.5),.05*math.sin(p),.42*math.sin(p+(.4 if j else -.65)))
    elif part=='Body':anchor.rotation_euler=(.035*math.sin(p),.016*math.sin(p+1),0)
    else:anchor.rotation_euler=(sign*(.31+.09*j)*math.sin(p+(.6 if j else 0)),sign*.10*math.sin(p+1),sign*.10)
   anchor.keyframe_insert(data_path='rotation_euler',frame=f)
 return group
main=figure('Rank V · Ferryman','Steve',(0,0,0),1,True)
left=figure('Bound spirit · Alex','Alex',(-1.11,.38,1.53),.29)
right=figure('Bound spirit · Steve','Steve',(1.08,.52,1.38),.31)
iron=solid('Forged iron | graphite',(.023,.029,.034));bone=solid('Torso clasp | aged bronze',(.24,.16,.078))
glow=solid('Captured light spirit | sea glass',(.09,.73,.86),2.8)
glow2=solid('Soul pale core',(.37,.90,1),3.5)
def box(n,loc,sz,m,ang=0):
 bpy.ops.mesh.primitive_cube_add(size=1,location=loc);o=bpy.context.object;o.name=n;o.dimensions=sz;o.rotation_euler.z=ang;o.data.materials.append(m);return o
x,y,z=-.64,-.50,.78
box('Cage bottom plate',(x,y,z-.25),(.36,.36,.058),iron);box('Cage top plate',(x,y,z+.24),(.37,.37,.058),iron)
box('Cage stepped top',(x,y,z+.285),(.26,.26,.046),iron)
for dx in (-.157,.157):
 for dy in (-.157,.157):box('Corner post',(x+dx,y+dy,z),(.048,.048,.48),iron)
for t in (-.061,.061):
 for k in (-1,1):
  box('Iron cage vertical',(x+t,y+k*.168,z),(.025,.033,.42),iron)
  box('Iron cage vertical',(x+k*.168,y+t,z),(.033,.025,.42),iron)
for dx in (-.075,.075):box('Pickup loop',(x+dx,y,z+.373),(.033,.039,.128),iron)
box('Grip at Ferryman hand',(x,y,z+.431),(.175,.041,.036),iron)
box('Captured soul head',(x+.016,y-.033,z+.072),(.119,.101,.105),glow2)
box('Captured soul torso',(x,y,z-.015),(.10,.064,.105),glow)
for a in (-1,1):box('Captured soul arm',(x+a*.070,y-.015,z-.012),(.035,.045,.094),glow)
box('Captured soul faded tail',(x-.022,y+.02,z-.101),(.055,.055,.088),glow)
box('Cage lock and latch',(x+.131,y-.192,z+.02),(.077,.042,.090),bone)
def light(n,xyz,c,e,sz):
 bpy.ops.object.light_add(type=('POINT' if sz<0 else 'AREA'),location=xyz);o=bpy.context.object;o.name=n;o.data.energy=e;o.data.color=c
 if sz>0:o.data.size=sz;o.rotation_euler=(Vector((0,0,1.48))-o.location).to_track_quat('-Z','Y').to_euler()
light('Caged soul cast',(x,y-.026,z),(.18,.77,1),12,-1)
light('Soft front',(-4,-5,5),(.74,.86,1),700,4)
light('Rim light',(2,3,4),(.26,.68,.93),570,3)
for j,sh in enumerate((left,right)):
 side=-1 if not j else 1
 clasp=Vector((side*.29,.09,1.04));box('Belt anchor',(clasp.x,clasp.y,clasp.z),(.115,.09,.085),bone)
 links=[]
 for k in range(12):
  o=box('Tether | forged oval',clasp,(.07,.042,.117),iron)
  # Remove center volume: a closed rectangular loop, alternating orientation.
  vs=[];faces=[]
  for w,h,x0,z0 in ((.055,.010,0,-.042),(.055,.010,0,.042),(.010,.076,-.029,0),(.010,.076,.029,0)):
   b=len(vs);vs.extend((x0+((i&1)-.5)*w,((i>>1&1)-.5)*.018,z0+((i>>2&1)-.5)*h) for i in range(8))
   faces.extend(tuple(b+q for q in face) for face in ((0,2,3,1),(4,5,7,6),(0,1,5,4),(1,3,7,5),(3,2,6,7),(2,0,4,6)))
  m=bpy.data.meshes.new('Open chain link');m.from_pydata(vs,[],faces);m.materials.append(iron);o.data=m;o.scale=(1,1,1);o.rotation_mode='QUATERNION';links.append(o)
 for f in (1,13,25,37,49,61,73):
  p=math.tau*(f-1)/72+j*1.8
  sh.location=(side*(1.06+.07*math.sin(p)),.48+.135*math.cos(p),1.40+.12*math.sin(p-.27)+.11*(1-j))
  sh.rotation_euler=(.08*math.cos(p),.08*math.sin(p),side*.09+.12*math.sin(p))
  for key in ('location','rotation_euler'):sh.keyframe_insert(data_path=key,frame=f)
  target=Vector(sh.location)+Vector((.10*side,-.06,.37))
  def c(u):return clasp.lerp(target,u)+Vector((0,-.095*math.sin(math.pi*u),-.30*math.sin(math.pi*u)))
  for k,o in enumerate(links):
   a,b=c(k/12),c((k+1)/12);o.location=(a+b)/2
   o.rotation_quaternion=(b-a).to_track_quat('Z','Y')
   from mathutils import Quaternion
   o.rotation_quaternion=o.rotation_quaternion@Quaternion((0,0,1),math.pi/2*(k%2))
   o.scale.z=(b-a).length/.090*1.048
   for key in ('location','rotation_quaternion','scale'):o.keyframe_insert(data_path=key,frame=f)
ground=solid('Slate backdrop',(.024,.039,.057))
bpy.ops.mesh.primitive_plane_add(size=200,location=(0,0,-.075));bpy.context.object.data.materials.append(ground)
def cam(n,xyz,focus,width):
 bpy.ops.object.camera_add(location=xyz);o=bpy.context.object;o.name=n;o.rotation_euler=(Vector(focus)-o.location).to_track_quat('-Z','Y').to_euler();o.data.type='ORTHO';o.data.ortho_scale=width;return o
a=cam('Rank V front',(-3.6,-12,3.4),(0,0,1.32),4.45)
b=cam('Cage detail',(1.56,-7,2.45),(x,y,z),1.25)
s.frame_start=1;s.frame_end=72;s.render.fps=24;s.frame_set(18);s.camera=a
s['Direction']='Rank V only. Existing selected references F01/F10. Iron soul-catching cage exterior plus two separate tethered spirits. No gameplay or mod changes.'
for screen in bpy.data.screens:
 for ar in screen.areas:
  if ar.type=='VIEW_3D':ar.spaces.active.region_3d.view_perspective='CAMERA'
bpy.ops.wm.save_as_mainfile(filepath=str(D/'五阶引渡人-铁笼与双魂.blend'),compress=True)
for name,c in [('main',a),('cage',b)]:
 s.camera=c;s.render.filepath=str(D/(name+'.png'));bpy.ops.render.render(write_still=True)
