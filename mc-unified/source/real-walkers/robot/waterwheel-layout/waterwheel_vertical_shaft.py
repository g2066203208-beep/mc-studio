"""Blender 4.x: right exploded assembly is authoritative; left is an instance of each slot.
Usage: blender -b WHITEBOX.blend -P linked_waterwheel.py -- CREATE_LIBRARY.blend OUTDIR"""
import bpy, math, sys
from mathutils import Vector,Matrix
from pathlib import Path
src,out=map(Path,sys.argv[sys.argv.index("--")+1:])
out.mkdir(exist_ok=True,parents=True)
s=bpy.context.scene
s.name="01 | 联动装配 · 无外壳竖轴"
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
    matches=[k for k in ("water_wheel/wheel","shaft","andesite_casing") if k in avail.objects]
    assert len(matches)==3, "Missing Create assembly geometry"
    data.objects=matches
wheel,shaft,casing=data.objects
wheel.name="Create 原版小水车 · 轮体"
wheel.asset_clear()
# Asset-library meshes are in Minecraft blocks. Every existing whitebox module
# is 0.25 Blender units, so apply exactly 0.25 to ALL Create source assets.
# It is equivalent to 1 Minecraft block per module; no fitting/rescaling.
BU_PER_BLOCK=.25
source_span={}
for asset in (wheel,shaft,casing):
    coords=[v.co.copy() for v in asset.data.vertices]
    lo=Vector([min(p[i] for p in coords) for i in range(3)])
    hi=Vector([max(p[i] for p in coords) for i in range(3)])
    source_span[asset.name]=tuple(hi-lo)
    asset.data.transform(Matrix.Scale(BU_PER_BLOCK,4)@Matrix.Translation(-(hi+lo)*.5))
    asset.location=(0,0,0)
    asset.asset_clear()
assert all(abs(x-y)<1e-5 for x,y in zip(source_span[wheel.name],(2,2,1)))
assert all(abs(x-1)<1e-5 for x in source_span[casing.name])
wheel["source_asset"]="create:block/water_wheel/wheel"
wheel["source_size_in_blocks"]=(2,2,1)
s.unit_settings.system="METRIC";s.unit_settings.scale_length=4
bpy.context.view_layer.update()
target=("body",1)
reserved={("body",i) for i in (1,2,3,4)}
clearance={("body",i) for i in (5,6)}
center=lambda objects: sum((objects[k].matrix_world.translation for k in reserved),Vector())/4
chest_left,chest_right=center(a),center(b)
mount=None
for k in sorted(a):
    L,R=a[k],b[k]
    lp,rp=L.matrix_world.translation.copy(),R.matrix_world.translation.copy()
    if k in clearance:
        bpy.data.objects.remove(R,do_unlink=True);bpy.data.objects.remove(L,do_unlink=True)
        continue
    if k in reserved:
        if k!=target:
            bpy.data.objects.remove(R,do_unlink=True)
            bpy.data.objects.remove(L,do_unlink=True)
            continue
        lp,rp=chest_left,chest_right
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
        mount.rotation_mode="XYZ";mount.rotation_euler=(0,0,0)
        mount["help"]="R then X/Y/Z rotates the shaft orientation; wheel turns about the mount's own Z axis."
        payload.objects.link(wheel);wheel.parent=mount;wheel.location=(0,0,0);wheel.rotation_mode="XYZ"
        payload.objects.link(shaft);shaft.name="Create 原版传动杆 · 向下出轴";shaft.parent=wheel;shaft.location=(0,0,-.25);shaft.rotation_euler=(0,0,0)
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
mount.rotation_euler=(0,0,0)
s.frame_set(1);A0,B0=wheel_worlds()
s.frame_set(13);A1,B1=wheel_worlds()
assert (A0.to_3x3().col[0]-A1.to_3x3().col[0]).length>1.0
assert (A1.to_3x3().col[0]-B1.to_3x3().col[0]).length<1e-6
assert all(abs(q)<1e-6 for q in (B1.to_3x3().col[2]-Vector((0,0,1))))
deps=bpy.context.evaluated_depsgraph_get()
shafts=sorted((o.matrix_world.copy() for o in deps.object_instances if o.object.original==shaft),key=lambda m:m.translation.x)
assert len(shafts)==2
for w,ax in zip((A1,B1),shafts):
    assert ((w.translation-ax.translation)-Vector((0,0,.25))).length<1e-6
    assert (w.to_3x3().col[0]-ax.to_3x3().col[0]).length<1e-6
# Mesh-space end faces share the connection plane without a gap.
assert abs(max(v.co.z for v in shaft.data.vertices)-.125)<1e-6
assert abs(min(v.co.z for v in wheel.data.vertices)+.125)<1e-6
# Place the same imported rotor and housing, and a same-scale standard casing,
# between the two views. The independent parts let the user compare one block.
sample=bpy.data.collections.new("尺寸对照 · 原版安山机壳与小水车");s.collection.children.link(sample)
for original,name in [(wheel,"对照 · 同比例小水车")]:
    obj=original.copy();obj.animation_data_clear();obj.parent=None
    sample.objects.link(obj);obj.name=name;obj.location=(-.27,-.30,.745)
    obj.rotation_euler=(0,0,0)
casing.name="对照 · 安山机壳 1×1×1";casing.location=(.19,-.30,.62);sample.objects.link(casing)
s.render.fps=24;s.frame_start=1;s.frame_end=48;s.frame_set(3)
s["Assembly direction"]="Right exploded collections → left assembled collection instances. Four upper chest slots share one mounting bay. Two lower modules removed for shaft clearance."
s["Module"]="Native Create rotor: 2×2×1 at rest; reference casing: 1×1×1; common conversion exactly 0.25 BU/block. No outer housing; coaxial vertical Create shaft. Blender animation only."
notes=bpy.data.texts.new("装配说明")
notes.write("移除固定外壳，仅使用 Create 原版轮体。默认竖轴，下端接原版传动杆。轮和杆共轴同步转动；右边改装，左边实时读取。下方两块白模暂让出轴槽。Blender 演示，不是游戏应力测试。")
for o in bpy.context.selected_objects:o.select_set(False)
mount.select_set(True);bpy.context.view_layer.objects.active=mount
s.render.filepath=str(out/"裸小水车-竖轴整机.png")
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(out/"机器人-裸小水车竖轴.blend"),compress=True)
bpy.ops.render.render(write_still=True)
cam=s.camera
orig_loc=cam.location.copy();cam.data.ortho_scale=3.81;cam.location=orig_loc+Vector((-1.3,0,1.55))
cam.rotation_euler=(Vector((-.03,0,1.46))-cam.location).to_track_quat("-Z","Y").to_euler()
s.render.resolution_x=1080;s.render.resolution_y=700
s.render.filepath=str(out/"裸小水车-竖轴近景.png")
bpy.ops.render.render(write_still=True)
print("LINKED_WHEEL_OK original rotor, no shell; input axis vertical; touching coaxial output shaft; both views synchronized")
