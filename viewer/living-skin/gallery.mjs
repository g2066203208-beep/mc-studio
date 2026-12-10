// Independent 2D gallery: even if WebGL is unavailable, the original PNGs remain browsable.
const $=id=>document.getElementById(id),size=48,root="data/corpus-v1/";
let rows=[],filtered=[],page=0,selected=null,revision=0;
function thumb(canvas,row){
 const img=new Image();img.onload=()=>{if(!canvas.isConnected)return;const c=canvas.getContext("2d");c.imageSmoothingEnabled=false;
 const a=row.model==="slim"?3:4;
 const parts=[[8,8,8,8,4,0,40,8],[20,20,8,12,4,8,20,36],[44,20,a,12,4-a,8,44,36],[36,52,a,12,12,8,52,52],[4,20,4,12,4,20,4,36],[20,52,4,12,8,20,4,52]];
 for(const [x,y,w,h,dx,dy,ox,oy] of parts){c.drawImage(img,x,y,w,h,dx,dy,w,h);c.drawImage(img,ox,oy,w,h,dx,dy,w,h);}
 };img.onerror=()=>{canvas.setAttribute("aria-label","缩略图读取失败");canvas.title="缩略图读取失败";};img.src=root+"skin/"+row.id+".png";
}
function render(){
 const grid=$("galleryGrid");grid.replaceChildren();const pages=Math.max(1,Math.ceil(filtered.length/size));page=Math.min(Math.max(0,page),pages-1);
 $("galleryCount").textContent=rows.length+" 张原始皮肤 · "+rows.filter(r=>r.animated).length+" 张已有动画 · 当前 "+filtered.length+" 张";
 $("galleryPage").textContent=(page+1)+" / "+pages;$("galleryPrev").disabled=page===0;$("galleryNext").disabled=page>=pages-1;
 for(const row of filtered.slice(page*size,(page+1)*size)){
  const b=document.createElement("button");b.type="button";b.className="skin-card";b.dataset.skinId=row.id;b.setAttribute("aria-pressed",String(selected===row.id));b.title="查看皮肤 #"+row.id;
  const c=document.createElement("canvas");c.width=16;c.height=32;c.setAttribute("aria-label","皮肤正面缩略图");const title=document.createElement("span");title.textContent="#"+String(row.id).padStart(4,"0");const sub=document.createElement("small");sub.textContent=row.animated?"动态":"原样";
  b.append(c,title,sub);grid.append(b);thumb(c,row);
  b.onclick=()=>{selected=row.id;grid.querySelectorAll("button").forEach(el=>el.setAttribute("aria-pressed",String(+el.dataset.skinId===selected)));if(window.__livingSkinGalleryReady){window.dispatchEvent(new CustomEvent("living-skin-gallery-select",{detail:row.id}));}else{const url=new URL(location.href);url.searchParams.delete("demo");url.searchParams.set("skin",row.id);url.hash="preview";location.href=url.href;}};
 }
 if(!filtered.length)grid.textContent="没有匹配的皮肤。";
}
function filter(){const kind=$("galleryFilter").value,q=$("gallerySearch").value.trim().replace(/^#/,"");filtered=rows.filter(r=>(kind==="all"||kind==="animated"&&r.animated||kind==="static"&&!r.animated||kind===r.model)&&(!q||String(r.id)===String(Number(q))));page=0;render();}
async function load(){const ticket=++revision;$("galleryCount").textContent="正在读取皮肤目录…";try{const res=await fetch(root+"manifest.tsv?rev=production1");if(!res.ok)throw Error("HTTP "+res.status);const [header,...lines]=(await res.text()).trimEnd().split(/\r?\n/);if(header!=="LS-CORPUS-1\t60\t240\t15\t4"||lines.length!==2985)throw Error("目录不完整");const parsed=lines.map((s,i)=>{const [id,model,status,regions=""]=s.split("\t");if(+id!==i||!["slim","wide"].includes(model))throw Error("目录异常");return{id:i,model,animated:!!regions};});if(parsed.filter(r=>r.animated).length<178)throw Error("动画目录不完整");if(ticket!==revision)return;rows=parsed;filter();const q=new URLSearchParams(location.search).get("skin");if(q!==null&&/^\d+$/.test(q)&&+q<rows.length){selected=+q;page=Math.floor(selected/size);render();}}catch(e){if(ticket===revision)$("galleryCount").textContent="皮肤目录加载失败："+e.message+"。点击重新加载。";}}
$("galleryFilter").onchange=filter;$("gallerySearch").oninput=filter;$("galleryPrev").onclick=()=>{page--;render();};$("galleryNext").onclick=()=>{page++;render();};$("galleryRetry").onclick=load;if(!document.documentElement.classList.contains("feed"))load();
