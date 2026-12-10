"""Real Walkers · aquatic roster. Run with Blender 4.x: blender -b -t 4 -P build_roster.py -- OUT"""
import bpy, sys, math, json, importlib
from pathlib import Path
from mathutils import Vector
from mathutils.geometry import tessellate_polygon

HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE))
OUT=Path(sys.argv[sys.argv.index("--")+1]).resolve() if "--" in sys.argv else HERE/"output"
OUT.mkdir(exist_ok=True,parents=True)
ROSTER=[
("turtle","海龟","TURTLE","527D66","335C48","C2D8A0","F0C782"),
("puffer","河豚","PUFFER","B9844E","754A36","F2D086","77D8BD"),
("squid","鱿鱼","SQUID","6C608C","433759","BCAAD5","F1A28B"),
("dolphin","海豚","DOLPHIN","5486AA","30516F","C9E9E7","70EBE1"),
("shark","鲨鱼","SHARK","536377","27394F","BCCBD7","F5A377"),
("crocodile","鳄鱼","CROCODILE","606D44","34452C","D0BF7F","FFD982"),
("mantis_shrimp","螳螂虾","MANTIS SHRIMP","43816F","263D3F","B9CF80","F09847"),
("pistol_shrimp","枪虾","PISTOL SHRIMP","915345","542830","F4A36D","FAC881"),
("eel","电鳗","ELECTRIC EEL","5B6383","302F58","D0C9E7","FCE776"),
("starfish","海星","SEA STAR","A86352","703945","F3BA91","FFE399"),
("axolotl","美西螈","AXOLOTL","A97393","6E3F62","F4BFCF","FA8DAD"),
("jellyfish","灯塔水母","LIGHTHOUSE JELLY","52849D","414574","BFDFEB","FFAB84"),
("mermaid","美人鱼","MERFOLK","496B7D","2F405C","7EC9BE","F2C287"),
("angler","鮟鱇鱼","ANGLER","586B73","33394E","91BDBD","F9DF84"),
("guardian","守卫者","GUARDIAN","5C7E72","384A50","B3D6AA","EE9370"),
("whale","大鲸","GREAT WHALE","486882","253F5C","A7CAD9","78C9DE"),
("octopus","大章鱼","GIANT OCTOPUS","914B65","4E2F51","F1A198","EDCA88"),
("orca","虎鲸","ORCA","404D65","242E41","E3ECEA","80D6DF")]
bpy.ops.object.select_all(action="SELECT");bpy.ops.object.delete(use_global=False)
for c in list(bpy.data.collections):
    if c.name=="Collection":bpy.data.collections.remove(c)
scene=bpy.context.scene
scene.unit_settings.system="NONE"
scene.render.engine='BLENDER_WORKBENCH'
settings=scene.display.shading
settings.type='SOLID'; settings.light='STUDIO';settings.studio_light='paint.sl'
settings.color_type='MATERIAL';settings.show_shadows=True
settings.show_cavity=True;settings.cavity_type='BOTH'
settings.cavity_ridge_factor=1.25;settings.cavity_valley_factor=1.05
settings.curvature_ridge_factor=1.2;settings.curvature_valley_factor=.85
settings.show_specular_highlight=False
settings.background_type='WORLD'
scene.world.color=(.012,.024,.04)
scene.view_settings.view_transform="Standard"
scene.render.image_settings.file_format='PNG'
M={}
def material(color):
    color=color.lstrip('#').upper()
    if len(color)==3:color=''.join(c+c for c in color)
    if color not in M:
        def linear(v):return v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4
        x=tuple(linear(int(color[i:i+2],16)/255) for i in range(0,6,2))
        m=bpy.data.materials.new('#'+color);m.diffuse_color=(*x,1);M[color]=m
    return M[color]
def col(name,parent=None):
    result=bpy.data.collections.new(name);(parent.children if parent else scene.collection.children).link(result);return result
def ref(col,name):
    o=bpy.data.objects.new(name,None);col.objects.link(o);o.empty_display_size=.3;return o
