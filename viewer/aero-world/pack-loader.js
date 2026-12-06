// Fetch original publisher archives directly to the user's browser. Nothing is mirrored.
const hex=b=>Array.from(new Uint8Array(b),x=>x.toString(16).padStart(2,'0')).join('');
async function digest(bytes,algorithm){return hex(await crypto.subtle.digest(algorithm,bytes));}
async function json(url){const r=await fetch(url,{credentials:'omit'});if(!r.ok)throw Error('HTTP '+r.status+' '+url);return r.json();}
const cacheName='aeroworld-exact-pack-v1';
const loaded=new WeakMap();
async function fetchArchive(entry,signal){
 const algorithm=entry.sha256?'SHA-256':'SHA-1',expected=entry.sha256||entry.sha1;
 const key=new Request(new URL('./cached-archive/'+expected,location.href));
 let cache=null;try{cache=await caches.open(cacheName);}catch{}
 let bytes=null;
 try{const hit=await cache?.match(key);if(hit)bytes=await hit.arrayBuffer();}catch{}
 if(bytes&&(bytes.byteLength!==entry.size||await digest(bytes,algorithm)!==expected)){await cache?.delete(key);bytes=null;}
 if(!bytes){
  const r=await fetch(entry.url,{signal,credentials:'omit'});if(!r.ok)throw Error('HTTP '+r.status);
  bytes=await r.arrayBuffer();
  if(bytes.byteLength!==entry.size||await digest(bytes,algorithm)!==expected)throw Error('原始文件校验失败');
  try{await cache?.put(key,new Response(bytes));}catch{}
 }
 return new File([bytes],entry.name,{type:'application/java-archive'});
}
export async function getPack(){
 const lock=await json('./pack-lock.json');
 if(lock.minecraft!=='1.21.1'||lock.jars.length!==45)throw Error('锁定清单异常');
 const manifest=await json('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json');
 const version=manifest.versions.find(v=>v.id===lock.minecraft);if(!version)throw Error('找不到原版版本');
 const details=await json(version.url);const client=details.downloads.client;
 return {...lock,entries:[{name:'minecraft-1.21.1.jar',...client},...lock.jars]};
}
export async function loadPack(assets,onProgress,signal){
 const pack=await getPack(),results=[];let verified=loaded.get(assets);if(!verified){verified=new Set();loaded.set(assets,verified);}
 for(const entry of pack.entries){
  if(signal?.aborted)throw Error('已取消');
  let result;
  try{const hash=entry.sha256||entry.sha1;if(!verified.has(hash)){const file=await fetchArchive(entry,signal);await assets.addFiles([file]);verified.add(hash);}result={name:entry.name,ok:true};}
  catch(e){result={name:entry.name,ok:false,error:e.message};}
  results.push(result);onProgress({results:[...results],total:pack.entries.length,ids:assets.catalog.size});
 }
 return {pack,results};
}

let selectedPackPromise=null;
export async function loadSelectedPack(assets,namespaces,onProgress=()=>{}){
 const pack=await (selectedPackPromise??=getPack().catch(e=>{selectedPackPromise=null;throw e;}));
 let verified=loaded.get(assets);if(!verified){verified=new Set();loaded.set(assets,verified);}
 const wanted=new Set(namespaces),results=[],failed=[],loadedNs=[];
 const matches=(entry,ns)=>ns==='minecraft'?entry.name==='minecraft-1.21.1.jar':entry.mods?.includes(ns)||(['simulated','aeronautics','offroad'].includes(ns)&&entry.mods?.includes('aeronautics_bundled'));
 const entries=pack.entries.filter(entry=>[...wanted].some(ns=>matches(entry,ns)));
 for(const ns of wanted)if(!entries.some(e=>matches(e,ns)))failed.push(ns+'：资源来源未登记');
 let done=0;
 for(const entry of entries){try{const hash=entry.sha256||entry.sha1;if(!verified.has(hash)){const file=await fetchArchive(entry,AbortSignal.timeout(90000));await assets.addFiles([file]);verified.add(hash);}results.push(entry);for(const ns of wanted)if(matches(entry,ns))loadedNs.push(ns);}catch(e){failed.push(entry.name+'：'+e.message);}onProgress(++done,entries.length);}
 return {loaded:[...new Set(loadedNs)],failed};
}
