import bpy, math
from mathutils import Vector
from pathlib import Path
out=Path('/tmp/angel-feathered/revised')
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene
s.render.engine='BLENDER_WORKBENCH'
s.render.resolution_x=1200;s.render.resolution_y=940;s.render.resolution_percentage=100
sh=s.display.shading
sh.light='STUDIO';sh.studio_light='paint.sl';sh.studiolight_rotate_z=.4;sh.color_type='MATERIAL';sh.background_type='WORLD'
sh.show_shadows=False;sh.show_cavity=True;sh.cavity_type='BOTH'
sh.cavity_ridge_factor=.41;sh.cavity_valley_factor=.63;sh.curvature_ridge_factor=.31
sh.curvature_valley_factor=.37;sh.show_specular_highlight=False
s.world.color=(.086,.108,.136)
s.view_settings.view_transform='Standard'
def mat(name,rgb):
 m=bpy.data.materials.new(name);m.diffuse_color=(*rgb,1);return m
snow=mat('白羽｜主羽',(0.87,.90,.93)); edge=mat('霜白｜翼缘',(.96,.955,.91))
ice=mat('冷灰｜叠羽阴影',(.54,.66,.75)); shade=mat('灰蓝｜底羽',(.36,.49,.60)); gold=mat('淡金｜光环',(.95,.76,.39))
skin=mat('中性模型｜皮肤',(.6,.49,.45));hair=mat('中性模型｜头发',(.19,.225,.28))
coat=mat('中性模型｜衣料',(.16,.235,.30)); trim=mat('中性模型｜领口',(.28,.37,.44))
st=mat('背景',(.092,.121,.159))
def cube(name,loc,dim,material,parent=None):
 bpy.ops.mesh.primitive_cube_add(size=1)
 o=bpy.context.object;o.name=name;o.parent=parent;o.location=loc;o.dimensions=dim;o.data.materials.append(material);return o
g=.092
def sn(x):return round(x/g)*g
def empty(name,p,parent=None):
 o=bpy.data.objects.new(name,None);s.collection.objects.link(o);o.parent=parent;o.location=p;o.empty_display_type='PLAIN_AXES';o.empty_display_size=.22;return o
# Neutral 2-block-height block humanoid, enlarged for review.
body=empty('00｜角色尺度',(0,0,0))
for n,l,d,m in [('头',(0,0,3.68),(.74,.7,.74),skin),('头发',(0,.06,3.96),(.755,.72,.19),hair),('背发',(0,.325,3.74),(.74,.12,.35),hair),('胸',(0,0,2.92),(.79,.46,.79),coat),('领',(0,-.23,3.27),(.79,.034,.095),trim)]:cube(n,l,d,m,body)
for k in [-1,1]:
 cube('手臂',(k*.55,0,2.88),(.265,.36,.77),coat,body)
 cube('手',(k*.55,-.01,2.43),(.267,.35,.21),skin,body)
 cube('腿',(k*.205,0,2.01),(.37,.40,.94),hair,body)
 cube('鞋',(k*.205,-.055,1.54),(.38,.50,.18),coat,body)
for k in [-1,1]:cube('眼',(k*.157,-.354,3.69),(.094,.01,.052),hair,body)
# Exactly square cross-sections and stepped edges. Remove interior faces between contiguous voxels.
def mesh_vox(name,cells,parent,grid=None):
 if grid is None:grid=g
 verts=[]; faces=[]; mi=[]
 dirs=[(1,0,0),(0,1,0),(0,0,1),(-1,0,0),(0,-1,0),(0,0,-1)]
 corners=[((1,0,0),(1,1,0),(1,1,1),(1,0,1)),((0,1,0),(0,1,1),(1,1,1),(1,1,0)),((0,0,1),(1,0,1),(1,1,1),(0,1,1)),((0,0,0),(0,0,1),(0,1,1),(0,1,0)),((0,0,0),(1,0,0),(1,0,1),(0,0,1)),((0,0,0),(0,1,0),(1,1,0),(1,0,0))]
 idx={}
 for p,m in sorted(cells.items()):
  for i,d in enumerate(dirs):
   if tuple(p[j]+d[j] for j in range(3)) in cells:continue
   f=[]
   for c in corners[i]:
    v=tuple(p[j]+c[j] for j in range(3))
    if v not in idx:idx[v]=len(verts);verts.append(tuple(a*grid for a in v))
    f.append(idx[v])
   faces.append(f);mi.append(m if i in (0,1,2,4) else (5 if m>=4 else min(m+1,3)))
 me=bpy.data.meshes.new(name);me.from_pydata(verts,[],faces);me.update()
 o=bpy.data.objects.new(name,me);s.collection.objects.link(o);o.parent=parent
 for m in [edge,snow,ice,shade,warm,plume,porc,underside]:me.materials.append(m)
 for p,m in zip(me.polygons,mi):p.material_index=m
 return o
