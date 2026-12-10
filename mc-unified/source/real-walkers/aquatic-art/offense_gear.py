"""Tier 3 modeled only as unit-voxel accessories; stock faces remain unoccluded."""

def hood(top, mid, edge, rear, tall=True):
    v={}
    for y in range(-4,6):
        for x in range(-5,5):
            if abs(x+.5)>4 and y in (-4,5):continue
            v[x,y,32]=edge if y==-4 else mid
            if abs(x+.5)<=3.5 and -3<=y<=5:
                v[x,y,33]=top
            if tall and abs(x+.5)<=2.5 and -1<=y<=4:
                v[x,y,34]=top
    for y in range(-4,6):
        for x in (-5,4):
            for z in range(27 if y<0 else 25,33):
                v[x,y,z]=edge if z in (27 if y<0 else 25,32) else mid
    for y in (4,5):
        for x in range(-4,4):
            for z in range(25+(y==5),33):
                v[x,y,z]=rear if z not in (27,30) else mid
    return v

def mantis_shrimp(k,voxels):
    shell=hood("52967A","326F67","7AB8A0","254E59")
    for side in (-1,1):
        x=lambda n:n if side>0 else -1-n
        for a,y,z,c in ((2,-2,34,"5B9D84"),(3,-3,34,"387D71"),(3,-3,35,"4B9A89"),
                        (4,-3,35,"4B9A89"),(4,-4,35,"77AB8B"),(4,-4,36,"5A9A83"),
                        (5,-4,36,"66A78A"),(5,-5,36,"81B58B"),(5,-5,37,"81B58B"),
                        (6,-5,37,"A4C294"),(6,-6,37,"A4C294")):
            shell[x(a),y,z]=c
        for a in range(5,8):
            for z in range(37,40):
                if a==7 and z==39:continue
                shell[x(a),-6,z]="C08255" if z==37 else "D8AB69"
                shell[x(a),-7,z]="F3D392" if a==5 or z==39 else "D6A66A"
        shell[x(6),-8,38]="273344"
        shell[x(6),-8,39]="537883"
        shell[x(5),-8,39]="F5EACC"
    voxels(k,"螳螂虾｜翡翠全头罩与双凸眼",shell)
    tail={}
    for y,half,lo,hi in ((2,2,12,15),(3,2,12,15),(4,2,11,14),
        (5,2,11,13),(6,2,10,13),(7,2,10,12),(8,3,10,11),
        (9,4,10,11),(10,4,10,10),(11,3,10,10)):
        for x in range(-half,half):
            for z in range(lo,hi+1):
                if y>=10 and abs(x+.5)<1:continue
                tail[x,y,z]="D3BD79" if y>=9 and abs(x+.5)>=2 else "66A488" if y%2==0 and z==hi else "366F65"
    voxels(k,"螳螂虾｜分节扇尾",tail)
    for s,side in ((-1,"右"),(1,"左")):
        fist={}
        shift=-1 if k.slim else 0
        # Stand-off segmented plates follow shoulder → elbow → wrist → club.
        for z,lo,hi,f,b in [(21,7,8,0,2),(20,7,9,0,2),(19,7,9,0,2),
                            (18,7,8,-1,2),(17,7,8,-1,2),(16,7,9,-2,1),
                            (15,7,9,-2,1),(14,6,9,-3,1),(13,6,9,-4,1),
                            (12,6,9,-5,0),(11,6,9,-5,-1),(10,7,8,-4,-2)]:
            for a in range(lo,hi+1):
                for y in range(f,b+1):
                    if a==lo and 15<=z<=21 and y==-1 and z%2:continue
                    x=a+shift if s>0 else -1-(a+shift)
                    fist[x,y,z]=("F4BF75" if z>=12 else "B46D51") if y<=-4 else (
                        "87B99B" if a==hi and z in (20,18,16,14) else
                        "539782" if a==hi else "315F60")
        voxels(k,"螳螂虾｜"+side+"前臂节甲与锤肢",fist)

