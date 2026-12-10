"""Vanilla Minecraft 1.21.1 reference scene; rebuild from the installed client JAR."""
import bpy, sys, zipfile, tempfile
from pathlib import Path
from mathutils import Vector
jar,out=map(Path,sys.argv[sys.argv.index("--")+1:])
out.mkdir(exist_ok=True,parents=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
s=bpy.context.scene
P=1/16
def collection(n):
    c=bpy.data.collections.new(n);s.collection.children.link(c);return c
stage=collection("00 | Reference stage")
def texture(label, path):
    with zipfile.ZipFile(jar) as z, tempfile.TemporaryDirectory() as t:
        f=Path(t)/Path(path).name;f.write_bytes(z.read(path))
        i=bpy.data.images.load(str(f));i.pack()
    i.filepath="//"+path;i.name=label+" • Mojang original"
    m=bpy.data.materials.new(label);m.use_nodes=True
    p=m.node_tree.nodes.get("Principled BSDF");p.inputs["Roughness"].default_value=.89
    tex=m.node_tree.nodes.new("ShaderNodeTexImage");tex.image=i;tex.interpolation="Closest"
    for a,b in [("Color","Base Color"),("Alpha","Alpha")]:
        m.node_tree.links.new(tex.outputs[a],p.inputs[b])
    return m, tuple(i.size)
def cube(col,bone,name,offset,dim,uv0,paint,inflate=0,mirror=False):
    a,b,c=[x-inflate for x in offset]
    A,B,C=[x+y+inflate for x,y in zip(offset,dim)]
    if mirror:a,A=A,a
    coords=[(a,b,c),(A,b,c),(A,B,c),(a,B,c),(a,b,C),(A,b,C),(A,B,C),(a,B,C)]
    verts=[(x*P,yz*P,-yy*P) for x,yy,yz in coords]
    u,v=uv0;w,h,d=dim; m,(W,H)=paint
    faces=[((5,4,0,1),(u+d,v,u+d+w,v+d)),
           ((2,3,7,6),(u+d+w,v+d,u+d+w+w,v)),
           ((0,4,7,3),(u,v+d,u+d,v+d+h)),
           ((1,0,3,2),(u+d,v+d,u+d+w,v+d+h)),
           ((5,1,2,6),(u+d+w,v+d,u+d+w+d,v+d+h)),
           ((4,5,6,7),(u+d+w+d,v+d,u+d+w+d+w,v+d+h))]
    # In game the model is front-facing -Z; the coordinate conversion here has positive determinant.
    order=[];uvs=[]
    for ids,(x,y,X,Y) in faces:
        uv=[(X/W,1-y/H),(x/W,1-y/H),(x/W,1-Y/H),(X/W,1-Y/H)]
        if mirror: ids=ids[::-1];uv=uv[::-1]
        order.append(ids);uvs.append(uv)
    me=bpy.data.meshes.new(name);me.from_pydata(verts,[],order);me.update();me.materials.append(m)
    tex=me.uv_layers.new(name="Native atlas UV")
    for f,pairs in zip(me.polygons,uvs):
        for i,xy in zip(f.loop_indices,pairs):tex.data[i].uv=xy
    o=bpy.data.objects.new(name,me);col.objects.link(o);o.parent=bone
    o["vanilla_cube_dimensions_pixels"]=dim
    o["vanilla_uv_origin"]=uv0
    return o
def model(label,at,skeleton):
    col=collection(label)
    base=bpy.data.objects.new(label+" · root",None);col.objects.link(base);base.location.x=at
    base.empty_display_size=.09
    path="skeleton/skeleton.png" if skeleton else "player/wide/steve.png"
    paint=texture(label,"assets/minecraft/textures/entity/"+path)
    limb=(2,12,2) if skeleton else (4,12,4)
    armr=(-1,-2,-1) if skeleton else (-3,-2,-2)
    arml=(-1,-2,-1) if skeleton else (-1,-2,-2)
    leg=(-1,0,-1) if skeleton else (-2,0,-2)
    dx=2 if skeleton else 1.9
    data=[
       ("head",(0,0,0),(-4,-8,-4),(8,8,8),(0,0),(32,0),False),
       ("body",(0,0,0),(-4,0,-2),(8,12,4),(16,16),(16,32),False),
       ("right_arm",(-5,2,0),armr,limb,(40,16),(40,32),False),
       ("left_arm",(5,2,0),arml,limb,(40,16) if skeleton else (32,48),(48,48),skeleton),
       ("right_leg",(-dx,12,0),leg,limb,(0,16),(0,32),False),
       ("left_leg",(dx,12,0),leg,limb,(0,16) if skeleton else (16,48),(0,48),skeleton)]
    for part,(x,y,z),o,dim,uv,outer,mirror in data:
        e=bpy.data.objects.new(part,None);col.objects.link(e);e.parent=base;e.location=(x*P,z*P,(24-y)*P)
        e.empty_display_size=.075;e["vanilla_modelpart"]=part
        cube(col,e,part+" · base",o,dim,uv,paint,mirror=mirror)
        if not skeleton or part=="head":cube(col,e,part+" · overlay",o,dim,outer,paint,.5 if part=="head" else .25)
model("01 | Skeleton",-.73,True);model("02 | Steve",.73,False)
def solid(name,c):
    m=bpy.data.materials.new(name);m.diffuse_color=(*c,1);m.use_nodes=True
    m.node_tree.nodes.get("Principled BSDF").inputs["Base Color"].default_value=(*c,1);return m
def block(n,pos,size,mat):
    bpy.ops.mesh.primitive_cube_add(size=1,location=pos);o=bpy.context.object;o.name=n;o.dimensions=size;o.data.materials.append(mat)
    return o
dark=solid("Graphite stage",(.085,.122,.149))
for x in (-.73,.73): block("Neutral pedestal",(x,0,-.054),(1.09,.95,.102),dark)
block("Studio floor",(0,0,-.13),(100,100,.06),solid("Floor",(.071,.094,.118)))
s.world=bpy.data.worlds.new("Studio");s.world.use_nodes=True;s.world.node_tree.nodes["Background"].inputs[0].default_value=(.21,.25,.34,1)
s.world.node_tree.nodes["Background"].inputs[1].default_value=.45
def look(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat("-Z","Y").to_euler()
def area(n,xyz,p,size,tint):
    light=bpy.data.lights.new(n,"AREA");light.energy=p;light.size=size;light.color=tint
    o=bpy.data.objects.new(n,light);stage.objects.link(o);o.location=xyz;look(o,(0,0,.95))
area("Broad key",(-3.2,-4.5,5.0),570,5,(1,.88,.76))
area("Cool fill",(3.9,-2,3.4),380,4,(.7,.84,1))
area("Rim",(1,3,4),460,3.1,(.76,.87,1))
def camera(name,xyz):
    data=bpy.data.cameras.new(name);data.type="ORTHO";data.ortho_scale=3.72
    o=bpy.data.objects.new(name,data);stage.objects.link(o);o.location=xyz;look(o,(0,0,.93));return o
front=camera("Front / same scale",(2.7,-9,3.3))
rear=camera("Rear / same scale",(-2.7,9,3.3))
s.camera=front;s.render.engine="CYCLES";s.cycles.samples=18;s.cycles.use_denoising=False
s.render.resolution_x=1050;s.render.resolution_y=740;s.render.resolution_percentage=100
s.render.image_settings.file_format="PNG"
s.render.threads_mode="FIXED";s.render.threads=6
s["Reference geometry"]="Minecraft Java 1.21.1 SkeletonModel, HumanoidModel and PlayerModel. Dimensions in pixels; 16 px = 1 block. Named pivot empties, no pose edits."
s.render.filepath=str(out/"原版小白与Steve-正面.png")
for screen in bpy.data.screens:
    for a in screen.areas:
        if a.type=="VIEW_3D":a.spaces.active.region_3d.view_perspective="CAMERA"
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(out/"原版小白与Steve.blend"),compress=True)
for c,n in ((front,"正面"),(rear,"背面")):
    s.camera=c;s.render.filepath=str(out/("原版小白与Steve-"+n+".png"));bpy.ops.render.render(write_still=True)
