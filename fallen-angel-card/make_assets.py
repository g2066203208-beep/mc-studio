from PIL import Image, ImageDraw, ImageFilter
from pathlib import Path
import numpy as np, cairosvg, random, math
from io import BytesIO
ROOT=Path(__file__).parent
A=ROOT/'assets'; A.mkdir(exist_ok=True)
# New isolated environment atlas. Never uses the old storyboard.
source=ROOT/'source-environment.png'
if not source.exists(): source=Path('/mnt/data/a_clean_transparent_background_png_sprite_sheet.png')
im=Image.open(source).convert('RGBA')
boxes={'tree':(0,0,512,512),'heaven':(512,0,1024,512),'cloud-far':(1024,0,1536,512),'cloud-near':(0,512,512,1024),'terrain':(512,512,1024,1024),'mountains':(1024,512,1536,1024)}
for name,box in boxes.items():
    a=np.array(im.crop(box)); alpha=a[:,:,3]; alpha[alpha<20]=0; alpha[alpha>248]=255
    # Remove low-alpha color spill and transparent sheet padding.
    a[alpha==0,:3]=0
    s=Image.fromarray(a); bounds=s.getbbox(); s=s.crop(bounds)
    s.save(A/(name+'.png'),optimize=True)

def svg(name,w,h,body):
    data=f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">{body}</svg>'
    (A/(name+'.svg')).write_text(data)
    cairosvg.svg2png(bytestring=data.encode(),write_to=str(A/(name+'.png')))

# Character components share a dark aubergine palette with selective rim lighting.
D='#211a29'; M='#392a38'; H='#795343'; G='#d49a61'
svg('body',96,128,f'''<path fill="{D}" d="M40 23 Q35 33 27 43 L31 60 36 69 23 101 13 120 35 112 40 124 47 109 52 119 59 104 72 117 65 85 60 68 63 55 70 41 56 29 55 23Z"/><path fill="{M}" d="M40 32 31 45 36 61 43 67 39 80 27 107 40 99 47 81 47 58 57 40 54 32Z"/><path fill="#4c3541" d="M47 68 54 76 59 94 61 109 51 95 48 84 43 101 36 110 40 91Z"/><path stroke="{H}" stroke-width="1.5" fill="none" d="M40 31 32 44 36 61 43 69 31 98 23 111 M55 30 64 41 59 59"/><path fill="{G}" d="M39 30 37 33 43 31 48 33 51 30 49 28Z"/><path fill="{D}" d="M39 20 Q34 15 37 8 40 1 50 3 60 4 62 13 L58 18 60 20 55 23 52 30 43 29 40 24Z"/><path fill="#49323c" d="M38 11 43 5 51 4 58 8 51 9 44 17 43 26 37 21Z"/><path fill="{D}" d="M39 7 34 13 35 24 29 34 40 28 43 17 52 10 60 13 58 5 49 1 42 3Z"/><path stroke="{G}" stroke-width="1.2" fill="none" d="M36 13 40 6 49 2 56 5"/><path fill="{H}" d="M57 14 59 17 57 19 55 19Z"/>''')
svg('arm-upper',20,46,f'<path fill="{D}" d="M4 3 Q10 -1 16 4 L16 14 13 40 6 44 3 39 5 21 2 13Z"/><path fill="{M}" d="M4 4 8 3 8 15 7 36 4 39 3 33Z"/><path stroke="{H}" fill="none" d="M4 4 3 12 5 20 3 36"/>')
svg('arm-lower',20,46,f'<path fill="{D}" d="M5 2 13 2 15 10 12 32 16 36 16 41 12 44 8 40 5 45 3 43 5 34 4 19 2 8Z"/><path fill="{M}" d="M5 3 8 5 7 20 8 33 5 37 4 19Z"/><path stroke="{H}" fill="none" d="M5 3 3 9 5 29"/>')
svg('leg-upper',27,58,f'<path fill="{D}" d="M3 4 19 1 24 12 18 50 14 57 6 55 4 47 6 25Z"/><path fill="{M}" d="M5 5 11 3 12 14 10 35 7 47 6 38Z"/><path fill="{H}" d="M4 6 6 6 7 24 5 31Z"/>')
svg('leg-lower',27,61,f'<path fill="{D}" d="M6 2 17 1 20 8 15 45 17 51 25 55 25 58 10 60 5 55 5 44 8 25 4 10Z"/><path fill="{M}" d="M7 3 10 4 10 17 9 37 6 50 6 42Z"/><path stroke="{H}" fill="none" d="M6 4 5 10 8 24 6 41"/>')
# Wing: individually shaped primary and secondary feathers, root at (12,100).
feathers=[]
for i in range(11):
    a=i/10; bx=28+50*a; by=94-52*a; tx=105+74*a; ty=153-151*a
    # overlapping quills fan from shoulder, varied lengths and tips
    width=13-4*a; dx=tx-bx;dy=ty-by; length=math.hypot(dx,dy); nx=-dy/length*width; ny=dx/length*width
    path=f'M{bx:.1f} {by:.1f} Q{(bx+tx)/2+nx*1.7:.1f} {(by+ty)/2+ny*1.7:.1f} {tx:.1f} {ty:.1f} Q{(bx+tx)/2-nx:.1f} {(by+ty)/2-ny:.1f} {bx:.1f} {by:.1f}Z'
    feathers.append(f'<path d="{path}" fill="{[D,"#2a2030","#302332"][i%3]}" stroke="#1b1622" stroke-width="1"/><path d="M{bx:.1f} {by:.1f} Q{(bx+tx)/2+nx*.45:.1f} {(by+ty)/2+ny*.45:.1f} {tx:.1f} {ty:.1f}" fill="none" stroke="{H}" stroke-opacity=".62" stroke-width=".8"/>')