def pistol_shrimp(k,voxels):
    shell=hood("BC7263","925356","D99580","704154",False)
    for s in (-1,1):
        for n,y,z,c in ((2,-4,34,"DCAA85"),(2,-5,34,"E2B192"),
                        (3,-5,35,"C98D73"),(4,-6,35,"CA8B7C"),(5,-7,36,"E3AA86")):
            shell[n if s>0 else -1-n,y,z]=c
    voxels(k,"枪虾｜珊瑚色全头罩与长触角",shell)
    claw={}
    for z,lo,hi,f,b in [(10,7,10,-4,-1),(11,6,11,-5,0),(12,5,11,-5,1),
                         (13,5,10,-5,1),(14,5,9,-4,2),(15,6,8,-2,2)]:
        for x in range(lo,hi+1):
            for y in range(f,b+1):
                if z in (11,12) and x>=9 and y<=-3:continue
                claw[x,y,z]="EDB18C" if (x>=9 or z==13) and y<=-2 else "C67D68" if y<0 else "8F4B53"
    voxels(k,"枪虾｜单侧大响钳",claw)
    small={(-1-x,y,z):("D99074" if y<0 else "92535C") for x in range(6,8) for y in range(-3,1) for z in range(12,15) if not(x==7 and y==-3 and z==13)}
    voxels(k,"枪虾｜小钳",small)

def eel(k,voxels):
    spine={}
    # Smooth collar sweep framing the player head, without changing the face.
    for y in range(-2,5):
        for x in (-5,4):
            for z in range(27+(y<0),31):
                if y==-2 and z!=29:continue
                spine[x,y,z]="BFA75B" if z==28 else "254C50" if z==30 else "3D6C64"
    for x in range(-4,4):
        for y in (4,5):
            for z in range(25,30):
                if y==5 and abs(x+.5)>2.5:continue
                spine[x,y,z]="264B4D" if z>26 else "56796A"
    voxels(k,"电鳗｜橄榄色头鳃（露原脸）",spine)
    body={}
    # One continuous dark back taper and a long S-shaped tail with amber fin edge.
    for z in range(14,25):
        w=1 if z>=23 else 2 if z>=20 else 3
        for x in range(-w,w):
            for y in range(2,5 if 15<=z<=21 else 4):
                body[x,y,z]="3D6C64" if y>=3 else "254C50"
    for y,c,w,lo,hi in [(3,0,3,12,16),(4,0,3,12,16),(5,-1,3,11,15),(6,-2,2,11,15),
       (7,-3,2,10,14),(8,-4,2,10,14),(9,-6,2,10,14),(10,-8,2,10,13),(11,-9,2,10,13),
       (12,-10,2,10,13),(13,-11,2,10,12),(14,-11,2,11,13),(15,-11,2,11,13),
       (16,-10,2,11,14),(17,-10,1,12,14),(18,-9,1,12,15),(19,-8,1,13,15),
       (20,-7,1,14,15),(21,-6,1,14,16),(22,-5,1,15,16),(23,-4,1,15,15)]:
        for x in range(c-w,c+w):
            for z in range(lo,hi+1):
                body[x,y,z]="356963" if z>=hi-1 else "213B47"
            if abs(x+.5-c)<=1 or y>=8:
                body[x,y,lo-1]="F4D78C" if y%4 in (1,2) else "CCA674"
    voxels(k,"电鳗｜贯通鱼背与长弯尾",body)
    stripes={}
    for s in (-1,1):
        for x,y,z,c in ((4,0,21,"3D6C64"),(4,0,20,"BD9D62"),
                        (4,0,19,"ECD28D"),(4,1,18,"679885"),(4,1,17,"345D56"),
                        (4,2,16,"345D56"),(4,-1,19,"D9B876")):
            stripes[x if s>0 else -1-x,y,z]=c
    voxels(k,"电鳗｜侧身金线",stripes)
