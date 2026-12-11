"""Ten tier-one lineages. Unmodified vanilla body/UVs, optional voxel attachments.
blender -b --python build_tier_one_lineages.py -- OUTPUT_DIR beast
"""
from pathlib import Path
src=Path(__file__).with_name('build_vanilla_first_tiers.py')
exec(src.read_text().split("for i,m in enumerate(('wide','slim')):",1)[0])
old_branches=branches
PALETTES={
 'mortal':[(.23,.12,.082),(.56,.32,.095)],
 'animal':[(.26,.14,.094),(.61,.26,.18),(.104,.061,.054)],
 'plant':[(.21,.125,.048),(.17,.39,.08),(.45,.6,.16)],
 'fungal':[(.28,.10,.09),(.62,.225,.16),(.83,.64,.38)],
 'machine':[(.21,.24,.25),(.41,.23,.095),(.12,.63,.58)],
 'mythic':[(.26,.18,.40),(.58,.47,.67),(.50,.69,.83)],
 'spirit':[(.21,.44,.49),(.47,.74,.71),(.23,.26,.44)],
 'curse':[(.24,.026,.041),(.53,.075,.072),(.21,.11,.18)],
 'realm':[(.17,.30,.54),(.29,.52,.73),(.70,.74,.50)],
 'ink':[(.095,.14,.22),(.24,.33,.53),(.72,.70,.52)]
}
LABELS=['01  MORTAL','02  ANIMAL','03  PLANT','04  FUNGAL','05  MECHANICAL','06  MYTHIC','07  SPIRIT','08  CURSED','09  REALM','10  INKBORN']
KINDS=list(PALETTES)
active='mortal'; animal_style='lynx'
def path(q,coords,color):
    for xyz in coords:q[xyz]=color
def animal(x,slim,kind,m):
    # Presentation genotype is independent of wide/slim rig.
    if kind=='fox': rows=[(1,4),(1,4),(2,4),(3,4),(4,4)]
    else: rows=[(1,3),(1,3),(2,3),(2,2)]
    for sign in (-1,1):
        q={}
        for h,(a,b) in enumerate(rows):
            for v in range(a,b+1):
                u=v if sign>0 else -v-1
                q[u,0,29+h]=2 if h>=len(rows)-2 and v==b else (1 if v<b and h>0 else 0)
                if h<2:q[u,1,29+h]=0
        grid_asset(kind+' • pinna',x,q.items(),m)
    t={}
    # Root starts against the back of vanilla waist. Tail remains behind then curls sideways.
    centers=[(1,2,14),(1,3,14),(1,4,14),(2,4,14),(2,5,14),(3,5,14),(4,5,14),(4,5,15),(5,5,15),(5,5,16)]
    if kind!='fox':
        centers += [(5,5,17),(6,5,17),(7,5,17),(7,5,18)]
    if kind=='fox':
        centers += [(6,5,16),(7,5,16),(7,5,17),(8,5,17),(9,5,17),(9,5,18)]
    for n,(u,v,w) in enumerate(centers):
        c=2 if n >= len(centers)-2 else 0
        t[u,v,w]=c
        if kind=='fox' and 3<=n<=12:
            t[u,v,w-1]=0;t[u,v+1,w]=0;t[u,v+1,w-1]=0;t[u,v,w+1]=1 if n>=9 else 0
    grid_asset(kind+' • tail',x,t.items(),m)
