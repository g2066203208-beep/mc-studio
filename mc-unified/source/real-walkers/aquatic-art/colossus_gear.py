"""Three colossi on the stock face/body, one-pixel unit throughout."""
from charm_gear import _path

def _mirror(a,side): return a if side>0 else -1-a

def _bite_hood(cells, main, shade, trim, eye, big=False):
    # Fully wrapped nape, temples and crown. X roughly +/-4, Y=-4 is the
    # player face: no cube in its 8×8 projected opening. The snout hangs
    # ahead of the brow, never at eye height.
    for y in range(-4,7):
        for z in range(25,34):
            if y<4 and z< (29 if y<=-2 else 27):continue
            for x in range(-6,6):
                edge=abs(x+.5)
                if edge<=4 and y<4 and z<32:continue
                if edge>5 and (z<30 or y in (-4,6)):continue
                if y==6 and (edge>4 or z in (25,33)):continue
                cells.setdefault((x,y,z),trim if (y==-4 and z<32) else shade if z<=28 or y==6 else main)
    for y,r,hi in ((-7,3,33),(-6,4,34),(-5,5,35),(-4,5,35)):
        for x in range(-r,r):
            for z in range(32,hi+1):
                cells[x,y,z]=trim if z==32 and y<=-5 else main
    # Each eye has a dark center and glint. The visible eye pads are
    # mounted around the front corners, outside the original face rectangle.
    for side in (-1,1):
        for a,y,z,c in ((5,-5,32,trim),(5,-5,33,eye),(5,-4,33,eye),
                       (5,-4,34,trim),(5,-3,33,trim),(6,-4,33,eye),(6,-5,34,"F7E8D0")):
            zz=z+1 if big else z
            cells[_mirror(a,side),y,zz]=c


def _back(k,voxels,name,main,shadow,high,profile):
    shape={}
    for z,r,depth in profile:
        for x in range(-r,r):
            dist=abs(x+.5)
            for y in range(2,depth+(0 if dist>=r-1 else 1)):
                if name.startswith("虎鲸") and x in (-1,0) and y==2 and z>=17:continue
                shape[x,y,z]=(shadow if y==2 or dist>=r-1
                    else high if y==depth and (z%4==0 or dist<1.5) else main)
    voxels(k,name,shape)


