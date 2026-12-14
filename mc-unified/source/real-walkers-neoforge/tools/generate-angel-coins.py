#!/usr/bin/env python3
"""Project each exact Godone rank halo into the same square coin model."""
import json, os, re, shutil, subprocess, tempfile
from pathlib import Path
from PIL import Image, ImageDraw

root=Path(__file__).resolve().parent.parent
res=root/'src/main/resources/assets/realwalkers'
source=(root/'src/main/java/dev/realwalkers/AngelRankHalo.java').read_text()
start=source.index('   private static AngelRankHalo.Kit[] make()')
end=source.index('   private static void mesh(',start)
pure=source[start:end].replace('AngelRankHalo','HaloExtract')
norm=re.search(r'private static final int\[\]\[\] NORMAL = .*?;',source).group()
java='''import java.util.*;
import java.util.Map.Entry;
@SuppressWarnings({"unchecked","rawtypes"})
class HaloExtract {
'''+norm+pure+'''
record Cell(int x,int y,int z){}
record Face(Cell p,int side,int color){}
record Kit(List<Face> main,List<Face> orbit){}
public static void main(String[] args){
  var kits=make();
  for(int i=1;i<=6;i++){
     for(Face f:kits[i].main)if(f.side==0)System.out.println(i+" A "+f.p.x+" "+f.p.z);
     for(Face f:kits[i].orbit)if(f.side==0)System.out.println(i+" B "+f.p.x+" "+f.p.z);
     if(i==6)for(Face f:star())if(f.side==0)System.out.println(i+" S "+f.p.x+" "+f.p.z);
  }
}
}
'''
java_bin=Path(os.environ["JAVA_HOME"])/'bin/java' if os.environ.get("JAVA_HOME") else shutil.which('java')
with tempfile.TemporaryDirectory() as td:
    src=Path(td)/'HaloExtract.java';src.write_text(java)
    lines=subprocess.check_output([str(java_bin),str(src)],text=True).splitlines()
masks=[{} for _ in range(6)]
for line in lines:
    i,layer,x,z=line.split()
    masks[int(i)-1][(int(x),int(z))]=layer
assert [len(m) for m in masks]==[36,48,41,48,100,127], [len(m) for m in masks]
# Rank 4 coin only: the head halo is viewed face-on rather than projected
# from above, where its lowered ornament looked nearly identical to rank 2.
# This single purpose engraving leaves the other five original masks alone.
crown=(
 ".......#.......",
 "......###......",
 "#.....###.....#",
 "##...#####...##",
 "###..#####..###",
 ".####.###.####.",
 ".#############.",
 "..###########..",
 "..###..#..###..",
 "..###########..",
 "..###########..",
)
masks[3]={(i-7,j-6):('S' if j<=4 else 'A')
          for j,row in enumerate(crown) for i,pixel in enumerate(row) if pixel=='#'}


models=res/'models/item';models.mkdir(parents=True,exist_ok=True)
textures=res/'textures/item';textures.mkdir(parents=True,exist_ok=True)
def dump(path,o):path.write_text(json.dumps(o,indent=2)+'\n')
def box(lo,hi,tex):
    return dict(**{'from':lo,'to':hi},faces={name:{'uv':[0,0,16,16],'texture':'#'+tex}
           for name in ('up','down','east','west','north','south')})
faces=box([2,2,7],[14,14,9],'native_metal')
north={'from':[2,2,6.99],'to':[14,14,6.99],'faces':{'north':{'uv':[0,0,16,16],'texture':'#front'}}}
south={'from':[2,2,9.01],'to':[14,14,9.01],'faces':{'south':{'uv':[0,0,16,16],'texture':'#back'}}}
dump(models/'angel_coin.json',dict(ambientocclusion=False,textures={'particle':'#native_metal'},
     elements=[faces,north,south],display={
     'gui':dict(rotation=[13,160,-3],translation=[0,0,0],scale=[1.10]*3),
     'ground':dict(rotation=[0,0,0],translation=[0,2,0],scale=[0.50]*3),
     'firstperson_righthand':dict(rotation=[0,150,0],translation=[0,2,0],scale=[0.43]*3),
     'firstperson_lefthand':dict(rotation=[0,210,0],translation=[0,2,0],scale=[0.43]*3),
     'thirdperson_righthand':dict(rotation=[0,110,0],translation=[0,2,0],scale=[0.41]*3),
     'thirdperson_lefthand':dict(rotation=[0,250,0],translation=[0,2,0],scale=[0.41]*3),
     'fixed':dict(rotation=[0,0,0],translation=[0,0,0],scale=[1]*3)}))
