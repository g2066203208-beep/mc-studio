"""Editable Minecraft scale aquatic instruments with stock-player fit references."""
import sys, math
from pathlib import Path
from types import SimpleNamespace
import bpy
from mathutils import Vector, Matrix
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE))
from vanilla_gear import player, voxels
from charm_gear import _path

MIX="--mixed" in sys.argv
LINE="--lineup" in sys.argv or MIX
out=Path(sys.argv[sys.argv.index('--')+1]);out.mkdir(parents=True,exist_ok=True)
sc=bpy.context.scene
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
sc.render.engine='BLENDER_WORKBENCH';st=sc.display.shading
st.color_type='MATERIAL';st.light='STUDIO';st.studio_light='paint.sl'
st.show_cavity=True;st.cavity_type='BOTH';st.show_shadows=True;st.background_type='WORLD'
sc.world.color=(.014,.026,.044);sc.view_settings.view_transform='Standard'
sc.render.resolution_x=1000;sc.render.resolution_y=650;sc.render.resolution_percentage=100
sc.render.image_settings.file_format='PNG'
def collection(name,parent=None):
    c=bpy.data.collections.new(name)
    (parent.children if parent else sc.collection.children).link(c)
    return c
def root(c,n,x=0,y=0):
    o=bpy.data.objects.new(n,None);c.objects.link(o);o.location=(x,y,0)
    return SimpleNamespace(col=c,root=o,count=0)
def material(c):
    n='#'+c.upper()
    m=bpy.data.materials.get(n)
    if m:return m
    m=bpy.data.materials.new(n)
    def lin(a):return a/12.92 if a<=.04045 else ((a+.055)/1.055)**2.4
    m.diffuse_color=(*(lin(int(c[i:i+2],16)/255) for i in (0,2,4)),1)
    return m
def line(g,a,b,c):
    for q in _path(a,b):g[q]=c
def box(g,lo,hi,c):
    for x in range(lo[0],hi[0]+1):
        for y in range(lo[1],hi[1]+1):
            for z in range(lo[2],hi[2]+1):g[x,y,z]=c

def piano(k):
    ink,blue,jade,white,brass='183843','28545E','437886','E8E1C9','B99B63'
    g={}
    # Pearly portable keytar. 14 white notes in two octaves; no furniture or legs.
    for z,w in ((11,9),(12,11),(13,12),(14,13)):
        box(g,(-w,-9,z),(w-1,-5,z),blue if z>11 else ink)
        for x in (-w,w-1):
            for y in range(-9,-4):g[x,y,z]=brass
    for i in range(14):
        x=-11+i+i//2
        for y in (-9,-8,-7,-6):g[x,y,15]=white if y<-6 else "C9CEBA"
        if i%7 in (0,1,3,4,5):
            g[x+1,-9,16]=ink;g[x+1,-8,16]=ink
    # Shell trim plus three colored controls on the compact electronic keytar.
    for y,w,z in ((-9,10,12),(-10,9,13),(-11,7,13)):
        for x in range(-w,w):
            g[x,y,z]=brass if abs(x+.5)>w-1 else jade if x%3==0 else blue
    for x,c in ((10,"C88A6F"),(11,"7BC3BF"),(12,"CDB480")):g[x,-7,15]=c
    for i in range(5):
        x=-12-i;z=14+i//2
        box(g,(x,-8,z),(x,-6,z+1),ink)
        g[x,-9,z]=brass if i%2==0 else jade
    return voxels(k,"随身贝壳电子琴",g)

