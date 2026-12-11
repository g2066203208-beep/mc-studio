"""Original gray-wolf humanoid add-ons using Minecraft's baked 1.21.1 player models, not recreated skins."""
from pathlib import Path
import hashlib
src=Path(__file__).with_name('build_vanilla_first_tiers.py')
exec(src.read_text().split("for i,m in enumerate(('wide','slim')):",1)[0])
palettes=[
    ('Juniper ash',[(.106,.119,.138),(.035,.044,.06),(.57,.53,.455),(.34,.24,.205),(.26,.285,.30)]),
    ('Winter slate',[(.216,.25,.29),(.064,.081,.11),(.63,.655,.63),(.48,.36,.34),(.355,.385,.42)]),
]
def stable_style(uuid):
    return int.from_bytes(hashlib.blake2s((str(uuid)+':graywolf').encode(),digest_size=4).digest(),'big')%len(palettes)
style=0
def ears(x,slim):
    pname,values=palettes[style]
    mats=[mat(pname+' / '+n,c) for c,n in zip(values,('guard fur','charcoal tips','pale throat and tail','inner ear','ridge'))]
    for side in (-1,1):
        ix=lambda i:i if side>0 else -i-1
        # Wolf ears are high on the crown, broad at root, neither cat-round nor fox-tall.
        pinna={}
        for h,(a,b) in enumerate(((1,3),(1,4),(2,4),(2,3),(3,3))):
            for u in range(a,b+1):
                pinna[ix(u),0,29+h]=1 if h==4 or u==b and h>=2 else (3 if h>=1 and u>a else 4)
                if h<3:pinna[ix(u),1,29+h]=0
        pinna[ix(2),-1,30]=2
        grid_asset('WOLF • '+('right' if side>0 else 'left')+' erect ear',x,pinna.items(),mats)
        # Two short fang accents below the original mouth. Keep original face pixels untouched.
        # Cheek ruff lives behind the face plane and only extends past the edge of the jaw.
        cheek={(ix(4),1,24):0,(ix(4),1,25):4,(ix(4),2,25):0,
               (ix(4),2,26):0,(ix(5),2,25):2,(ix(4),2,24):2}
        grid_asset('WOLF • cheek fur tuft',x,cheek.items(),mats)
        # No geometry replaces skin or stretches the hands. End pieces are tiny and optional.
        k=5 if slim else 6
        nail={(ix(k),-2,11):1,(ix(k+1),-2,11):0,(ix(k+1),-2,10):1,
              (ix(k+2),-2,11):1}
        grid_asset('WOLF • hand claw tips',x,nail.items(),mats)
    # Connected, layered brush. Root is on the original pelvis, width swells then tapers; thick wolf silhouette.
    sections=[
        (2,[(0,14),(1,14),(0,15),(1,15)]),
        (3,[(-1,13),(0,13),(1,13),(-1,14),(0,14),(1,14),(0,15),(1,15)]),
        (4,[(-1,12),(0,12),(1,12),(-1,13),(0,13),(1,13),(2,13),(0,14),(1,14),(2,14)]),
        (5,[(0,11),(1,11),(2,11),(0,12),(1,12),(2,12),(3,12),(0,13),(1,13),(2,13),(3,13),(1,14),(2,14)]),
        (6,[(1,10),(2,10),(3,10),(1,11),(2,11),(3,11),(4,11),(1,12),(2,12),(3,12),(4,12),(2,13),(3,13)]),
        (7,[(2,9),(3,9),(4,9),(2,10),(3,10),(4,10),(2,11),(3,11),(4,11),(3,12)]),
        (8,[(3,8),(4,8),(3,9),(4,9),(5,9),(3,10),(4,10)]),
        (9,[(4,8),(4,9),(5,9)]),(10,[(4,8)])]
    brush={}
    for yd,row in sections:
        low=min(z for u,z in row);high=max(z for u,z in row)
        for u,z in row:
            brush[u,yd,z]=1 if yd>=9 else (2 if z==low and yd>=4 else (4 if z==high else 0))
    grid_asset('WOLF • articulated tail mesh',x,brush.items(),mats)
    o=made[-1]
    o['pelvis_anchor_blocks']=(x+.5/16,2/16,14.5/16)
    o['rig_note']='Tail is a separate editable mesh; no motion is claimed in this still preview.'
    mantle={}
    for side in (-1,1):
        for xx,yy,zz,c in [(2,2,23,0),(3,2,23,0),(4,2,23,4),(3,2,22,2),
                           (4,2,22,0),(5,2,22,4),(5,2,23,1),(6,2,22,1),(4,1,23,2)]:
            mantle[(xx if side>0 else -xx-1,yy,zz)]=c
    grid_asset('WOLF • small shoulder mantle',x,mantle.items(),mats)
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
def area(name,p,power,size,color):
    bpy.ops.object.light_add(type='AREA',location=p)
    o=bpy.context.object;o.name=name;o.data.energy=power;o.data.shape='DISK';o.data.size=size;o.data.color=color;aim(o,(0,0,1))
display=[]
for n,(kind,x) in enumerate((('wide',-.57),('slim',.57))):
    style=n;compose(kind,x,True);display.append(x)
    box(kind+' stand',(x,0,-.069),(.84,1.16,.13),stone,b=0)
box('Backdrop',(0,0,-.15),(200,200,.04),floor,b=0)
area('Front silver',(-2.7,-4,4.1),305,3.8,(.93,.95,1))
area('Warm face',(2.1,-3.9,2.75),170,4,(1,.84,.76))
area('Tail light',(2.9,3.8,4.25),410,3.7,(.80,.91,1))
area('Lichen back',(-3,3.2,3.5),220,3,(.67,1,.84))
scene.world.use_nodes=True
w=scene.world.node_tree.nodes.get('Background');w.inputs[0].default_value=(.09,.128,.15,1);w.inputs[1].default_value=.43
bpy.ops.object.camera_add(location=(1.53,-7.5,2.72));cam=bpy.context.object;aim(cam,(0,.12,1.045));cam.data.type='ORTHO';cam.data.ortho_scale=2.9;scene.camera=cam
scene.unit_settings.system='METRIC';scene.unit_settings.scale_length=1
scene.render.engine='CYCLES';scene.cycles.samples=28;scene.cycles.use_denoising=False
scene.render.resolution_x=1040;scene.render.resolution_y=900;scene.render.resolution_percentage=100;scene.render.image_settings.file_format='PNG'
roots=[c for c in scene.collection.children if c.name.startswith(('Steve /','Alex /'))]
assert len(roots)==2 and all(sum('vanilla_part' in o for o in c.objects)==12 for c in roots)
for o in scene.objects:
    if 'grid_world_blocks' in o:
        origin=Vector((o['grid_local_origin_x'],0,0))
        assert o['grid_world_blocks']==1/16 and all(all(abs(vv-round(vv))<1e-5 for vv in (v.co-origin)*16) for v in o.data.vertices)
scene['model_summary']='Gray wolf lineage, 2 demonstration fits. Underlying vanilla 1.21.1 body and packed 64x64 textures untouched.'
scene.render.filepath=str(OUT/'gray-wolf-front.png')
bpy.ops.wm.save_as_mainfile(filepath=str(OUT/'gray-wolf-vanilla-voxel.blend'))
bpy.ops.render.render(write_still=True)
cam.location=(3.2,6.5,2.55);aim(cam,(0,.17,.99))
scene.render.filepath=str(OUT/'gray-wolf-rear.png')
bpy.ops.render.render(write_still=True)
