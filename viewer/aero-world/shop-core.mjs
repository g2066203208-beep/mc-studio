const k=p=>p.join(',');
const dirs={east:[1,0,0],west:[-1,0,0],south:[0,0,1],north:[0,0,-1],up:[0,1,0],down:[0,-1,0]};
const add=(a,b)=>a.map((v,i)=>v+b[i]);
const itemOK=s=>typeof s==='string'&&/^[a-z0-9_.-]+:[a-z0-9_./-]+$/.test(s);
const whole=(n,limit=1e6)=>Number.isSafeInteger(n)&&n>=0&&n<=limit;
export function readShop(blocks){
 const byPos=new Map(blocks.map(b=>[k(b.pos),b]));
 const offerBlocks=blocks.filter(b=>/^create:.*_table_cloth$/.test(b.id));
 const packagers=blocks.filter(b=>b.id==='create:packager');
 const offers=[];if(packagers.length!==1||!offerBlocks.length)return null;
 const pack=packagers[0],link=byPos.get(k(add(pack.pos,dirs.up)));
 const front=dirs[pack.state.facing];if(!front||link?.id!=='create:stock_link'||!link.nbt?.Freq)return null;
 const start=add(pack.pos,front.map(n=>-n));if(byPos.get(k(start))?.id!=='create:item_vault')return null;
 const queue=[start],seen=new Set(),vaults=[],stock=Object.create(null);
 while(queue.length){
  const pt=queue.pop(),key=k(pt);
  if(seen.has(key))continue;seen.add(key);
  const b=byPos.get(key);if(b?.id!=='create:item_vault')continue;
  vaults.push(pt);
  for(const item of b.nbt?.Inventory?.Items??[])if(itemOK(item.id)&&whole(item.count,99))stock[item.id]=(stock[item.id]||0)+item.count;
  for(const dir of Object.values(dirs))queue.push(add(pt,dir));
 }
 let checkout=null;
 for(const b of offerBlocks){
  const request=b.nbt?.RequestData, offset=request?.target_offset, cost=b.nbt?.FilterAmount;
  if(!request?.is_valid||!offset||offset.length!==3||b.nbt?.Filter?.id!=='minecraft:emerald'||!whole(cost,64)||!cost)continue;
  const ticker=byPos.get(k(add(b.pos,offset)));
  if(ticker?.id!=='create:stock_ticker'||JSON.stringify(ticker.nbt?.Freq)!==JSON.stringify(link.nbt.Freq))continue;
  if(checkout&&k(ticker.pos)!==k(checkout))continue;checkout=ticker.pos;
  const entries=request.encoded_request?.ordered_stacks?.entries??[];
  if(!entries.length||entries.some(e=>!itemOK(e.item_stack?.id)||!whole(e.count,64)||!e.count))continue;
  const items=Object.create(null);
  for(const e of entries)items[e.item_stack.id]=(items[e.item_stack.id]||0)+e.count;
  const lines=Object.entries(items).map(([item,count])=>({item,count}));
  const id=lines.map(e=>e.item+'*'+e.count).sort().join(',');
  offers.push({id,pos:b.pos,cost,lines});
 }
 if(!offers.length||!checkout)return null;
 return {offers,stock,checkout,packager:pack.pos,vaults};
}
export function initialState(shop){return {wallet:24,stock:{...shop.stock},pending:null,next:1,owned:{}};}
export function restoreState(shop,raw){
 const initial=initialState(shop);if(!raw||!whole(raw.wallet)||!whole(raw.next)||!raw.stock||typeof raw.stock!=='object')return initial;
 for(const id of Object.keys(initial.stock))if(whole(raw.stock[id]))initial.stock[id]=raw.stock[id];
 for(const [id,count] of Object.entries(raw.owned??{}))if(itemOK(id)&&whole(count))initial.owned[id]=count;
 initial.wallet=raw.wallet;initial.next=Math.max(1,raw.next);
 const pending=raw.pending;
 if(pending&&whole(pending.number)&&Array.isArray(pending.items)&&pending.items.every(l=>itemOK(l.item)&&whole(l.count)&&l.count>0))initial.pending=pending;
 return initial;
}
export function orderAvailable(state,offer){return Math.min(...offer.lines.map(l=>Math.floor((state.stock[l.item]||0)/l.count)));}
export function quote(shop,cart){
 let cost=0;const items=Object.create(null);
 for(const [id,num] of Object.entries(cart)){
  if(!whole(num,32)||!num)throw Error('购买数量无效');
  const offer=shop.offers.find(o=>o.id===id);if(!offer)throw Error('商品已下架');
  cost+=num*offer.cost;
  for(const l of offer.lines)items[l.item]=(items[l.item]||0)+num*l.count;
 }
 if(!cost)throw Error('还没选商品');
 return {cost,items:Object.entries(items).map(([item,count])=>({item,count}))};
}
export function checkout(shop,state,cart){
 if(state.pending)throw Error('先领取上一单');
 const order=quote(shop,cart);
 if(order.cost>state.wallet)throw Error('绿宝石不够');
 if(order.items.some(l=>(state.stock[l.item]||0)<l.count))throw Error('仓库库存不足，未扣款');
 const out={...state,wallet:state.wallet-order.cost,stock:{...state.stock},pending:{number:state.next,items:order.items},next:state.next+1};
 for(const l of order.items)out.stock[l.item]-=l.count;
 return out;
}
export function replenish(shop,state,item,count){
 if(!Object.hasOwn(shop.stock,item)||!whole(count,64)||count===0)throw Error('补货商品或数量无效');
 const next=(state.stock[item]||0)+count;if(!whole(next))throw Error('库存已达上限');
 return {...state,stock:{...state.stock,[item]:next}};
}
export function pickup(state){if(!state.pending)throw Error('没有待取包裹');const owned={...state.owned};for(const l of state.pending.items)owned[l.item]=(owned[l.item]||0)+l.count;return {...state,pending:null,owned};}
