import bpy, math
from mathutils import Vector, Matrix
from pathlib import Path
out=Path(__file__).resolve().parent
s=bpy.context.scene
s.name='Guitar · Directly Ahead / Player Eye'
def transform_coll(name,m):
    c=bpy.data.collections[name];d=m.to_translation()
    for o in c.objects:
        w=o.matrix_world.copy();o.matrix_world=m@w
        if o.animation_data and o.animation_data.action:
            for fc in o.animation_data.action.fcurves:
                if fc.data_path!='location':continue
                i=fc.array_index
                for kp in fc.keyframe_points:
                    kp.co.y=kp.co.y*m[i][i]+d[i]
                    kp.handle_left.y=kp.handle_left.y*m[i][i]+d[i]
                    kp.handle_right.y=kp.handle_right.y*m[i][i]+d[i]

# Position the chart in the real forward cone, not at the side of the hero.
m=Matrix.Translation((-12.55,-35.0,9.45))@Matrix.Diagonal((-.83,-.43,.83,1))
transform_coll('02 · Five physical 3D rails',m)
transform_coll('03 · Notes and mouse catch visualization',m)
pc=bpy.data.collections['01 · Steve / Original approved instrument and skin']
pc.hide_render=True;pc.hide_viewport=True
ocean=bpy.data.collections['04 · Sea mist, stages and low-contrast foam']
for o in ocean.objects:
    if o.name.startswith('Room-sized background plane'):
        o.location+=Vector((-25,-125,0))
    else:
        o.location+=Vector((-24,-53,7))
        if o.name.startswith('Ledge') or o.name.startswith('Submerged'):
            o.hide_render=True
d=bpy.data.cameras.new('Player Eye · centered normal view')
d.type='PERSP';d.lens=27.;d.sensor_width=36.;d.clip_end=480
camera=bpy.data.objects.new('Player Eye · centered normal view',d)
rig=bpy.data.collections['05 · Cameras and lighting'];rig.objects.link(camera)
camera.location=(-25.,-1.8,28.95)
camera.rotation_euler=(Vector((-25.,-33.,23.7))-camera.location).to_track_quat('-Z','Y').to_euler()
s.camera=camera

# Show only the approved held guitar at the bottom of the first-person frame.
# Clip it naturally instead of adding a UI plate or another actor.
orig=next(o for o in pc.objects if o.name=='Steve / approved Reef-ridge Electric Guitar')
g=orig.copy();g.data=orig.data.copy();g.name='First-person held fragment · original guitar'
s.collection.objects.link(g)
g.hide_render=True;g.hide_viewport=True
corners=[orig.matrix_world@Vector(q) for q in orig.bound_box]; center=sum(corners,Vector())/len(corners)
rot=Matrix.Rotation(-.34,4,'Y')
g.matrix_world=Matrix.Translation((-16.1,-14.7,17.0))@rot@Matrix.Translation(-center)@orig.matrix_world

for name in ('Soft cream key','Cool shallow-water fill','Broad backlight'):
    o=bpy.data.objects[name];o.location+=Vector((-25.,-29.,0.))
s.render.engine='CYCLES';s.cycles.device='CPU';s.cycles.samples=40;s.cycles.use_denoising=False
s.cycles.max_bounces=3;s.render.resolution_percentage=100
s['first_person_position']='Camera at Steve eye height, pointed directly into forward cone; no sideways look. Layout only; controls not implemented.'
# A tiny synchronized tide keeps the catch plane stable. The ocean foam
# scrolls slowly on the backdrop separately, so motion never hides the notes.
tide=bpy.data.objects.new('Ocean-surface tide · tiny drift',None)
s.collection.objects.link(tide);tide.empty_display_size=.35
for name in ('02 · Five physical 3D rails','03 · Notes and mouse catch visualization'):
    for o in bpy.data.collections[name].objects:o.parent=tide
for f in range(1,98,4):
    phase=(f-49)*math.pi/36
    tide.location.y=math.sin(phase)*.08
    tide.location.z=math.sin(phase)*.14
    tide.keyframe_insert('location',frame=f)
water=bpy.data.materials['Deep azurite seawater / fading foam'].node_tree
mapping=water.nodes.new('ShaderNodeMapping')
source=next(n for n in water.nodes if n.type=='TEX_COORD')
water.links.new(source.outputs['Generated'],mapping.inputs['Vector'])
for n in water.nodes:
    if n.type in ('TEX_NOISE','TEX_VORONOI'):
        water.links.new(mapping.outputs['Vector'],n.inputs['Vector'])
for frame,value in [(1,-.018),(49,0),(97,.018)]:
    mapping.inputs['Location'].default_value=(value,0,.004)
    mapping.inputs['Location'].keyframe_insert('default_value',frame=frame)

# A secondary render shows the separation in world space. It does not
# replace the default saved player-eye camera.
proofdata=bpy.data.cameras.new('World Proof · rails ahead of Steve')
proofdata.type='ORTHO';proofdata.ortho_scale=69;proofdata.clip_end=400
proof=bpy.data.objects.new(proofdata.name,proofdata);rig.objects.link(proof)
proof.location=(52.,-40.,38.)
proof.rotation_euler=(Vector((-25.,-16.,17.2))-proof.location).to_track_quat('-Z','Y').to_euler()
s.frame_set(49)
s.render.filepath=str(out/'Guitar-Player-Eye.png')
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Aquatic-Guitar-Player-Eye.blend'),compress=True)
bpy.ops.render.render(write_still=True)

s.camera=proof
pc.hide_render=False
s.render.filepath=str(out/'Guitar-World-Proof.png')
bpy.ops.render.render(write_still=True)
