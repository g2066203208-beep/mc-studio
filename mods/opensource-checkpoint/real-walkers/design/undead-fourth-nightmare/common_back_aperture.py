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
 for k,v in [('From Min',.03),('From Max',2.05),('To Min',.52),('To Max',.70 if not layer else .44)]:fade.inputs[k].default_value=v
 facing=t.nodes.new('ShaderNodeLayerWeight');facing.inputs['Blend'].default_value=.44
 rim=num('POWER',facing.outputs['Facing'],3.3)
 body=num('ADD',fade.outputs[0],num('MULTIPLY',rim,.12 if not layer else .20))
 above=num('MULTIPLY',tex.outputs['Alpha'],num('SUBTRACT',1,g.outputs['Backfacing']))
 alpha=num('MULTIPLY',body,above)
 tint=t.nodes.new('ShaderNodeMixRGB');tint.inputs[0].default_value=.14;link(tex.outputs['Color'],tint.inputs[1]);tint.inputs[2].default_value=(.29,.32,.46,1)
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
 tint=t.nodes.new('ShaderNodeMixRGB');tint.inputs[1].default_value=(.014,.010,.029,1);tint.inputs[2].default_value=(.29,.25,.44,1);l(power.outputs[0],tint.inputs[0])
 em=t.nodes.new('ShaderNodeEmission');l(tint.outputs[0],em.inputs['Color']);em.inputs['Strength'].default_value=.78
 alpha=t.nodes.new('ShaderNodeMapRange');alpha.inputs['From Min'].default_value=0;alpha.inputs['From Max'].default_value=1
 alpha.inputs['To Min'].default_value=base*.78;alpha.inputs['To Max'].default_value=tip*.82;l(sep.outputs['Z'],alpha.inputs[0])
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
# Each visible skin shell follows its own controller. An arm or leg remains a whole piece.
skin_parts=[
 ('头',(0,0,.155),(0,0,0),(0,0,0),(.10,.08,.28)),
 ('躯干',(0,0,.025),(0,0,0),(0,0,0),(0,.04,-.05)),
 ('右臂至手',(-.14,-.036,.015),(0,0,.40),(1,0,0),(-.18,.04,.05)),
 ('左臂至手',(.14,.008,.015),(0,0,.40),(-1,0,0),(.18,.09,.05)),
 ('右腿至脚',(-.043,.008,-.115),(0,0,.44),(-1,0,0),(-.13,.10,-.06)),
 ('左腿至脚',(.043,-.012,-.115),(0,0,.44),(1,0,0),(.13,-.11,-.09))]
hands=bpy.data.collections.new('Optional | three contralateral grips');s.collection.children.link(hands)
def rig_at(n,loc,col):
 o=bpy.data.objects.new(n,None);col.objects.link(o);o.location=loc;o.empty_display_size=.069;return o
rigs={}
for idx,(name,side) in enumerate((('Steve',-1),('Alex',1))):
 for bi,(label,sep,joint,swing,release) in enumerate(skin_parts):
  skin=[bpy.data.objects.get(name+'｜'+label+'｜'+k) for k in ('内层','外层')]
  assert all(skin),[label,[x.name for x in bpy.data.objects if 'Steve｜' in x.name]]
  base=skin[0].location.copy()+Vector(joint)
  rig=rig_at(name+' | '+label,base,s.collection)
  for o in skin:
   o.parent=rig;o.location-=base
  rigs[name,bi]=(rig,skin[0],base)
  for f in range(1,110,3):
   t=(f-1)*math.tau/34
   gait=min(1,max(0,min((f-11)/16,(77-f)/13)))
   loose=min(1,max(0,(f-78)/24));loose=loose*loose*(3-2*loose)
   ax=math.sin(t+idx*.42)
   z=(.013+.016*gait)*math.sin(t+bi*.52)
   if bi>=2:z+=.025*gait*max(0,swing[0]*ax)
   rig.location=base+Vector(sep)+Vector((0,0,z))+Vector(release)*loose
   rig.rotation_euler=(swing[0]*ax*gait*(.24 if bi>=4 else .17)+loose*(.10+bi*.09),
                       loose*(bi*.077-.18)+.022*math.cos(t+bi*.3),
                       (.035 if bi==1 else .055)*ax*gait+loose*(.08-.033*bi))
   for p in ('location','rotation_euler'):rig.keyframe_insert(data_path=p,frame=f)
for title,f in [('Hover',1),('Walk',22),('Death release',78)]:s.timeline_markers.new(title,frame=f)

from mathutils.bvhtree import BVHTree
rim=solid('Aperture | dim violet obsidian',(.053,.034,.081),.17)
dark=solid('Aperture | depth',(.005,.003,.009),.01)
limb_assets=[];arm_specs=[]
def to_group(o,group):
 for c in list(o.users_collection):c.objects.unlink(o)
 group.objects.link(o);return o
