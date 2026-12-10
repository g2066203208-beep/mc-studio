"""Animation compositor using the exact existing Blender camera and cup coordinates."""
import math,subprocess,json,bisect
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
D=Path(__file__).resolve().parent
M=D.parent.parent/'mc-unified/source/real-walkers/aquatic-instruments-runtime/resources/assets/aquaticorchestra/piano/fish-voxels.json'
Q=json.loads((D/'neon-tide-score.json').read_text())
fish=json.loads(M.read_text())['fish']
P=json.loads((D/'panel-projection.json').read_text())
base=Image.open(D/'sax-panel-plate.png').convert('RGB')
W,H=base.size
fp='/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc'
fonts={n:ImageFont.truetype(fp,n) for n in (14,16,18,20,23,25,28,32,40)}
def txt(draw,xy,word,size,color,anchor='mm'):
 draw.text(xy,word,font=fonts[size],fill=color,anchor=anchor,stroke_width=0)
cyan=(156,220,220);amber=(255,211,135);milky=(215,240,235);dull=(105,170,178);dark=(11,35,44)
notehead=lambda n:n['name'][:-1]
notes=Q['notes']; times=[e['t'] for e in notes]
hs=Q['harmony']; htimes=[e['t'] for e in hs]
def sprite(tier,frames,length,bodywidth=19):
 out=[]
 for raw in frames:
  # y=0 at the actual nose. Draw back to front, using all original voxels with a north/south visible face.
  boxes=[raw[i:i+8] for i in range(0,len(raw),8)]
  boxes.sort(key=lambda b:-b[2])
  im=Image.new('RGBA',(bodywidth+4,length+4))
  draw=ImageDraw.Draw(im)
  for x,y,z,X,Y,Z,color,mask in boxes:
   if mask&3==0:continue
   x=round((.5+x)*bodywidth)+2; X=round((.5+X)*bodywidth)+2
   t=round((1-Y)*length)+2; b=round((1-y)*length)+2
   rgb=(color>>16,(color>>8)&255,color&255)
   draw.rectangle((x,t,max(x,X-1),max(t,b-1)),fill=(*rgb,255))
  out.append(im)
 return out
sprites={}
for tag in set((n['tier'],n['length']) for n in notes):
 tier,length=tag
 sprites[tag]=sprite(tier,fish[tier]['frames'],round(43*length))
F=24; count=math.ceil(Q['seconds']*F)
cmd=['ffmpeg','-hide_banner','-loglevel','error','-y','-f','rawvideo','-pix_fmt','rgb24','-s',f'{W}x{H}','-r',str(F),'-i','-','-i',str(D/'neon-tide-mix.wav'),'-map','0:v','-map','1:a','-c:v','libx264','-threads','4','-crf','22','-preset','fast','-pix_fmt','yuv420p','-c:a','aac','-b:a','160k','-movflags','+faststart','-shortest',str(D/'Neon-Tide-Saxophone-CityPop.mp4')]
proc=subprocess.Popen(cmd,stdin=subprocess.PIPE)
cover_set=False
for i in range(count):
 t=i/F; im=base.copy(); draw=ImageDraw.Draw(im)
 j=bisect.bisect_right(times,t)-1
 now=notes[j] if j>=0 else None
 nxt=notes[j+1] if j+1<len(notes) else None
 active=now if now and t<now['t']+now['duration'] else None
 octave=(active or nxt or now)['written']//12-1
 nxt_oct=nxt['written']//12-1 if nxt else octave
 onset_switch=j>0 and notes[j-1]['written']//12!=notes[j]['written']//12 and t-now['t']<.42
 chord=hs[max(0,bisect.bisect_right(htimes,t)-1)]
 ytitle=91
 txt(draw,(640,ytitle),'霓虹退潮',40,milky)
 txt(draw,(640,132),'CITY POP   ·   E♭ ALTO SAX   ·   108 BPM',16,cyan)
 txt(draw,(640,160),f'{chord["name"]}   /   {chord["bar"]:02d} OF 16',16,dull)
 # Rim flash and note spelling use the actual physical cup permutation from the saved camera.
 for key,(x,y,r) in P.items():
  lit=bool(active and key==notehead(active))
  if lit:
   q=2.5*math.sin((t-active['t'])*6)
   for offset,col,w in [(6+q,(82,120,111),2),(2,amber,3)]:
    rad=r+offset;draw.ellipse((x-rad,y-rad,x+rad,y+rad),outline=col,width=w)
  txt(draw,(x,y),key.replace('#','♯')+str(octave),20 if '#' in key else 23,amber if lit else milky)
 # Exact note events fly along their note's own vertical axis. Width is shared;
 # length is relative to the notated beat value, not pitch or octave.
 for e in notes[j+1:j+7]:
  ahead=e['t']-t
  if not 0<ahead<=.87:continue
  key=notehead(e);x,y,r=P[key]
  u=min(1,ahead/.87)
  y1=y-142*u
  v=sprites[(e['tier'],e['length'])][(int(t*13)+e['midi'])%8]
  xx=round(x-v.width/2);yy=round(y1-v.height+2)
  im.paste(v,(xx,yy),v)
  draw.line((x,y1+4,x,y-6),fill=(71,137,148),width=1) if y1+4<y-6 else None
  if e['written']//12-1!=octave:
   txt(draw,(x+v.width*.70,yy+v.height*.55),str(e['written']//12-1),14,amber,anchor='lm')
 if active:
  x,y,r=P[notehead(active)]
  # Mouse pointer rests on the speaking pitch, its light indicates held breath.
  draw.arc((x-r-11,y-r-11,x+r+11,y+r+11),205,317,fill=amber,width=3)
  draw.arc((x-r-11,y-r-11,x+r+11,y+r+11),25,137,fill=amber,width=3)
  f=max(0,min(1,(t-active['t'])/active['duration']))
  draw.rounded_rectangle((548,533,732,537),radius=2,fill=(32,75,80))
  draw.rounded_rectangle((548,533,548+184*(1-f),537),radius=2,fill=amber)
 state=('连音' if active and active['legato'] else '吹奏') if active else '换气'
 txt(draw,(640,501),f'八度 {octave}  ·  {active["name"].replace("#","♯") if active else "—"}  ·  {state}',25,amber if active else cyan)
 txt(draw,(640,570),'鼠标选音   ·   按住左键吹   ·   滚轮换八度',18,milky)
 if onset_switch or (nxt and nxt_oct!=octave and nxt['t']-t<.32):
  text='换八度' if onset_switch else ('↑ 升八度' if nxt_oct>octave else '↓ 降八度')
  txt(draw,(998,551),text,18,amber)
 draw.rounded_rectangle((236,623,1044,628),radius=2,fill=(39,74,83))
 draw.rounded_rectangle((236,623,236+808*min(1,t/Q['seconds']),628),radius=2,fill=(95,176,168))
 txt(draw,(640,656),'原 Blender 场景  ·  音孔标的是中音萨克斯记谱音高',16,cyan)
 if t>=4.2 and not cover_set and active and len([e for e in notes[j+1:j+7] if 0<e['t']-t<=.87])>=2:
  im.save(D/'Neon-Tide-Preview.jpg',quality=91);cover_set=True
 proc.stdin.write(im.tobytes())
proc.stdin.close()
if proc.wait():raise SystemExit('ffmpeg failed')
print('Rendered',count,'frames; duration',round(count/F,3))
