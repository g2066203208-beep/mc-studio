// Typed NBT patcher: preserve unedited block entities, entities, palette and tags.
const enc=new TextEncoder(),dec=new TextDecoder();
export async function patchStructure(input,edits){
 let a=input instanceof Uint8Array?input:new Uint8Array(input);
 if(a[0]===31&&a[1]===139)a=new Uint8Array(await new Response(new Blob([a]).stream().pipeThrough(new DecompressionStream('gzip'))).arrayBuffer());
 let p=0;const v=new DataView(a.buffer,a.byteOffset,a.byteLength);
 const take=n=>{if(n<0||p+n>a.length)throw Error('Invalid NBT');const x=p;p+=n;return x;};
 const byte=()=>v.getUint8(take(1)),i32=()=>v.getInt32(take(4)),u16=()=>v.getUint16(take(2)),str=()=>dec.decode(a.subarray(...(()=>{const n=u16(),i=take(n);return [i,i+n]})()));
 function read(t,d=0){if(d>64)throw Error('NBT depth');let value;switch(t){
 case 1:case 2:case 3:case 4:case 5:case 6:{const n=[0,1,2,4,8,4,8][t],i=take(n);value=a.slice(i,i+n);break;}
 case 7:case 11:case 12:{const n=i32(),size=t===7?1:t===11?4:8,i=take(n*size);value={n,bytes:a.slice(i,i+n*size)};break;}
 case 8:value=str();break;
 case 9:{const type=byte(),n=i32();if(n<0||n>4000000)throw Error('NBT length');value={type,items:Array.from({length:n},()=>read(type,d+1))};break;}
 case 10:{value=new Map();for(let k=byte();k;k=byte()){const name=str();value.set(name,read(k,d+1));}break;}
 default:throw Error('NBT tag '+t);}
 return {t,value};}
 if(byte()!==10)throw Error('Not a structure NBT');const name=str(),root=read(10).value;
 const rawInt=n=>{const b=new Uint8Array(4);new DataView(b.buffer).setInt32(0,n);return b;};
 const integer=n=>({t:3,value:rawInt(n)}),string=s=>({t:8,value:s}),compound=entries=>({t:10,value:new Map(entries)}),list=(type,items)=>({t:9,value:{type,items}});
 const num=t=>new DataView(t.value.buffer,t.value.byteOffset,4).getInt32(0);
 const palette=root.get('palette')?.value.items,blocks=root.get('blocks')?.value.items,size=root.get('size')?.value.items.map(num);
 if(!palette||!blocks||!size||root.has('palettes'))throw Error('Unsupported structure palette');
 const ids=new Map(palette.map((c,i)=>[JSON.stringify([c.value.get('Name').value,[...(c.value.get('Properties')?.value||[])].map(([k,v])=>[k,v.value]).sort()]),i]));
 const cells=new Map(blocks.map(b=>[b.value.get('pos').value.items.map(num).join(','),b]));
 for(const [key,block] of Object.entries(edits)){
  const pos=key.split(',').map(Number);if(pos.length!==3||pos.some((n,i)=>!Number.isInteger(n)||n<0||n>=size[i]))throw Error('Outside blueprint');
  if(!block){cells.delete(key);continue;}
  const props=Object.entries(block.state||{}).sort(),pk=JSON.stringify([block.id,props]);let i=ids.get(pk);
  if(i===undefined){i=palette.length;const tags=[['Name',string(block.id)]];if(props.length)tags.push(['Properties',compound(props.map(([k,v])=>[k,string(v)]))]);palette.push(compound(tags));ids.set(pk,i);}
  const old=cells.get(key), oldID=old&&palette[num(old.value.get('state'))].value.get('Name').value;
  const tags=[['pos',list(3,pos.map(integer))],['state',integer(i)]];
  if(block.keepEntity&&oldID===block.id&&old.value.has('nbt'))tags.push(['nbt',old.value.get('nbt')]);
  cells.set(key,compound(tags));
 }
 // Air explicitly clears excavated blocks when the structure is placed.
 const airKey=JSON.stringify(['minecraft:air',[]]);let air=ids.get(airKey);if(air===undefined){air=palette.length;palette.push(compound([['Name',string('minecraft:air')]]));}
 for(const [key,block] of Object.entries(edits))if(!block)cells.set(key,compound([['pos',list(3,key.split(',').map(Number).map(integer))],['state',integer(air)]]));
 root.set('blocks',list(10,[...cells.values()]));
 const chunks=[],b=n=>chunks.push(Uint8Array.of(n)),i=n=>chunks.push(rawInt(n)),s=t=>{const q=enc.encode(t);if(q.length>65535)throw Error('NBT string');chunks.push(Uint8Array.of(q.length>>8,q.length&255),q)};
 function write(tag){const {t,value:x}=tag;if(t>=1&&t<=6)chunks.push(x);else if([7,11,12].includes(t)){i(x.n);chunks.push(x.bytes);}else if(t===8)s(x);else if(t===9){b(x.type);i(x.items.length);x.items.forEach(write);}else if(t===10){for(const [k,v] of x){b(v.t);s(k);write(v);}b(0);}}
 b(10);s(name);write({t:10,value:root});return new Uint8Array(await new Response(new Blob(chunks).stream().pipeThrough(new CompressionStream('gzip'))).arrayBuffer());
}
export function applyEdits(base,edits){const blocks=new Map(base.blocks.map(b=>[b.pos.join(','),b]));for(const [key,b] of Object.entries(edits)){if(b){const old=blocks.get(key), value={id:b.id,state:b.state,pos:key.split(',').map(Number)};if(b.keepEntity&&old?.id===b.id&&old.nbt)value.nbt=old.nbt;blocks.set(key,value);}else blocks.delete(key);}const result=[...blocks.values()];return {...base,blocks:result,blockEntityCount:result.filter(b=>b.nbt).length};}
