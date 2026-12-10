import bpy, math
from mathutils import Vector
from pathlib import Path
BASE=Path(__file__).resolve().parent
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
s=bpy.context.scene
s.render.engine='BLENDER_WORKBENCH';s.render.resolution_x=1220;s.render.resolution_y=900;s.render.resolution_percentage=100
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
def mask(rows,x,y):
 return {(x+i,y+j):n for j,st in enumerate(rows) for i,n in enumerate(st) if n!='.'}
bodytear=["..rd..",".rshd.","dshbd.","rbdsr.",".dhbdr","..rbs.","...d.."]
armtear=[".d..","rsh.","dbh.","dhbr",".dr."]
legtear=[".rd","dhb","rh.","db.","r.."]
facetear=[".rd.",".shd","rhbr",".ds.","..r."]
for index,name in enumerate(('Steve','Alex')):
 x=(-.72,.72)[index];a=4-index;off=(4+a/2)*P
 skin=mapmat(name)
 data=[
 ('头',(x,0,28*P),(8,8,8),(0,0),(32,0),{('R' if index else 'L'):mask(facetear,1+index,2)}),
 ('躯干',(x,0,18*P),(8,4,12),(16,16),(16,32),{('B' if index else 'F'):mask(bodytear,1 if index else 0,2 if index else 4)}),
 ('右臂',(x-off,0,18*P),(a,4,12),(40,16),(40,32),{'R':mask(armtear,0,4+index)}),
 ('左臂',(x+off,0,18*P),(a,4,12),(32,48),(48,48),{'L':mask(armtear,0,1+index)}),
 ('右腿',(x-2*P,0,6*P),(4,4,12),(0,16),(0,32),{('B' if index else 'R'):mask(legtear,1,3)}),
 ('左腿',(x+2*P,0,6*P),(4,4,12),(16,48),(0,48),{('F' if index else 'B'):mask(legtear,1,6)})
 ]
 for partname,p,dim,src,outer,cuts in data:
  part(name+'｜'+partname,p,dim,src,skin,cuts)
  shell=part(name+'｜'+partname+'｜皮肤外层',p,dim,outer,skin,cuts,True)
def cube(name,loc,dimensions,material):
 bpy.ops.mesh.primitive_cube_add(size=1,location=loc);o=bpy.context.object;o.name=name;o.dimensions=dimensions;o.data.materials.append(material)
plate=mat('石板展示台',(.093,.13,.17))
for x in (-.72,.72):cube('展示石板',(x,0,-.08),(1.15,1.05,.16),plate)
def cam(name,loc,target,size):
 bpy.ops.object.camera_add(location=loc);c=bpy.context.object;c.name=name
 c.rotation_euler=(Vector(target)-c.location).to_track_quat('-Z','Y').to_euler()
 c.data.type='ORTHO';c.data.ortho_scale=size;return c
front=cam('正面 3/4',(3.2,-10,4.4),(0,0,1.28),4.6)
back=cam('背面 3/4',(-3.0,10,4.1),(0,0,1.27),4.6)
s.camera=front
for screen in bpy.data.screens:
 for ar in screen.areas:
  if ar.type=='VIEW_3D':ar.spaces.active.region_3d.view_perspective='CAMERA'
bpy.ops.wm.save_as_mainfile(filepath=str(BASE/'一阶亡灵-Steve和Alex.blend'),compress=True)
for k,c in [('front',front),('back',back)]:
 s.camera=c;s.render.filepath=str(BASE/(k+'.png'));bpy.ops.render.render(write_still=True)
