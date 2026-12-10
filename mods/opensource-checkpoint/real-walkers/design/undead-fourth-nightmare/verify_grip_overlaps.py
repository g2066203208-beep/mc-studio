import bpy
from mathutils.bvhtree import BVHTree
def tree(o):
 return BVHTree.FromPolygons([o.matrix_world@v.co for v in o.data.vertices],[tuple(p.vertices) for p in o.data.polygons],epsilon=.0001)
def verify():
 skin={n:[o for o in bpy.data.objects if o.type=='MESH' and o.name.startswith(n+'｜')] for n in ('Steve','Alex')}
 parts={n:[o for o in bpy.data.objects if o.type=='MESH' and o.name.startswith(n+' | ') and 'aperture' not in o.name] for n in skin}
 hits=[]
 for f in range(1,110):
  bpy.context.scene.frame_set(f);bpy.context.view_layer.update()
  for n in skin:
   ss=[tree(o) for o in skin[n]]
   for o in parts[n]:
    b=tree(o)
    if any(b.overlap(t) for t in ss):hits.append((f,o.name))
 print('Final-body and clothing overlap count across all 109 frames:',len(hits))
 print('Sample:',hits[:18])
verify()
