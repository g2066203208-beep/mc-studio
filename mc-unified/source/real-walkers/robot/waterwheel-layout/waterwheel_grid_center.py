"""Blender 4.x: right exploded assembly is authoritative; left is an instance of each slot.
Usage: blender -b WHITEBOX.blend -P linked_waterwheel.py -- CREATE_LIBRARY.blend OUTDIR"""
import bpy, math, sys
from mathutils import Vector,Matrix
from pathlib import Path
src,out=map(Path,sys.argv[sys.argv.index("--")+1:])
out.mkdir(exist_ok=True,parents=True)
s=bpy.context.scene
s.name="01 | 联动装配 · 方块中心定位"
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
target=("body",2)
shaft_slot=("body",4)
# The visible 2-block rotor is centered in one functional Minecraft block. 
# Reserve two neighboring chest positions and the touching upper-arm shell
# for rotor clearance; leave every other part at its original grid location.
clearance={("body",1),("body",3),("left_arm",1)}
cache={(k,v):ob.matrix_world.translation.copy() for v,group in (("assembled",a),("exploded",b)) for k,ob in group.items()}
assert ((cache[target,"assembled"]-cache[shaft_slot,"assembled"])-Vector((0,0,.25))).length<1e-6
mount=None
def drive(ob):
    ob.rotation_mode="XYZ"
    spin=ob.driver_add("rotation_euler",2).driver
    spin.type="SCRIPTED";spin.expression="(frame-1)*0.130899693899575"
for k in sorted(a):
    L,R=a[k],b[k]
    lp,rp=cache[k,"assembled"],cache[k,"exploded"]
    if k in clearance:
        bpy.data.objects.remove(R,do_unlink=True);bpy.data.objects.remove(L,do_unlink=True)
        continue
    payload=bpy.data.collections.new(f"{k[0]}.{k[1]:02d} · 右侧装配元件")
    right.children.link(payload);payload.instance_offset=rp
    inst=bpy.data.objects.new(f"{k[0]}.{k[1]:02d} · 左侧联动",None)
    left.objects.link(inst);inst.instance_type="COLLECTION";inst.instance_collection=payload
    inst.location=lp;inst.empty_display_size=.018;inst.hide_select=True
    inst["reads"]=payload.name
    if k not in (target,shaft_slot):
        payload.objects.link(R);right.objects.unlink(R)
    elif k==target:
        mount=bpy.data.objects.new("小水车安装座 · 躯干02方块中心",None)
        payload.objects.link(mount);mount.location=rp
        mount.empty_display_type="ARROWS";mount.empty_display_size=.15
        mount.rotation_mode="XYZ";mount.rotation_euler=(0,0,0)
        mount["grid_slot"]="body.02"
        mount["grid_center_bottom_left_depth_height"]=(1,0,3)
        payload.objects.link(wheel);wheel.parent=mount;wheel.location=(0,0,0);drive(wheel)
        bpy.data.objects.remove(R,do_unlink=True)
    else:
        payload.objects.link(shaft);shaft.name="原版传动杆 · 躯干04方块中心"
        shaft.location=rp;shaft.rotation_euler=(0,0,0);drive(shaft)
        shaft["grid_slot"]="body.04"
        shaft["grid_center_bottom_left_depth_height"]=(1,0,2)
        bpy.data.objects.remove(R,do_unlink=True)
    bpy.data.objects.remove(L,do_unlink=True)

def worlds(ob):
    deps=bpy.context.evaluated_depsgraph_get()
    return sorted((v.matrix_world.copy() for v in deps.object_instances if v.object.original==ob),key=lambda m:m.translation.x)
for frame in (1,7,13,33,48):
    s.frame_set(frame)
    W,WX=worlds(wheel);S,SX=worlds(shaft)
    for actual,expected in [(W,cache[target,"assembled"]),(WX,cache[target,"exploded"]),
                            (S,cache[shaft_slot,"assembled"]),(SX,cache[shaft_slot,"exploded"])]:
        assert (actual.translation-expected).length<1e-6
    assert ((W.translation-S.translation)-Vector((0,0,.25))).length<1e-6
    assert (W.to_3x3().col[0]-S.to_3x3().col[0]).length<1e-6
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
s["Assembly direction"]="Right exploded collections → left assembled collection instances. Wheel uses exact body.02 grid center; shaft sits in body.04 directly below. Exploded display only adds presentation spacing."
s["Module"]="Native Create rotor: 2×2×1 at rest; reference casing: 1×1×1; common conversion exactly 0.25 BU/block. No outer housing; coaxial vertical Create shaft. Blender animation only."
notes=bpy.data.texts.new("装配说明")
notes.write("躯干从上到下编号：左01/右02、左03/右04。小水车的实际方块中心是02，传动杆是04，正下方一格，整机上端面相接。右侧拆解图也分别引用这两个标准槽位，仅展示间距不同。轮体宽两格，图中右侧邻近肩甲暂不装，给轮缘让位。没有固定外壳。")
for o in bpy.context.selected_objects:o.select_set(False)
mount.select_set(True);bpy.context.view_layer.objects.active=mount
s.render.filepath=str(out/"小水车-按格对齐.png")
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(out/"机器人-小水车方块对齐.blend"),compress=True)
bpy.ops.render.render(write_still=True)
cam=s.camera
orig_loc=cam.location.copy();cam.data.ortho_scale=3.81;cam.location=orig_loc+Vector((-1.3,0,1.55))
cam.rotation_euler=(Vector((-.03,0,1.46))-cam.location).to_track_quat("-Z","Y").to_euler()
s.render.resolution_x=1080;s.render.resolution_y=700
s.render.filepath=str(out/"小水车-方块中心近景.png")
bpy.ops.render.render(write_still=True)
print("LINKED_WHEEL_OK snap verified at all 5 sample frames, wheel body.02; shaft body.04 directly below")
