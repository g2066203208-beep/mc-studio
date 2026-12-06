import * as THREE from 'three';
import {readShop,restoreState,orderAvailable,quote,checkout,pickup,replenish} from './shop-core.mjs';
const labels={honey_bottle:'蜂蜜',clay_pot_milk_tea:'奶茶',barley_tea:'大麦茶',flower_tea:'花茶',sticky_candy:'糖果',cookie:'饼干',milk_bucket:'牛奶',tea_egg:'茶叶蛋',baozi:'包子',sticky_rice_cake:'糯米糕',fried_spring_roll:'春卷',meat_pie:'肉饼'};
const label=id=>labels[id.split(':')[1]]??id.split(':')[1];
const linesText=lines=>lines.map(l=>label(l.item)+' ×'+l.count).join('、');
const make=(tag,text)=>{const el=document.createElement(tag);if(text)el.textContent=text;return el;};
const key=pos=>pos?.join(',');
export function installShopUI(api){
 const view=document.querySelector('#viewToggle');if(!view)return {sync(){}};
 const css=make('link');css.rel='stylesheet';css.href=new URL('./shop-ui.css'+new URL(import.meta.url).search,import.meta.url).href;document.head.append(css);
 const toggle=make('button','购物');toggle.type='button';toggle.id='shopOpen';toggle.hidden=true;toggle.setAttribute('aria-expanded','false');view.after(toggle);
 const pane=make('section');pane.id='shopPanel';pane.hidden=true;pane.setAttribute('aria-label','便利店购物与仓库');document.body.append(pane);
 const heading=make('div');heading.className='shop-heading';const name=make('strong','便利店');const close=make('button','关闭');close.type='button';close.onclick=()=>show(null);heading.append(name,close);
 const body=make('div');body.className='shop-body';const tabs=make('div');tabs.className='shop-tabs';
 const status=make('p');status.className='shop-notice';status.setAttribute('role','status');
 pane.append(heading,tabs,body,status);
 let shop=null,structure=null,building=null,state=null,cart={},mode=null,focus=null,message='',pending=false,down=null;
 const ray=new THREE.Raycaster(),pointer=new THREE.Vector2();
 const storeKey=()=> 'mc-studio-shop-v1:'+building;
 function latest(){try{return restoreState(shop,JSON.parse(localStorage.getItem(storeKey())??'null'));}catch{return state??restoreState(shop,null);}}
 function show(m,at=null){mode=m;focus=at;pane.hidden=!m;toggle.setAttribute('aria-expanded',String(!!m));render();}
 function button(text,action,disabled=false){const b=make('button',text);b.type='button';b.disabled=disabled;b.onclick=action;return b;}
 function countCart(){return Object.values(cart).reduce((a,b)=>a+b,0);}
 function addCart(o){if(!o||pending)return;const next=(cart[o.id]||0)+1;if(next>32)return;
  cart={...cart,[o.id]:next};message='已加入购物单：'+linesText(o.lines);render();}
 function sync(){
  const next=api.structure(),id=api.id();if(next===structure&&id===building)return;
  structure=next;if(id!==building){building=id;cart={};state=null;message='';show(null);}
  shop=id==='modern_convenience_store'&&next?readShop(next.blocks):null;
  toggle.hidden=!shop;if(!shop){show(null);return;}
  state=latest();cart=Object.fromEntries(Object.entries(cart).filter(([id])=>shop.offers.some(o=>o.id===id)));if(mode)render();
 }
 async function mutate(update,done){
  if(pending||!shop)return;pending=true;render();
  const current=storeKey();
  try{
   const operation=()=>{if(storeKey()!==current||!shop)throw Error('已切换建筑');
    const next=update(latest());localStorage.setItem(current,JSON.stringify(next));state=next;};
   if(navigator.locks)await navigator.locks.request(current,operation);else operation();
   done?.();
  }catch(e){message=e.message;}finally{pending=false;render();}
 }
 function render(){
  if(!mode||!shop||!state)return;
  name.textContent=mode==='stock'?'仓库补货':mode==='cart'?'收银与取货':'便利店';
  tabs.replaceChildren(button('商品',()=>show('items'),mode==='items'),button('收银 '+(countCart()?countCart():''),()=>show('cart'),mode==='cart'),button('仓库',()=>show('stock'),mode==='stock'));
  const intro=make('p','绿宝石 '+state.wallet+' · 库存与购买记录保存在本浏览器');intro.className='shop-meta';body.replaceChildren(intro);status.textContent=message;
  if(mode==='items'){
   for(const o of shop.offers){
    const row=make('div');row.className='shop-row';if(o.id===focus)row.classList.add('shop-focused');
    const stock=orderAvailable(state,o);const text=make('div');text.append(make('b',linesText(o.lines)),make('small',o.cost+' 绿宝石 · '+(stock?'库存 '+stock+' 份':'缺货')));
    row.append(text,button('加入',()=>addCart(o),pending||stock<=(cart[o.id]||0)));body.append(row);
   }
  }else if(mode==='cart'){
   for(const [id,count] of Object.entries(cart)){
    const o=shop.offers.find(x=>x.id===id);if(!o)continue;const row=make('div');row.className='shop-row';
    row.append(make('span',linesText(o.lines)+' · '+count+' 份'),button('减一份',()=>{if(--cart[id]<=0)delete cart[id];render();},pending));body.append(row);
   }
   if(countCart()){
    const order=quote(shop,cart);body.append(button('支付 '+order.cost+' 绿宝石',()=>mutate(s=>checkout(shop,s,cart),()=>{cart={};message='已结账，包裹可领取';}),pending||!!state.pending));
   }else body.append(make('p','购物单是空的'));
   if(state.pending){const items=linesText(state.pending.items);body.append(make('p','待领取：'+items),button('领取包裹',()=>mutate(pickup,()=>message='已收到：'+items),pending));}
   const owned=Object.entries(state.owned??{}).map(([item,count])=>({item,count}));if(owned.length)body.append(make('p','已收到：'+linesText(owned)));
  }else{
   const select=make('select');select.setAttribute('aria-label','补货商品');
   for(const id of Object.keys(shop.stock).filter(id=>shop.offers.some(o=>o.lines.some(l=>l.item===id)))){
    const option=make('option',label(id)+' · 库存 '+(state.stock[id]||0));option.value=id;select.append(option);
   }
   const qty=make('input');qty.type='number';qty.min='1';qty.max='64';qty.value='8';qty.setAttribute('aria-label','补货数量');
   const controls=make('div');controls.className='shop-restock';controls.append(select,qty,button('入仓',()=>{const id=select.value,count=Number(qty.value);mutate(s=>replenish(shop,s,id,count),()=>message=label(id)+' 已入仓 '+count+' 件');},pending||!select.options.length));
   body.append(make('p','从仓库收货口补入售货库存。'),controls);
  }
 }
 toggle.onclick=()=>show(mode?null:'items');
 window.addEventListener('storage',e=>{if(shop&&e.key===storeKey()){state=latest();render();}});
 function pick(ev){
  const active=api.active();if(!active||!shop||api.editing()||api.busy())return;
  const rect=api.canvas.getBoundingClientRect();pointer.set((ev.clientX-rect.left)/rect.width*2-1,-(ev.clientY-rect.top)/rect.height*2+1);ray.setFromCamera(pointer,api.camera);
  const targets=[...active.meshes,...active.signs.filter(x=>x.visible&&x.userData.pickPos)];if(active.missingMesh)targets.push(active.missingMesh);
  for(const hit of ray.intersectObjects(targets,true)){
   let pos;const owners=hit.object.userData.owners;
   if(owners&&hit.faceIndex!==undefined){
    const v=hit.faceIndex*3;let lo=0,hi=owners.length/4;while(lo<hi){const mid=(lo+hi)>>1;if(owners[mid*4]<=v)lo=mid+1;else hi=mid;}
    if(lo*4<owners.length)pos=Array.from(owners.subarray(lo*4+1,lo*4+4));
   }else if(hit.instanceId!==undefined)pos=active.miss[hit.instanceId]?.pos;
   else{let o=hit.object;while(o&&!o.userData.pickPos)o=o.parent;pos=o?.userData.pickPos;}
   if(!pos||pos[1]>api.layer())continue;
   const p=key(pos),offer=shop.offers.find(o=>key(o.pos)===p);
   if(offer)show('items',offer.id);
   else if(p===key(shop.checkout))show('cart');
   else if(p===key(shop.packager)||shop.vaults.some(v=>key(v)===p))show('stock');
   return;
  }
 }
 api.canvas.addEventListener('pointerdown',ev=>{down=ev.isPrimary&&ev.button===0?{id:ev.pointerId,x:ev.clientX,y:ev.clientY}:null;});
 api.canvas.addEventListener('pointercancel',()=>down=null);
 api.canvas.addEventListener('pointerup',ev=>{const before=down;down=null;if(before?.id===ev.pointerId&&Math.hypot(ev.clientX-before.x,ev.clientY-before.y)<6)pick(ev);});
 return {sync};
}
