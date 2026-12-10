"""First-wave accessories on the original Minecraft 1.21.1 default players."""
import bpy, json, sys
from mathutils import Vector

STOCK={}
def stock():
    if not STOCK:
        atlas=sys.argv[sys.argv.index("--stock-atlas")+1]
        STOCK.update(json.load(open(atlas)))
    return STOCK

def player(k, key, material):
    name='alex' if k.slim else 'steve'
    atlas=stock()[name]
    width=3 if k.slim else 4
    cuboids=(
        ("头",(0,0,28),(8,8,8),(0,0),(32,0),.5),
        ("躯干",(0,0,18),(8,4,12),(16,16),(16,32),.25),
        ("右臂",(-(4+width/2),0,18),(width,4,12),(40,16),(40,32),.25),
        ("左臂",(4+width/2,0,18),(width,4,12),(32,48),(48,48),.25),
        ("右腿",(-2,0,6),(4,4,12),(0,16),(0,32),.25),
        ("左腿",(2,0,6),(4,4,12),(16,48),(0,48),.25),
    )
    for title,origin,size,base,outer,delta in cuboids:
        uvbox(k,title,origin,size,base,0,atlas,material)
        uvbox(k,title+' · 原皮肤外层',origin,size,outer,delta,atlas,material)

def uvbox(k,title,origin,size,uv,d,atlas,mat):
    w,dep,h=size;x,y,z=origin;X,Y,Z=w/2+d,dep/2+d,h/2+d;u,v=uv
    # Top-left positions and down/right vectors follow the stock skin cuboid UV net.
    sides=(
        (u+dep,v+dep,w,h,(x-X,y-Y,z+Z),(2*X,0,0),(0,0,-2*Z),(0,-1,0)),
        (u+2*dep+w,v+dep,w,h,(x+X,y+Y,z+Z),(-2*X,0,0),(0,0,-2*Z),(0,1,0)),
        (u,v+dep,dep,h,(x-X,y+Y,z+Z),(0,-2*Y,0),(0,0,-2*Z),(-1,0,0)),
        (u+dep+w,v+dep,dep,h,(x+X,y-Y,z+Z),(0,2*Y,0),(0,0,-2*Z),(1,0,0)),
        (u+dep,v,w,dep,(x-X,y+Y,z+Z),(2*X,0,0),(0,-2*Y,0),(0,0,1)),
        (u+dep+w,v,w,dep,(x-X,y-Y,z-Z),(2*X,0,0),(0,2*Y,0),(0,0,-1)),
    )
    verts=[];faces=[];colors=[];lookup={}
    for su,sv,tw,th,A,R,D,n in sides:
        A=Vector(A);R=Vector(R)/tw;D=Vector(D)/th
        reverse=R.cross(D).dot(Vector(n))<0
        for q in range(th):
            for t in range(tw):
                c=atlas[(sv+q)*64+su+t]
                if c is None:continue
                P=A+R*t+D*q
                quad=[P,P+R,P+R+D,P+D]
                start=len(verts);verts.extend(map(tuple,quad))
                faces.append(tuple(range(start+3,start-1,-1) if reverse else range(start,start+4)))
                if c not in lookup:lookup[c]=len(lookup)
                colors.append(lookup[c])
    if not faces:return
    k.count+=1
    mesh=bpy.data.meshes.new(title);mesh.from_pydata(verts,[],faces);mesh.update()
    obj=bpy.data.objects.new(title,mesh);k.col.objects.link(obj);obj.parent=k.root
    obj['vanilla_skin']=True
    for color in lookup:mesh.materials.append(mat(color))
    for poly,i in zip(mesh.polygons,colors):poly.material_index=i

