import math,bpy
from mathutils import Vector
times=[.72,.36,.54,.18,.83]
def path(t,lane):return Vector((-5+40*t,-6.0+5.8*math.sin(math.pi*t)+.29*lane,9.1+lane*3.98+1.45*math.sin(math.pi*t)+.38*t))
scene=bpy.context.scene;scene.frame_set(49)
for ob in scene.objects:
    if not ob.name.startswith('Note ') or ('right-to-left' not in ob.name and 'inset pip' not in ob.name):continue
    lane=int(ob.name.split()[1])-1;t=times[lane]
    offset=ob.location.copy()-path(t,lane)
    ob.animation_data_clear()
    for frame in sorted({*range(1,97,2),49,96}):
        if frame<=49: u=min(.98,t+.38)+(t-min(.98,t+.38))*(frame-1)/48
        else: u=t+(max(.012,t-.38)-t)*(frame-49)/47
        ob.location=path(u,lane)+offset
        ob.keyframe_insert('location',frame=frame)
    for fc in ob.animation_data.action.fcurves:
        for key in fc.keyframe_points:key.interpolation='LINEAR'
scene.frame_set(49);bpy.context.preferences.filepaths.save_version=0;bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath,compress=True)
