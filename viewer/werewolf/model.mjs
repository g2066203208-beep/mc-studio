// V2 source geometry, original YSM-inspired character. Coordinates X, depth, height.
export const parts=[];
const box=(name,bone,c,s,mat,rot=[0,0,0],detail='')=>parts.push({name,bone,c,s,mat,rot,detail});
box('pelvis','hips',[0,.15,15.1],[6.8,4.55,3.8],'cloth',undefined,'cloth');
box('waist','body',[0,0,18],[6.4,4.5,3.8],'fur');
box('ribcage','body',[0,.15,21.9],[8.7,5.65,5.8],'fur');
box('shoulder bridge','body',[0,.2,24],[9.4,5.5,2.5],'fur');
box('neck','neck',[0,0,26],[4.6,4.2,3.2],'mane');
box('chest blaze','body',[0,-2.77,22.15],[4.75,.16,5.6],'cream',undefined,'blaze');
box('abdomen blaze','body',[0,-2.28,18.6],[3.1,.16,2.7],'cream',undefined,'blaze');
box('vest back','body',[0,2.95,21],[8.2,.4,7.25],'cloth',undefined,'jacket');
for(const s of [-1,1]){
 box('vest side '+s,'body',[s*4.18,.15,21.3],[.4,5.6,5.8],'cloth',undefined,'jacket');
 box('vest front '+s,'body',[s*3,-2.86,21.3],[2.2,.35,5.8],'cloth',[0,s*5,0],'jacket');
 box('lapel '+s,'body',[s*2.15,-3.12,23.35],[1.05,.25,3.55],'lining',[0,-s*16,0],'lapel');
 box('hip coat panel '+s,'hips',[s*3.18,.55,14.15],[1.25,4.7,3.6],'cloth',[0,s*6,0],'jacket');
}
box('waist sash','hips',[0,-.02,16.75],[7.1,4.9,1.05],'leather',undefined,'belt');
box('brass clasp','hips',[.5,-2.58,16.75],[1.5,.3,1.25],'metal',undefined,'buckle');
box('scarf collar','neck',[0,0,25.62],[5.45,4.65,1.22],'red',undefined,'fold');
box('scarf fold','neck',[.2,-2.5,25.3],[4.7,.5,.95],'red',[0,-5,0],'fold');
box('scarf knot','neck',[-1.92,-2.56,25.46],[1.3,1,1.25],'red',[0,-18,0]);
box('scarf tail upper','scarf',[-2.25,3.42,23],[2,.45,4.5],'red',[8,0,12],'fold');
box('scarf tail tip','scarf_tip',[-2.7,3.75,19.55],[1.85,.38,3.15],'lining',[10,-5,5],'fold');
box('head volume','head',[0,-.1,30],[7.5,6.15,6.65],'fur',undefined,'face');
box('lower cheek volume','head',[0,-.1,27.4],[6.25,5.8,1.6],'muzzle');
box('brow bridge','head',[0,-3.16,30.15],[1.5,.5,1.5],'fur');
for(const s of [-1,1]){
 box('cheek tuft root '+s,'head',[s*3.35,-.75,28.35],[1.8,4.5,2.6],'silver',[0,-s*14,0],'fur_tip');
 box('cheek tuft end '+s,'head',[s*3.95,.25,27.4],[1.2,3.45,1.7],'mane',[0,-s*30,0],'fur_tip');
 box('eye '+s,'head',[s*1.94,-3.25,29.91],[2.35,.18,1.45],'eye',undefined,s<0?'eyeL':'eyeR');
 box('brow '+s,'head',[s*1.87,-3.46,30.83],[2.57,.4,.52],'dark',[0,s*10,0]);
 box('lower eyelid '+s,'head',[s*1.94,-3.37,29.14],[2.35,.22,.2],'muzzle');
}
box('muzzle root','head',[0,-3.56,28],[4.95,1.45,2.4],'muzzle',undefined,'snout');
box('muzzle tip','head',[0,-5.02,28.05],[3.65,2.10,1.82],'cream',undefined,'snout');
box('nose','head',[0,-6.16,28.55],[2.35,.55,.85],'nose',undefined,'nose');
box('mouth shadow','head',[0,-4.48,27.05],[3.8,2.95,.25],'black');
box('jaw','jaw',[0,-4.31,26.72],[3.8,2.9,.62],'cream',undefined,'snout');
for(const s of [-1,1])box('fang '+s,'jaw',[s*1.46,-5.1,27.04],[.34,.34,.55],'claw');
for(const s of [-1,1]){
 const b='ear_'+s;
 box('ear root '+s,b,[s*2.75,.55,33.65],[3.05,2.15,2.65],'dark',[0,s*19,0]);
 box('ear upper '+s,b,[s*3.22,.55,34.98],[1.95,1.70,1.65],'mane',[0,s*19,0],'fur_tip');
 box('ear tip '+s,b,[s*3.51,.55,35.78],[1.05,1.15,1],'silver',[0,s*19,0]);
 box('inner ear '+s,b,[s*2.85,-.58,34],[1.5,.19,2.35],'ear',[0,s*19,0],'inner');
}
box('hair cap','head',[0,.35,33.07],[7.65,6.3,1.9],'mane',undefined,'hair');
box('crown swept volume','head',[-.55,.45,34.03],[5.45,5.75,1.25],'silver',[0,-8,-7],'hair');
box('nape hair','head',[0,2.77,30.72],[6.9,1.5,4.35],'mane',undefined,'hair');
[[-2.75,31.78,1.65,2.7,-18],[-1.35,32.15,1.65,2.68,-20],[.05,32.65,1.7,2.45,-24],[1.5,33,1.8,2,-25],[2.8,32.6,1.45,2,13]].forEach(([x,z,w,h,a],i)=>box('fringe lock '+i,'head',[x,-3.26-.035*i,z],[w,.52,h],i===1?'silver':'mane',[-9,a,0],'hair'));
for(const s of [-1,1]){
 box('temple hair '+s,'head',[s*3.48,.25,30.9],[1.25,4.7,3.8],'mane',[0,s*11,0],'hair');
 box('nape lock '+s,'head',[s*2.3,3.19,28.6],[2,.7,3.15],'silver',[13,s*17,0],'hair');
}
for(const s of [-1,1]){
 const a='arm_'+s,f='forearm_'+s,h='hand_'+s;
 box('shoulder '+s,a,[s*5.65,.12,23],[3.4,4.5,4.5],'fur',[0,-s*13,0],'fur_tip');
 box('upper arm '+s,a,[s*6.55,.12,19.6],[3,3.65,4.5],'fur',[0,-s*13,0]);
 box('forearm '+s,f,[s*7.32,-.35,15.7],[3.28,3.56,5],'dark',[8,-s*5,0],'fur_tip');
 box('forearm mane '+s,f,[s*8.25,.3,17.35],[1.1,2.6,2.5],'mane',[0,-s*22,0],'fur_tip');
 box('wrist wrap '+s,h,[s*7.45,-.68,12.8],[3.1,3.3,1],'leather',undefined,'belt');
 box('palm '+s,h,[s*7.5,-.85,11.3],[3,3.1,2.55],'dark');
 for(let j=0;j<3;j++){
  const x=s*(6.55+j*.94),z=9.9-(j===1?.18:0);
  box('finger '+s+'.'+j,h,[x,-1.02,z],[.86,2.2,1.5],'dark');
  box('claw '+s+'.'+j,h,[x,-1.55,z-.9],[.55,.8,.83],'claw',[-12,0,0]);
 }
 box('thumb '+s,h,[s*5.96,-1.38,11.4],[1,1.55,1.6],'fur',[0,s*16,0]);
 box('thumb claw '+s,h,[s*5.76,-1.76,10.45],[.52,.65,.75],'claw');
}
for(let j=0;j<3;j++)box('left bracer band '+j,'forearm_-1',[-7.34,-.42,14.5+j*.72],[3.42,3.78,.43],'leather',[8,5,0],'belt');
for(const s of [-1,1]){
 const t='thigh_'+s,sh='shin_'+s,ft='foot_'+s;
 box('trousers '+s,t,[s*2.02,-.06,13.35],[3.65,4.55,3.95],'cloth',undefined,'cloth');
 box('thigh '+s,t,[s*2.11,-.72,10.55],[3.35,3.95,4.85],'fur',[-14,0,0],'fur_tip');
 box('knee '+s,sh,[s*2.17,-1.42,7.85],[3.15,3.4,2.8],'mane');
 box('hock '+s,sh,[s*2.25,.2,5.15],[2.66,3.15,5.2],'dark',[33,0,0],'fur_tip');
 box('ankle '+s,ft,[s*2.3,1.08,2.02],[2.52,2.65,3.15],'fur',[-16,0,0]);
 box('paw '+s,ft,[s*2.33,-.8,.93],[3.6,4.8,1.8],'dark');
 for(let j=0;j<3;j++){
  const x=s*(1.21+j*1.12);
  box('toe '+s+'.'+j,ft,[x,-3.05,.7],[1.05,1.2,1.32],'fur');
  box('toe claw '+s+'.'+j,ft,[x,-3.75,.5],[.57,.73,.62],'claw');
 }
}
box('tail root','tail_0',[0,3.3,15.8],[2.6,3.4,3],'dark',[33,0,0]);
box('tail mid 1','tail_1',[0,5.55,14],[3.45,4,3.45],'fur',[48,0,0],'fur_tip');
box('tail mid 2','tail_2',[0,8,12.8],[3.35,3.55,3.25],'mane',[69,0,0],'fur_tip');
box('tail end','tail_3',[0,10.3,13.15],[2.55,3,2.5],'silver',[98,0,0],'fur_tip');
box('tail point','tail_3',[0,11.8,13.65],[1.5,1.8,1.5],'cream',[113,0,0]);
export const bones={root:[null,[0,0,0]],hips:['root',[0,0,15.3]],body:['hips',[0,0,17]],neck:['body',[0,0,25]],head:['neck',[0,0,27]],jaw:['head',[0,-2.35,27]],scarf:['neck',[-2.1,2.35,25]],scarf_tip:['scarf',[-2.55,2.9,21]]};
for(const s of [-1,1]){
 bones['ear_'+s]=['head',[s*2.6,.55,32.6]];
 bones['arm_'+s]=['body',[s*5.05,0,24]];
 bones['forearm_'+s]=['arm_'+s,[s*6.95,.1,17.7]];
 bones['hand_'+s]=['forearm_'+s,[s*7.45,-.65,13]];
 bones['thigh_'+s]=['hips',[s*2.05,0,15.1]];
 bones['shin_'+s]=['thigh_'+s,[s*2.17,-1.42,8]];
 bones['foot_'+s]=['shin_'+s,[s*2.3,1.08,2.6]];
}
[[0,2,16.5],[0,4.2,15],[0,6.7,13.4],[0,9,12.85]].forEach((p,i)=>bones['tail_'+i]=[i?'tail_'+(i-1):'hips',p]);
export const palette=Object.fromEntries(Object.entries({
 fur:'414450 555c69 6d7786 87919b aab2b6',dark:'242b38 343c4b 465260 5b6573 788490',
 mane:'333946 4c5664 697888 8897a4 b9c1c4',silver:'636d79 87919a a7afb5 c5c9c7 e2dfd7',
 cream:'8c8075 ac9c89 c9b9a4 e3d5c1 f3e6d4',muzzle:'777883 94969a b5b4ae d0c9bb e5dac7',
 nose:'171e2a 262c39 353c47 515a64 78808a',ear:'53444e 795962 a37b7f c69392 e3b2a8',
 cloth:'171e2c 293344 3b4b5b 526579 748699',lining:'321f2b 52323e 784b55 a35c64 c87b7d',
 leather:'2f2930 4b3d3f 685149 93755b b99a74',metal:'60594e 93816a c4ab80 e5d0a6 f9e7c0',
 claw:'766e66 a79d8a cbc2ac e8dfca fcf1df',red:'572e3a 843f4d b45159 d57777 f3a19a',
 eye:'22232c 91612d e0a83a f7ce67 fff0bc',black:'151a26 212938 2e3543 414b58 637080'
}).map(([k,v])=>[k,v.split(' ').map(x=>'#'+x)]));
// V3: reduce the bulky muzzle, refine upper eyes and add anatomical mouth interior.
for(const p of parts){
 if(p.name.startsWith('eye ')){p.s[0]=2.48;p.s[2]=1.72;p.c[2]=29.99;}
 if(p.name.startsWith('brow ')){p.s[2]=.36;p.c[2]=31.02;}
 if(p.name.startsWith('lower eyelid ')){p.c[2]=29.06;p.s[2]=.18;}
 if(p.name==='muzzle tip'){p.s[0]=3.48;p.s[1]=1.72;p.c[1]=-4.83;}
 if(p.name==='nose'){p.c[1]=-5.81;p.s[0]=2.02;}
 if(p.name==='jaw'){p.s[0]=3.68;p.c[1]=-4.13;p.s[1]=2.54;}
 if(p.name==='mouth shadow'){p.c[1]=-4.03;p.s[1]=2.35;}
}
box('mouth interior','jaw',[0,-4.12,27.05],[3.25,2.31,.12],'black');
box('tongue','jaw',[0,-4.64,27.13],[1.48,1.32,.12],'ear');
for(const s of [-1,1])box('upper canine '+s,'head',[s*1.36,-4.93,27.03],[.28,.36,.58],'claw');
export const geometryCount=parts.length;
if(Object.keys(bones).length!==26||parts.length!==127)throw Error('V3 geometry count mismatch '+parts.length);
