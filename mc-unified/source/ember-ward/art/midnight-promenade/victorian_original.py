# Build: blender -b --python victorian_original.py
import bpy,sys,math,json
from pathlib import Path
from mathutils import Vector,Matrix
O=Path(__file__).parent
import base64
for name,value in {'Midnight-1896-Pixel-Atlas.png': 'iVBORw0KGgoAAAANSUhEUgAAAIAAAACACAYAAADDPmHLAAAEBElEQVR4nO3dv2sTcRjH8W+kDoKJbfOjJ6295GxNGyO2VHAVXFwEXUX0T+joHyAOjm46OAjiWByK/gmdCh1KRQS1W0h6HZI/QKeE5Hq/kucbvfK8XxDoJTyXg+dz33zvcrnmZsvLf4zArLMsKTf5YllUX6zI6h1nTlTverL6dy/fiOovXrosqr8gqsa5RwCUIwDKEQDlCIByBEA5AqAcAVCOAChHAJQjAMoRAOUIgHIEQDkCoFzOa2yJrgeYLxVFG+B6VVH9jTu3RfU/dndE9StuSVS/2ZBdT7HSrIvqGQGUIwDKEQDlCIByBEA5AqAcAVCOAChHAJQjAMoRAOUIgHIEQDkCoBwBUC7X/v5FdD3AldJV0QbU7z4T1ddW10T1S+6SqH5jsyGqv7l+XVRf9xZE9YwAyhEA5QiAcgRAOQKgHAFQjgAoRwCUIwDKEQDlCIByBEA5AqAcAVCOACiXqy2siq4HcArzog1olGT3+3cdR1S/uib7Pt6r10T1D7e3RfXFOdn9GRgBlCMAyhEA5QiAcgRAOQKgHAFQjgAoRwCUIwDKEQDlCIByBEA5AqAcAVBuxru2KFrBYll2v/zlqvD38c0VUf2Ltx9GlqvrDeO3OyPPFSuj1yz8/nY0+Du/F309Q7FSPrOuoK87r9JuaqgHz1+L6hkBLClWymcecc8Pa25siZbzhYJxvZrJFwqDR1oEIMBvd0KbNPy6Tc2NLfP546dBU8ddjpI2BAQgoOfHD/82DK/z8GDfPHr6xBwe7E+0bIwxvW439H3SjAYEYEzBgNgw3MxJll2vZk5P/Mj1x4WAAAhNEoj+x0i/VjoHMCZ6FEh6jQAEhB0FJOn5ndQ1Yc2fxhwgLQJgSc/vjBwehgk23xg7c4DY7YrZ+40hAIlszfrDmt8nnQNIEICApIZX1+NvDBlWn7RO6Rzg+Ocv43qT/UCFAFjW38P9dmfwCL42jDlAxtg4zBvnY8PWHOD0xA/9N76cB7Bs0jlBXLCYA2RY8ExgmhFi3FHE1nmAsJNBHAVMIKqB4+z9Pb8zWE9cIKY1B+h1u4nNN4YATF3SaGDzPEC/4Wka35e7de/xyP0B0nyHPXhDv2PuX541xiT/Tv+41Qp9/v3ebi7Vm2EqZtJ+2xWX5DQ3aXAdJzIE+H9CPwLCQpEvhgdlnDt0uI4jvqMH7PrncwBGgWyJDEDY4U/UKJAWzc+emWmtOE2zj07sX1yB8UwlAEnNp/HZMdYcwMZ5cpqfLZEjwKTnvKP2fhqfTVObA/TR+Gyzdhh43GqF7v3SO4FiuqwEgMO78yv1eYCocwA0/3zj20DlYgNg42dRTAKzjREAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAg4/4CfRW+DYt9ZugAAAAASUVORK5CYII=', 'Neutral-Wearer.png': 'iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAYAAACqaXHeAAAA8klEQVR4nO3XPQrCQBCG4U0QbCy9hE1ARPAAOYAIqdN5AbHwBGIh9oKFWNqIeAjBImUq0UohnbaC2glp3Mi6GX/ep8rCLvkYlpnEURqNSvWm2/PMOo4ck/O2udIBpFEA6QDSKIB0AGl/X4CCbkOnWTd6QRBHRudtc0znvCnp7wTtDSiXiql1cr6k1q57fW+inL3UA0LfU91WzVYWEZkLEPre4/mXipCpAJPZQE13yWM93SVqtRxZC5UnbRPUTYHhYmMUQLoJvtQDksNJ7bdHW1lEOPNeW3QMBv3xR/8uAwAAAAAAAAAAAAAAAAAAAACA73MHNpIroaqYYq0AAAAASUVORK5CYII=', 'swatches.json': 'ewogICJ3b29sOjAiOiBbCiAgICAwLAogICAgMAogIF0sCiAgIndvb2w6MSI6IFsKICAgIDE2LAogICAgMAogIF0sCiAgIndvb2w6MiI6IFsKICAgIDMyLAogICAgMAogIF0sCiAgIndvb2w6MyI6IFsKICAgIDQ4LAogICAgMAogIF0sCiAgIndvb2w6NCI6IFsKICAgIDY0LAogICAgMAogIF0sCiAgIndvb2w6NSI6IFsKICAgIDgwLAogICAgMAogIF0sCiAgInZlbHZldDowIjogWwogICAgOTYsCiAgICAwCiAgXSwKICAidmVsdmV0OjEiOiBbCiAgICAxMTIsCiAgICAwCiAgXSwKICAidmVsdmV0OjIiOiBbCiAgICAwLAogICAgMTYKICBdLAogICJ2ZWx2ZXQ6MyI6IFsKICAgIDE2LAogICAgMTYKICBdLAogICJ2ZWx2ZXQ6NCI6IFsKICAgIDMyLAogICAgMTYKICBdLAogICJ2ZWx2ZXQ6NSI6IFsKICAgIDQ4LAogICAgMTYKICBdLAogICJsaW5lbjowIjogWwogICAgNjQsCiAgICAxNgogIF0sCiAgImxpbmVuOjEiOiBbCiAgICA4MCwKICAgIDE2CiAgXSwKICAibGluZW46MiI6IFsKICAgIDk2LAogICAgMTYKICBdLAogICJsaW5lbjozIjogWwogICAgMTEyLAogICAgMTYKICBdLAogICJsaW5lbjo0IjogWwogICAgMCwKICAgIDMyCiAgXSwKICAibGluZW46NSI6IFsKICAgIDE2LAogICAgMzIKICBdLAogICJndW5tZXRhbDowIjogWwogICAgMzIsCiAgICAzMgogIF0sCiAgImd1bm1ldGFsOjEiOiBbCiAgICA0OCwKICAgIDMyCiAgXSwKICAiZ3VubWV0YWw6MiI6IFsKICAgIDY0LAogICAgMzIKICBdLAogICJndW5tZXRhbDozIjogWwogICAgODAsCiAgICAzMgogIF0sCiAgImd1bm1ldGFsOjQiOiBbCiAgICA5NiwKICAgIDMyCiAgXSwKICAiZ3VubWV0YWw6NSI6IFsKICAgIDExMiwKICAgIDMyCiAgXSwKICAicGx1bTowIjogWwogICAgMCwKICAgIDQ4CiAgXSwKICAicGx1bToxIjogWwogICAgMTYsCiAgICA0OAogIF0sCiAgInBsdW06MiI6IFsKICAgIDMyLAogICAgNDgKICBdLAogICJwbHVtOjMiOiBbCiAgICA0OCwKICAgIDQ4CiAgXSwKICAicGx1bTo0IjogWwogICAgNjQsCiAgICA0OAogIF0sCiAgInBsdW06NSI6IFsKICAgIDgwLAogICAgNDgKICBdLAogICJib290OjAiOiBbCiAgICA5NiwKICAgIDQ4CiAgXSwKICAiYm9vdDoxIjogWwogICAgMTEyLAogICAgNDgKICBdLAogICJib290OjIiOiBbCiAgICAwLAogICAgNjQKICBdLAogICJib290OjMiOiBbCiAgICAxNiwKICAgIDY0CiAgXSwKICAiYm9vdDo0IjogWwogICAgMzIsCiAgICA2NAogIF0sCiAgImJvb3Q6NSI6IFsKICAgIDQ4LAogICAgNjQKICBdLAogICJwYW5lbF9mb2xkIjogWwogICAgNjQsCiAgICA2NAogIF0sCiAgInNsZWV2ZV90ZW5zaW9uIjogWwogICAgODAsCiAgICA2NAogIF0sCiAgImxhY2UiOiBbCiAgICA5NiwKICAgIDY0CiAgXSwKICAibGFwZWwiOiBbCiAgICAxMTIsCiAgICA2NAogIF0sCiAgImZpdHRlZF9wYW5lbCI6IFsKICAgIDAsCiAgICA4MAogIF0sCiAgInNhdGluX3JpYmJvbiI6IFsKICAgIDE2LAogICAgODAKICBdCn0=', 'skin.json': 'W3sicGFydCI6InJvb3QvaGVhZCIsInYiOltbNC4wLC04LjAsNC4wLDAuMjUsMC4wXSxbLTQuMCwtOC4wLDQuMCwwLjEyNSwwLjBdLFstNC4wLC04LjAsLTQuMCwwLjEyNSwwLjEyNV0sWzQuMCwtOC4wLC00LjAsMC4yNSwwLjEyNV1dfSx7InBhcnQiOiJyb290L2hlYWQiLCJ2IjpbWzQuMCwwLjAsLTQuMCwwLjM3NSwwLjEyNV0sWy00LjAsMC4wLC00LjAsMC4yNSwwLjEyNV0sWy00LjAsMC4wLDQuMCwwLjI1LDAuMF0sWzQuMCwwLjAsNC4wLDAuMzc1LDAuMF1dfSx7InBhcnQiOiJyb290L2hlYWQiLCJ2IjpbWy00LjAsLTguMCwtNC4wLDAuMTI1LDAuMTI1XSxbLTQuMCwtOC4wLDQuMCwwLjAsMC4xMjVdLFstNC4wLDAuMCw0LjAsMC4wLDAuMjVdLFstNC4wLDAuMCwtNC4wLDAuMTI1LDAuMjVdXX0seyJwYXJ0Ijoicm9vdC9oZWFkIiwidiI6W1s0LjAsLTguMCwtNC4wLDAuMjUsMC4xMjVdLFstNC4wLC04LjAsLTQuMCwwLjEyNSwwLjEyNV0sWy00LjAsMC4wLC00LjAsMC4xMjUsMC4yNV0sWzQuMCwwLjAsLTQuMCwwLjI1LDAuMjVdXX0seyJwYXJ0Ijoicm9vdC9oZWFkIiwidiI6W1s0LjAsLTguMCw0LjAsMC4zNzUsMC4xMjVdLFs0LjAsLTguMCwtNC4wLDAuMjUsMC4xMjVdLFs0LjAsMC4wLC00LjAsMC4yNSwwLjI1XSxbNC4wLDAuMCw0LjAsMC4zNzUsMC4yNV1dfSx7InBhcnQiOiJyb290L2hlYWQiLCJ2IjpbWy00LjAsLTguMCw0LjAsMC41LDAuMTI1XSxbNC4wLC04LjAsNC4wLDAuMzc1LDAuMTI1XSxbNC4wLDAuMCw0LjAsMC4zNzUsMC4yNV0sWy00LjAsMC4wLDQuMCwwLjUsMC4yNV1dfV0='}.items():
    if not (O/name).exists():(O/name).write_bytes(base64.b64decode(value))
