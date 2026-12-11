"""Tier-I original voxel fox ear study. WineFoxModel is studied as reference only.
Run: blender -b -t 8 --python this_file.py -- OUTPUT_DIR beast
OUTPUT_DIR uses the same original local mesh JSON and skin PNG inputs as build_vanilla_first_tiers.py.
"""
from pathlib import Path
src=Path(__file__).with_name('build_vanilla_first_tiers.py')
exec(src.read_text().split("for i,m in enumerate(('wide','slim')):",1)[0])
from mathutils import Matrix
OX=(-1.7,-.56,.56,1.7)
# x starts on the side of the crown, not in the middle of the hair.
# Rows list (inner-to-outer, inclusive; front z-plane is expressed as y).
DESIGNS=[
 ('AMBER', [(0,2),(0,3),(0,3),(1,3),(2,2)], ((.42,.15,.048),(.092,.033,.022),(.80,.51,.26),(.60,.237,.137),(.63,.27,.080))),
 ('SABLE', [(0,2),(0,3),(0,3),(1,3),(1,2),(2,2)], ((.078,.056,.063),(.027,.020,.026),(.53,.39,.34),(.35,.18,.21),(.15,.105,.12))),
 ('SILVER',[(0,2),(0,3),(0,3),(1,3),(1,2),(2,2)], ((.32,.38,.43),(.082,.104,.14),(.79,.78,.73),(.486,.30,.35),(.54,.62,.66))),
 ('DUSK',  [(0,2),(0,3),(0,3),(1,3),(2,2)], ((.227,.091,.067),(.047,.026,.033),(.58,.42,.33),(.51,.217,.21),(.34,.138,.085))),
]
def stable_profile(player_uuid):
    # One vetted silhouette/matching colorway, unchanged across logins.
    return int.from_bytes(hashlib.blake2b((str(player_uuid)+':fox:t1').encode(),digest_size=8).digest(),'big')%len(DESIGNS)
preview=0
def ears(x,slim):
    name,rows,pals=DESIGNS[preview]
    ms=[mat(name+': '+n,c) for n,c in zip(('coat','outline','tuft','inner','ridge'),pals)]
    for sign in (-1,1):
        vox={}
        for h,(a,b) in enumerate(rows):
            z=28+h
            # Thick root, then slope backward into a thin free tip.
            front=-1 if h<3 else 0
            for u in range(a,b+1):
                k=u+1
                xx=k if sign>0 else -k-1
                for y in range(front,2 if h<=1 else 1):
                    if front==y==1:continue
                    color=0
                    if h>=len(rows)-2 and (h==len(rows)-1 or u==b):color=1
                    elif y!=front:color=0 if u!=b else 4
                    elif u==b:color=4
                    elif h>=1 and u> a:color=3 if h>1 else 2
                    elif h>1:color=2
                    elif h==1 and u==a:color=2
                    elif h==0 and u==b:color=1
                    else:color=4
                    vox[(xx,y,z)]=color
        # One inward-facing plush rim; not a floating ball and does not cover the face.
        xx=1 if sign>0 else -2
        vox[(xx,-2,29)]=2
        points=set(vox)
        found={next(iter(points))}
        while True:
            after=found|{tuple(q[i]+d[i] for i in range(3)) for q in found for d in ((1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,1),(0,0,-1)) if tuple(q[i]+d[i] for i in range(3)) in points}
            if after==found:break
            found=after
        assert found==points
        grid_asset(name+(' .L' if sign>0 else ' .R'),x,vox.items(),ms)
        ear=made[-1]
        ear['tilt_degrees']=(13,9,21,25)[preview] + (3 if sign==1 and preview==3 else 0)
        pivot=Vector((x+sign*2.20/16,0,29/16))
        for v in ear.data.vertices:v.co-=pivot
        ear.location=pivot
        ear.rotation_euler.y=sign*math.radians(ear['tilt_degrees'])
        ear['voxel_pivot_px']=(sign*2.20,0,29)
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
def area(name,p,power,size,color):
    bpy.ops.object.light_add(type='AREA',location=p);o=bpy.context.object;o.name=name;o.data.energy=power;o.data.shape='DISK';o.data.size=size;o.data.color=color;aim(o,(0,0,1.7))
def caption(label,x,z,size):
    data=bpy.data.curves.new(label,'FONT');data.body=label;data.size=size;data.align_x='CENTER';data.align_y='CENTER'
    o=bpy.data.objects.new(label,data);scene.collection.objects.link(o);o.location=(x,-.38,z);o.rotation_euler.x=math.pi/2;assign(o,label,mattext);return o
labels=[]
for i,x in enumerate(OX):
    preview=i; compose('slim' if i in (0,2) else 'wide',x,True)
    labels.append(caption(DESIGNS[i][0],x,2.34,.070))
    bpy.ops.mesh.primitive_cube_add(size=1,location=(x,0,-.067))
    o=bpy.context.object;o.dimensions=(.84,.62,.125);assign(o,'Stage / cubic base',stone,False)
for o in scene.objects:
    if 'grid_world_blocks' in o:
        for v in o.data.vertices:
            assert all(abs(a-round(a))<1e-5 for a in (v.co+Vector(o['voxel_pivot_px'])/16)*16)
box('Ground',(0,0,-.148),(200,200,.04),floor,b=0)
area('Soft main',(-1.7,-3.0,4.8),340,4,(1,.91,.79))
area('Eyes and ear bowl',(2.6,-3.5,2.25),170,3.5,(.84,.93,1))
area('Rim',(.4,2.3,4.1),400,3.4,(.86,.91,1))
scene.world.use_nodes=True
scene.world.node_tree.nodes['Background'].inputs[0].default_value=(.105,.125,.14,1)
scene.world.node_tree.nodes['Background'].inputs[1].default_value=.43
bpy.ops.object.camera_add(location=(.033,-8,2.35));cam=bpy.context.object;aim(cam,(0,0,1.80));cam.data.type='ORTHO';cam.data.ortho_scale=4.49;scene.camera=cam
scene.unit_settings.system='METRIC';scene.unit_settings.scale_length=1
scene.render.engine='CYCLES';scene.cycles.samples=36;scene.cycles.use_denoising=False
scene.render.resolution_x=1490;scene.render.resolution_y=490;scene.render.resolution_percentage=100;scene.render.image_settings.file_format='PNG'
scene['reference']='TartaricAcid/WineFoxModel, Taisho Maid Wine Fox: reference only; no geometry or texture imported.'
scene['scale']='1 Blender unit = 1 block; untouched game-baked player body; 1/16 block ear construction.'
scene.render.filepath=str(OUT/'fox-ear-closeup.png')
bpy.ops.wm.save_as_mainfile(filepath=str(OUT/'tier1-fox-ear-study.blend'))
bpy.ops.render.render(write_still=True)
for o in labels:o.location.z=.075
cam.location=(1.3,-8,2.58);aim(cam,(0,0,1.05));cam.data.ortho_scale=4.55
scene.render.resolution_x=1400;scene.render.resolution_y=790
scene.render.filepath=str(OUT/'fox-ear-full-body.png')
bpy.ops.render.render(write_still=True)
