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
// V4 sculpt pass: silhouette first, distinct large masses, restrained layered hair.
const part=n=>parts.find(p=>p.name===n);
function shape(n,c,s,rot,mat,detail){const p=part(n);if(!p)throw Error(n);Object.assign(p,{c,s,rot});if(mat)p.mat=mat;if(detail!==undefined)p.detail=detail;}
// Anatomical segment defined from two joint positions, not independently placed blocks.
function segment(n,a,b,w,d,overlap,mat,detail=''){
 const D=b.map((x,i)=>x-a[i]),len=Math.hypot(...D),u=D.map(x=>x/len);
 const rx=-Math.asin(u[1])*180/Math.PI,ry=Math.atan2(u[0],u[2])*180/Math.PI;
 shape(n,a.map((x,i)=>(x+b[i])/2),[w,d,len+overlap],[rx,ry,0],mat,detail);
}
// Taller, slim adventurer silhouette. Large masses meet; no floating shoulder rectangles.
shape('pelvis',[0,.15,15.4],[6.3,4.1,3.8],[0,0,0],'cloth');
shape('waist',[0,.03,18.55],[5.75,4.05,3.9],[0,0,0],'fur','');
shape('ribcage',[0,.12,21.8],[7.3,4.65,5.4],[0,0,0],'fur','');
shape('shoulder bridge',[0,.12,23.7],[8.35,4.5,2.05],[0,0,0],'fur','');
shape('neck',[0,.08,25.55],[3.7,3.6,2.85],[0,0,0],'mane','');
shape('chest blaze',[0,-2.235,21.55],[3.35,.1,4.75],[0,0,0],'cream','blaze');
shape('abdomen blaze',[0,-2.02,18.55],[2.65,.1,2.75],[0,0,0],'cream','blaze');
shape('vest back',[0,2.48,21.05],[7.5,.28,7.15],[0,0,0],'cloth','jacket');
shape('waist sash',[0,.1,16.75],[6.3,4.32,.83],[0,0,0],'leather','belt');
shape('brass clasp',[0,-2.12,16.75],[1.15,.21,1.03],[0,0,0],'metal','buckle');
shape('scarf collar',[0,.04,25.1],[4.4,3.98,.87],[0,0,0],'red','fold');
shape('scarf fold',[.2,-2.1,24.82],[3.65,.38,.75],[0,-4,2],'red','fold');
shape('scarf knot',[-1.45,-2.08,25.04],[1.0,.67,.84],[8,-20,10],'red','');
shape('scarf tail upper',[-1.55,2.68,22.8],[1.5,.24,4.35],[-9,0,8],'red','fold');
shape('scarf tail tip',[-1.9,3.02,19.5],[1.4,.24,2.95],[-9,-6,8],'lining','fold');
// Refine wolf head, softer cheek silhouette and nose profile; eyes remain animated.
shape('head volume',[0,.05,29.82],[7.35,5.55,6.1],[0,0,0],'fur','face');
shape('lower cheek volume',[0,-.05,27.45],[5.95,4.95,1.45],[0,0,0],'muzzle','');
shape('brow bridge',[0,-2.76,30.19],[1.2,.28,1.13],[0,0,0],'fur','');
shape('muzzle root',[0,-3.0,27.98],[4.45,1.25,1.93],[-5,0,0],'muzzle','snout');
shape('muzzle tip',[0,-4.04,28.08],[3.26,1.55,1.56],[-7,0,0],'cream','snout');
shape('nose',[0,-4.92,28.4],[1.95,.38,.62],[5,0,0],'nose','nose');
shape('mouth shadow',[0,-3.65,27.19],[3.30,2.15,.16],[0,0,0],'black','');
shape('jaw',[0,-3.64,26.94],[3.36,2.18,.48],[0,0,0],'cream','snout');
shape('mouth interior',[0,-3.61,27.19],[2.88,1.96,.085],[0,0,0],'black','');
shape('tongue',[0,-3.95,27.25],[1.13,1.02,.07],[0,0,0],'ear','');
bones.jaw[1]=[0,-2.38,27.12];
for(const s of [-1,1]){
 shape('eye '+s,[s*1.83,-2.82,30.02],[2.39,.105,1.68],[0,0,0],'eye',s<0?'eyeL':'eyeR');
 shape('brow '+s,[s*1.84,-2.94,31.0],[2.44,.18,.25],[0,s*8,0],'dark','');
 shape('lower eyelid '+s,[s*1.83,-2.9,29.13],[2.36,.13,.14],[0,0,0],'muzzle','');
 shape('cheek tuft root '+s,[s*3.0,-.30,28.32],[1.4,3.86,2.10],[7,-s*23,s*7],'silver','');
 shape('cheek tuft end '+s,[s*3.28,.53,27.58],[1.1,2.8,1.22],[14,-s*31,s*12],'mane','');
 shape('upper canine '+s,[s*1.17,-4.20,27.30],[.25,.30,.43],[0,0,0],'claw','');
 shape('fang '+s,[s*1.18,-4.10,27.13],[.22,.25,.25],[0,0,0],'claw','');
 // Tapered ears: a single deliberate oblique axis and recessed inner plane.
 shape('ear root '+s,[s*2.62,.51,33.58],[2.18,1.65,2.48],[9,s*18,s*10],'dark','');
 shape('ear upper '+s,[s*2.98,.67,34.85],[1.53,1.31,1.58],[9,s*18,s*10],'mane','');
 shape('ear tip '+s,[s*3.18,.77,35.6],[.73,.88,.93],[9,s*18,s*10],'silver','');
 shape('inner ear '+s,[s*2.73,-.27,33.93],[1.10,.11,2.22],[9,s*18,s*10],'ear','inner');
 bones['ear_'+s][1]=[s*2.25,.44,32.5];
 shape('temple hair '+s,[s*3.27,.15,30.86],[.77,4.2,3.00],[8,s*13,s*12],'mane','hair');
 shape('nape lock '+s,[s*1.93,2.78,28.87],[1.82,.45,2.66],[-13,s*17,s*7],'silver','hair');
 shape('vest side '+s,[s*3.50,.07,21.11],[.29,4.75,6.0],[0,s*5,0],'cloth','jacket');
 shape('vest front '+s,[s*2.62,-2.34,21.07],[1.94,.19,5.96],[0,s*5,0],'cloth','jacket');
 shape('lapel '+s,[s*1.91,-2.52,23.05],[.67,.16,2.87],[6,-s*17,s*4],'lining','lapel');
 shape('hip coat panel '+s,[s*2.82,.48,14.05],[.73,3.88,3.8],[-6,-s*6,s*3],'cloth','jacket');
 // Connected arms taper from shoulder to wrist. Put joints at the shared segment endpoints.
 const a=[s*4.36,.12,23.45],el=[s*5.77,.06,18.42],wr=[s*6.05,-.58,13.96],palm=[s*6.07,-.78,12.53];
 bones['arm_'+s][1]=a;bones['forearm_'+s][1]=el;bones['hand_'+s][1]=wr;
 shape('shoulder '+s,[s*4.34,.12,23.07],[2.75,3.72,2.65],[3,-s*12,s*3],'fur','');
 segment('upper arm '+s,[s*4.51,.12,22.7],el,2.45,3.06,.52,'fur','');
 segment('forearm '+s,el,wr,2.36,2.83,.65,'dark','');
 shape('forearm mane '+s,[s*6.66,.32,17.14],[.55,1.69,1.65],[-9,-s*16,s*7],'mane','');
 shape('wrist wrap '+s,[s*6.04,-.58,13.93],[2.46,2.82,.71],[8,0,0],'leather','belt');
 shape('palm '+s,palm,[2.40,2.64,2.26],[7,0,0],'dark','');
 for(let j=0;j<3;j++){
 const x=s*(5.30+j*.77),z=11.25-(j===1?.19:0);
 shape('finger '+s+'.'+j,[x,-.98,z],[.70,1.73,1.14],[10,0,0],'dark','');
 shape('claw '+s+'.'+j,[x,-1.29,z-.65],[.42,.64,.62],[19,0,0],'claw','');
 }
 shape('thumb '+s,[s*4.89,-1.32,12.45],[.75,1.26,1.23],[9,s*22,0],'fur','');
 shape('thumb claw '+s,[s*4.7,-1.67,11.74],[.40,.51,.60],[12,s*18,0],'claw','');
 // Smooth-connected digitigrade chain: hip -> knee -> hock -> metatarsal.
 const hip=[s*1.81,.10,14.84],knee=[s*1.96,-1.12,8.83],hock=[s*2.05,1.35,4.24],foot=[s*2.11,.26,1.48];
 bones['thigh_'+s][1]=hip;bones['shin_'+s][1]=knee;bones['foot_'+s][1]=hock;
 shape('trousers '+s,[s*1.83,-.17,13.49],[3.18,3.96,3.6],[-7,0,0],'cloth','cloth');
 segment('thigh '+s,[s*1.86,-.27,12.56],knee,2.77,3.1,.63,'fur','');
 shape('knee '+s,knee,[2.64,2.67,2.13],[0,0,0],'mane','');
 segment('hock '+s,knee,hock,2.17,2.52,.56,'dark','');
 segment('ankle '+s,hock,foot,1.83,2.0,.42,'fur','');
 shape('paw '+s,[s*2.11,-.79,.84],[2.94,3.72,1.6],[0,0,0],'dark','');
 for(let j=0;j<3;j++){
 const x=s*(1.17+j*.92);
 shape('toe '+s+'.'+j,[x,-2.56,.66],[.86,.96,1.21],[0,0,0],'fur','');
 shape('toe claw '+s+'.'+j,[x,-3.13,.46],[.43,.56,.58],[0,0,0],'claw','');
 }
}
for(let j=0;j<3;j++)shape('left bracer band '+j,[-5.98,-.18,15.05+j*.60],[2.46,2.92,.27],[8,0,0],'leather','belt');
// Hair is sculpted as individually pitched, yawed and rolled strips, not flat diagonal boards.
shape('hair cap',[0,.26,32.77],[7.35,5.44,1.22],[0,0,0],'mane','hair');
shape('crown swept volume',[-.57,.30,33.42],[4.85,4.95,1.02],[8,-10,-8],'mane','hair');
shape('nape hair',[0,2.54,30.59],[6.48,1.13,4.05],[-7,0,0],'mane','hair');
[
 [-2.75,-2.61,31.75,1.12,2.22,[-19,-15,-19]],
 [-1.76,-2.84,32.05,1.22,2.17,[-16,-21,-13]],
 [-.62,-2.88,32.49,1.26,2.09,[-23,-23,-7]],
 [.56,-2.66,32.88,1.30,1.90,[-26,-27,7]],
 [2.24,-2.44,32.45,1.26,2.14,[-14,17,18]]
].forEach(([x,y,z,w,l,r],i)=>shape('fringe lock '+i,[x,y,z],[w,.43,l],r,i===1?'silver':'mane','hair'));
// Add tapered top swept locks, aligned to the large head mass.
for(let i=0;i<3;i++)box('crown lock '+i,'head',[-1.55+i*1.1,.45+i*.19,33.9-i*.13],[1.35,3.9,.55],'mane',[7+i*4,-9-i*3,-15+i*7],'hair');
const ts=[[0,2.0,15.7],[0,4.15,14.55],[0,6.55,13.42],[0,8.86,13.4],[0,10.42,14.18],[0,11.4,14.84]];
const tn=['tail root','tail mid 1','tail mid 2','tail end','tail point'];
for(let i=0;i<5;i++){segment(tn[i],ts[i],ts[i+1],[2.12,2.8,2.94,2.05,1.12][i],[2.15,2.68,2.75,2.02,1.1][i],.42,['dark','fur','mane','silver','cream'][i],'');}
for(let i=0;i<4;i++)bones['tail_'+i][1]=ts[i];
// Use quieter textile/fur shades, with crisp controlled accents.
for(const [k,colors] of Object.entries({
 fur:'3d404a 4c5260 616c79 75818d 9faab0',dark:'222733 303846 414b58 586373 75818e',
 mane:'333943 424c59 596674 74818e 9ba7ae',silver:'5a6572 7b8792 929da4 b4bbbd d8d9d5',
 cream:'918679 a99c8b c8b9a5 e0d0b9 f0e1cb',cloth:'171d29 222c39 303e4d 46596a 697c8e',
 red:'502831 753b45 9a4e53 b86a6a db9290'}))palette[k]=colors.split(' ').map(x=>'#'+x);
