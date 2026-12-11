import bpy,sys
from hashlib import sha256
from mathutils import Vector
plant='--plant1' in sys.argv
first='--tier1' in sys.argv or plant
for name in ('Steve','Alex'):
    c=[i for i in bpy.data.collections if i.name.startswith(name+' | ')]
    original=next(x for x in c if 'reference only' in x.name)
    chosen=next(x for x in c if x!=original)
    a=[o for o in original.objects if o.type=='MESH']; b=[o for o in chosen.objects if o.type=='MESH' and 'ADDON' not in o.name]
    assert len(a)==len(b)==6
    shift=Vector((1.2,0,0));maxd=0
    for old,new in zip(a,b):
        assert old.data.materials[0] is new.data.materials[0]
        im=next(n.image for n in old.data.materials[0].node_tree.nodes if n.type=='TEX_IMAGE')
        assert list(im.size)==[64,64] and im.packed_file
        assert len(old.data.vertices)==len(new.data.vertices)
        assert all(x.uv==y.uv for x,y in zip(old.data.uv_layers.active.data,new.data.uv_layers.active.data))
        for v,n in zip(old.data.vertices,new.data.vertices):maxd=max(maxd,(n.co-v.co-shift).length)
    assert (maxd<1e-5) if first else (maxd>.01)
    addons=sum('ADDON' in o.name for o in chosen.objects)
    assert addons==(21 if plant else 4 if first else 5)
    height=max(v.co.z for o in b for v in o.data.vertices)
    print(f'{name}: identical packed atlas/UV ({sha256(im.packed_file.data).hexdigest()[:12]}), base height {height:.3f} blocks, {addons} separate meshes; body delta {maxd:.3f} blocks')
