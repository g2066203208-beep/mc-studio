# Blender 4.x, no external assets. Model coordinates are meters / Minecraft blocks.
import bpy, math, sys
from pathlib import Path
from mathutils import Vector
OUT=Path(sys.argv[sys.argv.index("--")+1])
OUT.mkdir(exist_ok=True,parents=True)
bpy.ops.object.select_all(action='SELECT'); bpy.ops.object.delete(use_global=False)
scene=bpy.context.scene
def mat(name, rgb, rough=.7, metal=0):
    m=bpy.data.materials.new(name);m.diffuse_color=(*rgb,1);m.use_nodes=True
    s=m.node_tree.nodes.get('Principled BSDF');s.inputs['Base Color'].default_value=(*rgb,1)
    s.inputs['Roughness'].default_value=rough;s.inputs['Metallic'].default_value=metal
    return m
skin1=mat('Warm cedar skin',(.42,.235,.155));skin2=mat('Warm pearl skin',(.62,.37,.27))
green=mat('Pine dyed linen',(.067,.184,.155));jade=mat('Sea-glass dyed linen',(.08,.24,.19))
linen=mat('Flax and bone',(.55,.402,.241));brown=mat('Dark bark leather',(.12,.054,.031))
dark=mat('Graphite leggings',(.043,.047,.044));gold=mat('Weathered brass',(.57,.36,.113),.42,.58)
hair1=mat('Ash espresso',(.065,.038,.023));hair2=mat('Chestnut auburn',(.165,.068,.037))
fur1=mat('Amber warm fur',(.315,.127,.063));fur2=mat('Muted cinnamon fur',(.382,.145,.067))
earPink=mat('Ear soft inner fur',(.42,.162,.135));eyeWhite=mat('Warm eye whites',(.73,.70,.60),.34)
eyeGold=mat('Forest amber iris',(.39,.20,.047),.32);eyeGreen=mat('Forest green iris',(.083,.26,.134),.32)
ink=mat('Deep brown eyes',(.017,.011,.009),.47);rose=mat('Soft lip',(.30,.104,.078))
glint=mat('Natural catchlight',(.92,.90,.73),.31)
stone=mat('Stage charcoal',(.055,.071,.071));trim=mat('Scale engraved bronze',(.34,.25,.12),.55,.28)
floor=mat('Backdrop slate',(.026,.044,.045));mattext=mat('Editorial pale teal',(.47,.61,.50))
made=[]
def assign(o,name,m,sm=True):
    o.name=name;o.data.materials.append(m);made.append(o)
    if sm and o.type=='MESH':
        for p in o.data.polygons:p.use_smooth=True
    return o
def orb(name,c,s,m):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=14,ring_count=9,location=c)
    o=bpy.context.object;o.scale=s;return assign(o,name,m)
def box(name,c,s,m,b=.006):
    bpy.ops.mesh.primitive_cube_add(size=1,location=c);o=bpy.context.object;o.dimensions=s;bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
    if b: v=o.modifiers.new('Crafted edges','BEVEL');v.width=b;v.segments=2
    n=o.modifiers.new('Face normals','WEIGHTED_NORMAL');n.keep_sharp=True
    return assign(o,name,m,False)
def mesh(name,vs,fs,m,smooth=False):
    mm=bpy.data.meshes.new(name);mm.from_pydata(vs,[],fs);mm.update()
    ob=bpy.data.objects.new(name,mm);scene.collection.objects.link(ob)
    return assign(ob,name,m,smooth)
def loft(name,rings,m,n=16):
    vs=[];fs=[]
    for x,y,z,rx,ry in rings:
        for k in range(n):
            t=k*2*math.pi/n;vs.append((x+math.cos(t)*rx,y+math.sin(t)*ry,z))
    fs.append(tuple(range(n-1,-1,-1)))
    for i in range(len(rings)-1):
        for k in range(n):fs.append((i*n+k,i*n+(k+1)%n,(i+1)*n+(k+1)%n,(i+1)*n+k))
    fs.append(tuple((len(rings)-1)*n+k for k in range(n)))
    return mesh(name,vs,fs,m,True)
