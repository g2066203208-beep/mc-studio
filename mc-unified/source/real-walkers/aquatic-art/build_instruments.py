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

ORCHESTRA="--orchestra" in sys.argv
MIX="--mixed" in sys.argv or ORCHESTRA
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
        x=0;z=start_z+j
        box(g,(x-1,front,z),(x+1,front+1,z),edge)
        if j%3==0:
            for xx in (x-1,x,x+1):g[xx,front,z]=highlight
        if kind not in ("guitar","violin","cello"):g[x,front-1,z]=pearl
    top_x=0
    top_z=start_z+nlen-1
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
    if kind in ("electric","bass"):
        for x in (-1,1):
            for z in range(z0+2,start_z):g[x,front-1,z]=pearl
    for x in range(-2,3):g[x,front-1,z0+2]=highlight
    item=voxels(k,kind,g)
    tilt={"guitar":45,"electric":51,"bass":45,"violin":49,"cello":0}[kind]
    if tilt:
        pivot=Vector((0,0,z0+4))
        item.matrix_basis=Matrix.Translation((0,2,0))@Matrix.Translation(pivot)@Matrix.Rotation(math.radians(tilt),4,'Y')@Matrix.Translation(-pivot)
    if kind in ("guitar","electric","bass"):
        # Two rigid grip locations in the same frame as the straight neck.
        # Solve both unscaled vanilla hand anchors together: small rigid
        # shifts of the item, never bends to the neck or deforms the arms.
        px=5.5 if k.slim else 6
        lp,rp=Vector((px,0,23)),Vector((-px,0,23))
        best=None
        neck0=[item.matrix_basis@Vector((.3,-10.25,start_z+j)) for j in range(2,nlen-1)]
        strum0=[item.matrix_basis@Vector((x,-11,z)) for x in (-2,-1,0,1) for z in range(centre-1,centre+3)]
        for ix in range(-4,1):
            for iy in range(0,5):
                for iz in range(0,6):
                    shift=Vector((ix,iy*.5,iz*.6))
                    f,ferr=min(((v+shift,abs((v+shift-lp).length-10)) for v in neck0),key=lambda t:t[1])
                    r,rerr=min(((v+shift,abs((v+shift-rp).length-10)) for v in strum0),key=lambda t:t[1])
                    cost=ferr*ferr+rerr*rerr+.012*shift.length_squared
                    if best is None or cost<best[0]:best=cost,shift,f,r
        _,shift,f,r=best
        item.matrix_basis=Matrix.Translation(shift)@item.matrix_basis
        item["fret_grip"]=tuple(f);item["strum_grip"]=tuple(r)
        item["straight_neck"]=True
    if kind in ("guitar","violin","cello"):
        # Two clear one-voxel strings. Each is its own named object and inherits
        # the exact rigid transform of the instrument, including in the grip pose.
        length_begin=z0+2
        length_end=top_z
        for idx,x in enumerate((-1,1),1):
            cells={(x,front-1,z):("F2DCB5" if idx==1 else "F3CFA1") for z in range(length_begin,length_end)}
            part=voxels(k,f"{kind}｜独立弦 {idx}",cells)
            part.parent=item;part.matrix_parent_inverse=Matrix.Identity(4)
            part["visible_string_number"]=idx
    return item

