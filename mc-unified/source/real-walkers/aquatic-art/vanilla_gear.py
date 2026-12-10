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

def turtle(k):
    c={}
    # A long domed shell with clipped shoulders, asymmetric pigmentation,
    # olive perimeter and separate polygonal (pixel-stair) scutes.
    layers=[
      (2,2,(4,5,5,6,6,7,7,7,7,7,7,7,6,6,5,4)),
      (3,3,(5,6,6,7,7,7,8,8,8,8,7,7,7,6,5,4)),
      (4,3,(4,5,6,6,7,7,7,8,8,7,7,7,6,6,5,4)),
      (5,4,(4,5,5,6,6,7,7,7,7,7,7,6,6,5,4,3)),
      (6,5,(0,3,4,5,5,6,6,6,6,6,5,5,4,3,0,0)),
      (7,6,(0,0,3,3,4,5,5,5,5,5,4,4,3,0,0,0)),
      (8,7,(0,0,0,2,3,4,4,5,5,4,4,3,2,0,0,0)),
    ]
    seeds=[(0,13),(0,17),(0,21),(0,24),(-4,15),(4,15),(-4,19),(4,19),(-4,23),(4,23)]
    palettes=['9AB471','819E57','719950','9FAE70','567A3D','678D4A','7A9D56','88A85C','628845','78A052']
    for y,_,rows in layers:
      for j,radius in enumerate(rows):
       if not radius:continue
       z=j+10
       for x in range(-radius,radius):
        q=abs(x+.5)
        if y<=4:
          color=("304938" if y==2 else "68835A")
          if y>=3 and (q>radius-1.5 or j in (0,15)):
            color=("A39F66" if (abs(x)+j)%4 not in (0,1) else "777B50")
        else:
          ranked=sorted(((x+.5-u)**2*.95+(z+.5-v)**2,i) for i,(u,v) in enumerate(seeds))
          diff=ranked[1][0]-ranked[0][0]
          color="3F5E3F" if diff<2.14 else palettes[ranked[0][1]]
          if diff>2.14 and (x*3+z*7+y)%13==0:color="ACC17A"
        c[x,y,z]=color
    voxels(k,"海龟｜隆起大背甲",c)

def puffer(k):
    for sign in (-1,1):
      c={}
      # Curved sweep, broad root → narrow tip, with a staggered pixel fringe.
      for z,(inner,outer,y0) in {14:(7,8,3),15:(6,10,3),16:(5,11,2),17:(4,11,2),18:(4,10,2),19:(5,8,2),20:(6,7,3)}.items():
       for x in range(inner,outer+1):
         a=x if sign==1 else -1-x
         color="DEA15D" if x<outer-1 else "ECCD90"
         if z in (14,17,19) and x>=inner+1:color="F3D89B"
         if x==inner:color="B87B53"
         c[a,y0,z]=color
         if x in (4,5,6):c[a,y0+1,z]="AE704B"
      voxels(k,"河豚｜左胸鳍" if sign>0 else "河豚｜右胸鳍",c)
    c={}
    for z in range(14,23):
     r=(2,3,4,4,4,4,4,3,2)[z-14]
     for x in range(-r,r):
      color=("C18452" if abs(x+.5)>r-1.4 else "E1AB64")
      c[x,2,z]=color
      if abs(x+.5)<r-.6 and z not in (14,22):c[x,3,z]=color
    # Short two-pixel quills at the upper/mid back and flanks, not a waist belt.
    for x,z in [(-3,16),(2,16),(-4,18),(3,18),(-3,21),(2,21),(-1,22),(0,19),(-1,17)]:
      c[x,4,z]="906148";c[x,5,z]="EBC48F"
      if (x+z)%2==0:c[x,4,z+1]="B37951"
    voxels(k,"河豚｜背部和两侧短刺",c)
    c={}
    for y,zs in [(2,[12,13]),(3,[12,13]),(4,[12,13]),(5,[11,12,13,14]),(6,[10,11,12,13,14,15]),(7,[10,11,14,15])]:
      for z in zs:
       c[0,y,z]="F2D095" if y>=6 else "BE8155"
       if y<=4:c[-1,y,z]="AE7549"
    voxels(k,"河豚｜短鱼尾",c)

def squid(k):
    c={}
    # Long mantle swept back, an open face, a rear skirt and two fins joined
    # to the helmet's side panels. Low brow; no point sticking straight up.
    for z,r,front,back in [(28,4,3,5),(29,4,2,5),(30,4,1,6),(31,4,0,7),
        (32,5,-4,7),(33,5,-4,7),(34,4,-3,8),(35,4,-2,8),(36,3,-1,9),
        (37,3,0,9),(38,2,2,10),(39,1,4,10),(40,1,7,10)]:
      for x in range(-r,r):
       for y in range(front,back+1):
        if z<32 and y<4 and abs(x+.5)<3.5:continue
        if abs(x+.5)>=r-.5 and (y==front or y==back) and r>=4:continue
        color="79445E"
        if z>=35:color="A56B83"
        if y<=front+1 and z>=32:color="B77A8D"
        if y==back:color="8C5271"
        if z in (28,29):color="543C59"
        c[x,y,z]=color
    for sign in (-1,1):
      for z,extent,y0,y1 in [(28,4,3,4),(29,5,2,5),(30,6,1,5),
          (31,7,0,5),(32,7,-1,5),(33,6,0,5),(34,5,1,5),(35,4,2,5)]:
       for x in range(3,extent+1):
        v=x if sign==1 else -1-x
        for y in range(y0,y1+1):
         if x==extent and y in (y0,y1):continue
         color="B5768C" if x>=extent-1 or y==y0 else "8A4E6C"
         if z==31 and y==y0+1:color="D398A1"
         c[v,y,z]=color
    voxels(k,"鱿鱼｜一体后掠头罩和两侧鳍",c)
def gear(k,key):
    {"turtle":turtle,"puffer":puffer,"squid":squid}[key](k)
