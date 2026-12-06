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

const names={cottage:['林间小屋','住宅'],townhouse:['红砖双层住宅','住宅'],workshop:['工业街角工坊','工坊'],townscape:['老公寓与便利店','街区']};
const extrasDir='projects/minecraft-buildings/library';
const extraMeta={};
if(fs.existsSync(extrasDir)){
 for(const filename of fs.readdirSync(extrasDir).filter(s=>s.endsWith('.nbt')).sort()){
  const id=filename.slice(0,-4);if(!/^[a-z0-9][a-z0-9_-]{0,63}$/.test(id)||names[id])throw Error('Invalid or duplicate blueprint ID '+id);
  const metaPath=extrasDir+'/'+id+'.json';const meta=fs.existsSync(metaPath)?JSON.parse(fs.readFileSync(metaPath,'utf8')):{};
  names[id]=[String(meta.name||id),String(meta.tag||'建筑')];extraMeta[id]=meta;
  fs.copyFileSync(extrasDir+'/'+filename,out+'/'+filename);
 }
}
const {readStructure}=await import('../viewer/aero-world/nbt-reader.mjs');
const entries=[];
for(const [id,[name,tag]] of Object.entries(names)){
 const n=await readStructure(fs.readFileSync(out+'/'+id+'.nbt'));const namespaces=[...new Set(n.blocks.map(c=>c.id.split(':')[0]))].sort();
 entries.push({id,name,tag:tag+(namespaces.some(ns=>ns!=='minecraft')?' · Mod':''),count:n.blocks.length,dimensions:n.dimensions,namespaces,blockEntities:n.blockEntityCount,dataVersion:n.dataVersion,thumbnail:id==='townscape'?'townscape.jpg':id+'-0.webp'});
}
fs.writeFileSync(out+'/catalog.json',JSON.stringify(entries,null,2));console.log('BLUEPRINT_CATALOG',JSON.stringify(entries));
