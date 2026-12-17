package dev.realwalkers;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import dev.realwalkers.shelf.MarketShelf;
import dev.realwalkers.territory.PhysicalShelfSale;
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class PlayerStorefrontWitness{
 static long joined;static boolean once;
 @SubscribeEvent public static void tick(ClientTickEvent.Post e){
  if(once||!Boolean.getBoolean("godone.qa.playerStorefront"))return;
  var mc=Minecraft.getInstance();var s=mc.getSingleplayerServer();
  if(s==null||mc.player==null||mc.screen!=null||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL)return;
  if(!s.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals("Godone-Natural-Survival"))return;
  if(joined==0){joined=System.nanoTime();return;}
  if(System.nanoTime()-joined<13_000_000_000L)return;
  once=true;var id=mc.player.getUUID();s.execute(()->run(s.getPlayerList().getPlayer(id)));
 }
 static void yes(boolean b,String why){if(!b)throw new IllegalStateException(why);}
 static BlockHitResult hit(BlockPos a,Direction dir){return new BlockHitResult(a.getCenter().add(dir.getStepX()*.5,-.17,dir.getStepZ()*.5),dir,a,false);}
 static void click(ServerPlayer p,BlockPos a){
  var e=NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p,InteractionHand.MAIN_HAND,a,hit(a,Direction.NORTH)));
  yes(e.isCanceled(),"cashier interaction did not consume click");
 }
 static void hand(ServerPlayer p,ItemStack s){p.setItemInHand(InteractionHand.MAIN_HAND,s);}
 static void run(ServerPlayer p){
  if(p==null)return;
  var s=p.getServer();var l=p.serverLevel();var inv=p.getInventory();var old=inv.items.stream().map(ItemStack::copy).toList();
  var start=p.position();var yaw=p.getYRot();var pitch=p.getXRot();var shift=p.isShiftKeyDown();BlockPos till=null,shelf=null;
  try{
   yes(s.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.parse("realwalkers:shop_deed")).isPresent(),"missing deed recipe");
   yes(s.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.parse("realwalkers:market_shelf")).isPresent(),"missing shelf recipe");
   var deed=BuiltInRegistries.ITEM.getOptional(PlayerStorefront.DEED).orElseThrow();
   var coin=BuiltInRegistries.ITEM.getOptional(PlayerStorefront.COIN).orElseThrow();
   var claim=SettlementMap.get(l);BlockPos chosen=null;
   for(int x=-45;x<=45&&chosen==null;x++)for(int z=18;z<=85&&chosen==null;z++)for(int y=62;y<=74;y++){
    var a=new BlockPos(x,y,z);var b=a.east(2);var f=a.north();var g=b.north();
    if(!l.hasChunkAt(a)||!l.hasChunkAt(b)||!l.hasChunkAt(f)||!l.hasChunkAt(g)||
       !l.isEmptyBlock(a)||!l.isEmptyBlock(b)||!l.isEmptyBlock(f)||!l.isEmptyBlock(g)||!l.isEmptyBlock(f.above())||!l.isEmptyBlock(g.above())||
       !l.getBlockState(a.below()).isFaceSturdy(l,a.below(),Direction.UP)||!l.getBlockState(b.below()).isFaceSturdy(l,b.below(),Direction.UP))continue;
    if(!claim.settlementAt(new net.minecraft.world.level.ChunkPos(a)).filter("realm_001"::equals).isPresent())continue;
    var area=new AABB(x-5,y-1,z-5,x+6,y+4,z+6);
    if(!GodoneShelfInteractions.conflicts(l,area)&&PlayerStorefront.at(l,a)==null){chosen=a;break;}
   }
   yes(chosen!=null,"no empty two-block fixture in saved territory");
   till=chosen;shelf=till.east(2);
   p.connection.teleport(till.getX()+1.5,till.getY(),till.getZ()-.5,0,0);
   for(int i=0;i<inv.items.size();i++)inv.items.set(i,ItemStack.EMPTY);
   l.setBlockAndUpdate(till,Blocks.BARREL.defaultBlockState());
   l.setBlockAndUpdate(shelf,MarketShelf.BLOCK.defaultBlockState());
   hand(p,new ItemStack(deed));p.setShiftKeyDown(false);click(p,till);
   var shop=PlayerStorefront.at(l,till);yes(shop!=null&&shop.open()&&p.getMainHandItem().isEmpty(),"opening");
   yes(shop.owner().equals(p.getUUID()),"owner");
   var state=l.getBlockState(shelf);var pick=hit(shelf,Direction.NORTH);
   MarketShelf.BLOCK.setPlacedBy(l,shelf,state,p,ItemStack.EMPTY);
   hand(p,new ItemStack(net.minecraft.world.item.Items.BREAD,2));p.setShiftKeyDown(true);
   state.useItemOn(p.getMainHandItem(),l,p,InteractionHand.MAIN_HAND,pick);
   yes(p.getMainHandItem().getCount()==1,"no actual stock removed");
   hand(p,new ItemStack(coin,3));state.useItemOn(p.getMainHandItem(),l,p,InteractionHand.MAIN_HAND,pick);
   yes(p.getMainHandItem().getCount()==3,"price setting consumed money");
   var barrel=(BarrelBlockEntity)l.getBlockEntity(till);
   p.setShiftKeyDown(false);hand(p,ItemStack.EMPTY);
   state.useWithoutItem(l,p,pick);
   yes(p.getMainHandItem().is(net.minecraft.world.item.Items.BREAD)&&PhysicalShelfSale.due(p).orElseThrow().cost()==3,"product/price into basket");
   click(p,till);yes(barrel.isEmpty()&&PhysicalShelfSale.due(p).isPresent(),"broke balance");
   inv.setItem(8,new ItemStack(coin,6));click(p,till);
   yes(PhysicalShelfSale.due(p).isEmpty()&&inv.getItem(8).getCount()==3&&barrel.countItem(coin)==3,"payment conservation");
   click(p,till);yes(inv.getItem(8).getCount()==3&&barrel.countItem(coin)==3,"repeat altered balances");
   hand(p,ItemStack.EMPTY);state.useWithoutItem(l,p,pick);yes(p.getMainHandItem().isEmpty(),"sold out");
   p.setShiftKeyDown(true);hand(p,new ItemStack(net.minecraft.world.item.Items.BREAD));
   state.useItemOn(p.getMainHandItem(),l,p,InteractionHand.MAIN_HAND,pick);
   p.setShiftKeyDown(false);state.useWithoutItem(l,p,pick);yes(PhysicalShelfSale.due(p).isPresent(),"restock");
   p.setShiftKeyDown(true);state.useItemOn(p.getMainHandItem(),l,p,InteractionHand.MAIN_HAND,pick);
   yes(p.getMainHandItem().isEmpty()&&PhysicalShelfSale.due(p).isEmpty()&&barrel.countItem(coin)==3,"return changed balances");
   p.setShiftKeyDown(false);click(p,till);yes(!PlayerStorefront.at(l,till).open(),"close");
   state.useWithoutItem(l,p,pick);yes(p.getMainHandItem().isEmpty(),"closed shop sold goods");
   System.out.println("GODONE_PLAYER_STOREFRONT_PASS native_survival recipes=2 deed=consumed real_goods=1 checkout=3_in_till refund_without_charge=true out_of_stock=true closed=true");
  }catch(Throwable ex){System.out.println("GODONE_PLAYER_STOREFRONT_FAIL "+ex);ex.printStackTrace();}
  finally{
   if(till!=null){
    var row=PlayerStorefront.at(l,till);
    if(row!=null){
     if(PhysicalShelfSale.due(p).filter(x->x.cashier().equals(row.stall().cashier())).isPresent())
      PhysicalShelfSale.returnFromShelf(p,till.getCenter(),row.stall(),v->true);
     hand(p,ItemStack.EMPTY);p.setShiftKeyDown(false);
     if(row.open())click(p,till);
     if(l.getBlockEntity(till) instanceof BarrelBlockEntity b)b.clearContent();
     NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(l,till,l.getBlockState(till),p));
    }
    if(shelf!=null&&l.getBlockState(shelf).is(MarketShelf.BLOCK)){
     // The fixture owns its goods; remove those two test blocks and no preexisting blocks.
     var be=l.getBlockEntity(shelf);if(be!=null)l.removeBlockEntity(shelf);
     l.setBlockAndUpdate(shelf,Blocks.AIR.defaultBlockState());
    }
    if(l.getBlockState(till).is(Blocks.BARREL))l.setBlockAndUpdate(till,Blocks.AIR.defaultBlockState());
   }
   for(int i=0;i<old.size();i++)inv.items.set(i,old.get(i));inv.setChanged();
   p.setShiftKeyDown(shift);p.connection.teleport(start.x,start.y,start.z,yaw,pitch);
  }
 }
}
