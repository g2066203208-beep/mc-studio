"""Editable accurately scaled 88-key electronic prop for Blender 4.x."""
import bpy, math
from pathlib import Path
from mathutils import Vector
o=Path(__file__).resolve().parent
C=1.302  # meters, electronic keyboard chassis
w=.02235 # white-to-white spacing, meters
n0,n1=21,108
white_notes=[n for n in range(n0,n1+1) if n%12 not in {1,3,6,8,10}]
scene=bpy.data.scenes.new('02 Electronic Keyboard · 88 Keys')
scene.unit_settings.system='METRIC';scene.unit_settings.scale_length=1
scene['span_meters']=C; scene['white_keys']=52;scene['black_keys']=36
scene['scope']='Decoration only · A0–C8 · independent keyboard meshes'
def group(n):
 c=bpy.data.collections.new(n);scene.collection.children.link(c);return c
case=group('01 · Shell chassis');keys=group('02 · Full A0–C8 keyboard')
controls=group('03 · Panel, display, speaker grilles');studio=group('04 · Studio staging')
mats={}
def mat(s):
 if s in mats:return mats[s]
 lin=lambda k:k/12.92 if k<.04045 else ((k+.055)/1.055)**2.4
 m=bpy.data.materials.new('Electronic · '+s);m.diffuse_color=(*(lin(int(s[i:i+2],16)/255) for i in (0,2,4)),1)
 mats[s]=m;return m
def box(col,n,p,size,c,bevel=0):
 x,y,z=[d/2 for d in size]
 v=[(a*x,b*y,d*z) for d in (-1,1) for b in (-1,1) for a in (-1,1)]
 m=bpy.data.meshes.new(n);m.from_pydata(v,[],[(0,2,3,1),(4,5,7,6),(0,1,5,4),(2,6,7,3),(0,4,6,2),(1,3,7,5)])
 m.materials.append(mat(c));m.update()
 ob=bpy.data.objects.new(n,m);col.objects.link(ob);ob.location=Vector(p)
 if bevel:
  mod=ob.modifiers.new('Small case edge','BEVEL');mod.width=bevel;mod.segments=1
 return ob
def text(col,n,pt,body,size,mat_id):
 t=bpy.data.curves.new(n,'FONT');t.body=body;t.size=size;t.extrude=.00014;t.align_x='CENTER';t.align_y='CENTER'
 t.materials.append(mat(mat_id));ob=bpy.data.objects.new(n,t);col.objects.link(ob);ob.location=pt
 return ob
box(case,'Dark wrapped structural shell',(0,.010,.035),(C,.341,.062),'172632',.012)
box(case,'Teal painted brushed top shell',(0,.018,.064),(C-.004,.315,.025),'315E69',.008)
box(case,'Recess beneath key bed',(0,-.085,.076),(1.176,.166,.016),'263947',.0015)
box(case,'Full-width lower pearl lip',(0,-.157,.049),(C-.024,.012,.017),'B0A685',.003)
for x in (-.617,.617):
 box(case,'Oyster aluminum side cheek',(x,-.052,.073),(.058,.222,.021),'9EA584',.003)
 box(case,'Inset side shell cap',(x,-.055,.084),(.043,.209,.010),'426E72',.003)
for x in (-.537,.537):
 for y in (-.105,.123):
  box(case,'Small anti-slip rubber foot',(x,y,.003),(.054,.034,.007),'15202A',.001)
notes='C C# D D# E F F# G G# A A# B'.split()
for n in range(n0,n1+1):
 black=n not in white_notes
 ix=(white_notes.index(n-1)+.5 if black else white_notes.index(n))-(len(white_notes)-1)/2
 name=f'{n:03} · {notes[n%12]}{n//12-1} · '+('black' if black else 'white')
 key=box(keys,name,(ix*w,-.054 if black else -.084,.094 if black else .084),
         ((.0127 if black else w-.00085),.094 if black else .143,.016 if black else .010),
         ('233443' if black else ('EDE4CF' if n%2 else 'E7DCC5')),.00085)
 key['midi']=n;key['natural']=not black
