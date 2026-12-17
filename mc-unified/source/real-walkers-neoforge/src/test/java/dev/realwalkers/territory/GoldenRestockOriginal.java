package dev.realwalkers.territory;

import java.util.*;
import dev.realwalkers.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Original-save acceptance: seed the stock barrel from verified live crop drops, then let the clerk walk. */
@EventBusSubscriber(modid="realwalkers")
public final class GoldenRestockOriginal{
 private static final TicketType<Long> TICKET=TicketType.create("godone_golden_restock",Long::compareTo);
 private static final Set<ChunkPos> held=new HashSet<>();
 private static final BlockPos STOCK=new BlockPos(821,65,583), CORNER=new BlockPos(822,65,584), TILL=new BlockPos(827,65,582);
 private static final BlockPos[] CROPS={new BlockPos(553,65,545),new BlockPos(553,65,546)};
 private static final BlockPos[] HANG={new BlockPos(820,66,581),new BlockPos(820,66,584)};
 private static final BlockPos[] STAND={new BlockPos(821,65,581),new BlockPos(821,65,584)};
 private static final PhysicalShelfSale.Stall SHOP=new PhysicalShelfSale.Stall("realm_001","golden_wheat",
     new AABB(819,65,578,829,69,588),TILL);
 private static final List<ItemFrame> frames=new ArrayList<>();
 private static final Map<BlockPos,BlockState> oldCrop=new LinkedHashMap<>();
 private static Walker clerk;private static int stage,ticks,entityWait;private static boolean done;
 private static boolean load(ServerLevel l,BlockPos b){
   var c=new ChunkPos(b);if(held.add(c))l.getChunkSource().addRegionTicket(TICKET,c,2,c.toLong());
   return l.getChunkSource().getChunkNow(c.x,c.z)!=null;
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
   var s=e.getServer();var l=s.overworld();if(done||!Boolean.getBoolean("godone.qa.goldenRestock")||
      s.getTickCount()<140||l.players().isEmpty())return;
   if(stage==0){
     boolean ready=load(l,STOCK);for(var p:CROPS)ready &= load(l,p);if(!ready)return;
     if(!(l.getBlockEntity(STOCK) instanceof BarrelBlockEntity b)){fail(l,"dedicated stock barrel missing");return;}
     boolean knownFixtureResidue=Boolean.getBoolean("godone.qa.reconcileRestockFixture")&&
       b.countItem(Items.WHEAT)==2&&b.getItem(0).is(Items.WHEAT)&&b.getItem(0).getCount()==1&&
       b.getItem(1).is(Items.WHEAT)&&b.getItem(1).getCount()==1;
     for(int k=2;k<b.getContainerSize()&&knownFixtureResidue;k++)if(!b.getItem(k).isEmpty())knownFixtureResidue=false;
     if(!b.isEmpty()&&!knownFixtureResidue){fail(l,"dedicated stock barrel not empty");return;}
     frames.clear();
     for(var at:HANG){
       var hits=l.getEntitiesOfClass(ItemFrame.class,new AABB(at).inflate(.6));
       if(hits.isEmpty()&&entityWait++<240)return; // LevelChunk readiness does not mean its entity section has loaded.
       if(hits.size()!=1||!hits.getFirst().getItem().isEmpty()){fail(l,"expected saved empty shelf at "+at+" hits="+hits.size());return;}
       frames.add(hits.getFirst());
     }
     var actual=new ArrayList<ItemStack>();
     for(var p:CROPS){
       var old=l.getBlockState(p);
       if(!old.is(Blocks.WHEAT)||!(old.getBlock() instanceof CropBlock crop)||!crop.isMaxAge(old)){
          fail(l,"not ready "+p);return;
       }
       var wheat=Block.getDrops(old,l,p,null).stream().filter(x->x.is(Items.WHEAT)).findFirst().orElse(null);
       if(wheat==null){fail(l,"no wheat drop");return;}
       actual.add(wheat.copyWithCount(1));
     }
     clerk=Walkers.TYPE.get().create(l);if(clerk==null){fail(l,"clerk spawn unavailable");return;}
     clerk.assignSocial("realm_001","reserved");clerk.setCustomName(net.minecraft.network.chat.Component.literal("黄金麦店掌柜"));
     clerk.moveTo(824.5,65,585.5,0,0);
     if(!l.addFreshEntity(clerk)){fail(l,"clerk spawn refused");return;}
     if(knownFixtureResidue){b.clearContent();b.setChanged();System.out.println("GODONE_GOLDEN_RECONCILED_EXACT_TEST_RESIDUE");}
     for(int i=0;i<CROPS.length;i++){
       var p=CROPS[i];oldCrop.put(p,l.getBlockState(p));
       l.setBlock(p,Blocks.WHEAT.defaultBlockState(),Block.UPDATE_ALL);b.setItem(i,actual.get(i));
     }
     b.setChanged();stage=1;ticks=0;
     System.out.println("GODONE_GOLDEN_REAL_STOCK chest=2 source=original_mature_crop_drops");
   }
   int j=stage-1;ticks++;
   if(ticks==1&&!NpcShelfRestock.schedule(clerk,frames.get(j),route(j),SHOP)){fail(l,"clerk job refused "+j);return;}
   if(!frames.get(j).getItem().isEmpty()&&clerk.getMainHandItem().isEmpty()){
     var b=(BarrelBlockEntity)l.getBlockEntity(STOCK);
     if(!frames.get(j).getItem().is(Items.WHEAT)||b.countItem(Items.WHEAT)!=1-j){fail(l,"inventory failed");return;}
     System.out.println("GODONE_GOLDEN_RESTOCK_ACTUAL slot="+j+" barrel="+b.countItem(Items.WHEAT)+" visibleWheat=1");
     if(++stage==3){
       for(int i=0;i<2;i++)if(!ShelfSupplyLedger.assign(l,clerk,frames.get(i),route(i),SHOP)){
          fail(l,"supply binding failed");return;
       }
       done=true;s.saveEverything(true,false,true);release(l);
       System.out.println("GODONE_GOLDEN_RESTOCK_SAVED clerk="+clerk.getUUID()+" stockedShelves=2");
     }
     ticks=0;
   }else if(ticks>680)fail(l,"clerk did not stock "+j+" pos="+clerk.position()+" hand="+clerk.getMainHandItem());
 }
 private static NpcShelfRestock.Assignment route(int i){return new NpcShelfRestock.Assignment(STOCK,CORNER,STAND[i],Items.WHEAT);}
 private static void fail(ServerLevel l,String why){System.out.println("GODONE_GOLDEN_RESTOCK_STOP "+why);clean(l);done=true;}
 private static void clean(ServerLevel l){
   if(clerk!=null)clerk.discard();
   if(!oldCrop.isEmpty()){
    for(var f:frames)f.setItem(ItemStack.EMPTY);
    if(l.getBlockEntity(STOCK) instanceof BarrelBlockEntity b){b.clearContent();b.setChanged();}
    oldCrop.forEach((p,b)->l.setBlock(p,b,Block.UPDATE_ALL));oldCrop.clear();
    l.getServer().saveEverything(true,false,true);
   }
   release(l);
 }
 private static void release(ServerLevel l){for(var p:held)l.getChunkSource().removeRegionTicket(TICKET,p,2,p.toLong());held.clear();}
 @SubscribeEvent public static void stop(ServerStoppingEvent e){if(!done&&Boolean.getBoolean("godone.qa.goldenRestock"))clean(e.getServer().overworld());}
}
