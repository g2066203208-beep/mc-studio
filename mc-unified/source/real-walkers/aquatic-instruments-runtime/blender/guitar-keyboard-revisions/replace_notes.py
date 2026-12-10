import bpy, math
from pathlib import Path
from mathutils import Vector, Matrix
out=Path(__file__).resolve().parent
s=bpy.context.scene
source=out.parent.parent/'aquatic-seven-rhythm/Seven-Ocean-Notes.blend'
chosen=['小丑鱼','金枪鱼','小河豚','银鱼','剑鱼']
with bpy.data.libraries.load(str(source),link=False) as (available,imported):
    imported.objects=[next(n for n in available.objects if n.startswith(species+' · ')) for species in chosen]
    names=list(imported.objects)
# Refine the tiny silverfish into a readable tapered head and forked tail.
silver=imported.objects[3]
blue,shine,edge,eye=[silver.data.materials[i] for i in (0,1,2,4)]
rows=['..T.........EEE....','..TTEEEEEEEESSSSE..','...ETSSSSSSSSSOSSE.','...ETBBBBBBBBBSSSSE','..TTEBBBBBBBBBSSSE.','..T....EEEEEEEE....']
vertices=[]; faces=[]; pigments=[]
quad=[(0,2,3,1),(4,5,7,6),(0,1,5,4),(2,6,7,3),(0,4,6,2),(1,3,7,5)]
for y,row in enumerate(reversed(rows)):
    for x,ch in enumerate(row):
        if ch=='.':continue
        n=len(vertices)
        vertices.extend(((x+vx)*.08,(y+vy)*.08,vz*.065) for vz in (-.5,.5) for vy in (-.5,.5) for vx in (-.5,.5))
        faces.extend(tuple(n+j for j in q) for q in quad)
        pigments.extend(['BSET'.index(ch) if ch in 'BSE' else (2 if ch=='T' else 3)]*6)
mesh=bpy.data.meshes.new('Silverfish · refined voxel silhouette')
mesh.from_pydata(vertices,[],faces);mesh.update()
for m in (blue,shine,edge,eye):mesh.materials.append(m)
for poly,ink in zip(mesh.polygons,pigments):poly.material_index=ink
silver.data=mesh
palette=[(8,16,.045),(18,8,.035),(27,6,.030),(38,10,.050),(49,7,.045)]
col=bpy.data.collections.new('06 · Real voxel fish notes')
s.collection.children.link(col)
# Keep the wave rig. Project positions through the player camera to verify screen direction.
for ob in list(s.objects):
    if ob.name.startswith('Note '): bpy.data.objects.remove(ob,do_unlink=True)
tide=bpy.data.objects['Ocean-surface tide · tiny drift']
def rail(t,l):
    return Vector((-12.55-.83*(-5+40*t),-35-.43*(-6.0+5.8*math.sin(math.pi*t)+.29*l-1.08),
                  9.45+.83*(9.1+l*3.98+1.45*math.sin(math.pi*t)+.38*t)))
# Voxel fish authored with heads +X and bodies in XY. Orient heads left,
# bellies down and retain voxel-depth in Y.
for l,(fish,(shift,period,amp)) in enumerate(zip(imported.objects,palette)):
    fish.name=f'Fish · lane {l+1} · {chosen[l]}'
    col.objects.link(fish);fish.parent=tide
    coords=[v.co.copy() for v in fish.data.vertices]
    xmin,xmax=min(v.x for v in coords),max(v.x for v in coords)
    ymin,ymax=min(v.y for v in coords),max(v.y for v in coords)
    span=xmax-xmin
    scale=min(3.5/span,1.98/max(.08,ymax-ymin))
    for v,old in zip(fish.data.vertices,coords):
        v.co=Vector(((old.x-(xmax+xmin)/2)*scale,old.z*scale*2.0,(old.y-(ymax+ymin)/2)*scale))
    fish.data.update()
    fish.shape_key_add(name='Rest')
    for sign,name in [(-1,'Tail inward'),(1,'Tail outward')]:
        key=fish.shape_key_add(name=name)
        for v,old in zip(key.data,coords):
            tail=(1-(old.x-xmin)/span)**2.6
            v.co.y+=sign*tail*.58
            v.co.z+=sign*tail*.20
        for frame in range(1,98,2):
            key.value=max(0,sign*math.sin((frame+l*2)*math.tau/(period+10)))
            key.keyframe_insert('value',frame=frame)
    # An uninterrupted pass, staggered across the five rails.
    a=[.87,.52,.72,.38,.94][l]
    b=[.50,.20,.35,.03,.57][l]
    for frame in list(range(1,97,2))+[96]:
        t=a+(b-a)*(frame-1)/95
        fish.location=rail(t,l)+Vector((0,1.05,.62+amp*math.sin((frame+shift)*.24)))
        fish.rotation_euler.z=.09*math.sin((frame+shift)*.28)
        for prop in ('location','rotation_euler'):fish.keyframe_insert(prop,frame=frame)
    fish['lane']=l+1
    fish['movement']='right to left, voxel silhouette and independent oscillating tail'
    assert len(fish.data.shape_keys.key_blocks)==3
for f in bpy.data.actions:
    for fc in f.fcurves:
        if fc.data_path in ('location','rotation_euler','value'):
            for k in fc.keyframe_points:k.interpolation='LINEAR'
from bpy_extras.object_utils import world_to_camera_view as project
s.frame_set(1); start=[project(s,s.camera,f.matrix_world.translation).x for f in imported.objects]
s.frame_set(93); end=[project(s,s.camera,f.matrix_world.translation).x for f in imported.objects]
assert all(0<b<a<1 for a,b in zip(start,end)), (start,end)
assert project(s,s.camera,imported.objects[0].matrix_world@Vector((1,0,0))).x < project(s,s.camera,imported.objects[0].matrix_world.translation).x
s.frame_set(49);s['prototype']='Five 3D guitar lanes with voxel fish. Blender only.'
bpy.context.preferences.filepaths.save_version=0
s.render.filepath=str(out/'Guitar-3D-Fish.png')
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Aquatic-Guitar-3D-Fish.blend'),compress=True)
s.cycles.samples=18
bpy.ops.render.render(write_still=True)
s.render.resolution_percentage=60;s.cycles.samples=8
for i,f in enumerate(range(1,97,4)):
    s.frame_set(f);s.render.filepath=str(out/'frames'/f'{i:03}.png');bpy.ops.render.render(write_still=True)
