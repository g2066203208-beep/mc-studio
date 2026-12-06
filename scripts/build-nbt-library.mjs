import {catalog} from '../viewer/aero-world/showroom-catalog.mjs';
import fs from 'node:fs';import {gzipSync} from 'node:zlib';
const bytes=[],buf=n=>Buffer.alloc(n),b=n=>bytes.push(Buffer.from([n])),i=n=>{const a=buf(4);a.writeInt32BE(n);bytes.push(a);},s=v=>{const a=Buffer.from(v,'utf8'),h=buf(2);h.writeUInt16BE(a.length);bytes.push(h,a);},tag=(type,name,write)=>{b(type);s(name);write();},list=(name,type,items,write)=>tag(9,name,()=>{b(type);i(items.length);items.forEach(write);});
const out='viewer/aero-world/blueprints';fs.mkdirSync(out,{recursive:true});
for(const h of catalog){
 bytes.length=0;const palette=[],keys=new Map(),blocks=h.data.blocks.map(c=>{const k=JSON.stringify([c.id,Object.entries(c.state).sort()]);if(!keys.has(k)){keys.set(k,palette.length);palette.push(c);}return {...c,index:keys.get(k)};});
 b(10);s('');tag(3,'DataVersion',()=>i(3955));list('size',3,h.dimensions,i);
 list('palette',10,palette,c=>{tag(8,'Name',()=>s(c.id));if(Object.keys(c.state).length)tag(10,'Properties',()=>{for(const [k,v] of Object.entries(c.state))tag(8,k,()=>s(v));b(0);});b(0);});
 list('blocks',10,blocks,c=>{list('pos',3,c.pos,i);tag(3,'state',()=>i(c.index));b(0);});list('entities',10,[],()=>{});b(0);
 fs.writeFileSync(out+'/'+h.id+'.nbt',gzipSync(Buffer.concat(bytes)));
}
fs.copyFileSync('projects/aerogarage-townscape/pack/data/aerogarage/structure/townscape_20261206.nbt',out+'/townscape.nbt');
console.log('Built 3 standard structure NBT files and copied original native townscape NBT unchanged');
