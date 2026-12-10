import bpy,math
from mathutils import Vector
from pathlib import Path
D=Path(__file__).resolve().parent
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene;s.render.engine='CYCLES';s.cycles.samples=15;s.cycles.transparent_max_bounces=12;s.cycles.use_denoising=False
s.render.resolution_x=960;s.render.resolution_y=710;s.render.resolution_percentage=100;s.render.threads_mode='FIXED';s.render.threads=6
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
 for k,v in [('From Min',.03),('From Max',2.05),('To Min',.46),('To Max',.87 if not layer else .59)]:fade.inputs[k].default_value=v
 facing=t.nodes.new('ShaderNodeLayerWeight');facing.inputs['Blend'].default_value=.44
 rim=num('POWER',facing.outputs['Facing'],3.3)
 body=num('ADD',fade.outputs[0],num('MULTIPLY',rim,.12 if not layer else .20))
 above=num('MULTIPLY',tex.outputs['Alpha'],num('SUBTRACT',1,g.outputs['Backfacing']))
 alpha=num('MULTIPLY',body,above)
 tint=t.nodes.new('ShaderNodeMixRGB');tint.inputs[0].default_value=.30;link(tex.outputs['Color'],tint.inputs[1]);tint.inputs[2].default_value=(.16,.080,.30,1)
 col=t.nodes.new('ShaderNodeMixRGB');col.inputs[2].default_value=(.53,.18,.99,1)
 link(tint.outputs[0],col.inputs[1]);link(num('MULTIPLY',rim,.60),col.inputs[0])
 glow=t.nodes.new('ShaderNodeEmission');link(col.outputs[0],glow.inputs['Color'])
 link(num('ADD',.56,num('MULTIPLY',rim,1.15)),glow.inputs['Strength'])
 trans=t.nodes.new('ShaderNodeBsdfTransparent');mix=t.nodes.new('ShaderNodeMixShader')
 link(alpha,mix.inputs[0]);link(trans.outputs[0],mix.inputs[1]);link(glow.outputs[0],mix.inputs[2]);link(mix.outputs[0],o.inputs[0])
 return mat,image
def solid(n,rgb,emit=0):
 m=bpy.data.materials.new(n);m.use_nodes=True;p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Base Color'].default_value=(*rgb,1);p.inputs['Roughness'].default_value=.66
 p.inputs['Emission Color'].default_value=(*rgb,1);p.inputs['Emission Strength'].default_value=emit
 return m
cap=solid('裂面 · 微亮青灰',(.13,.027,.29),.40)
nt=cap.node_tree;out=nt.nodes.get('Material Output');old=nt.nodes.get('Principled BSDF')
tr=nt.nodes.new('ShaderNodeBsdfTransparent');mm=nt.nodes.new('ShaderNodeMixShader');mm.inputs[0].default_value=.72
nt.links.new(tr.outputs[0],mm.inputs[1]);nt.links.new(old.outputs[0],mm.inputs[2]);nt.links.new(mm.outputs[0],out.inputs[0]);floor=solid('环境 · 深雾蓝',(.019,.029,.046))
SIDES=((-1,0,0),(0,-1,0),(1,0,0),(0,1,0),(0,0,1),(0,0,-1))
CORNERS=(
 ((0,0,0),(0,0,1),(0,1,1),(0,1,0)),
 ((0,0,0),(1,0,0),(1,0,1),(0,0,1)),
 ((1,0,0),(1,1,0),(1,1,1),(1,0,1)),
 ((0,1,0),(0,1,1),(1,1,1),(1,1,0)),
 ((0,0,1),(1,0,1),(1,1,1),(0,1,1)),
 ((0,0,0),(0,1,0),(1,1,0),(1,0,0)))
import random, sys
sys.path.insert(0,str(D))
from cracks import cell_planes
DEMO_IDS=("0e1fdab6-18c2-448b-a80f-4b0c539703b1","99de6375-c9b7-492b-9bca-25d7de435ac1")
def empty(n,loc,col):
 o=bpy.data.objects.new(n,None);col.objects.link(o);o.location=loc;o.empty_display_size=.08;return o