import bpy, math, json, zipfile, re, sys
from pathlib import Path
from mathutils import Vector
D=Path(__file__).resolve().parent;DATA=D
def solid(n,col):
 m=bpy.data.materials.get(n) or bpy.data.materials.new(n)
 m.diffuse_color=(*col,1);m.use_nodes=True
 nd=m.node_tree.nodes;nd.clear();e=nd.new('ShaderNodeEmission');e.inputs[0].default_value=(*col,1);out=nd.new('ShaderNodeOutputMaterial');m.node_tree.links.new(e.outputs[0],out.inputs[0])
 return m
MAT={}
def image_mat(p):
 k=str(p)
 if k in MAT:return MAT[k]
 m=bpy.data.materials.new(p.stem);m.use_nodes=True
 ns=m.node_tree.nodes;ns.clear(); l=m.node_tree.links
 tx=ns.new('ShaderNodeTexImage');tx.image=bpy.data.images.load(k,check_existing=True);tx.interpolation='Closest';tx.extension='CLIP'
 em=ns.new('ShaderNodeEmission');l.new(tx.outputs['Color'],em.inputs['Color'])
 tr=ns.new('ShaderNodeBsdfTransparent');mix=ns.new('ShaderNodeMixShader')
 cut=ns.new('ShaderNodeMath');cut.operation='GREATER_THAN';cut.inputs[1].default_value=.48;l.new(tx.outputs['Alpha'],cut.inputs[0]);l.new(cut.outputs[0],mix.inputs[0]);l.new(tr.outputs[0],mix.inputs[1]);l.new(em.outputs[0],mix.inputs[2])
 o=ns.new('ShaderNodeOutputMaterial');l.new(mix.outputs[0],o.inputs['Surface']);MAT[k]=m
 return m
