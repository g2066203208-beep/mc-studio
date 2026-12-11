"""Input: actual baked game meshes (from ExportVanillaPlayerMesh) and the corresponding local skin assets."""
from pathlib import Path
base=Path(__file__).with_name('build_forest_cat_pair.py')
exec(base.read_text().split('male=figure(',1)[0])
import json,hashlib
MODE=sys.argv[sys.argv.index('--')+2]
assert MODE in ('beast','plant')
SCALE=.9375/16 # exact PlayerRenderer.scale and pixels to blocks
H=32*SCALE
def mapped(a):return Vector((a[0],a[2],-a[1]))
def skinmat(filename,overlay):
    im=bpy.data.images.load(str(OUT/filename),check_existing=True);im.pack()
    with open(OUT/filename,'rb') as f:im['source_sha256']=hashlib.sha256(f.read()).hexdigest()
    name=im.name+(' | 2nd layer' if overlay else ' | base')
    if bpy.data.materials.get(name):return bpy.data.materials[name]
    m=bpy.data.materials.new(name);m.use_nodes=True;t=m.node_tree
    tex=t.nodes.new('ShaderNodeTexImage');tex.image=im;tex.interpolation='Closest'
    skin=t.nodes.get('Principled BSDF');t.links.new(tex.outputs['Color'],skin.inputs['Base Color']);skin.inputs['Roughness'].default_value=.76
    t.links.new(tex.outputs['Color'],skin.inputs['Emission Color']);skin.inputs['Emission Strength'].default_value=.07
    if overlay:
        clear=t.nodes.new('ShaderNodeBsdfTransparent');mix=t.nodes.new('ShaderNodeMixShader')
        t.links.new(tex.outputs['Alpha'],mix.inputs[0]);t.links.new(clear.outputs[0],mix.inputs[1]);t.links.new(skin.outputs[0],mix.inputs[2])
        t.links.new(mix.outputs[0],t.nodes.get('Material Output').inputs['Surface'])
    return m
def compose(model,x,addon):
    f=model=='slim'; filename='alex.png' if f else 'steve.png'
    data=json.loads((OUT/(model+'-model.json')).read_text())
    first=len(made); mk=skinmat(filename,False); outer=skinmat(filename,True)
    for p in data['parts']:
        V=[];F=[];UV=[]
        offset=Vector((x,0,H-8*SCALE))+mapped(p['pivot'])*SCALE
        for poly in p['faces']:
            xyz=[mapped(v)*SCALE+offset for v in poly['vertices']]
            uv=[(v[3],1-v[4]) for v in poly['vertices']]
            if (xyz[1]-xyz[0]).cross(xyz[2]-xyz[0]).dot(mapped(poly['normal']))<0:xyz.reverse();uv.reverse()
            F.append(tuple(range(len(V),len(V)+len(xyz))));V+=xyz;UV.append(uv)
        n=p['name']; over=n in ('hat','jacket','right_sleeve','left_sleeve','right_pants','left_pants')
        ob=mesh('Vanilla baked part • '+n,V,F,outer if over else mk)
        uv=ob.data.uv_layers.new(name='Unchanged baked 64x64 UV')
        for pp,uvs in zip(ob.data.polygons,UV):
            for i,a in zip(pp.loop_indices,uvs):uv.data[i].uv=a
        ob['vanilla_part']=n;ob['model_px_pivot']=p['pivot']
    if addon and MODE=='beast':
        for s in (-1,1):
            x1=x+s*.191
            vv=[(x1-s*.040,.008,H-.037),(x1+s*.040,.012,H-.039),(x1+s*.025,.025,H+.079),
                (x1-s*.035,.053,H-.043),(x1+s*.037,.058,H-.038),(x1+s*.025,.049,H+.074)]
            mesh('ADDON • young outer ear',vv,[(0,1,2),(3,5,4),(0,3,4,1),(1,4,5,2),(0,2,5,3)],fur2 if f else fur1)
            mesh('ADDON • inner ear',[(x1-s*.019,.007,H-.020),(x1+s*.024,.005,H-.020),(x1+s*.021,.020,H+.061)],[(0,1,2),(2,1,0)],earPink)
    if addon and MODE=='plant':
        ctx={'Vector':Vector,'mat':mat,'tube':tube,'line':line,'mesh':mesh}
        source=base.with_name('build_skin_identity_pair.py').read_text().split('def grow(x,H,slim):',1)[1].split('def character(',1)[0]
        exec('def grow(x,H,slim):'+source,ctx);ctx['grow'](x,H,f)
    c=bpy.data.collections.new(('Alex' if f else 'Steve')+' / '+('tier one' if addon else 'original only'))
    scene.collection.children.link(c)
    for o in made[first:]:
        for group in list(o.users_collection):group.objects.unlink(o)
        c.objects.link(o)
for i,m in enumerate(('wide','slim')):
    start=-1.94 if i==0 else .65
    for j,x in enumerate((start,start+1.2)):
        compose(m,x,j==1)
        bpy.ops.mesh.primitive_cylinder_add(vertices=64,radius=.44,depth=.04,location=(x,0,-.025));assign(bpy.context.object,'Reference stand',stone)
box('Matte gallery',(0,0,-.071),(200,200,.05),floor)
def txt(label,x,z,size=.073):
    cc=bpy.data.curves.new(label,'FONT');cc.body=label;cc.align_x='CENTER';cc.align_y='CENTER';cc.size=size
    o=bpy.data.objects.new(label,cc);scene.collection.objects.link(o);o.location=(x,-.35,z);o.rotation_euler.x=math.pi/2;assign(o,label,mattext)
txt('STEVE  /  OFFICIAL WIDE',-1.34,2.165,.096);txt('ALEX  /  OFFICIAL SLIM',1.25,2.165,.096)
for x,t in [(-1.94,'VANILLA'),(-.74,'TIER I'),(.65,'VANILLA'),(1.85,'TIER I')]:txt(t,x,.063,.075)
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
def area(name,p,power,size,color):
    bpy.ops.object.light_add(type='AREA',location=p);o=bpy.context.object;o.name=name;o.data.energy=power;o.data.shape='DISK';o.data.size=size;o.data.color=color;aim(o,(0,0,1))
area('Daylight key',(-2.6,-3.7,4.2),370,4.8,(1,.94,.85))
area('Broad eye fill',(2.1,-3.4,3),245,4.0,(.8,.91,1))
area('Leaf rim',(2.1,2.1,3.1),260,3.4,(.65,1,.78))
scene.world.use_nodes=True;scene.world.node_tree.nodes['Background'].inputs[0].default_value=(.095,.126,.129,1);scene.world.node_tree.nodes['Background'].inputs[1].default_value=.48
bpy.ops.object.camera_add(location=(.01,-8,2.12));cam=bpy.context.object;aim(cam,(0,0,1.09));cam.data.type='ORTHO';cam.data.ortho_scale=5.23;scene.camera=cam
scene.unit_settings.system='METRIC';scene.unit_settings.scale_length=1
scene.render.engine='CYCLES';scene.cycles.samples=38;scene.cycles.use_denoising=False
scene.render.resolution_x=1600;scene.render.resolution_y=900;scene.render.resolution_percentage=100;scene.render.image_settings.file_format='PNG'
scene['source']='Minecraft 1.21.1: vanilla PlayerModel.createMesh + default Steve/Alex PNG. Official images local, never published to source repo.'
scene.render.filepath=str(OUT/(MODE+'-vanilla.png'));bpy.ops.wm.save_as_mainfile(filepath=str(OUT/(MODE+'-vanilla-tier1.blend')))
bpy.ops.render.render(write_still=True)
