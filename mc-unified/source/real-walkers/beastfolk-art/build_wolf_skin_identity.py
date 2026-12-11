import bpy, math, os, sys, json
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parent))
from wolf_skin_palette import extract,mix,hex_rgb
OUT=Path(sys.argv[sys.argv.index('--')+1])
def read_palette(name):
    im=bpy.data.images.load(str(OUT/(name+'.png')),check_existing=False)
    w,h=im.size
    data=list(im.pixels[:])
    def get(xy):
        x,y=xy;k=((h-1-y)*w+x)*4
        return tuple(round(v*255) for v in data[k:k+4])
    result=extract(get,w,h)
    bpy.data.images.remove(im)
    return result
PALETTES=[read_palette('steve'),read_palette('alex')]
(OUT/'sampled-palettes.json').write_text(json.dumps(PALETTES,indent=2))

from mathutils import Vector
from math import sin,cos,pi
bpy.ops.object.select_all(action='SELECT'); bpy.ops.object.delete(use_global=False)
def mat(name,hex,rough=.79,metal=0):
    m=bpy.data.materials.new(name); m.diffuse_color=(*tuple((int(hex[i:i+2],16)/255)**2.2 for i in (0,2,4)),1)
    m.use_nodes=True; p=m.node_tree.nodes.get('Principled BSDF'); p.inputs['Base Color'].default_value=m.diffuse_color
    p.inputs['Roughness'].default_value=rough; p.inputs['Metallic'].default_value=metal
    return m
dark=mat('Coal | nose, soles, lashes','272729'); nose=mat('Cool charcoal | leather nose','35363c',.48); tooth=mat('Warm ivory | nails','ccc0a9')
steel=mat('Bronze buckle','c59858',.4,.48); canvas=mat('Backdrop | pine shadow','202e31'); tread=mat('Base edge','344247')
eye1=mat('Honey iris','d59145',.31); eye2=mat('Pale olive iris','b9ab65',.32); glint=mat('Eye catchlight','ffffea',.22)
location=None
def group(name):
    global location
    location=bpy.data.collections.new(name); bpy.context.scene.collection.children.link(location)
def store(obj):
    if location is not None and location not in obj.users_collection:
        for c in list(obj.users_collection): c.objects.unlink(obj)
        location.objects.link(obj)
    return obj
def geo(name,verts,faces,ma,accent=None):
    me=bpy.data.meshes.new(name); me.from_pydata(verts,[],faces); me.update(); ob=store(bpy.data.objects.new(name,me)); ob.data.materials.append(ma)
    if accent: ob.data.materials.append(accent)
    return ob
def ico(name,p,s,ma,sub=2):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=sub,radius=1,location=p); o=store(bpy.context.object);o.name=name;o.scale=s;o.data.materials.append(ma);return o
def tube(name,spec,ma,n=9,axis=None,accent=None,angle=0.16):
    v=[];f=[]
    for i,(p,a,b) in enumerate(spec):
        p=Vector(p)
        tangent=Vector(axis) if axis else Vector(spec[min(len(spec)-1,i+1)][0])-Vector(spec[max(0,i-1)][0])
        tangent.normalize()
        u=Vector((1,0,0)); u=(u-u.dot(tangent)*tangent).normalized()
        if u.length<.1:u=Vector((0,1,0))
        w=tangent.cross(u).normalized()
        v.extend(p+u*(a*cos(j*2*pi/n+angle))+w*(b*sin(j*2*pi/n+angle)) for j in range(n))
    f.append(tuple(range(n-1,-1,-1)))
    for i in range(len(spec)-1):
        for j in range(n):
            k=(j+1)%n
            f.append((i*n+j,i*n+k,(i+1)*n+k,(i+1)*n+j))
    f.append(tuple((len(spec)-1)*n+j for j in range(n)))
    obj=geo(name,v,f,ma,accent)
    if accent:
        for poly in obj.data.polygons:
            if poly.index not in (0,len(f)-1) and (poly.index%13 in (0,4,7)):poly.material_index=1
    return obj
def strap(name,points,width,depth,ma):
    return tube(name,[(p,width,depth) for p in points],ma,6)
