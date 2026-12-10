"""Tier V accessories; the original player skin is never painted over."""
from math import floor, sqrt


def _path(a, b):
    p=list(a)
    yield tuple(p)
    extent=[abs(b[i]-a[i]) for i in range(3)]
    steps=[0,0,0]
    while tuple(p)!=tuple(b):
        i=min((j for j in range(3) if steps[j]<extent[j]),
              key=lambda j:(steps[j]+.5)/extent[j])
        p[i]+=1 if b[i]>a[i] else -1
        steps[i]+=1
        yield tuple(p)


def _stroke(cells, points, palette):
    for i,(a,b) in enumerate(zip(points,points[1:])):
        for p in _path(a,b):
            cells[p]=palette[i%len(palette)]


def _sym(x,s):return x if s>0 else -x-1


def mermaid(k,voxels):
    dark,shade,teal,jade,sea,pearl,violet=(
        "144C54","22716E","348E85","51B6A5","78D2BC","CDF3D9","839AC6")
    body={}
    # Shared exact hip dimensions on both vanilla rigs. A sculpted SINGLE tail,
    # compact at the waist, then below and behind the body in a sweeping J.
    sections={
      13:(0,3,2),12:(0,4,2),11:(0,4,2),10:(0,4,2),9:(0,3,2),
      8:(1,3,2),7:(1,3,2),6:(2,3,2),5:(3,3,2),4:(4,2,2),
      3:(5,2,3),2:(7,2,4),1:(9,2,4),0:(12,1,3),
    }
    for z,(center,r,depth) in sections.items():
        for x in range(-r,r):
            q=abs(x+.5)/r
            for y in range(center-depth,center+depth+1):
                v=abs(y-center)/(depth+.5)
                if q*q+v*v>1.50:continue
                if y==center-depth:
                    col=pearl if abs(x+.5)<r*.47 else sea
                elif y<center-1:col=jade
                elif y>=center+depth-1:col=dark if q>.70 else teal
                else:col=shade if q>.75 else teal
                # Overlapping, deliberately sparse cyan scale pixels.
                if q>.53 and y<center+depth and (y+(z%2)*2+abs(x))%5==0:
                    col=sea if y<center+1 else jade
                if z in (10,11,12) and abs(x+.5)>=r-1 and y==center+depth-1:
                    col=jade
                body[x,y,z]=col
    voxels(k,"美人鱼｜腰下完整渐收鱼尾（无双腿）",body)
    flukes={}
    # Two fan lobes separate at the ends, with a stepped central notch.
    for s in (-1,1):
        for a,(y0,y1) in enumerate(((13,16),(12,17),(12,18),(12,19),(13,20),
                (13,20),(14,21),(15,21),(16,21),(18,21),(19,21),(20,20))):
            x=_sym(a,s)
            for y in range(y0,y1+1):
                # rise slightly outward: a sculpted fin rather than a coplanar board.
                z=0 if a<7 else 1 if a<10 else 2
                col=jade if y==y0 else sea
                if y==y1:col=violet if a>6 else teal
                if (a in (2,5,8) and y>y0) or y==y1-1:col=pearl
                flukes[x,y,z]=col
                if a<3 and y<16:flukes[x,y,z+1]=teal
                if a in (7,9) and y==y0:flukes[x,y,z-1]=teal
        flukes[_sym(9,s),19,2]=sea
        for (a,y,z) in ((6,17,1),(8,18,2),(10,20,2)):
            flukes[_sym(a,s),y,z]=pearl
    voxels(k,"美人鱼｜双叶珠光长尾鳍",{p:c for p,c in flukes.items() if p not in body})
    for s in (-1,1):
        cells={}
        # A light ear frill, behind the hairline and outside the vanilla face.
        for i,(a,y,z) in enumerate(((4,0,30),(5,1,31),(6,1,32),(6,1,30),
                                     (5,1,29),(5,1,28),(4,1,28),(5,2,30))):
            cells[_sym(a,s),y,z]=(jade,sea,pearl,violet)[i%4]
        _stroke(cells,[(_sym(4,s),1,29),(_sym(5,s),1,29),(_sym(5,s),1,31),(_sym(6,s),1,31)],(teal,jade))
        cells[_sym(4,s),1,30]=jade
        for a,y,z in ((4,2,13),(5,2,12),(5,2,11),(6,3,10),(5,3,10),(4,3,10),(4,2,10),(4,2,11),(4,2,12)):
            cells[_sym(a,s),y,z]=violet if a==6 else sea if a==5 else jade
        voxels(k,"美人鱼｜侧鳍与耳鳍 "+str(s),cells)


