"""Build the requested custom Steve whitebox entirely from identical 4-pixel cubes.
Usage: blender -b VANILLA_REFERENCE.blend -P steve_whitebox.py -- OUTDIR"""
import bpy, sys, itertools
from pathlib import Path
from mathutils import Vector
out=Path(sys.argv[sys.argv.index("--")+1])
out.mkdir(exist_ok=True,parents=True)
original=bpy.context.scene
original.name="02 | 原版小白与 Steve"
s=bpy.data.scenes.new("01 | Steve 单层白模 · 32 件")
bpy.context.window.scene=s
def collection(n):
    c=bpy.data.collections.new(n);s.collection.children.link(c);return c
joined=collection("左 · 拼合 · 32 个独立模块")
exploded=collection("右 · 拆分 · 同一套模块")
refs=collection("尺网格与布光")
def surface(name,rgb,emission=0):
    m=bpy.data.materials.new(name);m.diffuse_color=(*rgb,1);m.use_nodes=True
    p=m.node_tree.nodes.get("Principled BSDF")
    p.inputs["Base Color"].default_value=(*rgb,1)
    p.inputs["Roughness"].default_value=.78
    if emission:
        p.inputs["Emission Color"].default_value=(*rgb,1);p.inputs["Emission Strength"].default_value=emission
    return m
white=surface("无贴图 · 白模",(.76,.80,.83))
slate=surface("测量底板",(.082,.113,.146))
floor=surface("背景台面",(.036,.050,.071))
grid=surface("一像素细格线",(.17,.26,.31))
major=surface("四像素粗格线",(.27,.42,.48))
ink=surface("标尺字",(.58,.71,.74),.40)
def cube(name,c,d,col,m,bevel=0):
    vs=[((i-.5)*d[0],(j-.5)*d[1],(k-.5)*d[2]) for k,j,i in itertools.product(range(2),repeat=3)]
    faces=[(0,2,3,1),(4,5,7,6),(0,1,5,4),(1,3,7,5),(3,2,6,7),(2,0,4,6)]
    data=bpy.data.meshes.new(name);data.from_pydata(vs,[],faces);data.update();data.materials.append(m)
    o=bpy.data.objects.new(name,data);col.objects.link(o);o.location=c
    if bevel:
        b=o.modifiers.new("Display edge only","BEVEL");b.width=bevel;b.segments=2
        o.modifiers.new("Planar normals","WEIGHTED_NORMAL")
    return o
def group(col,label,loc):
    o=bpy.data.objects.new(label,None);col.objects.link(o);o.location=loc;o.empty_display_size=.07;return o
model=next(c for c in original.collection.children if c.name.startswith("02 | Steve"))
names=[("head","头"),("body","躯干"),("right_arm","右臂"),("left_arm","左臂"),("right_leg","右腿"),("left_leg","左腿")]
X0=-1.04; X1=1.04; unit=1/16
for part,label in names:
    pivot=next(o for o in model.objects if o.type=="EMPTY" and o.get("vanilla_modelpart")==part)
    ref=next(o for o in pivot.children if "· base" in o.name)
    n=(2,2,2) if part=="head" else (2,1,4) if part=="body" else (1,1,4)
    nx,ny,nz=n
    bound=[Vector(v) for v in ref.bound_box]
    a=Vector([min(v[j] for v in bound) for j in range(3)])
    b=Vector([max(v[j] for v in bound) for j in range(3)])
    bottom=b.z-4*nz*unit
    pos=pivot.location.copy()
    pos.z+=(8 if part in ("head","body") or part.endswith("arm") else 4)*unit
    if part.endswith("leg"):pos.x=(2 if part.startswith("left") else -2)*unit
    g0=group(joined,label+" · 转轴",pos+Vector((X0,0,0)))
    exp=Vector(((.14 if part.startswith("left") else -.14) if part.endswith("arm") else (.055 if part.startswith("left") else -.055) if part.endswith("leg") else 0,0,.42 if part=="head" else .245 if part=="body" else .075 if part.endswith("arm") else .074))
    g1=group(exploded,label+" · 转轴",pos+exp+Vector((X1,0,0)))
    for iz in range(nz):
        for iy in range(ny):
            for ix in range(nx):
                C=Vector((a.x+(ix+.5)*4*unit,a.y+(iy+.5)*4*unit,b.z-(iz+.5)*4*unit))
                i=(iz*ny+iy)*nx+ix+1
                n=f"{label}.{i:02d}  4×4×4 px"
                o=cube(n,C,(4*unit,)*3,joined,white,.0027)
                o.parent=g0;o["unit_pixels_width_depth_height"]=(4,4,4)
                o["part"]=part;o["module"]=i
                m=o.copy();m.name="拆分 · "+n;exploded.objects.link(m);m.parent=g1
                m.location=C+Vector(((ix-(nx-1)/2)*.068,(iy-(ny-1)/2)*.114,((nz-1)/2-iz)*(.041 if nz==4 else .067)))