CUBE=[(0,3,2,1),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7)]
class Kit:
    def __init__(self,collection,origin,name,slim,colors):
        self.col=collection; self.slim=slim; self.colors=colors; self.count=0
        self.root=ref(collection,name);self.root.location=origin
    def mesh(self,name,vertices,faces,color):
        self.count+=1;d=bpy.data.meshes.new(name)
        d.from_pydata([tuple(v) for v in vertices],[],faces);d.update()
        o=bpy.data.objects.new(name,d);self.col.objects.link(o);o.parent=self.root
        d.materials.append(material(color));return o
    def box(self,name,center,size,color):
        x,y,z=center;a,b,c=(v/2 for v in size)
        return self.mesh(name,[(x-a,y-b,z-c),(x+a,y-b,z-c),(x+a,y+b,z-c),(x-a,y+b,z-c),(x-a,y-b,z+c),(x+a,y-b,z+c),(x+a,y+b,z+c),(x-a,y+b,z+c)],CUBE,color)
    def beam(self,name,a,b,width,depth,color):
        a,b=Vector(a),Vector(b);axis=(b-a)
        if axis.length<.001:return
        d=axis.normalized();n=(Vector((0,0,1)) if abs(d.z)<.92 else Vector((0,1,0)))
        u=n.cross(d).normalized()*width/2;v=d.cross(u).normalized()*depth/2
        return self.mesh(name,[a-u-v,a+u-v,a+u+v,a-u+v,b-u-v,b+u-v,b+u+v,b-u+v],CUBE,color)
    def fin(self,name,verts,color,thickness=.4):
        vs=list(map(Vector,verts));n=(vs[1]-vs[0]).cross(vs[2]-vs[0]);n=n.normalized() if n.length>.0001 else Vector((0,1,0))
        N=len(vs);f=[tuple(reversed(range(N))),tuple(range(N,N*2))]
        f += [(i,(i+1)%N,(i+1)%N+N,i+N) for i in range(N)]
        return self.mesh(name,[v-n*thickness/2 for v in vs]+[v+n*thickness/2 for v in vs],f,color)
def skin(k,key):
    a,b,c,d=k.colors
    k.box("Vanilla · 8×8×8 head",(0,0,28),(8,8,8),a)
    k.box("Vanilla · 8×12×4 torso",(0,0,18),(8,4,12),a)
    k.box("Face inset",(0,-4.08,26.6),(6.7,.22,4.7),c)
    k.box("Temple pixel band",(0,-4.06,30.55),(7.55,.30,1.75),b)
    k.box("Crown ridge",(0,.4,32.1),(7.5,6.4,.5),b)
    for sign in (-1,1):
        k.box("Face lateral trim",(sign*3.26,-4.19,27.25),(.65,.32,5.0),a)
        k.box("Crown short scales",(sign*3.58,-3.9,31.07),(.65,.52,1.3),d)
        if key!="guardian":
            x=sign*(1.65 if not k.slim else 1.78);z=28.25 if not k.slim else 27.93
            k.box("Pixel pupil surround",(x,-4.25,z),(1.52,.27,1.28),b)
            k.box("Iris glint",(x-sign*.28,-4.42,z+.2),(.5,.12,.48),d)
            k.box("Eye shine",(x-sign*.38,-4.50,z+.31),(.24,.10,.22),"F5F6E9")
        ox=sign*(5.5 if k.slim else 6)
        w=3 if k.slim else 4
        k.box("Vanilla arm",(ox,0,17.98),(w,4,12),a)
        k.box("Shoulder strap",(ox,0,22.93),(w+.26,4.22,1.38),b)
        k.box("Forearm bracer",(ox,0,14.5),(w+.22,4.25,2.5),b)
        k.box("Bracer copper stud",(ox,-2.18,14.55),(w*.48,.24,.7),d)
        k.box("Hand palm",(ox,0,12.35),(w+.10,4.1,1.18),c)
        if k.slim:
            k.box("Temple sweep",(sign*3.0,-4.20,29.38),(.78,.33,1.65),b)
            k.box("Hair fin bead",(sign*3.65,1.6,24.85),(.82,1.05,1.1),d)
        else:
            k.box("Square jaw strip",(sign*2.7,-4.21,24.83),(1.45,.29,1.0),a)
        if key!="mermaid":
            x=sign*2
            k.box("Vanilla leg",(x,0,6),(3.98,4,12),a)
            k.box("Knee scale",(x,-2.11,6.6),(3.15,.36,2.0),b)
            k.box("Ankle band",(x,0,2.4),(4.09,4.14,1.2),c)
            k.box("Footplate",(x,-.46,.78),(3.86,4.82,1.55),b)
            k.box("Toe trim",(x,-2.88,.62),(2.75,.25,.65),d)
    if key!="guardian":k.box("Mouth",(0,-4.29,25.9),(1.75,.20,.32),b)
    k.box("Chest bib",(0,-2.065,20.1),(5.35,.25,6.1),c)
    k.box("Tunic seams",(0,-2.24,17.08),(6.28,.20,.78),b)
    k.box("Waist clasp",(0,-2.52,13.1),(2.15,.42,1.26),d)
    k.box("Waist wrap",(0,0,13.05),(8.12,4.30,1.21),b)
    for sign in (-1,1):
        for row in range(3):
            k.box("Scales on breastplate",(sign*(2.5-.32*row),-2.29,18.75+row*1.2),(.7,.22,.45),a)
        k.box("Vent trim",(sign*3.62,-2.17,21.8),(.49,.23,2.24),d)
    if k.slim:k.box("Diagonally swept side crest",(-2.55,-4.17,30.1),(2.40,.42,1.45),b)
    else:k.box("Squared brow",(0,-4.23,29.65),(6.05,.39,.69),b)

