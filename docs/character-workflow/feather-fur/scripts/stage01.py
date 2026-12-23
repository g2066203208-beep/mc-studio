import bpy,math
from mathutils import Vector
import os; R=os.environ['FEATHER_FUR_OUTPUT']
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene
bpy.ops.mesh.primitive_cube_add(size=2);ball=bpy.context.object;ball.name='Lesson 01 | rounded quad sphere'
bpy.ops.object.mode_set(mode='EDIT');bpy.ops.mesh.select_all(action='SELECT');bpy.ops.mesh.subdivide(number_cuts=11);bpy.ops.object.mode_set(mode='OBJECT')
for v in ball.data.vertices:v.co.normalize()
for p in ball.data.polygons:p.use_smooth=True
def material(name,col):
 m=bpy.data.materials.new(name);m.diffuse_color=(*col,1);m.use_nodes=True;m.node_tree.nodes.get('Principled BSDF').inputs['Base Color'].default_value=(*col,1);m.node_tree.nodes.get('Principled BSDF').inputs['Roughness'].default_value=.85;return m
mat=material('Neutral gray feather practice',(.48,.50,.52));ball.data.materials.append(mat)
# Single subdivided ellipse, with a shallow Z fold and root at the origin.
verts=[];faces=[];rows=11;cols=5;L=.28;W=.14
for i in range(rows):
 t=i/(rows-1);f=max(.055,math.sin(math.pi*t)**.72);y=-L*t
 for j in range(cols):
  u=j/(cols-1)*2-1;verts.append((W*.5*f*u,y,.02*math.sin(math.pi*t)*(1-u*u)+.036*t*t))
for i in range(rows-1):
 for j in range(cols-1):q=i*cols+j;faces.append((q,q+1,q+cols+1,q+cols))
m=bpy.data.meshes.new('Feather ellipse quad template');m.from_pydata(verts,[],faces);m.update();feather=bpy.data.objects.new('Single Feather | source mesh',m);s.collection.objects.link(feather);feather.data.materials.append(mat);feather.location=(1.65,0,.25)
for p in m.polygons:p.use_smooth=True
# Follow tutorial: surface scatter, use actual feather asset, density 150.
g=bpy.data.node_groups.new('Lesson 01 | scatter feather on surface','GeometryNodeTree');g.interface.new_socket(name='Geometry',in_out='INPUT',socket_type='NodeSocketGeometry');g.interface.new_socket(name='Geometry',in_out='OUTPUT',socket_type='NodeSocketGeometry');g.interface.new_socket(name='Density',in_out='INPUT',socket_type='NodeSocketFloat').default_value=150.
mod=ball.modifiers.new('Scatter on Surface — lesson 01','NODES');mod.node_group=g;n=g.nodes;l=g.links
inp=n.new('NodeGroupInput');inp.location=(-700,0);out=n.new('NodeGroupOutput');out.location=(650,0)
dist=n.new('GeometryNodeDistributePointsOnFaces');dist.location=(-490,100);l.new(inp.outputs['Geometry'],dist.inputs['Mesh']);l.new(inp.outputs['Density'],dist.inputs['Density'])
obj=n.new('GeometryNodeObjectInfo');obj.location=(-490,-180);obj.inputs['Object'].default_value=feather;obj.inputs['As Instance'].default_value=True
ins=n.new('GeometryNodeInstanceOnPoints');ins.location=(100,100);l.new(dist.outputs['Points'],ins.inputs['Points']);l.new(obj.outputs['Geometry'],ins.inputs['Instance'])
# Surface normal from distribution, then constrain the longitudinal axis to world-up
# (the feather mesh extends along local minus Y), with Z remaining the surface normal.
try:al=n.new('FunctionNodeAlignRotationToVector')
except:al=n.new('FunctionNodeAlignEulerToVector')
al.axis='Y';al.pivot_axis='Z';al.location=(-180,100);al.inputs['Vector'].default_value=(0,0,1);l.new(dist.outputs['Rotation'],al.inputs['Rotation']);l.new(al.outputs['Rotation'],ins.inputs['Rotation'])
join=n.new('GeometryNodeJoinGeometry');join.location=(400,0);l.new(inp.outputs['Geometry'],join.inputs[0]);l.new(ins.outputs['Instances'],join.inputs[0]);l.new(join.outputs[0],out.inputs[0])
# Neutral studio view, not a character change.
world=bpy.data.worlds.new('Practice studio');s.world=world;world.use_nodes=True;world.node_tree.nodes.get('Background').inputs[0].default_value=(.21,.23,.26,1);world.node_tree.nodes.get('Background').inputs[1].default_value=.65
def light(name,loc,e,size):
 d=bpy.data.lights.new(name,'AREA');d.energy=e;d.shape='DISK';d.size=size;o=bpy.data.objects.new(name,d);s.collection.objects.link(o);o.location=loc;o.rotation_euler=(-o.location).to_track_quat('-Z','Y').to_euler()
light('Key',(-3,-4,5),800,4);light('Fill',(4,-2,2),350,3)
d=bpy.data.cameras.new('Lesson camera');cam=bpy.data.objects.new('Lesson camera',d);s.collection.objects.link(cam);s.camera=cam;d.type='ORTHO';d.ortho_scale=3.4;cam.location=(.35,-6,1.2);cam.rotation_euler=(Vector((.25,0,0))-cam.location).to_track_quat('-Z','Y').to_euler()
s.render.engine='CYCLES';s.cycles.samples=16;s.render.resolution_x=800;s.render.resolution_y=630;s.render.resolution_percentage=100
bpy.context.view_layer.update();ev=ball.evaluated_get(bpy.context.evaluated_depsgraph_get());geo=ev.evaluated_geometry();print('LESSON_SPHERE',len(ball.data.polygons),'FEATHER',len(m.polygons),'DENSITY',150,flush=True)
bpy.ops.wm.save_as_mainfile(filepath=R+'/Feather_Fur_Lesson_01_Surface_Scatter.blend',compress=True);s.render.filepath=R+'/localref/Feather_Fur_Lesson_01.png';bpy.ops.render.render(write_still=True)
