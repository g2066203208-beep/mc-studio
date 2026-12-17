package dev.realwalkers;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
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
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import dev.realwalkers.shelf.MarketShelf;
import dev.realwalkers.territory.PhysicalShelfSale;

/** Runtime evidence only: real client block-use packets and key-driven walking, shared original save. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class PlayerStorefrontLongPlay{
 static volatile Fixture fixture;
 static volatile Outcome outcome;
 static int phase,cycle,photo;
 static long joined,begin,last,latest;
 static boolean requested,ended,verifyQueued;
 static final long DURATION=1_800_000_000_000L;
 record Fixture(BlockPos shelf,BlockPos till,List<ItemStack> inventory,Vec3 initial,float yaw,float pitch,UUID buyer){}
 record Outcome(boolean ok,String text){}
 static BlockHitResult hit(BlockPos a){return new BlockHitResult(a.getCenter().add(0,-.16,-.5),Direction.NORTH,a,false);}
 static void key(Minecraft mc,boolean b){mc.options.keyUp.setDown(b);}
 static void select(Minecraft mc,int n){mc.player.getInventory().selected=n;mc.getConnection().send(new ServerboundSetCarriedItemPacket(n));}
 static void sneak(Minecraft mc,boolean q){
  mc.options.keyShift.setDown(q);
  mc.getConnection().send(new ServerboundPlayerCommandPacket(mc.player,q?ServerboundPlayerCommandPacket.Action.PRESS_SHIFT_KEY:ServerboundPlayerCommandPacket.Action.RELEASE_SHIFT_KEY));
 }
 static void use(Minecraft mc,BlockPos p){
  var h=hit(p); var angle=h.getLocation().subtract(mc.player.getEyePosition());
  mc.player.setYRot((float)Math.toDegrees(Math.atan2(angle.z,angle.x))-90);
  mc.player.setXRot(-(float)Math.toDegrees(Math.atan2(angle.y,Math.hypot(angle.x,angle.z))));
  mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,h);
 }
 @SubscribeEvent public static void tick(ClientTickEvent.Post evt){
  if(ended||!Boolean.getBoolean("godone.qa.playerStorefrontLong"))return;
  var mc=Minecraft.getInstance();var s=mc.getSingleplayerServer();
  if(s==null||mc.player==null||mc.level==null||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL||
     !s.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals("Godone-Natural-Survival"))return;
  long now=System.nanoTime();
  if(mc.player.isDeadOrDying()){
   if(requested){System.out.println("GODONE_SHOP_LONG_STOPPED died, successful_cycles="+cycle);finish(mc,false);}
   return;
  }
  if(mc.screen!=null||mc.getOverlay()!=null)return;
  if(joined==0)joined=now;
  if(!requested){
   if(now-joined<32_000_000_000L)return;
   requested=true;UUID id=mc.player.getUUID();s.execute(()->setup(s.getPlayerList().getPlayer(id)));return;
  }
  if(fixture==null){
   if(outcome!=null&&!outcome.ok){System.out.println("GODONE_SHOP_LONG_FAILED "+outcome.text);ended=true;}
   return;
  }
  if(now-last<260_000_000L&&phase!=7&&phase!=10)return;
  var f=fixture;
  if(outcome!=null&&!outcome.ok){System.out.println("GODONE_SHOP_LONG_FAILED cycle="+cycle+" "+outcome.text);finish(mc,false);return;}
  switch(phase){
   case 0->{if(mc.player.position().distanceTo(Vec3.atBottomCenterOf(f.till.north()))>1.0)return;
    begin=now;latest=now;select(mc,3);use(mc,f.till);phase=1;last=now;System.out.println("GODONE_SHOP_LONG_START natural_survival client_packets=true");}
   case 1->{ask(mc,0);phase=2;last=now;}
   case 2->{if(outcome==null)return;outcome=null;select(mc,1);phase=10;latest=now;}
   case 10->walk(mc,f.shelf.north(),3,now);
   case 3->{if(mc.player.getInventory().getItem(1).isEmpty()){finish(mc,false);return;}select(mc,1);sneak(mc,true);last=now;phase=4;}
   case 4->{use(mc,f.shelf);last=now;phase=5;}
   case 5->{fixtureCheck(mc,"shelf-stock");phase=15;last=now;}
   case 15->{if(outcome==null)return;outcome=null;
    if(cycle==0){select(mc,2);use(mc,f.shelf);phase=11;}else{phase=12;}last=now;}
   case 11->{phase=12;last=now;}
   case 12->{sneak(mc,false);select(mc,0);last=now;phase=6;}
   case 6->{use(mc,f.shelf);last=now;phase=16;}
   case 16->{fixtureCheck(mc,"take");phase=17;last=now;}
   case 17->{if(outcome==null)return;outcome=null;phase=7;latest=now;}
   case 7->walk(mc,f.till.north(),8,now);
   case 8->{use(mc,f.till);last=now;phase=9;}
   case 9->{ask(mc,cycle+1);last=now;phase=13;}
   case 13->{if(outcome==null)return;outcome=null;cycle++;
    if(cycle==1||cycle%10==0)System.out.println("GODONE_SHOP_LONG_CHECK elapsed="+((now-begin)/1e9)+" cycles="+cycle+" paid_coins="+(cycle*3)+" stock_and_goods_verified=true");
    if(cycle==1)photo=1;
    if(now-begin>=DURATION){System.out.println("GODONE_SHOP_LONG_PASS elapsed="+((now-begin)/1e9)+" cycles="+cycle+" paid_coins="+(cycle*3));finish(mc,true);return;}
    if(cycle>=420){System.out.println("GODONE_SHOP_LONG_CAP cycle="+cycle+" elapsed="+((now-begin)/1e9));finish(mc,false);return;}
    long pause=Math.max(0,9_000_000_000L-(now-latest));
    phase=14;last=now+pause;
   }
   case 14->{phase=10;latest=now;}
  }
 }
 static void walk(Minecraft mc,BlockPos goal,int next,long now){
  var p=mc.player;var v=Vec3.atBottomCenterOf(goal);double x=v.x-p.getX(),z=v.z-p.getZ();
  if(x*x+z*z<.56*.56){key(mc,false);phase=next;last=now;return;}
  if(now-latest>25_000_000_000L){System.out.println("GODONE_SHOP_LONG_PATH_FAILED "+goal);finish(mc,false);return;}
  p.setYRot((float)Math.toDegrees(Math.atan2(z,x))-90);p.setXRot(3);key(mc,true);
 }
 @SubscribeEvent public static void frame(RenderFrameEvent.Post evt){
  if(photo!=1)return;photo=2;var mc=Minecraft.getInstance();
  try(var img=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
   img.writeToFile(Path.of("/tmp/godone-player-shop/live/春明城-商铺结账实机.png"));
  }catch(Exception ex){System.out.println("GODONE_SHOP_LONG_PHOTO_FAILED "+ex);}
 }
 static void fixtureCheck(Minecraft mc,String stage){
  outcome=null;var f=fixture;mc.getSingleplayerServer().execute(()->{
   var p=mc.getSingleplayerServer().getPlayerList().getPlayer(f.buyer);
   if(p==null){outcome=new Outcome(false,stage+" player missing");return;}
   var l=p.serverLevel();var shelf=l.getBlockEntity(f.shelf);
   var label=shelf instanceof MarketShelf.Shelf s?s.label(1):"missing shelf";var due=PhysicalShelfSale.due(p);
   boolean ok=stage.equals("take")?due.filter(q->q.cost()==3).isPresent()&&p.getMainHandItem().is(Items.BREAD):
      !label.contains("售罄")&&!label.equals("未设商品")&&!label.equals("missing shelf");
   outcome=new Outcome(ok,stage+" actual="+label+" due="+due.map(PhysicalShelfSale.Due::cost).orElse(0)
     +" item="+p.getMainHandItem().getHoverName().getString()+" at="+p.blockPosition());
  });
 }
 static void ask(Minecraft mc,int paid){
  outcome=null;var f=fixture;
  var s=mc.getSingleplayerServer();s.execute(()->{
   var p=s.getPlayerList().getPlayer(f.buyer);if(p==null){outcome=new Outcome(false,"player left");return;}
   var l=p.serverLevel();var shop=PlayerStorefront.at(l,f.till);
   var denomination=BuiltInRegistries.ITEM.getOptional(PlayerStorefront.COIN).orElseThrow();
   int balance=p.getInventory().countItem(denomination);
   int till=l.getBlockEntity(f.till) instanceof BarrelBlockEntity b?b.countItem(denomination):-1;
   boolean ok=shop!=null&&shop.open()&&till==paid*3&&balance==3+64*20-paid*3&&
     PhysicalShelfSale.due(p).isEmpty()&&(paid==0||p.getMainHandItem().is(Items.BREAD));
   if(ok&&paid>0){
    // Move the paid piece to a real player inventory slot; recycle fixture bread for the next load.
    if(p.getInventory().getItem(1).isEmpty())p.getInventory().setItem(1,p.getMainHandItem().copy());
    else p.getInventory().getItem(1).grow(1);
    p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.getInventory().setChanged();
    p.containerMenu.broadcastChanges();
   }
   outcome=new Outcome(ok,"paid="+paid+" actualTill="+till+" actualBalance="+balance+" shop="+(shop!=null));
  });
 }
 static void setup(ServerPlayer p){
  if(p==null){outcome=new Outcome(false,"no owner");return;}
  var l=p.serverLevel();var map=SettlementMap.get(l);var inventory=p.getInventory().items.stream().map(ItemStack::copy).toList();
  try{
   var deed=BuiltInRegistries.ITEM.getOptional(PlayerStorefront.DEED).orElseThrow();
   var coin=BuiltInRegistries.ITEM.getOptional(PlayerStorefront.COIN).orElseThrow();
   BlockPos till=null;
   for(int x=-48;x<=40&&till==null;x++)for(int z=20;z<=70&&till==null;z++)for(int y=63;y<=74;y++){
    var a=new BlockPos(x,y,z);var b=a.east(3);boolean room=true;
    for(int i=0;i<=3;i++){
     var q=a.east(i).north();
     if(!l.hasChunkAt(q)||!l.isEmptyBlock(q)||!l.isEmptyBlock(q.above())||
       !l.getBlockState(q.below()).isFaceSturdy(l,q.below(),Direction.UP))room=false;
    }
    if(!room||!l.isEmptyBlock(a)||!l.isEmptyBlock(b))continue;
    if(!map.settlementAt(new net.minecraft.world.level.ChunkPos(a)).filter("realm_001"::equals).isPresent())continue;
    var d=new AABB(x-5,y-1,z-5,x+6,y+4,z+6);
    if(GodoneShelfInteractions.conflicts(l,d)||PlayerStorefront.at(l,a)!=null)continue;
    till=a;break;
   }
   if(till==null)throw new IllegalStateException("No level 4-block walking lane beside the fixture");
   var shelf=till.east(3);var prev=p.position();float yaw=p.getYRot(),pitch=p.getXRot();
   l.setBlockAndUpdate(till,Blocks.BARREL.defaultBlockState());
   l.setBlockAndUpdate(shelf,MarketShelf.BLOCK.defaultBlockState());
   MarketShelf.BLOCK.setPlacedBy(l,shelf,l.getBlockState(shelf),p,ItemStack.EMPTY);
   for(int i=0;i<inventory.size();i++)p.getInventory().setItem(i,ItemStack.EMPTY);
   p.getInventory().setItem(1,new ItemStack(Items.BREAD,64));
   p.getInventory().setItem(2,new ItemStack(coin,3));
   p.getInventory().setItem(3,new ItemStack(deed));
   for(int i=9;i<29;i++)p.getInventory().setItem(i,new ItemStack(coin,64));
   p.getInventory().setChanged();p.containerMenu.broadcastChanges();
   var pose=Vec3.atBottomCenterOf(till.north());p.connection.teleport(pose.x,pose.y,pose.z,0,0);
   fixture=new Fixture(shelf,till,inventory,prev,yaw,pitch,p.getUUID());
  }catch(Throwable e){outcome=new Outcome(false,e.toString());}
 }
 static void finish(Minecraft mc,boolean success){
  ended=true;key(mc,false);sneak(mc,false);
  var f=fixture;var s=mc.getSingleplayerServer();if(f==null||s==null)return;
  s.execute(()->{
   var p=s.getPlayerList().getPlayer(f.buyer);if(p==null)return;
   var l=p.serverLevel();var row=PlayerStorefront.at(l,f.till);
   if(row!=null&&p.isAlive()){
    var due=PhysicalShelfSale.due(p).orElse(null);
    var point=Vec3.atBottomCenterOf(f.till.north());p.connection.teleport(point.x,point.y,point.z,0,0);
    if(due!=null&&due.cashier().equals(f.till))PhysicalShelfSale.returnFromShelf(p,f.till.getCenter(),row.stall(),i->true);
    p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setShiftKeyDown(false);
    if(row.open())NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p,InteractionHand.MAIN_HAND,f.till,hit(f.till)));
    if(l.getBlockEntity(f.till) instanceof BarrelBlockEntity b)b.clearContent();
    var event=NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(l,f.till,l.getBlockState(f.till),p));
    if(!event.isCanceled())l.setBlockAndUpdate(f.till,Blocks.AIR.defaultBlockState());
   }else if(row==null&&l.getBlockState(f.till).is(Blocks.BARREL))l.setBlockAndUpdate(f.till,Blocks.AIR.defaultBlockState());
   if(l.getBlockState(f.shelf).is(MarketShelf.BLOCK)){l.removeBlockEntity(f.shelf);l.setBlockAndUpdate(f.shelf,Blocks.AIR.defaultBlockState());}
   for(int i=0;i<f.inventory.size();i++)p.getInventory().setItem(i,f.inventory.get(i));
   p.getInventory().setChanged();p.containerMenu.broadcastChanges();
   p.connection.teleport(f.initial.x,f.initial.y,f.initial.z,f.yaw,f.pitch);
   System.out.println("GODONE_SHOP_LONG_FIXTURE_RESTORED success="+success);
  });
 }
}
