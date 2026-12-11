"""Curated modular tier-one variants, independent of skin; all attachment units are 1/16-block cubes."""
from pathlib import Path
from hashlib import blake2b
import random
script=Path(__file__).with_name('build_vanilla_first_tiers.py')
exec(script.read_text().split("for i,m in enumerate(('wide','slim')):",1)[0])
EAR_NAMES=['CEDAR TUFT','ROUND BRUSH','SLANT TIP','MOSS POINT']
PLANT_NAMES=['BROADLEAF','VINE CURL','AMBER SHOOT','SHADE SPROUT']
def recipe_seed(player_id,kind):
    return int.from_bytes(blake2b((str(player_id)+'::'+kind+'::t1').encode(),digest_size=8).digest(),'little')
def recipe(player_id,kind):
    rng=random.Random(recipe_seed(player_id,kind))
    return rng.randrange(4),rng.randrange(3),rng.choice((-1,1))
preview=0
names=EAR_NAMES if MODE=='beast' else PLANT_NAMES
barks=[(.19,.102,.055),(.252,.134,.081),(.104,.082,.054)]
greens=[(.142,.31,.068),(.122,.365,.134),(.26,.34,.086),(.145,.35,.24)]
tips=[(.405,.53,.15),(.33,.61,.24),(.56,.392,.094),(.33,.52,.26)]
outer=[
  [(-1,0,0),(0,0,0),(1,0,0),(-1,1,0),(0,1,0),(1,1,0),(0,0,1),(1,0,1),(0,1,1),(1,1,1),(1,0,2)],
  [(-1,0,0),(0,0,0),(1,0,0),(-1,1,0),(0,1,0),(1,1,0),(-1,0,1),(0,0,1),(1,0,1),(0,1,1),(0,0,2),(0,1,2)],
  [(0,0,0),(1,0,0),(0,1,0),(1,1,0),(0,0,1),(1,0,1),(1,1,1),(1,0,2),(2,0,2),(2,1,2)],
  [(-1,0,0),(0,0,0),(1,0,0),(-1,1,0),(0,1,0),(0,0,1),(1,0,1),(1,1,1),(1,0,2)],
]
def ears(x,slim):
    typ,palat,m=preview,preview%3,(-1 if preview%2 else 1)
    coat=mat('Ear coat '+str(palat),barks[palat]);shadow=mat('Ear shaded edge '+str(palat),tuple(p*.68 for p in barks[palat]))
    inside=mat('Ear warm inset '+str(typ),(.48+typ*.028,.23+typ*.008,.13+typ*.014))
    for side in (-1,1):
        coords={}
        for u,y,z in outer[typ]:
            xx=2+u if side>0 else -3-u
            coords[(xx,y-1,z+30)]=1 if y==1 else 0
        nose=m if side>0 else -m
        # One inset is large enough to read; base silhouette has 2+ coherent cubes, not isolated horns.
        for dx,z in [(0,30),(1 if typ in (0,2) else 0,31)]:
            xx=2+dx if side>0 else -3-dx
            if (xx,-1,z) in coords:coords[(xx,-1,z)]=2
        if side==nose and typ==2:coords[(4 if side>0 else -5,0,31)]=1
        grid_asset('variation '+names[typ]+' ear',x,coords.items(),[coat,shadow,inside])
