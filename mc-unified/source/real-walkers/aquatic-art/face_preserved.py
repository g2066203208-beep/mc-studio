"""Latest accessory pass: packed original skin with one-pixel hood and fins."""

def squid(k, voxels):
    hood = {}
    # Cross-sections perpendicular to the mantle, brow to low aft point.
    for y, half_width, peak in (
        (-4,4,33),(-3,5,34),(-2,5,35),(-1,5,35),(0,5,35),
        (1,5,35),(2,5,35),(3,5,34),(4,5,34),(5,4,34),
        (6,4,34),(7,3,33),(8,2,33),(9,1,32)):
        for z in range(32 if y<4 else 25 if y<6 else 28 if y<8 else 31, peak+1):
            w=half_width - (1 if z==peak and half_width>=3 else 0)
            for x in range(-w,w):
                if y==4 and z<32 and abs(x+.5)<3.5: continue
                hood[x,y,z] = ("72567F" if z>=34 else "5A416C" if z>=31 else "433452")
        if -3<=y<=4:
            # Open front: entirely outside the 8x8 face, below crown only at sides.
            foot=29 if y==-3 else 28 if y<1 else 26 if y<3 else 25
            for x in (-5,4):
                for z in range(foot,33):
                    hood[x,y,z]="94729C" if z==foot else "644972" if z>=31 else "52405F"
    for side in (-1,1):
        for y,first,last,z in ((-1,5,5,31),(0,5,6,31),(1,5,7,31),
                 (2,5,7,30),(3,5,6,30),(4,5,6,30),(5,4,5,30),(6,4,4,30)):
            for a in range(first,last+1):
                x=a if side>0 else -1-a
                hood[x,y,z]="A483AE" if a==last else "85618F"
                if a==first:
                    hood[x,y,z+1]="72567F"
    voxels(k,"鱿鱼｜后掠开面头罩及侧鳍",hood)


def puffer(k, voxels):
    # Fin roots at the sides and behind the silhouette: no front ornament,
    # back panel, or resting-state spike field.
    for side,label in ((-1,"右"),(1,"左")):
        cells={}
        for z,start,stop in ((20,3,5),(19,3,7),(18,3,9),
                             (17,4,9),(16,5,8),(15,6,7)):
            for a in range(start,stop+1):
                x=a if side>0 else -1-a
                y=2 if a<7 else 3
                cells[x,y,z]=("956029" if a==start else "D09A47" if a<stop else "EAC17A")
                if a==7:cells[x,2,z]="D09A47"
        voxels(k,f"河豚｜{label}侧小鳍",cells)
    tail={}
    for y,z0,z1 in ((2,12,14),(3,12,14),(4,12,14),(5,11,15),(6,11,15)):
        for x in (-1,0):
            for z in range(z0,z1+1):
                if y==6 and z==13:continue
                tail[x,y,z]="A16A33" if y<4 else "EAC17A" if y==6 else "CF9749"
    voxels(k,"河豚｜后腰小尾鳍",tail)
