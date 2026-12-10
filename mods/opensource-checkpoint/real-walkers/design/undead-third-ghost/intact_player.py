import bpy,math
from mathutils import Vector
from pathlib import Path
D=Path(__file__).resolve().parent
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene;s.render.engine='CYCLES';s.cycles.samples=16;s.cycles.use_denoising=False
s.render.resolution_x=1040;s.render.resolution_y=800;s.render.resolution_percentage=100;s.render.threads_mode='FIXED';s.render.threads=6
s.view_settings.view_transform='AgX'
s.world.use_nodes=True;bg=s.world.node_tree.nodes.get('Background');bg.inputs[0].default_value=(.064,.093,.14,1);bg.inputs[1].default_value=.55
unit=.079
def skinmat(name,layer):
 mat=bpy.data.materials.new(name+('｜外层' if layer else '｜内层'));mat.use_nodes=True
 t=mat.node_tree;t.nodes.clear()
 o=t.nodes.new('ShaderNodeOutputMaterial');tex=t.nodes.new('ShaderNodeTexImage');tex.interpolation='Closest'
 image=bpy.data.images.get(name.lower()+'.png') or bpy.data.images.load(str(D/(name.lower()+'.png')))
 if not image.packed_file:image.pack()
 tex.image=image
 pb=t.nodes.new('ShaderNodeBsdfPrincipled');pb.inputs['Roughness'].default_value=.58
 t.links.new(tex.outputs['Color'],pb.inputs['Base Color']);t.links.new(tex.outputs['Color'],pb.inputs['Emission Color']);pb.inputs['Emission Strength'].default_value=.34
 trans=t.nodes.new('ShaderNodeBsdfTransparent')
 mix=t.nodes.new('ShaderNodeMixShader');mul=t.nodes.new('ShaderNodeMath');mul.operation='MULTIPLY';mul.inputs[1].default_value=.73 if layer else .71
 t.links.new(tex.outputs['Alpha'],mul.inputs[0]);t.links.new(mul.outputs[0],mix.inputs[0])
 t.links.new(trans.outputs[0],mix.inputs[1]);t.links.new(pb.outputs[0],mix.inputs[2]);t.links.new(mix.outputs[0],o.inputs[0])
 return mat,image
def solid(n,rgb,emit=0):
 m=bpy.data.materials.new(n);m.use_nodes=True;p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Base Color'].default_value=(*rgb,1);p.inputs['Roughness'].default_value=.66
 p.inputs['Emission Color'].default_value=(*rgb,1);p.inputs['Emission Strength'].default_value=emit
 return m
cap=solid('裂面 · 微亮青灰',(.105,.42,.49),.15);floor=solid('环境 · 深雾蓝',(.019,.029,.046))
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
 ob=bpy.data.objects.new(name,mesh);s.collection.objects.link(ob);ob.location=pos
 mesh.materials.append(skin[0]);mesh.materials.append(cap)
 uvmap=mesh.uv_layers.new()
 for p,coords,m in zip(mesh.polygons,tex,mi):
  p.material_index=m
  for li,(xx,yy) in zip(p.loop_indices,coords):uvmap.data[li].uv=(xx/64,1-yy/64)

for j,name in enumerate(('Steve','Alex')):
 x=(-.89,.89)[j];arm=4-j;off=(4+arm/2)*unit
 skins=[skinmat(name,False),skinmat(name,True)]
 for n,pos,sz,uv,ouv,clip,side in [
  ('头',(x,0,28*unit),(8,8,8),(0,0),(32,0),None,False),
  ('躯干',(x,0,18*unit),(8,4,12),(16,16),(16,32),None,False),
  ('右臂至手',(x-off,0,18*unit),(arm,4,12),(40,16),(40,32),'hand',False),
  ('左臂至手',(x+off,0,18*unit),(arm,4,12),(32,48),(48,48),'hand',True),
  ('右腿至脚',(x-2*unit,0,6*unit),(4,4,12),(0,16),(0,32),'foot',False),
  ('左腿至脚',(x+2*unit,0,6*unit),(4,4,12),(16,48),(0,48),'foot',True)]:
  for k in range(2):partmesh(name+'｜'+n+('｜外层' if k else '｜内层'),pos,sz,(ouv if k else uv),skins[k],clip,side,bool(k))
bpy.ops.mesh.primitive_plane_add(size=200,location=(0,0,-.11));bpy.context.object.data.materials.append(floor)
def light(n,xyz,c,watts,size):
 bpy.ops.object.light_add(type='AREA',location=xyz);o=bpy.context.object;o.name=n;o.data.energy=watts;o.data.color=c;o.data.size=size;o.rotation_euler=(Vector((0,0,1.8))-o.location).to_track_quat('-Z','Y').to_euler()
light('正面柔光',(-2,-5,5.5),(.91,.96,1),610,5);light('边缘青光',(3,2,4),(.35,.79,1),420,3)
def cam(n,loc,sz):
 bpy.ops.object.camera_add(location=loc);o=bpy.context.object;o.name=n;o.rotation_euler=(Vector((0,0,1.30))-o.location).to_track_quat('-Z','Y').to_euler();o.data.type='ORTHO';o.data.ortho_scale=4.75;return o
a=cam('正面',(0,-13,4.3),5.05);b=cam('侧前',(4.6,-13,4.4),5.05)
s.frame_start=1;s.frame_end=97;s.render.fps=24;s.frame_set(1);s.camera=a
for screen in bpy.data.screens:
 for ar in screen.areas:
  if ar.type=='VIEW_3D':ar.spaces.active.region_3d.view_perspective='CAMERA'
assert all(bpy.data.images[n].packed_file for n in ['steve.png','alex.png'])
bpy.ops.wm.save_as_mainfile(filepath=str(D/'三阶灵体-完整原版人形.blend'),compress=True)
for name,c in [('front',a),('quarter',b)]:
 s.camera=c;s.render.filepath=str(D/(name+'.png'));bpy.ops.render.render(write_still=True)
