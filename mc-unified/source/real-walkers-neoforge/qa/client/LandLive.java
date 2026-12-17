package dev.realwalkers;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class LandLive {
 static volatile F fixture;static volatile boolean requested,ready,ok=true,done;
 static volatile String photo;
 static long waitAt,last;
 static int stage;
 record F(UUID p,ChunkPos chunk,BlockPos hit,boolean staged,Map<BlockPos,BlockState> snap,Map<String,Long> balances,
   Object data,Map<Long,PlayerLandRegistry.Plot> parcels,List<ItemStack> items,CompoundTag old,Vec3 home,float yaw,float pitch){}
 @SubscribeEvent public static void client(ClientTickEvent.Post event){
  if(done||!Boolean.getBoolean("godone.qa.landLive"))return;
  var mc=Minecraft.getInstance();var srv=mc.getSingleplayerServer();if(srv==null||mc.player==null||mc.level==null||
   mc.screen!=null||mc.getOverlay()!=null||!srv.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals("Godone-Natural-Survival")||
   mc.gameMode.getPlayerMode()!=GameType.SURVIVAL)return;
  long now=System.nanoTime();if(waitAt==0)waitAt=now;if(now-waitAt<14_000_000_000L)return;
  if(!requested){
   requested=true;UUID id=mc.player.getUUID();srv.execute(()->setup(srv.getPlayerList().getPlayer(id)));return;
  }
  if(fixture==null||!ready||now-last<1_050_000_000L)return;
  last=now;
  if(!ok){finish(mc,false);return;}
  switch(stage++){
   case 0->{PlayerStorefrontLongPlay.select(mc,0);PlayerStorefrontLongPlay.sneak(mc,false);click(mc);}
   case 1->{photo="01-住宅地块调查看地";PlayerStorefrontLongPlay.sneak(mc,true);}
   case 2->click(mc); // wrong faction even with enough funds
   case 3->audit(mc,PlayerLandRegistry.Stage.OFFERED,120,()->{var p=player(mc);faction(p,"realm_001");coins(p,119);});
   case 4->click(mc); // 119 must not authorise
   case 5->audit(mc,PlayerLandRegistry.Stage.OFFERED,119,()->coins(player(mc),120));
   case 6->click(mc);
   case 7->audit(mc,PlayerLandRegistry.Stage.OWNED,0,()->{});
   case 8->click(mc); // no cobblestone
   case 9->audit(mc,PlayerLandRegistry.Stage.OWNED,0,()->material(player(mc)));
   case 10->click(mc);
   case 11->audit(mc,PlayerLandRegistry.Stage.DEVELOPED,0,()->{});
   case 12->click(mc);
   case 13->audit(mc,PlayerLandRegistry.Stage.BUILT,0,()->{
    var p=player(mc);var f=fixture;var row=PlayerLandRegistry.at(p.serverLevel(),f.chunk);
    var mid=new BlockPos(f.chunk.getMiddleBlockX(),row.floor(),f.chunk.getMiddleBlockZ());
    var door=mid.relative(row.street(),3).above();
    if(!p.serverLevel().getBlockState(door).is(Blocks.SPRUCE_DOOR)||!p.serverLevel().getBlockState(mid.above(7)).is(Blocks.SPRUCE_PLANKS)||!p.serverLevel().getBlockState(mid.relative(row.street()).above(6)).is(Blocks.SPRUCE_STAIRS))throw new IllegalStateException("real door or roof not found");
    int cobble=p.getInventory().countItem(Items.COBBLESTONE),plank=p.getInventory().countItem(Items.SPRUCE_PLANKS);
    if(cobble>=320||plank>=256)throw new IllegalStateException("construction did not debit actual materials");
    var db=fixture.data;
    var serialized=((net.minecraft.world.level.saveddata.SavedData)db).save(new CompoundTag(),p.registryAccess());
    try{
     var load=db.getClass().getDeclaredMethod("load",CompoundTag.class,HolderLookup.Provider.class);load.setAccessible(true);
     var data=load.invoke(null,serialized,p.registryAccess());var field=db.getClass().getDeclaredField("parcels");field.setAccessible(true);
     if(!row.equals(((Map<?,?>)field.get(data)).get(f.chunk.toLong())))throw new IllegalStateException("owner cannot round trip");
    }catch(ReflectiveOperationException err){throw new IllegalStateException(err);}
    System.out.println("GODONE_LAND_PHYSICAL_HOUSE door=true ridge=true stairs=true debited_cobble="+(320-cobble)+" debited_planks="+(256-plank)+" ownership_nbt_roundtrip=true");
    var destination=mid.relative(row.street(),6);int y=p.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,destination.getX(),destination.getZ());
    p.connection.teleport(destination.getX()+.5,y+.01,destination.getZ()+.5,row.street().getOpposite().toYRot(),0);
   });
   case 14->{photo="02-原档实机木屋完工";PlayerStorefrontLongPlay.sneak(mc,false);}
   case 15->finish(mc,true);
  }
 }
 static void click(Minecraft mc){
  var f=fixture;
  var l=mc.level;var x=f.hit.getX();var z=f.hit.getZ();
  // Aim at a nearby ground block outside the house footprint. After grading,
  // sample again so the count is never credited to a stale hit vector.
  BlockPos pos=new BlockPos(x,l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1,z);
  var v=new Vec3(x+.5,pos.getY()+1,z+.5);
  var a=v.subtract(mc.player.getEyePosition());mc.player.setYRot((float)Math.toDegrees(Math.atan2(a.z,a.x))-90);
  mc.player.setXRot(-(float)Math.toDegrees(Math.atan2(a.y,Math.hypot(a.x,a.z))));
  var ray=mc.player.pick(4.45,1,false);
  if(ray instanceof BlockHitResult hit&&ray.getType()==HitResult.Type.BLOCK){
   var packetResult=mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit);
   System.out.println("GODONE_LAND_CLICK stage="+stage+" pos="+hit.getBlockPos()+" result="+packetResult+" shift="+mc.player.isShiftKeyDown());
  }else System.out.println("GODONE_LAND_NO_HIT stage="+stage+" synthetic="+pos+" view="+mc.player.position());
 }
 static ServerPlayer player(Minecraft mc){return mc.getSingleplayerServer().getPlayerList().getPlayer(fixture.p);}
 static void audit(Minecraft mc,PlayerLandRegistry.Stage expected,int count,Runnable next){
  ready=false;mc.getSingleplayerServer().execute(()->{
   try{
    var p=player(mc);var row=PlayerLandRegistry.at(p.serverLevel(),fixture.chunk);
    if(row!=null&&(row.stage()==PlayerLandRegistry.Stage.OFFERED)){
     var prepare=PlayerLandRegistry.class.getDeclaredMethod("prepare",ServerLevel.class,ChunkPos.class,Direction.class);prepare.setAccessible(true);
     var member=PlayerLandRegistry.class.getDeclaredMethod("member",ServerPlayer.class,String.class);member.setAccessible(true);
     System.out.println("GODONE_LAND_DIAG same_chunk="+p.chunkPosition().equals(fixture.chunk)+" member="+member.invoke(null,p,row.town())+" shift="+p.isShiftKeyDown()+" ready_ground="+(prepare.invoke(null,p.serverLevel(),fixture.chunk,row.street())!=null));
    }
    if(row==null||row.stage()!=expected||p.getInventory().countItem(coin())!=count)throw new IllegalStateException("expected "+expected+" coins="+count+" actual="+row+" count="+p.getInventory().countItem(coin()));
    if(expected!=PlayerLandRegistry.Stage.OFFERED&&!p.getUUID().equals(row.owner()))throw new IllegalStateException("wrong owner");
    long credited=fixture.balances.getOrDefault("realm_001",0L);
    if(expected!=PlayerLandRegistry.Stage.OFFERED){
     var bank=treasury(fixture.data);
     if(bank.getOrDefault("realm_001",0L)!=credited+120)throw new IllegalStateException("not exactly 120 credited");
    }
    System.out.println("GODONE_LAND_ACTION_PASS phase="+(stage-1)+" stage="+expected+" coins_remaining="+count);
    next.run();ready=true;
   }catch(Exception x){System.out.println("GODONE_LAND_ACTION_FAIL "+x);ok=false;ready=true;}
  });
 }
 static Item coin(){return BuiltInRegistries.ITEM.getOptional(PlayerStorefront.COIN).orElseThrow();}
 static void coins(ServerPlayer p,int amount){
  for(int i=1;i<36;i++)if(p.getInventory().getItem(i).is(coin()))p.getInventory().setItem(i,ItemStack.EMPTY);
  p.getInventory().setItem(9,new ItemStack(coin(),Math.min(64,amount)));
  p.getInventory().setItem(10,new ItemStack(coin(),Math.max(0,amount-64)));
  sync(p);
 }
 static void material(ServerPlayer p){
  for(int i=11;i<16;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
  for(int i=16;i<20;i++)p.getInventory().setItem(i,new ItemStack(Items.SPRUCE_PLANKS,64));
  p.getInventory().setItem(20,new ItemStack(Items.SPRUCE_LOG,32));p.getInventory().setItem(21,new ItemStack(Items.SPRUCE_DOOR,8));
  p.getInventory().setItem(22,new ItemStack(Items.GLASS,16));p.getInventory().setItem(23,new ItemStack(Items.SPRUCE_STAIRS,64));sync(p);
 }
 static void sync(ServerPlayer p){p.getInventory().setChanged();p.containerMenu.broadcastChanges();}
 static void faction(ServerPlayer p,String value){var t=p.getPersistentData().getCompound("PlayerPersisted");t.putString("RealWalkersStartFaction",value);p.getPersistentData().put("PlayerPersisted",t);}
 @SuppressWarnings("unchecked") static Map<String,Long> treasury(Object d)throws Exception{
  var treasury=d.getClass().getDeclaredField("treasury");treasury.setAccessible(true);return (Map<String,Long>)treasury.get(d);
 }
 @SuppressWarnings("unchecked") static void setup(ServerPlayer p){
  try{
   var l=p.serverLevel();var method=PlayerLandRegistry.class.getDeclaredMethod("data",ServerLevel.class);method.setAccessible(true);Object d=method.invoke(null,l);
   var reg=d.getClass().getDeclaredField("parcels");reg.setAccessible(true);var rows=(Map<Long,PlayerLandRegistry.Plot>)reg.get(d);
   var balance=new HashMap<>(treasury(d));var old=p.getPersistentData().copy();var items=p.getInventory().items.stream().map(ItemStack::copy).toList();
   int[][] candidates={{-1,-1,0},{-1,-1,1},{11,-9,2},{-5,8,2},{-2,0,1},{-2,1,1},{-2,8,1},{-1,3,1},{1,0,3},{1,0,2},{9,9,2}};
   var offered=rows.entrySet().stream().filter(v->v.getValue().town().equals("realm_001")&&v.getValue().stage()==PlayerLandRegistry.Stage.OFFERED).findFirst();
   var list=new ArrayList<>(Arrays.asList(candidates));if(offered.isPresent()){var c=new ChunkPos(offered.get().getKey());list.addFirst(new int[]{c.x,c.z,0});}
   for(var v:list){
    var c=new ChunkPos(v[0],v[1]);Direction facing=new Direction[]{Direction.SOUTH,Direction.EAST,Direction.WEST,Direction.NORTH}[v[2]];
    l.getChunk(c.x,c.z);l.getChunk(c.x+facing.getStepX(),c.z+facing.getStepZ());
    var prior=PlayerLandRegistry.at(l,c);if(prior!=null&&prior.stage()!=PlayerLandRegistry.Stage.OFFERED)continue;
    var snap=new LinkedHashMap<BlockPos,BlockState>();int cx=c.getMiddleBlockX(),cz=c.getMiddleBlockZ();
    for(int x=c.getMinBlockX()-8;x<=c.getMaxBlockX()+8;x++)for(int z=c.getMinBlockZ()-8;z<=c.getMaxBlockZ()+8;z++){
     if(!l.hasChunkAt(new BlockPos(x,64,z)))continue;
     int h=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
     boolean lot=x>=c.getMinBlockX()&&x<=c.getMaxBlockX()&&z>=c.getMinBlockZ()&&z<=c.getMaxBlockZ();
     for(int y=h-3;y<=h+(lot?12:1);y++){
      var at=new BlockPos(x,y,z);if(l.getBlockEntity(at)==null)snap.put(at,l.getBlockState(at));
     }
    }
    if(prior==null&&!PlayerLandRegistry.offer(l,"realm_001",c,facing)){System.out.println("GODONE_LAND_NATIVE_SITE_REFUSED "+c+" "+facing);continue;}
    var active=PlayerLandRegistry.at(l,c);var corner=new BlockPos(cx,0,cz).relative(active.street(),6).relative(active.street().getClockWise(),3);
    int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,corner.getX(),corner.getZ());
    var at=corner.atY(y);var target=at.relative(active.street().getClockWise().getOpposite());
    fixture=new F(p.getUUID(),c,target,prior==null,snap,balance,d,rows,items,old,p.position(),p.getYRot(),p.getXRot());
    for(int i=0;i<36;i++)p.getInventory().setItem(i,ItemStack.EMPTY);
    p.getInventory().setItem(0,new ItemStack(BuiltInRegistries.ITEM.getOptional(PlayerLandRegistry.DEED).orElseThrow()));
    p.getInventory().selected=0;faction(p,"wanderer");coins(p,120);
    var loc=Vec3.atBottomCenterOf(at);p.connection.teleport(loc.x,loc.y,loc.z,0,25);ready=true;
    System.out.println("GODONE_LAND_SITE chunk="+c+" material_real=true original_frontage="+(prior!=null)+" temporarily_listed="+(prior==null));return;
   }
   System.out.println("GODONE_LAND_NO_ELIGIBLE_ORIGINAL_PARCEL candidates="+list.size());done=true;Minecraft.getInstance().execute(Minecraft.getInstance()::stop);
  }catch(Exception e){System.out.println("GODONE_LAND_SETUP_FAIL "+e);done=true;Minecraft.getInstance().execute(Minecraft.getInstance()::stop);}
 }
 static void finish(Minecraft mc,boolean result){
  done=true;PlayerStorefrontLongPlay.sneak(mc,false);var f=fixture;
  var s=mc.getSingleplayerServer();if(f==null||s==null)return;
  s.execute(()->{
   var p=player(mc);if(p==null)return;var l=p.serverLevel();
   try{
    var current=f.parcels.get(f.chunk.toLong());
    if(!f.staged&&current!=null)f.parcels.put(f.chunk.toLong(),new PlayerLandRegistry.Plot(current.town(),current.street(),PlayerLandRegistry.Stage.OFFERED,null,0));
    else f.parcels.remove(f.chunk.toLong());
    var treasury=treasury(f.data);
    if(f.balances.containsKey("realm_001"))treasury.put("realm_001",f.balances.get("realm_001"));else treasury.remove("realm_001");
    ((net.minecraft.world.level.saveddata.SavedData)f.data).setDirty();
    for(var e:f.snap.entrySet())if(!l.getBlockState(e.getKey()).equals(e.getValue()))l.setBlock(e.getKey(),e.getValue(),2);
    var ptag=p.getPersistentData();
    if(f.old.contains("PlayerPersisted"))ptag.put("PlayerPersisted",f.old.getCompound("PlayerPersisted"));else ptag.remove("PlayerPersisted");
    for(int i=0;i<f.items.size();i++)p.getInventory().setItem(i,f.items.get(i));sync(p);
    p.connection.teleport(f.home.x,f.home.y,f.home.z,f.yaw,f.pitch);s.saveEverything(true,true,false);
    System.out.println("GODONE_LAND_LIVE_RESULT success="+result+" restored=true checkedOriginalWorld=true");
   }catch(Exception x){System.out.println("GODONE_LAND_RESTORE_ERROR "+x);}
   mc.execute(mc::stop);
  });
 }
 @SubscribeEvent public static void frame(RenderFrameEvent.Post e){
  var name=photo;if(name==null)return;photo=null;
  try(var image=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())){
   image.writeToFile(Path.of("/tmp/godone-land/liveqa/"+name+".png"));
  }catch(Exception er){System.out.println("GODONE_LAND_SCREEN_FAIL "+er);}
 }
}