coverts=[]
for i in range(8):
    x=22+i*10;y=89-i*6
    coverts.append(f'<path d="M{x} {y} Q{x+19} {y-18} {x+39} {y-10} Q{x+27} {y+9} {x+5} {y+18}Z" fill="{M}" stroke="#211a29" stroke-width="1.2"/>')
svg('wing-right',188,164,'<path fill="#201a27" d="M8 106 Q22 62 51 48 Q80 27 116 23 L180 1 Q157 39 135 59 Q119 80 105 93 L76 122 39 130Z"/>'+''.join(feathers)+''.join(coverts)+f'<path fill="{D}" d="M9 102 Q19 69 49 52 Q72 42 100 29 Q75 54 55 70 Q37 95 21 113Z"/><path fill="none" stroke="{G}" stroke-width="2" opacity=".85" d="M10 101 Q20 70 49 52 Q76 36 108 29 L178 3"/><path fill="none" stroke="{H}" stroke-width="2" d="M18 99 Q31 77 53 65 76 53 100 45"/>')
Image.open(A/'wing-right.png').transpose(Image.Transpose.FLIP_LEFT_RIGHT).save(A/'wing-left.png')
svg('halo',106,36,'<ellipse cx="53" cy="18" rx="45" ry="11" fill="none" stroke="#f7c67c" stroke-width="7" opacity=".19"/><ellipse cx="53" cy="18" rx="45" ry="11" fill="none" stroke="#ffe8b6" stroke-width="2.8"/><ellipse cx="53" cy="17" rx="43" ry="9" fill="none" stroke="#fff3d1" stroke-width="1.1"/>')
svg('feather',28,48,f'<path fill="{D}" d="M4 45 Q1 29 10 16 Q16 6 26 1 Q27 15 22 24 L17 24 20 27 15 33 10 34 12 37Z"/><path fill="{M}" d="M5 40 Q7 23 25 3 Q20 25 5 40Z"/><path stroke="{G}" stroke-width=".8" fill="none" d="M2 47 Q10 24 25 3"/>')
svg('leaf',23,19,'<path fill="#702c31" d="M1 8 7 4 7 0 12 4 16 1 17 6 22 8 18 11 20 15 14 14 12 18 9 13 4 15 6 11Z"/><path stroke="#bc6350" stroke-width="1" d="M2 9 16 9 20 5"/>')
svg('rock',19,16,'<path fill="#382e39" d="M1 11 4 3 12 1 18 7 16 13 8 15Z"/><path fill="#9c7867" d="M4 3 12 1 14 6 6 8Z"/><path fill="#61505a" d="M6 8 14 6 18 7 16 13 8 15Z"/>')
svg('dust',112,68,'<defs><radialGradient id="d"><stop stop-color="#ba8e74" stop-opacity=".8"/><stop offset=".65" stop-color="#9f776b" stop-opacity=".55"/><stop offset="1" stop-color="#8b6d66" stop-opacity="0"/></radialGradient></defs><ellipse cx="56" cy="34" rx="55" ry="32" fill="url(#d)"/><ellipse cx="26" cy="43" rx="26" ry="18" fill="url(#d)"/><ellipse cx="85" cy="42" rx="26" ry="20" fill="url(#d)"/>')
svg('rays',480,840,'<defs><linearGradient id="l" x1="0" y1="0" x2="0" y2="1"><stop stop-color="#ffe7b6" stop-opacity=".55"/><stop offset="1" stop-color="#e5b37a" stop-opacity="0"/></linearGradient></defs>'+''.join(f'<path fill="url(#l)" opacity="{op}" d="M240 0 {x} 840 {x+w} 840Z"/>' for x,w,op in [(-350,70,.4),(-190,35,.6),(-100,80,.4),(30,38,.7),(120,70,.35),(225,25,.5),(305,110,.28),(470,60,.45),(600,80,.35)]) )
# Transparent star/spark asset and ground impact ring.
svg('spark',16,16,'<path fill="#ffedbc" d="M8 0 9 7 16 8 9 9 8 16 7 9 0 8 7 7Z"/>')
svg('shockwave',160,36,'<ellipse cx="80" cy="18" rx="77" ry="15" fill="none" stroke="#f6c084" stroke-width="2" stroke-opacity=".7"/><ellipse cx="80" cy="18" rx="66" ry="12" fill="none" stroke="#dba66f" stroke-width="1" stroke-opacity=".4"/>')
print('Assets:',len(list(A.glob('*.png'))))
