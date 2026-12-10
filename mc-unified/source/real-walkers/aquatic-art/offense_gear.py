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
        for a,y,z,c in ((3,-3,34,"387D71"),(3,-3,35,"4B9A89"),(4,-3,35,"4B9A89"),
                        (2,-2,35,"81B58B"),(2,-3,35,"A4C294"),(1,-4,35,"DFC97F")):
            shell[x(a),y,z]=c
        # Blocky stalk eyes. The 3×3 gold rim surrounds a dark blue-green pupil.
        for a in range(3,6):
            for z in range(35,38):
                if a==5 and z==37:continue
                shell[x(a),-4,z]="C08255" if z==35 else "D8AB69"
                shell[x(a),-5,z]="F3D392" if (a==3 or z==37) else "D6A66A"
        shell[x(4),-6,36]="273344"
        shell[x(4),-6,37]="537883"
        shell[x(3),-6,37]="F5EACC"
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
        for z,across,front,back in [(11,(6,8),-3,1),(12,(5,9),-4,1),(13,(5,9),-4,2),(14,(5,8),-3,2),(15,(6,8),-2,1)]:
            for a in range(across[0],across[1]+1):
                for y in range(front,back+1):
                    x=a if s>0 else -1-a
                    fist[x,y,z]=("E9AA60" if z==13 else "C77851") if y<=-3 else "4A8E79" if a==across[1] else "325E61"
        voxels(k,"螳螂虾｜"+side+"短锤",fist)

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
    tail={}
    for y,c,w,lo,hi in [(2,0,2,12,15),(3,0,2,12,15),(4,-1,2,11,14),(5,-2,2,10,13),
        (6,-3,1,10,12),(7,-4,1,9,11),(8,-5,1,9,11),(9,-6,1,8,10),(10,-6,1,8,10),
        (11,-5,1,8,9),(12,-4,1,8,9),(13,-3,1,9,10),(14,-2,1,9,9)]:
        for x in range(c-w,c+w):
            for z in range(lo,hi+1):
                tail[x,y,z]="DFC778" if z==hi else "51476D" if z>lo else "756392"
    voxels(k,"电鳗｜长弯尾和金色电纹",tail)
    fins={}
    for s in (-1,1):
        for x,y,z,c in ((4,-1,29,"8677A6"),(4,0,29,"736895"),(4,0,30,"DBCA80"),
                        (5,1,30,"AC91BD"),(5,1,31,"EED48A"),(6,2,31,"766995"),(6,2,32,"E4C987")):
            fins[x if s>0 else -1-x,y,z]=c
    voxels(k,"电鳗｜两侧细长电鳍",fins)
