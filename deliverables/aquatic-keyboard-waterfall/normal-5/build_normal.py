from pathlib import Path
import bpy, json, math, struct, zlib
from mathutils import Vector
OUT=Path(__file__).resolve().parent
ROOT=OUT.parents[2]
ASSET=ROOT/'mc-unified/source/real-walkers/aquatic-drums-runtime/resources/assets/aquaticdrums'
# Extract only the approved editable voxel bodies, not displays, actions or characters.
old={}
for o in list(bpy.data.objects):
 if o.get('instrument_id') in ('grand','piano'):
  old[o['instrument_id']]=[(n.name,json.loads(n['voxels_json'])) for n in o.parent.children if n.get('aquatic_accessory') and n.get('voxels_json')]
assert set(old)=={'piano','grand'}
for ob in list(bpy.data.objects):bpy.data.objects.remove(ob,do_unlink=True)
for c in list(bpy.data.collections):bpy.data.collections.remove(c)
initial=bpy.context.scene
def linear(v):return v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4
def mat(h):
 n='#'+h.upper()
 m=bpy.data.materials.get(n) or bpy.data.materials.new(n)
 m.diffuse_color=(*(linear(int(h[i:i+2],16)/255) for i in (0,2,4)),1)
 return m
faces=[((0,0,-1),(0,2,3,1)),((0,0,1),(4,5,7,6)),((0,-1,0),(0,1,5,4)),((0,1,0),(2,6,7,3)),((-1,0,0),(0,4,6,2)),((1,0,0),(1,3,7,5))]
def mesh(col,name,boxes):
 v=[];f=[];colors=[]
 for a,b,color,sides in boxes:
  k=len(v)
  v.extend((b[0] if i&1 else a[0],b[1] if i&2 else a[1],b[2] if i&4 else a[2]) for i in range(8))
  for idx in sides:f.append(tuple(k+j for j in faces[idx][1])); colors.append(color)
 m=bpy.data.meshes.new(name);m.from_pydata(v,[],f);m.update()
 palette=list(dict.fromkeys(colors))
 for c in palette:m.materials.append(mat(c))
 ci={c:i for i,c in enumerate(palette)}
 for poly,c in zip(m.polygons,colors):poly.material_index=ci[c]
 o=bpy.data.objects.new(name,m);col.objects.link(o);return o

def box(col,n,center,size,c):
 a=tuple(p-s*.5 for p,s in zip(center,size)); b=tuple(p+s*.5 for p,s in zip(center,size))
 return mesh(col,n,[(a,b,c,range(6))])
def body(col,kind):
 wb=kind=='grand'
 for name,rows in old[kind]:
  if wb and '键盘' in name:continue
  pts={(x,-y-9,z):c for x,y,z,c in rows if wb or z<15}
  k=1.71 if wb else 1.12
  mesh(col,name,[((x*k,y,z),((x+1)*k,y+1,z+1),c,tuple(i for i,(d,_) in enumerate(faces) if tuple(t+s for t,s in zip((x,y,z),d)) not in pts)) for (x,y,z),c in pts.items()])
 if wb:
  box(col,'Mother of pearl · fallboard rail',(0,2.50,16.15),(48.5,1,1.05),'69A1A0')
  box(col,'Player bench · pearl seat',(0,-12,9.0),(18,6,1.3),'42717B')
  for x in [-7.2,7.2]:
   for y in [-14,-10]:
    box(col,'Bench leg',(x,y,4.2),(1.35,1.5,8.7),'24384B')
 else:
  for j,h in enumerate(('D49387','71D2C5','DBBE78')):
   box(col,'Shell keyboard · control '+str(j+1),(11.7+j*.75,-.7,15.25),(.50,.46,.48),h)
  box(col,'Shell keyboard · strip display',(11.7,1,15.28),(4.8,.63,.45),'62A8A4')
  box(col,'Exhibit riser (not part of the instrument)',(0,.35,7),(5,3,12),'233947')
def read_rgb_png(p):
 from array import array
 # Blender decodes PNG into sRGB-equivalent float values for an ordinary image.
 im=bpy.data.images.load(str(p),check_existing=True)
 raw=array('f',[0])*(im.size[0]*im.size[1]*4); im.pixels.foreach_get(raw)
 return im.size[0],im.size[1],raw
