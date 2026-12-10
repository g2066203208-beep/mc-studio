import bpy, math, os
from mathutils import Matrix, Vector
from pathlib import Path

out=Path(__file__).resolve().parent
base=out.parent/'aquatic-orchestra-elegant'/'Aquatic-Orchestra-18.blend'
bpy.ops.wm.open_mainfile(filepath=str(base))
source=bpy.context.scene
scene=bpy.data.scenes.new('Guitar · Physical Ocean Rails')
bpy.context.window.scene=scene
def coll(name):
    c=bpy.data.collections.new(name);scene.collection.children.link(c);return c
player=coll('01 · Steve / Original approved instrument and skin')
tracks=coll('02 · Five physical 3D rails')
notation=coll('03 · Notes and mouse catch visualization')
ocean=coll('04 · Sea mist, stages and low-contrast foam')
setrig=coll('05 · Cameras and lighting')
library=coll('06 · Optional approved wood guitar and bass')
library.hide_render=True;library.hide_viewport=True
def clone(src, dest, shift, name=None):
    o=src.copy()
    if src.data:o.data=src.data.copy()
    dest.objects.link(o); o.parent=None; m=src.matrix_world.copy(); m.translation+=Vector(shift); o.matrix_world=m
    if name:o.name=name
    return o

def approved_actor(name,x,into,skip=()):
    c=bpy.data.collections[name]; root=next(o for o in c.objects if o.type=='EMPTY')
    for o in c.objects:
        if o.type=='MESH' and not any(o.name.startswith(t) for t in skip):
            clone(o,into,(x-root.location.x,0,0),f'{name} / {o.name}')

# Reuse Steve's original bass holding pose and the approved electric guitar.
# Both are exactly original geometry/materials, translated into a centered stage.
approved_actor('深海贝斯',-25,player,('bass',))
elec=bpy.data.collections['礁脊电吉他']
clone(next(o for o in elec.objects if o.name=='electric'),player,(290,0,0),'Steve / approved Reef-ridge Electric Guitar')
approved_actor('漂木民谣吉他',-25,library)
approved_actor('深海贝斯',-25,library)

for s in list(bpy.data.scenes):
    if s!=scene: bpy.data.scenes.remove(s)

def rgba(h):
    def lin(v):return v/12.92 if v<=0.04045 else ((v+.055)/1.055)**2.4
    return (*(lin(int(h[i:i+2],16)/255) for i in (0,2,4)),1)

def mat(n,h,metal=0.,rough=.4,emit=0.):
    m=bpy.data.materials.new(n); m.diffuse_color=rgba(h);m.use_nodes=True
    p=m.node_tree.nodes.get('Principled BSDF')
    p.inputs['Base Color'].default_value=rgba(h)
    p.inputs['Metallic'].default_value=metal
    p.inputs['Roughness'].default_value=rough
    p.inputs['Emission Color'].default_value=rgba(h)
    p.inputs['Emission Strength'].default_value=emit
    return m
def setmat(o,m):o.data.materials.clear();o.data.materials.append(m)
def mv(o,to):
    for c in list(o.users_collection):c.objects.unlink(o)
    to.objects.link(o)
def face(n,verts,faces,material,to):
    m=bpy.data.meshes.new(n);m.from_pydata(verts,[],faces);m.update()
    o=bpy.data.objects.new(n,m);to.objects.link(o);setmat(o,material);return o
def line(n,points,r,m,to):
    c=bpy.data.curves.new(n,'CURVE');c.dimensions='3D';c.resolution_u=1;c.bevel_depth=r;c.bevel_resolution=3
    s=c.splines.new('POLY');s.points.add(len(points)-1)
    for p,xyz in zip(s.points,points):p.co=(*xyz,1)
    o=bpy.data.objects.new(n,c);to.objects.link(o);setmat(o,m);return o
def uv(n,p,r,m,to,scale=(1,1,1)):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=20,ring_count=12,radius=r,location=p)
    o=bpy.context.object;o.name=n;mv(o,to);setmat(o,m);o.scale=scale
    for f in o.data.polygons:f.use_smooth=True
    return o
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
def camera(n,p,target,width):
    c=bpy.data.cameras.new(n);c.type='ORTHO';c.ortho_scale=width;c.clip_end=400
    o=bpy.data.objects.new(n,c);setrig.objects.link(o);o.location=p;aim(o,target);return o
def light(n,p,target,power,size,h):
    d=bpy.data.lights.new(n,'AREA');d.energy=power;d.shape='DISK';d.size=size;d.color=rgba(h)[:3]
    o=bpy.data.objects.new(n,d);setrig.objects.link(o);o.location=p;aim(o,target)

# Ocean is a single material on a physical backdrop. Its low-amplitude
# foam crest noise is intentionally visible only around the framing edges.
water=bpy.data.materials.new('Deep azurite seawater / fading foam');water.use_nodes=True
nt=water.node_tree;nt.nodes.clear();n=nt.nodes; L=nt.links
def mth(op,a,b=0):
    q=n.new('ShaderNodeMath');q.operation=op
    for i,v in enumerate((a,b)):
        if isinstance(v,(int,float)):q.inputs[i].default_value=v
        else:L.new(v,q.inputs[i])
    return q.outputs[0]
