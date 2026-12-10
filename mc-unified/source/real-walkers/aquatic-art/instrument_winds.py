"""Five editable, 1-pixel wind instruments for the aquatic band."""

from math import cos, pi, sin


def _walk(a, b):
    p = list(a)
    spans = [abs(a[i]-b[i]) for i in range(3)]
    used = [0,0,0]
    yield tuple(p)
    while p != list(b):
        i = min((j for j in range(3) if used[j] < spans[j]),
                key=lambda j:(used[j]+.5)/spans[j])
        p[i] += 1 if b[i] > a[i] else -1
        used[i] += 1
        yield tuple(p)


def _box(g, lo, hi, c):
    for z in range(lo[2], hi[2]+1):
        for y in range(lo[1], hi[1]+1):
            for x in range(lo[0], hi[0]+1):
                g[x,y,z] = c


def _pipe(g, points, colors, thick=1):
    """Continuous staircase pipe; tint the crown without taper float geometry."""
    shade, lit, gleam = colors
    for a,b in zip(points, points[1:]):
        for x,y,z in _walk(a,b):
            if thick==1:
                if (x,y,z) not in g:g[x,y,z]=lit if (x+y+z)%5 else gleam
            else:
                for i in range(thick):
                    for j in range(thick):
                        # Two offset layers shade well from stage side.
                        g[x+i,y,z+j]=shade if j==0 else lit
                if (x+2*y+z)%5==0:
                    g[x,y,z+thick-1]=gleam


def _bell(g, center, axis, bands, palette):
    """Open bell with actual negative space and stepped, darker inner walls."""
    dark, bronze, gold, edge = palette
    for step,(outer,inner) in enumerate(bands):
        for u in range(-outer-1,outer+2):
            for v in range(-outer-1,outer+2):
                d=u*u+v*v
                if d>(outer+.42)**2 or (inner and d<(inner-.20)**2):
                    continue
                x,y,z=center
                if axis=='forward':
                    p=(x+u,y-step,z+v)
                    light=v
                elif axis=='right':
                    p=(x+step,y+u,z+v)
                    light=v
                else:
                    p=(x+u,y+v,z+step)
                    light=-v
                if step==len(bands)-1:
                    c=edge if light>=0 else gold
                elif d<=(inner+.68)**2 and inner>=1:
                    c=dark
                else:
                    c=gold if light>0 else bronze
                g[p]=c


def _done(k, voxels, name, g, grips):
    obj = voxels(k, name, g)
    if obj is not None:
        obj["right_grip"],obj["left_grip"]=grips
        obj["wind_instrument"]=True
        obj["front_direction"]="-Y"
    return obj


def recorder(k, voxels):
    dark,cane,pearl,aqua="504453","C3A785","F0DFC0","78A9A8"
    g={}
    # Vertical (not transverse) fipple flute: mouth at the head, then a
    # gently tilted bore, fingerholes on the exposed forward panel.
    for z in range(10,27):
        y=-6-(26-z)//3
        x=(26-z)//8
        w=1 if z<24 else 0
        for dx in range(-w,w+1):
            for dy in range(-1,2):
                if abs(dx)+abs(dy)==2 and z not in (11,12,23):continue
                g[x+dx,y+dy,z]=dark if dy==1 else cane if dx else pearl
        if z in (12,15,17,19,21) and w:
            g.pop((x,y-1,z),None)
            g[x,y,z]=-1  # recess, not a black dot on top
        if z in (11,22,24):
            for p in ((x-1,y,z),(x+1,y,z),(x,y-1,z)):
                if p in g or z<24:g[p]=aqua
    for p in [p for p,c in g.items() if c==-1]:
        g[p]="302B3B"
    # True front window: a little open square immediately below the beak.
    g.pop((0,-7,23),None)
    g[0,-6,23]="302B3B"
    _box(g,(0,-5,25),(0,-4,26),pearl)
    for xx in (1,3):
        g[xx,-11,10]=aqua
    return _done(k,voxels,"竖笛｜贝白风口、内凹指孔和海青箍",g,((.15,-8.4,20.2),(1.25,-8.6,21.1)))


def trumpet(k, voxels):
    dark,brass,sun,rim,sea="5B4131","AE7641","DCAE61","F6D68E","489A94"
    g={}
    _pipe(g,[(0,-4,25),(0,-8,25),(0,-17,25)],(dark,brass,sun),2)
    _pipe(g,[(0,-7,24),(0,-7,21),(0,-10,21),(0,-14,21),(0,-16,22),
             (0,-16,24),(0,-15,25)],(dark,brass,sun))
    # Three piston valve bodies at hand span, and pearly finger buttons.
    for y,z in ((-9,28),(-11,29),(-13,28)):
        _box(g,(-1,y,23),(1,y,26),brass)
        g[0,y-1,25]=sun
        _box(g,(-1,y,27),(1,y,27),sea)
        g[0,y,z]=rim
        if z>28:g[0,y,28]=sun
    _box(g,(-1,-5,25),(1,-5,25),"D4D9C4")
    _bell(g,(0,-16,25),"forward",((1,0),(2,0),(2,1),(3,2),(4,3)),(dark,brass,sun,rim))
    return _done(k,voxels,"小号｜三活塞、回管与开口铜喇叭",g,((-.7,-8.7,25.7),(1,-8.5,23)))


