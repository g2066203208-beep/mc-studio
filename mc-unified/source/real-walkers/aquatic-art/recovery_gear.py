"""Tier IV silhouettes built only from accessory voxels over a stock player skin."""
from math import cos, floor, sin, tau


def _run(a,b):
    """Face-connected stair-stepping along an authored, short 3-D ridge."""
    p=list(a)
    yield tuple(p)
    n=[abs(b[i]-a[i]) for i in range(3)]
    used=[0,0,0]
    while tuple(p)!=tuple(b):
        i=min((j for j in range(3) if used[j]<n[j]),key=lambda j:(used[j]+.5)/n[j])
        p[i]+=1 if b[i]>a[i] else -1
        used[i]+=1
        yield tuple(p)


def _line(dst,a,b,c):
    for p in _run(a,b):
        dst[p]=c


def _star_mask(cx,cz,r,angle,inner=.55):
    # Alternating broad troughs and rounded arm tips, fitted to the pixel grid.
    pts=[(cx+cos(angle+i*tau/10)*r*(inner if i%2 else 1),
          cz+sin(angle+i*tau/10)*r*(inner if i%2 else 1)) for i in range(10)]
    out=set()
    for x in range(floor(cx-r),floor(cx+r)+1):
        for z in range(floor(cz-r),floor(cz+r)+1):
            xx,zz=x+.5,z+.5
            inside=False
            for (px,pz),(qx,qz) in zip(pts,pts[1:]+pts[:1]):
                if (pz>zz)!=(qz>zz) and xx<(qx-px)*(zz-pz)/(qz-pz)+px:inside=not inside
            if inside:out.add((x,z))
    return out


def starfish(k,voxels):
    # One sculpted orange cushion star, resting off-center on the shoulder.
    # No breastplate or bracers. Quiet pearly accents separate it from the shell mobs.
    coral,shadow,deep,peach,pearl="E98265","B05351","873E49","F4A483","FFD2A1"
    mask=_star_mask(1.5,18.5,8.5,tau*.21)
    body={}
    for x,z in mask:
        near=sum((x+dx,z+dz) in mask for dx,dz in ((-1,0),(1,0),(0,-1),(0,1)))
        body[x,2,z]=deep
        body[x,3,z]=shadow if near<4 else coral
        if near==4:body[x,4,z]=coral if z<19 else peach
        if near==4 and (x-1.5)**2+(z-18.5)**2<=8:
            body[x,5,z]=peach
    for x,z in ((0,17),(2,17),(1,19),(3,20),(0,21),(-2,19),(4,19),(-2,16),(4,16),(1,23)):
        if (x,z) in mask:
            high=max(y for y in (2,3,4,5) if (x,y,z) in body)
            body[x,high,z]=pearl
    voxels(k,"海星｜珊瑚色五腕软背饰",body)
    # A single tiny off-center star pin; keep the face, chest and sleeves clear.
    pin={}
    for x,z in _star_mask(3,33.4,3.35,tau*.30,.57):
        pin[x,-3,z]=shadow
        if (x,z) in ((2,32),(2,33),(3,33),(2,34)):
            pin[x,-4,z]=pearl if z>=33 else peach
        else: pin[x,-3,z]=coral if z>=32 else shadow
    for x in (1,2,3):
        pin[x,-2,32]=shadow
    voxels(k,"海星｜偏侧小星扣（原脸露出）",pin)


