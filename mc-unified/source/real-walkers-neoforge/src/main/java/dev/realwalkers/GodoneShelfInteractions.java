package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import dev.realwalkers.territory.PhysicalShelfSale;
import dev.realwalkers.territory.GodoneMarketCheckout;

@EventBusSubscriber(modid="realwalkers")
public final class GodoneShelfInteractions {
 private GodoneShelfInteractions(){}
 private record Product(PhysicalShelfSale.Stall shop,int price){}
 /** Called by a town builder after it installs a stocked frame and dedicated cash barrel. */
 public static boolean register(ServerLevel l,ItemFrame frame,PhysicalShelfSale.Stall shop,int unitPrice){
  if(!l.getServer().isSameThread()||l!=l.getServer().overworld()||frame.level()!=l||!frame.isAlive()||unitPrice<1||
    shop.city().isBlank()||shop.shop().isBlank()||!shop.inside().contains(frame.position())||
    !shop.inside().contains(shop.cashier().getCenter())||!l.hasChunkAt(shop.cashier())||
    !(l.getBlockEntity(shop.cashier()) instanceof BarrelBlockEntity))return false;
  var db=index(l);var prior=db.products.putIfAbsent(frame.getUUID(),new Product(shop,unitPrice));
  if(prior!=null)return prior.equals(new Product(shop,unitPrice));
  db.counters.put(shop.cashier(),shop);
  db.setDirty();return true;
 }
 @SubscribeEvent public static void use(PlayerInteractEvent.EntityInteract e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||!(e.getTarget() instanceof ItemFrame f))return;
  var l=p.serverLevel();if(l!=p.server.overworld())return;
  var row=index(l).products.get(f.getUUID());
  if(row==null)return;
  e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
  var r=PhysicalShelfSale.take(p,f,row.shop,row.price);
  say(p,switch(r){case TAKEN->"拿好了。去前台付款："+row.price+" 枚一级天使币。";case OUTSIDE->"这个货架不能从这里拿。";
   case HAND_NOT_EMPTY->"先空出主手，再拿货。";case PAY_FIRST->"你还有一件没结账。";default->"货架空了。";});
 }
 @SubscribeEvent public static void counter(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.serverLevel()!=p.server.overworld())return;
  var row=index(p.serverLevel()).counters.get(e.getPos());if(row==null)return;
  e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
  var r=PhysicalShelfSale.pay(p,row,(user,price)->GodoneMarketCheckout.cashOnly(user,row.cashier(),price));
  say(p,switch(r){case PAID->"付清了。";case NO_PAYMENT->"零钱不足，或者收银柜暂时收不了钱。";default->"把要结账的东西拿在手里。";});
 }
 @SubscribeEvent public static void attack(AttackEntityEvent e){
  if(e.getEntity() instanceof ServerPlayer p && p.serverLevel()==p.server.overworld()&&e.getTarget() instanceof ItemFrame f&&
     index(p.serverLevel()).products.containsKey(f.getUUID()))e.setCanceled(true);
 }
 @SubscribeEvent public static void playerTick(PlayerTickEvent.Post e){
  if(!(e.getEntity() instanceof ServerPlayer p)||p.tickCount%5!=0)return;
  if(PhysicalShelfSale.checkExit(p,(l,city,who)->CityGateInspection.Ledger.forLevel(l).mark(city,who)))
     say(p,"你带着未结账的货离开了店铺，已被这座城通缉。");
 }
 @SubscribeEvent public static void scheduledShopping(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
  var server=e.getServer();if(server.getTickCount()%80!=0)return;
  var l=server.overworld();if(l.players().isEmpty()||!shopsOpen(l))return;
  var db=index(l);
  for(var entry:db.products.entrySet()){
    var product=entry.getValue();var shop=product.shop();
    if(!l.hasChunkAt(shop.cashier())||!(l.getEntity(entry.getKey()) instanceof ItemFrame f)||!f.isAlive()||f.getItem().isEmpty())continue;
    var pick=walkable(l,new BlockPos(f.getBlockX(),shop.cashier().getY(),f.getBlockZ()).relative(f.getDirection(),1),shop);
    BlockPos pay=null;
    for(var direction:net.minecraft.core.Direction.Plane.HORIZONTAL){
      pay=walkable(l,shop.cashier().relative(direction),shop);
      if(pay!=null&&pay.distManhattan(pick==null?shop.cashier():pick)>1)break;
      pay=null;
    }
    if(pick==null||pay==null)continue;
    var candidates=l.getEntitiesOfClass(Walker.class,shop.inside().inflate(4,0,4),w->w.isAlive()&&!w.isPassenger()&&
      w.getTarget()==null&&!CityGateGuards.ownsMotion(w)&&!CityGateInspection.yields(w)&&!RoadTravelers.ownsMotion(w)&&!FactionNightCamp.ownsMotion(w));
    long day=Math.floorDiv(l.getDayTime(),24000L)+1;
    for(var w:candidates){
      if(dev.realwalkers.territory.FactionRoadPedestrians.ownsMotion(w)||dev.realwalkers.territory.FactionRoadHandcart.ownsMotion(w)||
        w.getPersistentData().getLong("GodoneLastShoppingDay")==day||
        CityGateInspection.Ledger.forLevel(l).wanted(shop.city(),w.getUUID())||!((Object)w instanceof dev.realwalkers.work.WorkerInventory wi))continue;
      var bag=wi.realwalkersWorkInventory();
      var coin=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.parse("realwalkers:angel_coin_1")).orElse(null);
      if(coin==null||bag.countItem(coin)<product.price()||bag.countItem(f.getItem().getItem())>0)continue;
      var role=shop.city().equals(w.social.faction)?dev.realwalkers.territory.NpcPhysicalShopping.Shopper.RESIDENT:dev.realwalkers.territory.NpcPhysicalShopping.Shopper.VISITOR;
      if(dev.realwalkers.territory.NpcPhysicalShopping.schedule(w,role,f,pick,pay,shop,product.price(),()->shopsOpen(l)))break;
    }
  }
 }
 public static boolean conflicts(ServerLevel l,AABB area){
   return index(l).counters.values().stream().anyMatch(s->s.inside().intersects(area));
 }
 public static PhysicalShelfSale.Stall stallAt(ServerLevel l,BlockPos p){
   if(l!=l.getServer().overworld()) return null;
   var owned=PlayerStorefront.at(l,p);if(owned!=null)return owned.stall();
   var all=index(l).counters.values().stream().filter(s->s.inside().contains(p.getCenter())).distinct().toList();
   return all.size()==1?all.getFirst():null;
 }
 private static boolean shopsOpen(ServerLevel l){long tick=Math.floorMod(l.getDayTime(),24000L);return tick>=1000&&tick<=11000;}
 private static BlockPos walkable(ServerLevel l,BlockPos p,PhysicalShelfSale.Stall s){
   return l.hasChunkAt(p)&&s.inside().contains(p.getCenter())&&l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())&&
    l.getBlockState(p.below()).isFaceSturdy(l,p.below(),net.minecraft.core.Direction.UP)?p:null;
 }
 private static void say(ServerPlayer p,String text){p.displayClientMessage(Component.literal(text),true);}
 private static Data index(ServerLevel l){return l.getDataStorage().computeIfAbsent(Data.FACTORY,"godone_physical_shop_index");}
 private static final class Data extends SavedData{
  static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::load,null);
  final Map<UUID,Product> products=new HashMap<>();
  final Map<BlockPos,PhysicalShelfSale.Stall> counters=new HashMap<>();
  static Data load(CompoundTag n,HolderLookup.Provider ignored){
   var d=new Data();
   for(Tag t:n.getList("Products",Tag.TAG_COMPOUND)){
    var x=(CompoundTag)t;int price=x.getInt("Price");
    if(!x.hasUUID("Frame")||price<1)continue;
    var pos=BlockPos.of(x.getLong("Counter"));
    var b=new AABB(x.getDouble("X1"),x.getDouble("Y1"),x.getDouble("Z1"),x.getDouble("X2"),x.getDouble("Y2"),x.getDouble("Z2"));
    var shop=new PhysicalShelfSale.Stall(x.getString("City"),x.getString("Shop"),b,pos);
    d.counters.put(pos,shop);d.products.put(x.getUUID("Frame"),new Product(shop,price));
   }
   return d;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
   var all=new ListTag();
   products.forEach((id,p)->{
    var x=new CompoundTag();var s=p.shop;var a=s.inside();
    x.putUUID("Frame",id);x.putString("City",s.city());x.putString("Shop",s.shop());x.putInt("Price",p.price);
    x.putLong("Counter",s.cashier().asLong());x.putDouble("X1",a.minX);x.putDouble("Y1",a.minY);x.putDouble("Z1",a.minZ);
    x.putDouble("X2",a.maxX);x.putDouble("Y2",a.maxY);x.putDouble("Z2",a.maxZ);all.add(x);
   });
   n.put("Products",all);return n;
  }
 }
}
