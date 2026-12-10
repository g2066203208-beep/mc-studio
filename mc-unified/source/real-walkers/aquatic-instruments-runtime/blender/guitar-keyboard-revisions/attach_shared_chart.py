import bpy
from pathlib import Path
from mathutils import Vector
out=Path(__file__).resolve().parent
grand,prop=sorted(bpy.data.scenes,key=lambda s:s.name)[:2]
def group(s,prefix):
    return next(c for c in s.collection.children if c.name.startswith(prefix))
model=(group(prop,'01 ·'),group(prop,'02 ·'))
assert len(model[1].objects)==25
assert len(group(grand,'02 ·').objects)==88
# Keep one chart definition shared by both performances; never generate
# separate lanes or reduce/drop pitch cues based on the physical prop.
chart_collections=[c for c in grand.collection.children if c not in (group(grand,'01 ·'),group(grand,'02 ·'))]
portable=bpy.data.scenes.new('03 Electronic · Shared 88 Lane Chart')
for c in chart_collections:portable.collection.children.link(c)
instrument=bpy.data.collections.new('Compact electronic body · 25 visual keys only')
portable.collection.children.link(instrument)
for c in model:
    for o in c.objects:
        if o.name.startswith("Exhibit riser"):continue
        copy=o.copy();instrument.objects.link(copy);copy.animation_data_clear()
assert len(instrument.objects)==30
portable.camera=grand.camera
portable.world=grand.world
portable.frame_start=grand.frame_start;portable.frame_end=grand.frame_end
portable.render.fps=grand.render.fps
portable.render.engine=grand.render.engine
portable.cycles.samples=16;portable.cycles.use_denoising=True
portable.render.resolution_x=grand.render.resolution_x
portable.render.resolution_y=grand.render.resolution_y
portable.view_settings.view_transform=grand.view_settings.view_transform
portable['chart_pitch_min']=21;portable['chart_pitch_max']=108
portable['chart_lane_count']=88;portable['physical_prop_keys']=25
portable['shared_chart']='References the same fish, trajectories, and two nets as the grand scene.'
assert set(grand.objects).intersection(portable.objects)==set(o for c in chart_collections for o in c.all_objects)
bpy.context.window.scene=portable;portable.frame_set(86)
bpy.context.preferences.filepaths.save_version=0
portable.render.filepath=str(out/'Handheld-Keyboard-Shared-88.png')
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Aquatic-Keyboards-Shared-88.blend'),compress=True)
bpy.ops.render.render(write_still=True)