def stringed(k,kind):
    g={}
    # Distinct profiles; the playable part of each silhouette remains visible.
    recipes={
      "guitar": ("9F694B","65463F","E6C69C","C58860",10,(2,4,5,6,6,6,5,5,4,4,4,5,4),10,2,.74),
      "electric": ("206F79","174858","C0E3DA","58B4B6",11,(1,3,4,5,6,6,5,4,4,5,6,5),14,0,.58),
      "bass": ("433460","25283F","C4B5E2","7766AB",9,(2,4,5,5,5,4,4,3,3,4,5,4),18,1,.45),
      "violin": ("C37F6D","714656","F5D7B2","E1A68A",18,(2,3,4,4,3,2,2,3,4,3),7,0,.72),
      "cello": ("A06478","422D4A","EBD1BB","D796A1",6,(2,4,5,6,6,6,6,5,4,4,4,5,5,5,4,3),13,0,.10),
    }
    face,edge,pearl,highlight,z0,widths,nlen,step,slant=recipes[kind]
    front=-11
    for j,half in enumerate(widths):
        z=z0+j
        cx=0
        if kind=="electric":cx=-1 if j<4 else (1 if j>=9 else 0)
        if kind=="violin":cx=-1+j//5
        for x in range(cx-half,cx+half+1):
            if kind=="electric":
                if j>=9 and x in (cx+1,cx+2):continue  # sharp split horn
                if j<2 and x<cx:continue
            skin=abs(x-cx)==half or j in (0,len(widths)-1)
            g[x,front,z]=edge if skin else (highlight if ((x+2*j)%8==0 and x<cx-1) else face)
            if not skin:g[x,front+1,z]=face
            if abs(x-cx)<half-1:g[x,front+2,z]=edge
            if x==cx-half+1 and (j<5 or j>9):g[x,front,z]=pearl
    start_z=z0+len(widths)-2
    for j in range(nlen):
        x=math.floor(j*slant);z=start_z+j
        if kind in ("guitar","electric","bass","violin"):
            z=start_z+math.floor(j*.62)
        box(g,(x-1,front,z),(x+1,front+1,z),edge)
        if j%3==0:
            for xx in (x-1,x,x+1):g[xx,front,z]=highlight
        g[x,front-1,z]=pearl
    top_x=math.floor((nlen-1)*slant)
    top_z=start_z+(nlen-1 if kind=="cello" else math.floor((nlen-1)*.62))
    box(g,(top_x-1,front,top_z),(top_x+2,front+1,top_z+2),edge)
    for x,z in ((top_x-2,top_z),(top_x+3,top_z),(top_x-2,top_z+2),(top_x+3,top_z+2)):
        g[x,front+1,z]=pearl
    centre=z0+(6 if kind=="cello" else 4)
    if kind=="guitar":
        for x in range(-2,3):
            for z in range(centre-2,centre+3):
                q=x*x+(z-centre)**2
                if q<=2:g[x,front,z]="29253D"
                elif q<=5:g[x,front,z]=pearl
    if kind in ("electric","bass"):
        for z in (centre,centre+2):
            for x in range(-3,4):g[x,front-1,z]="91ADD0" if kind=="bass" else "A3E5DF"
        for x,z in ((4,centre-2),(3,centre-3)):
            g[x,front-1,z]=pearl
    if kind in ("violin","cello"):
        for side in (-1,1):
            for x,z in ((2,0),(3,1),(3,2),(2,3)):
                g[side*x,front,centre+z]=edge
        # Bow runs diagonally over the strings, visibly distinct from the neck.
        if kind=="cello":
            line(g,(-9,front-2,9),(10,front-2,19),pearl)
            line(g,(-9,front-1,9),(10,front-1,19),edge)
            box(g,(-10,front-2,8),(-8,front-1,10),edge)
        else:
            line(g,(-7,front-2,17),(9,front-2,23),pearl)
            line(g,(-7,front-1,17),(9,front-1,23),edge)
    if kind!="guitar":
        for x in (-1,1):
            for z in range(z0+2,start_z):g[x,front-1,z]=pearl
    for x in range(-2,3):g[x,front-1,z0+2]=highlight
    return voxels(k,kind,g)

def drums(k):
    # This preview uses separate meshes: 4 free instruments and one
    # hand-held weapon model. An eventual summon spawns entities, not blocks.
    for i,(cx,cy,r,z0) in enumerate(((-11,-9,4,10),(11,-9,4,10),(-6,-13,5,7),(6,-14,4,8)),1):
        drum={}
        for x in range(cx-r,cx+r+1):
            for y in range(cy-r,cy+r+1):
                q=(x-cx)**2+(y-cy)**2
                if q>r*r+1:continue
                for z in range(z0,z0+5):
                    if z in (z0,z0+4) or q>(r-1)**2:
                        drum[x,y,z]="E2D1A7" if z==z0+4 and q<(r-1)**2 else "D89F7F" if z in (z0,z0+4) else ("B3839C" if (x+z)%4==0 else "744D70")
        box(drum,(cx-1,cy-1,z0-1),(cx,cy,z0-1),"617E88")
        entity=voxels(k,f"召唤贝鼓 {i}",drum)
        entity["summoned_entity_preview"]=True
        entity["not_a_block"]=True
    g={}
    for side in (-1,1):
        line(g,(side*5,-6,15),(side*8,-10,20),"8CB2AD")
        line(g,(side*5,-6,15),(side*6,-7,16),"D2A86F")
        box(g,(side*8-1,-11,20),(side*8,-10,21),"EDCD91")
    return voxels(k,"手持鼓槌",g)