COAT={'body','right_arm','left_arm','right_leg','left_leg'}
PANTS={'body','right_leg','left_leg'}
def create_mesh(dat,p,group,label,parts=None):
 poly=json.loads((DATA/(dat+'.json')).read_text());verts=[];fs=[];uvs=[]
 for f in poly:
  p0=f['part'].split('/')[1] if '/' in f['part'] else ''
  if parts is not None and p0 not in parts:continue
  vs=f['v']; fs.append(tuple(range(len(verts),len(verts)+len(vs))))
  for x,y,z,u,v in vs:
   verts.append((x/16,z/16,(24-y)/16));uvs.append((u,1-v))
 if not fs:return
 mesh=bpy.data.meshes.new(label);mesh.from_pydata(verts,[],fs);mesh.update()
 o=bpy.data.objects.new(label,mesh);bpy.context.collection.objects.link(o);o.parent=group
 uv=mesh.uv_layers.new(name='Minecraft UV')
 for face in mesh.polygons:
  for li in face.loop_indices:uv.data[li].uv=uvs[mesh.loops[li].vertex_index]
 o.data.materials.append(image_mat(p))
 return o
def panel(text,pos,size,mat):
 d=bpy.data.curves.new(text,'FONT');d.body=text;d.size=size;d.align_x='CENTER';d.align_y='CENTER';o=bpy.data.objects.new(text,d);bpy.context.collection.objects.link(o);o.location=pos;o.rotation_euler=(math.pi/2,0,0);d.materials.append(mat);return o
