"""Import the installed Create and vanilla resource JARs into a self-contained Blender library.
Run: blender -b -P import_create.py -- CREATE.jar MINECRAFT_CLIENT.jar OUTDIR
No third-party assets are embedded in this source file."""
import bpy, sys, math, re, json, itertools, collections, struct, posixpath, tempfile, zipfile
from pathlib import Path
from mathutils import Matrix, Vector
create, vanilla, out = map(Path,sys.argv[sys.argv.index("--")+1:])
out.mkdir(exist_ok=True,parents=True)
jars=[zipfile.ZipFile(x) for x in (create,vanilla)]
lookup={n:z for z in reversed(jars) for n in z.namelist() if not n.endswith("/")}
bpy.ops.wm.read_factory_settings(use_empty=True)
sc=bpy.context.scene
picture_dir=Path(tempfile.mkdtemp(prefix="create-blender-textures-"))
images={}; materials={}; missing_textures=set(); failures={}; used_models=set()
canonical={}; representative_parts={}
file_list=lambda p,s:sorted(k for k in lookup if k.startswith(p) and k.endswith(s))
def loc(x,default="minecraft"):
    return x.split(":",1) if ":" in x else (default,x)
def resource(kind,x,ext):
    ns,p=loc(x)
    return f"assets/{ns}/{kind}/{p}{ext}"
def direct(x):
    ns,p=loc(x);return f"assets/{ns}/{p}"
def raw(n):return lookup[n].read(n)
def js(n):return json.loads(raw(n))
def img(n):
    if n not in lookup:return None
    if n not in images:
        b=raw(n); f=picture_dir/(str(len(images))+".png"); f.write_bytes(b)
        x=bpy.data.images.load(str(f),check_existing=False)
        bits=n.split("/",3); x.name=f"{bits[1]}:{bits[3][:-4]}"[:62]; x.pack()
        x.filepath="//"+n
        x.use_fake_user=True
        x["minecraft_resource"]=n
        images[n]=x
    return images[n]
