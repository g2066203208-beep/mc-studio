"""Bake canonical Tideglass tablature and 3D fish input mapping into Blender."""
import bpy, json, math
from pathlib import Path
from mathutils import Vector

out=Path(__file__).resolve().parent
top=out.parents[1]
chart=top/'mc-unified/source/real-walkers/aquatic-instruments-runtime/guitar_charts/tideglass.guitar.json'
g=json.loads(chart.read_text())
assert g['tuning_midi_high_to_low']==[64,59,55,50,45,40]
bpy.ops.wm.open_mainfile(filepath=str(out.parent/'aquatic-guitar-lanes-3d/fish-version/Aquatic-Guitar-3D-Fish.blend'))
s=bpy.context.scene
s.name='Tideglass | Guitar TAB & Five 3D Game Rails'
s.render.resolution_x=1280; s.render.resolution_y=1000; s.render.resolution_percentage=100
s.render.fps=30
s.camera.data.lens=23
s.camera.rotation_euler=(Vector((-25.,-35.,19.6))-s.camera.location).to_track_quat('-Z','Y').to_euler()
s.cycles.samples=25; s.cycles.use_denoising=False

def rgba(h):
    def linear(v): return v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4
    return (*(linear(int(h[i:i+2],16)/255) for i in (0,2,4)),1)
def ink(n,c,energy=1):
    m=bpy.data.materials.new(n); m.diffuse_color=rgba(c); m.use_nodes=True
    nodes=m.node_tree.nodes; nodes.clear(); o=nodes.new('ShaderNodeOutputMaterial');p=nodes.new('ShaderNodeEmission')
    p.inputs['Color'].default_value=rgba(c);p.inputs['Strength'].default_value=energy;m.node_tree.links.new(p.outputs[0],o.inputs[0]);return m
paper=ink('Muted blue charcoal / reference base','0F303D')
rim=ink('Frame rail / matte aqua','3F7280')
hair=ink('Six real guitar strings / plate ruled lines','426777')
cream=ink('Fret notation / pearl enamel','E2ECE5',1.4)
soft=ink('Markings / cool mother of pearl','9CBEC5',1.18)
gold=ink('Current Am measure / muted brass','E7BA75',1.2)
dark=ink('Pip background / deep navy','15384B')
chip=[ink(f'Event {i+1} note marker',p,1.27) for i,p in enumerate(['79CDBC','E9B47D','9ECFF2','DDD0F4','D5DF9C'])]

def cc(n):
    c=bpy.data.collections.new(n);s.collection.children.link(c);return c
stand=cc('07 · Actual six-string TAB plate / static reference')
badges=cc('08 · Time IDs and 3D fish-event labels')
worldtext=cc('09 · Guide labels / no HUD')
s.frame_set(28); bpy.context.view_layer.update()
backdrop=next(o for o in s.objects if o.name.startswith('Room-sized background plane'))
for p in backdrop.data.vertices:
    if p.co.z<0:p.co.z=-103
backdrop.data.update()
q=s.camera.matrix_world.to_quaternion()
u=q@Vector((1,0,0));v=q@Vector((0,1,0));n=q@Vector((0,0,1))
# A board with thickness, physically below the five 3D input tracks.
origin=Vector((-25.,-36.2,7.38))
font=bpy.data.fonts.load('/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc',check_existing=True)
mono=bpy.data.fonts.load('/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf',check_existing=True)
def pt(x,y,depth=0):return origin+u*x+v*y+n*depth
def text(nm,value,pos,size,mat,to=stand,align='LEFT',f=None):
    c=bpy.data.curves.new(nm,'FONT'); c.body=str(value);c.align_x=align;c.align_y='CENTER';c.size=size;c.font=f or font
    c.extrude=.001;c.resolution_u=4
    o=bpy.data.objects.new(nm,c);to.objects.link(o);o.location=pos;o.rotation_mode='QUATERNION';o.rotation_quaternion=q;o.data.materials.append(mat);return o
def plate(nm,x0,y0,x1,y1,mat,depth=.02):
    verts=[pt(x,y,depth) for x,y in ((x0,y0),(x1,y0),(x1,y1),(x0,y1))]
    me=bpy.data.meshes.new(nm);me.from_pydata(verts,[],[(0,1,2,3)]);me.update()
    o=bpy.data.objects.new(nm,me);stand.objects.link(o);o.data.materials.append(mat);return o
