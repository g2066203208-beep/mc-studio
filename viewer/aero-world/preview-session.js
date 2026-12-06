// Single data-only directory. No per-building configuration or page deployment.
const repo='g2066203208-beep/mc-studio',branch='construction-library',folder='blueprints';
const api='https://api.github.com/repos/'+repo+'/contents/'+folder+'?ref='+branch;
const raw='https://raw.githubusercontent.com/'+repo+'/'+branch+'/'+folder+'/';
const valid=/^[a-z0-9][a-z0-9_-]{0,63}\.nbt$/;
let catalog=null,checkedAt=0,inflight=null;const names=new Map();
export const interval=120000; // 30 anonymous directory requests/hour, below GitHub's typical 60/h quota.
export async function latestCatalog(force=false){
 if(inflight)return inflight;
 if(!force&&catalog&&Date.now()-checkedAt<interval)return catalog;
 inflight=(async()=>{
  const windowKey=Math.floor(Date.now()/interval);
  const r=await fetch(api+'&slot='+windowKey,{cache:'no-store',signal:AbortSignal.timeout(12000),headers:{Accept:'application/vnd.github+json'}});
  if(!r.ok)throw Error(r.status===403||r.status===429?'GitHub 请求限额，请稍后刷新':'蓝图目录 '+r.status);
  const rows=await r.json();if(!Array.isArray(rows))throw Error('施工目录无效');
  const list=rows.filter(e=>e.type==='file'&&valid.test(e.name)&&/^[a-f0-9]{40}$/.test(e.sha)&&e.size>0&&e.size<=32*1024*1024).map(e=>({id:e.name.slice(0,-4),revision:e.sha,bytes:e.size,file:e.name})).sort((a,b)=>a.id.localeCompare(b.id));
  const covers=new Map(rows.filter(e=>e.type==='file'&&/^[a-z0-9][a-z0-9_-]{0,63}\.webp$/.test(e.name)&&/^[a-f0-9]{40}$/.test(e.sha)&&e.size>0&&e.size<=524288).map(e=>[e.name,e.sha]));
  for(const entry of list){const file=entry.id+'.webp', sha=covers.get(file);if(sha)entry.cover=raw+encodeURIComponent(file)+'?blob='+sha;}
  const metadata=new Map(rows.filter(e=>e.type==='file'&&e.name.endsWith('.json')&&e.size>0&&e.size<16384).map(e=>[e.name,e]));
  await Promise.all(list.map(async entry=>{
   const meta=metadata.get(entry.id+'.json');if(!meta)return;
   try{let m=names.get(meta.sha);if(!m){const r=await fetch(raw+encodeURIComponent(meta.name)+'?blob='+meta.sha,{signal:AbortSignal.timeout(4000)});if(!r.ok)return;m=await r.json();names.set(meta.sha,m);}
    if(typeof m.name==='string'&&m.name.trim())entry.name=m.name.trim().slice(0,100);
    if(typeof m.tag==='string'&&m.tag.trim())entry.tag=m.tag.trim().slice(0,100);
   }catch{}
  }));
  catalog=list;checkedAt=Date.now();return list;
 })();try{return await inflight}finally{inflight=null;}
}
async function blobDigest(bytes){
 const head=new TextEncoder().encode('blob '+bytes.byteLength+'\0'),all=new Uint8Array(head.length+bytes.byteLength);all.set(head);all.set(new Uint8Array(bytes),head.length);
 return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-1',all)),b=>b.toString(16).padStart(2,'0')).join('');
}
async function checkBlob(bytes,entry){
 if(bytes.byteLength!==entry.bytes)throw Error('目录与文件尚未同步');
 if(await blobDigest(bytes)!==entry.revision)throw Error('版本尚未同步，保留当前模型');
 return bytes;
}
export async function verifiedRevision(entry){
 if(!valid.test(entry.file)||entry.file!==entry.id+'.nbt'||!/^[a-f0-9]{40}$/.test(entry.revision))throw Error('无效蓝图文件');
 // Prefer the fast CDN route; fall back by immutable Git object when the directory and CDN disagree.
 try{
  const r=await fetch(raw+encodeURIComponent(entry.file)+'?blob='+entry.revision,{cache:'no-store',signal:AbortSignal.timeout(6500)});
  if(!r.ok)throw Error('施工蓝图 '+r.status);
  return await checkBlob(await r.arrayBuffer(),entry);
 }catch(first){
  const r=await fetch('https://api.github.com/repos/'+repo+'/git/blobs/'+entry.revision,{cache:'no-store',signal:AbortSignal.timeout(10000),headers:{Accept:'application/vnd.github+json'}});
  if(!r.ok)throw first;
  const blob=await r.json();
  if(blob.sha!==entry.revision||blob.encoding!=='base64'||typeof blob.content!=='string'||blob.size!==entry.bytes)throw first;
  const data=Uint8Array.from(atob(blob.content),c=>c.charCodeAt(0));
  return checkBlob(data.buffer,entry);
 }
}

// When GitHub's directory API is offline or rate limited, an existing entry
// can still load its exact file from the public library branch, not a stale seed.
export async function latestKnownFile(id){
 const file=id+'.nbt';if(!valid.test(file))throw Error('无效蓝图文件');
 const slot=Math.floor(Date.now()/interval);
 const r=await fetch(raw+encodeURIComponent(file)+'?slot='+slot,{cache:'no-store',signal:AbortSignal.timeout(6500)});
 if(!r.ok)throw Error('蓝图文件 '+r.status);
 const size=Number(r.headers.get('Content-Length'));if(size>32*1024*1024)throw Error('蓝图文件过大');
 const directBuffer=await r.arrayBuffer(),bytes=directBuffer.byteLength;
 if(!bytes||bytes>32*1024*1024)throw Error('蓝图文件无效');
 const row={id,file,bytes,revision:await blobDigest(directBuffer),directBuffer};
 try{
  const m=await fetch(raw+encodeURIComponent(id+'.json')+'?slot='+slot,{signal:AbortSignal.timeout(2500)});
  if(m.ok){const val=await m.json();for(const key of ['name','tag'])if(typeof val[key]==='string'&&val[key].trim())row[key]=val[key].trim().slice(0,100);}
 }catch{}
 return row;
}