def ring(name,loc,parent):
 v=[]
 for y,rx,rz in ((0,.24,.29),(0,.185,.225),(.055,.232,.28),(.06,.165,.203)):
  for i in range(8):
   t=i*math.tau/8+math.pi/8
   v.append((math.cos(t)*rx,y,math.sin(t)*rz))
 facets=[]
 for a,b in ((0,1),(0,2),(2,3),(1,3)):
  for i in range(8):j=(i+1)%8;facets.append((a*8+i,a*8+j,b*8+j,b*8+i))
 facets.append(tuple(range(24,32)))
 mesh=bpy.data.meshes.new(name);mesh.from_pydata(v,[],facets);mesh.update()
 o=bpy.data.objects.new(name,mesh);hands.objects.link(o);o.parent=parent;o.location=loc;mesh.materials.append(rim);mesh.materials.append(dark);mesh.polygons[-1].material_index=1
 # Back-facing aspect is open-looking with a dark inner face, not three separate mounts.
 return o
for name,side in (('Steve',-1),('Alex',1)):
 body=rigs[name,1][0]
 portal=ring(name+' | shared back aperture',(0,.63,.055),body)
 for bi,sg,label in ((0,side,'Back of head'),(2 if side<0 else 3,side,'Opposite forearm'),(5 if side<0 else 4,-side,'Contralateral shin')):
  bone,skin,base=rigs[name,bi]
  box=[Vector(pt)+skin.location for pt in skin.bound_box]
  xmin,xmax=min(q.x for q in box),max(q.x for q in box)
  ymin,ymax=min(q.y for q in box),max(q.y for q in box)
  zmin,zmax=min(q.z for q in box),max(q.z for q in box)
  edge=xmax if sg==1 else xmin
  mid=(xmin+xmax)*.5
  z=zmin+(zmax-zmin)*(.45 if bi==0 else .31 if bi>=4 else .36)
  # Fully separate exterior route: first along the side of the limb, then across an outer face.
  # Forehead stays clear; head fingers curl across its rear face, not the face texture.
  ygoal=ymax if bi==0 else ymin
  face_side=1 if bi==0 else -1
  safe=.067 if bi==0 else .050
  forearm_y=ymax+.146
  palmA=Vector((edge+sg*(safe+.047),forearm_y,z-.108))
  palmB=Vector((edge+sg*(safe+.047),ymax+.006,z+.115))
  root=rig_at(name+' | grip '+label,Vector((0,0,0)),hands);root.parent=bone
  def make(n,A,B,w,d,w2,d2,mat):
   o=prism(name+' | '+label+' | '+n,1,A,B,w,d,w2,d2,mat)
   to_group(o,hands);o.parent=root
   limb_assets.append((name,o))
   return o
  make('Anatomical palm',palmA,palmB,.115,.077,.135,.074,PALM)
  for i in range(4):
   h=z+.12-i*.071
   r=(.040,.047,.043,.036)[i];reach=(.42,.56,.48,.38)[i]*(xmax-xmin)
   loc=(edge+sg*(safe+.022),ymax+.032,h)
   if bi==0:loc=(edge+sg*(safe+.020),ygoal+face_side*(safe+.045),h)
   A=Vector(loc)
   B=Vector((edge+sg*safe,ygoal+face_side*(safe+.035),h-.006))
   C=Vector((edge-sg*reach*.32,ygoal+face_side*(safe+.020),h-.024))
   tip_end=Vector((edge-sg*reach,ygoal+face_side*(safe+.016),h-.049))
   if bi!=0:
    link=Vector((edge+sg*(safe+.004),ygoal+face_side*(safe+.025),h-.009))
    make('Finger %d side'%i,A,link,r,r*.84,r*.93,r*.78,FINGER)
    make('Finger %d curl'%i,link,C,r*.93,r*.78,r*.73,r*.64,FINGER)
   else:make('Finger %d curl'%i,A,C,r,r*.84,r*.73,r*.64,FINGER)
   make('Finger %d fading tip'%i,C,tip_end,r*.73,r*.64,r*.34,r*.31,TIP)
  yback=ymax+.060
  thumb0=Vector((edge+sg*(safe+.024),yback+.045,z-.12))
  thumb1=Vector((edge-sg*.047,yback,z-.16))
  thumb2=Vector((mid,yback-.006,z-.19))
  make('Opposed thumb',thumb0,thumb1,.062,.050,.048,.044,FINGER)
  make('Thumb fading tip',thumb1,thumb2,.048,.042,.021,.020,TIP)
  # Relax and release by drawing the fingers farther outside after frame 78; never through the skin.
  for f,x,y,zr in [(1,0,0,0),(76,0,0,0),(88,sg*.19,0,.021),(96,sg*.245,.015,.060),(106,sg*.295,.11,.10),(109,sg*.305,.13,.105)]:
   root.location=(x,y,zr);root.keyframe_insert(data_path='location',frame=f)
  arm_specs.append((name,body,portal,bone,root,palmA,sg,bi))