def angler(k,voxels):
    ink,bark,flesh,mauve,kelp="272D44","3D4866","59557A","A17FAB","50938E"
    rods={}
    # Organic lure emerges from the back of the bare head, leans forward,
    # and droops beyond the face. No mask or helmet covers the original skin.
    points=[(0,3,30),(0,3,33),(0,2,35),(0,0,37),
            (0,-3,38),(0,-6,37),(1,-8,35),(1,-8,33)]
    _stroke(rods,points,(ink,bark,flesh,mauve,flesh,bark,kelp))
    for i,(x,y,z) in enumerate(points[:5]):
        rods[x-1,y,z]=bark if i<2 else flesh
        if i<3:rods[x,y+1,z]=ink
    for x in (-1,0,1):
        for y in (3,4):
            rods[x,y,31]=ink


    glow={}
    for z,rr in ((31,1.05),(32,1.80),(33,1.65),(34,1.03)):
        for x in range(-1,4):
            for y in range(-10,-6):
                r=(x-1)**2+(y+8)**2
                if r<=rr*rr:
                    glow[x,y,z]=("EFFFF0" if x==1 and y<=-8 and z in (32,33)
                                else "B8EFBB" if r>1 else "D9FFD5")
    voxels(k,"鮟鱇鱼｜从头后延伸的阶梯状诱饵软柄",{p:c for p,c in rods.items() if p not in glow})
    lamp=voxels(k,"鮟鱇鱼｜薄荷白诱饵灯（原脸完整）",glow)
    if lamp is not None and getattr(lamp,"data",None):
        lamp["lure_emissive_intent"]=True
        for material in lamp.data.materials:
            material.use_nodes=True
            bsdf=material.node_tree.nodes.get("Principled BSDF")
            if bsdf:
                bsdf.inputs["Base Color"].default_value=material.diffuse_color
                bsdf.inputs["Emission Color"].default_value=material.diffuse_color
                bsdf.inputs["Emission Strength"].default_value=2.0
    for s in (-1,1):
        fin={}
        for z,a,b,y in ((19,4,5,2),(20,4,6,2),(21,4,7,2),(22,4,8,3),
                         (23,4,9,3),(24,5,9,3),(25,6,8,3),(26,7,8,4)):
            for x in range(a,b+1):
                fin[_sym(x,s),y+(max(0,x-6)//2),z]=(mauve if x==b else ink if x==a else flesh)
        _stroke(fin,[(_sym(4,s),2,21),(_sym(6,s),3,22),(_sym(8,s),4,24)],(bark,mauve))
        fin[_sym(7,s),4,25]=flesh
        fin[_sym(8,s),4,26]=flesh
        for i in range(3):
            for z in range(26+i,28+i):
                fin[_sym(4,s),2+i,z]=kelp
        voxels(k,"鮟鱇鱼｜幽紫短鳍和侧鳃 "+str(s),fin)


def guardian(k,voxels):
    deep,reef,jade,mint,ochre,copper,ivory,iris,pupil=(
      "224E52","39756A","59A084","9EC6AA","9E5137","DB8B56","EFE4BC","A73939","3B202A")
    crest={}
    # A freestanding enchanted eye crest at the brow. Z >= 32 leaves both
    # original eyes and mouth in the 8x8 face untouched and unobstructed.
    layers={32:3,33:4,34:5,35:5,36:5,37:5,38:4,39:3,40:2}
    for z,r in layers.items():
        for x in range(-r,r):
            for y in range(-3,0):
                crest[x,y,z]=deep if y==-1 else reef
            if abs(x+.5)>r-1 or z in (32,39,40):
                crest[x,-3,z]=jade if z>=36 else reef
            else:
                crest[x,-4,z]=ochre if z in (33,38) else copper
    for z,r in ((34,2),(35,4),(36,4),(37,4),(38,2)):
        for x in range(-r,r):
            crest[x,-5,z]=ivory
    for z in (35,36,37):
        for x in (-1,0):
            crest[x,-6,z]=iris
    for z in (35,36,37):
        crest[0,-7,z]=pupil
    crest[-1,-7,37]="FFF7DE"
    for x,z in ((-4,37),(3,37),(-3,39),(2,39)):
        crest[x,-4,z]=mint
    voxels(k,"守卫者｜额外独眼冠饰（完整原版脸）",crest)
    side={}
    for s in (-1,1):
        for i,(start,end) in enumerate((
          ((3,0,34),(7,1,38)),((4,2,30),(8,3,32)),((4,3,27),(7,4,27)))):
            route=list(_path((_sym(start[0],s),start[1],start[2]),
                             (_sym(end[0],s),end[1],end[2])))
            for j,(x,y,z) in enumerate(route):
                side[x,y,z]=ochre if j<2 else copper
                if j<3:side[x,y+1,z]=reef
                if j==len(route)-1:side[x,y,z]="F3B474"
            gx,gy,gz=route[0]
            side[gx,gy,gz-1]=reef
    voxels(k,"守卫者｜六根铜绿短刺",side)
    ridge={}
    for z in range(11,25):
        ry=0 if z<13 else 1 if z<16 else 2 if z<21 else 1
        for x in range(-1-ry,1+ry):
            for y in range(2,4+ry):
                ridge[x,y,z]=reef if abs(x+.5)>ry else jade
        if z in (13,16,19,22):
            y=3+ry
            _stroke(ridge,[(0,y,z),(0,y+1,z),(0,y+2,z+1),(0,y+3,z+1)],(ochre,copper,"F3B474"))
    voxels(k,"守卫者｜运动态短背脊",ridge)


BUILD={"mermaid":mermaid,"angler":angler,"guardian":guardian}