def ear(name,x,y,z,s,gray,edge,inside):
    vx=[(x+s*a,y+b,z+c) for a,b,c in ((-.054,-.02,0),(.051,-.011,.01),(.073,.020,.148),(.000,-.012,.104),(.015,.038,.044),(.043,-.039,.064))]
    ob=geo(name,vx,[(0,5,3),(5,2,3),(1,2,5),(0,4,1),(1,4,2),(2,4,3),(3,4,0)],gray,edge)
    for i in (2,5): ob.data.polygons[i].material_index=1
    h=(x+s*.043,y-.043,z+.068)
    inner=[tuple(Vector(h)+(Vector(vx[j])-Vector(h))*.53+Vector((0,-.005,0))) for j in (0,1,2,3)]
    geo(name+' | inner ear',inner,[(0,1,2),(0,2,3)],inside)
def wolf(code,origin,variant):
    group(code)
    palette=PALETTES[variant]
    def vmat(name,color,rough=.79):return mat(code+' | '+name,hex_rgb(color),rough)
    hcol=palette['hair']; skin=palette['skin']; cloth=palette['cloth']; acc=palette['accent']
    base=vmat('guard fur from original hair',mix((88,102,117),hcol,.52))
    light=vmat('silver muzzle from skin',mix((190,185,179),skin,.33))
    ash=vmat('fur roots and tail saddle',mix((54,67,78),hcol,.44))
    mane=vmat('mane from original hair',hcol)
    mane_lit=vmat('mane highlights',mix(hcol,(173,149,127),.21))
    rust=vmat('inner ear from original skin',mix(skin,(99,65,73),.48))
    eyes=[vmat('source left iris',palette['iris_left'],.30),vmat('source right iris',palette['iris_right'],.30)]
    coat=vmat('tunic from original cloth',mix(cloth,(59,63,57),.52))
    coatlight=vmat('woven panels',mix(cloth,(115,108,96),.60))
    trousers=vmat('rough twill',mix(cloth,(50,54,65),.72))
    hide=mat(code+' | harness leather','493729' if not variant else '534134',.67)
    belt=vmat('trim and straps',mix((113,82,58),skin,.16))
    scarf=vmat('neckerchief with original accent',mix(acc,(116,88,69),.25))
    def P(x,y,z): return (origin+x,y,z)
    def T(n,rows,ma,count=9,axis=None,acc=None):
        return tube(n,[(P(x,y,z),a,b) for x,y,z,a,b in rows],ma,count,axis,acc)
    def I(n,x,y,z,a,b,c,ma,sub=2):return ico(n,P(x,y,z),(a,b,c),ma,sub)
    def G(n,pts,faces,ma): return geo(n,[P(*p) for p in pts],faces,ma)
    w=1.00 if variant else 1.14
    T('Tail | balanced silhouette',[(0,.095,.855,.071,.06),(.025,.225,.801,.065,.066),(.065,.345,.745,.086,.080),(.13,.445,.72,.068,.065),(.199,.495,.735,.031,.032),(.23,.52,.755,.002,.003)],ash,9,acc=base)
    T('Core | fitted outdoor jerkin',[(0,.011,.763,.164*w,.099),(0,.001,.867,.166*w,.103),(0,0,1.014,.155*w,.096),(0,0,1.15,.222*w,.130),(0,.011,1.284,.227*w,.113),(0,.019,1.334,.145,.078)],coat,12,acc=coatlight)
    T('Waist belt | closed loop',[(0,-.006,.884,.169*w,.111),(0,-.006,.937,.167*w,.111)],hide,12)
    I('Cast buckle',0,-.117,.914,.049,.014,.029,steel,1)
    I('Buckle center inset',0,-.127,.914,.027,.007,.014,hide,1)
    for s in (-1,1):
        T('Asymmetric long tunic flap '+str(s),[(s*.101,-.004,.912,.079,.102),(s*.106,-.001,.848,.085,.100),(s*.11,-.008,.762,.072,.084)],coatlight,8)
        T('Twilled thigh '+str(s),[(s*.098,.011,.831,.098,.089),(s*.107,.001,.723,.085,.084),(s*.118,-.028,.57,.066,.064),(s*.129,-.047,.481,.055,.055)],trousers,9)
        sideY=.013 if s<0 else -.009
        T('Tapered digitigrade calf '+str(s),[(s*.128,-.042,.505,.058,.059),(s*.13,-.007,.405,.064,.054),(s*.145,.036+sideY,.296,.05,.048),(s*.157,.008+sideY,.172,.041,.042),(s*.163,-.036+sideY,.1,.047,.04)],ash,9,acc=base)
        T('Wrap boot and sole '+str(s),[(s*.163,.0+sideY,.137,.048,.049),(s*.163,-.034+sideY,.093,.051,.056),(s*.166,-.074+sideY,.054,.067,.078),(s*.166,-.071+sideY,.021,.066,.077)],hide,10)
        T('Roughened footbed '+str(s),[(s*.166,-.071+sideY,.034,.068,.079),(s*.166,-.071+sideY,.01,.066,.077)],dark,10)
        T('Shin wrap '+str(s),[(s*.145,.036+sideY,.292,.053,.051),(s*.15,.018+sideY,.242,.052,.050),(s*.156,.008+sideY,.187,.047,.045)],belt,9)
        for j in (-1,0,1):
            I('Trimmed toe '+str(s)+' '+str(j),s*.166+j*.035,-.135+sideY,.047,.017,.021,.017,ash,1)
        pose=.032 if s>0 else -.005
        T('Shoulder sleeve '+str(s),[(s*.177*w,.009,1.277,.072,.082),(s*.222*w,.005,1.221,.082,.085),(s*.254*w,.013+pose,1.136,.063,.068)],coat,10,acc=coatlight)
        T('Forearm | layered fur '+str(s),[(s*.248*w,.015+pose,1.147,.06,.063),(s*.273*w,.012+pose,1.039,.060,.060),(s*.283*w,-.023+pose,.963,.049,.052),(s*.285*w,-.045+pose,.903,.036,.040)],base,9,acc=ash)
        T('Bracer '+str(s),[(s*.282*w,-.019+pose,.982,.056,.059),(s*.285*w,-.037+pose,.928,.054,.056),(s*.285*w,-.042+pose,.916,.046,.049)],hide,8)
        I('Hand palm '+str(s),s*.286*w,-.046+pose,.872,.044,.036,.057,ash)
        I('Thumb '+str(s),s*.259*w,-.079+pose,.875,.018,.018,.033,base,1)
        for j in range(3):
            x=s*.286*w+(j-1)*.021
            T('Finger '+str(s)+' '+str(j),[(x,-.050+pose,.856,.012,.017),(x,-.059+pose,.828,.012,.014),(x,-.069+pose,.817+(j==1)*-.009,.008,.009)],base,6)
    strap('Cross-body strap',[P(.166,-.069,1.287),P(.115,-.11,1.211),P(.062,-.127,1.142),P(-.01,-.12,1.066),P(-.073,-.105,.98),P(-.137,-.093,.9)],.025,.012,hide)
    I('Travel pouch',-.164,-.048,.874,.052,.062,.084,hide)
    I('Travel pouch flap',-.167,-.098,.917,.049,.023,.035,belt)
    I('Pouch pin',-.169,-.12,.906,.011,.008,.011,steel,1)
    if variant:
        G('Asymmetric olive mantle | cut with shoulder fold',
          [( .114,.05,1.317),(.028,.059,1.352),(-.105,.073,1.328),(-.207,.048,1.302),(-.256,.009,1.224),(-.191,-.089,1.19),(-.122,-.109,1.206),(-.068,-.113,1.273),(.02,-.091,1.318),(-.147,.063,1.235),(-.188,.044,1.258)],
          [(0,1,8),(1,2,7,8),(2,3,10,7),(3,4,10),(4,5,6,10),(10,6,7),(2,10,9)],coatlight)
        I('Mantle pin',-.1,-.117,1.252,.018,.009,.017,steel,1)
    T('Neck and silver ruff',[(0,.021,1.284,.128,.087),(0,.014,1.342,.122,.092),(0,.021,1.41,.101,.093),(0,.024,1.48,.102,.091)],ash,10,acc=base)
    T('Linen neckerchief',[(0,.008,1.294,.133,.103),(0,.008,1.325,.129,.106),(0,.012,1.356,.117,.098)],scarf,12)
    G('Neckerchief | angled woven flap',[(-.13,-.073,1.32),(.019,-.115,1.32),(-.037,-.137,1.18),(-.119,-.09,1.265),(-.056,-.129,1.248)],[(0,1,4),(0,4,3),(3,4,2)],scarf)
    z=-.012 if variant else 0
    T('Skull | crown cheek and jaw',[(0,.02,1.414+z,.078,.068),(0,.014,1.461+z,.113,.093),(0,.013,1.519+z,.122,.111),(0,.019,1.584+z,.115,.104),(0,.024,1.629+z,.099,.073),(0,.033,1.653+z,.061,.047)],base,12,acc=ash)
    for s in (-1,1):
        T('Temple to angular cheek ruff '+str(s),[(s*.080,.024,1.588+z,.041,.063),(s*.116,.01,1.530+z,.052,.064),(s*.123,.019,1.475+z,.041,.049),(s*.153,.053,1.448+z,.002,.004)],ash,8,acc=base)
        T('Silver cheek streak '+str(s),[(s*.073,-.091,1.513+z,.026,.031),(s*.1,-.084,1.468+z,.031,.033),(s*.106,-.036,1.438+z,.018,.036),(s*.111,.001,1.420+z,.002,.004)],light,8)
        ear('Acoustic ear '+str(s),origin+s*.077,.019,1.614+z,s,base,ash,rust)
    T('Upper muzzle | tapered projecting bridge',[(0,-.05,1.512+z,.093,.063),(0,-.097,1.503+z,.092,.047),(0,-.153,1.493+z,.077,.041),(0,-.212,1.482+z,.061,.032),(0,-.233,1.480+z,.041,.024)],light,10,(0,-1,0))
    T('Lower jaw | chin',[(0,-.057,1.465+z,.069,.031),(0,-.12,1.453+z,.068,.026),(0,-.174,1.447+z,.060,.020),(0,-.228,1.453+z,.041,.013),(0,-.241,1.458+z,.03,.007)],light,10,(0,-1,0))
    I('Nose | faceted wet leather',0,-.237,1.484+z,.047,.026,.028,nose)
    for s in (-1,1):
        T('Mouth commissure '+str(s),[(s*.075,-.094,1.467+z,.004,.003),(s*.064,-.151,1.456+z,.004,.003),(s*.045,-.214,1.458+z,.003,.003),(s*.023,-.241,1.463+z,.002,.003)],dark,5)
        I('Nostril '+str(s),s*.021,-.257,1.487+z,.014,.006,.008,dark,1)
        for j in range(3):
            I('Whisker pore '+str(s)+' '+str(j),s*(.071-j*.006),-.139-j*.022,1.477+z+j*.003,.004,.005,.004,ash,1)
        I('Orbital surround '+str(s),s*.079,-.087,1.554+z,.048,.039,.027,ash)
        I('Black eye rim '+str(s),s*.082,-.113,1.553+z,.037,.020,.018,dark)
        I('Amber eye '+str(s),s*.084,-.122,1.553+z,.022,.014,.010,eyes[0 if s<0 else 1])
        I('Round pupil '+str(s),s*.087,-.133,1.553+z,.010,.006,.009,dark)
        I('Catchlight '+str(s),s*.085,-.137,1.558+z,.003,.002,.003,glint,1)
        G('Angular brow plane '+str(s),[(s*.042,-.113,1.582+z),(s*.106,-.124,1.574+z),(s*.123,-.078,1.573+z),(s*.059,-.09,1.602+z)],[(0,1,2,3)],base)
    T('Crown mane with original color',[(0,.039,1.58+z,.108,.089),(0,.044,1.627+z,.095,.081),(.008,.048,1.653+z,.080,.062),(.019,.058,1.674+z,.040,.040)],mane,11,acc=mane_lit)
    for i in range(7):
        x=(i-3)*.024
        top=1.651+z+.017*(1-abs(i-3)/3)
        T('Crown guard tuft '+str(i),[(x,-.025,top-.028,.028,.029),(x+.01,.034,top,.030,.025),(x+.019,.106,top+.017-.004*(i%2),.003,.004)],mane,7,acc=mane_lit)
    for side in (-1,1):
        T('Nape mane '+str(side),[(side*.059,.077,1.639+z,.053,.050),(side*.066,.101,1.564+z,.066,.062),(side*.080,.109,1.497+z,.059,.051),(side*.12,.120,1.439+z,.006,.008)],mane,9,acc=ash)