def block(n,pos,dim,origins,skins,breaks,pose,col,identity):
 w,d,h=dim
 all_cells={(x,y,z) for x in range(w) for y in range(d) for z in range(h)}
 sides=tuple(SIDES)
 planes=cell_planes(identity,n.split(" · ")[-1],w,d,h,breaks or ())
 def split(x,y,z):
  return sum(z>=k for k in planes[x,y])
 groups={}
 for pt in all_cells:groups.setdefault(split(*pt),set()).add(pt)
 for idx,pts in sorted(groups.items()):
  joint=empty(n+' / '+str(idx+1),pos,col)
  for outer,(mat,img) in enumerate(skins):
   u,v=origins[outer]; pixels=img.pixels[:];vs=[];fs=[];uvs=[];mats=[]
   def tex(k,x,y,z):
    if k==0:return u+d-y,v+d+h-z
    if k==1:return u+d+x,v+d+h-z
    if k==2:return u+d+w+y,v+d+h-z
    if k==3:return u+2*d+w+w-x,v+d+h-z
    if k==4:return u+d+x,v+d-y
    return u+d+w+x,v+y
   for x,y,z in sorted(pts):
    for k,(a,b,c) in enumerate(sides):
     adj=(x+a,y+b,z+c)
     if adj in pts:continue
     cut=adj in all_cells
     if outer and cut:continue
     q=[(x+dx,y+dy,z+dz) for dx,dy,dz in CORNERS[k]]
     uv=[tex(k,*p) for p in q]
     if outer:
      px=min(a for a,b in uv);py=min(b for a,b in uv)
      if pixels[4*((63-py)*64+px)+3]<.5:continue
     e=.18*outer;i=len(vs)
     vs.extend(((xx-w/2+a*e)*unit,(yy-d/2+b*e)*unit,(zz-h/2+c*e)*unit) for xx,yy,zz in q)
     fs.append((i,i+1,i+2,i+3));uvs.append(uv);mats.append(int(cut))
   if not fs:continue
   mesh=bpy.data.meshes.new(joint.name);mesh.from_pydata(vs,[],fs);mesh.update()
   ob=bpy.data.objects.new(joint.name+(' / outer' if outer else ' / skin'),mesh);col.objects.link(ob);ob.parent=joint;ob.visible_shadow=False
   mesh.materials.append(mat);mesh.materials.append(cap);ul=mesh.uv_layers.new()
   for poly,coords,m in zip(mesh.polygons,uvs,mats):
    poly.material_index=m
    for li,(x,y) in zip(poly.loop_indices,coords):ul.data[li].uv=(x/64,1-y/64)
  offs,rot=pose[idx]
  phase=(idx*.82+len(n)*.6)
  for f in (1,13,25,37,49,61,73):
   t=2*math.pi*(f-1)/72
   joint.location=Vector(pos)+Vector(offs)*unit+Vector((.022*math.sin(t+phase),.028*math.cos(t+phase),.041*math.sin(t+phase)))
   joint.rotation_euler=tuple(math.radians(r+2*math.sin(t+phase+i*.8)) for i,r in enumerate(rot))
   joint.keyframe_insert(data_path='location',frame=f);joint.keyframe_insert(data_path='rotation_euler',frame=f)
 return len(groups)
def p(x=0,y=0,z=0,rx=0,ry=0,rz=0):return (x,y,z),(rx,ry,rz)
def box(n,loc,sz,m):
 bpy.ops.mesh.primitive_cube_add(size=1,location=loc);o=bpy.context.object;o.name=n;o.dimensions=sz;o.data.materials.append(m);return o
def light(n,loc,rgb,e,sz):
 bpy.ops.object.light_add(type='AREA',location=loc);o=bpy.context.object;o.name=n;o.data.energy=e;o.data.color=rgb;o.data.size=sz
 o.rotation_euler=(Vector((0,0,1.25))-o.location).to_track_quat('-Z','Y').to_euler()