def tube(name,coords,rads,m,n=10):
    arr=[Vector(a) for a in coords];vs=[];fs=[]
    for i,c in enumerate(arr):
        d=(arr[min(i+1,len(arr)-1)]-arr[max(0,i-1)]).normalized()
        v=d.cross(Vector((0,1,0))).normalized()
        if v.length<.01:v=d.cross(Vector((1,0,0))).normalized()
        w=d.cross(v).normalized()
        for j in range(n):
            a=j*2*math.pi/n;vs.append(c+(v*math.cos(a)+w*math.sin(a))*rads[i])
    fs.append(tuple(range(n-1,-1,-1)))
    for i in range(len(arr)-1):
        for j in range(n):fs.append((i*n+j,i*n+(j+1)%n,(i+1)*n+(j+1)%n,(i+1)*n+j))
    fs.append(tuple((len(arr)-1)*n+j for j in range(n)))
    return mesh(name,vs,fs,m,True)
def line(name,points,r,m):
    c=bpy.data.curves.new(name,'CURVE');c.dimensions='3D';c.bevel_depth=r;c.bevel_resolution=2
    s=c.splines.new('POLY');s.points.add(len(points)-1)
    for p,co in zip(s.points,points):p.co=(*co,1)
    o=bpy.data.objects.new(name,c);scene.collection.objects.link(o);return assign(o,name,m)
def stripe(name,x1,x2,z,yy,m,r=.003):
    return line(name,[(x1,yy,z),(x2,yy,z)],r,m)
