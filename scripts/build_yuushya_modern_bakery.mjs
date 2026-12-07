import fs from 'node:fs';
import {gzipSync,gunzipSync} from 'node:zlib';
import assert from 'node:assert/strict';
function build(){
 const palette=[], lookup=new Map(), cells=new Map(),size=[16,8,16];const assert=(b,m)=>{if(!b)throw Error(m)};
 const st=(Name,Properties={})=>{const p=Object.fromEntries(Object.entries(Properties).sort()),k=JSON.stringify([Name,p]);if(!lookup.has(k)){lookup.set(k,palette.length);palette.push(Object.keys(p).length?{Name,Properties:p}:{Name})}return lookup.get(k)};
 const put=(x,y,z,s)=>{assert(x>=0&&x<16&&y>=0&&y<8&&z>=0&&z<16,"bounds");cells.set(`${x},${y},${z}`,s)};
 const rect=(x1,x2,y,z1,z2,s)=>{for(let x=x1;x<=x2;x++)for(let z=z1;z<=z2;z++)put(x,y,z,s)};
 const Y="yuushya:",M="minecraft:",air=st(M+"air"),pave=st(Y+"smooth_stonetile"),tile=st(Y+"cut_tile"),white=st(Y+"white_worn_concrete",{facing:"north"}),gray=st(Y+"light_gray_worn_concrete",{facing:"north"}),slab=st(Y+"slab_smooth_stonetile",{type:"bottom"}),green=st(Y+"slab_green_concrete",{type:"bottom"}),wood=st(M+"stripped_spruce_log",{axis:"y"}),beam=st(M+"stripped_spruce_log",{axis:"x"}),oak=st(M+"spruce_slab",{type:"top",waterlogged:"false"}),oakBottom=st(M+"spruce_slab",{type:"bottom",waterlogged:"false"}),glass=st(M+"glass_pane",{east:"false",west:"false",north:"true",south:"true",waterlogged:"false"}),clear=st(M+"glass"),lantern=st(M+"sea_lantern"),seat=st("create:white_seat",{waterlogged:"false"});
 rect(0,15,0,0,15,pave);rect(1,12,0,3,13,tile);rect(13,15,0,4,13,st(M+"spruce_planks"));
 for(let y=1;y<=4;y++){for(let z=3;z<=13;z++){put(1,y,z,white);put(12,y,z,white)}for(let x=1;x<=12;x++){put(x,y,3,white);put(x,y,13,gray)}}
 for(let x of [1,5,8,12])for(let y=1;y<=4;y++)put(x,y,3,wood);
 for(let xs of [2,9])for(let j=0;j<3;j++)for(let y=1;y<=3;y++)put(xs+j,y,3,st(Y+"gray_windows_0",{facing:"north",pos:["left","middle","right"][j],ypos:["bottom","middle","top"][y-1],waterlogged:"false"}));
 for(let x of [6,7])for(let y=1;y<=2;y++)put(x,y,3,st(Y+"gray_windows_door",{facing:"north",half:y===1?"lower":"upper",hinge:x===6?"left":"right",open:"true",powered:"false"}));
 for(let x of [6,7])put(x,3,3,clear);
 for(let z=5;z<=10;z++)for(let y=1;y<=3;y++)put(12,y,z,z===5||z===10?wood:glass);
 for(let x=2;x<=11;x++)put(x,4,3,beam);
 rect(1,12,5,3,13,slab);rect(1,12,4,1,2,oakBottom);rect(1,12,4,0,0,green);
 for(let z=4;z<=13;z++)put(12,5,z,green);
 for(let x=2;x<=11;x++)put(x,5,13,green);
 for(let x of [3,6,9,11])for(let z of [5,9,12])put(x,5,z,lantern);
 // Long sales counter, separate employee aisle, product displays.
 for(let z=5;z<=9;z++){put(4,1,z,oak);if(z!==9)put(4,2,z,clear)}
 const jam=st(Y+"goods_shelf_jam",{facing:"west",form:"0",waterlogged:"false"}),snack=st(Y+"goods_shelf_snack",{facing:"east",form:"1",waterlogged:"false"}),milk=st(Y+"goods_shelf_milk",{facing:"north",waterlogged:"false"});
 put(2,1,5,snack);put(2,1,7,jam);put(2,1,9,snack);put(3,1,12,st(M+"smoker",{facing:"north",lit:"false"}));put(4,1,12,st(M+"smoker",{facing:"north",lit:"false"}));put(5,1,12,st(M+"crafting_table"));put(6,1,12,st(M+"barrel",{facing:"north",open:"false"}));put(7,1,12,st(M+"cauldron"));
 for(let y=1;y<=3;y++)put(11,y,12,st(Y+"refrigerator",{facing:"west",pos:["bottom","middle","top"][y-1],waterlogged:"false"}));
 put(9,1,12,milk);put(2,1,11,st(Y+"crate",{facing:"north"}));
 // Seating along glazed side, exterior pocket terrace.
 for(let z of [5,8]){put(10,1,z,oak);put(9,1,z,seat);put(11,1,z,seat)}
 for(let z of [6,10]){put(14,1,z,oak);put(14,1,z+1,seat)}
 for(let [x,z] of [[1,1],[12,1],[15,4],[15,13]])put(x,1,z,st(Y+"potted_bush",{facing:"north",waterlogged:"false"}));
 put(11,1,11,st(Y+"recycle_bin_0",{facing:"south",form:"0",waterlogged:"false"}));
 const nameAt=(x,y,z)=>palette[cells.get(`${x},${y},${z}`)??air].Name;
 const pass=(x,z)=>x>=0&&x<16&&z>=0&&z<16&&nameAt(x,0,z)!==M+"air"&&[1,2].every(y=>{let k=cells.get(`${x},${y},${z}`)??air;return k===air||(palette[k].Name===Y+"gray_windows_door"&&palette[k].Properties.open==="true")});
 const q=[[6,1]], seen=new Set(["6,1"]);for(let i=0;i<q.length;i++){const [x,z]=q[i];for(let [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]){let a=x+dx,b=z+dz,k=`${a},${b}`;if(!seen.has(k)&&pass(a,b)){seen.add(k);q.push([a,b])}}}
 const targets={entrance:[6,3],counter:[5,7],seating:[8,8],staff:[3,9],oven:[3,11],terrace:[13,6],rear_aisle:[8,11]};
 for(const [k,p] of Object.entries(targets))assert(seen.has(p.join(",")),"blocked "+k);
 for(let x=0;x<16;x++)for(let z=0;z<16;z++)assert(nameAt(x,0,z)!==M+"air","foundation");
 const blocks=[],counts={};for(let y=0;y<8;y++)for(let z=0;z<16;z++)for(let x=0;x<16;x++){let state=cells.get(`${x},${y},${z}`)??air;blocks.push({pos:[x,y,z],state});let n=palette[state].Name;if(state!==air)counts[n]=(counts[n]||0)+1;}
 // Deterministic big-endian Java structure NBT writer.
 const bytes=[],b=n=>bytes.push(n&255),i=n=>{b(n>>>24);b(n>>>16);b(n>>>8);b(n)},s=t=>{assert(/^[\x00-\x7f]*$/.test(t),"ASCII NBT keys/state");b(t.length>>>8);b(t.length);for(let c of t)b(c.charCodeAt(0))},tag=(t,n,f)=>{b(t);s(n);f()},list=(n,t,a,f)=>tag(9,n,()=>{b(t);i(a.length);for(let v of a)f(v)});
 b(10);s("");tag(3,"DataVersion",()=>i(3955));list("size",3,size,i);list("palette",10,palette,p=>{tag(8,"Name",()=>s(p.Name));if(p.Properties)tag(10,"Properties",()=>{for(let [k,v] of Object.entries(p.Properties))tag(8,k,()=>s(v));b(0)});b(0)});list("blocks",10,blocks,v=>{list("pos",3,v.pos,i);tag(3,"state",()=>i(v.state));b(0)});list("entities",10,[],()=>{});b(0);
 return {raw:bytes,report:{id:"yuushya_modern_bakery",size,non_air:Object.values(counts).reduce((a,b)=>a+b,0),unique_block_ids:Object.keys(counts).length,yuushya_unique:Object.keys(counts).filter(x=>x.startsWith(Y)).length,materials:counts,reachable_cells:seen.size,route_targets:targets,static_checks:{foundation:true,bounds:true,route:true,unique_positions:true},palette_source:"construction-library/blueprints/modern_convenience_store.nbt @ 671a388539949375c249c095bbc5855d181354cc (exact Yuushya states reused)",native_runtime:"not_run",visual_review:"not_run",status:"candidate"}};
}
const {raw,report}=build(); const data=Buffer.from(raw);const gz=gzipSync(data,{level:9});assert.deepEqual(gunzipSync(gz),data);const dir='projects/minecraft-buildings/library';fs.mkdirSync(dir,{recursive:true});fs.writeFileSync(dir+'/'+report.id+'.nbt',gz);fs.mkdirSync('showroom-qa/bakery',{recursive:true});fs.writeFileSync('showroom-qa/bakery/renovation-report.json',JSON.stringify(report,null,2)+'\n');console.log(JSON.stringify(report));
