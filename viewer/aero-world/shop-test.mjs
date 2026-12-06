import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {readStructure} from './nbt-reader.mjs';
import {readShop,initialState,checkout,pickup,replenish,restoreState} from './shop-core.mjs';
const {blocks}=await readStructure(await readFile(process.argv[2]));
const shop=readShop(blocks);assert.ok(shop);assert.equal(shop.offers.length,12);assert.equal(shop.vaults.length,20);
assert.deepEqual(shop.packager,[6,1,13]);assert.deepEqual(shop.checkout,[13,2,10]);
const before=initialState(shop);
for(const o of shop.offers){
 const order=checkout(shop,before,{[o.id]:1});
 assert.equal(order.wallet,before.wallet-o.cost);
 for(const {item,count} of o.lines){
  assert.equal(order.stock[item],before.stock[item]-count);
  assert.throws(()=>checkout(shop,{...before,stock:{...before.stock,[item]:0}},{[o.id]:1}),/库存不足/);
  assert.equal(replenish(shop,order,item,count).stock[item],before.stock[item]);
 }
 assert.throws(()=>checkout(shop,order,{[o.id]:1}),/领取/);
 assert.deepEqual(restoreState(shop,JSON.parse(JSON.stringify(order))),order);
 assert.equal(pickup(order).pending,null);
}
assert.ok(!readShop(blocks.filter(b=>b.id!=='create:stock_link')));
console.log('All 12 offers: NBT price/stock/ticker/packager wiring, checkout, out-of-stock no charge, pickup, replenishment, reload pass.');
