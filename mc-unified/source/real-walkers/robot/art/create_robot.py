"""Create-inspired voxel survey automaton, Blender 4.x. No linked assets."""
import bpy, math, os, sys
from mathutils import Vector
from pathlib import Path

out=Path(sys.argv[sys.argv.index('--')+1]) if '--' in sys.argv else Path.cwd()
out.mkdir(parents=True,exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
scene=bpy.context.scene
def mat(name, c, m=0., r=.48, glow=0.):
    M=bpy.data.materials.new(name); M.diffuse_color=(*c,1); M.use_nodes=True
    p=M.node_tree.nodes.get('Principled BSDF')
    p.inputs['Base Color'].default_value=(*c,1); p.inputs['Metallic'].default_value=m; p.inputs['Roughness'].default_value=r
    if glow:p.inputs['Emission Color'].default_value=(*c,1);p.inputs['Emission Strength'].default_value=glow
    return M
stone=mat('01 | Blue-grey andesite enamel',(.21,.28,.285),.26)
lightstone=mat('02 | Fresh-cut andesite',(.38,.46,.445),.16)
shadow=mat('03 | Sooted andesite',(.085,.126,.131),.19)
iron=mat('04 | Blackened cast iron',(.042,.056,.056),.56,.36)
brass=mat('05 | Brushed brass',(.63,.324,.084),.66,.34)
pale=mat('06 | Polished brass edges',(.87,.55,.202),.58,.35)
copper=mat('07 | Red copper conduits',(.49,.165,.077),.63,.37)
oxide=mat('08 | Patinated brass',(.28,.255,.129),.52,.47)
wood=mat('09 | Oiled dark oak',(.133,.066,.032),.07)
glow=mat('10 | Amber gauge lamps',(.95,.48,.108),.05,.36,1.55)
off=mat('11 | Porcelain marks',(.65,.66,.52),.21)
glass=mat('12 | Instrument face',(.06,.096,.087),.35,.25)
root=None
parents={}
def group(name, at):
    global root
    root=bpy.data.objects.new(name,None); scene.collection.objects.link(root); root.location=at; root.empty_display_size=.12
    parents[name]=root
    bpy.context.view_layer.update()
    return root
def finish(o,name,material,b,detail=1):
    o.name=name; o.data.materials.append(material)
    w=o.matrix_world.copy()
    if root is not None: o.parent=root; o.matrix_world=w
    if b:
        be=o.modifiers.new('Machine-cut edge','BEVEL');be.width=b;be.segments=detail
        n=o.modifiers.new('Flat panels','WEIGHTED_NORMAL');n.keep_sharp=True
    return o
def B(n,at,size,M,b=.009,rz=0):
    bpy.ops.mesh.primitive_cube_add(size=1,location=at);o=bpy.context.object;o.dimensions=size
    bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
    o.rotation_euler.z=rz
    bpy.context.view_layer.update()
    return finish(o,n,M,b)
def cyl(n,at,r,depth,M,axis='Y',v=12):
    rot={'X':(0,math.pi/2,0),'Y':(math.pi/2,0,0),'Z':(0,0,0)}[axis]
    bpy.ops.mesh.primitive_cylinder_add(vertices=v,radius=r,depth=depth,location=at,rotation=rot)
    return finish(bpy.context.object,n,M,.006)
def bolt(x,y,z):
    B('Square fastener',(x,y,z),(.034,.023,.034),pale,.003)
def panel(n,x,y,z,w,h,back=False):
    sg=1 if back else -1
    B(n+' | backing',(x,y,z),(w,.11,h),iron,.016)
    B(n+' | shell',(x,y+sg*.055,z),(w-.037,.054,h-.041),stone,.012)
    B(n+' | sill',(x,y+sg*.085,z-h/2+.046),(w-.054,.035,.029),oxide,.004)
def gear(n,x,y,z,r,back=False):
    # Polygonal wheel aperture, eight clearly separated Create-style teeth.
    sg=1 if back else -1
    verts=[]; faces=[]
    radii=[r*1.00,r*1.16,r*1.16,r*1.00]*8
    for ring in range(4):
        yy=y+sg*(.037 if ring%2 else -.037)
        for i,rr in enumerate(radii):
            theta=2*math.pi*i/32
            rad=rr if ring<2 else r*.63
            verts.append((x+rad*math.cos(theta),yy,z+rad*math.sin(theta)))
    for i in range(32):
        j=(i+1)%32
        faces+= [(i,j,32+j,32+i),(64+i,96+i,96+j,64+j),(i,64+i,64+j,j),(32+i,32+j,96+j,96+i)]
    me=bpy.data.meshes.new(n);me.from_pydata(verts,[],faces);me.update()
    o=bpy.data.objects.new(n,me);scene.collection.objects.link(o)
    finish(o,n,brass,.005)
    for k in range(4):
        ang=k*math.pi/2+math.pi/4
        b=B(n+' | spoke',(x+r*.36*math.cos(ang),y,z+r*.36*math.sin(ang)),(r*.23,.07,r*.67),oxide,.005)
        b.rotation_euler.y=math.pi/2-ang
    cyl(n+' | hub',(x,y+sg*.024,z),r*.26,.115,pale)
    B(n+' | square shaft',(x,y+sg*.087,z),(r*.26,.056,r*.26),iron,.004)

# Base Minecraft proportions: 8 px head and chest width, 4 px limbs.
group('02 TORSO | exposed power socket', (0,0,1.21))
B('Chest chassis',(0,0,1.71),(.71,.39,.86),iron,.024)
B('Shoulder crossbar',(0,0,2.105),(.87,.33,.16),iron,.025)
B('Keystone brow',(0,-.235,2.07),(.59,.109,.15),lightstone,.018)
B('Brow brass border',(0,-.295,2.028),(.576,.032,.039),pale,.006)
for k in [-1,1]:
    panel('Chest side plate',k*.253,-.202,1.674,.205,.62)
    for zz in (1.49,1.859):bolt(k*.312,-.30,zz)
    B('Power rail',(k*.18,-.292,1.48),(.045,.048,.25),copper)
    B('Oak inset grip',(k*.257,-.303,1.856),(.115,.035,.13),wood)
B('Core mount',(0,-.232,1.754),(.33,.16,.37),iron,.018)
cyl('Core recessed amber glass',(0,-.326,1.76),.075,.064,glow,v=8)
gear('Chest governor',0,-.354,1.76,.143)
B('Chest intake tray',(0,-.201,1.413),(.263,.125,.132),shadow)
for xx in (-.073,0,.073): B('Grille strip',(xx,-.276,1.414),(.025,.044,.086),iron,.004)
B('Waist brass bearing',(0,.006,1.245),(.53,.418,.128),brass,.02)
B('Waist dark spacer',(0,.009,1.154),(.50,.37,.086),iron,.016)
for k in [-1,1]:
    B('Back cartridge clamp',(k*.217,.233,1.68),(.186,.192,.61),iron,.016)
    B('Heat exchanger',(k*.208,.312,1.683),(.157,.112,.48),stone,.016)
    for j in range(5): B('Copper radiator fin',(k*.208,.384,1.52+j*.078),(.153,.061,.028),copper,.005)
    B('Back keyed bracket',(k*.252,.216,2.03),(.143,.22,.112),pale)
B('Back gearbox body',(0,.238,1.71),(.39,.21,.456),iron,.018)
gear('Rear take-off coupling',0,.390,1.78,.16,True)
B('Back oak lower mount',(0,.327,1.5),(.26,.13,.12),wood,.012)
for k in [-1,1]:
    B('Return line riser',(k*.122,.335,1.482),(.052,.055,.317),copper,.007)
    B('Return line fitting',(k*.122,.341,1.358),(.075,.063,.055),pale,.007)

group('01 HEAD | paired amber optics',(0,0,2.16))
cyl('Neck bushing',(0,.015,2.177),.132,.14,brass,axis='Z')
B('Head inner shell',(0,-.012,2.477),(.579,.51,.52),iron,.023)
B('Stone helmet cap',(0,.02,2.699),(.641,.565,.113),lightstone,.016)
B('Helmet crown socket',(0,.062,2.765),(.233,.224,.035),shadow,.006)
for k in (-1,1):
    B('Temple frame',(k*.278,-.022,2.462),(.103,.507,.407),stone,.012)
    B('Optic brass bezel',(k*.139,-.284,2.514),(.219,.102,.163),brass,.012)
    B('Optic black gasket',(k*.139,-.343,2.514),(.171,.033,.111),iron,.006)
    B('Amber optic slit',(k*.139,-.363,2.517),(.124,.02,.047),glow,.004)
    B('Optic lower shadow',(k*.139,-.368,2.477),(.117,.022,.022),oxide,.004)
    B('Square ear hinge',(k*.336,.044,2.504),(.045,.192,.198),brass,.008)
    B('Temple dark insert',(k*.365,.044,2.504),(.028,.109,.111),iron,.004)
    B('Temple rivet',(k*.382,.044,2.504),(.014,.044,.045),pale,.003)
B('Lower jaw andesite',(0,-.213,2.275),(.48,.178,.129),stone,.016)
B('Speech grille dark',(0,-.311,2.305),(.233,.041,.059),iron,.006)
for xx in (-.077,-.038,0,.038,.077):B('Speech grille vents',(xx,-.336,2.305),(.015,.017,.035),oxide,.002)
B('Head rear access plate',(0,.252,2.466),(.427,.086,.295),shadow,.012)
for z in (2.382,2.445,2.508,2.571):B('Head rear ribs',(0,.306,z),(.336,.03,.023),stone,.003)
B('Antenna base',(.218,.128,2.768),(.104,.091,.059),iron,.004)
B('Short square antenna',(.218,.128,2.854),(.025,.027,.152),brass,.003)
B('Antenna head',(.218,.128,2.932),(.050,.055,.045),pale,.004)

for k,title in ((-1,'LEFT'),(1,'RIGHT')):
    xx=k*.59
    group('03 '+title+' ARM | panel and tool socket',(xx,0,2.005))
    cyl('Shoulder axle',(k*.444,0,1.994),.132,.19,brass,'X')
    B('Arm shoulder cover',(xx,0,1.943),(.331,.445,.343),stone,.021)
    B('Arm outer cap',(k*.769,.009,1.961),(.053,.329,.241),lightstone,.01)
    B('Shoulder edge brass',(xx,-.244,2.049),(.268,.052,.05),pale,.007)
    B('Upper arm dark link',(xx,.025,1.718),(.226,.282,.206),iron,.012)
    cyl('Elbow bearing',(k*.705,0,1.651),.097,.103,brass,'X')
    B('Upper piston casing',(xx,.155,1.73),(.114,.13,.208),copper,.009)
    B('Piston bright rod',(xx,.187,1.568),(.048,.052,.17),pale,.002)
    B('Forearm casing',(xx,.002,1.432),(.278,.347,.324),stone,.018)
    panel('Forearm removable panel',xx,-.177,1.431,.236,.25)
    B('Forearm socket pitch', (xx,-.264,1.461),(.110,.035,.094),iron,.005)
    for xx2 in (-.03,.03):B('Tool socket tooth',(xx+xx2,-.286,1.461),(.021,.021,.042),pale,.003)
    B('Wrist cuff',(xx,.003,1.238),(.256,.256,.077),brass,.01)
    B('Palm',(xx,-.008,1.145),(.233,.213,.137),iron,.014)
    for i in range(3):
        x=xx+(i-1)*.073
        B('Work hand finger',(x,-.015,1.054),(.062,.161,.073),stone,.008)
    B('Thumb',(xx-k*.127,-.086,1.112),(.073,.132,.085),stone,.008)
    hip=k*.205
    group('04 '+title+' LEG | replaceable sole',(hip,0,1.16))
    B('Upper leg inner',(hip,.009,1.003),(.318,.322,.245),iron,.014)
    panel('Thigh face carrier',hip,-.162,.98,.309,.212)
    B('Hip securing plate',(hip,.172,1.047),(.265,.056,.13),shadow,.011)
    cyl('Knee pivot',(k*.368,.003,.802),.103,.113,brass,'X')
    B('Knee armor face',(hip,-.178,.783),(.287,.155,.173),iron,.012)
    B('Knee hinged shield',(hip,-.269,.783),(.204,.055,.129),pale,.008)
    B('Shin heavy frame',(hip,.016,.543),(.329,.365,.321),stone,.021)
    panel('Shin replaceable panel',hip,-.18,.55,.297,.256)
    B('Shin slider',(hip,.220,.594),(.122,.105,.23),copper,.008)
    B('Shin guide',(hip,.219,.414),(.075,.079,.151),pale,.006)
    B('Ankle cuff',(hip,.006,.329),(.289,.30,.099),iron,.015)
    B('Boot stepped plate',(hip,-.108,.20),(.365,.537,.177),stone,.019)
    B('Boot toe armor',(hip,-.355,.192),(.322,.09,.125),lightstone,.011)
    B('Sole cartridge',(hip,-.103,.094),(.384,.559,.082),iron,.013)
    for i in (-1,0,1):B('Replaceable bottom tread',(hip+i*.114,-.112,.043),(.09,.537,.033),shadow,.003)
    B('Toe badge',(hip,-.32,.254),(.168,.079,.036),brass,.005)

# Studio staging is kept separate from the six editable body assemblies.
root=None
ground=mat('Studio warm graphite',(.049,.063,.064),.07,.64)
plinth=mat('Studio display graphite',(.102,.139,.139),.26,.54)
B('Ground',(0,0,-.205),(200,200,.1),ground,0)
B('Inset plinth',(0,0,-.064),(2.32,1.70,.176),plinth,.041)
B('Plinth face bronze inlay',(0,-.852,-.061),(1.79,.017,.021),oxide,.004)

def target(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
def area(n,xyz,power,size,col,p=(0,0,1.35)):
    bpy.ops.object.light_add(type='AREA', location=xyz);o=bpy.context.object;o.name=n;o.data.energy=power;o.data.shape='DISK';o.data.size=size;o.data.color=col;target(o,p)
area('Key | warm broadbox',(3.9,-5.0,6.2),640,4.2,(1,.87,.69))
area('Fill | slate',(-4,-2.8,3.8),410,3.7,(.60,.81,1))
area('Rim | pale aqua',(2.5,4.2,5.1),780,3.2,(.65,.89,1))
area('Back relief',(-3.1,3.8,3.7),440,3.3,(1,.77,.50))
scene.world=bpy.data.worlds.new('Graphite cyclorama')
scene.world.use_nodes=True
scene.world.node_tree.nodes['Background'].inputs[0].default_value=(.19,.25,.267,1)
scene.world.node_tree.nodes['Background'].inputs[1].default_value=.38
bpy.ops.object.camera_add(location=(4.2,-7.6,3.42))
cam=bpy.context.object;cam.name='Camera | front three-quarter';cam.data.type='ORTHO';cam.data.ortho_scale=3.68
target(cam,(0,0,1.43));scene.camera=cam
scene.render.engine='CYCLES'
scene.cycles.samples=28;scene.cycles.use_denoising=False
scene.render.threads_mode='FIXED';scene.render.threads=6
scene.render.resolution_x=820;scene.render.resolution_y=900;scene.render.resolution_percentage=100
scene.view_settings.view_transform='AgX'
scene.render.image_settings.file_format='PNG'
scene.render.filepath=str(out/'robot-front.png')
bpy.ops.object.select_all(action='DESELECT')
bpy.context.view_layer.objects.active=parents['02 TORSO | exposed power socket']
for area3 in bpy.context.screen.areas:
    if area3.type=='VIEW_3D':area3.spaces.active.region_3d.view_perspective='CAMERA'
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Create-Robot.blend'))
bpy.ops.render.render(write_still=True)
cam.location=(4.2,7.6,3.51);target(cam,(0,0,1.43))
scene.render.filepath=str(out/'robot-back.png')
bpy.ops.render.render(write_still=True)
