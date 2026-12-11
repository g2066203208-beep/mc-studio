"""Original demo textures or a supplied unchanged modern 64x64 Minecraft skin. One atlas, two silhouettes."""
from pathlib import Path
base=Path(__file__).with_name('build_forest_cat_pair.py')
exec(base.read_text().split('male=figure(',1)[0])
args=sys.argv[sys.argv.index('--')+2:]
PLANT1='--plant1' in args
TIER1='--tier1' in args or PLANT1
args=[x for x in args if x not in ('--tier1','--plant1')]
def face_uv(u,v,w,h,d):
    return [(u+d,v+d,w,h),(u+d+w+d,v+d,w,h),(u,v+d,d,h),
            (u+d+w,v+d,d,h),(u+d,v,w,d),(u+d+w,v,w,d)]
def rgba(h):
    nums=[int(h[i:i+2],16)/255 for i in (0,2,4)]
    return (*nums,1.)
def demo(name,f):
    # Original painted atlas; use complex recognizable features so identity preservation can be judged.
    im=bpy.data.images.new(name,width=64,height=64,alpha=True);px=[0.]*(64*64*4)
    def pixel(x,y,c):o=(x+(63-y)*64)*4;px[o:o+4]=rgba(c)
    def rect(x,y,w,h,c):
        for j in range(y,y+h):
            for i in range(x,x+w):pixel(i,j,c)
    def part(u,v,w,h,d,col,edge=None):
        for i,(a,b,c,e) in enumerate(face_uv(u,v,w,h,d)):
            rect(a,b,c,e,edge if i in (1,5) and edge else col)
    sk='D99A6E' if not f else 'B47858';hr='352A22' if not f else '4D2B40'
    part(0,0,8,8,8,sk);rect(8,0,8,8,hr);rect(24,8,8,8,hr);rect(0,8,8,4,hr);rect(16,8,8,4,hr)
    rect(8,8,8,2,hr);rect(8,10,2,5,hr);rect(15,10,1,4,hr)
    rect(10,9,3,1,'CB7A45' if not f else 'DE9169')
    rect(11,10,2,1,'CB7A45' if not f else 'DE9169')
    pixel(10,12,'F4DFC2');pixel(11,12,'274A51');pixel(13,12,'274A51');pixel(14,12,'F4DFC2')
    pixel(12,13,'AA6855');rect(11,14,3,1,'784751')
    # Deliberately asymmetric details are harder to accidentally preserve via generic tint.
    pixel(9,13,'F5C266');pixel(14,13,'934E52')
    if f:pixel(14,11,'6E3B69');pixel(13,10,'ECAB76')
    green='365F6A' if not f else '3C6D51';cream='D7AB65';acc='A9423C'
    part(16,16,8,12,4,green,'274752');rect(20,20,8,1,cream)
    for i in range(6): pixel(21+i,22+i//2,acc);pixel(21+i,23+i//2,cream)
    rect(20,29,8,1,'4B3024');rect(23,29,2,1,cream);rect(31,23,3,3,acc)
    aw=3 if f else 4
    for u,v in [(40,16),(32,48)]:
        part(u,v,aw,12,4,green,'4C7A67')
        for x,y,w,h in face_uv(u,v,aw,12,4):
            if h==12:rect(x,y+5,w,1,cream);rect(x,y+6,w,3,sk);rect(x,y+9,w,3,'674635')
    for u,v in [(0,16),(16,48)]:
        part(u,v,4,12,4,'364047','29333B')
        for x,y,w,h in face_uv(u,v,4,12,4):
            if h==12:rect(x,y+9,w,3,'624538');rect(x,y+9,w,1,cream)
    im.pixels.foreach_set(px);im.update();im.pack();return im
def load_skin(idx,f):
    if len(args)<=idx:return demo(('Slim' if f else 'Classic')+' identity sample 64×64',f)
    im=bpy.data.images.load(args[idx],check_existing=True)
    if tuple(im.size)!=(64,64):raise ValueError('Supply a modern 64×64 skin PNG')
    im.pack();return im
def atlas_mat(im):
    m=bpy.data.materials.new(im.name+' / unmodified atlas');m.use_nodes=True
    nt=m.node_tree;n=nt.nodes.new('ShaderNodeTexImage');n.image=im;n.interpolation='Closest'
    b=nt.nodes.get('Principled BSDF');nt.links.new(n.outputs['Color'],b.inputs['Base Color']);b.inputs['Roughness'].default_value=.77
    # Low emissive fill maintains face marks under the gallery lighting.
    nt.links.new(n.outputs['Color'],b.inputs['Emission Color']);b.inputs['Emission Strength'].default_value=.11
    return m
def fitted(name,C,D,UV,m,curve,shape,shape_center):
    h=Vector(D)*.5; cuts=(0,.125,.25,.375,.5,.625,.75,.875,1)
    verts=[];faces=[];uvs=[];seen={}
    def at(f,s,t):
        u=2*s-1;v=1-2*t
        if f==0:return Vector((h.x*u,-h.y,h.z*v))
        if f==1:return Vector((-h.x*u,h.y,h.z*v))
        if f==2:return Vector((-h.x,-h.y*u,h.z*v))
        if f==3:return Vector((h.x,h.y*u,h.z*v))
        if f==4:return Vector((h.x*u,h.y*v,h.z))
        return Vector((h.x*u,-h.y*v,-h.z))
    def add(p):
        k=tuple(round(v,7) for v in p)
        if k in seen:return seen[k]
        q=p.copy()
        if curve:
            rr=min(h)*(.51 if shape=='head' else .86)
            c=Vector([max(-a+rr,min(a-rr,v)) for v,a in zip(p,h)])
            delta=p-c;q=c+delta.normalized()*rr
            if shape=='torso':
                t=p.z/h.z;q.x*=.87+.11*math.cos(3.2*(t-.47))+.115*max(0,-t);q.y*=.88+.12*abs(t)
            elif shape=='head':
                t=p.z/h.z;q.x*=.87+.09*t+.05*(1-t*t)
                if p.y<0:q.y-=.006*math.exp(-36*(p.x/h.x)**2-24*(t+.02)**2)
            elif shape=='arm':
                t=p.z/h.z;q.x*=.79+.13*math.cos(2.1*(t-.28))+.055*max(0,t)
                q.x+=math.copysign(.022*(1-t)*.5+.011*(1-t*t),C[0]-shape_center)
                q.y-=.014*math.sin(math.pi*(t+1)/2)
            elif shape=='leg':
                t=p.z/h.z;q.x*=.79+.15*max(0,t)+.12*math.exp(-20*(t+.39)**2)
                q.y-=.032*max(0,(-t-.4)/.6)
                q.y+=.014*math.exp(-15*(t+.21)**2)
        seen[k]=len(verts);verts.append(Vector(C)+q);return seen[k]
    for f, (u,v,w,d) in enumerate(UV):
        for i in range(len(cuts)-1):
            for j in range(len(cuts)-1):
                ss,tt=cuts[i:i+2],cuts[j:j+2]
                offs=[(ss[0],tt[0]),(ss[0],tt[1]),(ss[1],tt[1]),(ss[1],tt[0])]
                pp=[at(f,*a) for a in offs]
                if (pp[1]-pp[0]).cross(pp[-1]-pp[0]).dot(pp[0])<0:offs.reverse();pp.reverse()
                faces.append(tuple(add(x) for x in pp))
                uvs.append([( (u+s*w)/64,1-(v+t*d)/64 ) for s,t in offs])
    o=mesh(name,verts,faces,m,curve);layer=o.data.uv_layers.new(name='Minecraft 64x64 original atlas')
    for face, coords in zip(o.data.polygons,uvs):
        for k,v in zip(face.loop_indices,coords):layer.data[k].uv=v
    return o
def grow(x,H,slim):
    bark=mat('Seedling bark '+str(slim),(.112,.093,.032),.84)
    vine=mat('Young vine '+str(slim),(.083,.179,.081),.76)
    leafMat=mat('Living leaf '+str(slim),(.13,.33,.075) if not slim else (.235,.34,.081),.61)
    newLeaf=mat('Leaf tips '+str(slim),(.42,.58,.161),.60)
    def leaf(name,start,tip,width,M):
        a=Vector(start);b=Vector(tip);d=b-a;side=d.cross(Vector((.1,-1,.2))).normalized()*width
        mid=a+d*.45;vein=mid+Vector((0,-.009,.010))
        ob=mesh(name,[a,mid+side,vein,mid-side,b],[(0,1,2),(0,2,3),(1,4,2),(2,4,3)],M)
        line('ADDON • leaf veins',[a,vein,b],.0018,newLeaf);return ob
    sx=x+(.09 if slim else -.08)
    tube('ADDON • rooted seedling',[(sx,.032,H-.014),(sx-.008,.032,H+.022),(sx+.006,.032,H+.056),(sx+.010,.040,H+.082)],
        [.014,.011,.008,.003],bark,8)
    leaf('ADDON • crown left seed leaf',(sx+.002,.033,H+.047),(sx-.062,.008,H+.077),.026,leafMat)
    leaf('ADDON • crown right seed leaf',(sx+.006,.038,H+.065),(sx+.063,.019,H+.106),.028,leafMat)
    leaf('ADDON • crown fresh growth',(sx+.009,.038,H+.077),(sx+.012,.034,H+.133),.019,newLeaf)
    side=1 if not slim else -1
    near=x+side*.224
    tube('ADDON • natural shoulder twig',[(near,.055,1.245),(near+side*.035,.045,1.334),(near+side*.080,.036,1.423),
        (near+side*.111,.016,1.457)],[.022,.018,.011,.003],bark,8)
    leaf('ADDON • shoulder leaf 1',(near+side*.060,.038,1.374),(near+side*.103,.001,1.411),.024,leafMat)
    leaf('ADDON • shoulder leaf 2',(near+side*.079,.033,1.404),(near+side*.087,-.012,1.465),.017,leafMat)
    ax=x-side*(.33 if not slim else .305)
    points=[]
    for i in range(24):
        t=i/23; th=t*math.pi*3.6
        points.append((ax+.114*math.cos(th), .116*math.sin(th), .95+t*.223))
    tube('ADDON • forearm winding vine',points,[.007+.006*math.sin(i/23*math.pi) for i in range(24)],vine,8)
    for i in (5,11,16,21):
        v=Vector(points[i]);leaf('ADDON • small vine leaf',v,v+Vector((.028*side,-.018,.038)),.014,leafMat)

def character(x,baseH,slim,evolved,m):
    curve=evolved and not TIER1
    t=baseH/32; a=3 if slim else 4;c=(x,0,0)
    first=len(made)
    def piece(n,dx,z,w,h,d,u,v,shape,dy=0):
        return fitted(n,(x+dx*t,dy,z*t),(w*t,d*t,h*t),face_uv(u,v,w,h,d),m,curve,shape,x)
    piece('Head • exact source eyes and hair quarters',0,28,8,8,8,0,0,'head')
    piece('Torso • jacket artwork unchanged',0,18,8,12,4,16,16,'torso')
    piece('Right arm',-(4+a/2),18,a,12,4,40,16,'arm')
    piece('Left arm',4+a/2,18,a,12,4,32,48,'arm')
    piece('Right leg',-2,6,4,12,4,0,16,'leg')
    piece('Left leg',2,6,4,12,4,16,48,'leg')
    if evolved and PLANT1:grow(x,baseH,slim)
    if evolved and TIER1 and not PLANT1:
        for s in (-1,1):
            xx=x+s*.181
            verts=[(xx-s*.029,.028,baseH-.062),(xx+s*.038,.021,baseH-.062),(xx+s*.021,.030,baseH+.044),
                   (xx-s*.028,.053,baseH-.067),(xx+s*.038,.055,baseH-.065),(xx+s*.020,.049,baseH+.042)]
            mesh('TIER1 ADDON • small neutral ear tips',verts,[(0,1,2),(3,5,4),(0,3,4,1),(1,4,5,2),(0,2,5,3)],fur2 if slim else fur1)
            mesh('TIER1 ADDON • small inner ear',[(xx-s*.012,.020,baseH-.045),(xx+s*.024,.018,baseH-.048),
                  (xx+s*.019,.026,baseH+.020)],[(0,1,2),(2,1,0)],earPink)
    if curve:
        for s in (-1,1):
            xx=x+s*.16
            verts=[(xx-s*.055,.045,baseH-.10),(xx+s*.072,.038,baseH-.095),(xx+s*.032,.050,baseH+.105),
                   (xx-s*.055,.087,baseH-.108),(xx+s*.076,.083,baseH-.105),(xx+s*.033,.067,baseH+.101)]
            mesh('ADDON • detachable cat ear',verts,[(0,1,2),(3,5,4),(0,3,4,1),(1,4,5,2),(0,2,5,3)],fur2 if slim else fur1)
            mesh('ADDON • detachable inner ear',[(xx-s*.026,.034,baseH-.067),(xx+s*.046,.031,baseH-.073),
                (xx+s*.028,.047,baseH+.060)],[(0,1,2),(2,1,0)],earPink)
        side=(-1 if slim else 1)
        tube('ADDON • detachable curved tail',[(x,.111,.79),(x+side*.10,.17,.76),(x+side*.27,.16,.59),
            (x+side*.42,.12,.61),(x+side*.49,.11,.77)],[.051,.052,.047,.038,.004],fur2 if slim else fur1)
    coll=bpy.data.collections.new(('Alex' if slim else 'Steve')+((' | tier one / unchanged base mesh' if TIER1 else ' | curved catfolk') if evolved else ' | reference only'))
    scene.collection.children.link(coll)
    for ob in made[first:]:
        for old in list(ob.users_collection):old.objects.unlink(ob)
        coll.objects.link(ob)
    return coll
for i,f in enumerate((False,True)):
    im=load_skin(i,f);m=atlas_mat(im); hh=1.77 if f else 1.80
    x0=-1.95 if not f else .65;x1=x0+1.20
    character(x0,hh,f,False,m);character(x1,hh,f,True,m)
    for x in [x0,x1]:
        bpy.ops.mesh.primitive_cylinder_add(vertices=64,radius=.44,depth=.038,location=(x,0,-.024))
        assign(bpy.context.object,'metric footprint base',stone)
box('Backdrop', (0,0,-.081),(200,200,.07),floor)
def text(label,x,z,size=.081):
    cc=bpy.data.curves.new(label,'FONT');cc.body=label;cc.align_x='CENTER';cc.align_y='CENTER';cc.size=size
    ob=bpy.data.objects.new(label,cc);scene.collection.objects.link(ob);ob.location=(x,-.29,z);ob.rotation_euler.x=math.pi/2;assign(ob,label,mattext)
text('CLASSIC  /  SAME SOURCE SKIN',-1.35,2.12,.095);text('SLIM  /  SAME SOURCE SKIN',1.25,2.12,.095)
for x,l in [(-1.95,'REFERENCE'),(-.75,('PLANT T1' if PLANT1 else 'TIER 1') if TIER1 else 'CATFOLK'),(.65,'REFERENCE'),(1.85,('PLANT T1' if PLANT1 else 'TIER 1') if TIER1 else 'CATFOLK')]:text(l,x,.045,.073)
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
def area(name,p,power,size,color):
    bpy.ops.object.light_add(type='AREA',location=p);o=bpy.context.object;o.name=name;o.data.energy=power;o.data.shape='DISK';o.data.size=size;o.data.color=color;aim(o,(0,0,1))
area('Lightbox key',(-2.8,-3.6,4.1),330,4.5,(1,.89,.72))
area('Diffuse face fill',(2.6,-3.9,2.7),250,4,(.76,.9,1))
area('Silhouette rim',(1.3,1.8,3.0),290,3,(.6,1,.78))
scene.world.use_nodes=True;scene.world.node_tree.nodes['Background'].inputs[0].default_value=(.086,.115,.121,1)
scene.world.node_tree.nodes['Background'].inputs[1].default_value=.43
bpy.ops.object.camera_add(location=(.02,-8,2.1));cam=bpy.context.object;cam.name='Original atlas comparison';aim(cam,(0,0,1.065));cam.data.type='ORTHO';cam.data.ortho_scale=5.23;scene.camera=cam
scene.unit_settings.system='METRIC';scene.unit_settings.scale_length=1
scene.render.engine='CYCLES';scene.cycles.samples=40;scene.cycles.use_denoising=False
scene.render.resolution_x=1600;scene.render.resolution_y=900;scene.render.resolution_percentage=100
scene.render.image_settings.file_format='PNG';scene.render.filepath=str(OUT/(('plant-starter-same-skin.png' if PLANT1 else 'first-tier-same-skin.png') if TIER1 else 'same-skin-catfolk.png'))
scene['Proof']='Each pair shares one exact packed image and material. Reference meshes are comparison only, not playable reversion.'
bpy.ops.wm.save_as_mainfile(filepath=str(OUT/(('Plantfolk-T1-Original-Player.blend' if PLANT1 else 'Beastfolk-T1-Original-Player.blend') if TIER1 else 'Beastfolk-Same-Skin-Catfolk.blend')))
bpy.ops.render.render(write_still=True)