def trombone(k, voxels):
    dark,brass,sun,rim,iron,sea="50403D","AC7548","E4B778","FCE1A5","B2C5C2","4D8C8D"
    g={}
    # The playing slide is a long, obvious parallel double run with a real U.
    _pipe(g,[(0,-4,25),(-2,-6,25),(-2,-10,25),(-2,-24,25),
             (-2,-27,24),(-2,-27,21),(-2,-25,20),(-2,-9,20)],(dark,brass,sun))
    _pipe(g,[(-2,-9,20),(-1,-6,20),(2,-6,22),(3,-8,24),
              (3,-12,25),(3,-15,25)],(dark,brass,sun),2)
    for y in range(-24,-12):
        g[-2,y,25]=iron if y%4 else "CBD5C8"
        g[-2,y,20]=iron
    for y,x in ((-10,-2),(-18,-2)):
        _box(g,(x,y,21),(x,y,24),sea if y==-18 else brass)
        g[x-1,y,22]=rim
    for zz in range(21,25):
        g[-3,-27,zz] = brass if zz%2 else sun
    _bell(g,(3,-13,25),"forward",((1,0),(2,0),(2,1),(3,2),(4,3)),(dark,brass,sun,rim))
    _pipe(g,[(-2,-9,24),(0,-9,24),(3,-9,24)],(dark,brass,sun))
    return _done(k,voxels,"长号｜独立长滑管、握杆和双导轨",g,((-2.5,-9.7,23.5),(2.25,-8.5,24)))


def horn(k, voxels):
    dark,bronze,gold,rim,sea="573844","936142","CE9E64","EECE96","477B78"
    g={}
    # Three concentric brass loops keep open space visible around their tubes.
    cx,cz=-1,20
    for j,(rx,rz,y) in enumerate(((6.1,5.9,-10),(4.25,4.0,-11),(5.2,4.85,-8))):
        loop=[(round(cx+cos(i*pi/16)*rx),y,round(cz+sin(i*pi/16)*rz))
              for i in range(33-j*2)]
        _pipe(g,loop,(dark,bronze,gold),1 if j else 2)
    _pipe(g,[(0,-4,25),(0,-7,25),(-1,-9,25),(-1,-10,25)],(dark,bronze,gold))
    _pipe(g,[(-4,-11,21),(-3,-9,21),(-3,-8,21)],(dark,bronze,gold))
    _pipe(g,[(2,-11,17),(3,-10,16),(5,-10,16),(7,-10,17)],(dark,bronze,gold),2)
    _bell(g,(6,-10,17),"right",((1,0),(2,0),(3,1),(4,2),(5,4)),(dark,bronze,gold,rim))
    for i,(x,z) in enumerate(((-3,23),(-1,23),(1,22))):
        _box(g,(x,-12,z-3),(x,-11,z),sea if i==1 else bronze)
        _pipe(g,[(x,-12,z-1),(x,-13,z+1)],(dark,gold,rim))
        g[x,-14,z+1]=rim
    return _done(k,voxels,"圆号｜三层盘管、转阀和侧向大喇叭",g,((-3,-10,21),(5,-9,20)))


def saxophone(k, voxels):
    dark,brass,sun,rim,teal,pearl="564443","A87950","D3A662","F7DFA7","387978","D1E3D2"
    g={}
    _box(g,(0,-5,25),(0,-4,25),"252936")  # black reed beak
    _pipe(g,[(0,-6,25),(1,-8,26),(2,-9,26),(3,-10,25),
             (2,-11,22),(2,-12,17),(3,-12,12),(4,-12,11),
             (6,-12,11),(7,-12,12),(8,-12,14),(8,-12,17)],
             (dark,brass,sun),2)
    _bell(g,(8,-12,15),"up",((1,0),(2,0),(2,1),(3,2),(3,2)),(dark,brass,sun,rim))
    # Alternate pearl touches and a long rod beside the keys.
    for i,z in enumerate((14,16,18,20,22,24)):
        x=2 if i%2==0 else 3
        y=-13 if z<=20 else -12
        g[x,y,z]=pearl
        g[x+1,y,z]=sun
        if z in (16,20):g[x-1,y,z]=teal
    _pipe(g,[(4,-13,14),(4,-13,20),(4,-12,23)],(dark,brass,sun))
    g[4,-12,12]=teal
    g[5,-12,12]=teal
    return _done(k,voxels,"中音萨克斯｜单簧弯脖、J形弯管与珠键",g,((.85,-8.1,21.7),(3,-9.3,19.3)))


BUILD={"recorder":recorder,"trumpet":trumpet,"trombone":trombone,
       "horn":horn,"saxophone":saxophone}
