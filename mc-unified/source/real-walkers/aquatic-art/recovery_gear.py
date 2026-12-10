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


def _crest(dst,y,cz,rows,colors):
    """Width/offset rows preserve the five-arm star as a pixel silhouette."""
    rose, salmon, sand, red=colors
    mask={(x,cz+i) for i,(a,b) in enumerate(rows) for x in range(a,b+1)}
    for x,z in sorted(mask):
        edge=any((x+dx,z+dz) not in mask for dx,dz in ((-1,0),(1,0),(0,1),(0,-1)))
        dst[x,y,z]=red if not edge and (x+z)%6==0 else rose if edge else salmon
    light_y=y-1 if y<0 else y+1
    for x,dz in ((0,5),(0,6),(0,8),(-3,6),(3,6),(-2,3),(2,3)):
        if (x,cz+dz) in mask:
            dst[x,light_y,cz+dz]=sand


def starfish(k,voxels):
    rose,salmon,sand,red="A14F59","DD856E","FFBE85","B65A56"
    torso={}
    _crest(torso,-3,13,[(-4,-3),(-4,-2),(-3,-1),(-3,0),(-4,3),(-4,3),
      (-3,2),(-2,1),(-2,1),(-1,0),(-1,0)],(rose,salmon,sand,red))
    # Render the two lower arms and center ridge in one contiguous badge.
    for i,(a,b) in enumerate(((2,3),(1,3),(0,2),(0,2))):
        for x in range(a,b+1): torso[x,-3,14+i]=rose if i<2 else salmon
    rows=((-5,-4),(-5,-3),(-4,-2),(-4,0),(-5,4),(-6,5),(-6,5),(-5,4),
          (-4,3),(-3,2),(-2,1),(-1,0),(-1,0))
    _crest(torso,2,12,rows,(rose,salmon,sand,red))
    for i,(a,b) in enumerate(((3,4),(2,4),(1,3),(-1,3))):
        for x in range(a,b+1):torso[x,2,12+i]=rose if i<2 else salmon
    for x,dz in ((-2,8),(1,9),(-1,4),(0,7),(-3,6),(3,6),(0,11)):
        torso[x,3,12+dz]=sand
    voxels(k,"海星｜前后五腕海星甲",torso)
    crown={}
    for s in (-1,1):
        x=lambda a:a if s>0 else -1-a
        for y,z,a,b in ((-3,32,0,3),(-2,33,0,2),(-2,34,0,1),(-1,35,0,0),(2,32,0,3),(3,33,1,3)):
            for i in range(a,b+1):
                crown[x(i),y,z]=sand if (i+z)%3==0 else salmon
        for (a,y,z),(b,yy,zz) in (((3,2,32),(5,4,32)),((4,4,32),(5,5,30)),((2,4,31),(3,5,28))):
            _line(crown,(x(a),y,z),(x(b),yy,zz),rose)
        for z in range(25,30):
            crown[x(4),3,z]=salmon if z%2 else rose
        arm=6 if k.slim else 7
        for z in (15,16,22):
            for y in (-2,-1,0,1):
                crown[x(arm),y,z]=sand if y==-1 and z==16 else salmon
    voxels(k,"海星｜珊瑚色冠饰与腕甲",crown)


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
