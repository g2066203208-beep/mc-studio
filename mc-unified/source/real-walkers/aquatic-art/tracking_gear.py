"""Tier II accessories, built from the same unit grid as the stock skin."""

def back_fin(put, profile, palette):
    cells={}
    for y,low,high in profile:
        for z in range(low,high+1):
            for x in (-1,0):
                cells[x,y,z]=palette[int(z==high)]
    put(cells)

def dolphin(k, voxels):
    def put(cells): voxels(k,"海豚｜流线背鳍",cells)
    back_fin(put,[(2,16,22),(3,17,23),(4,18,24),(5,19,24),(6,21,24),(7,23,23)],("478DA5","7BD2D5"))
    fluke={}
    for y,half,lo,hi in [(2,1,13,15),(3,1,13,15),(4,1,12,14),(5,1,12,14),(6,2,12,13),(7,5,12,12),(8,4,12,12),(9,2,12,12)]:
        for x in range(-half,half):
            for z in range(lo,hi+1):
                fluke[x,y,z]="94DCDD" if abs(x+.5)>=3 else "61AEC2" if z==hi else "417F9C"
    voxels(k,"海豚｜弧形横尾",fluke)
    ear={}
    for sign in (-1,1):
        for y,z,c in ((-1,30,"94DCDD"),(0,30,"61AEC2"),(1,30,"61AEC2"),
                      (0,31,"94DCDD"),(1,31,"61AEC2"),(2,30,"417F9C")):
            ear[4 if sign>0 else -5,y,z]=c
    voxels(k,"海豚｜两侧声呐小鳍",ear)

def shark(k, voxels):
    def put(cells): voxels(k,"鲨鱼｜深蓝背鳍",cells)
    back_fin(put,[(2,17,21),(3,18,23),(4,19,25),(5,20,26),(6,21,27),(7,24,27)],("3C596E","617D93"))
    tail={}
    for y,cx,w,lo,hi in [(2,0,2,12,16),(3,0,2,12,16),(4,0,2,12,16),(5,0,2,11,15),(6,0,2,11,15),(7,1,2,11,15),(8,1,2,11,15),(9,1,2,11,14),(10,2,2,11,14),(11,2,2,11,14),(12,2,1,11,15),(13,3,1,10,16),(14,3,1,9,17),(15,3,1,8,19),(16,4,1,8,21),(17,4,1,8,12),(17,4,1,15,22),(18,4,1,18,23),(19,4,1,21,23)]:
        for x in range(cx-w,cx+w):
            for z in range(lo,hi+1):
                tail[x,y,z]="BBCBD3" if z==lo and y<=13 else "6C8DA1" if z==hi else "43657B"
    voxels(k,"鲨鱼｜独立后腰大尾（保留双腿）",tail)

def crocodile(k, voxels):
    scutes={}
    for y,cx,w,lo,hi in [(2,0,3,12,16),(3,0,3,12,16),(4,0,3,11,15),(5,0,3,11,14),(6,-1,2,10,13),(7,-1,2,10,13),(8,-2,2,9,12),(9,-2,2,9,11),(10,-3,2,8,10),(11,-3,1,8,9),(12,-4,1,8,9),(13,-4,1,8,8)]:
        for x in range(cx-w,cx+w):
            for z in range(lo,hi+1):
                scutes[x,y,z]="BCA265" if z==lo else "77995E" if z==hi else "4D744D"
        if y in (3,5,7,9):
            for x in (cx-1,cx):
                scutes[x,y,hi+1]="95AA63"
    for z in (17,19,21,23):
        for x in (-2,1):
            scutes[x,2,z]="5B8150"
            scutes[x,3,z]="91A66B"
    voxels(k,"鳄鱼｜阶梯背鳞和圆尾",scutes)
    crest={}
    for sign in (-1,1):
        for x,y,z,c in ((2,-3,32,"98AE61"),(3,-3,32,"77995E"),(2,-2,32,"77995E"),
                        (3,-2,32,"94AA60"),(3,-1,32,"587B50"),(4,-2,32,"587B50")):
            crest[x if sign>0 else -1-x,y,z]=c
    voxels(k,"鳄鱼｜短眉脊（保留原脸）",crest)