for code,x,var in [('01 · Male Graywolf / Rowan',-.55,0),('02 · Female Graywolf / Sable',.55,1)]: wolf(code,x,var)
group('03 · Showcase | lights, bases, scale and caption')
def plane(p,size,m): bpy.ops.mesh.primitive_plane_add(size=size,location=p);store(bpy.context.object).data.materials.append(m)
plane((0,0,-.032),200,canvas)
for x in (-.55,.55):
    bpy.ops.mesh.primitive_cylinder_add(vertices=72,radius=.468,depth=.05,location=(x,.04,-.025));obj=store(bpy.context.object);obj.name='Showcase base';obj.data.materials.append(tread)
def track(ob,target): ob.rotation_euler=(Vector(target)-ob.location).to_track_quat('-Z','Y').to_euler()
def light(name,p,power,color,size,target=(0,0,.94)):
    d=bpy.data.lights.new(name,'AREA');d.energy=power;d.color=color;d.shape='DISK';d.size=size
    ob=store(bpy.data.objects.new(name,d));ob.location=p;track(ob,target)
light('Softbox | warm north',(-3,-4,5),550,(1,.81,.65),4)
light('Softbox | cool fill',(4,-2,3.4),400,(.62,.75,1),4.5)
light('Softbox | slate rim',(1,3.1,4),680,(.56,.85,1),3.2)
light('Meridian bounce',(0,-1.5,3),70,(1,.91,.80),2.8)
def make_camera(name,p,target,s):
    bpy.ops.object.camera_add(location=p);cam=store(bpy.context.object);cam.name=name;track(cam,target);cam.data.type='ORTHO';cam.data.ortho_scale=s;return cam