assert sum(o.type=="MESH" for o in joined.objects)==32
assert sum(o.type=="MESH" for o in exploded.objects)==32
for col in (joined,exploded):
    assert all(tuple(o["unit_pixels_width_depth_height"])==(4,4,4) for o in col.objects if o.type=="MESH")
for offset in (X0,X1):
    cube("网格底板",(offset,0,-.043),(1.625,1.34,.081),refs,slate,.014)
    for i in range(-12,13):
        cube("x 格线",(offset+i*unit,0,-.0018),(.0032 if i%4==0 else .0015,1.0,.0015),refs,major if i%4==0 else grid)
    for i in range(-8,9):
        cube("y 格线",(offset,i*unit,-.0018),(1.50,.0032 if i%4==0 else .0015,.0015),refs,major if i%4==0 else grid)
    cube("16px标尺",(offset,-.669,.006),(1,.014,.012),refs,major)
    for i in range(5):cube("刻度",(offset+(i-2)*.25,-.669,.006),(.009,.048,.013),refs,ink)
cube("Backdrop",(0,0,-.138),(100,100,.10),refs,floor)
def label(txt,x,y):
    cu=bpy.data.curves.new(txt,"FONT");cu.body=txt;cu.align_x="CENTER";cu.size=.090;cu.materials.append(ink)
    o=bpy.data.objects.new(txt,cu);refs.objects.link(o);o.location=(x,y,-.004)
label("ASSEMBLED   /   32 PARTS",X0,-.598)
label("EXPLODED   /   32 PARTS",X1,-.598)
label("16 px  =  1 block",0,-.86)
s.world=bpy.data.worlds.new("Soft studio world");s.world.use_nodes=True
s.world.node_tree.nodes["Background"].inputs[0].default_value=(.22,.28,.36,1)
s.world.node_tree.nodes["Background"].inputs[1].default_value=.40
def look(o,at):o.rotation_euler=(Vector(at)-o.location).to_track_quat("-Z","Y").to_euler()
def lamp(name,xyz,power,size,col):
    l=bpy.data.lights.new(name,"AREA");l.energy=power;l.size=size;l.color=col
    o=bpy.data.objects.new(name,l);refs.objects.link(o);o.location=xyz;look(o,(0,0,1))
lamp("Broad key",(-4,-6,7),880,5,(1,.90,.78))
lamp("Fill",(4,-2,4),450,4,(.71,.86,1))
lamp("Rim",(1.3,4,5),750,3,(.70,.84,1))
c=bpy.data.cameras.new("Assembly and exploded");c.type="ORTHO";c.ortho_scale=4.95
o=bpy.data.objects.new("Assembly and exploded",c);refs.objects.link(o)
o.location=(3.2,-9,4.45);look(o,(0,-.04,1.46));s.camera=o
s.render.engine="CYCLES";s.cycles.samples=17;s.cycles.use_denoising=False
s.render.threads_mode="FIXED";s.render.threads=6
s.render.resolution_x=1160;s.render.resolution_y=850;s.render.resolution_percentage=100
s.render.image_settings.file_format="PNG"
s.render.filepath=str(out/"Steve-32块白模预览.png")
s["Unit"]="Each unit cube is 4 px. Head 2×2×2; torso 2×1×4; each limb 1×1×4. Custom 40 px height, not vanilla Steve's 32 px."
for screen in bpy.data.screens:
    for a in screen.areas:
        if a.type=="VIEW_3D":a.spaces.active.region_3d.view_perspective="CAMERA"
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(out/"Steve-32块单层白模.blend"),compress=True)
bpy.ops.render.render(write_still=True)
print("WHITEBOX_CUBES_OK 32 identical 4 px cubes. Original reference scene preserved.")
