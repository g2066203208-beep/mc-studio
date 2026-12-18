package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import dev.realwalkers.territory.CivicHallDesign;
import dev.realwalkers.territory.NaturalCityDistrict;
import dev.realwalkers.territory.VillageCapitalBlueprints;
import dev.realwalkers.territory.VillageCapitalBlueprints.*;

@EventBusSubscriber(modid="realwalkers")
public final class CivicHallRegistry extends SavedData {
 public enum Desk{SQUAD,PROPERTY}
 public record Hall(BlockPos squad,BlockPos property){}
 private static final Factory<CivicHallRegistry> FACTORY=new Factory<>(CivicHallRegistry::new,CivicHallRegistry::load,null);
 private final Map<String,Hall> halls=new LinkedHashMap<>();
 private final Map<String,Integer> scanCursor=new HashMap<>();
 private static final Map<Facing,Blueprint> OLD=new EnumMap<>(Facing.class);
 static{for(var f:Facing.values())OLD.put(f,VillageCapitalBlueprints.build(Type.TOWN_HALL,f));}
 private static CivicHallRegistry data(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,"godone_civic_halls");}
 private static CivicHallRegistry load(CompoundTag n,HolderLookup.Provider p){
  var r=new CivicHallRegistry();for(var row:n.getList("Halls",Tag.TAG_COMPOUND)){
   var q=(CompoundTag)row;String key=q.getString("Town");BlockPos a=BlockPos.of(q.getLong("Squad")),b=BlockPos.of(q.getLong("Property"));
   if(r.halls.size()<128&&!key.isBlank()&&q.contains("Squad",Tag.TAG_LONG)&&q.contains("Property",Tag.TAG_LONG)&&!a.equals(b)&&a.closerThan(b,24))r.halls.put(key,new Hall(a,b));
  }return r;
 }
 @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider p){
  var all=new ListTag();halls.forEach((key,h)->{var q=new CompoundTag();q.putString("Town",key);q.putLong("Squad",h.squad.asLong());q.putLong("Property",h.property.asLong());all.add(q);});n.put("Halls",all);return n;
 }
 private static boolean lectern(ServerLevel l,BlockPos p){return l.hasChunkAt(p)&&l.getBlockEntity(p) instanceof LecternBlockEntity&&l.getBlockState(p).is(Blocks.LECTERN);}
 private static boolean owns(ServerLevel l,String town,BlockPos p){return SettlementMap.get(l).settlementAt(new ChunkPos(p)).filter(town::equals).isPresent();}
 public static boolean indexed(ServerLevel l,String town){return data(l).halls.containsKey(town);}
 public static Optional<Hall> hall(ServerLevel l,String town){return Optional.ofNullable(data(l).halls.get(town));}
 public static boolean bindBuilt(ServerLevel l,String town,Blueprint plan,int x,int y,int z){
  if(l!=l.getServer().overworld()||town.isBlank())return false;
  var desks=CivicHallDesign.counters(plan);
  if(desks.size()!=2)return false;
  var a=desks.getFirst();var b=desks.getLast();
  var s=new BlockPos(x+a.x(),y+a.y(),z+a.z());var w=new BlockPos(x+b.x(),y+b.y(),z+b.z());
  return bindVerifiedPair(l,town,s,w);
 }
 private static boolean bindVerifiedPair(ServerLevel l,String town,BlockPos s,BlockPos w){
  if(!lectern(l,s)||!lectern(l,w)||!owns(l,town,s)||!owns(l,town,w))return false;
  var d=data(l);var ancient=d.halls.get(town);
  if(ancient!=null&&!ancient.equals(new Hall(s,w))){
   // A second building never steals the registration from a hall that still exists or is not loaded.
   if(!l.hasChunkAt(ancient.squad)||!l.hasChunkAt(ancient.property)||lectern(l,ancient.squad)&&lectern(l,ancient.property))return false;
  }
  d.halls.put(town,new Hall(s,w));d.setDirty();
  placeGuide(l,s,"小队登记","持小队手册蹲下右键本柜台登记，再亲自找队员谈条款。双方签字后才入队。");
  placeGuide(l,w,"土地与委托","持地契右键查本城已挂牌的住宅地块；持验房手册右键查本城建房委托。可在柜台选区块确认购买，也可拿地契到现场看地并确认。");
  return true;
 }
 private static void placeGuide(ServerLevel l,BlockPos pos,String heading,String instruction){
  if(!(l.getBlockEntity(pos) instanceof LecternBlockEntity desk)||!desk.getBook().isEmpty())return;
  var book=new ItemStack(Items.WRITTEN_BOOK);
  book.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(Filterable.passThrough(heading),"阵营办事大厅",0,
      List.of(Filterable.<Component>passThrough(Component.literal(heading+"\n\n"+instruction))),true));
  desk.setBook(book);
  LecternBlock.resetBookState(null,l,pos,l.getBlockState(pos),true);
 }
 /** Match surviving hall architecture before adopting old counters; arbitrary lecterns are not a hall. */
 public static boolean recoverAt(ServerLevel l,String town,BlockPos one){
  if(!lectern(l,one))return false;
  if(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator g){
   var pair=g.civicDesks(l.getSeed(),town).orElse(null);
   if(pair!=null&&(one.equals(pair.squad())||one.equals(pair.property())))
    return bindVerifiedPair(l,town,pair.squad(),pair.property());
  }
  if(!NaturalCityDistrict.hasBuiltTownHall(l,town))return false;
  for(var plan:OLD.values()){
   var desks=CivicHallDesign.counters(plan);if(desks.size()!=2)continue;
   for(var d:desks){
    int bx=one.getX()-d.x(),by=one.getY()-d.y(),bz=one.getZ()-d.z();
    var other=desks.getFirst().equals(d)?desks.getLast():desks.getFirst();
    if(!lectern(l,new BlockPos(bx+other.x(),by+other.y(),bz+other.z())))continue;
    int tried=0,matched=0;
    for(var c:plan.cells()){
     String spec=c.blockState();var p=c.pos();
     if(p.y()<2||!(spec.contains("bookshelf")||spec.contains("dark_prismarine")||spec.contains("stained_glass")||spec.contains("sandstone")))continue;
     if(Math.floorMod(31*p.x()+17*p.y()+13*p.z(),13)>2)continue;
     var at=new BlockPos(bx+p.x(),by+p.y(),bz+p.z());if(!l.hasChunkAt(at))continue;
     tried++;String nativeId=BuiltInRegistries.BLOCK.getKey(l.getBlockState(at).getBlock()).toString();
     if(spec.equals(nativeId)||spec.startsWith(nativeId+"["))matched++;
    }
    if(tried>=25&&matched*100>=tried*85&&bindBuilt(l,town,plan,bx,by,bz))return true;
   }
  }return false;
 }
 public static Optional<String> townAt(ServerLevel l,BlockPos at,Desk desk){
  if(l!=l.getServer().overworld()||!lectern(l,at))return Optional.empty();
  var town=SettlementMap.get(l).settlementAt(new ChunkPos(at));
  if(town.isEmpty())return town;
  var h=hall(l,town.get()).orElse(null);
  if(h==null&&recoverAt(l,town.get(),at))h=hall(l,town.get()).orElse(null);
  return h!=null&&at.equals(desk==Desk.SQUAD?h.squad:h.property)&&lectern(l,h.squad)&&lectern(l,h.property)?town:Optional.empty();
 }
 @SubscribeEvent public static void guide(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||!p.getMainHandItem().isEmpty()||p.isShiftKeyDown()||!(e.getLevel() instanceof ServerLevel l))return;
  var at=e.getPos();if(!lectern(l,at))return;
  var a=townAt(l,at,Desk.SQUAD);var b=townAt(l,at,Desk.PROPERTY);
  if(a.isEmpty()&&b.isEmpty())return;String town=a.orElseGet(b::orElseThrow);
  String faction=GodoneOrigin.catalogue().stream().filter(q->q.id().equals(GodoneNaturalRealms.patron(town))).map(GodoneOrigin.Deity::name).findFirst().orElse(town);
  if(l.getBlockEntity(at) instanceof LecternBlockEntity book&&!book.getBook().isEmpty())return;
  String content=a.isPresent()?"小队登记柜台：持小队手册，蹲下右键登记。":"土地与委托柜台：持地契在柜台买 16×16 挂牌区块；持验房手册查建房委托。";
  p.sendSystemMessage(Component.literal("【"+faction+"办事大厅】"+content));e.setCanceled(true);e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
 }
 @SubscribeEvent public static void scan(ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%40!=0)return;var l=e.getServer().overworld();
  for(var p:l.players()){
   var c=p.chunkPosition();var town=SettlementMap.get(l).settlementAt(c).orElse("");
   var d=data(l);if(town.isBlank()||d.halls.containsKey(town)||!NaturalCityDistrict.hasBuiltTownHall(l,town))continue;
   int slot=Math.floorMod(d.scanCursor.merge(town,1,Integer::sum),81);
   var chunk=l.getChunkSource().getChunkNow(c.x+slot%9-4,c.z+slot/9-4);if(chunk==null)continue;
   for(var entry:chunk.getBlockEntities().entrySet())if(entry.getValue() instanceof LecternBlockEntity&&recoverAt(l,town,entry.getKey()))break;
  }
 }
 private CivicHallRegistry(){}
}
