package dev.realwalkers;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import dev.realwalkers.shelf.MarketShelf;
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class RetroLive {
 record Fixture(UUID who,BlockPos shelf,UUID drop,Vec3 at,float yaw,float pitch,int chosen,List<ItemStack> items){}
 static volatile Fixture f;static long joined,last;static int stage;static volatile boolean requested,restored;
 static volatile String photo;static float idleDepth;
 static net.minecraft.resources.ResourceLocation id(String n){return ResourceLocation.parse(n);}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){
  if(!Boolean.getBoolean("godone.qa.retroLive")||stage==99)return;
  var mc=Minecraft.getInstance();var srv=mc.getSingleplayerServer();
  if(srv==null||mc.player==null||mc.level==null||mc.gameMode==null||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL||
   !"Godone-Natural-Survival".equals(srv.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString())||mc.screen!=null||mc.getOverlay()!=null)return;
  long now=System.nanoTime();if(joined==0)joined=now;if(now-joined<16_000_000_000L)return;
  if(!requested){
   requested=true;UUID u=mc.player.getUUID();srv.execute(()->setup(srv.getPlayerList().getPlayer(u)));return;
  }
  if(f==null||now-last<1_150_000_000L)return;
  last=now;
  try{
   switch(stage++){
    case 0->{
     boolean selected=mc.getResourcePackRepository().getSelectedIds().contains("realwalkers:retro_items");
     float bread=depth(mc,new ItemStack(Items.BREAD),false),apple=depth(mc,new ItemStack(Items.APPLE),false),blade=depth(mc,new ItemStack(Items.IRON_SWORD),false);
     if(!selected||bread<.19f||apple<.19f||blade<.06f)throw new IllegalStateException("pack="+selected+" depth "+bread+"/"+apple+"/"+blade);
     System.out.println("GODONE_RETRO_LIVE_MODEL_PASS pack=selected cuboid_depth bread="+bread+" apple="+apple+" sword="+blade);
     select(mc,0);target(mc,f.shelf.getCenter()); }
    case 1->{photo="01-Godone-实机-货架正面";}
    case 2->{ select(mc,1); last+=500_000_000L; photo="02-Godone-实机-低模剑与货架"; srv.execute(()->{
     var p=srv.getPlayerList().getPlayer(f.who);var a=Vec3.atBottomCenterOf(f.shelf.south(2));p.connection.teleport(a.x,a.y,a.z,180,12);
    });}
    case 3->{select(mc,0);target(mc,f.shelf.getCenter());}
    case 4->{photo="03-Godone-实机-背面与售罄";select(mc,2);idleDepth=depth(mc,new ItemStack(Items.BOW),false);}
    case 5->{mc.options.keyUse.setDown(true);mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);}
    case 6->{
     var bow=mc.player.getMainHandItem();
     var idle=mc.getItemRenderer().getModel(new ItemStack(Items.BOW),mc.level,null,0);
     var draw=mc.getItemRenderer().getModel(bow,mc.level,mc.player,0);
     if(!mc.player.isUsingItem()||draw==idle||!draw.isGui3d())throw new IllegalStateException("bow override not active");
     System.out.println("GODONE_RETRO_LIVE_BOW_PASS native_use="+mc.player.getTicksUsingItem()+" geometry="+depth(mc,bow,true));
     photo="04-Godone-实机-拉弓低模";
    }
    case 7->{srv.execute(()->srv.getPlayerList().getPlayer(f.who).stopUsingItem());}
    case 8->{mc.player.stopUsingItem();mc.options.keyUse.setDown(false);select(mc,0);target(mc,Vec3.atBottomCenterOf(f.shelf.south()).add(.2,.2,0));}
    case 9->{photo="05-Godone-实机-地面掉落食物";}
    case 10->{finish(mc,true);}
   }
  }catch(Exception ex){System.out.println("GODONE_RETRO_LIVE_FAIL "+ex);finish(mc,false);}
 }
 static void select(Minecraft mc,int slot){mc.player.getInventory().selected=slot;mc.getConnection().send(new ServerboundSetCarriedItemPacket(slot));}
 static void target(Minecraft mc,Vec3 at){
  var d=at.subtract(mc.player.getEyePosition());mc.player.setYRot((float)Math.toDegrees(Math.atan2(d.z,d.x))-90);
  mc.player.setXRot(-(float)Math.toDegrees(Math.atan2(d.y,Math.hypot(d.x,d.z))));
 }
 static float depth(Minecraft mc,ItemStack item,boolean inHand){
  var m=mc.getItemRenderer().getModel(item,mc.level,inHand?mc.player:null,0);if(!m.isGui3d())return 0;
  float min=1,max=0;
  for(var q:m.getQuads(null,null,RandomSource.create(7))){
   var v=q.getVertices();int stride=v.length/4;for(int i=0;i<4;i++){float z=Float.intBitsToFloat(v[stride*i+2]);min=Math.min(z,min);max=Math.max(z,max);}
  }return max-min;
 }
 @SubscribeEvent public static void frame(RenderFrameEvent.Post event){
  String name=photo;if(name==null)return;photo=null;
  try(var image=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())){
   image.writeToFile(Path.of("/tmp/godone-retro/liveqa/"+name+".png"));System.out.println("GODONE_RETRO_PHOTO "+name);
  }catch(Exception e){System.out.println("GODONE_RETRO_PHOTO_FAIL "+e);}
 }
 static boolean space(net.minecraft.server.level.ServerLevel l,BlockPos p){
  return l.hasChunkAt(p)&&l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())&&
   l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP)&&!l.canSeeSky(p.above());
 }
 static void setup(ServerPlayer p){
  try{
   var l=p.serverLevel();BlockPos found=null;
   for(int x=-46;x<=40&&found==null;x++)for(int z=20;z<=73&&found==null;z++)for(int y=63;y<=75;y++){
    var q=new BlockPos(x,y,z);
    if(space(l,q)&&space(l,q.north())&&space(l,q.north(2))&&space(l,q.south())&&space(l,q.south(2))&&space(l,q.east())){found=q;break;}
   }
   if(found==null)throw new IllegalStateException("no usable original interior with two views");
   var inventory=p.getInventory().items.stream().map(ItemStack::copy).toList();
   var previous=p.position();float yaw=p.getYRot(),pitch=p.getXRot();int slot=p.getInventory().selected;
   var apple=new ItemEntity(l,found.getX()+.70,found.getY()+.18,found.getZ()+1.55,new ItemStack(Items.APPLE));apple.setNoGravity(true);apple.setDeltaMovement(Vec3.ZERO);
   f=new Fixture(p.getUUID(),found,apple.getUUID(),previous,yaw,pitch,slot,inventory);
   l.setBlockAndUpdate(found,MarketShelf.BLOCK.defaultBlockState().setValue(MarketShelf.FACING,Direction.NORTH));
   MarketShelf.BLOCK.setPlacedBy(l,found,l.getBlockState(found),p,ItemStack.EMPTY);
   if(!(l.getBlockEntity(found) instanceof MarketShelf.Shelf shelf))throw new IllegalStateException("no shelf");
   for(int i=0;i<12;i++){
    var supply=new ItemStack(i%3==0?Items.BREAD:i%3==1?Items.APPLE:Items.IRON_SWORD);
    if(!shelf.configure(p.getUUID(),i,supply,3+i%3)||(i!=1&&i!=7&&!shelf.insertFrom(i,supply)))throw new IllegalStateException("slot "+i);
   }
   apple.setNeverPickUp();apple.setUnlimitedLifetime();l.addFreshEntity(apple);
   p.getInventory().setItem(0,new ItemStack(Items.BREAD));p.getInventory().setItem(1,new ItemStack(Items.IRON_SWORD));
   p.getInventory().setItem(2,new ItemStack(Items.BOW));p.getInventory().setItem(9,new ItemStack(Items.ARROW));
   p.getInventory().setChanged();p.containerMenu.broadcastChanges();
   var pose=Vec3.atBottomCenterOf(found.north(2));p.connection.teleport(pose.x,pose.y,pose.z,0,12);
   System.out.println("GODONE_RETRO_FIXTURE coordinate="+found.asLong());
  }catch(Exception ex){System.out.println("GODONE_RETRO_SETUP_FAIL "+ex);if(f!=null)Minecraft.getInstance().execute(()->finish(Minecraft.getInstance(),false));else stage=99;}
 }
 static void finish(Minecraft mc,boolean good){
  stage=99;mc.options.keyUse.setDown(false);var s=mc.getSingleplayerServer();
  if(s==null||f==null)return;s.execute(()->{
   var p=s.getPlayerList().getPlayer(f.who);if(p==null)return;
   p.stopUsingItem();var l=p.serverLevel();if(l.getEntity(f.drop) instanceof ItemEntity i)i.discard();
   if(l.getBlockState(f.shelf).is(MarketShelf.BLOCK)){l.removeBlockEntity(f.shelf);l.setBlockAndUpdate(f.shelf,Blocks.AIR.defaultBlockState());}
   for(int i=0;i<f.items.size();i++)p.getInventory().setItem(i,f.items.get(i));p.getInventory().selected=f.chosen;
   p.getInventory().setChanged();p.containerMenu.broadcastChanges();
   p.connection.teleport(f.at.x,f.at.y,f.at.z,f.yaw,f.pitch);s.saveEverything(true,true,false);restored=true;
   System.out.println("GODONE_RETRO_LIVE_COMPLETE result="+good+" restored="+restored);
   mc.execute(mc::stop);
  });
 }
}
