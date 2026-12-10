import bpy, math, sys, json, random
from pathlib import Path
from mathutils import Vector, Matrix
src=Path(sys.argv[-2]).resolve(); dst=Path(sys.argv[-1]).resolve()
bpy.ops.wm.open_mainfile(filepath=str(src))
sc=bpy.context.scene
old=next(o for o in bpy.data.objects if o.name.startswith('Steve · 鼓槌'))
ref=[o for o in old.children_recursive if o.type=='MESH' and o.name.startswith(('右腿','左腿','右臂','左臂','头.','躯干'))]
bpy.context.view_layer.update()
bb=[o.matrix_world@Vector(v) for o in ref for v in o.bound_box]
assert bb
lo=Vector(tuple(min(v[i] for v in bb) for i in range(3))); hi=Vector(tuple(max(v[i] for v in bb) for i in range(3)))
scale=1.8/(hi.z-lo.z)
shift=Vector((-(lo.x+hi.x)*.5,-(lo.y+hi.y)*.5,-lo.z))*scale
trans=Matrix.Translation(shift)@Matrix.Scale(scale,4)
imports=[(o,o.matrix_world.copy(),o.data) for o in ref]
refcol=bpy.data.collections.new('00 · Steve 1.80 m | scale reference');sc.collection.children.link(refcol)
for o,m,data in imports:
 q=bpy.data.objects.new('Scale reference · '+o.name,data);refcol.objects.link(q);q.matrix_world=trans@m
for o in list(sc.objects):
 if o not in refcol.objects[:]:bpy.data.objects.remove(o,do_unlink=True)
for other in list(bpy.data.scenes):
 if other!=sc:bpy.data.scenes.remove(other)
sc.name='01 · Half-ring around the player'
sc.unit_settings.system='METRIC'
U=1/64
def paint(n,rgb,metal=0,rough=.4):
 m=bpy.data.materials.new(n);m.diffuse_color=(*rgb,1);m.use_nodes=True
 p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Base Color'].default_value=(*rgb,1);p.inputs['Metallic'].default_value=metal;p.inputs['Roughness'].default_value=rough
 return m
M=[paint('01 · dark ocean lacquer',(.019,.122,.137),.33),paint('02 · wave teal',(.028,.263,.251),.28),
   paint('03 · shallow-water highlight',(.08,.355,.326),.30),paint('04 · brushed nickel',(.49,.56,.59),.79,.31),
   paint('05 · deep gunmetal',(.09,.112,.127),.62,.36),paint('06 · white coated drumhead',(.83,.81,.64),.02,.62),
   paint('07 · warm outer bronze',(.61,.31,.085),.71,.31),paint('08 · hammered honey bronze',(.75,.43,.117),.65,.32),
   paint('09 · cymbal bell',(.90,.56,.187),.66,.27),paint('10 · maple',(.59,.337,.139),0,.46),
   paint('11 · cream wood tips',(.85,.63,.34)),paint('12 · charcoal rubber',(.016,.019,.025),.05,.66),
   paint('13 · pearl inlay',(.33,.64,.55),.23,.30),paint('14 · brush wires',(.51,.69,.70),.33,.59),
   paint('15 · coral enamel',(.65,.19,.10),.15,.43)]
K=bpy.data.collections.new('01 · Independent summon units');sc.collection.children.link(K)
C=[(-.5,-.5,-.5),(.5,-.5,-.5),(.5,.5,-.5),(-.5,.5,-.5),(-.5,-.5,.5),(.5,-.5,.5),(.5,.5,.5),(-.5,.5,.5)]
F=[((0,0,-1),(0,3,2,1)),((0,0,1),(4,5,6,7)),((0,-1,0),(0,1,5,4)),((1,0,0),(1,2,6,5)),((0,1,0),(2,3,7,6)),((-1,0,0),(3,0,4,7))]
parts={};manifest={}
def snap(v):return Vector(tuple(round(a/U)*U for a in v))
def part(key,label,pos,angle=0):
 c=bpy.data.collections.new(key+' · '+label);K.children.link(c)
 o=bpy.data.objects.new(key+' | '+label,None);c.objects.link(o);o.empty_display_type='PLAIN_AXES';o.empty_display_size=.04
 o.location=snap(pos);o.rotation_euler.x=angle;o['asset_id']=key;o['independent_summon']=True
 manifest[key]={'label':label,'position_m':list(o.location),'rotation_x_degrees':round(math.degrees(angle)), 'meshes':[]}
 parts[key]=(o,c)
 return o