coords=n.new('ShaderNodeTexCoord'); generated=coords.outputs['Generated']
sep=n.new('ShaderNodeSeparateXYZ');L.new(generated,sep.inputs[0])
x=sep.outputs['X']; z=sep.outputs['Z']
grad=n.new('ShaderNodeValToRGB');L.new(z,grad.inputs[0]);ram=grad.color_ramp
ram.elements[0].position=0.05;ram.elements[0].color=rgba('0A202B')
ram.elements[1].position=0.95;ram.elements[1].color=rgba('326979')
ram.elements.new(.48).color=rgba('164252')
noise=n.new('ShaderNodeTexNoise');L.new(generated,noise.inputs[0]);noise.inputs['Scale'].default_value=9.
noise.inputs['Detail'].default_value=2.5; noise.inputs['Roughness'].default_value=.7
vor=n.new('ShaderNodeTexVoronoi');vor.feature='DISTANCE_TO_EDGE';L.new(generated,vor.inputs[0]);vor.inputs['Scale'].default_value=17
edges=mth('MINIMUM',mth('MINIMUM',x,mth('SUBTRACT',1,x)),mth('MINIMUM',z,mth('SUBTRACT',1,z)))
rim=mth('MAXIMUM',0,mth('SUBTRACT',.24,edges))
w=mth('MAXIMUM',0,mth('SUBTRACT',.096,vor.outputs['Distance']))
mix=n.new('ShaderNodeMixRGB');mix.blend_type='MIX'
L.new(mth('MINIMUM',.28,mth('MULTIPLY',23,mth('MULTIPLY',w,mth('MULTIPLY',rim,noise.outputs['Fac'])))),mix.inputs[0]);L.new(grad.outputs[0],mix.inputs[1]);mix.inputs[2].default_value=rgba('609C9B')
e=n.new('ShaderNodeEmission');L.new(mix.outputs[0],e.inputs[0])
outnode=n.new('ShaderNodeOutputMaterial');L.new(e.outputs[0],outnode.inputs[0])
face('Room-sized background plane · procedural ocean-vignette',[(-88,37,-40),(88,37,-40),(88,37,86),(-88,37,86)],[(0,1,2,3)],water,ocean)

tile=mat('Slate · submerged ledge','123646',.22,.66,.04)
tiletrim=mat('Muted ledge edge','205165',.15,.56,.07)
def box(n,p,d,m,to):
    bpy.ops.mesh.primitive_cube_add(size=1,location=p);o=bpy.context.object
    o.name=n;mv(o,to);o.scale=d;setmat(o,m);return o
# A small dark rocky ledge gives Steve a real reference elevation without
# making the rails look like they are pasted onto a wall.
box('Submerged dark stone ledge',(-25,0,-1.4),(18,14,2.8),tile,ocean)
box('Ledge cut seam',(-25,-6.8,-1.2),(18,.42,.42),tiletrim,ocean)
for i,(x,y,z,sz) in enumerate([(-36,2,1.4,(5,5,4)),(-36.4,7,1.2,(3.4,4,3)),(-12,6,.7,(4,6,1.4)),(31,9,-.7,(10,7,2)),(38,13,1,(5,7,4))]):
    bpy.context.scene
    box(f'Deep sea horizon rock {i}',(x,y,z),sz,tile,ocean)

colors=['95CEC1','ACCBCD','A7B7D4','E3BC89','D29D9C']
def path(t,lane):
    # x direction is real world x. Y runs a 5.8 pixel arc and Z dips
    # near midspan; increasing x is the right-hand spawn region.
    z0=9.1+lane*3.98
    return Vector((-5+40*t,-6.0+5.8*math.sin(math.pi*t)+.29*lane,z0+1.45*math.sin(math.pi*t)+.38*t))
railDark=mat('Rail structure • oxidized dark nickel','285361',.52,.5,.07)
for j,h in enumerate(colors):
    rail=mat(f'Tinted bronze rail cap {j+1}',h,.37,.38,.35)
    p=[path(i/100,j) for i in range(101)]
    line(f'Rail {j+1} · load-bearing tube',p,.26,railDark,tracks)
    line(f'Rail {j+1} · reflected wire lip',[(a,b-.24,c+.064) for a,b,c in p],.071,rail,tracks)
    for t in (0,1):
        loc=path(t,j);uv(f'Rail {j+1} · end fitting',loc,.44,rail,tracks,(1.05,1.05,1.08))
    # Faint guides remain readable in the side camera, without clutter in front.
    line(f'Rail {j+1} · depth tether',[(35.45,p[-1].y,p[-1].z),(35.7,p[-1].y+1.5,p[-1].z-.08),(35.7,3.3,p[-1].z-.08)],.102,railDark,tracks)
spine=mat('Guitar resonance anchor','4C7D80',.45,.4,.18)
line('Lightly visible right rail bracket',[(35.7,3.3,9.4),(35.7,3.3,25.6)],.18,spine,tracks)