# Two real hinged segments per wing; each surface is a flat voxel slab.
# Every sample column contains one compact silhouette; no perforated or embossed surface.
warm=mat('乳白｜初级飞羽',(.90,.88,.82)); plume=mat('轻灰｜羽片层次',(.75,.81,.83))
porc=mat('象牙｜覆羽',(.91,.91,.87)); underside=mat('阴影｜深根羽',(.56,.66,.73))
def wing_panel(label,side,hinge,inner,L,w):
 n=4 if L<12 else 5
 rows=[]
 def vane(ax,az,bx,bz,width,mi,layer):
  dx=bx-ax;dz=bz-az; ls=dx*dx+dz*dz; d=math.sqrt(ls)
  mesh={}
  for i in range(math.floor(2*(min(ax,bx)-width)),math.ceil(2*(max(ax,bx)+width))):
   for k in range(math.floor(2*(min(az,bz)-width)),math.ceil(2*(max(az,bz)+width))):
    px=(i+.5)*.5-ax;pz=(k+.5)*.5-az
    t=(px*dx+pz*dz)/ls
    if not 0<=t<=1:continue
    shape=min(1.,.59+3.5*t, .29+3.6*(1-t))
    if abs(px*dz-pz*dx)/d>width*shape*.5:continue
    mesh[(i,k)]=mi
  rows.append((mesh,layer))
 if inner:
  for k in range(n):
   f=k/(n-1)
   vane(L*(.03+.73*f),w*.08, L*(.10+.93*f),-w*(.52+.26*math.sin(f*math.pi*.77)), max(1.75,L/(n-1)*1.16),1 if k%3!=2 else 4, 0)
 else:
  for k in range(n):
   f=k/(n-1)
   vane(L*(.03+.67*f),w*(.00+.14*f), L*(.47+.60*f),-w*(.91-.77*f),max(1.8,w*.33+L*.055),4 if k%2==0 else 1, int(k<n-2))
 vane(-1.5,0,L*(.99 if inner else .95),w*.17,max(2.15,w*.63),1,1)
 for k in range(n-1):
  f=k/(n-1)
  vane(L*(.04+.71*f),w*.13,L*(.16+(.73 if inner else .90)*f)+L*(.08 if inner else .15),-w*(.30+.16*math.sin((f+.12)*math.pi)),max(1.4,L/(n-1)*.69),6,1)
 cells={}
 for feather,layer in rows:
  for (i,k),mi in feather.items():
   x=i if side>0 else -i-1
   for y in range(layer-2,layer+1):
    key=(x,y,k);cells[key]=mi if y==layer else cells.get(key,mi)
 seen=set();largest=set()
 for seed in cells:
  if seed in seen: continue
  comp={seed};stack=[seed];seen.add(seed)
  for x,y,z in stack:
   for q in ((x+1,y,z),(x-1,y,z),(x,y+1,z),(x,y-1,z),(x,y,z+1),(x,y,z-1)):
    if q in cells and q not in seen:seen.add(q);comp.add(q);stack.append(q)
  if len(comp)>len(largest):largest=comp
 return mesh_vox(label,{k:cells[k] for k in largest},hinge,grid=g*.5)
# A direction vector plus a feather-normal defines each segment in body coordinates.
# Solve the outer bone in the root's local coordinate space, not by adding Euler angles.
from mathutils import Matrix
def orientation(d, n, side):
 x=Vector(d); x.x*=side
 x.normalize()
 # x is the anatomical outwards ray; mirror it for local X on the left.
 x*=side
 h=Vector(n); h.x*=side
 y=(h-h.dot(x)*x).normalized()
 z=x.cross(y).normalized()
 return Matrix((x,y,z)).transposed().to_quaternion()