# Each accessory is the exterior of 1×1×1 integral cubes. Shared faces are
# removed for a light scene and the exact cube list is kept in the Blender file.
VOXEL_FACE=[
 ((-1,0,0),((0,0,0),(0,0,1),(0,1,1),(0,1,0))),
 ((1,0,0),((1,0,0),(1,1,0),(1,1,1),(1,0,1))),
 ((0,-1,0),((0,0,0),(1,0,0),(1,0,1),(0,0,1))),
 ((0,1,0),((0,1,0),(0,1,1),(1,1,1),(1,1,0))),
 ((0,0,-1),((0,0,0),(0,1,0),(1,1,0),(1,0,0))),
 ((0,0,1),((0,0,1),(1,0,1),(1,1,1),(0,1,1))),
]
def voxels(k,name,cells):
    verts=[];faces=[];used={};indices=[]
    for (x,y,z),color in sorted(cells.items()):
        assert isinstance(x,int) and isinstance(y,int) and isinstance(z,int)
        cid=used.setdefault(color,len(used))
        for (dx,dy,dz),corners in VOXEL_FACE:
            if (x+dx,y+dy,z+dz) in cells:continue
            u=len(verts);verts.extend((x+a,y+b,z+c) for a,b,c in corners)
            faces.append((u,u+1,u+2,u+3));indices.append(cid)
    slots=[None]*len(used)
    for c,i in used.items():
        cname='#'+c.upper()
        mat=bpy.data.materials.get(cname)
        if mat is None:
            def linear(v):return v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4
            mat=bpy.data.materials.new(cname)
            mat.diffuse_color=(*(linear(int(c[j:j+2],16)/255) for j in (0,2,4)),1)
        slots[i]=mat
    mesh=bpy.data.meshes.new(name);mesh.from_pydata(verts,[],faces);mesh.update()
    o=bpy.data.objects.new(name,mesh);k.col.objects.link(o);o.parent=k.root;k.count+=1
    for mat in slots:mesh.materials.append(mat)
    for f,i in zip(mesh.polygons,indices):f.material_index=i
    o['aquatic_accessory']=True;o['pixel_unit']=1
    o['voxel_count']=len(cells);o['voxels_json']=json.dumps([(x,y,z,c) for (x,y,z),c in sorted(cells.items())],separators=(',',':'))
    return o

def octagon(x,z,r):
    a=abs(x+.5); b=abs(z+.5-18.5)
    return max(a,b)<=r and a+b<=r*1.57
def turtle(k):
    c={}
    # 14×15 stepped outer rim, physically wider and taller than the 8×12 torso.
    for z in range(11,26):
      for x in range(-7,7):
        a=abs(x+.5);b=abs(z+.5-18.5)
        if a>7 or b>7.5 or a+b>11:continue
        c[x,2,z]="28493A"
        c[x,3,z]="57774C" if max(a,b)>5.0 or a+b>9.1 else "355A40"
        if max(a,b)<=5.5 and a+b<=8.5:
          c[x,4,z]="48774A";c[x,5,z]="48774A"
        if max(a,b)<=4.5 and a+b<=6.9:
          # Dark seams between lighter scutes, edged in warm olive.
          color="375D45" if x in (-3,2) or z in (16,20) else ["82A15D","719458","91AD66"][(x//3+z//3)%3]
          c[x,6,z]=color
        if max(a,b)>5.8 and z in (13,17,21,24):c[x,4,z]="9C9762"
    voxels(k,"海龟 · 大型像素背甲",c)
def puffer(k):
    # Start fins at the lateral sides of the back, so they remain separate
    # from the stock torso and clearly project past both wide and slim arms.
    for sign in (-1,1):
        c={}
        for x,lo,hi in [(4,17,18),(5,16,19),(6,15,19),(7,15,19),(8,15,18),(9,15,18),(10,16,17),(11,16,16)]:
            a=x if sign>0 else -1-x
            for z in range(lo,hi+1):
                c[a,2,z]="D8A25B" if z not in (lo,hi) else ("F7D49A" if z==hi else "BA7D47")
            if x in (5,6,7,8,9):
                c[a,1,17]="F7D49A"
        voxels(k,"河豚 · 左胸鳍" if sign>0 else "河豚 · 右胸鳍",c)
    c={}
    for y,lo,hi in [(2,13,14),(3,13,14),(4,13,14),(5,12,15),(6,12,15),(7,11,16)]:
        for z in range(lo,hi+1):
            if y==7 and z in (13,14):continue
            c[0,y,z]="F6CB81" if y>4 and z in (lo,hi) else "C78749"
            if y in (2,3,4):c[-1,y,z]="C78749"
    voxels(k,"河豚 · 后腰小尾",c)
def squid(k):
    c={}
    # Whole joined mantle cap: a rectangular base transitioning to a stepped
    # pointed crown. No separate ear fins and no modification to the base head.
    for z,rx,lo,hi in [
        (32,4,-4,3),(33,4,-4,4),(34,4,-3,4),(35,3,-3,4),
        (36,3,-2,4),(37,2,-2,4),(38,2,-1,4),(39,1,0,4),(40,1,1,3),(41,1,2,2)]:
        for x in range(-rx,rx):
            for y in range(lo,hi+1):
                if abs(x+.5)>=rx-.5 and y in (lo,hi) and rx>2:continue
                color="76445C"
                if y<=lo+1:color="A56B83" if z<37 else "C88A99"
                elif x in (-rx,rx-1):color="8D586E"
                if z==32 and y==lo:color="D0949F"
                c[x,y,z]=color
    voxels(k,"鱿鱼 · 一体尖顶像素头罩",c)
def gear(k,key):
    {"turtle":turtle,"puffer":puffer,"squid":squid}[key](k)
