import fs from 'node:fs';import {readStructure} from '../viewer/aero-world/nbt-reader.mjs';
const root='viewer/aero-world',m=JSON.parse(fs.readFileSync('projects/instance-cloud-20261206/mod-manifest.json')),index=JSON.parse(fs.readFileSync(root+'/blueprints/catalog.json')),audit=JSON.parse(fs.readFileSync('asset-report/asset-audit.json'));
const all=[],byId=new Map(),byProject=new Map();
function nested(j){return [...(j.mods||[]),...(j.embedded_jars||[]).flatMap(nested)]}
for(const j of m.jars){const mods=nested(j),up=j.download.upstream_record||{},u=new URL(j.download.url);if(u.protocol!=='https:'||j.download.status!=='verified')throw Error('Unverified source '+j.file_name);
 const provider=up.provider,primary=(j.mods||[])[0],page=provider==='Modrinth'?'https://modrinth.com/mod/'+up.project_id+'/version/'+up.id:primary?.homepage||null;
 const item={file:j.file_name,name:primary?.name||j.file_name,version:primary?.version||up.version||'',size:j.size_bytes,sha256:j.sha256,download:j.download.url,homepage:primary?.homepage||page,provider,page,ids:mods.map(x=>x.id),requires:[...new Set(mods.flatMap(x=>(x.dependencies||[]).filter(d=>d.type==='required').map(d=>d.modId)))],publisherRequires:(up.dependencies||[]).filter(d=>d.dependency_type==='required').map(d=>String(d.project_id))};
 all.push(item);for(const id of item.ids){if(!byId.has(id))byId.set(id,item)}if(up.project_id)byProject.set(String(up.project_id),item);
}
const owners=JSON.parse(fs.readFileSync(root+'/prepared/namespace-owners.json'));
for(const entry of index){const n=await readStructure(fs.readFileSync(root+'/blueprints/'+entry.id+'.nbt'));const counts={};for(const b of n.blocks){const ns=b.id.split(':')[0];if(ns!=='minecraft')counts[ns]=(counts[ns]||0)+1;}
 const files=new Map(),unresolved=[];for(const [ns,count] of Object.entries(counts)){const candidates=(owners[ns]||[]).map(name=>all.find(x=>x.file===name)).filter(Boolean);const item=candidates.find(x=>x.ids.includes(ns))||candidates[0]||byId.get(ns);if(!item){unresolved.push(ns);continue;}if(!files.has(item.file))files.set(item.file,{...item,blocks:0,namespaces:[],direct:true});const f=files.get(item.file);f.blocks+=count;f.namespaces.push(ns);}
 const queue=[...files.values()];for(let i=0;i<queue.length;i++){const f=queue[i];for(const dep of [...f.requires.map(id=>({id,item:byId.get(id)})),...f.publisherRequires.map(id=>({id,item:byProject.get(id)}))]){if(['minecraft','neoforge','java'].includes(dep.id)||!dep.item||files.has(dep.item.file))continue;const row={...dep.item,blocks:0,namespaces:[],direct:false};files.set(row.file,row);queue.push(row)}}
 entry.mods=[...files.values()].sort((a,b)=>Number(b.direct)-Number(a.direct)||b.blocks-a.blocks);entry.unresolvedNamespaces=unresolved;
}
fs.writeFileSync(root+'/blueprints/catalog.json',JSON.stringify(index,null,2));fs.writeFileSync(root+'/prepared/mod-downloads.json',JSON.stringify({minecraft:m.minecraft||'1.21.1',loader:'NeoForge 21.1.268',jars:all},null,2));
console.log('BLUEPRINT_MOD_REQUIREMENTS',JSON.stringify(index.map(x=>({id:x.id,mods:x.mods.map(m=>({name:m.name,blocks:m.blocks,direct:m.direct})),unresolved:x.unresolvedNamespaces}))));
