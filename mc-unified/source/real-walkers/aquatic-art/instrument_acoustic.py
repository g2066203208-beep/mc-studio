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


def handpan(k,voxels):
    # Compact hammered glass/bronze instrument, not another drum. Brass rim
    # and recessed sea-glass tone plates contrast against a low dark saucer.
    g={}
    for x in range(-7,7):
        for y in range(-13,0):
            rr=((x+.5)/7)**2+((y+6.5)/6.4)**2
            if rr>1.02:continue
            g[x,y,12]="184954"
            g[x,y,13]="C2A978" if rr>=.67 else "2B6170"
            if rr<.72:g[x,y,14]="478596"
            if rr<.45:g[x,y,15]="6AAAB2"
    for x,y in ((-4,-8),(-2,-10),(1,-10),(4,-8),(4,-5),(1,-3),(-2,-3),(-4,-5)):
        for dx,dy in ((0,0),(-1,0),(1,0),(0,-1),(0,1)):
            a,b=x+dx,y+dy
            if (a,b,14) not in g:continue
            if dx==dy==0:
                g.pop((a,b,15),None);g[a,b,14]="277484"
            else:g[a,b,15]="9BD1CC" if dx<=0 else "64ACA9"
    for x,y in ((0,-7),(-1,-7),(0,-6),(-1,-6)):
        g[x,y,16]="EDD7A0" if x==0 else "CBBC87"
    o=voxels(k,"海玻璃手碟 · 音坑与中央音舌",g)
    o["left_hand_goal"]=(-4,-8,16)
    o["right_hand_goal"]=(4,-8,16)
    return o


BUILD={'harp':harp,'handpan':handpan}
