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

def gear(k,key):
    start={p.name for p in k.root.children}
    if key=="turtle":
        # Compact eight-sided shell, fitted solely behind the torso.
        base=((-2.3,3.00,14.7),(2.3,3.00,14.7),(3.25,3.00,16.0),(3.25,3.00,21.0),(2.25,3.00,22.1),(-2.25,3.00,22.1),(-3.25,3.00,21.0),(-3.25,3.00,16.0))
        k.fin("龟壳 · 边缘",base,"31573D",1.40)
        k.fin("龟壳 · 甲片面",tuple((x*.80,3.89,18.3+(z-18.3)*.83) for x,y,z in base),"517C4E",.60)
        for y,z in enumerate((16.48,18.48,20.46)):
            for j,x in enumerate((-1.47,0,1.47)):
                if y in (0,2) and j!=1:continue
                k.box("小片龟甲",(x,4.24,z),(1.31,.36,1.70),("79A36A","9EB370","638956")[(j+y)%3])
        for sign in (-1,1):
            k.box("龟甲边角",(sign*2.44,4.05,18.2),(.53,.36,1.52),"B1A567")
    elif key=="puffer":
        for side in (-1,1):
            x=7.85 if k.slim else 8.50
            points=((side*3.82,2.32,17.85),(side*x,2.75,18.2),(side*(x+.23),2.69,17.0),(side*(x-.08),2.57,15.66),(side*3.82,2.34,16.72))
            k.fin("河豚 · 两侧小胸鳍",points,"DAA15D",.34)
            k.beam("河豚 · 鳍纹",(side*4.7,2.4,17.46),(side*x,2.69,17.28),.23,.19,"FDE0A1")
        k.beam("河豚 · 后腰短尾的根",(0,2.23,13.8),(0,4.3,13.55),1.02,1.03,"AA754C")
        k.fin("河豚 · 小鱼尾",((0,3.93,13.67),(0,6.62,15.03),(0,6.15,13.7),(0,6.78,12.36),(0,4.02,13.34)),"E4AC66",.43)
    elif key=="squid":
        for sign in (-1,1):
            k.fin("鱿鱼 · 头侧短鳍",((sign*4.28,1.18,27.7),(sign*5.96,1.99,29.47),(sign*6.12,2.33,31.23),(sign*5.53,2.05,32.05),(sign*4.3,.52,31.3)),"987187",.46)
            k.beam("鱿鱼 · 鳍前缘",(sign*4.49,.92,29.92),(sign*5.77,1.87,31.61),.37,.28,"D38E9F")
    else:raise ValueError(key)
    for p in k.root.children:
        if p.name not in start:p['aquatic_accessory']=True
