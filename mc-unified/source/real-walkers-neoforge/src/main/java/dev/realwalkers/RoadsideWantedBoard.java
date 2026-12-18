package dev.realwalkers;

import java.util.*;
import dev.realwalkers.territory.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Public, local road bulletins. Playback never edits or seizes an original warrant. */
@EventBusSubscriber(modid="realwalkers")
public final class RoadsideWantedBoard extends SavedData {
 static final String REPLICA="GodoneLocalRoadBulletin";
 static final int MAX_BOARD=96, MAX_NOTICES=4096, NEAR=768;
 static final Factory<RoadsideWantedBoard> FACTORY=new Factory<>(RoadsideWantedBoard::new,RoadsideWantedBoard::load,null);
 record Board(BlockPos root,Direction face){}
 final Map<BlockPos,Board> boards=new LinkedHashMap<>();
 final Map<UUID,CompoundTag> archive=new LinkedHashMap<>();
 static RoadsideWantedBoard db(ServerLevel l){return l.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,"godone_road_bulletins");}

 static long claimDistance(TerritoryHundredPlan.Claim c,BlockPos p){
  int x0=c.minX()*16,z0=c.minZ()*16,x1=(c.maxX()+1)*16-1,z1=(c.maxZ()+1)*16-1;
  int x=Math.max(0,Math.max(x0-p.getX(),p.getX()-x1)),z=Math.max(0,Math.max(z0-p.getZ(),p.getZ()-z1));
  return (long)x*x+(long)z*z;
 }
 static Set<String> nearby(ServerLevel l,BlockPos p){
  var claims=TerritoryHundredRuntime.claims(l.getServer());
  var graph=TerritoryHundredRuntime.roadNetwork(l.getServer()).orElse(null);
  String local=WantedWarrants.location(l,p);
  if(local.isEmpty())local=claims.stream().filter(c->claimDistance(c,p)<=NEAR*NEAR)
    .min(Comparator.<TerritoryHundredPlan.Claim>comparingLong(c->claimDistance(c,p)).thenComparing(TerritoryHundredPlan.Claim::id))
    .map(TerritoryHundredPlan.Claim::id).orElse("");
  if(local.isEmpty())return Set.of();
  Set<String> connected=new HashSet<>();connected.add(local);
  if(graph!=null)for(var edge:graph.links()){
   if(edge.from().equals(local))connected.add(edge.to());
   if(edge.to().equals(local))connected.add(edge.from());
  }
  String home=local;
  Set<String> near=new HashSet<>();near.add(home);
  claims.stream().filter(c->!c.id().equals(home)&&connected.contains(c.id())&&claimDistance(c,p)<=NEAR*NEAR)
    .sorted(Comparator.<TerritoryHundredPlan.Claim>comparingLong(c->claimDistance(c,p)).thenComparing(TerritoryHundredPlan.Claim::id))
    .limit(4).forEach(c->near.add(c.id()));
  return near;
 }
 static Map<BlockPos,BlockState> structure(Board b){
  var root=b.root();var right=b.face().getClockWise();
  Map<BlockPos,BlockState> result=new LinkedHashMap<>();
  for(int k=-1;k<=1;k++)for(int y=1;y<=2;y++)result.put(root.relative(right,k).above(y),Blocks.SPRUCE_PLANKS.defaultBlockState());
  for(int k:new int[]{-1,1})result.put(root.relative(right,k),Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
  for(int k=-1;k<=1;k++)result.put(root.relative(right,k).above(3),(k==0?Blocks.DARK_OAK_PLANKS:Blocks.DARK_OAK_SLAB).defaultBlockState());
  result.put(root.above(3).relative(b.face()),Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING,b.face()));
  return result;
 }
 static boolean recognizedBoard(ServerLevel l,Board b){
  var root=b.root();var right=b.face().getClockWise();
  for(int k=-1;k<=1;k++)for(int y=1;y<=2;y++){
   var p=root.relative(right,k).above(y);if(!l.hasChunkAt(p)||!l.getBlockState(p).is(Blocks.SPRUCE_PLANKS))return false;
  }
  return true;
 }
 static boolean lay(ServerLevel l,Board b,ServerPlayer owner){
  var state=db(l);if(state.boards.size()>=MAX_BOARD||state.boards.containsKey(b.root()))return false;
  var plans=structure(b);var side=b.face().getClockWise();
  for(int k:new int[]{-1,1}){var floor=b.root().relative(side,k).below();
   if(!l.hasChunkAt(floor)||!l.getBlockState(floor).isFaceSturdy(l,floor,Direction.UP))return false;
  }
  for(var pos:plans.keySet())if(!l.hasChunkAt(pos)||!l.isEmptyBlock(pos)
     ||!l.getWorldBorder().isWithinBounds(pos)||owner!=null&&!l.mayInteract(owner,pos))return false;
  for(int k=-1;k<=1;k++)for(int y=1;y<=2;y++){
   var front=b.root().relative(side,k).above(y).relative(b.face());
   if(!l.hasChunkAt(front)||!l.isEmptyBlock(front))return false;
  }
  if(!l.getEntities((net.minecraft.world.entity.Entity)null,new AABB(b.root()).inflate(1.6,0,1.6).expandTowards(0,3,0),e->!e.isSpectator()).isEmpty())return false;
  plans.forEach((p,s)->l.setBlock(p,s,Block.UPDATE_ALL));
  var signPos=b.root().above(3).relative(b.face());
  if(l.getBlockEntity(signPos) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign){
   var lines=sign.getFrontText().setMessage(0,Component.literal("路 边 告 示")).setMessage(1,Component.literal("本地与邻国")).setMessage(2,Component.literal("通 缉 公 示"));
   sign.setText(lines,true);sign.setWaxed(true);sign.setChanged();
   l.sendBlockUpdated(signPos,l.getBlockState(signPos),l.getBlockState(signPos),Block.UPDATE_CLIENTS);
  }
  state.boards.put(b.root(),b);state.setDirty();state.refresh(l,b);return true;
 }
 static void observe(ServerLevel l,WantedNotice notice){
  if(notice.getPersistentData().contains(REPLICA)||notice.demo()||notice.anonymous())return;
  var id=notice.sealId();
  if(WantedWarrants.verify(l,id,notice.target(),notice.city())==null)return;
  var d=db(l);var prev=d.archive.get(id);if(prev==null&&d.archive.size()>=MAX_NOTICES)return;
  var next=notice.noticeData();
  if(prev!=null&&prev.contains("Seen"))next.putLong("Seen",prev.getLong("Seen"));
  else next.putLong("Seen",l.getGameTime());
  if(!next.equals(prev)){d.archive.put(id,next);d.setDirty();}
 }
 void refresh(ServerLevel l,Board b){
  var root=b.root();if(!l.hasChunkAt(root)||!recognizedBoard(l,b))return;
  var allowed=nearby(l,root);var local=WantedWarrants.location(l,root);
  var wanted=archive.entrySet().stream().filter(e->allowed.contains(e.getValue().getString("City"))
      &&e.getValue().hasUUID("Target")
      &&WantedWarrants.verify(l,e.getKey(),e.getValue().getUUID("Target"),e.getValue().getString("City"))!=null)
      .sorted(Comparator.<Map.Entry<UUID,CompoundTag>,Boolean>comparing(e->!local.equals(e.getValue().getString("City")))
       .thenComparing(Comparator.comparingLong((Map.Entry<UUID,CompoundTag> e)->e.getValue().getLong("Seen")).reversed())
       .thenComparing(Map.Entry::getKey)).limit(6).toList();
  var all=l.getEntitiesOfClass(WantedNotice.class,new AABB(root).inflate(6),n->n.getPersistentData().contains(REPLICA)&&n.getPersistentData().getLong(REPLICA)==root.asLong());
  Map<BlockPos,WantedNotice> existing=new HashMap<>();
  for(var n:all){
   var old=existing.putIfAbsent(n.getPos(),n);
   if(old!=null)n.discard();
  }
  var right=b.face().getClockWise();
  for(int i=0;i<6;i++){
   var pos=root.relative(right,i%3-1).above(i<3?2:1).relative(b.face());
   var old=existing.remove(pos);
   if(i>=wanted.size()){if(old!=null)old.discard();continue;}
   var entry=wanted.get(i);if(old!=null&&entry.getKey().equals(old.sealId()))continue;
   if(old!=null)old.discard();
   if(!l.isEmptyBlock(pos))continue;
   var n=new WantedNotice(l,pos,b.face(),entry.getValue().copy());
   n.getPersistentData().putLong(REPLICA,root.asLong());
   if(n.survives())l.addFreshEntity(n);
  }
  existing.values().forEach(WantedNotice::discard);
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%100!=0)return;
  var level=e.getServer().overworld();var d=db(level);
  for(var board:d.boards.values())d.refresh(level,board);
 }
 @SubscribeEvent public static void commands(RegisterCommandsEvent e){
  var install=Commands.literal("godone_road_bulletin").requires(s->s.hasPermission(2));
  install.then(Commands.argument("ground",BlockPosArgument.blockPos()).executes(c->{
   var p=c.getSource().getPlayerOrException();var root=BlockPosArgument.getLoadedBlockPos(c,"ground");
   if(p.serverLevel()!=p.getServer().overworld()||p.distanceToSqr(root.getX()+.5,root.getY()+.5,root.getZ()+.5)>144
      ||!lay(p.serverLevel(),new Board(root,p.getDirection().getOpposite()),p)){
    c.getSource().sendFailure(Component.literal("路边要有三格空位，不能盖在人、路面设施或已有建筑上。"));return 0;
   }
   c.getSource().sendSuccess(()->Component.literal("公开告示板已立，只抄贴本地与附近通路国家的有效通缉令。"),true);return 1;
  }));
  e.getDispatcher().register(install);
 }
 static RoadsideWantedBoard load(CompoundTag tag,HolderLookup.Provider ignored){
  var result=new RoadsideWantedBoard();
  for(Tag raw:tag.getList("Boards",Tag.TAG_COMPOUND)){
   var n=(CompoundTag)raw;var p=BlockPos.of(n.getLong("Pos"));Direction side=Direction.byName(n.getString("Face"));
   if(side!=null&&side.getAxis().isHorizontal()&&result.boards.size()<MAX_BOARD)result.boards.put(p,new Board(p,side));
  }
  for(Tag raw:tag.getList("Notices",Tag.TAG_COMPOUND)){
   var n=(CompoundTag)raw;if(n.hasUUID("Seal")&&n.hasUUID("Target")&&result.archive.size()<MAX_NOTICES)result.archive.put(n.getUUID("Seal"),n);
  }
  return result;
 }
 @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider ignored){
  var a=new ListTag();for(var b:boards.values()){var x=new CompoundTag();x.putLong("Pos",b.root().asLong());x.putString("Face",b.face().getName());a.add(x);}
  var n=new ListTag();archive.values().forEach(n::add);tag.put("Boards",a);tag.put("Notices",n);return tag;
 }
}
