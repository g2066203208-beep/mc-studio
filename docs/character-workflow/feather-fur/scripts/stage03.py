import bpy
import os; R=os.environ['FEATHER_FUR_OUTPUT'];s=bpy.context.scene;ball=bpy.data.objects['Lesson 01 | rounded quad sphere'];g=ball.modifiers[0].node_group;n=g.nodes;l=g.links;tr=next(x for x in n if x.bl_idname=='GeometryNodeTranslateInstances');join=next(x for x in n if x.bl_idname=='GeometryNodeJoinGeometry');out=next(x for x in n if x.type=='GROUP_OUTPUT')
src=bpy.data.objects.new('Hidden normal source | subdivided smooth sphere',ball.data.copy());s.collection.objects.link(src);src.matrix_world=ball.matrix_world.copy();sub=src.modifiers.new('Smooth reference normal','SUBSURF');sub.levels=2;sub.render_levels=2;src.hide_render=True;src.hide_set(True)
oi=n.new('GeometryNodeObjectInfo');oi.inputs['Object'].default_value=src;oi.location=(570,-340)
normal=n.new('GeometryNodeInputNormal');normal.location=(570,-500)
sample=n.new('GeometryNodeSampleNearestSurface');sample.data_type='FLOAT_VECTOR';sample.label='Sample the smooth source surface normal';sample.location=(790,-340);l.new(oi.outputs['Geometry'],sample.inputs['Mesh']);l.new(normal.outputs['Normal'],sample.inputs['Value'])
real=n.new('GeometryNodeRealizeInstances');real.location=(790,100);l.new(tr.outputs[0],real.inputs[0])
sn=n.new('GeometryNodeSetMeshNormal');sn.mode='FREE';sn.domain='POINT';sn.location=(1040,100);print('SET_NORMAL_SOCKETS',[(x.name, str(x.default_value) if hasattr(x,'default_value') else '') for x in sn.inputs],flush=True)
bpy.data.objects['Single Feather | source mesh'].data.flip_normals()
# Custom vertex normals in object space; geometry remains intact.
for x in sn.inputs:
 if x.name in ('Normal','Custom Normal'):l.new(sample.outputs['Value'],x)
 if x.name=='Mesh' or x.name=='Geometry':l.new(real.outputs[0],x)
for link in list(join.inputs[0].links):
 if link.from_node==tr:l.remove(link)
l.new(sn.outputs[0],join.inputs[0]);join.location=(1260,0);out.location=(1450,0)
bpy.context.view_layer.update();e=ball.evaluated_get(bpy.context.evaluated_depsgraph_get()).evaluated_geometry();print('EVAL_MESH',len(e.mesh.polygons),[(x.name,x.domain) for x in e.mesh.attributes if 'normal' in x.name],flush=True)
bpy.ops.wm.save_as_mainfile(filepath=R+'/Feather_Fur_Lesson_03_Sampled_Normals.blend',compress=True);s.render.filepath=R+'/localref/Feather_Fur_Lesson_03.png';bpy.ops.render.render(write_still=True)