scene=bpy.context.scene
scene.render.engine='CYCLES';scene.cycles.samples=16;scene.cycles.use_denoising=False;scene.cycles.transparent_max_bounces=12
scene.render.resolution_x=1120;scene.render.resolution_y=630;scene.render.resolution_percentage=100
scene.view_settings.view_transform='Standard'
scene.render.image_settings.file_format='PNG'; scene.render.film_transparent=False
world=bpy.data.worlds.new('Studio dark');scene.world=world;world.use_nodes=True;world.node_tree.nodes.get('Background').inputs[0].default_value=(.031,.038,.036,1)
old=list(scene.objects)
for o in old:bpy.data.objects.remove(o,do_unlink=True)
camd=bpy.data.cameras.new('Exhibition camera');cam=bpy.data.objects.new('Exhibition camera',camd);bpy.context.collection.objects.link(cam);scene.camera=cam;camd.type='ORTHO';camd.ortho_scale=9.1
cam.location=(0,-11,3.15);cam.rotation_euler=(Vector((0,0,1.4))-cam.location).to_track_quat('-Z','Y').to_euler()
text=solid('Warm white',(.89,.83,.70));dim=solid('Secondary',(.48,.58,.52));gold=solid('Ordinal',(.90,.58,.27));floor=solid('Studio ground',(.052,.072,.066));top=solid('Plinth top',(.105,.139,.129));rim=solid('Plinth side',(.068,.092,.083))
def box(n,pos,size,mat):
 bpy.ops.mesh.primitive_cube_add(size=1,location=pos);o=bpy.context.object;o.name=n;o.dimensions=size;o.data.materials.append(mat);return o
