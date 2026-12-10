"""Pufferfish accessory-only redesign, in one-pixel Minecraft voxels."""

CREAM="FCE5BC"
HONEY="D2A44D"
GOLD="D8951A"
OCHRE="BF841B"
ROOT="B67826"


def gear(k, voxels):
    # Mirrored short pectoral fins: two genuinely projecting fins, not a back
    # panel. Tips angle aft enough to stay clear of the sleeves.
    profile = (
        (20,4,6,2), (19,4,8,2), (18,4,10,2), (17,5,11,3),
        (16,6,11,3), (15,7,10,4), (14,8,9,4),
    )
    for side,label in ((-1,"右"),(1,"左")):
        cells={}
        slim_inset=1 if k.slim else 0
        for row,(z,start,stop,y) in enumerate(profile):
            for j in range(start,stop+1):
                x=j-slim_inset if side>0 else -1-j+slim_inset
                t=j-start
                sweep=y+(j>=9)
                c=ROOT if t==0 else OCHRE if t==1 else HONEY
                if t>=2 and row in (2,4):c=GOLD
                if j==stop and row in (0,2,4,6):c=CREAM
                cells[x,sweep,z]=c
                if j<=start+1 and row in (1,2,3,4):
                    cells[x,sweep+1,z]=OCHRE
                # Bridge the one-pixel backsweep, so the ray can never detach.
                if j==9 and start<9:
                    cells[x,sweep-1,z]=HONEY
        voxels(k,f"河豚｜{label}侧短胸鳍",cells)

    tail={}
    for y,width,rows in ((2,1,range(12,14)),(3,1,range(12,14)),
            (4,1,range(11,15)),(5,2,range(11,15)),(6,2,range(10,16)),
            (7,2,(10,11,14,15))):
        for x in range(-width,width):
            for z in rows:
                c=ROOT if y<=3 else GOLD if y<=5 else HONEY
                if y>=6 and z in (10,15):c=CREAM
                tail[x,y,z]=c
    voxels(k,"河豚｜后腰短尾鳍",tail)

    # Individually rooted spikes, each one or two pixels deep. There is no
    # box, chest plate or sheet between roots. Front, sides and back all read.
    spines={}
    for x,z,length in ((-3,13,1),(2,14,2),(-2,15,2),(3,17,1),(-4,18,2),
                       (2,19,1),(-2,20,1),(3,21,2),(-3,22,1)):
        spines[x,-3,z]=GOLD if length==2 else HONEY
        if length==2:spines[x,-4,z]=CREAM
    for x,z,length in ((2,14,1),(-3,15,2),(3,16,1),(-2,17,1),
                       (1,18,2),(-4,19,1),(3,20,2),(-2,22,2),(2,23,1)):
        spines[x,2,z]=GOLD if length==2 else HONEY
        if length==2:spines[x,3,z]=CREAM
    for s in (-1,1):
        for y,z,length in ((-3,16,1),(2,15,2),(-3,23,2),(2,22,1)):
            spines[4 if s>0 else -5,y,z]=OCHRE if length==2 else HONEY
            if length==2:spines[5 if s>0 else -6,y,z]=CREAM
    voxels(k,"河豚｜分散体刺（前、侧、后）",spines)