for j,name in enumerate(('Steve','Alex')):
 col=bpy.data.collections.new(name+' · Nightmare');s.collection.children.link(col)
 x=(-1.56,1.56)[j];a=4-j;o=(4+a/2)*unit;color=[skinmat(name,k) for k in (0,1)]
 dims=[
 ('Head',(x,-.03,29*unit),(8,8,8),((0,0),(32,0)),None,[p(.1,-.4,.4,0,0,-4 if not j else 4)]),
 ('Core',(x,0,18*unit),(8,4,12),((16,16),(16,32)),(5,0),[p(.30,.37,-1.35,0,-4,4),p(0,-.15,.38,0,2,0)]),
 ('Right arm',(x-o,0,18*unit),(a,4,12),((40,16),(40,32)),(5,0),[p(-1.9,-1.25,-1.55,12,-18,-5),p(-.65,.45,.2,-5,-8,-4)]),
 ('Left arm',(x+o,0,18*unit),(a,4,12),((32,48),(48,48)),((4,8) if j else (6,0)),[p(2.1,.1,-1.3,12,20,8),p(.9,-.5,0,8,13,5),p(.45,.28,.35,-7,8,5)]),
 ('Right leg',(x-2*unit,0,6*unit),(4,4,12),((0,16),(0,32)),(4,0),[p(-1.05,.65,-1.55,-6,-9,4),p(-.3,.40,.35,-4,-6,3)]),
 ('Left leg',(x+2*unit,0,6*unit),(4,4,12),((16,48),(0,48)),(6,0),[p(1.1,-.95,-1.35,11,12,-5),p(.15,-.4,.1,8,5,-5)])]
 for n,pos,sz,uv,cuts,poses in dims:block(name+' · '+n,pos,sz,uv,color,cuts,poses,col,DEMO_IDS[j])
 # A few secondary pixels reinforce the fracture; free space stays clean.
 spark=solid(name+' fracture glints',(.27,.046,.56),.48)
 for i,(xx,y,z,k) in enumerate([(-9,1.1,18.4,.75),(-8.8,1.7,13.2,.52),(-6.5,1.1,10.1,.61),(8.7,.9,15.4,.85),(5.7,.5,6.25,.69),(-3.9,-1,1.2,.60),(3.8,1.4,21,.56),(8.4,1.7,10,.55)]):
  ox=x+xx*unit;oo=box(name+' ash '+str(i),(ox,y*unit,z*unit),(k*unit,)*3,spark)
  for f in (1,19,37,55,73):
   q=(f-1)/72*math.tau+i*.66
   oo.location=(ox+.042*math.sin(q),y*unit+.033*math.cos(q),z*unit+.069*math.sin(q+.6));oo.rotation_euler=(q*.12,.3+i*.07,-.5)
   oo.keyframe_insert(data_path='location',frame=f)
# Articulated voxel shadow grasp: long, lean fingers, clear thumb, no opaque gauntlet.
m=bpy.data.materials.new('Shadow glass | soot core, violet edges');m.use_nodes=True
t=m.node_tree;t.nodes.clear();l=t.links.new
out=t.nodes.new('ShaderNodeOutputMaterial');g=t.nodes.new('ShaderNodeNewGeometry');f=t.nodes.new('ShaderNodeLayerWeight');f.inputs['Blend'].default_value=.42
powr=t.nodes.new('ShaderNodeMath');powr.operation='POWER';l(f.outputs['Facing'],powr.inputs[0]);powr.inputs[1].default_value=3.1
tint=t.nodes.new('ShaderNodeMixRGB');tint.inputs[1].default_value=(.017,.009,.033,1);tint.inputs[2].default_value=(.38,.17,.56,1);l(powr.outputs[0],tint.inputs[0])
em=t.nodes.new('ShaderNodeEmission');l(tint.outputs[0],em.inputs[0]);em.inputs[1].default_value=.80
alpha=t.nodes.new('ShaderNodeMath');alpha.operation='MULTIPLY_ADD';l(g.outputs['Backfacing'],alpha.inputs[0]);alpha.inputs[1].default_value=-.77;alpha.inputs[2].default_value=.78
tr=t.nodes.new('ShaderNodeBsdfTransparent');ms=t.nodes.new('ShaderNodeMixShader');l(alpha.outputs[0],ms.inputs[0]);l(tr.outputs[0],ms.inputs[1]);l(em.outputs[0],ms.inputs[2]);l(ms.outputs[0],out.inputs[0])
def grid_block(n,cubes,parent,col):
 vs=[];fs=[]
 for x,y,z in sorted(cubes):
  for side,(dx,dy,dz) in enumerate(SIDES):
   if (x+dx,y+dy,z+dz) in cubes:continue
   k=len(vs);vs.extend(((x+a)*.040,(y+b)*.040,(z+c)*.040) for a,b,c in CORNERS[side]);fs.append((k,k+1,k+2,k+3))
 mesh=bpy.data.meshes.new(n);mesh.from_pydata(vs,[],fs);mesh.update();mesh.materials.append(m)
 o=bpy.data.objects.new(n,mesh);col.objects.link(o);o.parent=parent;o.visible_shadow=False;return o
