import assert from 'node:assert/strict';
import fs from 'node:fs';
import {test} from 'node:test';
test('one ground ray per rendered pose, with moving player angles and pulse semantics intact',()=>{
 const source=fs.readFileSync(new URL('../client.js',import.meta.url),'utf8');
 const begin=source.indexOf('let frameAim = null;'),end=source.indexOf('function pulse(key)',begin);
 assert(begin>=0&&end>begin);
 const neutral=source.split('\n').find(line=>line.startsWith('const neutral ='));
 new Function('assert',`let mode='solo',calls=0,paused=false,endShown=false,mapOpen=false,debugInput=null,debugUntil=0;
const document={hidden:false},keys=new Set(),p={x:0,y:0,angle:0},player=()=>p;
let pulses={fire:true,flashlight:true},selectedWeapon=null;
const mouse={active:true,x:10,y:20,down:false};
const touch={mx:0,my:0,aim:false,firing:false,stickFire:false,sprint:false};
const renderer={screenToWorld(x,y){calls++;return{x,y};}};
${neutral}
${source.slice(begin,end)}
sampleFrameAim();
const first=rawInput(true); assert(first.fire&&first.flashlight);
for(let i=0;i<15;i++){p.x=i*.25;const next=rawInput(true);assert(!next.fire&&!next.flashlight);assert(Math.abs(next.angle-Math.atan2(20,10-p.x))<1e-10);}
assert(calls===1);assert(frameAim.x===10&&frameAim.y===20);
mouse.x=35;sampleFrameAim();assert(calls===2&&frameAim.x===35);
touch.aim=true;touch.angle=.8;assert(rawInput(false).angle===.8);
mapOpen=true;assert(rawInput(false).mx===0&&!rawInput(false).fire);mapOpen=false;
mode='menu';sampleFrameAim();assert(calls===2&&frameAim===null);
mode='demo';sampleFrameAim();assert(calls===2);`)(assert);
});
