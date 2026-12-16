package dev.realwalkers.territory;
import java.util.*;
import java.util.function.Predicate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Disposable native proof. On an owned tick hook, call start, tick and close also on server stop. */
public final class MechanicalDriveProof implements AutoCloseable {
 public static final String FLAG="godone.qa.mechanicalDriveProof";
 public enum Result { WAITING, POWERED, MILLED, PASS, FAIL, CLOSED }
 private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
 private final ServerLevel level;
 private final BlockPos wheel,shaft,mill,probe,source;
 private final Set<BlockPos> flow=new HashSet<>();
 private final LinkedHashMap<BlockPos,BlockState> before=new LinkedHashMap<>(),placed=new LinkedHashMap<>();
 private long at; private Result phase=Result.WAITING;
 private boolean conflict;
 private MechanicalDriveProof(ServerLevel l,BlockPos o,MechanicalDriveBlueprint.Kit k){
  level=l;wheel=at(o,k.wheel());shaft=at(o,k.shaft());mill=at(o,k.mill());probe=at(o,k.flowProbe());source=at(o,k.lastWater().pos());
  flow.add(source);
  for(var c:k.structure())if(c.pos().y()==-2&&c.state().equals("minecraft:air"))flow.add(at(o,c.pos()));
 }
 public static MechanicalDriveProof start(ServerLevel l,BlockPos o,MechanicalDriveBlueprint.Facing facing,Predicate<BlockPos> claimedUnreserved){
  if(!Boolean.getBoolean(FLAG)||!l.getServer().isSameThread())throw new IllegalStateException("proof off or not server thread");
  var k=MechanicalDriveBlueprint.build(facing);var run=new MechanicalDriveProof(l,o,k);
  var area=new AABB(o.getX(),o.getY()-3,o.getZ(),o.getX()+k.width(),o.getY()+4,o.getZ()+k.depth());
  if(!l.getEntities((Entity)null,area,e->!e.isRemoved()).isEmpty())throw new IllegalStateException("site occupied");
  for(int x=0;x<k.width();x++)for(int z=0;z<k.depth();z++)for(int y=-3;y<=3;y++){
   var p=o.offset(x,y,z);
   if(!claimedUnreserved.test(p)||!l.getWorldBorder().isWithinBounds(p)||p.getY()<l.getMinBuildHeight()||p.getY()>=l.getMaxBuildHeight()
     ||l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)==null||l.getBlockEntity(p)!=null||!l.getFluidState(p).isEmpty())
       throw new IllegalStateException("unsafe site "+p);
   var s=l.getBlockState(p);
   if(y>=0?!s.isAir():!(s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.COARSE_DIRT)))
       throw new IllegalStateException("not virgin dry turf "+p);
  }
  var order=new ArrayList<>(k.structure());order.add(k.lastWater());
  try{
   for(var c:order){
    var p=at(o,c.pos());var s=state(c.state());run.before.put(p,l.getBlockState(p));
    run.placed.put(p,s);
    if(!l.getBlockState(p).equals(s)&&!l.setBlock(p,s,FLAGS))throw new IllegalStateException("placement refused "+p);
   }
   l.scheduleTick(run.source,net.minecraft.world.level.material.Fluids.WATER,1);
   run.at=l.getGameTime();return run;
  }catch(RuntimeException ex){run.close();throw ex;}
 }
 public Result tick(){
  if(!level.getServer().isSameThread())throw new IllegalStateException("not server thread");
  if(phase==Result.PASS||phase==Result.FAIL||phase==Result.CLOSED)return phase;
  var machine=level.getBlockEntity(mill) instanceof MillstoneBlockEntity m?m:null;
  if(machine==null||level.getGameTime()-at>600)return fail("timeout or missing mill");
  switch(phase){
   case WAITING -> {
    var f=level.getFluidState(probe);
    if(!f.isEmpty()&&!f.isSource()&&f.getFlow(level,probe).horizontalDistanceSqr()>.01
        &&Math.abs(speed(wheel))>0&&Math.abs(speed(shaft))>0&&Math.abs(speed(mill))>0){
      if(!machine.inputInv.getStackInSlot(0).isEmpty()||!machine.inputInv.insertItem(0,new ItemStack(Items.WHEAT),false).isEmpty())return fail("input refused");
      System.out.println("GODONE_CREATE_MILL_POWER wheel="+speed(wheel)+" shaft="+speed(shaft)+" mill="+speed(mill));
      phase=Result.POWERED;at=level.getGameTime();
    }
   }
   case POWERED -> {
    var flour=BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wheat_flour"));
    for(int i=0;i<machine.outputInv.getSlots();i++)if(machine.outputInv.getStackInSlot(i).is(flour)){
      System.out.println("GODONE_CREATE_MILL_OUTPUT "+machine.outputInv.getStackInSlot(i));
      level.setBlock(source,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
      phase=Result.MILLED;at=level.getGameTime();break;
    }
   }
   case MILLED -> {
    if(level.getFluidState(probe).isEmpty()&&speed(wheel)==0&&speed(shaft)==0&&speed(mill)==0){
      phase=Result.PASS;close();if(conflict)return fail("rollback conflict");
      System.out.println("GODONE_CREATE_MILL_PASS native_flour=true stopped=true restored=true");
    }
   }
   default -> {}
  }
  return phase;
 }
 private Result fail(String why){phase=Result.FAIL;close();System.out.println("GODONE_CREATE_MILL_FAIL "+why+" rollbackConflict="+conflict);return phase;}
 private float speed(BlockPos p){return level.getBlockEntity(p) instanceof KineticBlockEntity k?k.getSpeed():0;}
 @Override public void close(){
  if(!level.getServer().isSameThread())throw new IllegalStateException("not server thread");
  if(before.isEmpty())return;
  if(level.getBlockState(mill).equals(placed.get(mill))&&level.getBlockEntity(mill) instanceof MillstoneBlockEntity m){
   for(int i=0;i<m.inputInv.getSlots();i++)m.inputInv.setStackInSlot(i,ItemStack.EMPTY);
   for(int i=0;i<m.outputInv.getSlots();i++)m.outputInv.setStackInSlot(i,ItemStack.EMPTY);
  }
  for(var p:flow)if(before.containsKey(p)&&level.getBlockState(p).is(Blocks.WATER))level.setBlock(p,Blocks.AIR.defaultBlockState(),FLAGS);
  for(var e:before.reversed().entrySet()){
   var p=e.getKey();var cur=level.getBlockState(p);
   if(cur.equals(e.getValue()))continue;
   if(cur.equals(placed.get(p))||flow.contains(p)&&cur.isAir()){
     if(!level.setBlock(p,e.getValue(),FLAGS))conflict=true;
   }else conflict=true;
  }
  before.clear();placed.clear();if(phase!=Result.FAIL&&phase!=Result.PASS)phase=Result.CLOSED;
 }
 private static BlockPos at(BlockPos p,MechanicalDriveBlueprint.Pos x){return p.offset(x.x(),x.y(),x.z());}
 private static BlockState state(String id){
  if(id.equals("minecraft:water[level=0]"))return Blocks.WATER.defaultBlockState();
  var block=BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id.split("\\[",2)[0])).orElseThrow();
  var s=block.defaultBlockState();
  if(id.contains("axis=y"))return s.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS,net.minecraft.core.Direction.Axis.Y);
  if(id.contains("facing=up"))return s.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,net.minecraft.core.Direction.UP);
  return s;
 }
}