def cuboid(n,parent,col,nx,ny,nz):
 return grid_block(n,{(x,y,z) for x in range(nx) for y in range(ny) for z in range(nz)},parent,col)
from mathutils import Matrix
def clamp(v):return min(1,max(0,v))
def smooth(v):
 v=clamp(v);return v*v*(3-2*v)
def timeline(o,key,frame):o.keyframe_insert(data_path=key,frame=frame)
# A dark, stepped cube rather than a luminous sphere: thin seams leave the center black.
nucleus=solid('Core | black obsidian',(.013,.008,.024),.14)
rune=solid('Core | subtle violet seams',(.38,.135,.68),2.1)
def core_viz(name,cx,col):
 pivot=empty(name+' · true soul core',(cx,-.285,1.42),col)
 body={(x,y,z) for x in range(-4,4) for y in range(-4,4) for z in range(-4,4) if sum(abs(q+.5)>2.8 for q in (x,y,z))<2}
 ob=grid_block('Obsidian pixel core',body,pivot,col);ob.data.materials[0]=nucleus
 points=[(-3,-5,-2),(-2,-5,-2),(-2,-5,-1),(-1,-5,-1),(0,-5,-1),(0,-5,0),(1,-5,0),(2,-5,0),(2,-5,1),(3,-5,1),(4,-2,1),(4,-1,1),(4,0,1),(4,0,2),(-1,-1,4),(0,-1,4),(0,0,4)]
 glow=grid_block('Core seam particles',set(points),pivot,col);glow.data.materials[0]=rune
 for f,turn,z in [(1,-17,1.40),(27,8,1.44),(51,14,1.44),(83,36,1.41),(109,54,1.46)]:
  pivot.location.z=z;pivot.rotation_euler=(.17,.25,math.radians(turn))
  for key in ('location','rotation_euler'):timeline(pivot,key,f)
 return pivot
