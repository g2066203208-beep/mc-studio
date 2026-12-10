import bpy, math
from pathlib import Path
from mathutils import Vector
d=Path(__file__).resolve().parent
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene;s.render.engine='CYCLES';s.cycles.samples=22;s.cycles.use_denoising=False
s.render.resolution_x=880;s.render.resolution_y=750;s.render.resolution_percentage=100
s.render.threads_mode='FIXED';s.render.threads=4
s.world.use_nodes=True
s.world.node_tree.nodes.get('Background').inputs[0].default_value=(.11,.16,.23,1)
s.world.node_tree.nodes.get('Background').inputs[1].default_value=.38
s.view_settings.view_transform='AgX'
def mist(n,c,alpha,emission):
 m=bpy.data.materials.new(n);m.diffuse_color=(*c,alpha);m.use_nodes=True
 nt=m.node_tree;nt.nodes.clear()
 out=nt.nodes.new('ShaderNodeOutputMaterial');trans=nt.nodes.new('ShaderNodeBsdfTransparent')
 p=nt.nodes.new('ShaderNodeBsdfPrincipled');p.inputs['Base Color'].default_value=(*c,1);p.inputs['Roughness'].default_value=.31
 p.inputs['Metallic'].default_value=.12;p.inputs['Emission Color'].default_value=(*c,1);p.inputs['Emission Strength'].default_value=emission
 mix=nt.nodes.new('ShaderNodeMixShader');mix.inputs[0].default_value=alpha
 nt.links.new(trans.outputs[0],mix.inputs[1]);nt.links.new(p.outputs[0],mix.inputs[2]);nt.links.new(mix.outputs[0],out.inputs[0])
 return m
def opaque(n,c):
 m=bpy.data.materials.new(n);m.diffuse_color=(*c,1);m.use_nodes=True;m.node_tree.nodes.get('Principled BSDF').inputs['Base Color'].default_value=(*c,1);return m
mistA=mist('灵体 · 青灰外表',(.23,.69,.81),.40,.25)
mistB=mist('灵体 · 冷蓝内面',(.16,.39,.60),.47,.16)
mistC=mist('灵体 · 边缘微光',(.39,.89,.92),.65,.65)
pale=mist('灵体 · 眼白冷光',(.68,.95,1.0),.94,1.24)
dark=mist('灵体 · 五官阴影',(.03,.10,.18),.88,0)
floor=opaque('展示台 · 深炭',(.025,.035,.063))
def box(n,c,sz,m,parent=None):
 bpy.ops.mesh.primitive_cube_add(size=1);o=bpy.context.object;o.name=n;o.parent=parent;o.location=c;o.dimensions=sz;o.data.materials.append(m);return o
def chunk(name,pos,seed,coords):
 o=bpy.data.objects.new(name,None);s.collection.objects.link(o);o.location=pos
 for q in coords:
  if len(q)==2:l,size=q;m=mistA
  else:l,size,m=q
  box(name+' · 碎面',l,size,m,o)
 for f,t in [(1,0),(49,math.pi),(97,2*math.pi)]:
  o.location=(*pos[:2],pos[2]+.04*math.sin(t+seed))
  o.rotation_euler=(.03*math.sin(t+seed*.7),.032*math.sin(t+seed),.04*math.sin(t*.7+seed))
  o.keyframe_insert(data_path='location',frame=f);o.keyframe_insert(data_path='rotation_euler',frame=f)
 return o
head=chunk('01 头部残片',(0,0,2.91),.2,[((-.05,0,.04),(.65,.62,.64)),((.32,.025,-.125),(.09,.55,.34),mistB),((-.27,.29,.19),(.22,.10,.23),mistC)])
for x in (-.177,.105):
 box('眉影',(x,-.322,.005),(.16,.025,.057),dark,head)
 box('眼睛',(x,-.339,-.046),(.105,.030,.037),pale,head)
box('下颌阴影',(.025,-.324,-.175),(.21,.026,.057),dark,head)
# No complete opaque body underneath. Each missing span is real negative space.
chunk('02 胸廓上部',(-.03,.04,2.22),1,[((0,0,.085),(.63,.34,.36)),((-.18,.035,-.12),(.29,.30,.13),mistB),((.23,.013,-.145),(.16,.29,.11),mistC)])
chunk('03 腰部残片',(.05,.055,1.75),2,[((.06,0,.02),(.51,.32,.25),mistB),((-.19,.04,-.055),(.17,.22,.09)),((.19,.02,-.09),(.25,.24,.11))])
chunk('04 右臂上段',(-.60,.01,2.22),2.4,[((.03,0,.10),(.25,.31,.36)),((.08,-.035,-.128),(.11,.19,.13),mistC)])
chunk('05 右臂下段',(-.64,-.065,1.70),3.3,[((0,0,.04),(.21,.28,.33),mistB),((-.007,.02,-.14),(.11,.16,.09))])
chunk('06 左臂上段',(.56,.045,2.20),1.7,[((0,0,.09),(.24,.29,.33)),((-.068,-.055,-.119),(.10,.18,.105),mistB)])
chunk('07 左臂下段',(.68,.005,1.63),2.8,[((.008,0,.05),(.19,.25,.28)),((-.035,.038,-.117),(.11,.19,.10),mistC)])
chunk('08 右腿旧轮廓',(-.225,.03,1.11),3.5,[((0,0,.20),(.23,.30,.40)),((-.04,.02,-.07),(.13,.20,.11),mistB)])
chunk('09 左腿旧轮廓',(.20,-.015,1.10),3.9,[((0,0,.20),(.21,.30,.35),mistA),((.045,.02,-.044),(.11,.21,.10),mistB)])
chunk('10 下方残影',(-.19,-.06,.60),4.2,[((0,0,0),(.13,.16,.19),mistB),((.32,.09,.06),(.105,.13,.16),mistA)])
chunk('11 掉落余片',(.47,.04,1.38),4.4,[((0,0,0),(.073,.09,.095),mistC)])
box('地面',(0,0,-.06),(200,200,.10),floor)
def light(name,loc,c,power,size):
 bpy.ops.object.light_add(type='AREA',location=loc);o=bpy.context.object;o.name=name;o.data.energy=power;o.data.color=c;o.data.shape='DISK';o.data.size=size
 o.rotation_euler=(Vector((0,0,1.6))-o.location).to_track_quat('-Z','Y').to_euler()
light('大面积前光',(-3,-4,6),(.69,.86,1),590,4)
light('海蓝轮廓光',(2,2.5,4),(.28,.75,1),480,3)
light('冷白柔光',(4,-.3,2),(.78,.9,1),130,3)
def camera(n,at):
 bpy.ops.object.camera_add(location=at);o=bpy.context.object;o.name=n;o.data.type='ORTHO';o.data.ortho_scale=4.12
 o.rotation_euler=(Vector((0,0,1.81))-o.location).to_track_quat('-Z','Y').to_euler();return o
front=camera('正面',(0,-9,3.4));side=camera('侧面',(6,-7,3.0));s.camera=side
s.frame_start=1;s.frame_end=97;s.render.fps=24;s.frame_set(1)
for screen in bpy.data.screens:
 for a in screen.areas:
  if a.type=='VIEW_3D':a.spaces.active.region_3d.view_perspective='CAMERA'
bpy.ops.wm.save_as_mainfile(filepath=str(d/'三阶幽魂-碎片灵体.blend'),compress=True)
for name,c in [('front',front),('side',side)]:
 s.camera=c;s.render.filepath=str(d/(name+'.png'));bpy.ops.render.render(write_still=True)
