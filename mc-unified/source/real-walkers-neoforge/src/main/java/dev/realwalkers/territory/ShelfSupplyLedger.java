package dev.realwalkers.territory;

import java.util.*;
import dev.realwalkers.Walker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Explicit shopkeeper, warehouse, commodity and physical shelf; no synthetic stock and no chunk loading. */
@EventBusSubscriber(modid="realwalkers")
public final class ShelfSupplyLedger extends SavedData {
 private record Row(UUID clerk,ResourceLocation item,NpcShelfRestock.Assignment route,PhysicalShelfSale.Stall shop){}
 private static final Factory<ShelfSupplyLedger> FACTORY=new Factory<>(ShelfSupplyLedger::new,ShelfSupplyLedger::load,null);
 private final Map<UUID,Row> bindings=new HashMap<>();
 public static boolean assign(ServerLevel l,Walker clerk,ItemFrame shelf,NpcShelfRestock.Assignment route,PhysicalShelfSale.Stall shop){
   if(!l.getServer().isSameThread()||clerk.level()!=l||shelf.level()!=l||!clerk.isAlive()||
     route.stock().equals(shop.cashier())||!shop.inside().contains(route.stock().getCenter())||
     !shop.inside().contains(route.stockStand().getCenter())||!shop.inside().contains(route.shelfStand().getCenter())||
     !route.stock().closerThan(route.stockStand(),3)||!shelf.blockPosition().closerThan(route.shelfStand(),3)||
     !l.hasChunkAt(route.stock())||!(l.getBlockEntity(route.stock()) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity))return false;
   var d=data(l);var row=new Row(clerk.getUUID(),BuiltInRegistries.ITEM.getKey(route.product()),route,shop);
   var prev=d.bindings.putIfAbsent(shelf.getUUID(),row);
   if(prev!=null)return prev.equals(row);
   d.setDirty();return true;
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
   var s=e.getServer();if(s.getTickCount()%60!=0)return;
   var l=s.overworld();if(l.players().isEmpty())return;
   long time=Math.floorMod(l.getDayTime(),24000L);if(time<700||time>11100)return;
   for(var it:data(l).bindings.entrySet()){
    var r=it.getValue();
    if(!(l.getEntity(r.clerk) instanceof Walker w)||!(l.getEntity(it.getKey()) instanceof ItemFrame f)||!r.shop.inside().inflate(5,0,5).contains(w.position())||
       !l.hasChunkAt(r.route.stock())||!l.hasChunkAt(r.route.shelfStand()))continue;
    NpcShelfRestock.schedule(w,f,r.route,r.shop);
   }
 }
 private static ShelfSupplyLedger data(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,"godone_shelf_supply");}
 private static ShelfSupplyLedger load(CompoundTag n,HolderLookup.Provider p){
   var d=new ShelfSupplyLedger();
   for(Tag t:n.getList("Supply",Tag.TAG_COMPOUND)){
     var b=(CompoundTag)t;if(!b.hasUUID("Shelf")||!b.hasUUID("Clerk"))continue;
     var id=ResourceLocation.tryParse(b.getString("Item"));if(id==null)continue;
     var item=BuiltInRegistries.ITEM.getOptional(id).orElse(null);if(item==null)continue;
     var plan=new NpcShelfRestock.Assignment(BlockPos.of(b.getLong("Stock")),BlockPos.of(b.getLong("AtStock")),BlockPos.of(b.getLong("AtShelf")),item);
     var box=new AABB(b.getDouble("X1"),b.getDouble("Y1"),b.getDouble("Z1"),b.getDouble("X2"),b.getDouble("Y2"),b.getDouble("Z2"));
     var shop=new PhysicalShelfSale.Stall(b.getString("City"),b.getString("Shop"),box,BlockPos.of(b.getLong("Till")));
     d.bindings.put(b.getUUID("Shelf"),new Row(b.getUUID("Clerk"),id,plan,shop));
   }
   return d;
 }
 @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
   var rows=new ListTag();bindings.forEach((id,r)->{
     var b=new CompoundTag();b.putUUID("Shelf",id);b.putUUID("Clerk",r.clerk);b.putString("Item",r.item.toString());
     b.putLong("Stock",r.route.stock().asLong());b.putLong("AtStock",r.route.stockStand().asLong());b.putLong("AtShelf",r.route.shelfStand().asLong());
     b.putString("City",r.shop.city());b.putString("Shop",r.shop.shop());b.putLong("Till",r.shop.cashier().asLong());
     var a=r.shop.inside();b.putDouble("X1",a.minX);b.putDouble("Y1",a.minY);b.putDouble("Z1",a.minZ);
     b.putDouble("X2",a.maxX);b.putDouble("Y2",a.maxY);b.putDouble("Z2",a.maxZ);rows.add(b);
   });n.put("Supply",rows);return n;
 }
}