def label(parent,name,value,loc,size,hex,rotation=math.pi/2):
    f=bpy.data.curves.new(name,type="FONT");f.body=value;f.size=size;f.align_x="CENTER";f.extrude=.009
    o=bpy.data.objects.new(name,f);parent.objects.link(o);o.location=loc;o.rotation_euler.x=rotation
    f.materials.append(material(hex));return o

modules={}
for fname in ("tier12","tier34","tier56"):
    try:modules.update(importlib.import_module(fname).BUILD)
    except ModuleNotFoundError as e:
        if e.name!=fname:raise
VANILLA="--stock-atlas" in sys.argv
if VANILLA:import vanilla_gear
ANIMATED="--squid-animated" in sys.argv
if ANIMATED:import squid_animated,puffer_rework
FACE_PRESERVED="--face-preserved" in sys.argv
if FACE_PRESERVED:
    import face_preserved
    if not VANILLA or ANIMATED:raise ValueError("--face-preserved requires --stock-atlas and excludes --squid-animated")
FIRST="--tier1" in sys.argv
SECOND="--tier2" in sys.argv
if SECOND:
    import tracking_gear
    if not VANILLA or FIRST: raise ValueError("--tier2 requires stock players and excludes --tier1")
THIRD="--tier3" in sys.argv
if THIRD:
    import offense_gear
    if not VANILLA or FIRST or SECOND or ANIMATED or FACE_PRESERVED:
        raise ValueError("--tier3 requires --stock-atlas and no other tier or variant")
FOURTH="--tier4" in sys.argv
if FOURTH:
    import recovery_gear
    if not VANILLA or FIRST or SECOND or THIRD or ANIMATED or FACE_PRESERVED:
        raise ValueError("--tier4 requires --stock-atlas and no other tier or variant")
FIFTH="--tier5" in sys.argv
if FIFTH:
    import charm_gear
    if not VANILLA or FIRST or SECOND or THIRD or FOURTH or ANIMATED or FACE_PRESERVED:
        raise ValueError("--tier5 requires --stock-atlas and no other tier or variant")
SIXTH="--tier6" in sys.argv
if SIXTH:
    import colossus_gear
    if not VANILLA or FIRST or SECOND or THIRD or FOURTH or FIFTH or ANIMATED or FACE_PRESERVED:
        raise ValueError("--tier6 requires --stock-atlas and no other tier or variant")
