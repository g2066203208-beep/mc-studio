"""Original 16-bar City Pop demo. The exact cues drive both sound and animation."""
import json
from pathlib import Path
BPM=108; BEAT=60/BPM; PAD=1.15
NAMES="C C# D D# E F F# G G# A A# B".split()
def named(n):return NAMES[n%12]+str(n//12-1)
# Offset, notated length in beats, concert pitch, accent velocity.
phrases=[
[(1,1,65,.82),(2.5,.5,67,.75),(3,.5,69,.9),(3.5,.5,72,.78)],
[(0,1,69,.94),(1.5,.5,67,.79),(2,1,65,.84),(3.5,.5,62,.74)],
[(0,.5,64,.8),(0.5,.5,67,.88),(1,1,69,.95),(2.5,.5,72,.79),(3,1,74,.93)],
[(0,1.5,72,.95),(2,.5,69,.83),(2.5,.5,67,.72),(3,.5,65,.82)],
[(0,.5,65,.77),(0.5,.5,67,.86),(1,1,69,.9),(2.5,.5,72,.77),(3,1,69,.87)],
[(0,1,67,.90),(1.5,.5,65,.81),(2,.5,62,.74),(2.5,.5,65,.85),(3,1,67,.87)],
[(0,1,69,.9),(1.5,.5,72,.84),(2,.5,74,.9),(2.5,.5,76,.92),(3,1,77,.98)],
[(0,1.5,76,.95),(2,.5,74,.88),(2.5,.5,72,.8),(3,1,69,.90)],
[(0,2,77,.98),(2.5,.5,76,.82),(3,.5,74,.94),(3.5,.5,72,.84)],
[(0,1,74,.96),(1.5,.5,72,.87),(2,1,69,.95),(3,.5,67,.79),(3.5,.5,70,.86)],
[(0,.5,72,.86),(.5,.5,74,.85),(1,1,76,.95),(2.5,.5,77,.93),(3,1,79,.99)],
[(0,1.5,77,.94),(2,.5,76,.86),(2.5,.5,74,.81),(3,1,72,.89)],
[(0,1,69,.88),(1.5,.5,67,.80),(2,1,65,.84),(3.5,.5,62,.73)],
[(0,.5,65,.83),(.5,.5,67,.84),(1,1,69,.90),(2.5,.5,70,.82),(3,1,72,.93)],
[(0,1,74,.91),(1.5,.5,72,.81),(2,1,69,.87),(3,.5,67,.75),(3.5,.5,64,.72)],
[(0,2,65,.93),(2,2,65,.63)],
]
# Bass roots plus close colorful guide-tone voicings.
h={
'Fmaj9':(41,[53,57,60,64,67]), 'Dm9':(38,[53,57,60,64]),
'Gm9':(43,[53,57,58,62,67]), 'C13':(36,[52,55,58,62,69]),
'Am9':(45,[55,59,60,64,67]),'D7b9':(38,[54,57,60,63,69]),
'Bbmaj9':(46,[53,57,60,62,65]),'Bbm6':(46,[53,55,58,61,65]),
'Em7b5':(40,[52,55,58,62,65]),'A7b13':(45,[53,55,57,61,67]),
'F6/9':(41,[53,57,60,62,67]),
}
progression=[['Fmaj9'],['Gm9','C13'],['Am9','D7b9'],['Gm9','C13'],
['Fmaj9'],['Dm9','Gm9'],['Am9','D7b9'],['Gm9','C13'],
['Bbmaj9'],['Bbm6'],['Am9','D7b9'],['Gm9','C13'],
['Fmaj9','Dm9'],['Em7b5','A7b13'],['Gm9','C13'],['F6/9']]
score={'title':'霓虹退潮','bpm':BPM,'seconds':PAD+64*BEAT+1.25,'transpose_for_eb_alto':9,'notes':[],'harmony':[]}
for bar,(phrase,hs) in enumerate(zip(phrases,progression)):
 for i,(beat,length,pitch,vel) in enumerate(phrase):
  prev=phrase[i-1] if i else None
  start=PAD+(bar*4+beat)*BEAT
  score['notes'].append(dict(t=start,duration=length*BEAT,length=length,tier={.5:3,1:2,1.5:2,2:1}[length],midi=pitch,written=pitch+9,name=named(pitch+9),velocity=vel,legato=bool(prev and prev[0]+prev[1]==beat and prev[2]!=pitch),bar=bar+1))
 for i,name in enumerate(hs):
  width=4/len(hs); root, keys=h[name]
  score['harmony'].append(dict(t=PAD+(bar*4+i*width)*BEAT,duration=width*BEAT,root=root,keys=keys,name=name,bar=bar+1))
Path(__file__).with_name('neon-tide-score.json').write_text(json.dumps(score,indent=2,ensure_ascii=False)+'\n')