def place(root,wrist,key,rootdir,outerdir,n1,n2,side):
 first=orientation(rootdir,n1,side); second=orientation(outerdir,n2,side)
 root.rotation_mode='QUATERNION'; wrist.rotation_mode='QUATERNION'
 root.rotation_quaternion=first
 wrist.rotation_quaternion=first.inverted()@second
 root.keyframe_insert(data_path='rotation_quaternion',frame=key)
 wrist.keyframe_insert(data_path='rotation_quaternion',frame=key)
# Upper wings have the longest, thinnest tip. Middle wings have the greatest area.
P=[
 (12,18,4.4,3.34,.35, (.82,.25,.51),(.96,.15,.27),(.82,.23,.30),(-.48,.26,-.80)),
 (14,16,8.6,2.99,.46, (.97,.11,-.07),(.97,.17,-.23),(.83,.24,-.06),(-.68,.25,-.48)),
 (8,8,4.7,2.62,.43, (.83,.20,-.49),(.76,.24,-.60),(.66,.26,-.15),(-.62,.19,-.54)),
]
for i,(a,b,w,z,y,openroot,openouter,foldroot,foldouter) in enumerate(P):
 for side in (-1,1):
  n=['上','中','下'][i]+('左' if side<0 else '右')
  root=empty(n+'｜翼根',(.22*side,y,z))
  wrist=empty(n+'｜翼腕',(a*g*side,0,0),root)
  wing_panel(n+'内翼',side,root,True,a,w)
  wing_panel(n+'外翼',side,wrist,False,b,w*.96)
  for f,alpha in [(1,0),(12,0),(21,.58),(30,1),(39,1),(49,.36),(60,0),(66,0)]:
   blend=lambda p,q,k: tuple(x+(y-x)*k for x,y in zip(p,q))
   # Inner segment opens before the tip. The top and middle tips fold back across the spar.
   outeralpha=alpha**1.26 if f<39 else alpha**.80
   place(root,wrist,f,blend(foldroot,openroot,alpha),
       blend(foldouter,openouter,outeralpha),
       blend((.13,.94,.25),(0,1,.22),alpha),
       blend((.10,.91,.24),(0,1,.17),outeralpha),side)
for x in range(-7,8):
 for y in range(-7,8):
  if 39<=x*x+y*y<=51:cube('光环',(x*g,y*g,4.49),(g,g,g*.55),gold)
# Actual grounded pose. The feet stay on this plane in all review frames.
cube('站姿地面',(0,0,1.366),(200,200,.165),st)
def cam(n,pos,tar,scale):
 bpy.ops.object.camera_add(location=pos);c=bpy.context.object;c.name=n
 c.rotation_euler=(Vector(tar)-c.location).to_track_quat('-Z','Y').to_euler()
 c.data.type='ORTHO';c.data.ortho_scale=scale
 return c
front=cam('正面站姿',(0,-13,5.7),(0,.28,3.12),5.6)
quarter=cam('侧后 · 清晰翼腕',(8.0,8.5,5.55),(0,.58,3.19),6.5)
rear=cam('背面展开',(1.6,14,6.7),(0,.4,3.15),6.7)
s.frame_start=1;s.frame_end=66;s.render.fps=24
for n,f in [('站姿',1),('展开开始',12),('展开',30),('收翼',48)]:
 s.timeline_markers.new(n,frame=f)
s.camera=quarter;s.frame_set(1)
for screen in bpy.data.screens:
 for area in screen.areas:
  if area.type=='VIEW_3D':
   area.spaces.active.region_3d.view_perspective='CAMERA'
bpy.ops.wm.save_as_mainfile(filepath=str(out/'天使六翼-叠羽版.blend'),compress=True)
for f,c,name in [(1,front,'stand_front'),(1,quarter,'stand_quarter'),(30,rear,'state_open')]:
 s.frame_set(f);s.camera=c;s.render.filepath=str(out/(name+'.png'));bpy.ops.render.render(write_still=True)
s.camera=quarter
s.render.resolution_x=960;s.render.resolution_y=720
s.render.image_settings.file_format='PNG';s.render.filepath=str(out/'frames'/'f')
s.frame_step=2
bpy.ops.render.render(animation=True)
