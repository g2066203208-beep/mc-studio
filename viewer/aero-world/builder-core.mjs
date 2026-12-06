export const ID=/^[a-z0-9_.-]+:[a-z0-9_./-]+$/;
export const key=(x,y,z)=>[x,y,z].join(',');
export const phaseNames=['地基','一层墙体','二层楼板与墙体','屋顶','室内与庭院'];
export function validateCell(c){
 if(!c||!Array.isArray(c.pos)||c.pos.length!==3||!c.pos.every(n=>Number.isInteger(n)&&n>=0&&n<64)||typeof c.id!=='string'||!ID.test(c.id))throw Error('非法方块或坐标');
 const state=c.state??{};
 if(typeof state!=='object'||Array.isArray(state)||Object.entries(state).some(([k,v])=>!(/^[a-z0-9_]+$/).test(k)||typeof v!=='string'||!(/^[a-z0-9_-]+$/).test(v)))throw Error('非法方块属性');
 return {pos:[...c.pos],id:c.id,state:{...state}};
}
export class World{
 constructor(){this.cells=new Map();this.undoStack=[];this.redoStack=[];}
 apply(cells,record=true){
  if(cells.length>32768)throw Error('施工批次过大');
  const staged=new Map();
  for(const c of cells){const clean=validateCell(c);staged.set(key(...clean.pos),clean);}
  const before=[];for(const [k,c] of staged){before.push(this.cells.get(k)||{pos:c.pos,id:'minecraft:air',state:{}});if(c.id==='minecraft:air')this.cells.delete(k);else this.cells.set(k,c);}
  if(record&&staged.size){this.undoStack.push({before,after:[...staged.values()]});if(this.undoStack.length>100)this.undoStack.shift();this.redoStack=[];}
 }
 undo(){const a=this.undoStack.pop();if(a){this.apply(a.before,false);this.redoStack.push(a);}return !!a;}
 redo(){const a=this.redoStack.pop();if(a){this.apply(a.after,false);this.undoStack.push(a);}return !!a;}
 export(){return {schema:1,type:'AEROWORLD_HOUSE_TEMPLATE',minecraft:'1.21.1',blocks:[...this.cells.values()].sort((a,b)=>a.pos[1]-b.pos[1]||a.pos[2]-b.pos[2]||a.pos[0]-b.pos[0])};}
 load(data){if(data?.type!=='AEROWORLD_HOUSE_TEMPLATE'||data.schema!==1||!Array.isArray(data.blocks)||data.blocks.length>32768)throw Error('不支持的模板');const next=new World();next.apply(data.blocks,false);this.cells=next.cells;this.undoStack=[];this.redoStack=[];}
}
export function housePlan(){
 const phases=phaseNames.map(()=>[]);
 const add=(p,x,y,z,id,state={})=>phases[p].push({pos:[x,y,z],id:'minecraft:'+id,state});
 const fill=(p,x1,x2,y,z1,z2,id,state={})=>{for(let x=x1;x<=x2;x++)for(let z=z1;z<=z2;z++)add(p,x,y,z,id,state);};
 fill(0,4,17,0,4,15,'stone_bricks');fill(0,5,16,1,5,14,'spruce_planks');
 for(let y=1;y<=4;y++)for(let x=4;x<=17;x++)for(let z=4;z<=15;z++){
  if(x!==4&&x!==17&&z!==4&&z!==15)continue;
  if(z===4&&x===10&&y<=2)continue;
  const window=(y===2||y===3)&&((z===4||z===15)?[7,8,13,14].includes(x):[8,9,11,12].includes(z));
  add(1,x,y,z,window?'glass':((x===4||x===17)&&(z===4||z===15)?'stripped_spruce_log':'bricks'),!window&&(x===4||x===17)&&(z===4||z===15)?{axis:'y'}:{});
 }
 fill(2,4,17,5,4,15,'spruce_planks');
 for(let y=6;y<=9;y++)for(let x=4;x<=17;x++)for(let z=4;z<=15;z++){
  if(x!==4&&x!==17&&z!==4&&z!==15)continue;
  const win=(y===7||y===8)&&((z===4||z===15)?[7,8,13,14].includes(x):[8,9,11,12].includes(z));
  add(2,x,y,z,win?'glass':'white_terracotta');
 }
 for(let i=0;i<7;i++){const a=3+i,b=18-i;if(a>b)break;for(let z=3;z<=16;z++){add(3,a,10+i,z,'spruce_stairs',{facing:'east',half:'bottom',shape:'straight',waterlogged:'false'});if(a!==b)add(3,b,10+i,z,'spruce_stairs',{facing:'west',half:'bottom',shape:'straight',waterlogged:'false'});}for(let x=a+1;x<b;x++){add(3,x,10+i,4,'spruce_planks');add(3,x,10+i,15,'spruce_planks');}}
 for(let z=3;z<=16;z++)for(let x=10;x<=11;x++)add(3,x,17,z,'spruce_planks');
 for(let z=0;z<4;z++)for(let x=9;x<=11;x++)add(4,x,0,z,'cobblestone');
 for(let i=0;i<4;i++){add(4,15,2+i,6+i,'spruce_stairs',{facing:'south',half:'bottom',shape:'straight',waterlogged:'false'});add(4,15,5,6+i,'air');}
 add(4,10,1,4,'spruce_door',{facing:'north',half:'lower',hinge:'left',open:'false',powered:'false'});add(4,10,2,4,'spruce_door',{facing:'north',half:'upper',hinge:'left',open:'false',powered:'false'});
 add(4,6,2,6,'crafting_table');add(4,7,2,6,'furnace',{facing:'south',lit:'false'});add(4,8,2,6,'chest',{facing:'south',type:'single',waterlogged:'false'});
 return phases;
}
export function functionText(data){const w=new World();w.load(data);return w.export().blocks.map(({pos,id,state})=>'setblock '+pos.map(n=>'~'+(n||'')).join(' ')+' '+id+(Object.keys(state).length?'['+Object.entries(state).map(([k,v])=>k+'='+v).join(',')+']':'')).join('\n')+'\n';}
