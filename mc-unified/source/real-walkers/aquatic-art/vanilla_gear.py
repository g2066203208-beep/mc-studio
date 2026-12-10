"""First-wave accessories on the original Minecraft 1.21.1 default players."""
import bpy, json, sys
from mathutils import Vector

STOCK={}
def stock():
    if not STOCK:
        atlas=sys.argv[sys.argv.index("--stock-atlas")+1]
        STOCK.update(json.load(open(atlas)))
    return STOCK

def player(k, key, material, omit_head=False, omit_legs=False):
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
        if (omit_head and title=="头") or (omit_legs and title.endswith("腿")):continue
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
    # High green shell shaped from the vanilla sea turtle palette. Fewer
    # color bands, larger scutes, and one continuous ivory-olive lip.
    c={}; rim={10:3,11:5,12:6,13:7,14:7,15:8,16:8,17:8,18:8,
       19:8,20:8,21:8,22:7,23:7,24:6,25:5,26:3}
    scales=[(0,12),(0,16),(0,21),(0,25),(-5,14),(5,14),(-5,19),(5,19),(-5,23),(5,23)]
    palette=['388D3A','3FA442','388D3A','3FA442','256433','30723F','2B7138','388D3A','30723F','256433']
    for z,r in rim.items():
      for x in range(-r,r):
        q=abs(x+.5)/r
        for y in range(2,4):c[x,y,z]="365338" if y==2 else "828854"
        domed=2+(0 if q>.82 else 1 if q>.62 else 2 if q>.35 else 3)
        if z in (10,11,25,26):domed=max(2,domed-2)
        if z in (12,24):domed=max(2,domed-1)
        for h in range(domed):
            y=4+h
            ordered=sorted(((x+.5-a)**2*.88+(z+.5-b)**2,i) for i,(a,b) in enumerate(scales))
            delta=ordered[1][0]-ordered[0][0]
            color=palette[ordered[0][1]]
            if q>.76 or z in (10,26):color="948B63"
            elif delta<=2.5:color="1B5B31"
            elif delta>11 and (abs(x)+z)%6==0:color="47BF4A"
            c[x,y,z]=color
    voxels(k,"海龟｜圆拱甲",c)

def puffer(k):
    # A pair of short amber pectoral fins, built with four curved rays;
    # the tips sit behind and beyond even the wide Steve sleeves.
    for side in (-1,1):
      c={}
      for row,(z,root,tip,y) in enumerate(((15,6,9,3),(16,5,11,3),(17,4,11,2),
                   (18,4,10,2),(19,4,8,2),(20,5,7,3))):
       for a in range(root,tip+1):
        x=a if side>0 else -1-a
        color="BF841B" if a<root+2 else "D2A44D"
        if row in (1,3,5) and a>root:color="EECF9B"
        if a==tip:color="FCE5BC"
        c[x,y,z]=color
        if a in (4,5):c[x,y+1,z]="B67826"
      voxels(k,"河豚｜左胸鳍" if side>0 else "河豚｜右胸鳍",c)
    c={}
    rim={14:2,15:3,16:4,17:5,18:5,19:5,20:4,21:3,22:2}
    for z,r in rim.items():
      for x in range(-r,r):
        c[x,2,z]="B67826"
        if abs(x+.5)<r-.5:c[x,3,z]="D8951A" if z>=20 else "D2A44D"
        if abs(x+.5)<r-1.5 and 16<=z<=21:c[x,4,z]="BF841B"
    # Only nine visible recessed barbs, with vanilla cream tips.
    for x,z,y in [(-4,18,4),(3,18,4),(-3,20,5),(2,20,5),(-3,16,5),(2,16,5),(-1,18,5),(-1,21,5),(-1,15,4)]:
        c[x,y,z]="B67826";c[x,y+1,z]="FCE5BC"
    voxels(k,"河豚｜背甲和短刺",c)
    c={}
    for y,zs in [(2,[12,13]),(3,[12,13]),(4,[12,13]),(5,[11,12,13,14]),(6,[11,12,13,14]),(7,[11,14])]:
      for z in zs:
          c[0,y,z]="D2A44D" if y<=5 else "EECF9B"
          if y<=3:c[-1,y,z]="B67826"
    voxels(k,"河豚｜小尾鳍",c)

def squid(k):
    # Low hood: 5 px above the base instead of 10. A single long mantle
    # narrows behind the wearer; small lateral fins blend into the hood.
    c={}
    for y,r,lo,hi in [(-4,3,32,33),(-3,4,32,34),(-2,4,31,35),(-1,4,31,36),
         (0,5,30,36),(1,5,30,36),(2,5,29,36),(3,5,28,36),(4,5,28,36),(5,4,28,36),
         (6,4,29,36),(7,4,29,36),(8,3,30,36),(9,3,31,36),(10,2,32,35),(11,1,33,35)]:
      for z in range(lo,hi+1):
        xrad=r-(1 if z==hi and r>=3 else 0)
        for x in range(-xrad,xrad):
          if y<4 and z<32 and -4<=x<4:continue
          color="223B4D" if z<=30 else ("546D80" if z>=35 else "385265")
          if abs(x+.5)>xrad-.65 and z in (31,32):color="406078"
          c[x,y,z]=color
    for side in (-1,1):
      for y,inner,outer,z0,z1 in [(0,4,5,31,32),(1,4,6,31,32),(2,4,7,31,32),
                 (3,4,7,31,32),(4,4,7,31,32),(5,4,6,31,33),(6,4,5,31,33),(7,3,5,32,33),(8,3,4,32,33)]:
        for a in range(inner,outer+1):
          x=a if side>0 else -1-a
          for z in range(z0,z1+1):
           if a==outer and z==z0 and y not in (3,4):continue
           c[x,y,z]="708899" if a==outer and z==z1 else "406078"
    voxels(k,"鱿鱼｜原版乌青色后掠尖帽",c)
def gear(k,key):
    {"turtle":turtle,"puffer":puffer,"squid":squid}[key](k)
