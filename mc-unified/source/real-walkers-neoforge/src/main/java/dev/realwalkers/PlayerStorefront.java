package dev.realwalkers;

import dev.realwalkers.territory.GodoneMarketCheckout;
import dev.realwalkers.territory.PhysicalShelfSale;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Player shops over actual Godone shelf stock, receipt and cashier systems. */
@EventBusSubscriber(modid="realwalkers")
public final class PlayerStorefront {
 public static final ResourceLocation DEED=ResourceLocation.fromNamespaceAndPath("realwalkers","shop_deed");
 public static final ResourceLocation COIN=ResourceLocation.fromNamespaceAndPath("realwalkers","angel_coin_1");
 public static final int RADIUS=5;
 private static final String KEY="godone_player_storefronts";
 public record Shop(UUID owner,PhysicalShelfSale.Stall stall,String name,boolean open){
  Shop withOpen(boolean state){return new Shop(owner,stall,name,state);}
 }
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class ItemsRegistration {
  @SubscribeEvent public static void register(RegisterEvent e){
   e.register(Registries.ITEM,DEED,()->new Item(new Item.Properties().stacksTo(1)));
  }
 }
 private static boolean equal(ItemStack stack,ResourceLocation key){
  return !stack.isEmpty()&&key.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
 }
 public static boolean isCoin(ItemStack stack){return equal(stack,COIN);}
 private static boolean isDeed(ItemStack stack){return equal(stack,DEED);}
 private static boolean active(ServerLevel l){return l==l.getServer().overworld()&&l.getServer().isSameThread();}
 private static Data data(ServerLevel l){return l.getDataStorage().computeIfAbsent(Data.FACTORY,KEY);}
 public static Shop at(ServerLevel l,BlockPos p){
  if(!active(l))return null;
  var c=p.getCenter();
  for(var row:data(l).shops.values())if(row.stall.inside().contains(c)&&l.hasChunkAt(row.stall.cashier())&&
    l.getBlockEntity(row.stall.cashier()) instanceof BarrelBlockEntity)return row;
  return null;
 }
 private static AABB bounds(BlockPos p){
  return new AABB(p.getX()-RADIUS,p.getY()-1,p.getZ()-RADIUS,p.getX()+RADIUS+1,p.getY()+4,p.getZ()+RADIUS+1);
 }
 public static boolean openShop(ServerPlayer p,BlockPos pos,BarrelBlockEntity barrel,String label){
  var l=p.serverLevel();if(!active(l)||p.isSpectator()||!p.isAlive()||!pos.closerToCenterThan(p.position(),4.25)||
     barrel.getLevel()!=l||!pos.equals(barrel.getBlockPos())||!barrel.isEmpty())return false;
  var city=SettlementMap.get(l).settlementAt(new net.minecraft.world.level.ChunkPos(pos)).orElse(null);
  if(city==null)return false;
  var region=bounds(pos);
  var d=data(l);
  if(d.shops.containsKey(pos)||d.shops.size()>=2048||GodoneShelfInteractions.conflicts(l,region)||
     d.shops.values().stream().anyMatch(s->s.stall.inside().intersects(region)))return false;
  // Never allow a claimed store to stretch its way over another town's border.
  var map=SettlementMap.get(l);
  for(int x=(int)region.minX>>4;x<=((int)region.maxX-1)>>4;x++)for(int z=(int)region.minZ>>4;z<=((int)region.maxZ-1)>>4;z++)
   if(!map.settlementAt(new net.minecraft.world.level.ChunkPos(x,z)).filter(city::equals).isPresent())return false;
  var shop=new PhysicalShelfSale.Stall(city,"player:"+p.getUUID()+":"+pos.asLong(),region,pos.immutable());
  d.shops.put(pos.immutable(),new Shop(p.getUUID(),shop,label,true));d.setDirty();return true;
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void click(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||!p.isAlive())return;
  var l=p.serverLevel();var pos=e.getPos();if(!active(l)||!pos.closerToCenterThan(p.position(),4.25)||
    !(l.getBlockEntity(pos) instanceof BarrelBlockEntity b))return;
  var d=data(l);var row=d.shops.get(pos);var held=p.getMainHandItem();
  if(row==null&&!isDeed(held))return;
  boolean owner=row!=null&&row.owner.equals(p.getUUID());
  var due=PhysicalShelfSale.due(p).orElse(null);
  // The proprietor's crouch-empty interaction opens the actual coins barrel, not a payout counter.
  if(owner&&p.isShiftKeyDown()&&held.isEmpty()&&due==null){
    p.openMenu(b);cancel(e);return;
  }
  cancel(e);
  if(row==null){
   var title=held.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)?held.getHoverName().getString():"玩家商铺";
   title=title.strip();if(title.length()>36)title=title.substring(0,36);if(title.isEmpty())title="玩家商铺";
   if(openShop(p,pos,b,title)){held.shrink(1);p.getInventory().setChanged();say(p,"「"+title+"」已营业。旁边放自己的陈列货架，蹲下拿货右键即可上架。");}
   else say(p,"请在同一城镇范围内选择空木桶，并和其他店铺错开。");
   return;
  }
  if(due!=null&&due.cashier().equals(pos)){
   var result=PhysicalShelfSale.pay(p,row.stall,(buyer,price)->GodoneMarketCheckout.cashOnly(buyer,pos,price));
   say(p,result==PhysicalShelfSale.Result.PAID?"结账完成 · "+due.cost()+" 天使币":
      result==PhysicalShelfSale.Result.NO_PAYMENT?"金币不足，或钱箱已满；没有扣钱。":"请把刚拿的商品放到主手再结账。");
   return;
  }
  if(owner&&(held.isEmpty()||isDeed(held))){
   d.shops.put(pos,row.withOpen(!row.open));d.setDirty();say(p,row.open?"已打烊。已有订单还能结账。":"「"+row.name+"」重新开门。");return;
  }
  say(p,"「"+row.name+"」"+(row.open?"营业中 · 空手右键货架取货，拿到这里结账。":"已打烊。"));
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void protect(BlockEvent.BreakEvent e){
  if(!(e.getLevel() instanceof ServerLevel l)||!active(l))return;
  var d=data(l);var shop=d.shops.get(e.getPos());
  if(shop==null)return;
  if(!(e.getPlayer() instanceof ServerPlayer p)||!shop.owner.equals(p.getUUID())||shop.open||
     PhysicalShelfSale.hasDueAt(l,e.getPos())||!(l.getBlockEntity(e.getPos()) instanceof BarrelBlockEntity b)||!b.isEmpty()){
   e.setCanceled(true);if(e.getPlayer() instanceof ServerPlayer p)say(p,"只有店主能拆：先打烊、收空钱箱并处理未结订单。");
   return;
  }
  d.shops.remove(e.getPos());d.setDirty();
 }
 private static void cancel(PlayerInteractEvent.RightClickBlock e){e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);}
 private static void say(ServerPlayer p,String t){p.displayClientMessage(Component.literal(t),true);}
 private static final class Data extends SavedData{
  static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::load,null);
  final Map<BlockPos,Shop> shops=new LinkedHashMap<>();
  static Data load(CompoundTag t,HolderLookup.Provider provider){
   var d=new Data();
   for(var tag:t.getList("Shops",Tag.TAG_COMPOUND)){
    if(d.shops.size()>=2048)break;
    var n=(CompoundTag)tag;if(!n.hasUUID("Owner")||n.getString("City").isBlank())continue;
    var pos=BlockPos.of(n.getLong("Till"));var owner=n.getUUID("Owner");
    var s=new PhysicalShelfSale.Stall(n.getString("City"),"player:"+owner+":"+pos.asLong(),bounds(pos),pos);
    d.shops.put(pos,new Shop(owner,s,n.getString("Name"),n.getBoolean("Open")));
   }
   return d;
  }
  @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider provider){
   var list=new ListTag();shops.forEach((p,s)->{
    var n=new CompoundTag();n.putLong("Till",p.asLong());n.putUUID("Owner",s.owner);n.putString("Name",s.name);
    n.putString("City",s.stall.city());n.putBoolean("Open",s.open);list.add(n);
   });t.put("Shops",list);return t;
  }
 }
}
