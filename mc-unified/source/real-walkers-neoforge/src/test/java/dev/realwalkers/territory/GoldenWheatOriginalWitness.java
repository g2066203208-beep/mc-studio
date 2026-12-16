package dev.realwalkers.territory;

import java.util.*;
import dev.realwalkers.*;
import dev.realwalkers.work.WorkerInventory;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="realwalkers")
public final class GoldenWheatOriginalWitness {
 private static final TicketType<Long> TICKET=TicketType.create("godone_golden_shop_test",Long::compareTo);
 private static final Set<ChunkPos> held=new HashSet<>();
 private static final BlockPos COUNTER=new BlockPos(827,65,582), PAY=new BlockPos(826,65,583);
 private static final BlockPos[] FRAME={new BlockPos(820,66,581),new BlockPos(820,66,584)};
 private static final BlockPos[] PICK={new BlockPos(821,65,581),new BlockPos(821,65,584)};
 private static final BlockPos[] START={new BlockPos(825,65,585),new BlockPos(823,65,585)};
 private static final BlockPos[] WHEAT={new BlockPos(553,65,543),new BlockPos(553,65,544)};
 private static final PhysicalShelfSale.Stall SHOP=new PhysicalShelfSale.Stall("realm_001","golden_wheat",
     new AABB(819,65,578,829,69,588),COUNTER);
 private static final List<ItemFrame> frames=new ArrayList<>();
 private static final List<Walker> people=new ArrayList<>();
 private static final Map<BlockPos,net.minecraft.world.level.block.state.BlockState> original=new HashMap<>();
 private static int phase,elapsed;private static boolean finished;
 private static boolean load(ServerLevel l,BlockPos p){
   var c=new ChunkPos(p);if(held.add(c))l.getChunkSource().addRegionTicket(TICKET,c,2,c.toLong());
   return l.getChunkSource().getChunkNow(c.x,c.z)!=null;
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post event){
  var s=event.getServer();var l=s.overworld();
  if(finished||!Boolean.getBoolean("godone.qa.goldenShop")||s.getTickCount()<140||l.players().isEmpty())return;
  if(phase==0){
   boolean ready=load(l,COUNTER);for(var p:WHEAT)ready&=load(l,p);
   if(!ready)return;
   if(!(l.getBlockEntity(COUNTER) instanceof BarrelBlockEntity till)||!till.isEmpty()){fail(l,"counter not empty or missing");return;}
   for(int i=0;i<2;i++){
     if(!l.isEmptyBlock(FRAME[i])||!l.isEmptyBlock(PICK[i])||!l.isEmptyBlock(PICK[i].above())||
       !l.isEmptyBlock(START[i])||!l.isEmptyBlock(START[i].above())){fail(l,"occupied path "+i);return;}
     if(!l.getEntitiesOfClass(ItemFrame.class,new AABB(FRAME[i]).inflate(.75)).isEmpty()){fail(l,"existing shelf");return;}
     var wheat=l.getBlockState(WHEAT[i]);
     if(!wheat.is(Blocks.WHEAT)||!(wheat.getBlock() instanceof CropBlock crop)||!crop.isMaxAge(wheat)||Block.getDrops(wheat,l,WHEAT[i],null).stream().noneMatch(a->a.is(Items.WHEAT))){
        fail(l,"no mature crop/drop "+i);return;
     }
     var shelf=new ItemFrame(l,FRAME[i],Direction.EAST);
     if(!shelf.survives()){fail(l,"shelf cannot attach "+i);return;}
   }
   var coin=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("realwalkers:angel_coin_1")).orElse(null);
   if(coin==null){fail(l,"no native coin item");return;}
   for(int i=0;i<2;i++){
    var old=l.getBlockState(WHEAT[i]);original.put(WHEAT[i],old);
    var stack=Block.getDrops(old,l,WHEAT[i],null).stream().filter(a->a.is(Items.WHEAT)).findFirst().orElseThrow().copyWithCount(1);
    if(!l.setBlock(WHEAT[i],Blocks.WHEAT.defaultBlockState(),Block.UPDATE_ALL)){fail(l,"crop not harvested");return;}
    var frame=new ItemFrame(l,FRAME[i],Direction.EAST);frame.setItem(stack);
    if(!l.addFreshEntity(frame)){fail(l,"shelf not placed");return;}frames.add(frame);
    var npc=Walkers.TYPE.get().create(l);
    if(npc==null||!((Object)npc instanceof WorkerInventory wi)){fail(l,"no native NPC work pack");return;}
    npc.setCustomName(net.minecraft.network.chat.Component.literal(i==0?"验收·本地居民":"验收·外来游客"));
    npc.assignSocial(i==0?"realm_001":"realm_002","reserved");
    npc.moveTo(START[i].getX()+.5,START[i].getY(),START[i].getZ()+.5,180,0);
    wi.realwalkersWorkInventory().setItem(0,new ItemStack(coin,4));
    if(!l.addFreshEntity(npc)){fail(l,"NPC not created");return;}people.add(npc);
   }
   phase=1;elapsed=0;
   System.out.println("GODONE_GOLDEN_SHOP_WITNESS_READY realFarmWheat=2 testWallets=true");
  }
  elapsed++;
  int who=phase-1;
  if(who>1)return;
  var npc=people.get(who);var role=who==0?NpcPhysicalShopping.Shopper.RESIDENT:NpcPhysicalShopping.Shopper.VISITOR;
  if(elapsed==1&&!NpcPhysicalShopping.schedule(npc,role,frames.get(who),PICK[who],PAY,SHOP,2,()->true)){
    fail(l,"job not queued "+role);return;
  }
  var bag=((WorkerInventory)(Object)npc).realwalkersWorkInventory();
  if(bag.countItem(Items.WHEAT)==1&&npc.getMainHandItem().isEmpty()&&frames.get(who).getItem().isEmpty()&&
       l.getBlockEntity(COUNTER) instanceof BarrelBlockEntity till&&till.getItem(0).getCount()==(who+1)*2){
    System.out.println("GODONE_GOLDEN_SHOP_ACTUAL_CHECK role="+role+" wheatInPack=1 tillCoins="+till.getItem(0).getCount()+" displayEmpty=true");
    if(++phase==3){
      for(int i=0;i<2;i++)if(!GodoneShelfInteractions.register(l,frames.get(i),SHOP,2)){fail(l,"cannot persist shop index");return;}
      // The shoppers and their seeded QA coins are not persisted; the real shelves and named till are.
      till.clearContent();
      for(var p:people)p.discard();people.clear();original.clear();frames.clear();
      finished=true;s.saveEverything(true,false,true);release(l);
      System.out.println("GODONE_GOLDEN_SHOP_SAVED roles=2 harvested=2 fixtureMoneyRemoved=true");return;
    }
    elapsed=0;return;
  }
  if(elapsed>650)fail(l,"no physical sale "+role+" pos="+npc.position()+" hand="+npc.getMainHandItem());
 }
 private static void fail(ServerLevel l,String why){System.out.println("GODONE_GOLDEN_SHOP_STOP "+why);cleanup(l);finished=true;}
 private static void cleanup(ServerLevel l){
   for(var p:people)p.discard();for(var f:frames)f.discard();people.clear();frames.clear();
   if(!original.isEmpty()&&l.getBlockEntity(COUNTER) instanceof BarrelBlockEntity till)till.clearContent();
   original.forEach((p,b)->l.setBlock(p,b,Block.UPDATE_ALL));original.clear();release(l);
 }
 private static void release(ServerLevel l){for(var c:held)l.getChunkSource().removeRegionTicket(TICKET,c,2,c.toLong());held.clear();}
 @SubscribeEvent public static void stop(ServerStoppingEvent e){if(Boolean.getBoolean("godone.qa.goldenShop")&&!finished)cleanup(e.getServer().overworld());}
}