def material(tex):
    tex=tex or "missing:missing"
    if tex in materials:return materials[tex]
    n=resource("textures",tex,".png"); i=img(n)
    m=bpy.data.materials.new(tex[:62]);m.use_nodes=True;m["minecraft_texture"]=tex
    p=m.node_tree.nodes.get("Principled BSDF");p.inputs["Roughness"].default_value=.75
    if i is None:
        p.inputs["Base Color"].default_value=(.50,.026,.32,1);missing_textures.add(tex)
    else:
        t=m.node_tree.nodes.new("ShaderNodeTexImage");t.image=i;t.interpolation="Closest";t.extension="REPEAT"
        m.node_tree.links.new(t.outputs["Color"],p.inputs["Base Color"])
        m.node_tree.links.new(t.outputs["Alpha"],p.inputs["Alpha"])
        if n+".mcmeta" in lookup:
            a=js(n+".mcmeta").get("animation",{}); w,h=i.size
            fw=a.get("width", (min(w,h) if "height" not in a else w))
            fh=a.get("height",fw)
            frames=a.get("frames",[0]); first=frames[0] if frames else 0
            if isinstance(first,dict): first=first.get("index",0)
            if fw>0 and fh>0:
                nx=max(1,w//fw); ox=(first%nx)*fw/w; oy=1-(1+first//nx)*fh/h
                tc=m.node_tree.nodes.new("ShaderNodeTexCoord")
                scale=m.node_tree.nodes.new("ShaderNodeVectorMath");scale.operation="MULTIPLY";scale.inputs[1].default_value=(fw/w,fh/h,1)
                offset=m.node_tree.nodes.new("ShaderNodeVectorMath");offset.operation="ADD";offset.inputs[1].default_value=(ox,oy,0)
                m.node_tree.links.new(tc.outputs["UV"],scale.inputs[0]);m.node_tree.links.new(scale.outputs[0],offset.inputs[0]);m.node_tree.links.new(offset.outputs[0],t.inputs["Vector"])
    materials[tex]=m;return m
for n in file_list("assets/create/textures/",".png"): img(n)

cache={}
def flatten(d,trail=()):
    result={}
    p=d.get("parent")
    if p and p not in trail:
        path=resource("models",p,".json")
        if path in lookup: result=dict(flatten(load(p),trail+(p,)))
    tx={**result.get("textures",{}),**d.get("textures",{})}
    result.update(d);result["textures"]=tx
    return result
def load(mid):
    if mid not in cache:
        path=resource("models",mid,".json")
        cache[mid]=js(path) if path in lookup else {}
    return cache[mid]
def subst(t,tx):
    seen=set()
    while isinstance(t,str) and t.startswith("#"):
        if t in seen:return None
        seen.add(t);t=tx.get(t[1:])
    return t
def mapping(v):return (v[0],-v[2],v[1])
def rot(axis,deg):return Matrix.Rotation(math.radians(deg),3,axis.upper())
def state_rotation(st):
    c=Vector((.5,.5,.5))
    R=rot("Y",-st.get("y",0))@rot("X",-st.get("x",0))
    return lambda v:mapping(c+R@(Vector(v)-c))
def verts_face(a,b,n):
    x,y,z=a; X,Y,Z=b
    return {"north":((X,Y,z),(X,y,z),(x,y,z),(x,Y,z)),
            "south":((x,Y,Z),(x,y,Z),(X,y,Z),(X,Y,Z)),
            "west":((x,Y,z),(x,y,z),(x,y,Z),(x,Y,Z)),
            "east":((X,Y,Z),(X,y,Z),(X,y,z),(X,Y,z)),
            "up":((x,Y,z),(x,Y,Z),(X,Y,Z),(X,Y,z)),
            "down":((x,y,Z),(x,y,z),(X,y,z),(X,y,Z))}[n]
def default_uv(a,b,n):
    x,y,z=a;X,Y,Z=b
    return {"north":(16-X,16-Y,16-x,16-y),"south":(x,16-Y,X,16-y),
            "west":(z,16-Y,Z,16-y),"east":(16-Z,16-Y,16-z,16-y),
            "up":(x,z,X,Z),"down":(x,16-Z,X,16-z)}[n]
def cube_model(d,tf):
    for e in d.get("elements",[]):
        a=e["from"];b=e["to"]
        if len(a)!=3 or len(b)!=3:continue
        rotator=e.get("rotation"); angle=(rotator or {}).get("angle",0)
        origin=Vector(rotator.get("origin",(8,8,8))) if angle else None
        axis=rotator["axis"] if angle else None
        matrix=rot(axis,angle) if angle else None
        def vertex(co):
            q=Vector(co)
            if matrix is not None:
                q=matrix@(q-origin)
                if rotator.get("rescale"):
                    k=1/math.cos(math.radians(angle))
                    for idx,letter in enumerate("xyz"):
                        if letter!=axis:q[idx]*=k
                q+=origin
            return tf(q/16)
        for side,f in e.get("faces",{}).items():
            if side not in ("north","south","west","east","up","down"):continue
            u,v,U,V=f.get("uv",default_uv(a,b,side))
            uv=[(u/16,1-v/16),(u/16,1-V/16),(U/16,1-V/16),(U/16,1-v/16)]
            turns=int(f.get("rotation",0))//90
            uv=uv[turns:]+uv[:turns]
            yield ([vertex(p) for p in verts_face(a,b,side)],uv,subst(f.get("texture"),d["textures"]))
obj_cache={}
def read_obj(path):
    if path not in obj_cache:
        vs=[];uvs=[];faces=[];maps={}; m=None
        for l in raw(path).decode("utf-8",errors="replace").splitlines():
            a=l.strip().split()
            if not a:continue
            k=a[0]; val=a[1:]
            if k=="v":vs.append(tuple(map(float,val[:3])))
            elif k=="vt":uvs.append(tuple(map(float,val[:2])))
            elif k=="mtllib":
                mpath=posixpath.join(posixpath.dirname(path)," ".join(val))
                if mpath in lookup:
                    for line in raw(mpath).decode("utf-8",errors="replace").splitlines():
                        q=line.strip().split()
                        if q and q[0]=="newmtl":m=" ".join(q[1:])
                        if q and q[0]=="map_Kd" and len(q)>1:maps[m]=q[-1]
            elif k=="usemtl":m=" ".join(val)
            elif k=="f":
                def index(s,seq):return int(s)-1 if int(s)>0 else len(seq)+int(s)
                specs=[x.split("/") for x in val]
                if len(specs)>2:
                    faces.append(([vs[index(x[0],vs)] for x in specs], [uvs[index(x[1],uvs)] if len(x)>1 and x[1] else (0,0) for x in specs],m))
        obj_cache[path]=(faces,maps)
    return obj_cache[path]
def draw_model(d,tf):
    loader=d.get("loader")
    if loader=="neoforge:obj":
        path=direct(d["model"])
        if path not in lookup:return
        faces,maps=read_obj(path)
        for vs,uv,m in faces:
            t=subst(maps.get(m),d["textures"])
            # OBJ coordinates already use normalized block units and bottom-origin UVs.
            yield ([tf(v) for v in vs],uv,t)
    elif loader=="neoforge:composite":
        for child in d.get("children",{}).values():
            child=flatten(child)
            child["textures"]={**d["textures"],**child["textures"]}
            yield from draw_model(child,tf)
    else:yield from cube_model(d,tf)
def mesh_for(sts):
    verts=[];faces=[];uvs=[];tex=[];weld={}
    for st in sts:
        mid=st.get("model")
        if not mid:continue
        used_models.add(mid)
        for ps,us,t in draw_model(flatten(load(mid)),state_rotation(st)):
            indices=[]
            for p in ps:
                p=tuple(round(z,7) for z in p)
                if p not in weld:weld[p]=len(verts);verts.append(p)
                indices.append(weld[p])
            if len(set(indices))!=len(indices):continue
            faces.append(indices);uvs.append(us);tex.append(t)
    return verts,faces,uvs,tex
def ob(name,sts,collection,document):
    v,f,u,t=mesh_for(sts)
    if not f:return None
    me=bpy.data.meshes.new(name);me.from_pydata(v,[],f);me.update()
    uv=me.uv_layers.new(name="Minecraft")
    mats={}
    for poly,us,tx in zip(me.polygons,u,t):
        if tx not in mats:mats[tx]=len(me.materials);me.materials.append(material(tx))
        poly.material_index=mats[tx]
        for i,pair in zip(poly.loop_indices,us):uv.data[i].uv=pair
    o=bpy.data.objects.new(name,me);collection.objects.link(o)
    o["create_source"]=document
    o.asset_mark();o.asset_data.description=document
    return o
def choice(x):
    return max(x,key=lambda a:a.get("weight",1)) if isinstance(x,list) else x
def score(state):
    rank=[]
    for k,v in sorted(state.items()):
        pref={"axis":"y","facing":"north","level":"0","part":"single","half":"bottom","state":"retracted","shape":"straight"}.get(k,"false")
        rank.append(0 if v==pref else 1)
    return sum(rank),tuple(rank),tuple(sorted(state.items()))
def state_dict(key):return dict(x.split("=",1) for x in key.split(",") if "=" in x)
def cond(when,state):
    if "OR" in when:return any(cond(c,state) for c in when["OR"])
    if "AND" in when:return all(cond(c,state) for c in when["AND"])
    return all(state.get(k) in str(v).split("|") for k,v in when.items())
def domains(d,values):
    for k,v in d.items():
        if k in ("OR","AND"):
            for x in v:domains(x,values)
        else:values[k].update(str(v).split("|"))
def specs(d):
    if "variants" in d:
        variants=sorted(d["variants"].items(),key=lambda kv:score(state_dict(kv[0])))
        for key,v in variants:yield key,[choice(v)]
    if "multipart" in d:
        a=d["multipart"]; values=collections.defaultdict(set)
        for x in a:domains(x.get("when",{}),values)
        names=sorted(values)
        candidates=[dict(zip(names,v)) for v in itertools.islice(itertools.product(*(sorted(values[n]) for n in names)),4096)]
        for s in sorted(candidates,key=score):
            chosen=[choice(x["apply"]) for x in a if cond(x.get("when",{}),s)]
            if chosen:yield ",".join(k+"="+v for k,v in s.items()),chosen
def coll(name):
    c=bpy.data.collections.new(name);sc.collection.children.link(c);return c
catalog=coll("01 | Create blocks · one representative state")
components=coll("02 | Create mesh library · all model components")
components.hide_viewport=True;components.hide_render=True
names=file_list("assets/create/blockstates/",".json")
for n in names:
    b=n.removeprefix("assets/create/blockstates/").removesuffix(".json")
    for key,sts in specs(js(n)):
        try:o=ob(b,sts,catalog,f"Create block: {b} | state: {key or '(no properties)'}")
        except Exception as e:
            failures["block:"+b]=str(e);continue
        if o:
            i=len(canonical);o.location=((i%24)*2.55,-(i//24)*2.55,0);canonical[b]=key;break
    substitutes={"copycat_panel":"copycat_base/panel","copycat_step":"copycat_base/step","factory_gauge":"factory_gauge/panel_with_bulb"}
    if b not in canonical and b in substitutes:
        p=substitutes[b]
        o=ob(b,[{"model":"create:block/"+p}],catalog,"Original Create model from the runtime assembly: "+p)
        if o:
            i=len(canonical);o.location=((i%24)*2.55,-(i//24)*2.55,0);canonical[b]="Create model component: "+p
            representative_parts[b]=p
    if b not in canonical:failures.setdefault("block:"+b,"No static geometry for any state; dynamic renderer or empty model")
model_count=0
for n in file_list("assets/create/models/block/",".json"):
    p=n.removeprefix("assets/create/models/").removesuffix(".json")
    try:
        o=ob(p.removeprefix("block/"),[{"model":"create:"+p}],components,"Create model: "+p)
        if o:
            i=model_count;o.location=((i%28)*2.2,-(i//28)*2.2,-8.0);model_count+=1
    except Exception as e:failures["model:"+p]=str(e)
report={"create_jar":create.name,"blockstate_definitions":len(names),"blocks_with_static_mesh":len(canonical),"model_components":model_count,"packed_create_textures":sum(k.startswith("assets/create/") for k in images),"packed_dependency_textures":sum(not k.startswith("assets/create/") for k in images),"unresolved_material_references":sorted(missing_textures),"entries_missing_or_failed":failures,"representative_states":canonical,"represented_with_official_parts":representative_parts,
        "limits":["Mesh library does not run Flywheel, world or entity renderers. Runtime-only overlays, fluids, animated mechanical parts and some connected/material substitutions are not reproduced.","One valid static state per block plus separately importable model components. Texture animations are previewed as their first frame. Texture packs are not applied."]}
(out/"Create-资产导入报告.json").write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n")
text=bpy.data.texts.new("START HERE | Import coverage")
text.write(json.dumps({k:v for k,v in report.items() if k!="representative_states"},ensure_ascii=False,indent=2))
for a in bpy.context.screen.areas:
    if a.type=="VIEW_3D":
        a.spaces.active.shading.type="MATERIAL"
        q=a.spaces.active.region_3d;q.view_location=(29,-21,0);q.view_distance=77
        q.view_rotation=(0.84,.41,.168,.304)
bpy.context.preferences.filepaths.save_version=0
# A second scene presents native mechanical pieces at readable scale.
preview=bpy.data.scenes.new("02 | Transmission parts sampler")
world=bpy.data.worlds.new("Warm slate studio")
world.use_nodes=True
world.node_tree.nodes["Background"].inputs[0].default_value=(.083,.105,.137,1)
world.node_tree.nodes["Background"].inputs[1].default_value=.42
preview.world=world
sc.name="01 | Create full asset library"
notes=[("shaft","SHAFT"),("cogwheel","COGWHEEL"),("large_cogwheel","LARGE COGWHEEL"),("gearbox","GEARBOX"),
       ("andesite_casing","ANDESITE CASING"),("brass_casing","BRASS CASING"),("mechanical_piston","PISTON"),("flywheel","FLYWHEEL")]
base=bpy.data.materials.new("Charcoal display plinth");base.diffuse_color=(.045,.071,.087,1)
white=bpy.data.materials.new("Porcelain label lettering");white.use_nodes=True
p=white.node_tree.nodes.get("Principled BSDF");p.inputs["Base Color"].default_value=(.85,.88,.82,1)
p.inputs["Emission Color"].default_value=(.51,.66,.66,1);p.inputs["Emission Strength"].default_value=.55
def sample_obj(name,data,xyz=(0,0,0)):
    o=bpy.data.objects.new(name,data);preview.collection.objects.link(o);o.location=xyz;return o
def label(name,x,y,size):
    c=bpy.data.curves.new(name,"FONT");c.body=name;c.align_x="CENTER";c.size=size;c.materials.append(white);c.extrude=.001
    sample_obj(name,c,(x,y,.016))
def slab(x,y):
    to=[(i*.98,j*.86,k*.095) for k in [-1,0] for j in [-1,1] for i in [-1,1]]
    m=bpy.data.meshes.new("Plinth");m.from_pydata(to,[],[(0,2,3,1),(4,5,7,6),(0,1,5,4),(1,3,7,5),(3,2,6,7),(2,0,4,6)])
    m.materials.append(base)
    o=sample_obj("Plinth",m,(x,y,0))
    b=o.modifiers.new("Edge","BEVEL");b.width=.035;b.segments=3
for i,(k,title) in enumerate(notes):
    o=catalog.objects.get(k)
    if not o:continue
    x=(i%4-1.5)*2.38;y=(.5-i//4)*2.13
    n=o.copy();n.asset_clear();preview.collection.objects.link(n)
    from mathutils import Vector
    vs=[Vector(q.co) for q in n.data.vertices]
    a=Vector([min(v[j] for v in vs) for j in range(3)])
    b=Vector([max(v[j] for v in vs) for j in range(3)])
    factor=min(.92,1.50/max(b-a))
    n.scale=(factor,)*3;n.location=(x-factor*(a.x+b.x)/2,y-factor*(a.y+b.y)/2+.10,.035-factor*a.z)
    slab(x,y);label(title,x,y-.72,.125)
label("CREATE  /  TRANSMISSION LIBRARY",0,2.74,.21)
label("SOURCE MODELS  +  ORIGINAL TEXTURES    /    6.0.10",0,2.47,.108)
def look(o,where):o.rotation_euler=(Vector(where)-o.location).to_track_quat("-Z","Y").to_euler()
for name,xyz,p,size,color in [("Key",(-4,-4,8),1100,8,(1,.91,.76)),("Cool fill",(4,2,6),850,6,(.65,.83,1))]:
    ld=bpy.data.lights.new(name,"AREA");ld.energy=p;ld.shape="DISK";ld.size=size;ld.color=color
    look(sample_obj(name,ld,xyz),(0,0,0))
cam=bpy.data.cameras.new("Sampler camera");cam.type="ORTHO";cam.ortho_scale=10.5
preview.camera=sample_obj("Sampler camera",cam,(.2,-7.2,10.5))
look(preview.camera,(0,.18,0))
preview.render.engine="CYCLES";preview.cycles.samples=14;preview.cycles.use_denoising=False
preview.render.resolution_x=1120;preview.render.resolution_y=620;preview.render.resolution_percentage=100
preview.render.threads_mode="FIXED";preview.render.threads=6
preview.render.filepath=str(out/"Create-传动件原版预览.png")
bpy.ops.wm.save_as_mainfile(filepath=str(out/"Create-6.0.10-方块模型与材质.blend"),compress=True)
bpy.ops.render.render(scene=preview.name,write_still=True)
print("CREATE_IMPORT_RESULT",json.dumps({k:v for k,v in report.items() if not isinstance(v,(list,dict))}))
for p in picture_dir.iterdir():p.unlink()
picture_dir.rmdir()
