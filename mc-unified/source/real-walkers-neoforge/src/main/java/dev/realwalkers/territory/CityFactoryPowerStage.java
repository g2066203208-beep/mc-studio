package dev.realwalkers.territory;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
import static dev.realwalkers.territory.MechanicalDriveBlueprint.Facing;

/** Installs the same verified working module in any already-built eligible factory pad. */
public final class CityFactoryPowerStage {
 private CityFactoryPowerStage(){}
 public record Installed(BlockPos origin,Facing face,int blocks){}
 public static Optional<Installed> place(ServerLevel l,String city,int feet){
  if(ProfiledCityConstruction.running(l.getServer()))return Optional.empty();
  var owned=ProfiledCityConstruction.savedPlots(l,city);
  if(owned.isEmpty())return Optional.empty();
  for(var cell:owned.keySet().stream().filter(c->owned.get(c)==Place.WORKSHOP).sorted().toList()){
   if(l.getChunkSource().getChunkNow(cell.x(),cell.z())==null)continue;
   for(int j=2;j<=9;j++)for(int i=2;i<=9;i++){
    var o=new BlockPos(cell.x()*16+i,feet,cell.z()*16+j);
    if(!l.getBlockState(o.below()).is(Blocks.SMOOTH_STONE))continue;
    for(var face:Facing.values()){
     final var kit=MechanicalDriveBlueprint.build(face);
     if(i+kit.width()>16||j+kit.depth()>16)continue;
     boolean pad=true;
     for(int x=0;x<kit.width();x++)for(int z=0;z<kit.depth();z++)
        if(!l.getBlockState(o.offset(x,-1,z)).is(Blocks.SMOOTH_STONE))pad=false;
     if(!pad)continue;
     var result=MechanicalWatermillPlacement.place(l,o,face,p->owned.get(new Cell(p.getX()>>4,p.getZ()>>4))==Place.WORKSHOP,
       (p,state)->state.is(Blocks.SMOOTH_STONE));
     if(result.status()==MechanicalWatermillPlacement.Status.PLACED)
       return Optional.of(new Installed(o,face,result.edits()));
    }
   }
  }
  return Optional.empty();
 }
}
