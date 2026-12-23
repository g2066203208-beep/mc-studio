import bpy,math
import os; R=os.environ['FEATHER_FUR_OUTPUT'];s=bpy.context.scene;ball=bpy.data.objects['Lesson 01 | rounded quad sphere'];g=ball.modifiers[0].node_group;n=g.nodes;l=g.links;ins=next(x for x in n if x.bl_idname=='GeometryNodeInstanceOnPoints');join=next(x for x in n if x.bl_idname=='GeometryNodeJoinGeometry')
# Demonstrated control ranges, not arbitrary rotations.
rv=n.new('FunctionNodeRandomValue');rv.data_type='FLOAT_VECTOR';rv.label='Controlled local tilt: X −25°, Y/Z ±15°';rv.inputs['Min'].default_value=(math.radians(-25),math.radians(-15),math.radians(-15));rv.inputs['Max'].default_value=(0,math.radians(15),math.radians(15));rv.inputs['Seed'].default_value=17
e=n.new('FunctionNodeEulerToRotation');l.new(rv.outputs['Value'],e.inputs[0])
rot=n.new('GeometryNodeRotateInstances');rot.label='Local tilt, preserve main downward alignment';l.new(ins.outputs[0],rot.inputs['Instances']);l.new(e.outputs[0],rot.inputs['Rotation']);rot.inputs['Local Space'].default_value=True
sz=n.new('FunctionNodeRandomValue');sz.data_type='FLOAT';sz.label='Uniform size ±15%';sz.inputs['Min'].default_value=.85;sz.inputs['Max'].default_value=1.15;sz.inputs['Seed'].default_value=23;l.new(sz.outputs['Value'],ins.inputs['Scale'])
off=n.new('FunctionNodeRandomValue');off.data_type='FLOAT_VECTOR';off.label='Tiny Y offset only';off.inputs['Min'].default_value=(0,-.005,0);off.inputs['Max'].default_value=(0,.005,0);off.inputs['Seed'].default_value=31
tr=n.new('GeometryNodeTranslateInstances');l.new(rot.outputs[0],tr.inputs['Instances']);l.new(off.outputs['Value'],tr.inputs['Translation']);tr.inputs['Local Space'].default_value=True
for link in list(join.inputs[0].links):
 if link.from_node==ins:l.remove(link)
l.new(tr.outputs[0],join.inputs[0]);rv.location=(-180,-360);e.location=(25,-350);rot.location=(360,110);tr.location=(570,110);sz.location=(-200,-150);off.location=(350,-200);join.location=(790,0);next(x for x in n if x.type=='GROUP_OUTPUT').location=(1000,0)
bpy.ops.wm.save_as_mainfile(filepath=R+'/Feather_Fur_Lesson_02_Controlled_Variation.blend',compress=True);s.render.filepath=R+'/localref/Feather_Fur_Lesson_02.png';bpy.ops.render.render(write_still=True)