def mesh(root,name,d):
 v=[];f=[];colors=[]
 for (x,y,z),p in sorted(d.items()):
  for (dx,dy,dz),inds in F:
   if (x+dx,y+dy,z+dz) in d:continue
   n=len(v);v.extend(((x+C[k][0])*U,(y+C[k][1])*U,(z+C[k][2])*U) for k in inds)
   f.append(tuple(range(n,n+4))); colors.append(p)
 mm=bpy.data.meshes.new(name);mm.from_pydata(v,[],f);mm.update()
 for x in M:mm.materials.append(x)
 for g,k in zip(mm.polygons,colors):g.material_index=k
 o=bpy.data.objects.new(root.name.split(' ')[0]+' · '+name,mm);root.users_collection[0].objects.link(o);o.parent=root
 o['one_voxel_m']=U
 manifest[root['asset_id']]['meshes'].append(name)
 return o
def fill(d,xs,ys,zs,c):
 for x in xs:
  for y in ys:
   for z in zs:d[x,y,z]=c
def ring(d,r,z,c,inner=0):
 for x in range(-r,r+1):
  for y in range(-r,r+1):
   if inner*inner<=x*x+y*y<=r*r:d[x,y,z]=c
def line(d,a,b,c,w=0):
 steps=max(max(abs(b[i]-a[i]) for i in range(3)),1)
 for i in range(steps+1):
  q=[round(a[j]+(b[j]-a[j])*i/steps) for j in range(3)]
  for dx in range(-w,w+1):
   for dy in range(-w,w+1):d[q[0]+dx,q[1]+dy,q[2]]=c
def drum(key,label,in_d,in_z,pos,rot=0,lugs=8):
 o=part(key,label,pos,rot); r=round(in_d*.0254/2/U);h=max(4,round(in_z*.0254/U));z0=-h//2;z1=z0+h
 o['reference_inches']=f'{in_d} x {in_z}'
 manifest[key]['reference_inches']=[in_d,in_z]
 d={}
 for z in range(z0+1,z1):
  for x in range(-r,r+1):
   for y in range(-r,r+1):
    if (r-2)**2<=x*x+y*y<=r*r:
     phase=(z-z0)+math.floor(2.4*math.sin(math.atan2(y,x)*3))
     d[x,y,z]=0 if phase%10<5 else 1 if phase%10<9 else 2
 mesh(o,'lacquered stepped shell',d)
 d={}
 for z in (z0,z1):ring(d,r-1,z,5)
 if key=='kick':
  ring(d,round(r*.55),z1+1,4)
  ring(d,round(r*.24),z0-1,12,round(r*.24)-1)
 mesh(o,'batter and resonant heads',d)
 d={}
 for z in (z0-1,z0,z1,z1+1):
  ring(d,r+1,z,3 if key!='kick' else 4,r-1)
 for j in range(lugs):
  a=j*math.tau/lugs
  xi=round((r+1)*math.cos(a));yi=round((r+1)*math.sin(a))
  for z in (z0+math.ceil(h*.20),z1-math.ceil(h*.20)):
   fill(d,range(xi-1,xi+2),range(yi-1,yi+2),range(z-1,z+2),4)
   line(d,(xi,yi,z),(xi,yi,z0 if z<0 else z1),3)
 mesh(o,'two hoops, tension rods and separate lugs',d)
 if key=='snare':
  d={}
  for x in range(-r+3,r-2):
   for y in [-1,0,1]:d[x,y,z0-1]=3 if x%2 else 4
  fill(d,range(r-1,r+2),range(-2,3),range(z0+1,z0+5),3)
  line(d,(r+1,0,z0+4),(r+3,0,z0+6),4)
  mesh(o,'snare wires and lever',d)
 if key=='floor_tom':
  d={}; g=-round(pos[2]/U)+1
  for a in (-.57,1.58,3.7):
   x=round((r+1)*math.cos(a));y=round((r+1)*math.sin(a)); xx=round((r+3)*math.cos(a));yy=round((r+3)*math.sin(a))
   line(d,(x,y,0),(xx,yy,g),3);fill(d,range(xx-1,xx+2),range(yy-1,yy+2),range(g,g+2),12)
  mesh(o,'three floor legs and rubber ends',d)
 return o
