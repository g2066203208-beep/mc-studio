"""Original acoustic accessories. +Y rear; each occupied cell is one Minecraft pixel."""

def harp(k, voxels):
    c={}
    dark='534B37'
    walnut='86724B'
    honey='BB9451'
    brass='E9C273'
    pearl='EAE5CB'
    jade='5EA8A1'

    # A wooden resonator steps upward on the left; the opposite pillar is
    # curved, leaving an open, readable silhouette behind the golden strings.
    for x in range(-7,7):
        bottom=8+(x<-5)+(x>4)
        for z in range(bottom,11):
            for y in (-7,-6,-5):
                c[x,y,z]=dark if y==-5 or z==bottom else walnut if y==-6 else honey
        if -5<=x<=4:
            c[x,-7,11]=honey

    left=[(-6,10),(-6,11),(-6,12),(-6,13),(-6,14),(-6,15),(-6,16),
          (-5,16),(-5,17),(-5,18),(-5,19),(-4,19),(-4,20),(-4,21),
          (-3,21),(-3,22),(-2,22),(-2,23),(-1,23)]
    upper=[(-3,22),(-2,23),(-1,23),(0,23),(0,24),(1,24),(2,24),
           (3,24),(3,23),(4,23),(4,22),(5,22),(5,21),(6,21),(6,20),(6,19)]
    right=[(6,z) for z in range(10,20)]+[(5,10),(5,11),(5,12),(5,13)]
    for x,z in [*left,*upper,*right]:
        c[x,-6,z]=walnut
        c[x,-7,z]=honey
        c[x,-5,z]=dark
    for x,z in ((-6,12),(-6,15),(-5,18),(-4,20),(-2,22),(0,23),(2,24),
                (4,22),(6,19),(6,16),(6,13),(-4,9),(-2,9),(0,9),(2,9),(4,9)):
        c[x,-7,z]=brass

    # Seven separate strings, set behind the carved front edge, not a slab.
    for i,(x,top) in enumerate(((-4,19),(-3,21),(-1,23),(0,23),(2,24),(3,24),(5,21))):
        for z in range(11,top):
            c[x,-6,z]=pearl if i%2==0 else brass
        c[x,-7,top-1]=jade
    for x in (-6,5):
        c[x,-8,10]=jade
        c[x,-8,11]=brass
    return voxels(k,'乐器｜潮汐竖琴',c)


def handpan(k, voxels):
    c={}
    deep='264047'
    copper='527776'
    edge='477478'
    dark='305156'
    skin='628A83'
    lit='85AAA0'
    center='C4AD76'
    gleam='A4C3AD'
    # Rounded stamped metal, played horizontally. The front edge is lowered
    # in pixel steps, so the seven tone dishes read at the normal player angle.
    top={}
    for x in range(-7,7):
        for y in range(-12,-2):
            u=(x+.5)/7
            v=(y+7.5)/5
            r=u*u+v*v
            if r>1: continue
            z=14+(y>=-9)+(y>=-6)+(r<.56)+(r<.19)
            top[x,y]=z
            base=11+(y>=-7)+(r>.61)
            for h in range(base,z+1):
                outside=r>.73
                c[x,y,h]=(edge if outside else skin) if h==z else (
                    lit if h==base+1 and outside else deep if h==base else copper)
    dish_centers=((-4,-10),(0,-10),(3,-9),(4,-7),(2,-5),(-2,-5),(-5,-7))
    for i,(x,y) in enumerate(dish_centers):
        for dx,dy in ((0,0),(-1,0),(1,0),(0,-1),(0,1)):
            a,b=x+dx,y+dy
            if (a,b) not in top:continue
            z=top[a,b]
            if dx==dy==0:
                # A lower central dimple, surrounded by the individual ring.
                del c[a,b,z]
                c[a,b,z-1]=center if i%2==0 else copper
            else:
                c[a,b,z]=lit if (dx==-1 or dy==1) else dark
    # The central raised ding is distinct from the stamped peripheral dishes.
    for a,b in ((0,-7),(-1,-7),(1,-7),(0,-6),(0,-8)):
        z=top[a,b]
        c[a,b,z]=copper
        c[a,b,z+1]=center if a==0 and b==-7 else gleam
    return voxels(k,'乐器｜铜绿手碟',c)


BUILD={'harp':harp,'handpan':handpan}