def drums(k):
    # Names and axes remain separate for an eventual entity implementation.
    def entity(name,g):
        o=voxels(k,name,g);o["summoned_entity_preview"]=True;o["not_a_block"]=True
    def top(name,cx,cy,r,lo,depth,body,edge,skin):
        g={}
        for x in range(cx-r,cx+r+1):
            for y in range(cy-r,cy+r+1):
                q=(x-cx)**2+(y-cy)**2
                if q>r*r+1:continue
                for z in range(lo,lo+depth):
                    rim=q>(r-1)**2
                    if z==lo+depth-1:g[x,y,z]=edge if rim else skin
                    elif z==lo or rim:g[x,y,z]=edge if z==lo else body
                    if rim and z==lo+depth-2 and (x-cx,y-cy) in ((-r,0),(r,0),(0,-r),(0,r)):
                        g[x,y,z]="E2BD99"
        entity(name,g)
    kick={}
    for x in range(-5,6):
        for z in range(3,14):
            q=x*x+(z-8)**2
            if q>26:continue
            for y in range(-14,-8):
                if y in (-14,-9) or q>=16:
                    kick[x,y,z]="794F65" if -14<y<-9 else ("EFE0B8" if q<16 else "C7957F")
            if (x-2)**2+(z-6)**2<=2:kick[x,-15,z]="433247"
    entity("召唤贝鼓 · 底鼓",kick)
    top("召唤贝鼓 · 军鼓",-7,-12,3,11,3,"A86C7C","D5BCAF","F0DECF")
    top("召唤贝鼓 · 高架嗵",3,-15,3,15,4,"805372","D0A580","E7D3B7")
    top("召唤贝鼓 · 中架嗵",-3,-16,2,14,4,"8F617F","C69879","F0D8B7")
    top("召唤贝鼓 · 落地嗵",8,-9,3,8,5,"735779","CEB093","E6D2AF")
    top("召唤贝鼓 · 踩镲",-9,-9,3,15,2,"A18757","F0CA83","D8B165")
    top("召唤贝鼓 · 碎音镲",10,-10,3,18,2,"B18E64","F0CF8B","D7B46F")
    top("召唤贝鼓 · 叮叮镲",11,-15,3,15,2,"AC9255","EDC87D","E4BD71")
    pedals={}
    box(pedals,(-1,-8,2),(1,-4,2),"696175")
    box(pedals,(-1,-7,3),(1,-5,3),"D8AB84")
    line(pedals,(0,-8,2),(0,-10,8),"BFA0A0")
    box(pedals,(-8,-5,2),(-6,-3,2),"D2AE88")
    entity("底鼓踏板与踩镲踏板",pedals)
    # Support outlines are separate from the heads. The feet and posts are
    # visual summoned stands, not blocks placed in the world.
    stands={}
    metal,bright,foot="55717D","9CB9B9","334456"
    for px,py,height in ((-7,-12,11),(8,-9,8),(-9,-9,15),(10,-10,18),(11,-15,15)):
        for z in range(1,height):
            stands[px,py,z]=bright if z%5==0 else metal
        for xx,yy in ((px-2,py-1),(px+2,py-1),(px,py+2)):
            line(stands,(px,py,3),(xx,yy,1),metal)
            stands[xx,yy,0]=foot
    for (px,py,height),(ax,ay,az) in (((3,-15,15),(3,-12,9)),((-3,-16,14),(-2,-13,9))):
        line(stands,(ax,ay,az),(px,py,height-1),bright)
    line(stands,(-4,-12,4),(-5,-13,1),metal)
    line(stands,(4,-12,4),(5,-13,1),metal)
    support=voxels(k,"召唤贝鼓组｜独立鼓架与镲架",stands)
    support["not_a_block"]=True;support["hardware_preview"]=True
    g={}
    for side in (-1,1):
        x=side*6
        line(g,(x,-8,14),(x,-13,22),"BFA17E")
        line(g,(x,-12,20),(x,-13,22),"F7E1B7")
        box(g,(x,-14,22),(x,-13,23),"94C7BF")
    return voxels(k,"手持双鼓槌",g)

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
if ORCHESTRA:
    from instrument_winds import BUILD as WIND
    from instrument_electronic import BUILD as ELEC
    from instrument_acoustic import BUILD as ACOUSTIC
    pool={**WIND,**ELEC,**ACOUSTIC}
    extra={"harp":"竖琴","recorder":"竖笛","trumpet":"小号","trombone":"长号","horn":"圆号",
           "saxophone":"中音萨克斯","handpan":"手碟","grand":"传统钢琴","sampler":"采样打击垫","theremin":"特雷门琴"}
    def call(id): return lambda k: pool[id](k,voxels)
    shaped={key:(key,title,m) for key,title,m in forms}
    shaped.update({key:(key,title,call(key)) for key,title in extra.items()})
    forms=[shaped[id] for id in ("guitar","electric","bass","violin","cello","harp",
          "flute","recorder","trumpet","trombone","horn","saxophone",
          "drums","handpan","grand","piano","sampler","theremin")]