def cym(key,label,in_d,pos,bell=True):
 o=part(key,label,pos);r=round(in_d*.0254/2/U);d={}
 manifest[key]['reference_inches']=[in_d]
 for x in range(-r,r+1):
  for y in range(-r,r+1):
   rho=math.hypot(x,y)
   if rho>r or rho<1:continue
   q=rho/r;z=round((1-q)**1.5*(3 if bell else 2))
   if bell and q<.24:z+=round((.24-q)*11)
   color=9 if q<.20 else 8 if (round(rho)+x//13)%5 in (0,1,2) else 7
   d[x,y,z]=color
   if q<.23 or q>.88:d[x,y,z-1]=7
 mesh(o,'stepped bronze disk and lathe bands',d)
 d={};fill(d,range(-1,2),range(-1,2),range(4,6),4);mesh(o,'felt and wing nut',d)
 return o
def stand(key,label,at,height,spread=12,boom=0,basket=False):
 o=part(key,label,(at[0],at[1],0));d={};h=round(height/U)
 line(d,(0,0,1),(0,0,h-1),3,1)
 for z in (round(h*.24),round(h*.54),round(h*.73)):
  fill(d,range(-2,3),range(-2,3),range(z,z+3),4)
  line(d,(1,1,z+1),(4,1,z+1),3)
 for a in [0,2.094,4.188]:
  x=round(spread*math.cos(a));y=round(spread*math.sin(a))
  line(d,(0,0,round(h*.15)),(x,y,1),3)
  line(d,(0,0,3),(round(x*.75),round(y*.75),3),4)
  fill(d,range(x-1,x+2),range(y-1,y+2),range(0,2),12)
 if boom:line(d,(-abs(boom),0,h-4),(abs(boom),0,h+2),3)
 if basket:
  for a in (0,2.094,4.188):
   x,y=round(9*math.cos(a)),round(9*math.sin(a))
   line(d,(0,0,h-3),(x,y,h),3);d[x,y,h+1]=12
 mesh(o,'telescoping tubes, tripod and clutches',d)
 return o
def pedal(key,label,pos,beater=False):
 o=part(key,label,pos);d={}
 fill(d,range(-3,4),range(-7,8),range(1,3),4)
 for y in range(-5,8):
  z=3+(y+5)//5
  for x in range(-2,3):d[x,y,z]=12 if y%3 else 3
 for x in (-3,3):line(d,(x,-6,2),(x,-6,8),3)
 line(d,(-3,-6,8),(3,-6,8),3)
 if beater:
  line(d,(0,-6,8),(0,-9,19),3)
  fill(d,range(-2,3),range(-10,-8),range(18,22),5)
 mesh(o,'hinged footboard, linkage and heel',d)
 return o
def stick(key,label,pos,brush=False):
 o=part(key,label,pos);o.rotation_euler.z=math.radians(-25 if key.endswith('L') else 25);d={}
 for y in range(0,26 if not brush else 16):
  d[0,y,0]=(9 if not brush else 12) if y<21 else 10
  if y<17 and not brush:d[0,y,-1]=9
  if brush and y<13:d[1,y,0]=4
 if brush:
  for xs in (-4,-2,0,2,4):line(d,(0,14,0),(xs,25,0),13)
 else:
  d[0,25,1]=10;d[0,24,1]=10
 mesh(o,'shaft and '+('fanned wire bristles' if brush else 'tapered wood bead'),d)
 return o
def polar(r,deg,z):
 a=math.radians(deg);return (r*math.sin(a),-r*math.cos(a),z)
ring_make=[('kick','底鼓',22,17,polar(.70,0,.30),math.pi/2,10),
 ('snare','军鼓',14,5.5,polar(.48,-37,.70),0,10),
 ('high_tom','高架嗵鼓',10,7,polar(.75,-20,1.00),0,6),
 ('mid_tom','中架嗵鼓',12,8,polar(.77,19,.97),0,8),
 ('floor_tom','落地嗵鼓',16,15,polar(.61,63,.51),0,8)]
for args in ring_make:drum(*args)
hat=polar(.69,-80,.93);crash=polar(.86,-52,1.24);ride=polar(.87,76,1.12)
for k,label,x,inches,bell in [('hat_top','踩镲上片',hat,14,True),('hat_bottom','踩镲下片',(hat[0],hat[1],hat[2]-.035),14,False),('crash','碎音镲',crash,16,True),('ride','叮叮镲',ride,20,True)]:cym(k,label,inches,x,bell)
stand('snare_stand','军鼓托架',ring_make[1][4],.62,10,0,True)
stand('hat_stand','踩镲架',hat,.91,11)
stand('crash_stand','碎音镲支架',crash,1.24,12)
stand('ride_stand','叮叮镲支架',ride,1.13,12)
stand('rack_left','高嗵鼓架',ring_make[2][4],.91,8)
stand('rack_right','中嗵鼓架',ring_make[3][4],.87,8)
pedal('kick_pedal','底鼓踏板',(.04,-.46,0),True)
pedal('hat_pedal','踩镲踏板',(hat[0],hat[1]+.12,0))
stool=part('throne','鼓凳',(0,.34,0));d={}
for z in range(31,35):ring(d,10,z,12 if z<34 else 4)
line(d,(0,0,2),(0,0,31),3,1)
for a in (0,2.09,4.18):line(d,(0,0,12),(round(11*math.cos(a)),round(11*math.sin(a)),1),3)
mesh(stool,'padded seat and adjustable base',d)
stick('stick_L','左鼓槌',(-.30,-.16,1.05))
stick('stick_R','右鼓槌',(.31,-.16,1.05))
for ident,lab,x in [('brush_L','左钢丝鼓刷',-.16),('brush_R','右钢丝鼓刷',.16)]:
 r=stick(ident,lab,(x,.35,.57),True);r.hide_render=True
 for o in r.children:o.hide_render=True
assert len(parts)==22,len(parts)
for key,meta in manifest.items():
 meta['pixel_unit_m']=U
 if key in {'kick','snare','high_tom','mid_tom','floor_tom','hat_top','crash','ride'}:
  o,_=parts[key]; r=meta['reference_inches']
  meta['hit_anchor_local_m']=[0,0,(round(r[1]*.0254/U)//2+1)*U if len(r)==2 else .06]
  if key=='kick':meta['hit_anchor_local_m']=[0,0,-(round(r[1]*.0254/U)//2+1)*U]
(dst/'Individual-Summon-Parts.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n')
def setup(scene,background):
 scene.render.engine='CYCLES';scene.cycles.samples=12;scene.cycles.use_denoising=False
 scene.render.resolution_percentage=100;scene.view_settings.view_transform='AgX'
 scene.world=bpy.data.worlds.new('Muted ocean daylight');scene.world.use_nodes=True
 scene.world.node_tree.nodes['Background'].inputs[0].default_value=(*background,1)
 scene.world.node_tree.nodes['Background'].inputs[1].default_value=.46
def light(scene,name,p,target,power,color,size):
 d=bpy.data.lights.new(name,'AREA');o=bpy.data.objects.new(name,d);scene.collection.objects.link(o);o.location=p
 o.rotation_euler=(Vector(target)-o.location).to_track_quat('-Z','Y').to_euler();d.energy=power;d.color=color;d.shape='DISK';d.size=size
def look(scene,p,t,orth,name):
 d=bpy.data.cameras.new(name);o=bpy.data.objects.new(name,d);scene.collection.objects.link(o);o.location=p
 o.rotation_euler=(Vector(t)-o.location).to_track_quat('-Z','Y').to_euler();d.type='ORTHO';d.ortho_scale=orth;scene.camera=o
 return o
def plane(scene,level,size):
 mm=bpy.data.meshes.new('Stage');mm.from_pydata([(-size,-size,level),(size,-size,level),(size,size,level),(-size,size,level)],[],[(0,1,2,3)])
 o=bpy.data.objects.new('Stage floor',mm);scene.collection.objects.link(o);mm.materials.append(paint('Slate backdrop',(.022,.036,.052),.04,.73))
 return o
setup(sc,(.13,.20,.26));plane(sc,-U*.6,30)
for args in [('Warm key',(-2.8,-4.2,5.3),(0,-.4,.7),620,(1,.86,.72),3.3),('Cyan rim',(3.0,2.0,4.3),(0,-.3,.8),730,(.41,.78,1),3.2),('Soft front',(3.7,-4.5,2.8),(0,-.4,.8),270,(.75,.87,1),4)]:
 light(sc,*args)
beauty=look(sc,(3.6,-5.5,3.05),(0,-.34,.88),3.65,'Hero · modular stage')
sc.render.resolution_x=1560;sc.render.resolution_y=1050
sc.render.filepath=str(dst/'01-Half-Ring-Player-Scale.png')
# A top-down angle makes the occupied half circle clear.
top=look(sc,(0,.04,7.2),(0,-.36,0),3.16,'Top · player-centered arc')
sc.camera=beauty
# Same independent assets, arrayed for review without flattening the source meshes.
gal=bpy.data.scenes.new('02 · Components, one unit per slot');setup(gal,(.14,.19,.22));plane(gal,-.06,17)
font=bpy.data.fonts.load('/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc');font.pack()
def label(scene,text,x,y,z,size):
 f=bpy.data.curves.new(text,'FONT');f.font=font;f.body=text;f.size=size;f.align_x='CENTER';f.materials.append(M[5])
 o=bpy.data.objects.new(text,f);scene.collection.objects.link(o);o.location=(x,y,z)
tiles=[*parts]
for i,k in enumerate(tiles):
 x=(i%6-2.5)*1.19;y=(1.5-i//6)*1.34
 r,c=parts[k]; o=bpy.data.objects.new('Asset instance · '+k,None);gal.collection.objects.link(o)
 o.instance_type='COLLECTION';o.instance_collection=c;o.location=Vector((x,y,.38))-r.location
 # Offset instances of stands to preserve the reference floor/axis relationship.
 if 'stand' in k or k.startswith('rack_'):o.location.z=-.02
 if k in ('brush_L','brush_R'):
  # Hidden in the assembled stage, but present as independent models on this board.
  o.instance_type='NONE'
  for q in r.children:
   xq=bpy.data.objects.new('Board · '+q.name,q.data);gal.collection.objects.link(xq);xq.location=(x,y,.38)
 label(gal,manifest[k]['label'],x,y-.57,.02,.15)
light(gal,'Large catalog key',(-2,-4,7),(0,0,0),1550,(1,.91,.80),6)
light(gal,'Catalog fill',(5,4,6),(0,0,0),1420,(.53,.79,1),6)
look(gal,(1,-7.4,9.4),(0,-.1,.26),8.35,'Catalog · all independent units')
gal.render.resolution_x=1800;gal.render.resolution_y=1320
gal.render.filepath=str(dst/'03-Individual-Parts.png')
# Pack inherited texture images and save an editable project with all source objects.
bpy.context.window.scene=gal
bpy.ops.object.select_all(action='DESELECT')
labels=[o for o in gal.objects if o.type=='FONT']
for o in labels:o.select_set(True)
if labels:
 bpy.context.view_layer.objects.active=labels[0]
 bpy.ops.object.convert(target='MESH')
bpy.context.window.scene=sc;bpy.context.preferences.filepaths.save_version=0
bpy.data.orphans_purge(do_local_ids=True,do_linked_ids=True,do_recursive=True)
bpy.ops.file.pack_all()
bpy.ops.wm.save_as_mainfile(filepath=str(dst/'Aquatic-Drum-Kit-Individual-Parts.blend'),compress=True)
bpy.ops.render.render(write_still=True,scene=sc.name)
sc.camera=top;sc.render.filepath=str(dst/'02-Half-Ring-Top.png');sc.render.resolution_x=1150;sc.render.resolution_y=1000
bpy.ops.render.render(write_still=True,scene=sc.name)
bpy.ops.render.render(write_still=True,scene=gal.name)