def branches(x,slim):
    typ=preview;palat=preview%3;sign=-1 if preview%2 else 1
    bark=mat('Original block stems '+str(palat),barks[palat])
    mature=mat('Growth palette '+str(typ),greens[typ])
    leafTip=mat('Tip palette '+str(typ),tips[typ])
    maps=[
      # broad woody caps, with green core and irregular light edge
      {(0,0,30):0,(0,0,31):0,(0,0,32):1,(-1,0,32):1,(-2,0,33):2,(-2,0,32):1,(0,1,32):1,(1,0,32):1,(2,0,33):2,(2,0,32):1,(0,0,33):1},
      # inclined clinging stem with a hanging return
      {(0,0,30):0,(0,0,31):1,(1,0,31):1,(1,1,31):1,(1,1,32):2,(2,1,32):1,(3,1,32):2,(3,1,31):1,(3,1,30):1,(-1,0,31):1,(-1,-1,32):2,(-1,-1,31):1},
      # woody autumn shoot with buds rather than duplicate leaves
      {(1,0,30):0,(1,0,31):0,(1,0,32):0,(0,0,32):1,(-1,0,32):2,(2,0,32):0,(2,0,33):2,(1,-1,32):2,(1,0,33):1},
      # shaded two-layer small asymmetric canopy
      {(0,0,30):0,(0,0,31):0,(0,0,32):1,(0,1,32):1,(1,0,32):1,(2,0,32):2,(1,-1,32):1,(0,-1,32):2,(-1,0,33):2,(-1,0,32):1,(-1,1,32):1}
    ]
    crown={(u*sign,y,z):c for (u,y,z),c in maps[typ].items()}
    grid_asset('variation '+names[typ]+' crown',x,crown.items(),[bark,mature,leafTip])
    j=6 if not slim else 5
    vines={
      (sign*j,0,22):0,(sign*j,0,23):1,(sign*(j+1),0,23):1,
      (sign*(j+1),0,24):2,(sign*(j+2),0,24):1,
      (-sign*j,-2,18):1,(-sign*(j-1),-3,17):1,(-sign*(j-1),-3,18):2,
      (-sign*(j-2),-3,19):1}
    if typ in (1,3):
        vines[(-sign*j,-2,17)]=1;vines[(-sign*(j+1),-2,18)]=2
    grid_asset('variation '+names[typ]+' branch and ivy',x,vines.items(),[bark,mature,leafTip])
for i,x in enumerate((-1.96,-.65,.65,1.96)):
    preview=i;compose('wide' if i in (0,3) else 'slim',x,True)
    bpy.ops.mesh.primitive_cylinder_add(vertices=76,radius=.44,depth=.038,location=(x,0,-.024))
    assign(bpy.context.object,'One unit display stand',stone)
box('Gallery floor',(0,0,-.081),(200,200,.07),floor)
def caption(label,x,z,size,m):
    data=bpy.data.curves.new(label,'FONT');data.body=label;data.size=size;data.align_x='CENTER';data.align_y='CENTER'
    o=bpy.data.objects.new(label,data);scene.collection.objects.link(o);o.location=(x,-.32,z);o.rotation_euler.x=math.pi/2;assign(o,label,m)
caption('TIER I / CURATED VOXEL VARIATIONS',0,2.285,.103,mattext)
for i,x in enumerate((-1.96,-.65,.65,1.96)):caption(names[i],x,.045,.076,mattext)
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
def area(name,p,power,size,color):
    bpy.ops.object.light_add(type='AREA',location=p);o=bpy.context.object;o.name=name;o.data.energy=power;o.data.shape='DISK';o.data.size=size;o.data.color=color;aim(o,(0,0,1))
area('Warm silhouette',(-2.7,-3.9,4.4),370,4.2,(1,.90,.76))
area('Soft face fill',(2.5,-4.0,3.1),235,4,(.80,.92,1))
area('Pine rim',(.2,2.7,3.6),295,3.4,(.62,1,.79))
scene.world.use_nodes=True;scene.world.node_tree.nodes['Background'].inputs[0].default_value=(.070,.094,.101,1);scene.world.node_tree.nodes['Background'].inputs[1].default_value=.44
bpy.ops.object.camera_add(location=(.025,-8,2.14));cam=bpy.context.object;aim(cam,(0,0,1.07));cam.data.type='ORTHO';cam.data.ortho_scale=5.34;scene.camera=cam
scene.unit_settings.system='METRIC';scene.unit_settings.scale_length=1
scene.render.engine='CYCLES';scene.cycles.samples=34;scene.cycles.use_denoising=False
scene.render.resolution_x=1440;scene.render.resolution_y=900;scene.render.resolution_percentage=100;scene.render.image_settings.file_format='PNG'
scene['variant_policy']='Stable recipe and variant palette selected independently of original skin by seeded hash; lab gallery forces diverse examples for review.'
for o in scene.objects:
    if 'grid_world_blocks' in o:
        assert all(all(abs(a-round(a))<1e-5 for a in (v.co-Vector((o['grid_local_origin_x'],0,0)))*16) for v in o.data.vertices)
assert recipe('player-uuid-01',MODE)==recipe('player-uuid-01',MODE)
assert len({recipe(f'variant-{i}',MODE)[0] for i in range(48)})==4
scene.render.filepath=str(OUT/(MODE+'-variation-gallery.png'));bpy.ops.wm.save_as_mainfile(filepath=str(OUT/(MODE+'-variation-gallery.blend')))
bpy.ops.render.render(write_still=True)
