import bpy,math
import os; R=os.environ['FEATHER_FUR_OUTPUT'];s=bpy.context.scene;ball=bpy.data.objects['Lesson 01 | rounded quad sphere'];g=ball.modifiers[0].node_group;n=g.nodes;l=g.links;dist=next(x for x in n if x.bl_idname=='GeometryNodeDistributePointsOnFaces');ins=next(x for x in n if x.bl_idname=='GeometryNodeInstanceOnPoints')
for name in ['Feather_Density','Feather_Size']:
 v=ball.vertex_groups.new(name=name);v.add(list(range(len(ball.data.vertices))),1.,'REPLACE')
def named(name):
 x=n.new('GeometryNodeInputNamedAttribute');x.data_type='FLOAT';x.inputs['Name'].default_value=name;return x.outputs['Attribute']
def mul(a,b):
 x=n.new('ShaderNodeMath');x.operation='MULTIPLY';l.new(a,x.inputs[0]);l.new(b,x.inputs[1]);return x.outputs[0]
l.new(mul(dist.inputs['Density'].links[0].from_socket,named('Feather_Density')),dist.inputs['Density'])
scale=ins.inputs['Scale'].links[0].from_socket;l.new(mul(scale,named('Feather_Size')),ins.inputs['Scale'])
# Narrow per-feather gradients so they don't put back fake hard shadows.
mat=bpy.data.objects['Single Feather | source mesh'].data.materials[0];nt=mat.node_tree
for x in nt.nodes:
 if x.label=='Longitudinal UV gradient':
  for el,v in zip(x.color_ramp.elements,[.85,.78,.66]):el.color=(v,v,v,1)
 if x.label=='Warm orange ramp':
  for el,v in zip(x.color_ramp.elements,[(.49,.135,.006,1),(.80,.27,.015,1),(1.,.44,.035,1)]):el.color=v
 if x.label=='Fresnel rim mask':
  x.color_ramp.elements[1].position=.80
 if x.label=='Rim brightness only':x.inputs['Value'].default_value=2.5
# Verify weight-painted control by actual evaluated mesh count.
def count(w):
 ball.vertex_groups['Feather_Density'].add(list(range(len(ball.data.vertices))),w,'REPLACE');bpy.context.view_layer.update();e=ball.evaluated_get(bpy.context.evaluated_depsgraph_get()).evaluated_geometry();return len(e.mesh.polygons)
print('DENSITY_QA',[(w,count(w)) for w in [0,.5,1]],flush=True)
s.render.engine='BLENDER_EEVEE';print('EEVEE_CONFIG',[(p.identifier) for p in s.eevee.bl_rna.properties if 'ray' in p.identifier or 'shadow' in p.identifier],flush=True)
if hasattr(s.eevee,'use_raytracing'):s.eevee.use_raytracing=False
s.frame_set(1);s.render.resolution_x=800;s.render.resolution_y=630;s.render.resolution_percentage=100
bpy.ops.wm.save_as_mainfile(filepath=R+'/Feather_Fur_Lesson_07_Final_Editable.blend',compress=True);s.render.filepath=R+'/localref/Feather_Fur_Lesson_07_Eevee.png';bpy.ops.render.render(write_still=True)
