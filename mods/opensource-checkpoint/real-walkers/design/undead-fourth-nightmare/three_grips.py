import bpy,math
from mathutils import Vector
from pathlib import Path
D=Path(__file__).resolve().parent
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene;s.render.engine='CYCLES';s.cycles.samples=15;s.cycles.transparent_max_bounces=12;s.cycles.use_denoising=False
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
 for k,v in [('From Min',.03),('From Max',2.05),('To Min',.24),('To Max',.70 if not layer else .44)]:fade.inputs[k].default_value=v
 facing=t.nodes.new('ShaderNodeLayerWeight');facing.inputs['Blend'].default_value=.44
 rim=num('POWER',facing.outputs['Facing'],3.3)
 body=num('ADD',fade.outputs[0],num('MULTIPLY',rim,.12 if not layer else .20))
 above=num('MULTIPLY',tex.outputs['Alpha'],num('SUBTRACT',1,g.outputs['Backfacing']))
 alpha=num('MULTIPLY',body,above)
 tint=t.nodes.new('ShaderNodeMixRGB');tint.inputs[0].default_value=.11;link(tex.outputs['Color'],tint.inputs[1]);tint.inputs[2].default_value=(.29,.32,.46,1)
 col=t.nodes.new('ShaderNodeMixRGB');col.inputs[2].default_value=(.50,.49,.74,1)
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

for j,name in enumerate(('Steve','Alex')):
 x=(-1.24,1.24)[j];arm=4-j;off=(4+arm/2)*unit
 skins=[skinmat(name,False),skinmat(name,True)]
 for n,pos,sz,uv,ouv,clip,side in [
  ('头',(x,0,28*unit),(8,8,8),(0,0),(32,0),None,False),
  ('躯干',(x,0,18*unit),(8,4,12),(16,16),(16,32),None,False),
  ('右臂至手',(x-off,0,18*unit),(arm,4,12),(40,16),(40,32),'hand',False),
  ('左臂至手',(x+off,0,18*unit),(arm,4,12),(32,48),(48,48),'hand',True),
  ('右腿至脚',(x-2*unit,0,6*unit),(4,4,12),(0,16),(0,32),'foot',False),
  ('左腿至脚',(x+2*unit,0,6*unit),(4,4,12),(16,48),(0,48),'foot',True)]:
  for k in range(2):partmesh(name+'｜'+n+('｜外层' if k else '｜内层'),pos,sz,(ouv if k else uv),skins[k],None,side,bool(k))
def obsidian(name,base,tip,wrist=False):
 m=bpy.data.materials.new(name);m.use_nodes=True;t=m.node_tree;t.nodes.clear();l=t.links.new
 o=t.nodes.new('ShaderNodeOutputMaterial');tc=t.nodes.new('ShaderNodeTexCoord');sep=t.nodes.new('ShaderNodeSeparateXYZ');l(tc.outputs['Generated'],sep.inputs[0])
 f=t.nodes.new('ShaderNodeLayerWeight');f.inputs['Blend'].default_value=.47
 power=t.nodes.new('ShaderNodeMath');power.operation='POWER';power.inputs[1].default_value=3;l(f.outputs['Facing'],power.inputs[0])
 tint=t.nodes.new('ShaderNodeMixRGB');tint.inputs[1].default_value=(.014,.010,.029,1);tint.inputs[2].default_value=(.44,.30,.69,1);l(power.outputs[0],tint.inputs[0])
 em=t.nodes.new('ShaderNodeEmission');l(tint.outputs[0],em.inputs['Color']);em.inputs['Strength'].default_value=.78
 alpha=t.nodes.new('ShaderNodeMapRange');alpha.inputs['From Min'].default_value=0;alpha.inputs['From Max'].default_value=1
 alpha.inputs['To Min'].default_value=base;alpha.inputs['To Max'].default_value=tip;l(sep.outputs['Z'],alpha.inputs[0])
 g=t.nodes.new('ShaderNodeNewGeometry');a=t.nodes.new('ShaderNodeMath');a.operation='SUBTRACT';a.inputs[0].default_value=1;l(g.outputs['Backfacing'],a.inputs[1])
 mul=t.nodes.new('ShaderNodeMath');mul.operation='MULTIPLY';l(a.outputs[0],mul.inputs[0]);l(alpha.outputs[0],mul.inputs[1])
 tr=t.nodes.new('ShaderNodeBsdfTransparent');mix=t.nodes.new('ShaderNodeMixShader');l(mul.outputs[0],mix.inputs[0]);l(tr.outputs[0],mix.inputs[1]);l(em.outputs[0],mix.inputs[2]);l(mix.outputs[0],o.inputs[0])
 return m
PALM=obsidian('Dark hand · obsidian palm',.86,.93)
ARM0=obsidian('Dark hand · emergence',.055,.75)
ARM=obsidian('Dark hand · tapered wrist',.77,.91)
FINGER=obsidian('Dark hand · angular knuckle',.87,.67)
TIP=obsidian('Dark hand · fading fingertips',.67,.02)
def prism(name,L,A,B,w0,d0,w1,d1,material):
 # Flat faces, faceted silhouette, and cross-sections in local +Z for the fade.
 v=[(x*w/2,y*d/2,z) for z,w,d in [(0,w0,d0),(L,w1,d1)] for x,y in [(-1,-1),(1,-1),(1,1),(-1,1)]]
 faces=((3,2,1,0),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7))
 mesh=bpy.data.meshes.new(name);mesh.from_pydata(v,[],faces);mesh.materials.append(material);mesh.update()
 obj=bpy.data.objects.new(name,mesh);s.collection.objects.link(obj);obj.visible_shadow=False
 orient(obj,A,B,L);return obj
