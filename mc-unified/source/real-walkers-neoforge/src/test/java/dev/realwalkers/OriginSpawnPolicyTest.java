package dev.realwalkers;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.level.ChunkPos;
public final class OriginSpawnPolicyTest{
 public static void main(String[] args){
  for(var id:List.of("villager","mechanical","arcane","undead","illager","angel")){
   if(!GodoneOriginSpawn.acceptsTown(id,"",id)||!GodoneOriginSpawn.acceptsTown("fixed_town",id,id))throw new AssertionError(id);
   if(GodoneOriginSpawn.acceptsTown("realm_001","",id)||GodoneOriginSpawn.acceptsTown("x","dragon",id))throw new AssertionError(id);
  }
  var a=new ChunkPos(-152,233);var b=new ChunkPos(777,-992);var found=new HashSet<ChunkPos>();
  for(int i=0;i<6000;i++){
   var x=GodoneOriginSpawn.wildChunk(a,i,778123L);var y=GodoneOriginSpawn.wildChunk(b,i,778123L);
   if(x.x-a.x!=y.x-b.x||x.z-a.z!=y.z-b.z||Math.abs(x.x-a.x)>52||Math.abs(x.z-a.z)>52)throw new AssertionError();
   found.add(x);
  }
  if(found.size()<100)throw new AssertionError();
  for(var d:Direction.Plane.HORIZONTAL){
   var bed=new BlockPos(-30,74,51);
   var candidates=GodoneOriginSpawn.neighbors(bed,d);
   if(candidates.size()!=6||candidates.contains(bed)||candidates.contains(bed.relative(d.getOpposite())))throw new AssertionError();
  }
  var db=new GodoneOriginSpawn();var uuid=UUID.randomUUID();var other=UUID.randomUUID();
  var home=new GodoneOriginSpawn.Arrival(new BlockPos(-40,90,100),new BlockPos(-41,90,100),"legal_town");
  var wild=new GodoneOriginSpawn.Arrival(new BlockPos(100000,120,-8000),null,"");
  db.arrivals.put(uuid,home);db.arrivals.put(other,wild);
  var newDb=GodoneOriginSpawn.load(db.save(new CompoundTag(),null),null);
  if(!newDb.arrivals.equals(db.arrivals))throw new AssertionError();
  System.out.println("PASS exact six deity mappings, 6000 translated wild probes, four bed orientations, native NBT round trip");
 }
}