elif LINE:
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
            px,py,pz=((i-(len(forms)-1)/2)*(42 if ORCHESTRA else 36),0,0) if LINE else layout[key]
            k=root(group,base+" · "+title,px,py+(0 if MIX else 180*j));k.root.location.z=pz
        else:k=root(group,base,(-19 if j==0 else 19),90*i)
        k.slim=(j==1)
        k.root["role"]="lead" if key==("piano" if ORCHESTRA or not LINE else "vocal") else "clone"
        k.root["instrument"]=key
        player(k,key,material)
        # Posed stock arms, same pivots & geometry for the narrow/wide grips; these
        # are scale poses, not game-animation bind poses.
        side_angle={"piano":(32,32),"guitar":(38,58),"bass":(38,62),
                    "drums":(48,44),"violin":(77,56),"flute":(78,82),"electric":(38,57),"cello":(58,64),"vocal":(83,0),"trumpet":(67,76),"saxophone":(49,69),
                    "recorder":(73,74),"trombone":(72,79),"horn":(65,66),"grand":(56,55),
                    "handpan":(54,54),"harp":(56,40),"theremin":(66,55),"sampler":(48,37)}[key]
        item=make(k);item["instrument_id"]=key;item["scale_reference"]=base
        item["prototype_only"]=True
        for o in list(k.root.children):
            if not (o.get('vanilla_skin') and "臂" in o.name):continue
            right="右" in o.name
            px=(5.5 if k.slim else 6)*(-1 if right else 1)
            pivot=Vector((px,0,23))
            if item.get("straight_neck"):
                target=Vector(item.get("strum_grip" if right else "fret_grip"))
            elif item.get("right_grip") and item.get("left_grip"):
                target=Vector(item.get("right_grip" if right else "left_grip"))
            elif item.get("left_hand_goal") and item.get("right_hand_goal"):
                target=Vector(item.get("left_hand_goal" if right else "right_hand_goal"))
            elif key=="theremin":
                target=Vector(item["volume_hover_goal" if right else "pitch_hover_goal"])
            elif key=="drums":
                target=Vector((px,-8.2,14.3))
            else:
                a=side_angle[0 if right else 1]
                target=Vector((px,-math.sin(math.radians(a))*10,23-math.cos(math.radians(a))*10))
            delta=target-pivot
            rot=Vector((0,0,-1)).rotation_difference(delta.normalized()).to_matrix().to_4x4()
            o.data.transform(Matrix.Translation(pivot)@rot@Matrix.Translation(-pivot))
            if "外层" not in o.name:
                hand=pivot+delta.normalized()*10.0
                o["grip_target"]=tuple(target);o["grip_hand"]=tuple(hand)
                o["grip_residual"]=float((target-hand).length)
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
    sc.render.resolution_x=6100 if ORCHESTRA else 3200
    sc.render.resolution_y=610 if ORCHESTRA else 575
    for j,band in enumerate(band_sets):
        stage=root(band,"连续海底检视台",0,180*j)
        deck={}
        for i in range(len(forms)):
            x0=int((i-(len(forms)-1)/2)*(42 if ORCHESTRA else 36))
            for x in range(x0-16,x0+17):
                for y in range(-20,5):
                    if abs(x-x0)>=15 and (y<=-18 or y>=3):continue
                    deck[x,y,-2]="45747A" if (y in (-19,-18,4) or x in (x0-16,x0+16)) else (
                      "203846" if (x//5+y//5)%2 else "233F4D")
        voxels(stage,"九人同高度一字台·不导出",deck)
    cams=[aim("Steve lineup" if j==0 else "Alex lineup",(0,180*j-6,15),(2,-185,34),770 if ORCHESTRA else 330) for j in range(len(band_sets))]
    for i,c in enumerate(band_sets):c.hide_render=i!=0;c.hide_viewport=i!=0
    sc.camera=cams[0]
    bpy.ops.wm.save_as_mainfile(filepath=str(out/('Aquatic-Orchestra-18.blend' if ORCHESTRA else 'Aquatic-Mixed-Band.blend' if MIX else 'Aquatic-Band-Lineup.blend')),compress=True)
    for i,tag in enumerate(("Orchestra",) if ORCHESTRA else ("Mixed",) if MIX else ("Steve","Alex")):
        for j,c in enumerate(band_sets):c.hide_render=j!=i;c.hide_viewport=j!=i
        sc.camera=cams[i];sc.render.filepath=str(out/(tag+".png"));bpy.ops.render.render(write_still=True)
    if ORCHESTRA:
        sc.render.resolution_x=840;sc.render.resolution_y=690
        for key in ("guitar","violin","cello","drums","handpan"):
            index=next(i for i,(k,_,_) in enumerate(forms) if k==key)
            actor=next(o for o in bpy.data.objects if o.get("instrument")==key and o.get("role"))
            group=actor.users_collection[0]
            for c in band_sets[0].children:c.hide_render=c!=group
            stage=next((o for o in band_sets[0].objects if o.name.startswith("连续海底")),None)
            if stage:
                for child in stage.children:child.hide_render=True
            cam=aim(key,(actor.location.x,-6,18),(27,-125,52 if key=="drums" else 39),43)
            sc.camera=cam;sc.render.filepath=str(out/(key+"-detail.png"));bpy.ops.render.render(write_still=True)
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
    for i,tag in enumerate(("Orchestra",) if ORCHESTRA else ("Mixed",) if MIX else ("Steve","Alex")):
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
