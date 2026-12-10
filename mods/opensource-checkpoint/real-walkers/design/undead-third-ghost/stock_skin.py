import bpy,math
from mathutils import Vector
from pathlib import Path
D=Path(__file__).resolve().parent
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene;s.render.engine='CYCLES';s.cycles.samples=18;s.cycles.use_denoising=False
s.render.resolution_x=1120;s.render.resolution_y=850;s.render.resolution_percentage=100;s.render.threads_mode='FIXED';s.render.threads=6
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
 mix=t.nodes.new('ShaderNodeMixShader');mul=t.nodes.new('ShaderNodeMath');mul.operation='MULTIPLY';mul.inputs[1].default_value=.79 if layer else .80
 t.links.new(tex.outputs['Alpha'],mul.inputs[0]);t.links.new(mul.outputs[0],mix.inputs[0])
 t.links.new(trans.outputs[0],mix.inputs[1]);t.links.new(pb.outputs[0],mix.inputs[2]);t.links.new(mix.outputs[0],o.inputs[0])
 return mat,image
def solid(n,rgb,emit=0):
 m=bpy.data.materials.new(n);m.use_nodes=True;p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Base Color'].default_value=(*rgb,1);p.inputs['Roughness'].default_value=.66
 p.inputs['Emission Color'].default_value=(*rgb,1);p.inputs['Emission Strength'].default_value=emit
 return m
cap=solid('裂面 · 微亮青灰',(.105,.42,.49),.15);floor=solid('环境 · 深雾蓝',(.019,.029,.046))
def fragmesh(label,parent,full,top,bottom,uv,skin,outer=False):
 w,d,h=full;u,v=uv;e=.18 if outer else 0
 verts=[];faces=[];tex=[];mats=[]
 def f(coords,uvs=None):
  j=len(verts);verts.extend(tuple(c*unit for c in p) for p in coords);faces.append((j,j+1,j+2,j+3));tex.append(uvs);mats.append(0 if uvs else 1)
 pts={
 'F':lambda i,j:(i-w/2,-d/2-e,h/2-j),
 'B':lambda i,j:(w/2-i,d/2+e,h/2-j),
 'R':lambda i,j:(-w/2-e,d/2-i,h/2-j),
 'L':lambda i,j:(w/2+e,-d/2+i,h/2-j)
 }
 data={'F':(u+d,v+d,w),'B':(u+2*d+w,v+d,w),'R':(u,v+d,d),'L':(u+d+w,v+d,d)}
 def quad(put,i,j,sx,sy,img):
  if outer and img[4*((63-sy-j)*64+sx+i)+3]<.5:return
  corners=((0,0),(0,1),(1,1),(1,0))
  f([put(i+di,j+dj) for di,dj in corners],[((sx+i+di)/64,1-(sy+j+dj)/64) for di,dj in corners])
 img=skin[1].pixels[:]
 for side,(sx,sy,we) in data.items():
  for j in range(top,bottom):
   for i in range(we):quad(pts[side],i,j,sx,sy,img)
 for k,j in enumerate((top,bottom)):
  z=h/2-j+(e if k==0 else -e)
  if j in (0,h):
   for di in range(w):
    for dj in range(d):
     fun=(lambda a,b:(a-w/2,b-d/2,z)) if k==0 else (lambda a,b:(a-w/2,d/2-b,z))
     quad(fun,di,dj,u+d+(w if k else 0),v,img)
  elif not outer:
   corners=[(-w/2,-d/2,z),(w/2,-d/2,z),(w/2,d/2,z),(-w/2,d/2,z)]
   f(corners if k==0 else corners[::-1])
 mesh=bpy.data.meshes.new(label);mesh.from_pydata(verts,[],faces);mesh.update()
 ob=bpy.data.objects.new(label,mesh);s.collection.objects.link(ob);ob.parent=parent
 mesh.materials.append(skin[0]);mesh.materials.append(cap)
 uvmap=mesh.uv_layers.new()
 for p,coords,mi in zip(mesh.polygons,tex,mats):
  p.material_index=mi
  if coords:
   for li,c in zip(p.loop_indices,coords):uvmap.data[li].uv=c
