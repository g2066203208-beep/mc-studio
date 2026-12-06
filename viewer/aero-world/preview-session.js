// Construction-only channel; public gallery never fetches this branch.
// Each revision is content-addressed and verified before the live model is replaced.
const raw='https://raw.githubusercontent.com/g2066203208-beep/mc-studio/';
const store=location.pathname.includes('/construction-store/');
const source=raw+(store?'preview-store/':'preview-residence/');
const reportPath=store?'showroom-qa/store/renovation-report.json':'showroom-qa/residence/renovation-report.json';
const nbtPath='projects/minecraft-buildings/library/'+(store?'modern_convenience_store':'aerogarage_residence_v2')+'.nbt';
export async function latestRevision(){
 const r=await fetch(source+reportPath+'?t='+Date.now(),{cache:'no-store',signal:AbortSignal.timeout(12000)});
 if(!r.ok)throw Error('施工版本 '+r.status);const x=await r.json();
 if(!/^[a-f0-9]{64}$/.test(x.sha256)||!Array.isArray(x.size)||x.size[0]!==16||x.size[2]!==16)throw Error('施工清单无效');
 if(store&&x.id!=='modern_convenience_store')throw Error('建筑 ID 不匹配');
 return x;
}
export async function verifiedRevision(x){
 // Immutable NBT ref avoids a CDN serving the branch manifest and binary from different revisions.
 const origin=/^[a-f0-9]{40}$/.test(x.nbt_ref||'')?raw+x.nbt_ref+'/':source;
 const r=await fetch(origin+nbtPath+'?rev='+x.sha256,{cache:'no-store',signal:AbortSignal.timeout(20000)});
 if(!r.ok)throw Error('施工蓝图 '+r.status);const buffer=await r.arrayBuffer();
 const sha=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',buffer)),v=>v.toString(16).padStart(2,'0')).join('');
 if(sha!==x.sha256)throw Error('版本尚未同步，保留当前模型');
 return buffer;
}
