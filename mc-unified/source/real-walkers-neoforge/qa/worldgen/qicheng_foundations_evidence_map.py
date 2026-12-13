"""Draw a north-up construction readback from the native closed save + checked edits."""
from pathlib import Path
import json,sys
from PIL import Image,ImageDraw,ImageFont
from qicheng_closed_city_outline import inside
from qicheng_city_foundations import RING,X0,Z0,WIDTH,DEPTH
import qicheng_west_contour as terrain
region,audit,report,output=map(Path,sys.argv[1:])
verified=json.loads(report.read_text())
assert verified['wrong_verified_surface_count']==0 and verified['missing_log_rows']==0
terrain.X0,terrain.X1,terrain.Z0,terrain.Z1=X0,X0+WIDTH-1,Z0,Z0+DEPTH-1
tops={};native,wets,sampled,st=terrain.scan(region,tops)
v={}
for line in audit.read_text().splitlines():
    x,z,h,y,outcome,n=line.split()
    if outcome=='verified':v[int(x),int(z)]=int(y)-int(h)
assert len(v)==verified['outcomes']['verified']
pixmap=Image.new('RGB',(WIDTH,DEPTH),'#142524')
pixels=pixmap.load()
for (x,z),(y,b) in tops.items():
    if not inside((x+.5,z+.5),RING):continue
    grade=v.get((x,z))
    shade=min(100,max(0,(native.get((x,z),88)-75)*3))
    if (x,z) in wets: c=(42,104,139)
    elif b=='minecraft:stone_bricks':c=(128,141,144)
    elif b and ('_leaves'in b or '_log'in b):c=(35,79,59)
    elif grade is not None and grade<0:c=(216,144,90)
    elif grade is not None:c=(117,193,159)
    else:c=(44+shade//3,70+shade//3,59+shade//5)
    pixels[x-X0,z-Z0]=c
im=Image.new('RGB',(1180,1110),'#142524')
scale=3
im.paste(pixmap.resize((WIDTH*scale,DEPTH*scale),Image.Resampling.NEAREST),(62,155))
D=ImageDraw.Draw(im)
def xy(x,z):return 62+(x-X0)*scale,155+(z-Z0)*scale
def text(x,y,s,n,c='#eaece0',bold=False):
    face='Bold' if bold else 'Regular'; font=ImageFont.truetype(f'/usr/share/fonts/opentype/noto/NotoSansCJK-{face}.ttc',n)
    D.text((x,y),s,fill=c,font=font)
D.line([xy(x,z) for x,z in RING],width=4,fill='#dde2d5')
text(62,39,'启程城 · 城内土方实测',46,bold=True)
text(64,106,f"同一存档   /   整城勘测 357 区块   /   已落盘 {len(v):,} 格",26,'#bbcdc3')
text(65,206,'北 ↑',25,'#bbcdc3',True)
for x,label,color in [(64,'挖方','#d8905a'),(242,'填方','#75c19f'),(420,'原有水面','#2a688b'),(680,'原地形 / 已有建筑','#486250')]:
    D.rounded_rectangle((x,1006,x+30,1036),radius=4,fill=color)
    text(x+43,1002,label,27)
text(64,1055,'记录已实测改动，不把保留地貌算作新施工。',23,'#bbcdc3')
im.save(output,optimize=True)