def piece(n,origin,shape,lims,uv,outer,skin,phase):
 ctrl=bpy.data.objects.new(n,None);s.collection.objects.link(ctrl);ctrl.empty_display_type='PLAIN_AXES';ctrl.empty_display_size=.13
 for fr,k in [(1,0),(25,math.pi/2),(49,math.pi),(73,math.pi*1.5),(97,math.pi*2)]:
  t=k+phase
  ctrl.location=(origin[0]+.013*math.sin(t),origin[1]+.016*math.cos(t),origin[2]+.031*math.sin(t+.4))
  ctrl.rotation_euler=(.023*math.sin(t),.029*math.cos(t),.027*math.sin(t+.3))
  ctrl.keyframe_insert(data_path='location',frame=fr);ctrl.keyframe_insert(data_path='rotation_euler',frame=fr)
 fragmesh(n+'｜内皮',ctrl,shape,*lims,uv,skin[0]);fragmesh(n+'｜外皮',ctrl,shape,*lims,outer,skin[1],True)
for j,name in enumerate(('Steve','Alex')):
 x=(-.91,.91)[j];arm=4-j;off=(4+arm/2)*unit
 skin=[skinmat(name,False),skinmat(name,True)]
 parts=[
 ('头',(x,0,2.93),(8,8,8),(0,0),(32,0),[(0,8,0,0,0)]),
 ('躯干',(x,0,2.10),(8,4,12),(16,16),(16,32),[(0,7,0,0,.02),(7,12,.042,.075,-.085)]),
 ('右臂',(x-off-.055,0,2.09),(arm,4,12),(40,16),(40,32),[(0,6,-.055,0,.015),(6,12,-.082,-.035,-.105)]),
 ('左臂',(x+off+.055,.05,2.09),(arm,4,12),(32,48),(48,48),[(0,5,.035,0,.015),(5,12,.067,.038,-.092)]),
 ('右腿',(x-.18,-.015,.97),(4,4,12),(0,16),(0,32),[(0,8,-.024,.025,.012),(8,12,-.059,.036,-.095)]),
 ('左腿',(x+.20,.09,.96),(4,4,12),(16,48),(0,48),[(0,8,.015,0,0),(8,12,.056,.046,-.115)]),
 ]
 for i,(label,p,sz,u,o,segs) in enumerate(parts):
  for n,(a,b,dx,dy,dz) in enumerate(segs):
   piece(f'{name}｜{label} {n+1}',(p[0]+dx,p[1]+dy,p[2]+dz),sz,(a,b),u,o,skin,.85*i+1.7*n+j*.32)
bpy.ops.mesh.primitive_plane_add(size=200,location=(0,0,-.11));bpy.context.object.data.materials.append(floor)
def light(n,xyz,c,watts,size):
 bpy.ops.object.light_add(type='AREA',location=xyz);o=bpy.context.object;o.name=n;o.data.energy=watts;o.data.color=c;o.data.size=size;o.rotation_euler=(Vector((0,0,1.8))-o.location).to_track_quat('-Z','Y').to_euler()
light('正面柔光',(-2,-5,5.5),(.91,.96,1),610,5);light('边缘青光',(3,2,4),(.35,.79,1),420,3)
def cam(n,loc,sz):
 bpy.ops.object.camera_add(location=loc);o=bpy.context.object;o.name=n;o.rotation_euler=(Vector((0,0,1.78))-o.location).to_track_quat('-Z','Y').to_euler();o.data.type='ORTHO';o.data.ortho_scale=5.05;return o
a=cam('正面',(0,-13,4.3),5.05);b=cam('侧前',(4.6,-13,4.4),5.05)
s.frame_start=1;s.frame_end=97;s.render.fps=24;s.frame_set(1);s.camera=a
for screen in bpy.data.screens:
 for ar in screen.areas:
  if ar.type=='VIEW_3D':ar.spaces.active.region_3d.view_perspective='CAMERA'
assert all(bpy.data.images[n].packed_file for n in ['steve.png','alex.png'])
bpy.ops.wm.save_as_mainfile(filepath=str(D/'三阶幽魂-Steve和Alex原皮肤.blend'),compress=True)
for name,c in [('front',a),('quarter',b)]:
 s.camera=c;s.render.filepath=str(D/(name+'.png'));bpy.ops.render.render(write_still=True)
