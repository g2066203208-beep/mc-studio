// Private per-browser support library, keyed by exact original file hash.
const DB='minecraft-blueprint-support-v1',STORE='archives';
let opening;
function open(){return opening??=new Promise((resolve,reject)=>{const r=indexedDB.open(DB,1);r.onupgradeneeded=()=>r.result.createObjectStore(STORE,{keyPath:'sha256'});r.onsuccess=()=>resolve(r.result);r.onerror=()=>reject(r.error);}).catch(e=>{opening=null;throw e;});}
async function transact(mode,fn){const db=await open();return new Promise((resolve,reject)=>{const tx=db.transaction(STORE,mode);const req=fn(tx.objectStore(STORE));tx.oncomplete=()=>resolve(req.result);tx.onerror=()=>reject(tx.error||req.error);tx.onabort=()=>reject(tx.error||Error('存储已取消'));});}
export const library={keys:()=>transact('readonly',s=>s.getAllKeys()),list:()=>transact('readonly',s=>s.getAll()),get:hash=>transact('readonly',s=>s.get(hash)),put:(item,file)=>transact('readwrite',s=>s.put({...item,blob:file,added:Date.now()})),remove:hash=>transact('readwrite',s=>s.delete(hash))};
export async function hashFile(file){return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',await file.arrayBuffer())),b=>b.toString(16).padStart(2,'0')).join('');}
export function readSocial(){try{return JSON.parse(localStorage.getItem('mc-blueprint-social-v1')||'{}')}catch{return {}}}
export function writeSocial(value){localStorage.setItem('mc-blueprint-social-v1',JSON.stringify(value));}
