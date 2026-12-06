import {World,functionText} from './builder-core.mjs';
const stair=(facing,half='bottom')=>({facing,half,shape:'straight',waterlogged:'false'});
const slab=(type='bottom')=>({type,waterlogged:'false'});
const log=(axis='y')=>({axis});
function createHouse(options){
 const {w,d,floors,wall,upper,frame,roof,roofBlock,foundation,porch,chimney,shop}=options;
 const cells=new World(),b=[];
 const put=(x,y,z,id,state={})=>b.push({pos:[x,y,z],id:id.includes(':')?id:'minecraft:'+id,state});
 const rect=(x1,x2,y,z1,z2,id,state={})=>{for(let x=x1;x<=x2;x++)for(let z=z1;z<=z2;z++)put(x,y,z,id,state);};
 const L=4,R=L+w-1,F=5,B=F+d-1,H=floors*4+1,mid=Math.floor((L+R)/2);
 rect(1,R+3,0,1,B+3,'moss_block');
 rect(L-1,R+1,0,F-1,B+1,foundation);
 rect(mid-1,mid+1,0,1,F-1,'stone_bricks');
 rect(L,R,1,F,B,foundation);
 for(let floor=0;floor<floors;floor++){
  const base=2+floor*4;
  rect(L+1,R-1,base-1,F+1,B-1,'spruce_planks');
  for(let y=base;y<base+4;y++)for(let x=L;x<=R;x++)for(let z=F;z<=B;z++){
    if(x!==L&&x!==R&&z!==F&&z!==B)continue;
    const corner=(x===L||x===R)&&(z===F||z===B);
    if(corner){put(x,y,z,frame,log());continue;}
    if(floor===0&&z===F&&x===mid&&y<base+2){put(x,y,z,'spruce_door',{facing:'north',half:y===base?'lower':'upper',hinge:'left',open:'false',powered:'false'});continue;}
    const window=y===base+1||y===base+2;
    const frontWindow=(z===F||z===B)&&((x>=L+2&&x<=L+3)||(x>=R-3&&x<=R-2)||(floor>0&&x===mid));
    const sideWindow=(x===L||x===R)&&z>=F+2&&z<=B-2&&((z-F)%4<2);
    if(window&&(frontWindow||sideWindow)){put(x,y,z,'glass');continue;}
    put(x,y,z,floor?upper:wall);
  }
  if(floor>0){for(let x=L+1;x<R;x++)put(x,base-1,F,frame,log('x'));}
  for(const x of [L+2,R-3]){for(const z of [F-1,B+1])for(let dx=0;dx<2;dx++)put(x+dx,base,z,'spruce_slab',slab('top'));}
  if(floor<floors-1){
    for(let i=0;i<4;i++){put(R-2,base+i,F+2+i,'spruce_stairs',stair('south'));put(R-2,base+3,F+2+i,'air');}
  }
 }
 const roofY=H+1;
 for(let z=F-1;z<=B+1;z++){
  for(let i=0;i<=Math.floor((R-L+2)/2);i++){
   const x1=L-1+i,x2=R+1-i;if(x1>x2)break;
   if(x1===x2){put(x1,roofY+i,z,roofBlock);continue;}
   put(x1,roofY+i,z,roof,stair('east'));put(x2,roofY+i,z,roof,stair('west'));
   if(z===F||z===B)for(let x=x1+1;x<x2;x++)put(x,roofY+i,z,upper);
  }
 }
 if(chimney){const x=R-2,z=B-2;for(let y=H-1;y<=roofY+Math.floor(w/2)+1;y++)put(x,y,z,'bricks');put(x,roofY+Math.floor(w/2)+2,z,'brick_slab',slab());}
 rect(mid-1,mid+1,1,F-2,F-1,'stone_brick_slab',slab());
 if(porch){for(const x of [mid-2,mid+2])for(let y=2;y<=4;y++)put(x,y,F-2,frame,log());for(let x=mid-2;x<=mid+2;x++)for(let z=F-3;z<=F-1;z++)put(x,5,z,'spruce_slab',slab('top'));}
 for(let x=L+1;x<R;x++){if(x===mid)continue;put(x,2,B-1,'spruce_slab',slab('top'));}
 put(L+1,2,F+2,'crafting_table');put(L+2,2,B-1,'furnace',{facing:'north',lit:'false'});put(L+3,2,B-1,'barrel',{facing:'up',open:'false'});
 if(shop){for(let x=L+1;x<R;x++)put(x,2,F+3,'polished_andesite');}
 for(const x of [L-2,R+2])for(const z of [F+1,B-1]){put(x,1,z,'oak_leaves',{distance:'7',persistent:'true',waterlogged:'false'});}
 cells.apply(b,false);return cells.export();
}
const designs=[
 {id:'cottage',name:'林间小屋',tag:'乡村住宅',desc:'深色坡屋顶、橡木骨架与石基座。',w:9,d:9,floors:1,wall:'white_terracotta',upper:'white_terracotta',frame:'stripped_spruce_log',roof:'dark_oak_stairs',roofBlock:'dark_oak_planks',foundation:'cobblestone',porch:true,chimney:true,shop:false},
 {id:'townhouse',name:'红砖街区住宅',tag:'双层住宅',desc:'红砖底层、浅色上层、连续木窗与双层起居空间。',w:13,d:11,floors:2,wall:'bricks',upper:'white_terracotta',frame:'stripped_spruce_log',roof:'spruce_stairs',roofBlock:'spruce_planks',foundation:'stone_bricks',porch:false,chimney:true,shop:false},
 {id:'workshop',name:'工业街角工坊',tag:'商业建筑',desc:'安山岩基座、砖墙、宽窗及室内工作柜台。',w:15,d:10,floors:1,wall:'bricks',upper:'bricks',frame:'stripped_dark_oak_log',roof:'deepslate_tile_stairs',roofBlock:'deepslate_tiles',foundation:'polished_andesite',porch:true,chimney:true,shop:true}
];
export const catalog=designs.map(d=>{const data=createHouse(d);const max=[0,0,0];for(const b of data.blocks)for(let i=0;i<3;i++)max[i]=Math.max(max[i],b.pos[i]);return {...d,data,dimensions:max.map(v=>v+1),count:data.blocks.length};});
export function buildFunction(id){const h=catalog.find(x=>x.id===id);if(!h)throw Error('Unknown house');return functionText(h.data);}