TIERS=range(5,6) if SIXTH else range(4,5) if FIFTH else range(3,4) if FOURTH else range(2,3) if THIRD else range(1,2) if SECOND else range(1 if FIRST else 6)
if (not FIRST and len(modules)!=18 or FIRST and not all(x[0] in modules for x in ROSTER[:3])) and "--draft" not in sys.argv:raise RuntimeError("Waiting for species files: "+str(set(x[0] for x in ROSTER)-modules.keys()))

cameras=col("Cameras and stage controls")
design_root=col("AQUATIC • TIER ONE / SIX MODELS" if FIRST else "AQUATIC • TIER TWO / SIX MODELS" if SECOND else "AQUATIC • TIER THREE / SIX MODELS" if THIRD else "AQUATIC • TIER FOUR / SIX MODELS" if FOURTH else "AQUATIC • TIER FIVE / SIX MODELS" if FIFTH else "AQUATIC • TIER SIX / SIX MODELS" if SIXTH else "AQUATIC • 18 FORMS / 36 MODELS")
titles=["DEFENSE","TRACKING","OFFENSE","RECOVERY","CHARM","COLOSSI"]
counts=[]
for tier in TIERS:
    tier_col=col(f"{tier+1:02d} · {titles[tier]}",design_root)
    for j,(key,zh,en,*palette) in enumerate(ROSTER[tier*3:tier*3+3]):
        species=col(f"{j+1} · {zh} / {en}",tier_col)
        for which in (0,1):
            tag="ALEX • female" if which else "STEVE • male"
            objcol=col(tag,species)
            # Each tier is an independent display row arranged in front of its camera.
            y=tier*96
            x=(j*2+which-2.5)*(34 if SIXTH else 27) + (j-1)*4
            k=Kit(objcol,(x,y,0),f"{zh} | {tag}",bool(which),palette)
            k.root['species']=zh;k.root['model']='Alex' if which else 'Steve';k.root['tier']=tier+1;k.root['build']='Artwork only'
            if VANILLA:vanilla_gear.player(k,key,material,omit_head=ANIMATED and key=="squid",omit_legs=FIFTH and key=="mermaid")
            else:skin(k,key)
            before=k.count
            if SIXTH:getattr(colossus_gear,key)(k,vanilla_gear.voxels)
            elif FIFTH:getattr(charm_gear,key)(k,vanilla_gear.voxels)
            elif FOURTH:getattr(recovery_gear,key)(k,vanilla_gear.voxels)
            elif THIRD:getattr(offense_gear,key)(k,vanilla_gear.voxels)
            elif SECOND:getattr(tracking_gear,key)(k,vanilla_gear.voxels)
            elif FACE_PRESERVED and key in ("squid","puffer"):getattr(face_preserved,key)(k,vanilla_gear.voxels)
            elif ANIMATED and key=="squid":squid_animated.gear(k,vanilla_gear.voxels)
            elif ANIMATED and key=="puffer":puffer_rework.gear(k,vanilla_gear.voxels)
            elif VANILLA:vanilla_gear.gear(k,key)
            elif key in modules:modules[key](k)
            counts.append({"tier":tier+1,"species":zh,"key":key,"model":"Alex" if k.slim else "Steve","parts":k.count,"special_parts":k.count-before})
            k.box("Display plinth",(0,0,-1.3),(21,18,2.4),"152B42")
            k.box("Plinth lip",(0,-.2,-.27),(21.2,18.4,.45),palette[1])
            k.box("Nameplate",(0,-9.3,-1.18),(20,.55,1.85),"203851")
            label(objcol,"Specimen label",("ALEX" if which else "STEVE"),(x,y-9.64,-1.56),.95,"BCD6E8")
            label(objcol,"Species label",en,(x,y-9.65,-.40),.92,palette[3])
def cam(name,target,offset,scale):
    d=bpy.data.cameras.new(name);o=bpy.data.objects.new(name,d);cameras.objects.link(o);t=Vector(target)
    o.location=t+Vector(offset);o.rotation_euler=(t-o.location).to_track_quat('-Z','Y').to_euler()
    d.type='ORTHO';d.ortho_scale=scale;d.clip_end=1700;return o
