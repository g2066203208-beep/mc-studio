"""Export the accepted original Blender mesh, not a regenerated look."""
import bpy,struct,sys,hashlib,json
from pathlib import Path
from collections import Counter, defaultdict

input=Path(bpy.data.filepath); out=Path(sys.argv[-1])
if input.name=="Real-Walkers-Aquatic-Tier03-Offense.blend":
    index={"螳螂虾":0,"枪虾":1,"电鳗":2}; tier=3
elif input.name=="Real-Walkers-Aquatic-Tier04-Recovery.blend" and input.parent.name=="aquatic-t4-remake":
    index={"海星":0,"美西螈":1,"灯塔水母":2}; tier=4
elif input.name=="Real-Walkers-Aquatic-Tier06-Colossi.blend" and input.parent.name=="aquatic-t6-spot":
    index={"大鲸":0,"大章鱼":1,"虎鲸":2}; tier=6
elif input.name=="Real-Walkers-Aquatic-Tier01-Face-Preserved.blend" and input.parent.name=="aquatic-cute-t1":
    index={"海龟":0,"河豚":1,"鱿鱼":2}; tier=1
elif input.name=="Real-Walkers-Aquatic-Tier02-Tracking.blend" and input.parent.name=="aquatic-t2":
    index={"海豚":0,"鲨鱼":1,"鳄鱼":2}; tier=2
elif input.name=="Real-Walkers-Aquatic-Tier05-Charm.blend" and input.parent.name=="aquatic-t5":
    index={"美人鱼":0,"鮟鱇鱼":1,"守卫者":2}; tier=5
else:
    raise ValueError(f"Unexpected or superseded mesh source: {input}")
roots=[o for o in bpy.data.objects if o.get("species") in index and o.get("model") in ("Steve","Alex")]
roots.sort(key=lambda o:(index[o["species"]],o["model"]=="Alex"))
assert len(roots)==6
payload=bytearray(f"AQ0{tier}".encode("ascii"))
report={"original_blend":input.name,"sha256":hashlib.sha256(input.read_bytes()).hexdigest(),"models":[]}
for root in roots:
    slim=root["model"]=="Alex"
    children=sorted((c for c in root.children if c.get("aquatic_accessory")),key=lambda c:c.name)
    assert children and (tier!=3 or len(children)==(4,3,2)[index[root["species"]]])
    parts=[]
    staged=bytearray()
    for obj in children:
        voxels=json.loads(obj["voxels_json"])
        colors={tuple(v[:3]):v[3] for v in voxels}
        mesh=obj.data
        assert len(voxels)==len(colors)==obj["voxel_count"]
        assert obj["pixel_unit"]==1
        # Work out bone anchors in canonical rest space (not the posed world).
        meanx=sum(x+.5 for x,y,z,c in voxels)/len(voxels)
        claw=any(tag in obj.name for tag in ("锤","钳"))
        bone=1 if "头罩" in obj.name else 2 if claw and meanx<0 else 3 if claw else 0
        if tier==4:
            # Head clips, gills, bell and hanging filaments follow the head.
            # Root attachment comes from geometry for unknown part names.
            meanz=sum(z+.5 for x,y,z,c in voxels)/len(voxels)
            bone=int(meanz>=23 or any(tag in obj.name for tag in ("头","鳃","扣","伞","触须","口腕")))
        if tier==6:
            meanz=sum(z+.5 for x,y,z,c in voxels)/len(voxels)
            bone=int(not any(tag in obj.name for tag in ("背","尾","胸鳍","触腕")) and (meanz>=25 or any(tag in obj.name for tag in ("头罩","头盔","额冠","头饰","额头"))))
        if tier in (1,2,5):
            meanz=sum(z+.5 for x,y,z,c in voxels)/len(voxels)
            bone=int(("头罩" in obj.name or "眉脊" in obj.name or "独眼冠" in obj.name
                 or "耳鳍" in obj.name or "侧鳃" in obj.name or "诱饵" in obj.name)
                 or (meanz>=25 and not any(tag in obj.name for tag in ("背","尾","胸鳍"))))
        # Blender geometry is already a culled voxel shell. Verify it against
        # voxels and read its material index through the original color names.
        faces=[]
        by_bone=defaultdict(list)
        bone_colors=defaultdict(dict)
        for poly in mesh.polygons:
            coords=[mesh.vertices[i].co for i in poly.vertices]
            assert len(coords)==4 and all(abs(x-round(x))<.00001 for co in coords for x in co)
            norm=[round(v) for v in poly.normal]
            pivot=[min(round(c[i]) for c in coords) - int(norm[i]>0) for i in range(3)]
            color=colors[tuple(pivot)]
            assert mesh.materials[poly.material_index].name.endswith(color), (mesh.materials[poly.material_index].name,color)
            assert tuple(pivot[i]+norm[i] for i in range(3)) not in colors
            # Model space y points down; the axis interchange keeps the
            # handedness of the coordinate system and preserves winding.
            face_bone=bone
            if tier==5 and "侧鳍与耳鳍" in obj.name:
                face_bone=int(pivot[2]>=24)
            if tier==5 and "短鳍和侧鳃" in obj.name:
                face_bone=int(pivot[2]>=26 and abs(pivot[0]+.5)<5)
            x0,y0,z0 = (0,0,0) if face_bone in (0,1) else (-5,2,0) if face_bone==2 else (5,2,0)
            if slim and face_bone in (2,3): y0+=.5
            face=struct.pack(">Ibbb",0xFF000000|int(color,16),norm[0],-norm[2],norm[1])
            # 1/16 pixel fixed point for half-pixel slim shoulder anchors.
            for bx,by,bz in coords:
                face+=struct.pack(">hhh",round((bx-x0)*16),round((24-bz-y0)*16),round((by-z0)*16))
            faces.append(face)
            by_bone[face_bone].append(face)
            bone_colors[face_bone][tuple(pivot)]=color
        expected=sum(tuple(v[i]+n[i] for i in range(3)) not in colors
             for v in colors for n in [(-1,0,0),(1,0,0),(0,-1,0),(0,1,0),(0,0,-1),(0,0,1)])
        assert len(faces)==len(set(faces))==expected
        for face_bone, section in sorted(by_bone.items()):
            staged.extend(struct.pack(">BH",face_bone,len(section)))
            staged.extend(b"".join(section))
            part_colors=colors if len(by_bone)==1 else bone_colors[face_bone]
            parts.append(dict(name=obj.name,voxels=len(part_colors),quads=len(section),bone=face_bone,colors=dict(Counter(part_colors.values()))))
    payload.extend(struct.pack(">BBB",index[root["species"]],slim,len(parts)))
    payload.extend(staged)
    report["models"].append(dict(species=root["species"],model=root["model"],parts=parts))
out.write_bytes(payload)
out.with_suffix(".json").write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n")
print("Aquatic original export",len(roots),len(payload),sum(p["quads"] for r in report["models"] for p in r["parts"]))
