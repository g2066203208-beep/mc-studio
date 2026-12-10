"""Blender 4.x: right exploded assembly is authoritative; left is an instance of each slot.
Usage: blender -b WHITEBOX.blend -P linked_waterwheel.py -- CREATE_LIBRARY.blend OUTDIR"""
import bpy, math, sys
from mathutils import Vector,Matrix
from pathlib import Path
src,out=map(Path,sys.argv[sys.argv.index("--")+1:])
out.mkdir(exist_ok=True,parents=True)
s=bpy.context.scene
s.name="01 | 联动装配 · 躯干小水车"
left=next(c for c in s.collection.children if c.name.startswith("左"))
right=next(c for c in s.collection.children if c.name.startswith("右"))
left.name="左 | 整机 · 实时读取右侧"
right.name="右 | 拆解 · 在这里装配"
def id(o):return (o["part"],o["module"])
a={id(o):o for o in left.objects if o.type=="MESH"}
b={id(o):o for o in right.objects if o.type=="MESH"}
assert len(a)==len(b)==32 and a.keys()==b.keys()
# Pull the actual separately rendered water-wheel mesh, not its static bearing housing.
with bpy.data.libraries.load(str(src),link=False) as (avail,data):
    matches=[k for k in avail.objects if k=="water_wheel/wheel"]
    assert len(matches)==1, "Missing Create wheel geometry"
    data.objects=matches
wheel=data.objects[0]
wheel.name="Create 原版小水车 · 轮体"
wheel.asset_clear()
coords=[v.co.copy() for v in wheel.data.vertices]
ctr=Vector([(min(p[i] for p in coords)+max(p[i] for p in coords))*.5 for i in range(3)])
radius=max((p-ctr).length for p in coords)
assert len(coords)>20 and radius>0
# A bounded sphere keeps the assembly clear at any orientation; slot width is .25 block.
wheel.data.transform(Matrix.Scale(.118/radius,4)@Matrix.Translation(-ctr))
wheel["source_asset"]="create:block/water_wheel/wheel"
wheel["mechanical_status"]="Blender axis/spin demonstration only"
wheel["scale_envelope_block_diameter"]=.236
assert max(v.co.length for v in wheel.data.vertices)<.119
bpy.context.view_layer.update()
target=("body",1)
mount=None
for k in sorted(a):
    L,R=a[k],b[k]
    lp,rp=L.matrix_world.translation.copy(),R.matrix_world.translation.copy()
    payload=bpy.data.collections.new(f"{k[0]}.{k[1]:02d} · 右侧装配元件")
    right.children.link(payload);payload.instance_offset=rp
    inst=bpy.data.objects.new(f"{k[0]}.{k[1]:02d} · 左侧联动",None)
    left.objects.link(inst);inst.instance_type="COLLECTION";inst.instance_collection=payload
    inst.location=lp;inst.empty_display_size=.018;inst.hide_select=True
    inst["reads"]=payload.name
    if k!=target:
        payload.objects.link(R);right.objects.unlink(R)
    else:
        mount=bpy.data.objects.new("右侧小水车 · 可自由旋转安装座",None)
        payload.objects.link(mount);mount.location=rp
        mount.empty_display_type="ARROWS";mount.empty_display_size=.15
        mount.rotation_mode="XYZ";mount.rotation_euler=(math.pi/2,0,0)
        mount["help"]="R then X/Y/Z rotates the shaft orientation; wheel turns about the mount's own Z axis."
        payload.objects.link(wheel);wheel.parent=mount;wheel.location=(0,0,0);wheel.rotation_mode="XYZ"
        spin=wheel.driver_add("rotation_euler",2).driver
        spin.type="SCRIPTED";spin.expression="(frame-1)*0.130899693899575"
        bpy.data.objects.remove(R,do_unlink=True)
    bpy.data.objects.remove(L,do_unlink=True)

def wheel_worlds():
    deps=bpy.context.evaluated_depsgraph_get()
    return sorted((o.matrix_world.copy() for o in deps.object_instances if o.object.original==wheel),key=lambda m:m.translation.x)
assert mount is not None
for xyz in [(0,0,0),(math.pi,0,0),(math.pi/2,0,0),(-math.pi/2,0,0),(0,math.pi/2,0),(0,-math.pi/2,0),(.7,-.65,.38)]:
    mount.rotation_euler=xyz;bpy.context.view_layer.update()
    A,B=wheel_worlds()
    assert (A.to_3x3()-B.to_3x3()).to_3x3().col[2].length<1e-6
mount.rotation_euler=(math.pi/2,0,0)
s.frame_set(1);A0,B0=wheel_worlds()
s.frame_set(13);A1,B1=wheel_worlds()
assert (A0.to_3x3().col[0]-A1.to_3x3().col[0]).length>1.0
assert (A1.to_3x3().col[0]-B1.to_3x3().col[0]).length<1e-6
s.render.fps=24;s.frame_start=1;s.frame_end=48;s.frame_set(7)
s["Assembly direction"]="Right exploded collections → left assembled collection instances. Edit or replace parts inside the right-hand slot collections. Rotate the named mount; spin is a separate animation."
s["Module"]="Body slot 01. Original Create water wheel shrunk to fit one 4-pixel cube. No game power simulation."
notes=bpy.data.texts.new("装配说明")
notes.write("右边是装配源，左边实时读取。替换方块时把新对象放进右侧相应编号的集合。小水车安装座可自由旋转；轮体自己的局部 Z 轴由时间轴带动，播放即可看转动。\n")
for o in bpy.context.selected_objects:o.select_set(False)
mount.select_set(True);bpy.context.view_layer.objects.active=mount
s.render.filepath=str(out/"小水车-左右联动.png")
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(out/"机器人-左右联动小水车.blend"),compress=True)
bpy.ops.render.render(write_still=True)
cam=s.camera
orig_loc=cam.location.copy();cam.data.ortho_scale=3.18;cam.location=orig_loc+Vector((0,0,.36))
cam.rotation_euler=(Vector((-.03,0,1.95))-cam.location).to_track_quat("-Z","Y").to_euler()
s.render.resolution_x=1080;s.render.resolution_y=600
s.render.filepath=str(out/"小水车-胸口近看.png")
bpy.ops.render.render(write_still=True)
print("LINKED_WHEEL_OK 32 mirrored slot collections, six orthogonal and one arbitrary orientation, spin synchronized")
