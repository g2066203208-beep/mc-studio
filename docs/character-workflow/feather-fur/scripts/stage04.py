import bpy,numpy as np
import os; R=os.environ['FEATHER_FUR_OUTPUT'];s=bpy.context.scene;ball=bpy.data.objects['Lesson 01 | rounded quad sphere'];g=ball.modifiers[0].node_group;n=g.nodes;l=g.links
ins=next(x for x in n if x.bl_idname=='GeometryNodeInstanceOnPoints');rot=next(x for x in n if x.bl_idname=='GeometryNodeRotateInstances')
fr=n.new('NodeFrame');fr.label='Animation | time + spatial noise, before local variation'
def new(id,loc,label=''):
 x=n.new(id);x.parent=fr;x.location=loc;x.label=label;return x
time=new('GeometryNodeInputSceneTime',(-800,40),'Scene frame')
div=new('ShaderNodeMath',(-620,40),'Speed: Frame / 350');div.operation='DIVIDE';div.inputs[1].default_value=350.;l.new(time.outputs['Frame'],div.inputs[0])
comb=new('ShaderNodeCombineXYZ',(-440,40),'Travel in X');l.new(div.outputs[0],comb.inputs[0])
pos=new('GeometryNodeInputPosition',(-440,240),'Each instance position');add=new('ShaderNodeVectorMath',(-240,150));add.operation='ADD';l.new(pos.outputs[0],add.inputs[0]);l.new(comb.outputs[0],add.inputs[1])
noise=new('ShaderNodeTexNoise',(-40,150),'Spatial noise');noise.noise_dimensions='3D';noise.inputs['Scale'].default_value=5.;l.new(add.outputs[0],noise.inputs['Vector'])
minus=new('ShaderNodeVectorMath',(170,150),'Center the noise');minus.operation='SUBTRACT';minus.inputs[1].default_value=(.5,.5,.5);l.new(noise.outputs['Color'],minus.inputs[0])
amp=new('ShaderNodeVectorMath',(370,150),'Small local X tilt');amp.operation='MULTIPLY';amp.inputs[1].default_value=(.7,.15,.15);l.new(minus.outputs[0],amp.inputs[0])
e=new('FunctionNodeEulerToRotation',(570,150));l.new(amp.outputs[0],e.inputs[0])
anim=new('GeometryNodeRotateInstances',(770,150),'Rotate instances locally before variation');anim.inputs['Local Space'].default_value=True;l.new(ins.outputs[0],anim.inputs['Instances']);l.new(e.outputs[0],anim.inputs['Rotation']);l.new(anim.outputs[0],rot.inputs['Instances'])
s.frame_start=1;s.frame_end=240;s.render.fps=24
def coords(frame):
 s.frame_set(frame);bpy.context.view_layer.update();geo=ball.evaluated_get(bpy.context.evaluated_depsgraph_get()).evaluated_geometry();return np.asarray([v.co[:] for v in geo.mesh.vertices],dtype=np.float32)
a=coords(1);b=coords(175);assert a.shape==b.shape
print('ANIMATION_QA_VERTICES',len(a),'MAX_VERTEX_MOVEMENT',float(np.max(np.linalg.norm(a-b,axis=1))),'MEAN',float(np.mean(np.linalg.norm(a-b,axis=1))),flush=True)
s.frame_set(1);bpy.ops.wm.save_as_mainfile(filepath=R+'/Feather_Fur_Lesson_04_Procedural_Motion.blend',compress=True)
s.render.resolution_x=640;s.render.resolution_y=500;s.cycles.samples=8
for frame in [1,175]:
 s.frame_set(frame);s.render.filepath=R+f'/localref/Feather_Fur_Lesson_04_Frame{frame:03}.png';bpy.ops.render.render(write_still=True)