def _cetacean_tail(put, orca=False):
    taper={}
    navy,back,light,bottom=("171E2D","263346","F1EDEF","8894A8") if orca else ("285064","4E7D8C","94C3CA","82ABBA")
    for y,c,w,lo,hi in ((2,0,3,11,16),(3,0,3,11,16),(4,0,3,10,15),
            (5,0,3,10,15),(6,0,3,9,14),(7,0,2,9,14),(8,0,2,9,13),
            (9,0,2,9,12),(10,0,2,9,12),(11,0,2,9,12),(12,0,2,9,12)):
        for x in range(c-w,c+w):
            for z in range(lo,hi+1):
                taper[x,y,z]=back if z>=hi-1 else (bottom if z==lo else navy)
    span=7 if orca else 10
    for s in (-1,1):
        for a in range(span):
            start=12+(a//3)
            end=15+(a//2) if a>1 else 14
            for y in range(start,end+1):
                for z in range(10+(a//5),12+(a//5)):
                    taper[_mirror(a,s),y,z]=light if y==end and a>1 else back if z>=11 else navy
    put(taper)

def whale(k,voxels):
    fins={}
    for s in (-1,1):
        for a in range(4,13):
            for y in range(1+(a-4)//4,4+(a-4)//2):
                z=21-(a-4)//2
                fins[_mirror(a,s),y,z]="9FC8CF" if y==1+(a-4)//4 else "5F9EAB"
                if a<=9:fins[_mirror(a,s),y,z-1]="3C687B"
    voxels(k,"大鲸｜低垂蓝灰胸鳍",fins)
    hood={}
    for x in range(-5,5):
        for y in range(-2,6):
            for z in range(31,36):
                if (z==31 and y<4) or (z>=34 and (abs(x+.5)>4 or y<0)) or (z==35 and (abs(x+.5)>2 or y<1)):continue
                hood[x,y,z]="457486" if z<34 else "6CA5AE"
    for side in (-1,1):
        for y in range(0,5):
            x=_mirror(4,side)
            hood[x,y,30]="345B71";hood[x,y,29]="82AFBA"
    for x,z in ((-2,36),(-1,36),(0,36),(1,36),(0,37),(0,38),(1,37)):
        hood[x,2,z]="9BD7DE" if z>=37 else "416F82"
    _bite_hood(hood,"4E7D8C","345B71","A9CCD0","142B39")
    voxels(k,"大鲸｜开脸全包鲸头",hood)
    _back(k,voxels,"大鲸｜宽厚整背","457486","345B71","6CA5AE",
          [(z,3 if z<15 or z==24 else 5,4 if z<15 else 6) for z in range(12,25)])
    _cetacean_tail(lambda g:voxels(k,"大鲸｜宽横尾鳍",g))

def octopus(k,voxels):
    base,rose,edge,pale,dark="754968","A3607D","CB8A9C","F3BDA8","553D61"
    cap={}
    for z,half in ((32,5),(33,6),(34,6),(35,5),(36,5),(37,4),(38,3)):
        for x in range(-half,half):
            for y in range(-3+(z>36),5-(z>36)):
                if abs(x+.5)>half-1 and y in (-3,4):continue
                cap[x,y,z]=edge if z>=37 else rose if z>=34 else base
    for side in (-1,1):
        for y in range(0,5):
            for z in range(27,33):
                if y==0 and z<30:continue
                cap[_mirror(4,side),y,z]=dark if z<=28 else base
    _bite_hood(cap,rose,dark,pale,"3D254E",True)
    # Octopus eyes read as a horizontal pupil on each side of the mantle.
    for side in (-1,1):
        for y in (-5,-4,-3):
            cap[_mirror(6,side),y,34]="3D254E"
    voxels(k,"大章鱼｜开脸全包外套膜",cap)
    _back(k,voxels,"大章鱼｜外套膜整背","965872","553D61","CA8D9F",
          [(z,3 if z in (12,24) else 4,4 if z<16 else 5) for z in range(12,25)])
    # Exactly four extra arms, sculpted as individually editable connected volumes.
    for side in (-1,1):
        for hi,route in enumerate((
            ((2,2,21),(5,4,22),(9,5,24),(12,5,23),(13,4,21),(12,3,20)),
            ((2,2,16),(5,5,15),(8,7,12),(11,8,11),(13,7,12),(14,6,14)),
        )):
            arm={}
            for i,(a,b) in enumerate(zip(route,route[1:])):
                A=(_mirror(a[0],side),a[1],a[2]);B=(_mirror(b[0],side),b[1],b[2])
                for x,y,z in _path(A,B):
                    arm[x,y,z]=edge if i>=3 else rose
                    if i<=2:arm[x,y,z-1]=base
                    if i<=1:arm[x,y+1,z]=dark
                    if (abs(x)+y+z)%3==0:arm[x,y-1,z]=pale
            voxels(k,f"大章鱼｜{'左' if side>0 else '右'}{'上' if hi==0 else '下'}触腕",arm)

def orca(k,voxels):
    ink,slate,white,soft="191F2D","384455","F1EDEF","CED8DD"
    dorsal={}
    for y,lo,hi in ((2,17,25),(3,18,27),(4,19,30),(5,20,34),(6,22,38),(7,24,38),(8,27,35),(9,30,33)):
        for z in range(lo,hi+1):
            for x in (-1,0):
                dorsal[x,y,z]=slate if z==hi else ink
    voxels(k,"虎鲸｜高耸黑色背鳍",dorsal)
    contrast={}
    for side in (-1,1):
        for a in range(4,10):
            for y in range(0,4):
                z=21-(a-4)//2
                contrast[_mirror(a,side),y,z]=ink if y>=2 else slate
                if a<=7:contrast[_mirror(a,side),y,z-1]=soft if y<=1 else ink
        for y in range(-3,5):
            for z in range(29,34):
                if y==-3 and z==29:continue
                x=_mirror(4,side)
                contrast[x,y,z]=white if -1<=y<=2 and 30<=z<=31 else ink
        for a in range(0,4):
            for y in range(0,5):
                contrast[_mirror(a,side),y,32]=ink
                if y>=2:contrast[_mirror(a,side),y,33]=slate
    _bite_hood(contrast,ink,slate,white,"202433")
    # The white marks are behind (not instead of) the little dark eyes.
    # Paint the outermost shell voxels so the attached cheeks cannot hide them.
    for side in (-1,1):
        x=_mirror(5,side)
        for y,lo,hi in ((-3,32,32),(-2,31,33),(-1,31,34),(0,31,34),
                        (1,31,34),(2,32,34),(3,32,34),(4,33,33)):
            for z in range(lo,hi+1):
                contrast[x,y,z]=soft if z==lo and y!=-3 else white

    voxels(k,"虎鲸｜开脸全包黑白头罩",contrast)
    _back(k,voxels,"虎鲸｜连背黑白护层",ink,"2C374B","677483",
          [(z,3 if z<14 or z==24 else 4,3 if z>=17 else 4) for z in range(12,25)])
    _cetacean_tail(lambda g:voxels(k,"虎鲸｜黑白双叶横尾",g),True)
