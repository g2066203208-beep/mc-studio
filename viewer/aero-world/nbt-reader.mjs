// Java Edition structure NBT reader. Big-endian, gzip or raw; never executes file contents.
export async function readStructure(input){
 let data=input instanceof Uint8Array?input:new Uint8Array(input);
 if(data[0]===31&&data[1]===139){
  const reader=new Blob([data]).stream().pipeThrough(new DecompressionStream('gzip')).getReader();
  const chunks=[];let total=0;
  while(true){const {done,value}=await reader.read();if(done)break;total+=value.length;if(total>64*1024*1024){await reader.cancel();throw Error('NBT too large');}chunks.push(value);}
  data=new Uint8Array(total);let i=0;for(const c of chunks){data.set(c,i);i+=c.length;}
 }
 const v=new DataView(data.buffer,data.byteOffset,data.byteLength);let p=0;
 const take=n=>{if(n<0||p+n>data.length)throw Error('Truncated NBT');const at=p;p+=n;return at;};
 const byte=()=>v.getUint8(take(1)),short=()=>v.getUint16(take(2)),int=()=>v.getInt32(take(4)),str=()=>new TextDecoder().decode(data.subarray(...(()=>{const n=short(),a=take(n);return [a,a+n];})()));
 const length=()=>{const n=int();if(n<0||n>4000000)throw Error('NBT collection too large');return n;};
 function read(t,depth=0){if(depth>64)throw Error('NBT depth');switch(t){
 case 1:return v.getInt8(take(1));case 2:return v.getInt16(take(2));case 3:return int();case 4:return v.getBigInt64(take(8));case 5:return v.getFloat32(take(4));case 6:return v.getFloat64(take(8));case 7:return data.slice(...(()=>{const n=length(),a=take(n);return [a,a+n];})());case 8:return str();
 case 9:{const type=byte(),n=length();if(type===0&&n)throw Error('Invalid list');return Array.from({length:n},()=>read(type,depth+1));}
 case 10:{const obj=Object.create(null);for(let k=0;k<1000000;k++){const type=byte();if(!type)return obj;const name=str();obj[name]=read(type,depth+1);}throw Error('NBT compound too large');}
 case 11:return Array.from({length:length()},()=>int());case 12:return Array.from({length:length()},()=>v.getBigInt64(take(8)));default:throw Error('Unknown NBT tag '+t);}}
 if(byte()!==10)throw Error('Not a Java structure NBT');str();const root=read(10);
 const palette=root.palette||root.palettes?.[0];if(!Array.isArray(palette)||!Array.isArray(root.blocks)||!Array.isArray(root.size)||root.size.length!==3)throw Error('Not a Minecraft structure');
 const blocks=root.blocks.map(b=>{const s=palette[b.state];if(!s||!Array.isArray(b.pos)||b.pos.length!==3||!b.pos.every((n,i)=>Number.isInteger(n)&&n>=0&&n<root.size[i]))throw Error('Invalid block index or position');return {id:s.Name,state:s.Properties||{},pos:b.pos,nbt:b.nbt};}).filter(b=>!['minecraft:air','minecraft:cave_air','minecraft:void_air','minecraft:structure_void'].includes(b.id));
 return {dimensions:root.size,blocks,dataVersion:root.DataVersion,entityCount:root.entities?.length||0,blockEntityCount:blocks.filter(b=>b.nbt).length};
}
export function materials(blocks){const m=new Map();for(const b of blocks)m.set(b.id,(m.get(b.id)||0)+1);return [...m].map(([id,count])=>({id,count})).sort((a,b)=>b.count-a.count||a.id.localeCompare(b.id));}