def figure(X,f):
    a=len(made); sk=skin2 if f else skin1; hair=hair2 if f else hair1; fur=fur2 if f else fur1; cloth=jade if f else green
    name='Alex fit / forest cat woman' if f else 'Steve fit / forest cat man'
    H=1.76 if f else 1.80; k=H/1.8; w=.91 if f else 1.0
    def point(x,y,z):return (X+x*w,y,z*k)
    def ball(n,xyz,sc,m):
        x,y,z=xyz;return orb(n,point(x,y,z),(sc[0]*w,sc[1],sc[2]*k),m)
    def body(n,rr,m):
        return loft(n,[(X+x*w,y,z*k,rx*w,ry) for x,y,z,rx,ry in rr],m)
    def limb(n,pp,rr,m):return tube(n,[point(*p) for p in pp],rr,m)
    def stitch(n,pp,r,m):return line(n,[point(*p) for p in pp],r,m)
    # Fitted ranger silhouette. Body units measured without stand.
    body('Tunic • folded pine linen',[(0,0,.76,.177,.083),(0,0,.81,.194,.095),(0,0,.92,.159,.096),
         (0,0,1.01,.145,.087),(0,0,1.18,.169,.091),(0,.008,1.34,.206,.092),(0,.012,1.40,.143,.072)],cloth)
    body('Leather waist belt',[(0,0,.929,.164,.101),(0,0,.942,.164,.104),(0,0,.980,.153,.101),(0,0,.986,.150,.097)],brown)
    box('Brass belt clasp',point(0,-.110,.954),(.044,.018,.034),gold,.0055)
    # Folded sash with real piping, not a flat chest print.
    limb('Linen shoulder sash',[(-.14,-.021,1.37),(-.106,-.085,1.35),(-.06,-.098,1.27),(.035,-.101,1.16),(.137,-.077,1.02)],[.026,.027,.023,.024,.025],linen)
    stitch('Diagonal tunic welt',[(-.12,-.078,1.31),(-.051,-.101,1.25),(.035,-.102,1.14),(.13,-.083,1.02)],.0037,gold)
    for j in range(3):
        z=1.14-j*.049
        stitch('Hand-flat coat closure',[(.001,-.095,z),(.03,-.105,z+.002),(.057,-.099,z)],.003,brown)
    for ss in (-1,1):
        body('Sculpted leg',[(ss*.092,.013,.12,.052,.051),(ss*.092,.016,.25,.061,.066),(ss*.089,0,.44,.065,.065),
             (ss*.087,-.013,.52,.072,.064),(ss*.082,0,.68,.084,.075),(ss*.080,.009,.83,.092,.081)],dark)
        ball('Shaped boot', (ss*.092,-.029,.071),(.065,.109,.067),brown)
        box('Layered boot sole',point(ss*.092,-.035,.017),(.127*w,.179,.027*k),dark,.013)
        body('Curved boot cuff',[(ss*.092,0,.11,.057,.064),(ss*.092,.005,.18,.063,.066),(ss*.092,.005,.23,.063,.069)],brown)
        body('Cuff welt',[(ss*.092,.005,.205,.065,.070),(ss*.092,.005,.22,.062,.068)],gold)
        limb('Tailored sleeve',[(ss*.148,0,1.347),(ss*.205,-.004,1.302),(ss*.227,-.002,1.206),(ss*.235,-.021,1.134)],[.061,.067,.051,.044],cloth)
        limb('Shaped rolled sleeve',[(ss*.231,-.017,1.153),(ss*.237,-.021,1.128),(ss*.24,-.024,1.103)],[.045,.049,.044],linen)
        limb('Forearm',[(ss*.238,-.024,1.13),(ss*.248,-.039,1.02),(ss*.242,-.057,.947)],[.042,.042,.027],sk)
        limb('Forearm guard',[(ss*.241,-.031,1.043),(ss*.248,-.038,1.002),(ss*.243,-.052,.958)],[.043,.046,.032],brown)
        stitch('Wrist stitching',[(ss*.244,-.083,.976),(ss*.245,-.087,1.006),(ss*.24,-.080,1.035)],.0033,gold)
        ball('Hand with knuckle contour',(ss*.242,-.062,.917),(.030,.034,.047),sk)
        ball('Separate thumb',(ss*.223,-.087,.924),(.012,.015,.021),sk)
    ball('Neck',(0,0,1.425),(.062,.060,.087),sk)
    body('High folded collar',[(0,0,1.36,.099,.083),(0,0,1.398,.076,.071),(0,.006,1.424,.073,.067)],linen)
    body('Face • shaped chin, cheeks and forehead',[(0,-.018,1.438,.045,.044),(0,-.033,1.473,.070,.066),
        (0,-.012,1.518,.096,.089),(0,-.005,1.563,.106,.095),(0,.005,1.624,.105,.090),(0,.016,1.673,.083,.073),
        (0,.024,1.700,.051,.050),(0,.025,1.710,.012,.015)],sk)
    ball('Sculpted nose bridge',(0,-.093,1.546),(.021,.023,.027),sk)
    ball('Nose tip',(0,-.112,1.535),(.022,.011,.012),sk)
    stitch('Lip line',[(-.022,-.087,1.490),(-.006,-.100,1.487),(.010,-.100,1.487),(.021,-.086,1.490)],.0027,rose)
    for ss in (-1,1):
        ball('Eye almond',(ss*.043,-.093,1.566),(.028,.009,.0125),eyeWhite)
        ball('Iris inset',(ss*.044,-.101,1.565),(.0105,.0053,.0105),eyeGreen if f else eyeGold)
        ball('Vertical pupil',(ss*.044,-.106,1.565),(.0034,.0021,.0082),ink)
        ball('Catchlight',(ss*.041,-.108,1.569),(.0022,.0014,.0022),glint)
        stitch('Upper eyelid',[(ss*.020,-.093,1.566),(ss*.039,-.103,1.576),(ss*.067,-.086,1.572)],.0025,hair)
        stitch('Eyebrow',[(ss*.019,-.094,1.596),(ss*.047,-.090,1.603),(ss*.074,-.075,1.595)],.0044,hair)
        v=[point(ss*.045,.018,1.678),point(ss*.101,.023,1.657),point(ss*.096,.028,1.811),
           point(ss*.046,.062,1.686),point(ss*.107,.056,1.671),point(ss*.097,.042,1.809)]
        mesh('Cat ear • external sculpt',v,[(0,1,2),(3,5,4),(0,3,4,1),(1,4,5,2),(0,2,5,3)],fur)
        mesh('Cat ear • inside fur',[point(ss*.057,.016,1.692),point(ss*.092,.020,1.680),point(ss*.092,.026,1.777)],[(0,1,2),(2,1,0)],earPink)
    body('Sculpted hair crown',[(0,.052,1.560,.083,.057),(0,.048,1.620,.108,.064),(0,.022,1.668,.112,.074),(0,.022,1.718,.080,.053),(0,.028,1.729,.023,.021)],hair)
    for i in range(6):
        x=-.091+i*.032;end=x-.031 if f else x+.009
        z=1.614+(.016 if i in (3,4) else 0)
        limb('Tapered layered fringe',[(x,.010,1.703),(x+.012,-.057,1.672),(end,-.080,1.636),(end,-.077,z)],[.023,.023,.016,.0025],hair)
    if f:
        for ss in (-1,1):
            limb('Short tied temple hair',[(ss*.080,.057,1.635),(ss*.109,.005,1.577),(ss*.111,.012,1.500),(ss*.105,.032,1.435)],[.026,.031,.025,.003],hair)
            ball('Temple bead',(ss*.113,.0,1.488),(.010,.010,.011),gold)
        limb('Gathered braid',[(0,.080,1.620),(.026,.119,1.548),(.055,.113,1.451),(.062,.097,1.353),(.070,.079,1.334)],[.030,.034,.032,.025,.004],hair)
        ball('Braid tie',(.061,.097,1.356),(.028,.031,.015),gold)
    else:
        limb('Side swept temple hair',[(-.092,.025,1.655),(-.100,-.021,1.587),(-.094,-.019,1.555)],[.032,.020,.003],hair)
    side=-1 if f else 1
    pts=[(0,.085,.844),(side*.082,.146,.805),(side*.156,.212,.739),(side*.245,.196,.662),
         (side*.343,.121,.622),(side*.401,.052,.663),(side*.442,.032,.749),(side*.451,.000,.823)]
    tail=limb('Posable curved tail',pts,[.043,.047,.051,.052,.049,.041,.029,.0037],fur)
    tail.data.materials.append(hair)
    for j,poly in enumerate(tail.data.polygons):
        if j>51:poly.material_index=1
    # Satchel depth is actual geometry.
    ball('Field satchel', (side*.141, .050,.910),(.063,.104,.057),brown)
    box('Flap clasp',point(side*.158,-.052,.914),(.043,.015,.031),gold,.004)
    group=bpy.data.collections.new(name);scene.collection.children.link(group)
    for o in made[a:]:
        for col in list(o.users_collection):col.objects.unlink(o)
        group.objects.link(o)
    return H