def flute(k):
    g={}
    for x in range(-3,15):
        box(g,(x,-8,24),(x,-7,25),"719F98")
        g[x,-9,24]="BCBC92" if x%3==0 else "90C1B4"
        if x in (-3,13,14):box(g,(x,-9,23),(x,-7,26),"D1A66C")
        if x in (1,3,5,7,9,11):g[x,-8,26]="25474A"
    for x in (10,12,13):g[x,-9,27]="E7C59A"
    return voxels(k,"珊瑚横笛",g)

def microphone(k):
    handle,pearl,dark,sea,coral="3D817E","E2D8BF","385467","74B1B0","E5A5A7"
    g={}
    line(g,(-6,-10,20),(-3,-7,25),handle)
    line(g,(-6,-11,20),(-3,-8,25),dark)
    for x,y,z in ((-6,-10,20),(-5,-9,22),(-4,-8,23)):g[x,y,z]=coral
    for z,w in ((24,1),(25,2),(26,2),(27,1),(28,1)):
        for x in range(-3-w,-3+w+1):
            for y in range(-9,-6):
                if z in (24,28) and y==-9:continue
                g[x,y,z]=pearl if y< -7 else (coral if x%2==0 else sea)
    for z in (25,26,27):g[-3,-10,z]=dark
    return voxels(k,"主唱·珍珠海螺麦克风",g)

forms=[
    ("piano","随身贝壳电子琴",piano),("guitar","漂木民谣吉他",lambda k:stringed(k,"guitar")),
    ("electric","礁脊电吉他",lambda k:stringed(k,"electric")),("bass","深海贝斯",lambda k:stringed(k,"bass")),
    ("drums","鼓槌与召唤贝鼓",drums),("violin","珊瑚小提琴",lambda k:stringed(k,"violin")),
    ("cello","潮汐大提琴",lambda k:stringed(k,"cello")),("flute","珊瑚横笛",flute),
]
if LINE:
    forms.insert(4,("vocal","主唱·海螺麦克风",microphone))
BAND="--band" in sys.argv or LINE
allsets=[]
band_sets=([collection("Steve & Alex · 各人一件")] if MIX else [collection("Steve · 完整乐队"),collection("Alex · 完整乐队")]) if BAND else []
layout={
 "piano":(0,-25,0),"guitar":(-25,-15,0),"electric":(26,-16,0),
 "bass":(-47,9,2),"drums":(0,23,5),"violin":(-24,11,3),
 "cello":(48,11,2),"flute":(26,12,3),
}
for i,(key,title,make) in enumerate(forms):
    if not BAND:
        c=collection(title);allsets.append(c)
    for j,base in enumerate(("Steve","Alex")):
        if MIX and j!=i%2:continue
        group=collection(title if BAND else base,band_sets[0 if MIX else j] if BAND else c)
        if BAND:
            px,py,pz=((i-4)*36,0,0) if LINE else layout[key]
            k=root(group,base+" · "+title,px,py+(0 if MIX else 180*j));k.root.location.z=pz
        else:k=root(group,base,(-19 if j==0 else 19),90*i)
        k.slim=(j==1)
        k.root["role"]="lead" if key==("vocal" if LINE else "piano") else "clone"
        k.root["instrument"]=key
        player(k,key,material)
        # Posed stock arms, same pivots & geometry for the narrow/wide grips; these
        # are scale poses, not game-animation bind poses.
        side_angle={"piano":(32,32),"guitar":(38,58),"bass":(38,62),
                    "drums":(48,44),"violin":(77,56),"flute":(78,82),"electric":(38,57),"cello":(58,64),"vocal":(83,0)}[key]
        for o in k.root.children:
            if not (o.get('vanilla_skin') and "臂" in o.name):continue
            a=side_angle[0 if "右" in o.name else 1]
            # Positive pitch brings the hand towards negative Y in this coordinate system.
            mat=Matrix.Translation((0,0,23))@Matrix.Rotation(-math.radians(a),4,'X')@Matrix.Translation((0,0,-23))
            o.data.transform(mat)
        item=make(k);item["instrument_id"]=key;item["scale_reference"]=base
        item["prototype_only"]=True
        if not BAND:
            stage={(x,y,-1):'243D52' for x in range(-15,16) for y in range(-24,5)}
            voxels(k,"展示台·不导出",stage)
        elif pz:
            riser={}
            for x in range(-17,18):
                for y in range(-20,6):
                    if abs(x)>14 and (y<-17 or y>3):continue
                    for z in range(-pz-1,0):
                        if z==-1 or abs(x)>=16 or y in (-20,5):
                            riser[x,y,z]="2B515B" if z==-1 else "203547"
            voxels(k,"乐队站台·不导出",riser)

