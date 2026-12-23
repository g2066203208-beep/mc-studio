import bpy
import os; R=os.environ['FEATHER_FUR_OUTPUT'];s=bpy.context.scene;ball=bpy.data.objects['Lesson 01 | rounded quad sphere'];f=bpy.data.objects['Single Feather | source mesh'];m=f.data
uv=m.uv_layers.new(name='FeatherUV')
for poly in m.polygons:
 for li in poly.loop_indices:
  k=m.loops[li].vertex_index;i,j=divmod(k,5);uv.data[li].uv=(j/4,i/10)
mat=f.data.materials[0];mat.name='feather_mat | UV gradient fine noise color rim';nt=mat.node_tree;n=nt.nodes;l=nt.links;bs=n.get('Principled BSDF');bs.inputs['Roughness'].default_value=1.;bs.inputs['Metallic'].default_value=0.;a=next(x for x in n if x.type=='VERTEX_COLOR')
def ramp(label,points):
 q=n.new('ShaderNodeValToRGB');q.label=label;cr=q.color_ramp;cr.interpolation='B_SPLINE';p0,p1=points[0],points[-1];cr.elements[0].position=p0[0];cr.elements[0].color=p0[1];cr.elements[1].position=p1[0];cr.elements[1].color=p1[1]
 for p,c in points[1:-1]:cr.elements.new(p).color=c
 return q
coord=n.new('ShaderNodeUVMap');coord.uv_map='FeatherUV';coord.location=(-1000,200)
sep=n.new('ShaderNodeSeparateXYZ');sep.location=(-800,200);l.new(coord.outputs[0],sep.inputs[0])
grad=ramp('Longitudinal UV gradient',[(0,(.9,.9,.9,1)),(.6,(.65,.65,.65,1)),(1,(.23,.23,.23,1))]);grad.location=(-600,250);l.new(sep.outputs['Y'],grad.inputs[0])
mapping=n.new('ShaderNodeMapping');mapping.location=(-800,-170);mapping.inputs['Scale'].default_value=(5,1,1);l.new(coord.outputs[0],mapping.inputs['Vector'])
noise=n.new('ShaderNodeTexNoise');noise.location=(-600,-170);noise.inputs['Scale'].default_value=2.;noise.inputs['Distortion'].default_value=1.1;l.new(mapping.outputs[0],noise.inputs['Vector'])
fine=ramp('Feather longitudinal fine lines',[(0,(.35,.35,.35,1)),(1,(.95,.95,.95,1))]);fine.location=(-390,-170);l.new(noise.outputs['Fac'],fine.inputs[0])
mix=n.new('ShaderNodeMixRGB');mix.label='Gradient + subtle stretched noise';mix.inputs[0].default_value=.23;mix.location=(-170,200);l.new(grad.outputs[0],mix.inputs[1]);l.new(fine.outputs[0],mix.inputs[2])
random=ramp('Per-feather color adjustment',[(0,(.15,.15,.15,1)),(1,(.95,.95,.95,1))]);random.location=(-390,-400);l.new(a.outputs['Color'],random.inputs[0]);a.location=(-650,-500)
mix2=n.new('ShaderNodeMixRGB');mix2.label='Instance variation, influence 0.25';mix2.inputs[0].default_value=.25;mix2.location=(40,200);l.new(mix.outputs[0],mix2.inputs[1]);l.new(random.outputs[0],mix2.inputs[2])
palette=ramp('Warm orange ramp',[(0,(.31,.063,.004,1)),(.5,(.81,.24,.012,1)),(1,(1.,.48,.035,1))]);palette.location=(245,200);l.new(mix2.outputs[0],palette.inputs[0])
lw=n.new('ShaderNodeLayerWeight');lw.location=(30,-150);rim=ramp('Fresnel rim mask',[(0,(0,0,0,1)),(.68,(0,0,0,1)),(1,(1,1,1,1))]);rim.location=(245,-150);l.new(lw.outputs['Fresnel'],rim.inputs[0])
hsv=n.new('ShaderNodeHueSaturation');hsv.label='Rim brightness only';hsv.inputs['Value'].default_value=5.;hsv.location=(500,180);l.new(palette.outputs[0],hsv.inputs['Color']);l.new(rim.outputs[0],hsv.inputs['Fac']);l.new(hsv.outputs[0],bs.inputs['Base Color']);bs.location=(720,180);n.get('Material Output').location=(980,180)
base=ball.data.materials[0];base.node_tree.nodes.get('Principled BSDF').inputs['Base Color'].default_value=(.65,.195,.009,1)
s.frame_set(1);bpy.ops.wm.save_as_mainfile(filepath=R+'/Feather_Fur_Lesson_06_Gradient_Noise_Rim.blend',compress=True);s.render.filepath=R+'/localref/Feather_Fur_Lesson_06.png';bpy.ops.render.render(write_still=True)