male=figure(-.71,False);female=figure(.69,True)
for x in (-.71,.69):
    bpy.ops.mesh.primitive_cylinder_add(vertices=64,radius=.48,depth=.035,location=(x,0,-.021))
    assign(bpy.context.object,'One-block scale display base',stone)
box('Stage floor',(0,0,-.077),(200,200,.07),floor)
# Scale gauge: visual reference, not a reference character mixed in with the design.
for zz in (0,.25,.5,.75,1,1.25,1.5,1.8):
    box('Reference scale tick',(1.505,.165,zz),(.105 if zz in (0,1.,1.8) else .047,.024,.007),trim,.001)
box('Reference scale upright',(1.558,.165,.9),(.014,.024,1.804),trim,.002)
def text(name,body,loc,size,m):
    data=bpy.data.curves.new(name,'FONT');data.body=body;data.align_x='CENTER';data.align_y='CENTER';data.size=size
    ob=bpy.data.objects.new(name,data);scene.collection.objects.link(ob);ob.location=loc;ob.rotation_euler.x=math.pi/2
    return assign(ob,name,m)
text('Scale label','1.80 m',(1.54,.12,1.864),.067,mattext)
text('Steve fitting label','FOREST CAT   /   MEN',(-.71,-.11,.047),.069,mattext)
text('Alex fitting label','FOREST CAT   /   WOMEN',(.69,-.11,.047),.069,mattext)
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
def area(name,p,power,size,color):
    bpy.ops.object.light_add(type='AREA',location=p);o=bpy.context.object;o.name=name;o.data.energy=power;o.data.shape='DISK';o.data.size=size;o.data.color=color;aim(o,(0,0,1))
area('Warm diffuse key',(-2.7,-3.1,4.4),250,3,(1,.81,.63))
area('Cool fill',(2.5,-2.8,2.7),125,2,(.66,.84,1))
area('Green rim',(1.9,2.8,3.2),350,2.5,(.5,1,.8))
area('Warm rear edge',(-2.6,1.6,2.5),175,2,(1,.63,.4))
world=scene.world;world.use_nodes=True;world.node_tree.nodes['Background'].inputs[0].default_value=(.088,.118,.124,1)
world.node_tree.nodes['Background'].inputs[1].default_value=.38
bpy.ops.object.camera_add(location=(.34,-6,2.35));cam=bpy.context.object;cam.name='Hero scale render';aim(cam,(.08,0,.88));cam.data.type='ORTHO';cam.data.ortho_scale=3.63; scene.camera=cam
scene.render.engine='CYCLES';scene.cycles.samples=48;scene.cycles.use_denoising=False
scene.render.resolution_x=1320;scene.render.resolution_y=990;scene.render.resolution_percentage=100
scene.view_settings.view_transform='AgX'
scene.render.image_settings.file_format='PNG'
scene.render.filepath=str(OUT/'forest-cat-pair.png')
bpy.ops.wm.save_as_mainfile(filepath=str(OUT/'Beastfolk-Forest-Cat-Pair.blend'))
bpy.ops.render.render(write_still=True)
print('BEASTFOLK_CAT_PAIR_READY visualH=1.811/1.77 blockUnit=1.0 neutral_ranger_stage mesh_objects=',sum(o.type=='MESH' for o in scene.objects))
