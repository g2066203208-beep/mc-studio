import * as THREE from 'three';
import {ModResourceLoader} from './showroom-resources.js';
import {readStructure} from './nbt-reader.mjs';
import {visualPlan} from './structure-render-plan.mjs';
const assets=new ModResourceLoader();
document.querySelector('#jars').onchange=async e=>{try{const r=await assets.addFiles([...e.target.files]);window.__preparedInput=r;}catch(e){window.__prepareError=e.message;}};
const idKey=c=>c.id+'|'+JSON.stringify(Object.entries(c.state||{}).sort(([a],[b])=>a.localeCompare(b)));
function texData(t){const c=document.createElement('canvas');c.width=t.image.width;c.height=t.image.height;c.getContext('2d').drawImage(t.image,0,0);return c.toDataURL('image/png');}
const textures={},models={},failures={},invisible={};
async function shape(c){const k=idKey(c);if(k in models||k in failures)return;const group=await assets.buildShape(c.id,c.state);if(!group){failures[k]=c.id;return;}if(group.userData.intentionalBlank){models[k]=[];invisible[k]='original empty model';return;}group.updateMatrixWorld(true);
 const parts=[],mats=new Map();group.traverse(o=>{if(!o.isMesh)return;const g=o.geometry,p=g.getAttribute('position'),uv=g.getAttribute('uv'),normal=g.getAttribute('normal'),m=o.material;if(!m.map||!p||!uv||!normal)return;const texture=m.map.uuid;
 if(!(texture in textures))textures[texture]=texData(m.map);
 const material={texture,color:m.color.getHex(),transparent:m.transparent,alphaTest:m.alphaTest,side:m.side};const key=JSON.stringify(material);if(!mats.has(key))mats.set(key,{material,p:[],n:[],uv:[]});const a=mats.get(key),v=new THREE.Vector3(),nv=new THREE.Vector3(),nm=new THREE.Matrix3().getNormalMatrix(o.matrixWorld);
 for(let i=0;i<p.count;i++){v.fromBufferAttribute(p,i).applyMatrix4(o.matrixWorld);nv.fromBufferAttribute(normal,i).applyMatrix3(nm).normalize();a.p.push(...v.toArray());a.n.push(...nv.toArray());a.uv.push(uv.getX(i),uv.getY(i));}});
 for(const a of mats.values())parts.push(a);
 if(!parts.length)failures[k]=c.id;else models[k]=parts;
}
async function diagnostic(c){const bs=await assets.json(c.id,'blockstates');const vars=await assets.variants(c.id,c.state);return {id:c.id,state:c.state,blockstate:bs,variants:await Promise.all(vars.map(async v=>({v,raw:await assets.json(v.model,'models',c.id.split(':')[0]),resolved:await assets.model(v.model,new Set(),c.id.split(':')[0])}))),related:assets.archives.flatMap(a=>Object.keys(a.zip.files).filter(p=>p.startsWith('assets/')&&p.includes(c.id.split(':')[1])&&!p.endsWith('/')).slice(0,40)).slice(0,80)};}
window.__prepareModels=async (ids,onlyVanilla=false)=>{const report=[],structures=[];
for(const id of ids){const n=await readStructure(await fetch('./blueprints/'+id+'.nbt').then(r=>r.arrayBuffer()));if(onlyVanilla)n.blocks=n.blocks.filter(c=>c.id.startsWith('minecraft:'));const plan=visualPlan(n.blocks);structures.push({id,n,plan});for(const c of plan.blocks)await shape(c);for(const c of n.blocks)await shape(c);}
const byState=new Map();
for(const {n} of structures){const coords=new Map(n.blocks.map(c=>[c.pos.join(','),c]));for(const c of n.blocks){
 const key=idKey(c);if(models[key])continue;
 if(!byState.has(key))byState.set(key,[]);
 const [x,y,z]=c.pos,part=c.state.pos;
 const other=coords.get([x,y+(part==='bottom'?1:-1),z].join(','));
 const valid=c.id.startsWith('yuushya:')&&['top','bottom'].includes(part)&&other?.id===c.id&&other.state.pos==='middle'&&other.state.facing===c.state.facing&&!!models[idKey(other)];
 byState.get(key).push(valid);
}}
for(const [k,checks] of byState){if(checks.length&&checks.every(Boolean)){const [id]=k.split('|');const state=Object.fromEntries(JSON.parse(k.slice(id.length+1)));const variants=await assets.variants(id,state);if(variants.length&&variants.every(v=>v.model==='yuushya:extra_building_material/blank')){models[k]=[];invisible[k]='original multiblock placeholder';delete failures[k];}}}
for(const {id,n} of structures){const missing=n.blocks.filter(c=>!models[idKey(c)]);const blank=n.blocks.filter(c=>invisible[idKey(c)]);report.push({id,count:n.blocks.length,missing:missing.length,intentionalInvisible:blank.length,missingIds:[...new Set(missing.map(c=>c.id))]});}
 const repairs=structures.flatMap(({id,plan})=>plan.repairs.map(p=>{const c=plan.blocks.find(c=>c.pos.join(',')===p.pos.join(','));return {...p,blueprint:id,geometry:models[idKey(c)]?.length||0};}));if(repairs.some(r=>r.geometry===0))throw Error('Recovered multiblock model has no visible geometry');console.log('MULTIBLOCK_REPAIRS',JSON.stringify(repairs));
 const specialStates=structures.flatMap(({id,n})=>n.blocks.filter(c=>c.id==='yuushya:refrigerator'||c.id.endsWith('_bed')||c.id.endsWith('_wall_sign')).map(c=>({blueprint:id,id:c.id,pos:c.pos,state:c.state,blank:!!invisible[idKey(c)],geometry:models[idKey(c)]?.length||0})));const diagnostics=[];const seen=new Set();for(const {id,n} of structures){for(const c of n.blocks){if(!models[idKey(c)]&&!seen.has(c.id)){seen.add(c.id);diagnostics.push(await diagnostic(c));}}}
 const namespaceOwners={};for(const a of assets.archives){const file=a.name.split('!/')[0];for(const key of Object.keys(a.zip.files)){const match=key.match(/^assets\/([^/]+)\/blockstates\/[^/].*\.json$/);if(!match)continue;const ns=match[1];if(!namespaceOwners[ns])namespaceOwners[ns]=new Set();namespaceOwners[ns].add(file);}}
 return {schema:1,models,textures,report,diagnostics,specialStates,resourceIds:assets.catalog.size,namespaceOwners:Object.fromEntries(Object.entries(namespaceOwners).map(([ns,files])=>[ns,[...files]]))};};
