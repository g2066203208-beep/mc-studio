const $=id=>document.getElementById(id);
if(document.documentElement.classList.contains("feed")){
const root="data/corpus-v1/",key="reme.living-skin.favorites.corpus-v1",progressKey="reme.living-skin.progress.corpus-v1",total=2985;
let rows=[],eligible=[],ids=[],index=0,mode="all",favorites=new Set(),current=null,toastTimer,textureVersion=0,storageOK=true;
function valid(n){return Number.isInteger(n)&&n>=0&&n<total;}
try{const saved=JSON.parse(localStorage.getItem(key)||"[]");if(Array.isArray(saved))favorites=new Set(saved.filter(valid));}catch(e){storageOK=false;}
function persist(){try{localStorage.setItem(key,JSON.stringify([...favorites].sort((a,b)=>a-b)));storageOK=true;}catch(e){storageOK=false;}}
function toast(s){$("feedToast").textContent=s;$("feedToast").hidden=false;clearTimeout(toastTimer);toastTimer=setTimeout(()=>$("feedToast").hidden=true,2200);}
function paint(c,row,ok){const img=new Image();img.onload=()=>{if(ok&&!ok())return;const ctx=c.getContext("2d");ctx.clearRect(0,0,16,32);ctx.imageSmoothingEnabled=false;const a=row.model==="slim"?3:4;for(const [x,y,w,h,dx,dy,ox,oy] of [[8,8,8,8,4,0,40,8],[20,20,8,12,4,8,20,36],[44,20,a,12,4-a,8,44,36],[36,52,a,12,12,8,52,52],[4,20,4,12,4,20,4,36],[20,52,4,12,8,20,4,52]]){ctx.drawImage(img,x,y,w,h,dx,dy,w,h);ctx.drawImage(img,ox,oy,w,h,dx,dy,w,h);}};img.src=root+"skin/"+row.id+".png";}
function updateStar(){const marked=favorites.has(current);$("feedSavedCount").textContent=eligible.filter(id=>favorites.has(id)).length;$("feedStar").disabled=current===null;$("feedStar").setAttribute("aria-pressed",String(marked));$("feedStarIcon").textContent=marked?"★":"☆";}
function strip(){const box=$("feedStrip");box.replaceChildren();const start=Math.max(0,Math.min(index-4,ids.length-13));for(const id of ids.slice(start,start+13)){const row=rows[id],b=document.createElement("button"),c=document.createElement("canvas"),t=document.createElement("span");b.type="button";b.dataset.id=id;b.setAttribute("aria-current",String(current===id));b.setAttribute("aria-label","皮肤 "+id+(favorites.has(id)?" 已收藏":""));c.width=16;c.height=32;t.textContent=String(id).padStart(4,"0");if(favorites.has(id)){const star=document.createElement("span");star.className="mini-star";star.textContent="★";t.append(star);}b.append(c,t);box.append(b);paint(c,row,()=>c.isConnected);b.onclick=()=>show(ids.indexOf(id));}const active=box.querySelector('[aria-current="true"]');if(active)box.scrollLeft=active.offsetLeft-box.offsetLeft-(box.clientWidth-active.clientWidth)/2;}
function show(n){if(!ids.length){current=null;window.__feedWanted=null;textureVersion++;$("feedId").textContent=mode==="special"?"暂无多眼动画":"暂无收藏";$("feedType").textContent="";$("feedPosition").textContent="0 / 0";$("feedFallback").hidden=true;$("model").style.visibility="hidden";$("feedUp").disabled=$("feedDown").disabled=true;updateStar();strip();return;}
index=Math.max(0,Math.min(ids.length-1,n));current=ids[index];const row=rows[current];window.__feedWanted=current;
$("feedId").textContent="#"+String(current).padStart(4,"0");$("feedType").textContent=(row.model==="slim"?"Alex":"Steve")+" · "+(row.special?"多眼/身体眼 · ":"")+row.regions.length+" 个动画区域";$("feedPosition").textContent=(index+1)+" / "+ids.length;$("feedCount").textContent=eligible.length+" 张已生成动画";$("feedUp").disabled=index===0;$("feedDown").disabled=index===ids.length-1;updateStar();strip();
const v=++textureVersion;$("model").style.visibility="hidden";const fallback=$("feedFallback");fallback.getContext("2d").clearRect(0,0,16,32);fallback.hidden=false;paint(fallback,row,()=>v===textureVersion);window.dispatchEvent(new CustomEvent("living-skin-feed-select",{detail:current}));if(mode==="all")try{localStorage.setItem(progressKey,String(current));}catch(e){}
}
function setMode(next,preferred=current){if(!rows.length)return;mode=next;ids=mode==="all"?eligible.slice():mode==="special"?eligible.filter(id=>rows[id].special):eligible.filter(id=>favorites.has(id));$("feedAll").setAttribute("aria-pressed",String(mode==="all"));$("feedSaved").setAttribute("aria-pressed",String(mode==="saved"));$("feedSpecial").setAttribute("aria-pressed",String(mode==="special"));show(Math.max(0,ids.indexOf(preferred)));}
// A TikTok-style vertical card transition, over one shared full-screen WebGL canvas.
// The full canvas receives both orbit gestures and stationary double taps.
let moving=false;const surface=[$("model"),$("feedFallback")],reduced=matchMedia("(prefers-reduced-motion: reduce)").matches;
function moveSurface(y){for(const el of surface)el.style.transform="translateY("+y+"px)";}
function animateSurface(from,to,ms){if(reduced||!surface[0].animate){moveSurface(to);return Promise.resolve();}return Promise.all(surface.map(el=>{const a=el.animate([{transform:"translateY("+from+"px)"},{transform:"translateY("+to+"px)"}],{duration:ms,easing:"cubic-bezier(.2,.75,.25,1)",fill:"none"});return a.finished.catch(()=>{});})).then(()=>moveSurface(to));}
async function step(d,drag=0){if(moving)return;if(!ids.length||index+d<0||index+d>=ids.length){moveSurface(0);return;}moving=true;const target=ids[index+d],before=current,distance=Math.max(120,innerHeight*.72);try{await animateSurface(drag,-d*distance,125);if(current!==before||!ids.includes(target))return;show(ids.indexOf(target));moveSurface(d*distance);await animateSurface(d*distance,0,190);}finally{moveSurface(0);moving=false;}}
window.addEventListener("living-skin-feed-ready",e=>{if(current!==e.detail)return;$("model").style.visibility="visible";$("feedFallback").hidden=true;});
$("feedUI").hidden=false;$("feedAll").onclick=()=>setMode("all");$("feedSaved").onclick=()=>setMode("saved");$("feedSpecial").onclick=()=>setMode("special");$("feedRetry").onclick=()=>location.reload();
$("feedStar").onclick=()=>{if(current===null)return;const id=current,was=favorites.has(id);if(was)favorites.delete(id);else favorites.add(id);persist();toast((was?"已取消收藏":"已收藏 #"+id)+(storageOK?"":" · 存储不可用，请立即导出"));if(mode==="saved"&&was){ids=eligible.filter(id=>favorites.has(id));show(index);}else{updateStar();strip();}};
$("feedUp").onclick=()=>step(-1);$("feedDown").onclick=()=>step(1);$("feedFront").onclick=()=>window.dispatchEvent(new CustomEvent("living-skin-feed-view",{detail:1}));$("feedBack").onclick=()=>window.dispatchEvent(new CustomEvent("living-skin-feed-view",{detail:-1}));
// Double-tap classification on the actual 3D canvas, no transparent overlays.
// OrbitControls still receives every pointer event; never prevent/stop propagation.
// Any movement, long press, second active pointer, cancellation, or UI interaction
// invalidates the tap sequence. Two stationary taps must start on the same half.
const stage=$("preview"),activePointers=new Set();let tapCandidate=null,lastTap=null;
const half=x=>x<stage.getBoundingClientRect().left+stage.clientWidth/2?-1:1;
function resetTaps(){tapCandidate=null;lastTap=null;}
stage.addEventListener("pointerdown",e=>{
 if(e.pointerType==="mouse"&&e.button!==0)return;
 activePointers.add(e.pointerId);
 if(moving||activePointers.size!==1||!e.isPrimary){resetTaps();return;}
 tapCandidate={id:e.pointerId,x:e.clientX,y:e.clientY,t:performance.now(),half:half(e.clientX)};
},true);
stage.addEventListener("pointermove",e=>{if(tapCandidate?.id===e.pointerId&&Math.hypot(e.clientX-tapCandidate.x,e.clientY-tapCandidate.y)>10)resetTaps();},true);
stage.addEventListener("pointerup",e=>{
 const a=tapCandidate;activePointers.delete(e.pointerId);tapCandidate=null;
 if(!a||a.id!==e.pointerId||activePointers.size||moving||performance.now()-a.t>240||Math.hypot(e.clientX-a.x,e.clientY-a.y)>10){lastTap=null;return;}
 const t=performance.now(),side=half(e.clientX);
 if(lastTap&&lastTap.half===side&&t-lastTap.t<=350&&Math.hypot(e.clientX-lastTap.x,e.clientY-lastTap.y)<=42){lastTap=null;step(side);}
 else lastTap={x:e.clientX,y:e.clientY,t,half:side};
},true);
stage.addEventListener("pointercancel",e=>{activePointers.delete(e.pointerId);resetTaps();},true);
stage.addEventListener("lostpointercapture",e=>{if(activePointers.has(e.pointerId)){activePointers.delete(e.pointerId);resetTaps();}},true);
$("feedUI").addEventListener("pointerdown",resetTaps,true);
window.addEventListener("blur",()=>{activePointers.clear();resetTaps();});
document.addEventListener("keydown",e=>{if(e.target.closest("input,textarea,button")||!$("feedPanel").hidden)return;if(e.key==="ArrowLeft"||e.key==="ArrowUp")step(-1);if(e.key==="ArrowRight"||e.key==="ArrowDown")step(1);});
$("feedFullscreen").onclick=async()=>{
 try{if(document.fullscreenElement){await document.exitFullscreen();return;}if(!document.documentElement.requestFullscreen){toast("当前浏览器不支持网页全屏，请使用添加到主屏幕");return;}await document.documentElement.requestFullscreen();if(screen.orientation?.lock)try{await screen.orientation.lock("portrait");}catch(e){}}
 catch(e){toast("当前浏览器无法进入系统全屏，仍可使用全屏网页");}
};
document.addEventListener("fullscreenchange",()=>{$("feedFullscreen").textContent=document.fullscreenElement?"退出全屏":"全屏";});
// Right-thumb vertical swipe, separate from the orbit canvas. Double taps on the
// canvas remain available. Pointer capture keeps the gesture on its start region.
const rail=$("feedSwipe");let railGesture=null,railWheel=0,ignoreRailClickUntil=0;
rail.addEventListener("pointerdown",e=>{if(moving||!e.isPrimary||(e.pointerType==="mouse"&&e.button!==0))return;resetTaps();railGesture={id:e.pointerId,x:e.clientX,y:e.clientY,t:performance.now(),drag:0,target:e.target};});
rail.addEventListener("pointermove",e=>{const g=railGesture;if(!g||g.id!==e.pointerId)return;const dy=e.clientY-g.y,dx=e.clientX-g.x;if(Math.abs(dy)>8&&Math.abs(dy)>Math.abs(dx)){if(!rail.hasPointerCapture(e.pointerId))rail.setPointerCapture(e.pointerId);const d=dy<0?1:-1,gain=index+d<0||index+d>=ids.length?.16:.75;g.drag=Math.max(-innerHeight*.45,Math.min(innerHeight*.45,dy*gain));moveSurface(g.drag);}});
rail.addEventListener("pointerup",e=>{const g=railGesture;if(!g||g.id!==e.pointerId)return;railGesture=null;const dy=e.clientY-g.y,dx=e.clientX-g.x,ms=performance.now()-g.t;if(Math.abs(dy)>10)ignoreRailClickUntil=performance.now()+350;if(Math.abs(dy)>Math.abs(dx)*1.15&&(Math.abs(dy)>=34||(Math.abs(dy)>=22&&ms<180))){step(dy<0?1:-1,g.drag);}else if(g.drag!==0){animateSurface(g.drag,0,120);}});
rail.addEventListener("pointercancel",()=>{railGesture=null;moveSurface(0);});
rail.addEventListener("lostpointercapture",()=>{if(railGesture){railGesture=null;moveSurface(0);}});
rail.addEventListener("click",e=>{if(performance.now()<ignoreRailClickUntil){e.preventDefault();e.stopImmediatePropagation();}},true);
rail.addEventListener("wheel",e=>{e.preventDefault();if(Math.abs(e.deltaY)>10&&performance.now()-railWheel>350){railWheel=performance.now();step(Math.sign(e.deltaY));}},{passive:false});
function exportText(){return eligible.filter(id=>favorites.has(id)).join(", ");}
function panel(kind){$("feedPanel").hidden=false;$("feedExportArea").hidden=kind!=="export";$("feedJumpForm").hidden=kind!=="jump";$("feedPanelTitle").textContent=kind==="export"?"导出收藏编号":"跳转皮肤编号";$("feedPanelInfo").textContent=kind==="export"?"已收藏 "+eligible.filter(id=>favorites.has(id)).length+" 张已处理皮肤 · 保留原始编号。未处理的旧收藏暂不导出。":"输入已生成动画的原始编号，未处理编号不会进入浏览。";if(kind==="export")$("feedExportText").value=exportText();else $("feedJumpInput").value=current??0;}
$("feedExport").onclick=$("feedExport2").onclick=()=>panel("export");$("feedJumpOpen").onclick=()=>panel("jump");$("feedClose").onclick=()=>$("feedPanel").hidden=true;$("feedPanel").onclick=e=>{if(e.target===$("feedPanel"))$("feedPanel").hidden=true;};
$("feedCopy").onclick=async()=>{const text=exportText();if(!text){toast("还没有收藏");return;}try{await navigator.clipboard.writeText(text);toast("编号已复制");}catch(e){$("feedExportText").focus();$("feedExportText").select();toast("请长按复制已选编号");}};
$("feedDownload").onclick=()=>{if(!exportText()){toast("还没有收藏");return;}const blob=new Blob([exportText()+"\n"],{type:"text/plain;charset=utf-8"}),url=URL.createObjectURL(blob),a=document.createElement("a");a.href=url;a.download="living-skin-favorites-corpus-v1.txt";document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),3000);};
$("feedJumpForm").onsubmit=e=>{e.preventDefault();const n=Number($("feedJumpInput").value);if(valid(n)&&eligible.includes(n)){setMode("all",n);$("feedPanel").hidden=true;}else toast("该编号尚未完成动画，不进入展示");};
async function load(){try{const r=await fetch(root+"manifest.tsv");if(!r.ok)throw Error("HTTP "+r.status);const [h,...lines]=(await r.text()).trimEnd().split(/\r?\n/);if(h!=="LS-CORPUS-1\t60\t240\t15\t4"||lines.length!==total)throw Error("目录不完整");rows=lines.map((s,i)=>{const [id,model,status,regions=""]=s.split("\t");if(+id!==i||!["wide","slim"].includes(model))throw Error("目录异常");const coords=regions?regions.split(";").map(s=>s.split(",").map(Number)):[];return{id:i,model,status,regions:coords,animated:coords.length>0,special:coords.length>2||coords.some(([x,y])=>y>=16||y<8||(x%32<8||x%32>=16))};});const verified=await fetch(root+"animated-ready.tsv");if(!verified.ok)throw Error("动画验收目录读取失败");const ready=(await verified.text()).trim().split(/\r?\n/).slice(1).map(s=>Number(s.split("\t")[0]));eligible=ready.filter(id=>valid(id)&&rows[id].animated);if(!eligible.length)throw Error("没有通过动画检查的皮肤");let n=0;try{const p=new URLSearchParams(location.search).get("skin");n=p===null?Number(localStorage.getItem(progressKey)||0):Number(p);}catch(e){}setMode("all",valid(n)?n:0);}catch(e){$("feedCount").textContent="加载失败，点击重试";$("feedCount").style.pointerEvents="auto";$("feedCount").onclick=load;toast(e.message);}}
window.__feedQA=()=>({eligible:[...eligible],ids:[...ids],current,mode,special:eligible.filter(id=>rows[id].special),favorites:eligible.filter(id=>favorites.has(id))});updateStar();load();
}