box('Gallery floor',(0,0,-.17),(35,35,.12),floor)

S=json.loads((O/'swatches.json').read_text())
M=image_mat(O/'Midnight-1896-Pixel-Atlas.png')
def mesh(g,name,p,f,keys, slot='body'):
 me=bpy.data.meshes.new(name);me.from_pydata(p,[],f);me.update()
 ob=bpy.data.objects.new(name,me);bpy.context.collection.objects.link(ob);ob.parent=g;ob['attach_point']=slot
 me.materials.append(M);u=me.uv_layers.new(name='PixelAtlas')
 for face,k in zip(me.polygons,keys):
  if isinstance(k,tuple):k,v0,v1=k
  else:v0,v1=0.,1.
  a,b=S[k]; xs=[(a+.10)/128,(a+15.9)/128];ys=[1-(b+15.9-15.8*v0)/128,1-(b+15.9-15.8*v1)/128]
  wh=((0,0),(1,0),(1,1),(0,1))
  for i,l in enumerate(face.loop_indices):
   uv=wh[i%4];u.data[l].uv=(xs[uv[0]],ys[uv[1]])
 return ob
def rings(g,n,levels,segments=12,kind='wool',detail='plain',slot='body',off=(0,0),closed=True):
 pts=[]
 for ri,(z,wx,dy,cy) in enumerate(levels):
  for j in range(segments):
   a=(j+.5)*math.tau/segments
   amp=1
   if detail=='skirt':amp+=((.028 if j%2 else -.021) * ri)
   pts.append((off[0]+math.sin(a)*wx*amp,off[1]-math.cos(a)*dy*amp+cy,z))
 fs=[]; keys=[]
 for i in range(len(levels)-1):
  for j in range(segments):
   a=i*segments+j;b=i*segments+(j+1)%segments
   fs.append((a,b,b+segments,a+segments))
   bright=[3,3,2,2,1,1,2,2,2,3,3,4][round(j*12/segments)%12]
   k=f'{kind}:{bright}'
   if detail=='skirt' and j%3==1:k='panel_fold'
   if detail=='tailor' and (j in (0,segments-1,1)):k='fitted_panel'
   if detail=='sleeve' and j in (0,1,segments-1): k='sleeve_tension'
   if detail=='brim' and i==1:k='satin_ribbon'
   if k in ('sleeve_tension','panel_fold','fitted_panel'):
    z0=levels[0][0];dz=levels[-1][0]-z0;k=(k,(levels[i][0]-z0)/dz,(levels[i+1][0]-z0)/dz)
   keys.append(k)
 if closed:
  fs +=[tuple(range(segments)),tuple(range(len(pts)-segments,len(pts)))]
  keys +=[f'{kind}:0', f'{kind}:3']
 return mesh(g,n,pts,fs,keys,slot)
def face(g,n,points,k,slot='body',thick=.012):
 if len(points)>4:
  return mesh(g,n,points,[(0,i,i+1) for i in range(1,len(points)-1)],[k]*(len(points)-2),slot)
 o=mesh(g,n,points,[tuple(range(len(points)))],[k],slot)
 md=o.modifiers.new('Cloth thickness','SOLIDIFY');md.thickness=thick
 return o
def cub(g,n,center,size,m,slot,rotation=0):
 cx,cy,cz=center; dx,dy,dz=[a/2 for a in size]
 p=[(-dx,-dy,-dz),(dx,-dy,-dz),(dx,-dy,dz),(-dx,-dy,dz),(-dx,dy,-dz),(dx,dy,-dz),(dx,dy,dz),(-dx,dy,dz)]
 c,s=math.cos(rotation),math.sin(rotation)
 ans=[(cx+c*x+s*z,cy+y,cz-s*x+c*z) for x,y,z in p]
 return mesh(g,n,ans,[(0,1,2,3),(4,7,6,5),(1,5,6,2),(0,3,7,4),(3,2,6,7),(0,4,5,1)],[f'{m}:{j}' for j in (3,1,2,3,4,0)],slot)
