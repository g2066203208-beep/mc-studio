import bpy
from mathutils import Vector
for c in bpy.data.collections:
    if c.name[:2] not in ('01','02'):continue
    bb=[o.matrix_world@Vector(v) for o in c.objects for v in o.bound_box if o.type=='MESH']
    low,high=min(v.z for v in bb),max(v.z for v in bb)
    print(c.name, 'mesh_count',sum(o.type=='MESH' for o in c.objects),'lowest_z',round(low,3),'highest_z',round(high,3),'total_m',round(high-low,3),'faces',sum(len(o.data.polygons) for o in c.objects if o.type=='MESH'))
    assert 1.77<high-low<1.84
assert bpy.context.scene.unit_settings.scale_length==1
print('graywolf character QA passed')
