import bpy
from mathutils import Vector
s=bpy.context.scene
w=[x for x in s.objects if x.type=='MESH' and ('内翼' in x.name or '外翼' in x.name)]
assert len(w)==12 and sum(x.parent.parent is not None for x in w)==6
a={i:sum(p.area for o in w if o.name.startswith(i) for p in o.data.polygons if p.normal.y>.9) for i in '上中下'}
print('AREA',a);assert a['中']>a['上']>a['下']
floor=min((s.frame_set(f) or min((o.matrix_world@v.co).z for o in w for v in o.data.vertices)) for f in range(1,67))
print('MIN_Z',floor);assert floor>1.45
def tip(o):return o.matrix_world@max(o.data.vertices,key=lambda v:abs(v.co.x)).co
s.frame_set(1)
ends={o.name:tip(o) for o in w if '外翼' in o.name}
s.frame_set(30)
for o in w:
 if '外翼' not in o.name:continue
 t=tip(o);p=ends[o.name]
 print('外伸/贴背',o.name,tuple(round(x,2) for x in t),tuple(round(x,2) for x in p))
 assert abs(p.x)<abs(t.x)*.75 and p.y>t.y