main=make_camera('01 | paired front three-quarter',(3.15,-10,3.6),(0,0,.89),2.9)
detail=make_camera('02 | muzzle and material closeup',(-2.2,-7,2.3),(0,-.018,1.46),2.18)
profile=make_camera('03 | paired from rear side',(6.3,4.7,2.86),(0,.05,.9),2.85)
sc=bpy.context.scene; sc.camera=main; sc.unit_settings.system='METRIC'; sc.unit_settings.scale_length=1.0
sc.render.engine='CYCLES';sc.cycles.samples=22;sc.cycles.use_denoising=False
sc.world.color=(.19,.19,.19)
sc.view_settings.view_transform='AgX'
sc.render.resolution_x=1280;sc.render.resolution_y=960;sc.render.resolution_percentage=100
sc.render.image_settings.file_format='PNG';sc.render.film_transparent=False
sc['scale_note']='1 Blender meter = 1 Minecraft block; characters ~1.8 m to ear tips; neutral base lighting included.'
sc['asset_note']='Independent, original mesh components; first graywolf pair only. Not rigged or exported to game.'
for o in bpy.context.selected_objects:o.select_set(False)
out=str(OUT)
sc['test_skin_materials']=json.dumps(PALETTES)
bpy.context.preferences.filepaths.save_version=0; bpy.ops.wm.save_as_mainfile(filepath=os.path.join(out,'graywolf-player-identity.blend'))
sc.render.filepath=os.path.join(out,'graywolf-player-full.png');bpy.ops.render.render(write_still=True)
sc.camera=detail;sc.render.resolution_y=667;sc.render.resolution_x=1400;sc.render.filepath=os.path.join(out,'graywolf-player-detail.png');bpy.ops.render.render(write_still=True)

sc.camera=profile
sc.render.resolution_x=1080
sc.render.resolution_y=820
sc.render.filepath=os.path.join(out,'graywolf-player-rear.png')
bpy.ops.render.render(write_still=True)