def orient(obj,A,B,L):
 obj.location=A;obj.rotation_mode='QUATERNION'
 q=(B-A).to_track_quat('Z','Y')
 if obj.rotation_quaternion.dot(q)<0:q.negate()
 obj.rotation_quaternion=q;obj.scale=(1,1,(B-A).length/L)
def shape_hand(n,x,out,role):
 dx,dy,z,size,front={
  'Hand and forearm':(.02,-.025,1.29,.78,-.34),
  'One shin':(-.22,.06,.49,.68,-.23),
  'Back of head':(-.095,.27,2.24,.79,-.10)
 }[role]
 def V(a,b,c):
  return Vector((x+out*(.51+dx+(a-.51)*size),dy+b*size,z+(c-1.36)*size))
 def W(a,b,c):return Vector((x+out*a,b,c))
 palmA,palmB=V(.47,.23,1.14),V(.52,-.09,1.39)
 arm0,arm1,arm2={
  'Hand and forearm':(W(1.02,.74,2.17),W(.93,.49,1.75),W(.70,.29,1.16)),
  'One shin':(W(.95,.82,1.01),W(.80,.54,.66),W(.53,.29,.36)),
  'Back of head':(W(.93,.93,2.97),W(.76,.68,2.61),W(.54,.50,2.15))
 }[role]
 entries=[]
 def part(k,A,B,w,d,w1,d1,mat,drift):
  o=prism(n+' · '+role+' · '+k,1,A,B,w*size,d*size,w1*size,d1*size,mat);entries.append((o,A,B,drift))
 part('shadow rises behind the shoulder',arm0,arm1,.13,.12,.21,.15,ARM0,.075)
 part('long shadow forearm',arm1,arm2,.21,.15,.25,.15,ARM,.045)
 part('wrist into palm',arm2,palmA,.25,.15,.22,.139,ARM,.016)
 part('palm holds the flank',palmA,palmB,.33,.235,.37,.192,PALM,.011)
 # Four tapered fingers wrap around the front edge of the waist; the face stays uncovered.
 for i,(height,w,length) in enumerate([(1.49,.118,.34),(1.35,.133,.44),(1.20,.119,.39),(1.07,.096,.29)]):
  a=V(.58,-.015,height);b=V(.51,-.25,height+.02);c=V(.51-length*.68,-.40,height-.028);d=V(.51-length,-.395,height-.067)
  part('finger %d · first joint'%i,a,b,w,w*.7,w*.86,w*.65,FINGER,.018)
  part('finger %d · visible bend'%i,b,c,w*.86,w*.67,w*.69,w*.59,FINGER,.023)
  part('finger %d · transparent tip'%i,c,d,w*.69,w*.59,w*.38,w*.32,TIP,.045)
 a=V(.48,.11,1.21);b=V(.28,.17,1.14);c=V(.135,.045,1.105);d=V(.10,-.08,1.10)
 part('opposed thumb',a,b,.145,.096,.123,.084,FINGER,.014)
 part('opposed thumb · bend',b,c,.123,.084,.091,.064,FINGER,.022)
 part('opposed thumb · transparent tip',c,d,.091,.064,.055,.042,TIP,.034)
 for o,A,B,drift in entries:
  for f in (1,19,37,55,73):
   q=(f-1)*math.tau/72
   # Very little movement while holding; the arm flexes and the tips follow.
   v=Vector((out*math.sin(q)*drift*.35,drift*math.sin(q),math.cos(q)*drift*.33))
   orient(o,A+v*.70,B+v,1)
   for k in ('location','rotation_quaternion','scale'):o.keyframe_insert(data_path=k,frame=f)
for name,x,side in [('Steve',-1.24,-1),('Alex',1.24,1)]:
 shape_hand(name,x,side,'Hand and forearm')
 shape_hand(name,x,side,'One shin')
 shape_hand(name,x,-side,'Back of head')
floor=solid('Quiet stage',(.075,.079,.103))
bpy.ops.mesh.primitive_plane_add(size=200,location=(0,0,-.08));bpy.context.object.data.materials.append(floor)
def light(n,xyz,c,e,sz):
 bpy.ops.object.light_add(type='AREA',location=xyz);o=bpy.context.object;o.name=n;o.data.energy=e;o.data.color=c;o.data.size=sz;o.rotation_euler=(Vector((0,0,1.38))-o.location).to_track_quat('-Z','Y').to_euler()
light('Broad front',(-3,-4,6),(.92,.94,1),700,5)
light('Soft violet rim',(3,2,4),(.60,.47,.84),300,4)
def cam(n,location):
 bpy.ops.object.camera_add(location=location);o=bpy.context.object;o.name=n;o.rotation_euler=(Vector((0,0,1.25))-o.location).to_track_quat('-Z','Y').to_euler();o.data.type='ORTHO';o.data.ortho_scale=5.85;return o
a=cam('Front',(0,-12,3.08));b=cam('Grip side',(4.3,-11,3.2))
s.render.fps=24;s.frame_start=1;s.frame_end=72;s.frame_set(18);s.camera=a
s['Design']='Three shadow hands per intact spirit: one forearm, one shin, back of head. No fragments or core. Gradually fading fingertips.'
for screen in bpy.data.screens:
 for ar in screen.areas:
  if ar.type=='VIEW_3D':ar.spaces.active.region_3d.view_perspective='CAMERA'
assert all(bpy.data.images[n].packed_file for n in ['steve.png','alex.png'])
bpy.ops.wm.save_as_mainfile(filepath=str(D/'四阶灵体-三只黑手.blend'),compress=True)
for name,c in [('front',a),('side',b)]:
 s.camera=c;s.render.filepath=str(D/(name+'.png'));bpy.ops.render.render(write_still=True)