W,H,pixels=read_rgb_png(ASSET/'textures/item/fish_cue.png')
def fish_mesh(col,i):
 src=json.loads((ASSET/f'models/item/fish_cue_{i}.json').read_text())
 dirs={'down':0,'up':1,'north':2,'south':3,'west':4,'east':5}
 lo=min(e['from'][1] for e in src['elements']); hi=max(e['to'][1] for e in src['elements'])
 width=max(e['to'][0] for e in src['elements'])-min(e['from'][0] for e in src['elements'])
 result=[]
 for e in src['elements']:
  u,v,_,_=next(iter(e['faces'].values()))['uv']
  ix=int(u*W/16);iy=H-1-int(v*H/16); pos=(iy*W+ix)*4
  color=''.join(f'{min(255,max(0,round(255*j))):02x}' for j in pixels[pos:pos+3])
  conv=lambda t:((t[0]-8)/width,(t[2]-8)/width,(t[1]-lo)/(hi-lo))
  # Mesh nose is lowest point: source oriented down already (head is low Y).
  result.append((conv(e['from']),conv(e['to']),color,[dirs[d] for d in e['faces']]))
 return mesh(col,f'Approved fish silhouette {i}',result)
def group(sc,n):
 c=bpy.data.collections.new(n);sc.collection.children.link(c);return c
def camera(sc,col,center,dis,scale):
 c=bpy.data.cameras.new('Orthographic | 3D preview')
 o=bpy.data.objects.new(c.name,c);col.objects.link(o);o.location=Vector(center)+Vector(dis)
 o.rotation_euler=(Vector(center)-o.location).to_track_quat('-Z','Y').to_euler()
 c.type='ORTHO';c.ortho_scale=scale;c.clip_end=500;sc.camera=o
def segment(col,name,a,b,width,color):
 o=box(col,name,(0,0,0),(width,width,1),color)
 delta=Vector(b)-Vector(a); o.location=(Vector(a)+Vector(b))*.5
 o.rotation_mode='QUATERNION';o.rotation_quaternion=delta.to_track_quat('Z','Y')
 o.scale.z=delta.length
 return o
def mark(sc,n,fr): sc.timeline_markers.new(n,frame=fr)
def curve_lerp(o):
 if not o.animation_data or not o.animation_data.action:return
 for fc in o.animation_data.action.fcurves:
  for p in fc.keyframe_points:p.interpolation='LINEAR'
