// Construction-only channel; public gallery never fetches this branch.
// Each revision is content-addressed and verified before the live model is replaced.
const raw='https://raw.githubusercontent.com/g2066203208-beep/mc-studio/';
const channels={
 residence:{branch:'preview-residence',report:'showroom-qa/residence/renovation-report.json',nbt:'aerogarage_residence_v2'},
 modern_convenience_store:{branch:'preview-store',report:'showroom-qa/store/renovation-report.json',nbt:'modern_convenience_store'}
};
function channel(id){const c=channels[id];if(!c)throw Error('未知施工建筑 '+id);return {...c,source:raw+c.branch+'/',nbtPath:'projects/minecraft-buildings/library/'+c.nbt+'.nbt'};}
const authoritative=new Map();
const api='https://api.github.com/repos/g2066203208-beep/mc-studio/contents/';
const retryMs=90000;
function validate(x,id){
 if(!/^[a-f0-9]{64}$/.test(x?.sha256)||!Array.isArray(x.size)||x.size[0]!==16||x.size[2]!==16)throw Error('施工清单无效');
 if(id!=='residence'&&x.id!==id)throw Error('建筑 ID 不匹配');
 return x;
}
async function readLatestViaAPI(c,id){
 const resp=await fetch(api+c.report+'?ref='+encodeURIComponent(c.branch)+'&t='+Date.now(),{cache:'no-store',signal:AbortSignal.timeout(2800)});
 if(!resp.ok)throw Error('施工清单 API '+resp.status);
 const payload=await resp.json();
 if(payload.encoding!=='base64'||typeof payload.content!=='string')throw Error('施工清单编码无效');
 const bytes=Uint8Array.from(atob(payload.content),c=>c.charCodeAt(0));
 return validate(JSON.parse(new TextDecoder().decode(bytes)),id);
}
export async function latestRevision(id='residence'){
 const c=channel(id);
 // Pages caches branch-raw independently of GitHub's Contents endpoint; prefer the latter
 // for a fresh open and throttle requests to stay below the anonymous API quota.
 const live=globalThis.location?.hostname==='g2066203208-beep.github.io';
 if(live){
  const cached=authoritative.get(id);
  if(cached&&Date.now()<cached.until&&cached.value)return cached.value;
  if(!cached||Date.now()>=cached.until){
   try{
    const found=await readLatestViaAPI(c,id);
    authoritative.set(id,{value:found,until:Date.now()+retryMs});
    return found;
   }catch(e){
    authoritative.set(id,{value:cached?.value,until:Date.now()+retryMs});
    if(cached?.value)return cached.value; // never replace a verified API version with older branch-raw bytes
   }
  }
 }
 const resp=await fetch(c.source+c.report+'?t='+Date.now(),{cache:'no-store',signal:AbortSignal.timeout(12000)});
 if(!resp.ok)throw Error('施工版本 '+resp.status);
 return validate(await resp.json(),id);
}
export async function verifiedRevision(x,id='residence'){
 const {source,nbtPath}=channel(id);
 // Immutable NBT ref avoids a CDN serving the branch manifest and binary from different revisions.
 const origin=/^[a-f0-9]{40}$/.test(x.nbt_ref||'')?raw+x.nbt_ref+'/':source;
 const r=await fetch(origin+nbtPath+'?rev='+x.sha256,{cache:'no-store',signal:AbortSignal.timeout(20000)});
 if(!r.ok)throw Error('施工蓝图 '+r.status);const buffer=await r.arrayBuffer();
 const sha=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',buffer)),v=>v.toString(16).padStart(2,'0')).join('');
 if(sha!==x.sha256)throw Error('版本尚未同步，保留当前模型');
 return buffer;
}
