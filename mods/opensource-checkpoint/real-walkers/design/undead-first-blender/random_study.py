import bpy, math
from mathutils import Vector
from pathlib import Path
BASE=Path(__file__).resolve().parent
import sys;sys.path.insert(0,str(BASE))
from random_layout import layout,audit
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene
s.render.engine='BLENDER_WORKBENCH';s.render.resolution_x=1680;s.render.resolution_y=800;s.render.resolution_percentage=100
s.world.color=(.037,.055,.074)
s.view_settings.view_transform='Standard'
sh=s.display.shading
sh.light='STUDIO';sh.studio_light='paint.sl';sh.color_type='TEXTURE';sh.show_shadows=True;sh.show_cavity=True
sh.cavity_type='BOTH';sh.cavity_ridge_factor=.54;sh.cavity_valley_factor=.93
sh.background_type='WORLD';sh.show_specular_highlight=False
P=.079
def mat(n,rgb):
 m=bpy.data.materials.new(n);m.diffuse_color=(*rgb,1);return m
palette=[mat('深处 · 暗褐',(.074,.032,.027)),mat('撕裂 · 暗红',(.22,.073,.054)),mat('薄缘 · 冷肉色',(.39,.175,.130)),mat('骨面 · 暗侧',(.49,.43,.34)),mat('骨面 · 米白',(.86,.80,.66))]
def mapmat(name):
 m=mat(name,(.7,.7,.7));m.use_nodes=True
 tex=m.node_tree.nodes.new('ShaderNodeTexImage')
 tex.image=bpy.data.images.load(str(BASE/(name.lower()+'.png')));tex.image.pack();tex.interpolation='Closest'
 m.node_tree.links.new(tex.outputs['Color'],m.node_tree.nodes.get('Principled BSDF').inputs['Base Color'])
 m.node_tree.nodes.active=tex;return m,tex.image
def quad(vs,ps,mi,uv,coords,idx=0,texture=None):
 j=len(vs);vs.extend(coords);ps.append((j,j+1,j+2,j+3));mi.append(idx);uv.append(texture)
def part(label, pos, dims, src, skin, cuts, layer=False):
 w,d,h=dims;u,v=src
 maps={
  'F':(u+d,v+d,w,h), 'R':(u,v+d,d,h), 'L':(u+d+w,v+d,d,h), 'B':(u+2*d+w,v+d,w,h),
  'T':(u+d,v,w,d),'D':(u+d+w,v,w,d)
 }
 def pt(f,i,j,depth=0):
  x,y,z=pos; k=.19 if layer else 0
  if f=='F':n=(i-w/2,-d/2-k+depth,h/2-j)
  elif f=='B':n=(w/2-i,d/2+k-depth,h/2-j)
  elif f=='R':n=(-w/2-k+depth,d/2-i,h/2-j)
  elif f=='L':n=(w/2+k-depth,-d/2+i,h/2-j)
  elif f=='T':n=(i-w/2,j-d/2,h/2+k-depth)
  else:n=(i-w/2,d/2-j,-h/2-k+depth)
  return (x+n[0]*P,y+n[1]*P,z+n[2]*P)
 vs=[];ps=[];mi=[];uv=[]
 rgb=list(skin[1].pixels)
 for f,(sx,sy,fw,fh) in maps.items():
  active=cuts.get(f,{})
  for j in range(fh):
   for i in range(fw):
    xx=sx+i;yy=sy+j
    n=active.get((i,j))
    if layer and (n or rgb[4*((63-yy)*64+xx)+3]<.5):continue
    base=[pt(f,i,j),pt(f,i,j+1),pt(f,i+1,j+1),pt(f,i+1,j)]
    if n:
     a={'d':1,'r':2,'s':3,'b':4,'h':5}[n]
     depth={'d':.54,'r':.28,'s':.45,'b':.37,'h':.26}[n]
     inner=[pt(f,i,j,depth),pt(f,i,j+1,depth),pt(f,i+1,j+1,depth),pt(f,i+1,j,depth)]
     quad(vs,ps,mi,uv,inner,a)
     for z,(dx,dy) in enumerate([(-1,0),(0,1),(1,0),(0,-1)]):
      if (i+dx,j+dy) not in active:
       zz=(z+1)%4
       quad(vs,ps,mi,uv,[base[z],base[zz],inner[zz],inner[z]],2 if (i+j)%4 else 3)
    else:
     tex=[((xx+du)/64,1-(yy+dv)/64) for du,dv in ((0,0),(0,1),(1,1),(1,0))]
     quad(vs,ps,mi,uv,base,0,tex)
 me=bpy.data.meshes.new(label);me.from_pydata(vs,[],ps);me.update()
 o=bpy.data.objects.new(label,me);s.collection.objects.link(o)
 for m in [skin[0],*palette]:me.materials.append(m)
 maps=me.uv_layers.new()
 for p,i,coords in zip(me.polygons,mi,uv):
  p.material_index=i
  if coords:
   for li,x in zip(p.loop_indices,coords):maps.data[li].uv=x
 return o