def make(wb):
 title='01 Grand Piano · 88 Keys' if wb else '02 Portable Shell Keyboard · 25 Keys'
 sc=bpy.data.scenes.new(title)
 staff=group(sc,'01 · Original voxel instrument')
 keys=group(sc,'02 · Independent keyboard keys / MIDI pitch')
 drops=group(sc,'03 · Descending fish / press target')
 guides=group(sc,'04 · Physical guides and chord ties')
 studio=group(sc,'05 · Exhibit and camera')
 body(staff,'grand' if wb else 'piano')
 m0,m1=(21,108) if wb else (60,84)
 step=.92 if wb else 1.45
 whites=[m for m in range(m0,m1+1) if m%12 not in {1,3,6,8,10}]
 key={}; ky0=-4.4 if wb else -3.6; z0=15.4
 names='C C# D D# E F F# G G# A A# B'.split()
 for m in range(m0,m1+1):
  dark=m not in whites
  if dark:x=(whites.index(m-1)+.5-(len(whites)-1)/2)*step
  else:x=(whites.index(m)-(len(whites)-1)/2)*step
  y=ky0+(2.19 if dark else 0)
  height=.75 if dark else .56
  z=z0+(height/2+.45 if dark else height/2)
  cname=names[m%12]+str(m//12-1)
  o=box(keys,f'{m:03} · {cname} · '+('black' if dark else 'white'),(0,0,0),
        (step*(.56 if dark else .965),3.35 if dark else 6.25,height),
        ('283D51' if dark else ('EEE8D6' if m%4 else 'E6DDC1')))
  o.location=(x,y,z);o['midi']=m;o['natural']=not dark
  key[m]=(o,x,y,z,height)
 assert len(key)==(88 if wb else 25) and len(whites)==(52 if wb else 15)
 # All fish fall straight down their own waterfall lane. End is a
 # separate half-ring catch height; MIDI still links each event to a key.
 if not wb:
  sc['decorative_only']=True
 def path(m,t):
  angle=math.radians(-80+160*(m-m0)/(m1-m0))
  ax=36*math.sin(angle)
  ay=-13+24*math.cos(angle)
  return Vector((ax,ay,43.0+(26.3-43.0)*t))
 events=([(52,[45,57,69]),(70,[63]),(88,[48,60,64,67,84]),(109,[79]),(126,[54,72,86]),
          (144,[50,62,65,69]),(163,[91]),(182,[48,64,67,72]),(204,[74]),(224,[48,60,64,67])]
         if wb else [])
 used=sorted({m for _,ns in events for m in ns})
 for m in key if wb else []:
  points=[path(m,t) for t in (0,.72,.82,.91,1)]
  for j,(a,b) in enumerate(zip(points,points[1:])):
   segment(guides,f'Lane {m:03} · segment {j+1}',a,b,.064 if m in used else .027,
           '527682' if m in used else '2A4956')
 # Physical marine canopy behind the waterfall, including a stepped
 # cyan foam crest. The thin slat gaps preserve viewthrough in Workbench.
 surf=group(sc,'05 · Marine half-ring · midnight surf and foam')
 darks=('1B3249','20394F','203C54','1C384E')
 def shore(a):
  angle=math.radians(-80+160*a)
  return Vector(((37.4 if wb else 22.4)*math.sin(angle),
                 (-13 if wb else -10)+(25.6 if wb else 18.6)*math.cos(angle)+1.40,0))
 def crest(a):
  return (42.1 if wb else 34.1) + round((1.25*math.sin(a*math.tau*2.6+.82)+
      .57*math.sin(a*math.tau*5.1+1.82))/.34)*.34
 slices=88 if wb else 53
 for i in range(slices if wb else 0):
  u=(i+.5)/slices
  envelope=math.sin(u*math.pi)**.55
  center=shore(u);zz=crest(u)
  q=(8.3+1.05*math.sin(i*.36) if wb else 6.6+.82*math.sin(i*.39))*envelope
  # Seven tiers: narrow/sparse strips at the edges, near-black widest body.
  # Open geometry softens the outline in Workbench as well as in the game-style renderer.
  for j,coverage in enumerate((.18,.41,.63,.81,.76,.58,.22)):
   if (j==0 and i%3==0) or (j==6 and i%4==0) or (i%5==0 and j==1):continue
   d=coverage*min(1,envelope*1.5)/slices*.49
   A,B=shore(u-d),shore(u+d)
   lo=zz-q+q*j/7;hi=lo+q/7*(.72 if j in (0,6) else .96)
   depth=.10
   v=[(A.x,A.y,lo),(B.x,B.y,lo),(B.x,B.y,hi),(A.x,A.y,hi),
      (A.x,A.y+depth,lo),(B.x,B.y+depth,lo),(B.x,B.y+depth,hi),(A.x,A.y+depth,hi)]
   m=bpy.data.meshes.new(f'Surf panel {i+1:03}/{j}')
   m.from_pydata(v,[],[(0,3,2,1),(4,5,6,7),(0,4,7,3),(1,2,6,5),(0,1,5,4),(3,7,6,2)])
   color=('182B3E' if j in (0,6) else darks[(i//5+i//19)%4])
   m.materials.append(mat(color));m.update()
   o=bpy.data.objects.new(m.name,m);surf.objects.link(o);o['porosity']=1-coverage
  if envelope>.62 and i%19 in (3,4,5,8,9,10,11,15,17):
   A,B=shore(u-.27/slices),shore(u+.27/slices)
   c='8BCAD2' if i%8 not in (1,2,3) else 'B5DDDA'
   segment(surf,f'Sea foam {i:02}',A+Vector((0,-.12,zz-.08)),B+Vector((0,-.12,zz-.08)),.15,c)
  if envelope>.39 and i%23 in (3,7,11,19):
   z=zz-1.06-(i%4)*.14
   A,B=shore(u-.18/slices),shore(u+.18/slices)
   segment(surf,f'Spray fleck {i:02}',A+Vector((0,-.16,z)),B+Vector((0,-.16,z)),.105,'518391')
 # NORMAL spans are measured in five consecutive whites, not five semitones.
 # This short animation demonstrates the independent/paired hand widths only.
 regions=group(sc,'06 · Normal difficulty · five whites per hand')
 if wb:
  moves=[(1,53,62),(34,53,62),(63,53,69),(88,53,65),(94,53,65),
         (126,57,65),(151,57,65),(180,60,69),(204,55,64),(224,57,65),(230,57,65)]
  for f,label in [(1,'Both nets follow, normal 5+5'),(34,'Left net holds; right glides'),
                  (94,'Right holds; released left glides'),(126,'The two spans touch'),
                  (151,'Both released; slide together')]:mark(sc,label,f)
  indexed=[(f,whites.index(l),whites.index(r)) for f,l,r in moves]
  def white_pitch(index):
   n=math.floor(index)
   return whites[n]+(whites[n+1]-whites[n])*(index-n)
  sc['normal_white_keys_per_hand']=5
  sc['beginner_white_keys_per_hand']=7
  sc['expert_white_keys_per_hand']=4
  sc['motion_scope']='Illustrative two-net animation only; not an input or scoring prototype.'
  sc['two_hand_demo_frames_json']=json.dumps(moves)
  for side,hand,hue,dim in [('L',1,'85DDCE','549D9C'),('R',2,'E9ACBA','AA748B')]:
   root=bpy.data.objects.new(f'{side} · animated normal catch band · 5 white keys',None)
   regions.objects.link(root);root['catch_band']=True;root['white_width']=5
   root['first_pitch']=moves[0][hand];root['last_pitch']=whites[whites.index(moves[0][hand])+4]
   root['mouse_hold']='left' if side=='L' else 'right'
   segs=[]
   PORT_MARGIN=.43
   def at(i,vertical):
    return path(white_pitch(i),vertical)+Vector((0,-PORT_MARGIN,0))
   def line_obj(label,w,color,u,t,v,z):
    ob=box(regions,f'{side} {label}',(0,0,0),(w,w,1),color)
    ob.rotation_mode='QUATERNION';ob.parent=root;segs.append((ob,u,t,v,z))
   count=14
   for t in (.91,1.0):
    for j in range(count):
     line_obj('normal rail',.22 if t==1 else .13,hue,-.5+5*j/count,t,-.5+5*(j+1)/count,t)
   for j in range(15):
    u=-.5+5*j/14
    line_obj('open ribbon',.14 if j%2==0 else .082,dim,u,.91,u,1.0)
   for u in (-.5,4.5):line_obj('outer boundary',.24,hue,u,.89,u,1.02)
   for (fa,*_), (fb,*__) in zip(indexed,indexed[1:]):
    ia=next(q[hand] for q in indexed if q[0]==fa); ib=next(q[hand] for q in indexed if q[0]==fb)
    for f in range(fa,fb+1):
     t=(f-fa)/(fb-fa); t=t*t*(3-2*t)
     i=ia+(ib-ia)*t
     root['white_start_index']=i;root.keyframe_insert('["white_start_index"]',frame=f)
     for o,u,tv,v,zv in segs:
      a,b=at(i+u,tv),at(i+v,zv)
      delta=b-a;o.location=(a+b)*.5;o.rotation_quaternion=delta.to_track_quat('Z','Y')
      o.scale.z=delta.length
      for prop in ('location','rotation_quaternion','scale'):o.keyframe_insert(prop,frame=f)
 # Long rails expose the curvature from any view, especially in the oblique orbit.
 for h,zoffset,width,color in ([(0,.57,.24,'71AAAD'),(.11,.10,.11,'49818B'),(1,0,.10,'416C77')] if wb else []):
  arc=[path(m,h)+Vector((0,0,zoffset)) for m in key]
  for j,(a,b) in enumerate(zip(arc,arc[1:])):segment(guides,f'Canopy rail {h:.2f} / {j:02}',a,b,width,color)

 species=(2,3,4,5,6)
 library=[fish_mesh(drops,i) for i in species]
 for t in library:t.hide_render=True;t.hide_viewport=True
 for i,(due,notes) in enumerate(events):
  mark(sc,'Chord · simultaneous' if len(notes)>1 else 'Note',due)
  pts=[]
  for j,m in enumerate(notes):
   base,x,y,z,h=key[m]; impact=z+h/2
   o=bpy.data.objects.new(f'F{due:03} | {base.name}',library[(i+j)%len(library)].data)
   drops.objects.link(o);o['midi']=m;o['arrive_frame']=due;o['head_touches_key']=True
   fishsize=(step*1.08,step*.92,3.8 if wb else 3.05)
   o.rotation_mode='QUATERNION'
   spawn=max(1,due-61)
   for j in range(19):
    t=j/18
    fr=spawn+(due-spawn)*t
    if t==1: fr=due
    o.location=path(m,t)
    # Positive local Z points tailward; nose leads along the downward path.
    tangent=path(m,min(1,t+.013))-path(m,max(0,t-.013))
    o.rotation_quaternion=(-tangent).to_track_quat('Z','Y')
    o.keyframe_insert('location',frame=fr);o.keyframe_insert('rotation_quaternion',frame=fr)
   for frame,size in [(max(0,spawn-1),(0,0,0)),(spawn,fishsize),(due,fishsize),(due+1,(0,0,0))]:
    o.scale=size;o.keyframe_insert('scale',frame=frame)
   for f,dz in [(due,0),(due+2,-.39 if m in whites else -.25),(due+8,0)]:
    base.location.z=z+dz;base.keyframe_insert('location',frame=f)
   curve_lerp(o);curve_lerp(base)
   pts.append((x,y,impact))
  if len(pts)>1:
   # Tie adjacent chord heads, along the same curved path and same clock.
   for pair,(ma,mb) in enumerate(zip(notes,notes[1:])):
    tie=box(guides,f'Pearl chord {due} / {pair}',(0,0,0),(.09,.09,1),'B2936C')
    tie.rotation_mode='QUATERNION'
    spawn=max(1,due-61)
    for j in range(19):
     t=j/18; f=spawn+(due-spawn)*t
     a,b=path(ma,t),path(mb,t)
     a.z+=2.14;b.z+=2.14
     delta=b-a;tie.location=(a+b)*.5;tie.rotation_quaternion=delta.to_track_quat('Z','Y');tie.scale.z=delta.length
     for prop in ('location','rotation_quaternion','scale'):tie.keyframe_insert(prop,frame=f)
    for f,h in [(0,True),(spawn,False),(due+1,True)]:
     tie.hide_render=h;tie.hide_viewport=h;tie.keyframe_insert('hide_render',frame=f);tie.keyframe_insert('hide_viewport',frame=f)
    curve_lerp(tie)
 for m in used:
  _,x,y,z,h=key[m]
  box(guides,f'Keystone {m}',(x,y-2.36,z+h*.57),(step*.36,.22,.10),'80C6C8')
 box(studio,'Slate ocean stage',(0,11,-.70),(210,170,1.25),'142636')
 for x in range(-30,31,5):
  for y in (-17,35):
   box(studio,'Stage brass tick',(x,y,-.02),(1.4,.25,.10),'567780')
 camera(sc,studio,(0,4,23.4) if wb else (0,-1,11.5),(26,-81,42) if wb else (19,-63,35),89 if wb else 43)
 sc.frame_start=1;sc.frame_end=230;sc.render.fps=24
 sc.render.engine='BLENDER_WORKBENCH'
 sh=sc.display.shading;sh.light='STUDIO';sh.studiolight_rotate_z=.2;sh.color_type='MATERIAL';sh.show_cavity=True;sh.cavity_type='BOTH';sh.show_shadows=True;sh.background_type='WORLD'
 sc.world=bpy.data.worlds.new('Deep ink '+title);sc.world.color=(.010,.020,.033)
 sc.view_settings.view_transform='Standard'
 sc.render.resolution_x=1160;sc.render.resolution_y=780;sc.render.resolution_percentage=100
 sc.render.image_settings.file_format='PNG'
 sc['design']='Straight vertical fish lanes → ring-height catches; Blender-only' if wb else 'Decorative prop only'
 sc['white_key_count']=len(whites); sc['black_key_count']=len(key)-len(whites)
 sc.frame_set(126)
 return sc
grand=make(True); portable=make(False)
bpy.context.window.scene=grand
bpy.data.scenes.remove(initial)
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(OUT/'Aquatic-Keyboard-Waterfall-Normal-5.blend'),compress=True)
for sc,n in [(grand,'01-Grand-88-Normal-5')]:
 bpy.context.window.scene=sc
 sc.render.filepath=str(OUT/(n+'.png'))
 bpy.ops.render.render(write_still=True)