box(controls,'Full panel brass key-shield rail',(0,.001,.088),(1.182,.008,.008),'B5A47C',.001)
box(controls,'Inset medium-width control fascia',(0,.069,.082),(.672,.113,.010),'2D505F',.004)
box(controls,'Panel central display bezel',(0,.078,.090),(.185,.065,.010),'151F2C',.003)
box(controls,'Sea-glass LCD',(0,.078,.095),(.165,.046,.003),'436F76',.002)
for j,h in enumerate((.0,.017,.009,.005,.023,.011,.015,.006,.014,.011,.025,.005)):
 if not h:continue
 box(controls,'LCD visualizer cast bars',(-.064+j*.0105,.074+h/2,.097),(.005,h,.00065),'7DD6C8',.0002)
text(controls,'88 key plaque',(0,.128,.082),'TIDAL   /   88',.012,'C7BE9F')
for side in (-1,1):
 for j in range(5):
  q=side*(.124+j*.029)
  box(controls,'Panel tabs',(q,.094,.093),(.021,.020,.011), '8FD2BE' if j==2 and side==1 else 'BCAA89' if j==0 else '203746',.0024)
  box(controls,'Panel lower controls',(q,.055,.092),(.016,.014,.008),'334856',.0015)
 q=side*.287
 box(controls,'Recessed touch strip',(q,.077,.087),(.033,.075,.010),'152734',.002)
 box(controls,'Sea-glass speed mark',(q,.081,.093),(.004,.060,.0013),'5DB8B0',.0004)
 for j in range(13):
  x=side*(.352+j*.017)
  box(controls,'Speaker slot',(x,.084,.083),(.0063,.071,.0044),'1E3340' if j%3 else '142A38',.0016)
box(studio,'Matte deep-ocean studio surface',(0,0,-.018),(4,3,.035),'142735',.004)
def camera(name,pt,d,scale):
 data=bpy.data.cameras.new(name); ob=bpy.data.objects.new(name,data);studio.objects.link(ob)
 ob.location=Vector(pt)+Vector(d);ob.rotation_euler=(Vector(pt)-ob.location).to_track_quat('-Z','Y').to_euler()
 data.type='ORTHO';data.ortho_scale=scale;data.clip_end=24
 return ob
hero=camera('01 · Chassis and 88 keys', (0,.013,.041),(.34,-1.55,1.27),1.55)
top=camera('02 · Count verification (top orthographic)',(0,0,.05),(0,0,3),1.43)
# Fix the top view roll explicitly for a left-to-right keyboard.
top.rotation_euler=(0,0,0)
scene.render.engine='BLENDER_WORKBENCH';sh=scene.display.shading
sh.light='STUDIO';sh.studiolight_rotate_z=.32;sh.color_type='MATERIAL';sh.show_cavity=True;sh.cavity_type='BOTH';sh.show_shadows=True;sh.background_type='WORLD'
scene.world=bpy.data.worlds.new('Deep sea keyboard studio');scene.world.color=(.012,.025,.042)
scene.view_settings.view_transform='Standard';scene.render.resolution_percentage=100
scene.render.image_settings.file_format='PNG';scene.camera=hero
scene.render.resolution_x=1580;scene.render.resolution_y=690
original=next((s for s in bpy.data.scenes if s.name.startswith('02 Portable')),None)
bpy.context.window.scene=scene
if original:bpy.data.scenes.remove(original)
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(o/'Aquatic-Keyboard-Grand-and-Electronic-88.blend'),compress=True)
for cam,ys,file in ((hero,690,'01-Electronic-88-Quarter'),(top,475,'02-Electronic-88-Key-Count')):
 scene.camera=cam;scene.render.resolution_y=ys;scene.render.filepath=str(o/(file+'.png'));bpy.ops.render.render(write_still=True)