views=[]
for tier in TIERS:
    y=tier*96
    views.append((cam("Tier %d • front three-quarter"%(tier+1),(0,y,16),(62,-264,66),226 if SIXTH else 184),"tier%02d-front"%(tier+1)))
    views.append((cam("Tier %d • back three-quarter"%(tier+1),(0,y,16),(-88,264,78),229 if SIXTH else 186),"tier%02d-back"%(tier+1)))
scene.camera=views[0][0]
if ANIMATED:
    scene.frame_end=48;scene.render.fps=16
    scene.timeline_markers.new("Squid swimming loop",frame=1)
    scene.timeline_markers.new("Cycle ends",frame=49)
    movie_cam=cam("Squid animation • Steve + Alex",(58,0,25),(35,-150,38),54)
    scene.frame_set(1)
# Keep only each rank visible for its proof render; collections remain available in the master.
def visible(idx):
    for k,t in enumerate(design_root.children):t.hide_render=(k!=idx);t.hide_viewport=(k!=idx)
scene.render.resolution_x=2352;scene.render.resolution_y=700;scene.render.resolution_percentage=100
scene.render.film_transparent=False;scene.display.render_aa='FXAA'
visible(0)
for scr in bpy.data.screens:
    for a in scr.areas:
        if a.type=='VIEW_3D':
            sp=a.spaces.active;sp.region_3d.view_perspective='CAMERA';sp.shading.color_type='MATERIAL'
bpy.ops.wm.save_as_mainfile(filepath=str(OUT/("Real-Walkers-Aquatic-Tier01-Face-Preserved.blend" if FACE_PRESERVED else "Real-Walkers-Aquatic-Tier02-Tracking.blend" if SECOND else "Real-Walkers-Aquatic-Tier03-Offense.blend" if THIRD else "Real-Walkers-Aquatic-Tier04-Recovery.blend" if FOURTH else "Real-Walkers-Aquatic-Tier05-Charm.blend" if FIFTH else "Real-Walkers-Aquatic-Tier06-Colossi.blend" if SIXTH else "Real-Walkers-Aquatic-Tier01-Animated-Squid.blend" if ANIMATED else "Real-Walkers-Aquatic-Tier01-Refined.blend" if VANILLA else "Real-Walkers-Aquatic-Tier01.blend" if FIRST else "Real-Walkers-Aquatic-36.blend")),compress=True)
(OUT/"manifest.json").write_text(json.dumps(counts,ensure_ascii=False,indent=2))
if "--no-render" not in sys.argv:
    if VANILLA and (FIRST or SECOND or THIRD or FOURTH or FIFTH or SIXTH) and "--tight" in sys.argv:
        species=tuple(design_root.children[0].children)
        scene.render.resolution_x=730; scene.render.resolution_y=665
        for j,species_col in enumerate(species):
            for i,other in enumerate(species):other.hide_render=i!=j
            x=(j-1)*(72 if SIXTH else 58)
            angles=(("front",(42,-170,50)),("back",(-77,168,54)))
            if THIRD or FOURTH or FIFTH or SIXTH:angles+=(("side",(136,-104,24)),)
            for key,offset in angles:
                scene.camera=cam(key,(x,480 if SIXTH else 384 if FIFTH else 288 if FOURTH else 192 if THIRD else 96 if SECOND else 0,18),offset,78 if SIXTH else 72 if FIFTH else 69 if SECOND or THIRD or FOURTH else 66)
                scene.render.filepath=str(OUT/f"{j}-{key}.png");bpy.ops.render.render(write_still=True)
        if ANIMATED:
            for i,other in enumerate(species):other.hide_render=i!=2
            scene.camera=movie_cam
            scene.render.resolution_x=768;scene.render.resolution_y=568;scene.frame_step=2
            scene.render.filepath=str(OUT/"swim-")
            bpy.ops.render.render(animation=True)
    else:
        for i,(camera,name) in enumerate(views):
            visible(i//2);scene.camera=camera;scene.render.filepath=str(OUT/(name+".png"));bpy.ops.render.render(write_still=True)
print("AQUATIC BUILT",len(counts),"MODELS",sum(x["special_parts"] for x in counts),"SPECIES PARTS")