def axolotl(k,voxels):
    rose, stem, shade, tip="E993B0","BE638B","965275","F8BED1"
    gills={}
    for s in (-1,1):
        m=lambda a:a if s>0 else -1-a
        for i,((x,y,z),(ex,ey,ez)) in enumerate((
            ((4,-1,30),(7,1,34)),((4,0,28),(9,1,29)),((4,1,26),(7,3,24))
        )):
            p=(m(x),y,z);q=(m(ex),ey,ez)
            core=list(_run(p,q))
            for j,(gx,gy,gz) in enumerate(core):
                gills[gx,gy,gz]=shade if j<2 else stem if j<len(core)-2 else rose
                if j<3 or j%2==0: continue
                ext=-1 if s<0 else 1
                for up in (-1,1):
                    last=(gx+ext,gy-1,gz+up*(2 if i!=1 else 1))
                    _line(gills,(gx,gy,gz+up),last,rose)
                    gills[last]=tip if j>=len(core)//2 else rose
                gills[gx,gy+1,gz]=rose
            gills[m(4),y+1,z]=stem
            gills[m(4),y+1,z+1]=stem
    voxels(k,"美西螈｜六束分枝外鳃",gills)
    tail={}
    for y,center,wide,lo,hi,fin in (
        (2,0,2,12,15,15),(3,0,2,12,15,16),(4,0,2,11,14,17),
        (5,-1,2,11,14,17),(6,-1,2,11,13,17),(7,-2,1,10,13,16),
        (8,-2,1,10,13,16),(9,-3,1,10,12,16),(10,-3,1,10,12,15),
        (11,-2,1,11,13,16),(12,-2,1,11,13,15),(13,-1,1,12,13,14),
        (14,-1,1,13,13,14),(15,0,1,13,13,13)):
        for x in range(center-wide,center+wide):
            for z in range(lo,hi+1):
                tail[x,y,z]=stem if z==lo else rose
        for z in range(hi+1,fin+1):
            tail[center,y,z]=tip if z==fin else rose
    voxels(k,"美西螈｜细长浅粉尾鳍",tail)
    web={}
    for s in (-1,1):
        m=lambda a:a if s>0 else -1-a
        for a,y in ((0,-3),(1,-3),(2,-3),(3,-3),(1,-4),(2,-4)):
            web[m(a),y,0]=stem if y==-3 else tip
        for i in range(4):
            web[m(i),-3,1]=rose
        for a,z in ((4,24),(4,23),(5,22),(5,21)):
            web[m(a),2,z]=tip if z%2==0 else stem
    voxels(k,"美西螈｜轻薄蹼足与肩后小鳍",web)


def jellyfish(k,voxels):
    blue, indigo, lilac, light, aqua="6CBEC5","46588C","899BD4","CEEAF5","8AD8D0"
    shell={}
    for z,rx,ry in ((32,6.2,5.4),(33,6.2,5.4),(34,5.9,5.1),(35,5.05,4.35),
                    (36,4.25,3.65),(37,2.95,2.75),(38,1.75,1.5)):
        for x in range(-7,7):
            for y in range(-6,7):
                xx=x+.5;yy=y-.25
                radius=(xx/rx)**2+(yy/ry)**2
                if radius>1: continue
                if radius<.57 and z<=34: continue
                if z==32 and y<-4 and abs(xx)<3: continue
                shell[x,y,z]=(aqua if (x-y)%5==0 else blue) if z==32 else (
                     indigo if z==33 else lilac if z<=35 else light if (x+y)%4 else aqua)
    for q in range(8):
        t=tau*(q+.5)/8
        x,y=floor(5.9*cos(t)),floor(.75+5.0*sin(t))
        if y<-2 and abs(x)<4: continue
        shell[x,y,31]=blue
        shell[x,y,30]=lilac
    voxels(k,"灯塔水母｜露出原脸的像素伞盖",shell)
    hems={}
    for i,(x,y,z,l) in enumerate(((-5,-2,32,6),(4,-2,32,6),(-6,1,32,9),(5,1,32,9),
            (-5,3,32,12),(4,3,32,12),(-3,5,32,14),(2,5,32,14),(-1,5,32,16))):
        s=-1 if x<0 else 1
        points=[(x,y,z),(x+s,y+1,z-3),(x+s,y+2,z-6),
                (x,y+2,z-max(l-3,6)),(x-s,y+3,z-l)]
        for j,(a,b) in enumerate(zip(points,points[1:])):
            if a!=b:_line(hems,a,b,(lilac,blue,aqua,light)[j])
        if i%2==0:
            gx,gy,gz=points[-1]
            hems[gx,gy,gz-1]=aqua
    voxels(k,"灯塔水母｜九条一像素飘带",hems)


BUILD={"starfish":starfish,"axolotl":axolotl,"jellyfish":jellyfish}