def ghand(tag,side,scale,col):
 root=empty(tag,(0,0,0),col);root.scale=(scale,)*3;root.rotation_mode='QUATERNION'
 palm={(x,y,z) for z in range(8) for x in range(-7,7) for y in range(-2,2) if not (z<3 and abs(x+.5)>3.5+z) and not (z>=7 and abs(x+.5)>5.5)}
 grid_block(tag+' · palm',palm,root,col);fingers=[]
 for i,(base,length,fan) in enumerate([(-5.2,8,-11),(-1.9,11,-4),(1.8,10,4),(5.2,7,14)]):
  q=empty(tag+' / knuckle '+str(i),(side*base*.04,0,(7.8 if i in (1,2) else 7.1)*.04),col);q.parent=root
  b=cuboid('finger base',q,col,3,3,length//2);b.location=(-.06,-.06,-.01)
  k=empty('finger hinge',(0,0,length//2*.04),col);k.parent=q
  b=cuboid('tapered fingertip',k,col,2,2,length-length//2);b.location=(-.04,-.04,0)
  fingers.append((q,k,fan))
 thumb=empty(tag+' / opposable thumb',(-side*.21,-.015,.10),col);thumb.parent=root
 b=cuboid('thumb base',thumb,col,3,3,5);b.location=(-.06,-.06,0)
 tip=empty('thumb hinge',(0,0,.18),col);tip.parent=thumb
 b=cuboid('thumb tip',tip,col,2,2,4);b.location=(-.04,-.04,0)
 trail=[]
 for i in range(9):
  w=3 if i>5 else 2
  el=cuboid('floating shadow link',None,col,w,2,3)
  el.data.transform(Matrix.Translation(Vector((-w*.020,-.04,-.06))))
  trail.append(el)
 return root,fingers,thumb,tip,trail
def curled(rig,c,side,f):
 for i,(q,k,fan) in enumerate(rig[1]):
  q.rotation_euler=(math.radians(-5+(36+i*4)*c),math.radians(side*fan*(1-.66*c)),0)
  k.rotation_euler.x=math.radians(3+59*c)
  timeline(q,'rotation_euler',f);timeline(k,'rotation_euler',f)
 thumb,tip=rig[2:4]
 thumb.rotation_euler=(math.radians(12+36*c),math.radians(-side*(47-28*c)),math.radians(side*11))
 tip.rotation_euler.x=math.radians(8+45*c)
 timeline(thumb,'rotation_euler',f);timeline(tip,'rotation_euler',f)
def center(o):
 child=next(x for x in o.children if x.type=='MESH' and x.name.endswith(' / skin'))
 return sum((Vector(v) for v in child.bound_box),Vector())/8
# The hand/piece pairs are sampled together: after contact the palm follows its actual surface target.
rules=[
 ('Head',1,0,(-.12,.22,.51),(.46,.03,.82),.66,13),
 ('Core',2,-1,(-.53,.08,.26),(-.89,-.02,.33),.72,21),
 ('Core',1,1,(.44,-.10,-.18),(.86,-.07,-.17),.70,23),
 ('Right arm',1,-1,(-.37,-.02,-.08),(-1.,-.03,.25),.79,27),
 ('Left arm',1,1,(.45,.12,.07),(.98,.09,.28),.79,32),
 ('Right leg',1,-1,(-.30,.12,-.18),(-.70,.10,.12),.70,35),
 ('Left leg',1,1,(.37,-.055,-.13),(.77,.03,.17),.72,40)]
for j,n in enumerate(('Steve','Alex')):
 cx=(-1.56,1.56)[j]
 col=bpy.data.collections.new(n+' · core and seven hands');s.collection.children.link(col)
 pivot=core_viz(n,cx,col)
 locals={}
 for o in list(bpy.data.objects):
  if o.name.startswith(n+' · ') and ' / ' in o.name and o.type=='EMPTY':
   part,k=o.name.split(' · ',1)[1].split(' / ')
   if not k.isdigit():continue
   s.frame_set(34);base=o.location.copy();rot=o.rotation_euler.copy()
   if part=='Core':base.z+=.23 if k=='2' else -.24
   o.animation_data_clear()
   locals[(part,int(k))]=(o,base,rot,center(o))
 for idx,(part,k,side,aim,scatter,scale,arrival) in enumerate(rules):
  o,base,rot,bc=locals[(part,k)]
  rig=ghand(f'{n} · hand {idx+1} holds {part} {k}',1 if side>=0 else -1,scale,col);root=rig[0]
  outward=Vector(aim).normalized()
  stop=arrival+40
  prev=None
  for f in sorted(set(range(1,110,3))|{arrival,arrival+10,stop,109}):
   assemble=smooth((f-arrival-7)/33)
   wav=math.sin(f*.085+idx*.90);follow=math.sin(f*.072+idx)
   loc=base+Vector(scatter)*(1-assemble)+Vector((.017*wav,.02*follow,.027*wav))
   euler=Vector(rot)+Vector((.17*wav,.23*(1-assemble)*(1 if side<0 else -1),.18*(1-assemble)*follow))
   o.location=loc;o.rotation_euler=euler
   for key in ('location','rotation_euler'):timeline(o,key,f)
   orient=o.rotation_euler.to_matrix()
   contact=loc+orient@bc+outward*(.17 if part!='Head' else .27)
   waiting=.36*(1-smooth((f-arrival+12)/12))
   direction=(-outward+Vector((0,-.82,0))).normalized()
   root.location=contact-direction*(.49*scale+waiting)
   q=direction.to_track_quat('Z','Y')
   if prev and prev.dot(q)<0:q.negate()
   root.rotation_quaternion=q;prev=q.copy()
   for key in ('location','rotation_quaternion'):timeline(root,key,f)
   curl=smooth((f-arrival)/7)*(.81+.06*wav);curled(rig,curl,1 if side>=0 else -1,f)
   start=Vector((cx,.17,1.42));end=root.location.copy()
   mid=Vector((cx+(.63*side if side else -.16),.69,(start.z+end.z)*.5+.05))
   def bez(t):return (1-t)**2*start+2*t*(1-t)*mid+t*t*end
   for i,el in enumerate(rig[4]):
    a,b=bez(i/9),bez((i+1)/9);el.location=(a+b)*.5;el.rotation_euler=(b-a).to_track_quat('Z','Y').to_euler()
    el.scale=(.66+.04*i,.74,.71*(b-a).length/.12)
    for key in ('location','rotation_euler','scale'):timeline(el,key,f)
 used={(r[0],r[1]) for r in rules}
 # Shoulder and shin fragments settle in parallel but remain offset; this isn't a restored solid body.
 for (part,k),(o,base,rot,bc) in locals.items():
  if (part,k) in used:continue
  delta=Vector((-.43 if 'Right' in part else .43,.18,.10 if 'arm' in part else -.21))
  for f in range(1,110,3):
   a=smooth((f-30)/43);o.location=base+delta*(1-a)+Vector((0,.014*math.cos(f*.11+k),.02*math.sin(f*.08+k)))
   o.rotation_euler=rot
   for key in ('location','rotation_euler'):timeline(o,key,f)
for name,f in [('01 CORE / SCATTER',1),('02 HANDS FIND THEIR PIECES',26),('03 HANDS CLOSE',44),('04 SHELL HELD TOGETHER',87)]:s.timeline_markers.new(name,frame=f)

floor=solid('Matte volcanic studio',(.023,.020,.037));bpy.ops.mesh.primitive_plane_add(size=200,location=(0,0,-.16));bpy.context.object.data.materials.append(floor)
light('Cool key',(-3,-4,5),(.76,.78,1),560,5)
light('Violet rim',(2,2,4),(.55,.27,1),725,3)
light('Blue fill',(3,-2,2),(.24,.61,1),115,4)
def camera(n,pos):
 bpy.ops.object.camera_add(location=pos);o=bpy.context.object;o.name=n;o.rotation_euler=(Vector((0,0,1.28))-o.location).to_track_quat('-Z','Y').to_euler()
 o.data.type='ORTHO';o.data.ortho_scale=7.55;return o
a=camera('01 · Front',(0,-12,2.95));b=camera('02 · Three-quarter',(4.6,-12,3.4))
s.render.fps=24;s.frame_start=1;s.frame_end=108;s.frame_set(87);s.camera=a;s.render.image_settings.file_format='PNG'
s['Preview player IDs']=str(DEMO_IDS);s['Skin policy']='Original stock Steve and Alex images, packed for private preview';s['Art direction']='Stage 4 only. N10 mood: MC Garage Shadow Sorcerer; N16 saved selection: Naldo Dark Wraith. Original variant: stepped fracture, delayed drift, stock Steve and Alex.'
for screen in bpy.data.screens:
 for ar in screen.areas:
  if ar.type=='VIEW_3D':ar.spaces.active.region_3d.view_perspective='CAMERA'
for name in ('steve.png','alex.png'):assert bpy.data.images[name].packed_file
assert sum(o.animation_data is not None for o in bpy.data.objects)>=38
bpy.ops.wm.save_as_mainfile(filepath=str(D/'四阶梦魇-黑核拼身.blend'),compress=True)
for name,c,frame in [('scatter',a,18),('grasp',a,44),('assembled',a,87),('detail',b,87)]:
 s.frame_set(frame);s.camera=c;s.render.filepath=str(D/(name+'.png'));bpy.ops.render.render(write_still=True)