p=plate('TAB board · physical surface',-19,-6.6,19,6.6,paper)
t=p.modifiers.new('Board depth','SOLIDIFY');t.thickness=.14
for a,b,c,d in ((-19,-6.6,19,-6.54),(-19,6.54,19,6.6),(-19,-6.6,-18.94,6.6),(18.94,-6.6,19,6.6)):
    plate('Refined perimeter',a,b,c,d,rim,.041)
text('TAB heading','吉他六线谱 / TIDEGLASS',pt(-17.8,5.65,.075),1.31,cream)
text('Meter and tempo','标准调弦   ·   4/4   ·   ♩ = 96',pt(17.8,5.67,.075),1.02,soft,align='RIGHT')
for x,title,mi,ma in [(-8.45,'Am',-15.2,-.54),(9.15,'G',.45,17.8)]:
    text(title,title,pt(x,3.98,.08),.92,gold if title=='Am' else cream,align='CENTER',f=mono)
    for j,name in enumerate('eBGDAE'):
        yy=2.53-.955*j
        plate('string '+name,mi,yy-.022,ma,yy+.022,hair,.043)
for j,name in enumerate('eBGDAE'):
    text(f'String {j+1}',name,pt(-16.35,2.53-j*.955,.076),.70,cream,align='CENTER',f=mono)
for wd in (-.50,.42,17.8,17.96):
    plate('Barline',wd-.023,-2.27,wd+.023,2.53,soft,.049)
def shape(nm,points,mat,depth=.083):
    me=bpy.data.meshes.new(nm)
    me.from_pydata([pt(x,y,depth) for x,y in points],[],[tuple(range(len(points)))]);me.update()
    o=bpy.data.objects.new(nm,me);stand.objects.link(o);o.data.materials.append(mat)
    return o

text('Duration row','时值',pt(-16.35,-3.01,.075),.75,soft,align='CENTER')
text('Beat row','拍点',pt(-16.35,-3.92,.075),.75,soft,align='CENTER')
for j,(pm,b) in enumerate(zip([(-15.2,-.54),(.45,17.8)],g['bars'])):
    left,right=pm
    for i,(tick,dur,lane,frets) in enumerate(b['attacks']):
        idx=5*j+i+1
        x=left+1.23+(right-left-2.45)*tick/1440
        text(f'Event ID {idx}',f'{idx:02d}',pt(x,3.33,.073),.60,chip[i] if j==0 else soft,align='CENTER',f=mono)
        for string,fret in frets:
            yy=2.53-(string-1)*.955
            plate('Fret knockout',x-.31,yy-.40,x+.35,yy+.42,paper,.053)
            text(f'Bar {j+1}, event {idx}, string {string}',fret,pt(x,yy,.091),1.00,cream,align='CENTER',f=mono)
        # Built from 3D opaque engraving polygons, no reliance on font
        # availability. Filled slanted head + stem = quarter; one flag = eighth.
        cy=-3.24
        shape(f'Rhythm {idx} / filled notehead',[(x+dx,cy+dy) for dx,dy in
              ((-.22,-.08),(-.15,-.18),(.02,-.15),(.16,-.04),(.15,.11),(.02,.15),(-.13,.08))],cream)
        plate(f'Rhythm {idx} / stem',x+.09,cy-.03,x+.17,cy+.69,cream,.083)
        if dur==240:
            shape(f'Rhythm {idx} / eighth flag',[(x+dx,cy+dy) for dx,dy in
                  ((.12,.69),(.28,.57),(.46,.42),(.43,.23),(.38,.21),(.35,.36),(.19,.46),(.12,.52))],cream)
        beat=["1","2","+","3","4"][i]
        text(f'Beat {idx}',beat,pt(x,-3.92,.089),.74,soft,align='CENTER',f=mono)
plate('TAB bottom separator',-17.8,-4.44,17.8,-4.40,rim,.047)
text('How to read tab','0 ＝ 空弦     数字 ＝ 品位     同列数字 ＝ 同时弹奏',pt(-17.8,-5.09,.072),.80,cream)
text('Controls mapping','上方五轨只负责接鱼；每条鱼对应一个起音，和弦也只接一次。',pt(-17.8,-5.96,.072),.74,soft)

tide=bpy.data.objects['Ocean-surface tide · tiny drift']
fishcol=next(c for c in s.collection.children if 'Real voxel fish' in c.name)
old=sorted(fishcol.objects,key=lambda o:o.name)
for a in list(s.objects):
    if a.name.startswith(('Mouse catch ·','Pointer scale tick')):
        bpy.data.objects.remove(a,do_unlink=True)