def ears(x,slim):
    k=active
    m=[mat(k+' '+str(i),rgb) for i,rgb in enumerate(PALETTES[k])]
    q={}
    if k=='animal':animal(x,slim,animal_style,m);return
    if k=='plant':old_branches(x,slim);return
    if k=='mortal':return # The baseline deliberately has no biological sign.
    if k=='fungal':
        path(q,[(1,1,30),(1,1,31),(1,0,31)],2)
        path(q,[(u,v,32) for u in range(-1,4) for v in (0,1,2) if (u,v) not in ((-1,2),(3,0))],0)
        path(q,[(0,1,33),(1,1,33),(2,1,33),(1,0,33),(1,2,33)],1)
        path(q,[(0,0,32),(2,2,32),(1,1,34)],2)
    if k=='machine':
        p=5 if slim else 6
        path(q,[(p,0,23),(p+1,0,23),(p+2,0,23),(p+2,0,22),(p+1,-1,23),(p+1,1,23),(p+1,0,24)],0)
        path(q,[(p+2,-1,23),(p+2,1,23),(p+1,-1,22)],1)
        path(q,[(p+2,-1,22),(p+2,0,24)],2)
    if k=='mythic':
        path(q,[(0,0,29),(0,0,30),(0,0,31),(0,1,31),(0,1,32)],0)
        path(q,[(0,1,33),(0,2,33),(0,2,34)],1)
        path(q,[(0,2,35)],2)
        path(q,[(3,-3,26),(-4,-3,26)],1)
    if k=='spirit':
        path(q,[(4,1,22),(5,1,22),(6,1,23),(7,1,23),(8,1,24)],0)
        path(q,[(7,1,24),(8,1,25),(9,1,26)],1)
        path(q,[(7,1,26),(8,1,27),(10,1,28)],2)
    if k=='curse':
        # Upper layer only, below original eyes and away from the original mouth pixels.
        # No eye texture replacement, and not all cursed characters are vampires.
        path(q,[(3,-5,25),(4,-5,25),(-4,-5,25),(-5,-5,25)],0)
        path(q,[(4,-5,24),(-5,-5,24)],2)
        path(q,[(4,-4,26),(-5,-4,26)],1)
    if k=='realm':
        path(q,[(-3,2,30),(-3,2,31),(-3,2,32),(-2,2,32),(-1,2,32)],0)
        path(q,[(-3,2,33),(-2,2,33),(-1,2,33),(0,2,33),(1,2,33)],1)
        path(q,[(-2,2,34),(1,2,34),(2,2,33)],2)
    if k=='ink':
        p=5 if slim else 6
        path(q,[(p,-3,16),(p,-3,17),(p+1,-3,17),(p+1,-3,18),(p+2,-3,18)],0)
        path(q,[(p+2,-3,19),(p+1,-3,19),(p+1,-3,20)],1)
        path(q,[(p+2,-3,20),(p+1,-3,21)],2)
    grid_asset(k+' • stage one sign',x,q.items(),m)
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
def caption(label,x,z,size,color):
    d=bpy.data.curves.new(label,'FONT');d.body=label;d.align_x='CENTER';d.align_y='CENTER';d.size=size
    o=bpy.data.objects.new(label,d);scene.collection.objects.link(o);o.location=(x,-.42,z);o.rotation_euler.x=math.pi/2;assign(o,label,color)
def fill(gender):
    global active,animal_style
    row=[]
    for i,kind in enumerate(KINDS):
        active=kind;animal_style='cat' # not tied to body rig
        x=(i%5-2)*1.2
        z=2.4 if i<5 else 0
        before=set(scene.objects)
        compose(gender,x,True)
        for o in set(scene.objects)-before:
            o.location.z+=z;row.append(o)
        o=box('Voxel display stage',(x,.025,z-.0625),(.875,.75,.125),stone,b=0)
        row.append(o)
    return row
wide=fill('wide');slim=fill('slim')
all_ears=[o for o in scene.objects if 'grid_world_blocks' in o]
assert [len([o for o in row if 'vanilla_part' in o]) for row in [wide,slim]]==[120,120]
assert all(all(abs(a-round(a))<1e-5 for a in (v.co-Vector((o['grid_local_origin_x'],0,0)))*16) for o in all_ears for v in o.data.vertices)
for i,label in enumerate(LABELS):
    caption(label,(i%5-2)*1.2,2.4-.11 if i<5 else -.11,.099,mattext)
def area(n,p,w,s,c):
    bpy.ops.object.light_add(type='AREA',location=p);o=bpy.context.object;o.name=n;o.data.energy=w;o.data.shape='DISK';o.data.size=s;o.data.color=c;aim(o,(0,0,2))
area('Window key',(-3,-5,7),480,5,(1,.91,.80))
area('Cool face',(3,-5,3),340,5,(.82,.93,1))
area('Rim',(0,4,5),530,4,(.71,.87,1))
scene.world.use_nodes=True; bg=scene.world.node_tree.nodes.get('Background'); bg.inputs[0].default_value=(.125,.160,.18,1);bg.inputs[1].default_value=.32
bpy.ops.object.camera_add(location=(1.3,-12,3.1));cam=bpy.context.object;aim(cam,(0,0,2.20));cam.data.type='ORTHO';cam.data.ortho_scale=6.94;scene.camera=cam
scene.unit_settings.system='METRIC';scene.unit_settings.scale_length=1
scene.render.engine='CYCLES';scene.cycles.samples=24;scene.cycles.use_denoising=False
scene.render.resolution_x=1550;scene.render.resolution_y=1140;scene.render.resolution_percentage=100
scene['policy']='Ten lineages, not ten species. The animal example has a catlike tail; no fixed animal or gender lock. Full vanilla skin and set of six original body parts, plus six outer layer parts.'
def visible_set(rows):
    for row,state in rows:
        for o in row:o.hide_render=not state;o.hide_set(not state)
visible_set(((wide,True),(slim,False)))
bpy.ops.wm.save_as_mainfile(filepath=str(OUT/'tier-one-ten-lineages.blend'))
for gender,primary,other in [('wide',wide,slim),('slim',slim,wide)]:
    visible_set(((primary,True),(other,False)))
    scene.render.filepath=str(OUT/(gender+'-lineages.png'));bpy.ops.render.render(write_still=True)