def figure(name,x,angle,exploded=False):
 g=bpy.data.objects.new(name,None);bpy.context.collection.objects.link(g);g.location=(x,0,.14);g.rotation_euler.z=angle
 # Ankle-length flared wool skirt: tailored upper hip, volume grows below the thigh.
 rings(g,'Gored wool skirt',[(.158,.52,.305,.030),(.245,.515,.302,.019),(.54,.438,.272,.021),(.86,.353,.228,.014),(1.07,.269,.177,0),(1.15,.221,.146,0)],detail='skirt',closed=False,slot='legs')
 rings(g,'Black velvet hem piping',[(.162,.519,.306,.030),(.187,.521,.305,.026)],kind='velvet',slot='legs',closed=False)
 rings(g,'Lower lining shadow',[(.155,.516,.302,.028),(.189,.473,.264,.018)],kind='velvet',slot='legs',closed=False)
 # Tall narrow jacket and back peplum that follows the actual skirt, not an armor box.
 rings(g,'Tailored midnight jacket',[(1.01,.273,.165,.013),(1.115,.224,.147,0),(1.218,.229,.152,0),(1.373,.244,.176,-.014),(1.461,.267,.178,-.014),(1.502,.240,.155,0)],detail='tailor',closed=False)
 for s in (-1,1):
  q=[(s*.016,-.157,1.156),(s*.099,-.157,1.160),(s*.192,-.143,1.105),(s*.251,-.081,1.024),(s*.275,.060,.995),(s*.199,.173,1.015),(s*.096,.168,1.075),(s*.013,.153,1.150)]
  face(g,'Jacket peplum left' if s<0 else 'Jacket peplum right',q,'wool:2')
  face(g,'Long pointed velvet lapel',[(s*.041,-.180,1.461),(s*.142,-.185,1.456),(s*.204,-.189,1.406),(s*.055,-.176,1.237)],'lapel')
  face(g,'Single broken lapel highlight',[(s*.047,-.201,1.450),(s*.138,-.202,1.443),(s*.088,-.193,1.365),(s*.073,-.190,1.373)],'velvet:3',thick=.002)
 face(g,'Ivory lace bib',[(-.079,-.171,1.474),(.079,-.171,1.474),(.038,-.179,1.290),(-.038,-.179,1.290)],'lace')
 rings(g,'High ivory standing collar',[(1.474,.103,.115,0),(1.528,.106,.112,0),(1.557,.103,.106,0)],kind='linen',closed=False)
 face(g,'Ribbon at throat',[(-.067,-.128,1.531),(0,-.127,1.51),(.068,-.122,1.53),(.035,-.139,1.486),(0,-.151,1.496),(-.038,-.137,1.483)],'satin_ribbon')
 for i in range(5):
  cub(g,'Muted metal jacket button',(.027,-.161-(.006*i),1.149+i*.043),(.021,.015,.020),'gunmetal','body')
 for s in (-1,1):
  k='left_arm' if s>0 else 'right_arm'; x=s*.328
  # 1890s gigot shape grows at the shoulder and flattens quickly below the elbow.
  rings(g,'Gathered leg-of-mutton sleeve',[(1.08,.064,.074,-.019),(1.185,.074,.085,-.015),(1.275,.104,.108,0),(1.365,.139,.125,0),(1.461,.154,.137,0),(1.526,.101,.115,0),(1.551,.062,.083,0)],segments=10,detail='sleeve',slot=k,off=(x,0))
  rings(g,'Fitted lower sleeve',[(.969,.058,.066,-.032),(1.053,.059,.067,-.025),(1.145,.071,.079,-.018)],segments=8,slot=k,off=(x+.015*s,0))
  rings(g,'Velvet cuff',[(.950,.060,.068,-.033),(.997,.060,.067,-.033)],kind='velvet',segments=8,slot=k,off=(x+.015*s,0))
  cub(g,'Discrete cuff button',(x+.037*s,-.103,.973),(.017,.012,.017),'gunmetal',k,rotation=.08)
  cub(g,'Wine leather glove',(x+.017*s,-.028,.908),(.093,.112,.105),'boot',k,rotation=-s*.12)
  cub(g,'Laced walking boot',(s*.117,-.050,.094),(.172,.226,.171),'boot','feet')
  cub(g,'Toe cap',(s*.117,-.163,.052),(.168,.125,.089),'boot','feet')
  for i in range(3):
   cub(g,'Muted lace eye',(s*.117,-.165,.095+i*.019),(.047,.010,.007),'gunmetal','feet')
 create_mesh('skin',O/'Neutral-Wearer.png',g,'Only head as fit reference',{'head'})
 cub(g,'Low tucked hair bun',(0,.256,1.729),(.21,.12,.19),'boot','head')
 # The hat is a separate layered textile prop, not a top-hat / steampunk mix.
 hat=bpy.data.objects.new('Tilted velvet hat',None);bpy.context.collection.objects.link(hat);hat.parent=g;hat.location=(-.039,0,1.991);hat.rotation_euler=(.12,-.17,-.08)
 rings(hat,'Low sculpted brim',[(-.020,.297,.257,0),(.001,.313,.271,0),(.026,.301,.256,0)],kind='velvet',slot='head')
 rings(hat,'Velvet hat crown',[(.02,.212,.194,0),(.068,.213,.191,0),(.157,.194,.172,.017),(.185,.146,.142,.021)],kind='velvet',detail='brim',slot='head')
 rings(hat,'Grosgrain hat band',[(.032,.217,.194,0),(.056,.219,.195,0),(.077,.209,.19,0)],kind='plum',slot='head')
 face(hat,'Satin side bow',[(.14,-.185,.077),(.073,-.229,.14),(.135,-.233,.174),(.191,-.205,.116)],'satin_ribbon','head')
 face(hat,'Satin side bow lower fold',[(.14,-.185,.077),(.22,-.20,.147),(.255,-.185,.104),(.212,-.208,.058)],'satin_ribbon','head')
 for n,(x,dy,z,k) in enumerate([(.073,-.146,.226,'velvet:4'),(.144,-.135,.270,'plum:4'),(.219,-.124,.221,'velvet:3')]):
  face(hat,'Short cockade feather '+str(n),[(.16,-.169,.101),(x-.025,dy,z-.042),(x,dy-.018,z),(x+.023,dy+.011,z-.058)],k,'head',thick=.006)
 return g
