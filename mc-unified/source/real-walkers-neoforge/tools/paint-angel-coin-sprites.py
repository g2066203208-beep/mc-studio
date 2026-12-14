#!/usr/bin/env python3
"""Paint native-size beveled coin sprites from a selected Minecraft item's palette."""
import argparse, io, json
from collections import Counter
from pathlib import Path
from zipfile import ZipFile
from PIL import Image, ImageDraw

ROOT=Path(__file__).resolve().parents[1]/'src/main/resources/assets/realwalkers'
NATIVE=('copper_ingot','iron_ingot','gold_ingot','emerald','diamond','netherite_ingot')
# Six small impressions, not a coat of arms taking over the coin's face.
SIGILS=(
 (".###.","#...#","#...#","#...#",".###."),
 ("#####","#...#","#...#","#...#","#####"),
 ("..#..","..#..","#####","..#..","..#.."),
 ("...#...","#.###.#","##.#.##",".#####.",".#####."),
 ("#####..","#...#..","#.#####","#.#.#.#","#####.#","..#...#","..#####"),
 (".#####.","#.....#","#..#..#","#.###.#","#..#..#","#.....#",".#####."),
)
FRONT=[(3,1),(12,1),(14,3),(14,10),(11,13),(3,13),(1,11),(1,3)]
WELL=[(4,3),(11,3),(12,4),(12,9),(10,11),(4,11),(3,10),(3,4)]

def palettes(jar,packs,key):
    path=f'assets/minecraft/textures/item/{key}.png'
    raw=next((p.read(path) for p in packs if path in p.namelist()),None) or jar.read(path)
    im=Image.open(io.BytesIO(raw)).convert('RGBA')
    colors=set(p[:3] for p in im.get_flattened_data() if p[3]>=192)
    p=sorted(colors,key=lambda c:(54*c[0]+183*c[1]+19*c[2],c))
    if len(p)<4:raise ValueError(f'{key} needs >=4 nontransparent source tones')
    return (p[0],p[round((len(p)-1)*.22)],p[round((len(p)-1)*.39)],
            p[round((len(p)-1)*.58)],p[round((len(p)-1)*.80)],p[-1])

def mint(p,sigil,rank):
    dark,shade,low,face,edge,light=p
    im=Image.new('RGBA',(16,16))
    d=ImageDraw.Draw(im)
    d.polygon([(x,y+1) for x,y in FRONT],fill=shade)
    d.line([(3,14),(11,14),(14,11),(14,7)],fill=dark,width=1)
    d.polygon(FRONT,fill=edge,outline=shade)
    d.polygon(WELL,fill=face,outline=low)
    # One decisive light and one shadow side; no noisy metallic texture.
    d.line([(3,2),(8,2)],fill=light)
    d.point((2,3),fill=edge)
    d.line([(4,12),(11,12),(13,10),(13,6)],fill=low)
    d.line([(4,4),(11,4)],fill=face)
    x0=(16-len(sigil[0]))//2
    y0=(14-len(sigil))//2
    points=[(x0+x,y0+y) for y,row in enumerate(sigil) for x,c in enumerate(row) if c=='#']
    for x,y in points:
        if (x,y+1) not in points and y+1<=11:d.point((x,y+1),fill=edge)
    for point in points:d.point(point,fill=shade if rank==4 else low)
    return im

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('vanilla_texture_jar',type=Path)
    ap.add_argument('--pack',action='append',type=Path,default=[],help='highest-priority ZIP first; optional recolor for that pack')
    ap.add_argument('--preview',type=Path)
    a=ap.parse_args()
    packs=[ZipFile(f) for f in a.pack]
    try:
        with ZipFile(a.vanilla_texture_jar) as jar:
            colors=[palettes(jar,packs,name) for name in NATIVE]
    finally:
        for pack in packs:pack.close()
    board=Image.new('RGB',(720,174),(31,34,43))
    d=ImageDraw.Draw(board)
    for x in range(6):
        i=x+1
        im=mint(colors[x],SIGILS[x],i)
        bbox=im.getbbox();assert bbox==(1,1,15,15)
        assert len(Counter(im.get_flattened_data()))<=7
        tex=ROOT/f'textures/item/angel_coin_{i}_sprite.png'
        im.save(tex)
        model={'parent':'minecraft:item/generated','textures':{'layer0':f'realwalkers:item/angel_coin_{i}_sprite'}}
        (ROOT/f'models/item/angel_coin_{i}.json').write_text(json.dumps(model,indent=2)+'\n')
        big=im.resize((96,96),Image.Resampling.NEAREST)
        board.paste(big,(x*120+12,12),big)
        d.rectangle((x*120+48,123,x*120+69,144),fill=(117,117,117),outline=(177,177,177))
        board.paste(im,(x*120+51,126),im)
    if a.preview:board.save(a.preview)
    print('Six 16x16 textures, 14x14 occupied silhouettes, max six hand-placed source colors, native item models.')
if __name__=='__main__': main()