// V6: continuous silhouettes, reduced hardware-like facial pieces, shorter neck.
const tune=(n,c,s,r)=>shape(n,c,s,r);
for(const p of parts){
 if(['head','jaw','ear_-1','ear_1'].includes(p.bone)){p.c[0]*=1.10;p.c[2]-=.48;p.s[0]*=1.10;}
}
for(const n of ['head','jaw','ear_-1','ear_1']){bones[n][1][0]*=1.10;bones[n][1][2]-=.48;}
tune('neck',[0,.08,25.5],[4.35,3.95,2.72],[0,0,0]);
tune('shoulder bridge',[0,.12,23.55],[8.45,4.7,2.55],[0,0,0]);
tune('waist',[0,.12,18.65],[6.42,4.65,4.5],[0,0,0]);
tune('ribcage',[0,.12,21.8],[7.25,4.65,5.5],[0,0,0]);
tune('chest blaze',[0,-2.216,20.7],[3.05,.026,6.62],[0,0,0]);
tune('abdomen blaze',[0,-2.206,17.98],[2.25,.020,.89],[0,0,0]);
tune('head volume',[0,.05,29.34],[8.085,5.55,6.1],[0,0,0]);
tune('brow bridge',[0,-2.705,29.71],[1.0,.045,1.03],[0,0,0]);
tune('muzzle root',[0,-2.91,27.60],[4.25,1.28,1.85],[-4,0,0]);
tune('muzzle tip',[0,-3.87,27.62],[3.26,1.36,1.44],[-4,0,0]);
tune('nose',[0,-4.57,27.94],[1.63,.27,.58],[3,0,0]);
tune('mouth shadow',[0,-3.56,26.76],[3.13,1.94,.12],[0,0,0]);
tune('jaw',[0,-3.45,26.44],[3.18,2.08,.47],[0,0,0]);
tune('mouth interior',[0,-3.51,26.75],[2.73,1.85,.06],[0,0,0]);
tune('tongue',[0,-3.82,26.79],[1.10,.94,.055],[0,0,0]);
for(const s of [-1,1]){
 tune('eye '+s,[s*1.98,-2.746,29.54],[2.50,.046,1.53],[0,0,0]);
 tune('brow '+s,[s*1.98,-2.767,30.35],[2.11,.045,.16],[0,s*4,0]);
 tune('lower eyelid '+s,[s*1.98,-2.757,28.75],[2.12,.031,.10],[0,0,0]);
 tune('upper canine '+s,[s*1.17,-4.05,26.89],[.22,.26,.27],[0,0,0]);
 tune('fang '+s,[s*1.18,-3.94,26.68],[.18,.20,.17],[0,0,0]);
 // All three ear segments share an actual rotated centerline; the inner ear is recessed into the front plane.
 const a=s*16*Math.PI/180,z0=32.75,x0=s*2.57,depth=.45;
 const ear=(n,t,w,d,l)=>tune(n,[x0+Math.sin(a)*t,depth,z0+Math.cos(a)*t],[w,d,l],[0,s*16,0]);
 ear('ear root '+s,.70,2.08,1.55,2.02);
 ear('ear upper '+s,1.92,1.30,1.29,1.60);
 ear('ear tip '+s,2.85,.65,1.02,.82);
 tune('inner ear '+s,[x0+Math.sin(a)*.83,depth-.781,z0+Math.cos(a)*.83],[1.10,.022,1.50],[0,s*16,0]);
 // Tailored vest lies in front of the underlying body rather than cutting across it.
 tune('vest front '+s,[s*2.39,-2.28,21.05],[1.52,.13,5.80],[0,0,0]);
 tune('vest side '+s,[s*3.65,.12,21.05],[.18,4.78,5.80],[0,0,0]);
 tune('lapel '+s,[s*1.80,-2.38,22.95],[.54,.09,2.78],[0,-s*13,0]);
 for(const n of ['thigh ','knee ','hock ','ankle ']){const p=part(n+s);p.s[0]*=1.13;p.s[1]*=1.07;}
}
// Fewer contrasting discontinuities: same material for adjacent crown locks.
for(const p of parts){if(p.name.startsWith('fringe lock')||p.name.startsWith('crown lock')){p.mat='mane';p.s[1]*=.88;}}
export const geometryCount=parts.length;
if(Object.keys(bones).length!==26||parts.length!==130)throw Error('V3 geometry count mismatch '+parts.length);

// Validate all data before allocating graphics resources.
const names=new Set();
for(const p of parts){
 if(names.has(p.name))throw Error('Duplicate mesh: '+p.name);names.add(p.name);
 if(!Array.isArray(p.rot)||p.rot.length!==3||!p.rot.every(Number.isFinite))throw Error('Invalid rotation: '+p.name);
 if(!Array.isArray(p.c)||p.c.length!==3||!p.c.every(Number.isFinite))throw Error('Invalid center: '+p.name);
 if(!Array.isArray(p.s)||p.s.length!==3||!p.s.every(x=>Number.isFinite(x)&&x>0))throw Error('Invalid dimensions: '+p.name);
 if(!Object.hasOwn(palette,p.mat)||!Object.hasOwn(bones,p.bone)||typeof p.detail!=='string')throw Error('Invalid material or bone: '+p.name);
}