def disc(n,p,r,m,to,depth=.42):
    # Notes are shaded, thick, diegetic 3D faceplates, not sprites.
    bpy.ops.mesh.primitive_cylinder_add(vertices=12,radius=r,depth=depth,location=p,rotation=(math.pi/2,0,0))
    o=bpy.context.object;o.name=n;mv(o,to);setmat(o,m)
    b=o.modifiers.new('Rounded bronze edge','BEVEL');b.width=.11;b.segments=3
    return o
def animate(o,lane,t,offset):
    for fr,u in [(1,min(.98,t+.38)),(49,t),(96,max(.012,t-.38))]:
        o.location=path(u,lane)+Vector(offset);o.keyframe_insert('location',frame=fr)
    if o.animation_data and o.animation_data.action:
        for fc in o.animation_data.action.fcurves:
            for p in fc.keyframe_points:p.interpolation='LINEAR'
fishbone=mat('Warm painted note marks','143448',.2,.5,.12)
# One relevant note on most tracks; quiet screen space between incoming cues.
for j,t in enumerate([.72,.36,.54,.18,.83]):
    color=mat(f'Note {j+1} pearl enamel',colors[j],.2,.42,.56)
    p=path(t,j)+Vector((0,-.48,0))
    note=disc(f'Note {j+1} / right-to-left keys',p,.79,color,notation,.76);animate(note,j,t,(0,-.48,0))
    for k in range(1+(j%3==0)):
        d=disc(f'Note {j+1} inset pip',p+Vector(((k-.5)*.38 if j%3==0 else 0,-.455,0)),.124,fishbone,notation,.095)
        animate(d,j,t,((k-.5)*.38 if j%3==0 else 0,-.935,0))
# The catching reticle is a physical object in this demo. Its keyframes merely
# illustrate a pointer gesture; Blender does not implement the game controls.
active=mat('Catch pointer / cream','F6EACA',.1,.49,1.)
shell=path(.18,3)+Vector((0,-1.08,0))
ring=line('Mouse catch · open 3D reticle',[(shell.x+1.18*math.cos(q),shell.y,shell.z+1.18*math.sin(q)) for q in [math.radians(55+i*5) for i in range(62)]],.087,active,notation)
for sx,sz in ((1,0),(-1,0),(0,1),(0,-1)):
    line('Pointer scale tick',[(shell.x+sx*1.35,shell.y,shell.z+sz*1.35),(shell.x+sx*1.66,shell.y,shell.z+sz*1.66)],.068,active,notation)
# A handful of softly lit bubbles in depth, none behind a note.
fizz=mat('Barely lit water bubbles','2C5F69',.22,.4,.08)
for i,(x,y,z,r) in enumerate([(-35,13,28,.34),(-33,18,34,.27),(-36,17,21,.31),(32,17,32,.3),(34,16,35,.22),(31,8,32.7,.22),(37,15,30,.39),(-37,15,14,.25)]):
    uv(f'Quiet bubbles {i}',(x,y,z),r,fizz,ocean)

front=camera('A · natural front',(-1,-107,29.5),(0,0,17.5),82)
side=camera('B · rail depth and curved profile',(55,-74,27),(0,0,17.3),82)
light('Soft cream key',(-27,-42,50),(-13,-1,16),43800,44,'FFF0D8')
light('Cool shallow-water fill',(37,-28,29),(7,-2,18),20600,46,'7DD1ED')
light('Broad backlight',(-4,17,49),(-4,0,16),38700,44,'49C4D6')
world=bpy.data.worlds.new('Dark aquatic fill');scene.world=world;world.use_nodes=True
world.node_tree.nodes.get('Background').inputs[0].default_value=rgba('215160')
world.node_tree.nodes.get('Background').inputs[1].default_value=.42
scene.render.engine='BLENDER_EEVEE_NEXT'
scene.eevee.taa_render_samples=24
scene.render.resolution_x=1280;scene.render.resolution_y=720;scene.render.resolution_percentage=100
scene.render.image_settings.file_format='PNG'
scene.render.film_transparent=False
scene.view_settings.view_transform='AgX'
scene.render.fps=30; scene.frame_end=96
scene.frame_set(49);scene.camera=front
scene['prototype']='Right click starts in proposed game controls; then move cursor to catch right-to-left notes without more clicks or keys. Blender staging only.'
scene['rail_geometry']='Five physical curves with world depth, not a 2D HUD.'
scene['original_instrument']='Aquatic-Orchestra-18 approved Reef-ridge Electric Guitar, original Steve skin and held bass pose; optional original wood guitar and bass disabled in preview.'
for ws in bpy.data.workspaces:
    for screen in ws.screens:
        for area in screen.areas:
            if area.type=='VIEW_3D':
                area.spaces.active.region_3d.view_perspective='CAMERA'
scene.render.filepath=str(out/'Guitar-Front.png')
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Aquatic-Guitar-Rails.blend'),compress=True)
bpy.ops.render.render(write_still=True)
scene.camera=side;scene.render.filepath=str(out/'Guitar-Side.png')
bpy.ops.render.render(write_still=True)