pal=[((119,105,83),(238,218,166)),((127,147,153),(230,249,246)),((49,116,145),(170,239,252)),
     ((43,119,105),(184,252,218)),((115,74,147),(243,197,251)),((155,111,44),(255,237,156))]
def shade(c,f):return tuple(int(min(255,x*f)) for x in c)
roman=['I','II','III','IV','V','VI']
digits=['010/110/010/010/111','110/001/010/100/111','110/001/010/001/110',
        '101/101/111/001/001','111/100/110/001/110','011/100/110/101/010']
pixels={'I':['1','1','1','1','1'],'V':['10001','10001','01010','01010','00100']}
native=('copper_block','iron_block','gold_block','emerald_block','diamond_block','netherite_block')
for n, (base, bright) in enumerate(pal,1):
    def plaque():
        im=Image.new('RGB',(32,32),shade(base,.56));d=ImageDraw.Draw(im)
        for u in range(1,5):d.rectangle((u,u,31-u,31-u),outline=shade(base,[.79,1.29,1.09,.68][u-1]))
        d.rectangle((5,5,26,26),fill=shade(base,.87),outline=shade(base,1.09))
        d.line((5,26,26,26),fill=shade(base,.61));d.line((26,5,26,26),fill=shade(base,.61))
        for u,v in [(6,6),(25,6),(6,25),(25,25)]:d.point((u,v),fill=shade(bright,.66))
        return im,d
    front,d=plaque()
    for (x,z),layer in masks[n-1].items():d.point((15+x,15+z),fill=shade(bright,.60))
    for (x,z),layer in masks[n-1].items():d.point((15+x,14+z),fill=bright if layer=='S' else shade(bright,.86 if layer=='A' else 1.0))
    d.rectangle((21,17,29,29),fill=(48,44,54))
    d.line((21,17,29,17),fill=shade(bright,.78))
    d.line((21,18,21,29),fill=shade(bright,.78))
    for j,row in enumerate(digits[n-1].split('/')):
        for i,v in enumerate(row):
            if v=='1':d.rectangle((23+i*2,19+j*2,24+i*2,20+j*2),fill=(255,249,230))
    front.save(textures/f'angel_coin_{n}_front.png')
    faceOverlay=Image.new('RGBA',(32,32));faceDraw=ImageDraw.Draw(faceOverlay)
    for (x,z),layer in masks[n-1].items():faceDraw.point((15+x,15+z),fill=(16,14,21,230))
    for (x,z),layer in masks[n-1].items():faceDraw.point((15+x,14+z),
        fill=(255,255,235,255) if layer=='S' else (*shade(bright,.9 if layer=='A' else 1.0),255))
    faceOverlay.paste(front.crop((21,17,30,30)).convert('RGBA'),(21,17))
    faceOverlay.save(textures/f'angel_coin_{n}_front_overlay.png')
    back,d=plaque()
    char=roman[n-1]; widths=[len(pixels[c][0]) for c in char]
    origin=(32-(sum(widths)+len(widths)-1)*2)//2
    for c,w in zip(char,widths):
        for j,row in enumerate(pixels[c]):
            for i,v in enumerate(row):
                if v=='1':d.rectangle((origin+i*2,11+j*2,origin+i*2+1,12+j*2),fill=bright)
        origin+=(w+1)*2
    back.save(textures/f'angel_coin_{n}_back.png')
    backOverlay=Image.new('RGBA',(32,32))
    for y in range(11,21):
        for x in range(4,28):
            if back.getpixel((x,y))==bright:
                backOverlay.putpixel((x,y+1),(16,14,21,235))
    for y in range(11,21):
        for x in range(4,28):
            if back.getpixel((x,y))==bright:
                backOverlay.putpixel((x,y),(*bright,255))
    backOverlay.save(textures/f'angel_coin_{n}_back_overlay.png')
    edge=Image.new('RGB',(32,32),shade(base,.75));dd=ImageDraw.Draw(edge)
    for j in range(0,32,4):dd.line((j,0,j,31),fill=shade(base,1.09))
    edge.save(textures/f'angel_coin_{n}_edge.png')
    dump(models/f'angel_coin_{n}.json',dict(parent='realwalkers:item/angel_coin',textures={
       'front':f'realwalkers:item/angel_coin_{n}_front_overlay',
       'back':f'realwalkers:item/angel_coin_{n}_back_overlay',
       'native_metal':f'minecraft:block/{native[n-1]}'}))
print('Six projected native halos; pixel counts:',[len(m) for m in masks])
