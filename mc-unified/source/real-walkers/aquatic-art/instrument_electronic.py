"""Aquatic performance models; each coordinate is one Minecraft skin pixel.

BUILD functions return the principal mesh and leave editable controls as named
meshes. In front of the player is negative Y. Nothing here is runtime/audio.
"""


def _block(v,xs,ys,zs,c):
    for x in xs:
        for y in ys:
            for z in zs:
                v[x,y,z]=c


def grand(k,voxels):
    """Standing shell grand with open hinged lid, 24 keys and three pedals."""
    ink, rim, jade, bright, mother, pearl, brown, bronze = (
        "172D44","2F6577","3B7885","80BFB6","D4DCBC","F1E6CB","835C61","D3A470")
    body={}; board={}; keys={}; pedal={}; lid={}
    # A true grand footprint: wide at keyboard, then a curved asymmetric bass
    # outline. Floor-contacting legs remain part of the summoned entity mesh.
    outline={}
    for y in range(-39,-9):
        b=-10-y
        lo=-16 if b<=14 else -16+(b-14)//3
        hi=15 if b<=6 else 15-(b-6)*2//3
        if b>=23:
            lo+=(b-23)//2
            hi-=(b-23)//2
        if lo<=hi: outline[y]=(lo,hi)
    for y,(lo,hi) in outline.items():
        for x in range(lo,hi+1):
            on_edge=x in (lo,hi) or y in (-39,-10) or any(
                not (outline.get(y+dy,(99,-99))[0]<=x<=outline.get(y+dy,(99,-99))[1])
                for dy in (-1,1))
            for z in range(13,18 if on_edge else 15):
                body[x,y,z]=ink if z in (13,15) else rim if z<17 else mother
            if not on_edge:
                board[x,y,15]=bronze if (x+2*y)%11 in (0,1) else "AA815D"
    _block(body,range(-16,16),range(-10,-5),range(13,15),ink)
    # Keyboard cheek blocks capped in mother-of-pearl.
    for x in (-16,-15,14,15):
        _block(body,(x,),range(-10,-5),range(15,17),rim)
        for y in (-6,-7,-8,-9):body[x,y,17]=mother
    for i,x in enumerate(range(-12,12)):
        white=pearl if i%2==0 else "E6D7BB"
        for y in range(-10,-5):keys[x,y,15]=white if y>-10 else mother
        if i%7 in (0,1,3,4,5):
            for y in (-10,-9,-8):keys[x,y,16]=ink if y<-8 else "29384A"
    # Boundary bass/treble cheeks and the scalloped fallboard.
    for x in range(-14,14):
        keys[x,-11,16]=jade
        keys[x,-12,16]=mother if x%5 in (1,2) else rim
    for a,y in ((-13,-9),(12,-9),(-8,-35)):
        for z in range(14):
            drift=(13-z)//7
            x=a+(-drift if a>0 else drift)
            _block(body,range(x,x+2),range(y,y+2),(z,),rim if z in (1,11) else ink)
            if z in (0,1):
                _block(body,range(x-1,x+3),range(y-1,y+2),(z,),bronze if z==1 else ink)
        for x in range(a,a+2):body[x,y-1,11]=bright
    for z in range(2,14):
        for x in (-2,2):
            pedal[x,-11,z]=rim
        if z in (2,11):_block(pedal,range(-2,3),range(-11,-9),(z,),ink)
    for x in (-2,0,2):
        _block(pedal,(x,),range(-11,-5),(1,),bronze)
        pedal[x,-6,2]=mother
        pedal[x,-10,2]=brown
    # Internal converging strings, and spare top panel built on a hinge, not a
    # flat slab. Visible underside is muted oyster pink, top is lacquered blue.
    for j in range(15):
        x0=j-10
        for y in range(-35+(j//4),-13):
            x=x0+(y+14)*(j-7)//68
            if (x,y,15) in board:
                board[x,y,16]="ECC494" if j%3==0 else "AF926F"
    for x in range(-14,15):
        for y in range(-36,-13):
            lo,hi=outline[y]
            if not lo<=x<=hi or y>-17-(x+14)//5:continue
            z=18+(x+14)//2
            lid[x,y,z]=rim if x in (lo,hi) or y==-36 else jade
            lid[x,y,z-1]="AA8290"
            if (x+1,y,z+1) not in lid and x>4 and y in (-32,-31,-30):
                lid[x,y,z+1]=mother if abs(x-10)<=2 else bright
            if x==lo or y==-36:lid[x,y,z+1]=mother
    for z in range(16,29):
        lid[9,-22,z]=bronze if z>=26 else brown
    o=voxels(k,"召唤珠母三角钢琴 · 漆蓝琴身与琴脚",body)
    o["summoned_entity_preview"]=True
    o["not_a_block"]=True
    o["summon_model_anchor"]=(0,-24,0)
    o["left_hand_goal"]=(-5,-8,18)
    o["right_hand_goal"]=(5,-8,18)
    o["key_count_preview"]=24
    for name,g in (
        ("珠母三角钢琴 · 键盘",keys),("珠母三角钢琴 · 三连踏瓣",pedal),
        ("珠母三角钢琴 · 琴弦音板",board),("珠母三角钢琴 · 开盖与撑杆",lid)):
        p=voxels(k,name,g)
        p["summoned_entity_preview"]=True
        p["not_a_block"]=True
    return o


def sampler(k,voxels):
    """Four-by-four portable sea glass trigger pad, separate from any keyboard."""
    frame, side, ice, inlay, copper = "203852","306269","9CCBC1","DCE0C6","D49C75"
    case={}; pads={}; led={}; strap={}
    for z,w in ((12,4),(13,5),(14,6)):
        for y in range(-14,-6):
            for x in range(-w,w+1):
                if abs(x)==w and y in (-14,-7):continue
                case[x,y,z]=(inlay if z==14 else copper) if abs(x)==w else (
                   side if (y in (-14,-7) or z==14) else frame)
    # One-pixel separator between pads and carefully separated controls at the
    # top edge. A cyan active pad reads clearly even against the coral options.
    tones=("73AEA8","62A6B1","708EB8","9D81AE","C78C9D","E3A59B")
    for row in range(4):
        for col in range(4):
            x=-5+3*col;y=-14+2*row
            c=tones[(row+col)%len(tones)]
            _block(pads,range(x,x+2),(y,),range(15,16),c)
            if (row,col)==(2,1):
                _block(pads,range(x,x+2),(y,),range(15,17),"AAE9D2")
    for x in (-4,-2,0,2,4):
        case[x,-7,15]=inlay if x<0 else ice
    for x,c in ((-5,copper),(-3,"86CACE"),(-1,"99B5D2"),(1,"D997A0"),(3,"E2C0A2"),(5,ice)):
        led[x,-14,14]=c
    # Strand goes up either side of the torso, not across the face.
    for s in (-1,1):
        for i,(y,z) in enumerate(((-9,13),(-8,15),(-7,17),(-6,19),(-5,21),(-4,22),(-3,23),(-2,23),(1,23),(2,23))):
            strap[s*(5 if i<4 else 4),y,z]=inlay if i in (0,3,6) else side
    o=voxels(k,"便携海玻璃采样台 · 贝壳边框",case)
    o["pad_grid"]=(4,4)
    o["left_hand_goal"]=(-4,-11,17)
    o["right_hand_goal"]=(3,-11,17)
    voxels(k,"便携采样台 · 十六块触发垫",pads)
    voxels(k,"便携采样台 · 独立色谱灯",led)
    voxels(k,"便携采样台 · 珠母肩带",strap)
    return o


def theremin(k,voxels):
    """Theremin with distinct rod and horizontal loop antennae."""
    navy, dark, teal, pale, bright, coral = (
        "293650","1E2A3C","4C737A","E8D6B3","94D0C8","D99B9C")
    g={}; pitch={}; volume={}; glow={}
    for z,w in ((12,8),(13,9),(14,9),(15,8)):
        for y in range(-13,-7):
            for x in range(-w,w+1):
                edge=abs(x)==w or y in (-13,-8)
                if abs(x)==w and y in (-13,-8):continue
                g[x,y,z]=pale if edge and z==15 else teal if z>=14 else dark
    # Split stand with bevelled feet (unlike the hand-held sampler).
    for x in (-5,4):
        for z in range(12):
            xx=x+(0 if z>4 else (1 if x>0 else -1))
            _block(g,(xx,),range(-11,-9),(z,),navy if z not in (0,10) else pale)
            if z<=1: _block(g,range(xx-1,xx+2),range(-12,-8),(z,),dark)
    for x in range(-5,6):
        g[x,-10,7]=navy
        g[x,-13,15]=pale if x in (-5,5) else bright if x%2 else coral
    # The pitch antenna is one tall upright rod, with porcelain mount and bead.
    _block(pitch,range(8,11),range(-10,-8),range(15,17),navy)
    for z in range(17,26):
        pitch[9,-9,z]=pale if z>17 else bright
    pitch[9,-10,25]=pale
    pitch[9,-9,26]=bright
    # Volume antenna is a horizontal rectangular-coil loop with clipped corners.
    # Open interior is crucial to recognize the two antennas at a glance.
    loop=[(-9,-9),(-10,-9),(-11,-9),(-12,-9),(-13,-9),(-14,-9),(-14,-10),
          (-15,-10),(-15,-11),(-15,-12),(-15,-13),(-14,-13),(-14,-14),(-13,-14),
          (-12,-14),(-11,-14),(-10,-14),(-9,-14),(-9,-13),(-9,-12),(-9,-11)]
    for i,(x,y) in enumerate(loop):volume[x,y,17]=pale if i%5 else bright
    _block(volume,range(-10,-8),range(-11,-8),range(15,18),navy)
    for x in range(-3,4):
        glow[x,-14,14]=bright if x in (-3,-2,0,2,3) else coral
    o=voxels(k,"海螺特雷门琴 · 控制箱和琴架",g)
    o["pose_requires_no_contact"]=True
    o["pitch_hover_goal"]=(6,-10,23)
    o["volume_hover_goal"]=(-10,-11,21)
    voxels(k,"特雷门琴 · 竖直音高杆",pitch)
    voxels(k,"特雷门琴 · 水平音量环",volume)
    voxels(k,"特雷门琴 · 琴箱潮纹指示灯",glow)
    return o


BUILD={"grand":grand,"sampler":sampler,"theremin":theremin}
