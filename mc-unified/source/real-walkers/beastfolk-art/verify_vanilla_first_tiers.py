import bpy
from mathutils import Vector
from hashlib import sha256
for model,png in [('Steve','steve.png'),('Alex','alex.png')]:
    a=bpy.data.collections[model+' / original only']
    b=bpy.data.collections[model+' / tier one']
    a={o['vanilla_part']:o for o in a.objects if 'vanilla_part' in o};b0={o['vanilla_part']:o for o in b.objects if 'vanilla_part' in o}
    assert a.keys()==b0.keys() and len(a)==12
    hi=-20;lo=20
    for n,o in a.items():
        k=b0[n];assert len(o.data.vertices)==len(k.data.vertices)
        assert all((v.co-u.co-Vector((1.2,0,0))).length<1e-6 for u,v in zip(o.data.vertices,k.data.vertices))
        assert all(x.uv==y.uv for x,y in zip(o.data.uv_layers.active.data,k.data.uv_layers.active.data))
        im=next(n.image for n in o.data.materials[0].node_tree.nodes if n.type=='TEX_IMAGE')
        assert im.name==png and sha256(im.packed_file.data).hexdigest()==im['source_sha256']
        if n in ('head','body','right_arm','left_arm','right_leg','left_leg'):
            hi=max(hi,max(v.co.z for v in o.data.vertices));lo=min(lo,min(v.co.z for v in o.data.vertices))
    arm=a['right_arm'];wx=max(v.co.x for v in arm.data.vertices)-min(v.co.x for v in arm.data.vertices)
    assert abs(hi-lo-1.875)<1e-6
    assert abs(wx-(4 if model=='Steve' else 3)*.9375/16)<1e-6
    add=[x for x in b.objects if 'grid_world_blocks' in x]
    assert len(add) in (2,3)
    for ob in add:
        assert ob['grid_world_blocks']==.0625
        for v in ob.data.vertices:
            coords=(v.co-Vector((ob['grid_local_origin_x'],0,0)))*16
            assert all(abs(k-round(k))<1e-5 for k in coords)
            assert all(len(poly.vertices)==4 for poly in ob.data.polygons)
    print(f'{model} voxel add-ons: {len(add)} segmented grid meshes, every vertex on 1/16-block grid')
    print(f'{model}: 12 baked parts and original UV/texture hash unchanged, body height {hi-lo:.6f} blocks, right arm width {wx:.6f} blocks')