def aim(name,target,displacement,width):
    d=bpy.data.cameras.new(name);d.type="ORTHO";d.ortho_scale=width
    o=bpy.data.objects.new(name,d);sc.collection.objects.link(o)
    t=Vector(target);o.location=t+Vector(displacement)
    o.rotation_euler=(t-o.location).to_track_quat('-Z','Y').to_euler()
    return o
if LINE:
    sc.render.resolution_x=3200
    sc.render.resolution_y=575
    for j,band in enumerate(band_sets):
        stage=root(band,"连续海底检视台",0,180*j)
        deck={}
        for i in range(len(forms)):
            x0=(i-4)*36
            for x in range(x0-16,x0+17):
                for y in range(-20,5):
                    if abs(x-x0)>=15 and (y<=-18 or y>=3):continue
                    deck[x,y,-2]="45747A" if (y in (-19,-18,4) or x in (x0-16,x0+16)) else (
                      "203846" if (x//5+y//5)%2 else "233F4D")
        voxels(stage,"九人同高度一字台·不导出",deck)
    cams=[aim("Steve lineup" if j==0 else "Alex lineup",(0,180*j-6,15),(2,-185,34),330) for j in range(len(band_sets))]
    for i,c in enumerate(band_sets):c.hide_render=i!=0;c.hide_viewport=i!=0
    sc.camera=cams[0]
    bpy.ops.wm.save_as_mainfile(filepath=str(out/('Aquatic-Mixed-Band.blend' if MIX else 'Aquatic-Band-Lineup.blend')),compress=True)
    for i,tag in enumerate(("Mixed",) if MIX else ("Steve","Alex")):
        for j,c in enumerate(band_sets):c.hide_render=j!=i;c.hide_viewport=j!=i
        sc.camera=cams[i];sc.render.filepath=str(out/(tag+".png"));bpy.ops.render.render(write_still=True)
    print("AQUATIC_LINEUP_BUILT",len(forms)*len(band_sets),"PLAYER MODELS")
elif BAND:
    sc.render.resolution_x=1740;sc.render.resolution_y=905
    for j,band in enumerate(band_sets):
        base_stage=root(band,"舞台·不导出",0,180*j)
        deck={}
        for x in range(-71,72):
            for y in range(-48,38):
                rx=abs(x)
                if rx>=66 and (y<=-44 or y>=33):continue
                rim=rx>=68 or y in (-47,-46,35,36)
                deck[x,y,-2]="42717A" if rim else ("203C4B" if (x//7+y//7)%2 else "243F4E")
                if y==-48 and x%7 in (0,1,2):deck[x,y,-1]="C7B06F"
                if y==37 and x%8 in (0,1):deck[x,y,-1]="539AA2"
        voxels(base_stage,"蓝绿潮汐舞台",deck)
    cams=[aim("Steve band" if j==0 else "Alex band",(0,180*j-3,12),(27,-160,111),150) for j in range(2)]
    for i,c in enumerate(band_sets):c.hide_render=i!=0;c.hide_viewport=i!=0
    sc.camera=cams[0]
    bpy.ops.wm.save_as_mainfile(filepath=str(out/'Aquatic-Full-Band-Steve-Alex.blend'),compress=True)
    for i,tag in enumerate(("Mixed",) if MIX else ("Steve","Alex")):
        for j,c in enumerate(band_sets):c.hide_render=j!=i;c.hide_viewport=j!=i
        sc.camera=cams[i];sc.render.filepath=str(out/(tag+".png"));bpy.ops.render.render(write_still=True)
    print("AQUATIC_BAND_BUILT",len(forms)*len(band_sets),"PLAYER MODELS")
else:
    cams=[aim(key,(0,90*i-7,15),(37,-145,50),88) for i,(key,title,make) in enumerate(forms)]
    for i,c in enumerate(allsets):c.hide_render=i!=0;c.hide_viewport=i!=0
    sc.camera=cams[0]
    bpy.ops.wm.save_as_mainfile(filepath=str(out/'Aquatic-Instrument-Workshop.blend'),compress=True)
    for i,(key,title,make) in enumerate(forms):
        for j,c in enumerate(allsets):c.hide_render=j!=i
        sc.camera=cams[i];sc.render.filepath=str(out/(key+'.png'));bpy.ops.render.render(write_still=True)
    print("AQUATIC_INSTRUMENTS_BUILT",len(forms))