# Reference-style preview: no bevel smoothing, nearest-neighbor material swatches, same asset in three poses.
scene.render.resolution_x=1500;scene.render.resolution_y=980;scene.cycles.samples=22
camd.ortho_scale=6.17
cam.location=(0,-13,3.15); cam.rotation_euler=(Vector((0,0,1.12))-cam.location).to_track_quat('-Z','Y').to_euler()
bpy.data.objects.remove(bpy.data.objects['Gallery floor'],do_unlink=True)
back=solid('Warm charcoal card',(.021,.028,.033)); base=solid('Oxidised plinth',(.063,.077,.079));t1=solid('Wool thread card',(.43,.42,.35))
box('Solid studio backdrop',(0,5,2.6),(18,.15,10),back)
for i,(x,r,lab) in enumerate([(-1.79,-.24,'FRONT'),(0,.99,'THREE QUARTERS'),(1.79,3.45,'BACK')]):
 figure(lab,x,r)
 box('Lower base',(x,0,.057),(1.48,1.24,.14),base)
 box('Pedestal edge',(x,0,.126),(1.50,1.26,.018),t1)
 panel(lab,(x,-1.15,-.045),.102,text)
panel('MIDNIGHT PROMENADE',(0,-.52,2.90),.315,text)
panel('LATE VICTORIAN  /  c. 1896 WALKING SUIT',(0,-.58,2.63),.102,gold)
panel('TAILORED WOOL  ·  BLACK VELVET  ·  IVORY STANDING COLLAR',(0,-1.0,-.26),.077,dim)
for im in bpy.data.images:
 if im.source=='FILE':im.pack()
scene.render.filepath=str(O/'Victorian-Midnight-Promenade.png')
bpy.ops.wm.save_as_mainfile(filepath=str(O/'Victorian-Midnight-Promenade.blend'))
bpy.ops.render.render(write_still=True)
