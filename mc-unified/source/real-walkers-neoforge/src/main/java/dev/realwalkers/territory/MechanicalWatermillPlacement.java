package dev.realwalkers.territory;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import static dev.realwalkers.territory.MechanicalDriveBlueprint.*;
public final class MechanicalWatermillPlacement {
 private MechanicalWatermillPlacement(){}
 public enum Status{READY,PLACED,REFUSED,FAILED_RESTORED,FAILED_CHANGED}
 public record Result(Status status,BlockPos issue,int edits){}
 public record Power(double flowSquared,float waterWheel,float shaft,float mill,boolean validMill){
   public boolean running(){return flowSquared>.01&&waterWheel!=0&&shaft!=0&&mill!=0&&validMill;}
 }
 private record Edit(BlockPos p,BlockState from,BlockState to){}
 private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
 public static Result preflight(ServerLevel l,BlockPos o,Facing f,Predicate<BlockPos> free,BiPredicate<BlockPos,BlockState> paver){
  return run(l,o,f,free,paver,false);
 }
 public static Result place(ServerLevel l,BlockPos o,Facing f,Predicate<BlockPos> free,BiPredicate<BlockPos,BlockState> paver){
  return run(l,o,f,free,paver,true);
 }
 private static Result run(ServerLevel l,BlockPos o,Facing f,Predicate<BlockPos> free,BiPredicate<BlockPos,BlockState> paver,boolean apply){
  thread(l);var k=build(f);
  if(l.dimension()!=Level.OVERWORLD)return new Result(Status.REFUSED,o,0);
  for(int x=0;x<k.width();x++)for(int z=0;z<k.depth();z++)for(int y=-3;y<=3;y++){
   var p=o.offset(x,y,z);
   if(!loaded(l,p)||!l.getWorldBorder().isWithinBounds(p)||p.getY()<l.getMinBuildHeight()||p.getY()>=l.getMaxBuildHeight()
    ||!free.test(p)||l.getBlockEntity(p)!=null||!l.getFluidState(p).isEmpty())return new Result(Status.REFUSED,p,0);
   var b=l.getBlockState(p);
   boolean soil=b.is(Blocks.DIRT)||b.is(Blocks.COARSE_DIRT);
   boolean surveyed=y==-1&&(b.is(Blocks.STONE_BRICKS)||b.is(Blocks.POLISHED_ANDESITE)||b.is(Blocks.SMOOTH_STONE))&&paver.test(p,b);
   if(y>=0?!b.isAir():!soil&&!surveyed&&!(y==-1&&b.is(Blocks.GRASS_BLOCK)))return new Result(Status.REFUSED,p,0);
  }
  var area=new AABB(o.getX(),o.getY()-3,o.getZ(),o.getX()+k.width(),o.getY()+4,o.getZ()+k.depth());
  if(!l.getEntities((Entity)null,area,e->!e.isRemoved()).isEmpty())return new Result(Status.REFUSED,o,0);
  var cells=new ArrayList<>(k.structure());cells.add(k.lastWater());var edits=new ArrayList<Edit>();
  for(var c:cells){
   var p=at(o,c.pos());var from=l.getBlockState(p);var to=state(c.state());
   if(!from.equals(to)&&!(from.isAir()&&to.isAir()))edits.add(new Edit(p,from,to));
  }
  if(!apply)return new Result(Status.READY,null,edits.size());
  var done=new ArrayList<Edit>();BlockPos issue=null;
  try{
   for(var e:edits){
    issue=e.p;if(!l.getBlockState(e.p).equals(e.from)||!l.setBlock(e.p,e.to,FLAGS))throw new IllegalStateException();
    done.add(e);
   }
   for(var e:done)if(!l.getBlockState(e.p).equals(e.to)){issue=e.p;throw new IllegalStateException();}
  }catch(RuntimeException ex){
   boolean restored=true;
   for(var e:done.reversed())if(!l.getBlockState(e.p).equals(e.to)||!l.setBlock(e.p,e.from,FLAGS))restored=false;
   return new Result(restored?Status.FAILED_RESTORED:Status.FAILED_CHANGED,issue,done.size());
  }
  l.scheduleTick(at(o,k.lastWater().pos()),net.minecraft.world.level.material.Fluids.WATER,1);
  return new Result(Status.PLACED,null,done.size());
 }
 public static Optional<Power> samplePower(ServerLevel l,BlockPos o,Facing f){
  thread(l);var k=build(f);var a=at(o,k.wheel());var b=at(o,k.shaft());var c=at(o,k.mill());var p=at(o,k.flowProbe());
  if(!loaded(l,a)||!loaded(l,b)||!loaded(l,c)||!loaded(l,p))return Optional.empty();
  var water=l.getFluidState(p);
  return Optional.of(new Power(water.isEmpty()||water.isSource()?0:water.getFlow(l,p).horizontalDistanceSqr(),rpm(l,a),rpm(l,b),rpm(l,c),l.getBlockEntity(c) instanceof MillstoneBlockEntity));
 }
 private static boolean loaded(ServerLevel l,BlockPos p){return l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;}
 private static float rpm(ServerLevel l,BlockPos p){return l.getBlockEntity(p) instanceof KineticBlockEntity k?k.getSpeed():0;}
 private static void thread(ServerLevel l){if(!l.getServer().isSameThread())throw new IllegalStateException("server thread only");}
 private static BlockPos at(BlockPos o,Pos p){return o.offset(p.x(),p.y(),p.z());}
 private static BlockState state(String id){
   if(id.equals("minecraft:water[level=0]"))return Blocks.WATER.defaultBlockState();
   var s=BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id.split("\\[",2)[0])).orElseThrow().defaultBlockState();
   if(id.endsWith("[axis=y]"))return s.setValue(BlockStateProperties.AXIS,Direction.Axis.Y);
   if(id.endsWith("[facing=up]"))return s.setValue(BlockStateProperties.FACING,Direction.UP);
   return s;
 }
}