def rail(t,l):
    return Vector((-12.55-.83*(-5+40*t),-35-.43*(-6.0+5.8*math.sin(math.pi*t)+.29*l-1.08),
                  9.45+.83*(9.1+l*3.98+1.45*math.sin(math.pi*t)+.38*t)))

def motion(o,meta):
    k,l,start=meta
    lead=75.; target=.115
    first=start-(.95-target)*lead
    last=start+.7
    o.parent=tide
    o.animation_data_clear()
    for f in range(1,181):
        t=target+(start-f)/lead
        o.hide_render=not(first<=f<=last)
        o.hide_viewport=o.hide_render
        o.keyframe_insert('hide_render',frame=f);o.keyframe_insert('hide_viewport',frame=f)
        o.location=rail(t,l)+Vector((0,1.05,.61+.08*math.sin((f+k*6)*.19)))
        o.keyframe_insert('location',frame=f)
    o['arrival_frame']=start
    o['lane_number']=l+1

for p,bar in enumerate(g['bars']):
    for i,(tick,dur,lane,frets) in enumerate(bar['attacks']):
        k=5*p+i+1;l=lane-1;start=28+(p*4+tick/480)*60/g['bpm']*s.render.fps
        # Duplicate the approved voxel fish and preserve its independent animated shape keys.
        src=old[i]; ob=src.copy();fishcol.objects.link(ob)
        ob.name=f'Tideglass event {k:02d} / rail {lane}'
        motion(ob,(k,l,start))
        ob['string_fret_pairs']=json.dumps(frets)
        ob['length_ticks']=dur
        meta=(k,l,start)
        label=text(f'Event matching badge {k:02d}',f'{k:02d}',Vector((0,0,0)),.64,chip[i],badges,'CENTER',mono)
        label.parent=ob; label.location=n*.5-v*.95
        for f in range(1,181):
            label.hide_render=not(start-(.95-.115)*75<=f<=start+.7)
            label.hide_viewport=label.hide_render
            label.keyframe_insert('hide_render',frame=f)
            label.keyframe_insert('hide_viewport',frame=f)
        for fc in label.animation_data.action.fcurves:
            for kp in fc.keyframe_points:kp.interpolation='CONSTANT'

for ob in old: bpy.data.objects.remove(ob,do_unlink=True)
def label(nm,content,pos,size,mat):
    return text(nm,content,Vector(pos),size,mat,worldtext)
label('Rules header','演奏区 / 5 条三维接鱼轨',(-8.65,-34.5,35.0),1.16,cream)
label('Direction','音符鱼  ←  从右向左',(-32.8,-34.5,34.95),.73,soft)

# 3D target gates mark one interaction position on each input rail. There
# are five gates, but none of these are notation strings.
def ring(nm,p,r,material):
    c=bpy.data.curves.new(nm,'CURVE');c.dimensions='3D';c.bevel_depth=.054;c.bevel_resolution=3
    sp=c.splines.new('POLY');steps=32;sp.points.add(steps-1)
    for i,k in enumerate(sp.points):
        d=i/steps*math.tau;k.co=(*(p+u*r*math.cos(d)+v*r*math.sin(d)),1)
    sp.use_cyclic_u=True;o=bpy.data.objects.new(nm,c);worldtext.objects.link(o);o.data.materials.append(material);o.parent=tide
for l in range(5):
    p=rail(.115,l)+Vector((0,1.84,.63))
    ring(f'Actual catch point {l+1}',p,.68,gold if l==2 else rim)
    text(f'Rail label {l+1}',str(l+1),p-u*1.05,.50,soft,worldtext,'CENTER',mono)

for ob in fishcol.objects:
    for fcur in ob.animation_data.action.fcurves:
        for kp in fcur.keyframe_points:
            kp.interpolation='CONSTANT' if fcur.data_path.startswith('hide_') else 'LINEAR'

s.frame_start=1;s.frame_end=178;s.frame_set(27); bpy.context.view_layer.update()
from bpy_extras.object_utils import world_to_camera_view as project
pheads=[project(s,s.camera,o.matrix_world.translation) for o in fishcol.objects if not o.hide_render]
assert len(pheads)==5, [(o.name,o.hide_render) for o in fishcol.objects]
assert all(0<a.x<1 and 0<a.y<1 for a in pheads),pheads
print('Visible first bar projected fish:',[(round(a.x,3),round(a.y,3)) for a in pheads])
bpy.context.preferences.filepaths.save_version=0
bpy.ops.file.pack_all()
s.render.filepath=str(out/'Tideglass-Guitar-TAB.png')
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Tideglass-Guitar-TAB.blend'),compress=True)
bpy.ops.render.render(write_still=True)