for name,body,portal,bone,grip,palmA,sg,bi in arm_specs:
 route=[]
 for i,(w0,w1) in enumerate(((.086,.128),(.128,.103),(.103,.083),(.083,.070))):
  o=prism(name+' | shared-root shadow arm '+str(bi)+'-'+str(i),1,Vector((0,0,0)),Vector((0,0,1)),w0,w0*.75,w1,w1*.77,ARM)
  to_group(o,hands);route.append(o);limb_assets.append((name,o))
 for f in list(range(1,110,2)):
  s.frame_set(f);bpy.context.view_layer.update()
  P=portal.matrix_world.translation
  end=grip.matrix_world@palmA
  restY=max(P.y+.14,end.y+.28)
  sideX=end.x+sg*(.145 if bi==0 else .20)
  centerX=body.matrix_world.translation.x
  # First segment starts inside the same little aperture, no upright independent stalks.
  A=P+Vector((sg*(.065 if bi!=0 else .020),.004,(.089 if bi==0 else -.012 if bi<4 else -.082)))
  B=Vector((centerX+sg*.21,restY,P.z+(.095 if bi==0 else -.09 if bi>=4 else -.018)))
  C=Vector((sideX,restY+.008,end.z+(.05 if bi==0 else -.015)))
  Dd=Vector((end.x+sg*.093,max(end.y+.10,.36),end.z-.027))
  # During release the route retracts toward the common opening instead of stretching across the shell.
  if f>86:
   k=min(1,(f-86)/22)**2;end=end.lerp(C,k*.94)
  path=[A,B,C,Dd,end]
  for i,o in enumerate(route):
   orient(o,path[i],path[i+1],1)
   for key in ('location','rotation_quaternion','scale'):o.keyframe_insert(data_path=key,frame=f)
def tree(o):
 return BVHTree.FromPolygons([o.matrix_world@v.co for v in o.data.vertices],[list(p.vertices) for p in o.data.polygons],all_triangles=False,epsilon=.0001)
for f in (1,9,17,25,33,41,49,57,65,73,81,89,97,105,109):
 s.frame_set(f);bpy.context.view_layer.update()
 bs={name:[tree(rigs[name,k][1]) for k in range(6)] for name in ('Steve','Alex')}
 hits=[]
 for name,o in limb_assets:
  t=tree(o)
  for i,b in enumerate(bs[name]):
   if t.overlap(b):hits.append((o.name,i))
 if hits: print(f'GRIP_QA frame {f}: {len(hits)} overlaps',hits[:5])
 else:print(f'GRIP_QA frame {f}: zero skin overlaps')

floor=solid('Quiet stage',(.075,.079,.103))
bpy.ops.mesh.primitive_plane_add(size=200,location=(0,0,-.27));bpy.context.object.data.materials.append(floor)
def light(n,xyz,c,e,sz):
 bpy.ops.object.light_add(type='AREA',location=xyz);o=bpy.context.object;o.name=n;o.data.energy=e;o.data.color=c;o.data.size=sz;o.rotation_euler=(Vector((0,0,1.38))-o.location).to_track_quat('-Z','Y').to_euler()
light('Broad front',(-3,-4,6),(.92,.94,1),700,5)
light('Soft violet rim',(3,2,4),(.60,.47,.84),300,4)
def cam(n,location):
 bpy.ops.object.camera_add(location=location);o=bpy.context.object;o.name=n;o.rotation_euler=(Vector((0,0,1.25))-o.location).to_track_quat('-Z','Y').to_euler();o.data.type='ORTHO';o.data.ortho_scale=5.85;return o
a=cam('Front',(0,-12,3.08));b=cam('Grip side',(4.3,-11,3.2))
rear=cam('Proof from behind',(4.05,10.5,3.44));s.render.fps=24;s.frame_start=1;s.frame_end=109;s.frame_set(14);s.camera=a
s['Design']='Six intact parts float independently. Contralateral contacts, optional shadow grip collection. Walk, then release.'
for screen in bpy.data.screens:
 for ar in screen.areas:
  if ar.type=='VIEW_3D':ar.spaces.active.region_3d.view_perspective='CAMERA'
assert all(bpy.data.images[n].packed_file for n in ['steve.png','alex.png'])
bpy.ops.wm.save_as_mainfile(filepath=str(D/'四阶灵体-背洞三手.blend'),compress=True)
for name,c,shadow,frame in [('front',a,True,21),('rear',rear,True,21)]:
 hands.hide_render=not shadow;s.frame_set(frame);s.camera=c;s.render.filepath=str(D/(name+'.png'));bpy.ops.render.render(write_still=True)
