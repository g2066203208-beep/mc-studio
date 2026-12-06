// Public GitHub Issues are the authoritative store. No repository write token.
export const repository='g2066203208-beep/mc-studio';
export const issues={"cottage":172,"townhouse":173,"workshop":174,"townscape":175};
export const issueUrl=id=>'https://github.com/'+repository+'/issues/'+issues[id];
const api='https://api.github.com/repos/'+repository+'/issues/';
const cache=new Map();
async function read(path,{force=false}={}){const old=cache.get(path);if(old&&!force&&Date.now()-old.at<60000)return old.value;if(old?.pending)return old.pending;const pending=(async()=>{const r=await fetch(api+path,{headers:{Accept:'application/vnd.github+json'},signal:AbortSignal.timeout(10000)});if(!r.ok)throw Error(r.status===403||r.status===429?'GitHub 访问限额，请稍后刷新':'GitHub '+r.status);const value=await r.json();cache.set(path,{value,at:Date.now()});return value;})();cache.set(path,{...old,pending});try{return await pending;}catch(e){if(old)cache.set(path,old);else cache.delete(path);throw e;}}
export async function issueState(id,force=false){if(!issues[id])throw Error('尚未建立社区记录');const x=await read(String(issues[id]),{force});return {likes:x.reactions?.['+1']??0,saves:x.reactions?.heart??0,comments:x.comments??0};}
export async function getFavorites(username){if(!/^[a-z\d](?:[a-z\d-]{0,37}[a-z\d])?$/i.test(username))throw Error('请输入 GitHub 用户名');const matches=[];for(const [id,num] of Object.entries(issues)){for(let p=1;p<=10;p++){const rows=await read(num+'/reactions?content=heart&per_page=100&page='+p);if(rows.some(r=>r.user?.login?.toLowerCase()===username.toLowerCase())){matches.push(id);break;}if(rows.length<100)break;if(p===10)throw Error('收藏列表过大，请在 GitHub 查询');}}return matches;}
export function embedComments(id,container){container.replaceChildren();if(!issues[id])return;const script=document.createElement('script');script.src='https://utteranc.es/client.js';script.setAttribute('repo',repository);script.setAttribute('issue-number',String(issues[id]));script.setAttribute('theme','boxy-light');script.crossOrigin='anonymous';script.async=true;script.onerror=()=>{const p=document.createElement('p');p.textContent='评论组件无法加载，请使用下方 GitHub 入口。';container.replaceChildren(p);};container.append(script);}

export async function issueComments(id,force=false){if(!issues[id])throw Error('尚未建立社区记录');return read(issues[id]+'/comments?per_page=100&sort=created&direction=desc',{force});}