namespos=[('Steve',-2.13,31),('Alex',-.71,52),('Steve',.71,207),('Alex',2.13,113)]
skins={n:mapmat(n) for n in ('Steve','Alex')}
for n,x,seed in namespos:
 a=4 if n=='Steve' else 3;off=(4+a/2)
 data=[
 ('头',(0,0,28),(8,8,8),(0,0),(32,0)),
 ('躯干',(0,0,18),(8,4,12),(16,16),(16,32)),
 ('右臂',(-off,0,18),(a,4,12),(40,16),(40,32)),
 ('左臂',(off,0,18),(a,4,12),(32,48),(48,48)),
 ('右腿',(-2,0,6),(4,4,12),(0,16),(0,32)),
 ('左腿',(2,0,6),(4,4,12),(16,48),(0,48))
 ]
 parts=[(loc,dims) for _,loc,dims,_,_ in data]
 cuts=layout(seed,parts)
 print(n,seed,'gap',audit(seed,parts))
 for (partname,loc,dim,src,outer),cut in zip(data,cuts):
  p=(x+loc[0]*P,loc[1]*P,loc[2]*P);name=f'{n} {seed}｜{partname}'
  part(name,p,dim,src,skins[n],cut);part(name+'｜皮肤外层',p,dim,outer,skins[n],cut,True)
def cube(name,loc,dimensions,material):
 bpy.ops.mesh.primitive_cube_add(size=1,location=loc);o=bpy.context.object;o.name=name;o.dimensions=dimensions;o.data.materials.append(material)
plate=mat('石板展示台',(.093,.13,.17))
for _,x,_ in namespos:cube('展示石板',(x,0,-.08),(1.15,1.05,.16),plate)
def cam(name,loc,target,size):
 bpy.ops.object.camera_add(location=loc);c=bpy.context.object;c.name=name
 c.rotation_euler=(Vector(target)-c.location).to_track_quat('-Z','Y').to_euler()
 c.data.type='ORTHO';c.data.ortho_scale=size;return c
front=cam('正面 3/4',(2.8,-15,4.45),(0,0,1.28),6.55)
back=cam('背面 3/4',(-2.6,15,4.35),(0,0,1.27),6.55)
s.camera=front
for screen in bpy.data.screens:
 for ar in screen.areas:
  if ar.type=='VIEW_3D':ar.spaces.active.region_3d.view_perspective='CAMERA'
bpy.ops.wm.save_as_mainfile(filepath=str(BASE/'一阶亡灵-多面随机样件.blend'),compress=True)
for k,c in [('front',front),('back',back)]:
 s.camera=c;s.render.filepath=str(BASE/(k+'.png'));bpy.ops.render.render(write_still=True)
