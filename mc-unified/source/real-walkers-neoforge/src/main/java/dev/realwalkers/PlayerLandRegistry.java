package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Planned residential parcels only; payments and development are authoritative in the Overworld. */
@EventBusSubscriber(modid="realwalkers")
public final class PlayerLandRegistry {
 public static final ResourceLocation DEED=ResourceLocation.fromNamespaceAndPath("realwalkers","land_plan");
 private static final int COST=120,FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
 private static final int HALF=3;
 public enum Stage{OFFERED,OWNED,DEVELOPED,BUILT}
 public enum Result{NOT_LISTED,NOT_MEMBER,NOT_OWNER,NO_COINS,NO_MATERIALS,UNSAFE,BUY_OK,DEVELOP_OK,BUILD_OK,ALREADY_BUILT}
 public record Plot(String town,Direction street,Stage stage,UUID owner,int floor){
  Plot after(Stage next,UUID newOwner,int height){return new Plot(town,street,next,newOwner,height);}
 }
 private record Edit(BlockPos p,BlockState before,BlockState after){}
 private record Plan(List<Edit> edits,Map<Item,Integer> bill,int floor){}
 private record Frontage(List<Edit> paving,int floor){}
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class ItemsRegistration{
  @SubscribeEvent public static void register(RegisterEvent e){e.register(Registries.ITEM,DEED,()->new Item(new Item.Properties().stacksTo(1)));}
 }
 private static boolean active(ServerLevel l){return l==l.getServer().overworld()&&l.getServer().isSameThread();}
 private static Data data(ServerLevel l){return l.getDataStorage().computeIfAbsent(Data.FACTORY,"godone_land_registry");}
 public static Plot at(ServerLevel l,ChunkPos c){return active(l)?data(l).parcels.get(c.toLong()):null;}
 public static boolean reservedForPlayers(ServerLevel l,ChunkPos c){return at(l,c)!=null;}
 private static boolean inTown(ServerLevel l,ChunkPos c,String town){return SettlementMap.get(l).settlementAt(c).filter(town::equals).isPresent();}
 static boolean member(ServerPlayer p,String town){
  String faction=p.getPersistentData().getCompound("PlayerPersisted").getString("RealWalkersStartFaction");
  var l=p.serverLevel();
  if(faction.isBlank()||faction.equals("wanderer"))return false;
  if(faction.equals(town))return true;
  var map=SettlementMap.get(l);
  String country=map.nationSite(town).map(SettlementMap.NationSite::country).orElse("");
  String homeCountry=map.nationSite(faction).map(SettlementMap.NationSite::country).orElse("");
  return !country.isBlank()&&(country.equals(faction)||country.equals(homeCountry));
 }
 /** Called only for surveyed street-front housing lots, not parks or any public-building sites. */
 public static boolean offer(ServerLevel l,String town,ChunkPos cell,Direction street){
  if(!active(l)||street.getAxis().isVertical()||!inTown(l,cell,town)||l.getChunkSource().getChunkNow(cell.x,cell.z)==null)return false;
  var d=data(l);if(d.parcels.containsKey(cell.toLong())||d.parcels.size()>=20_000)return false;
  if(town.equals("realm_001"))for(int a=-2;a<=2;a++)for(int b=-2;b<=2;b++)
   if(!inTown(l,new ChunkPos(cell.x+a,cell.z+b),town))return false; // leave the actual inset wall corridor and gate shoulders public
  var access=frontage(l,cell,street);
  if(access==null||prepare(l,cell,street,access.floor)==null||!apply(l,access.paving))return false;
  d.parcels.put(cell.toLong(),new Plot(town,street,Stage.OFFERED,null,0));d.setDirty();return true;
 }
 /** A separate no-edit survey for procedurally generated cities. Bare residential gaps only. */
 private static boolean offerGenerated(ServerLevel l,String town,ChunkPos c,Direction street){
  if(!active(l)||!inTown(l,c,town)||reservedForPlayers(l,c)||HouseInspection.holdsListing(l,c)||
      l.getChunkSource().getChunkNow(c.x,c.z)==null)return false;
  for(int u=0;u<16;u++)for(int v=0;v<16;v++){
   var at=ground(l,c.getMinBlockX()+u,c.getMinBlockZ()+v);
   if(!safeNatural(l.getBlockState(at))||!clear(l.getBlockState(at.above()))||
      !clear(l.getBlockState(at.above(2)))||l.getBlockEntity(at)!=null)return false;
  }
  if(prepare(l,c,street)==null)return false;
  var d=data(l);
  d.parcels.put(c.toLong(),new Plot(town,street,Stage.OFFERED,null,0));d.setDirty();
  System.out.println("GODONE_GENERATED_LAND_OFFER town="+town+" chunk="+c+" front="+street);
  return true;
 }
 private static final Map<ServerLevel,Map<String,List<dev.realwalkers.worldgen.CityFirstGenerator.SaleFrontage>>> GENERATED=
     new WeakHashMap<>();
 @SubscribeEvent public static void surveyNewCity(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%120!=0)return;
  var level=e.getServer().overworld();
  if(!(level.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator g))return;
  var seen=new HashSet<String>();
  for(var player:level.players()){
   var town=WantedWarrants.location(level,player.blockPosition());
   if(town.isEmpty()||!seen.add(town))continue;
   long slots=data(level).parcels.values().stream().filter(r->town.equals(r.town())).count();
   if(slots>=4)continue;
   var locations=GENERATED.computeIfAbsent(level,x->new HashMap<>())
       .computeIfAbsent(town,key->g.saleFrontages(level.getSeed(),key));
   for(var location:locations)if(offerGenerated(level,town,location.chunk(),location.street()))break;
  }
 }
 private static int roadY(ServerLevel l,ChunkPos c,Direction street){
  var next=new ChunkPos(c.x+street.getStepX(),c.z+street.getStepZ());
  if(l.getChunkSource().getChunkNow(next.x,next.z)==null)return Integer.MIN_VALUE;
  int x=c.getMiddleBlockX(),z=c.getMiddleBlockZ();
  // Only certify an actual paved frontage at the boundary of this chunk.
  x+=street==Direction.EAST?8:street==Direction.WEST?-9:0;z+=street==Direction.SOUTH?8:street==Direction.NORTH?-9:0;
  int h=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
  int floor=h-1;var b=l.getBlockState(new BlockPos(x,floor,z));if(b.is(Blocks.SNOW))b=l.getBlockState(new BlockPos(x,--floor,z));
  if(frontageRoad(l,b))return floor;
  if(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator)
   for(int n=1;n<=7;n++){
    var candidate=ground(l,x+n*street.getStepX(),z+n*street.getStepZ());
    if(frontageRoad(l,l.getBlockState(candidate)))return candidate.getY();
   }
  return Integer.MIN_VALUE;
 }
 private static boolean paved(BlockState b){return b.is(Blocks.STONE_BRICKS)||b.is(Blocks.COBBLESTONE)||b.is(Blocks.POLISHED_ANDESITE);}
 private static boolean frontageRoad(ServerLevel l,BlockState b){
  return paved(b)||l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator&&
      (b.is(Blocks.GRAVEL)||b.is(Blocks.ANDESITE));
 }
 private static BlockPos ground(ServerLevel l,int x,int z){
  int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
  var p=new BlockPos(x,y,z);return l.getBlockState(p).is(Blocks.SNOW)?p.below():p;
 }
 private static Frontage frontage(ServerLevel l,ChunkPos c,Direction street){
  int present=roadY(l,c,street);if(present!=Integer.MIN_VALUE)return new Frontage(List.of(),present);
  var neighboring=new ChunkPos(c.x+street.getStepX(),c.z+street.getStepZ());
  if(l.getChunkSource().getChunkNow(neighboring.x,neighboring.z)==null||reservedForPlayers(l,neighboring))return null;
  var same=SettlementMap.get(l).settlementAt(c);
  if(same.isEmpty()||!same.equals(SettlementMap.get(l).settlementAt(neighboring)))return null;
  var center=new BlockPos(c.getMiddleBlockX(),0,c.getMiddleBlockZ());
  var outside=center.relative(street,street==Direction.NORTH||street==Direction.WEST?9:8);
  int length=-1,streetHeight=0;
  for(int i=1;i<=8;i++){
   var q=outside.relative(street,i);var floor=ground(l,q.getX(),q.getZ());
   if(paved(l.getBlockState(floor))){length=i;streetHeight=floor.getY();break;}
  }
  if(length<0)return null;
  var right=street.getClockWise();var edits=new ArrayList<Edit>();
  for(int i=length-1;i>=0;i--){
   var q=outside.relative(street,i);var mid=ground(l,q.getX(),q.getZ());
   if(Math.abs(mid.getY()-streetHeight)>1)return null;
   streetHeight=mid.getY();
   for(int w=-1;w<=1;w++){
    var v=q.relative(right,w);var base=ground(l,v.getX(),v.getZ());
    var b=l.getBlockState(base);
    if((!paved(b)&&!safeNatural(b))||Math.abs(base.getY()-streetHeight)>1||
       !clear(l.getBlockState(base.above()))||!clear(l.getBlockState(base.above(2)))||
       l.getBlockEntity(base)!=null||!b.isFaceSturdy(l,base,Direction.UP))return null;
    if(!paved(b))edits.add(new Edit(base,b,Blocks.COBBLESTONE.defaultBlockState()));
   }
  }
  return new Frontage(List.copyOf(edits),streetHeight);
 }
 private static boolean safeNatural(BlockState s){
  return s.getFluidState().isEmpty()&&!s.is(BlockTags.ICE)&&(s.is(BlockTags.DIRT)||s.is(Blocks.STONE)||s.is(Blocks.ANDESITE)||
   s.is(Blocks.GRAVEL)||s.is(Blocks.SNOW_BLOCK));
 }
 private static boolean clear(BlockState b){
  return b.getFluidState().isEmpty()&&(b.isAir()||b.is(Blocks.SNOW)||b.is(Blocks.SHORT_GRASS)||b.is(Blocks.TALL_GRASS)||
    b.is(Blocks.FERN)||b.is(Blocks.LARGE_FERN)||b.is(BlockTags.FLOWERS));
 }
 private static Plan prepare(ServerLevel l,ChunkPos c,Direction street){
  return prepare(l,c,street,roadY(l,c,street));
 }
 private static Plan prepare(ServerLevel l,ChunkPos c,Direction street,int streetFloor){
  if(streetFloor==Integer.MIN_VALUE)return null;
  var n=l.getChunkSource().getChunkNow(c.x,c.z);
  if(n==null||!n.getBlockEntities().isEmpty())return null;
  // No sale over existing roads, roofs, water or a neighbor's construction anywhere in the claimed chunk.
  int hi=Integer.MIN_VALUE,lo=Integer.MAX_VALUE;
  var soil=new ArrayList<BlockPos>();
  for(int u=0;u<16;u++)for(int v=0;v<16;v++){
   int x=c.getMinBlockX()+u,z=c.getMinBlockZ()+v;
   int h=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;var p=new BlockPos(x,h,z);
   if(l.getBlockState(p).is(Blocks.SNOW))p=p.below();
   var top=l.getBlockState(p);
   if(Math.abs(x-c.getMiddleBlockX())<=HALF&&Math.abs(z-c.getMiddleBlockZ())<=HALF){
    if(!safeNatural(top)||!top.isFaceSturdy(l,p,Direction.UP)||
       !clear(l.getBlockState(p.above()))||!clear(l.getBlockState(p.above(2))))return null;
    soil.add(p);hi=Math.max(hi,p.getY());lo=Math.min(lo,p.getY());
   }else if(!safeNatural(top)&&!top.is(BlockTags.ICE)&&!top.is(Blocks.WATER)&&!top.is(Blocks.PACKED_ICE)&&
      !top.is(Blocks.SPRUCE_LOG)&&!top.is(BlockTags.LEAVES)&&!top.is(Blocks.AIR))return null;
  }
  if(hi-lo>2)return null;
  int floor=hi+1;
  var lay=new ArrayList<Edit>();
  for(var p:soil)for(int y=p.getY()+1;y<=floor;y++){
   var at=p.atY(y);var old=l.getBlockState(at);
   if(!clear(old)||l.getBlockEntity(at)!=null)return null;
   lay.add(new Edit(at,old,Blocks.COBBLESTONE.defaultBlockState()));
  }
  var center=new BlockPos(c.getMiddleBlockX(),0,c.getMiddleBlockZ());
  int last=street==Direction.NORTH||street==Direction.WEST?8:7, prev=floor;
  for(int distance=HALF+1;distance<=last;distance++){
   var pos=center.relative(street,distance);
   int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos.getX(),pos.getZ())-1;
   if(l.getBlockState(pos.atY(y)).is(Blocks.SNOW))y--;
   if(!safeNatural(l.getBlockState(pos.atY(y)))||!clear(l.getBlockState(pos.atY(y+2))))return null;
   int remaining=last-distance+1;
   int low=Math.max(y,Math.max(prev-1,streetFloor-remaining)),high=Math.min(y+2,Math.min(prev+1,streetFloor+remaining));
   if(low>high)return null;int next=Math.clamp(streetFloor,low,high);
   for(int h=y+1;h<=next;h++){
    var a=pos.atY(h);var b=l.getBlockState(a);if(!clear(b)||l.getBlockEntity(a)!=null)return null;
    lay.add(new Edit(a,b,Blocks.COBBLESTONE.defaultBlockState()));
   }
   prev=next;
  }
  return new Plan(List.copyOf(lay),Map.of(Items.COBBLESTONE,lay.size()),floor);
 }
 private static boolean put(ServerLevel l,Map<BlockPos,Edit> m,BlockPos p,BlockState next){
  var b=l.getBlockState(p);if(!clear(b)||l.getBlockEntity(p)!=null)return false;
  m.put(p,new Edit(p,b,next));return true;
 }
 /** 7 by 7 starter home; an actual two-block door and two windows, with a roof. */
 private static Plan house(ServerLevel l,ChunkPos c,Plot plot){
  var m=new LinkedHashMap<BlockPos,Edit>();var bill=new LinkedHashMap<Item,Integer>();
  var front=plot.street;var right=front.getClockWise();int y=plot.floor;
  var mid=new BlockPos(c.getMiddleBlockX(),y,c.getMiddleBlockZ());
  for(int u=-HALF;u<=HALF;u++)for(int v=-HALF;v<=HALF;v++){
   var foot=mid.relative(right,u).relative(front,v);
   if(!l.getBlockState(foot).is(Blocks.COBBLESTONE))return null;
   boolean frame=Math.abs(u)==HALF&&Math.abs(v)==HALF;
   for(int h=1;h<=4;h++){
    var p=foot.above(h);boolean rim=Math.abs(u)==HALF||Math.abs(v)==HALF;
    if(h<4&&!rim){if(!clear(l.getBlockState(p)))return null;continue;}
    BlockState state;Item material;
    if(h<=2&&u==0&&v==HALF){
     state=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,front)
       .setValue(DoorBlock.HALF,h==1?DoubleBlockHalf.LOWER:DoubleBlockHalf.UPPER);
     material=h==1?Items.SPRUCE_DOOR:null;
    }else if(h==2&&v==HALF&&Math.abs(u)==2||h==2&&u==HALF&&v==0){
     state=Blocks.GLASS.defaultBlockState();material=Items.GLASS;
    }else if(frame&&h<=3){
     state=Blocks.SPRUCE_LOG.defaultBlockState();material=Items.SPRUCE_LOG;
    }else{
     state=Blocks.SPRUCE_PLANKS.defaultBlockState();material=Items.SPRUCE_PLANKS;
    }
    if(!put(l,m,p,state))return null;
    if(material!=null)bill.merge(material,1,Integer::sum);
   }
  }
  for(int u=-HALF;u<=HALF;u++)for(int v=-2;v<=2;v++){
   int h=5+(2-Math.abs(v));var p=mid.relative(right,u).relative(front,v).above(h);
   var roof=Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,v<0?front:front.getOpposite());
   if(v==0)roof=Blocks.SPRUCE_PLANKS.defaultBlockState();
   if(!put(l,m,p,roof))return null;bill.merge(v==0?Items.SPRUCE_PLANKS:Items.SPRUCE_STAIRS,1,Integer::sum);
   for(int dy=5;dy<h;dy++)if(Math.abs(u)==HALF){
    var fill=mid.relative(right,u).relative(front,v).above(dy);
    if(!put(l,m,fill,Blocks.SPRUCE_PLANKS.defaultBlockState()))return null;
    bill.merge(Items.SPRUCE_PLANKS,1,Integer::sum);
   }
  }
  return new Plan(List.copyOf(m.values()),Map.copyOf(bill),y);
 }
 private static List<ItemStack> debitPlan(ServerPlayer p,Map<Item,Integer> price){
  var result=new ArrayList<>(p.getInventory().items.stream().map(ItemStack::copy).toList());
  for(var q:price.entrySet()){
   int required=q.getValue();var plain=new ItemStack(q.getKey());
   for(var a:result)if(required>0&&ItemStack.isSameItemSameComponents(a,plain)){
    int take=Math.min(required,a.getCount());a.shrink(take);required-=take;
   }
   if(required>0)return null;
  }
  return result;
 }
 private static void debit(ServerPlayer p,List<ItemStack> after){
  var bag=p.getInventory();for(int i=0;i<after.size();i++)if(!ItemStack.matches(bag.items.get(i),after.get(i)))bag.items.set(i,after.get(i));
  bag.setChanged();p.containerMenu.broadcastChanges();
 }
 public static Result act(ServerPlayer p,ChunkPos c){
  var l=p.serverLevel();
  if(!active(l)||p.isSpectator()||!p.isAlive()||!p.chunkPosition().equals(c))return Result.UNSAFE;
  var d=data(l);var row=d.parcels.get(c.toLong());if(row==null||!inTown(l,c,row.town))return Result.NOT_LISTED;
  if(row.stage==Stage.OFFERED)return buyListed(p,c,row);
  if(!p.getUUID().equals(row.owner))return Result.NOT_OWNER;
  if(row.stage==Stage.BUILT)return Result.ALREADY_BUILT;
  var plan=row.stage==Stage.OWNED?prepare(l,c,row.street):house(l,c,row);
  if(plan==null)return Result.UNSAFE;
  var funds=debitPlan(p,plan.bill);if(funds==null)return Result.NO_MATERIALS;
  if(!apply(l,plan.edits))return Result.UNSAFE;
  debit(p,funds);
  boolean base=row.stage==Stage.OWNED;
  d.parcels.put(c.toLong(),row.after(base?Stage.DEVELOPED:Stage.BUILT,p.getUUID(),plan.floor));d.setDirty();
  return base?Result.DEVELOP_OK:Result.BUILD_OK;
 }
 private static Result buyListed(ServerPlayer p,ChunkPos c,Plot row){
  var l=p.serverLevel();var d=data(l);
  if(row==null||row.stage()!=Stage.OFFERED||!inTown(l,c,row.town()))return Result.NOT_LISTED;
   if(HouseInspection.holdsListing(l,c))return Result.UNSAFE;
   if(!member(p,row.town))return Result.NOT_MEMBER;
   if(prepare(l,c,row.street)==null)return Result.UNSAFE;
   var coin=BuiltInRegistries.ITEM.getOptional(PlayerStorefront.COIN).orElse(null);
   var after=coin==null?null:debitPlan(p,Map.of(coin,COST));if(after==null)return Result.NO_COINS;
   debit(p,after);d.parcels.put(c.toLong(),row.after(Stage.OWNED,p.getUUID(),0));d.treasury.merge(row.town,(long)COST,Long::sum);d.setDirty();return Result.BUY_OK;
 }

 /** Display only existing listings and require an explicit, separate confirmation slot. */
 private static final class HallDeeds extends ChestMenu {
  private final ServerPlayer buyer;
  private final BlockPos desk;
  private final String town;
  private final List<Long> lots;
  private final SimpleContainer view;
  private Long selected;
  HallDeeds(int id,Inventory inv,ServerPlayer p,BlockPos desk,String town,List<Long> lots){
   this(id,inv,p,desk,town,lots,new SimpleContainer(27));
  }
  HallDeeds(int id,Inventory inv,ServerPlayer p,BlockPos desk,String town,List<Long> lots,SimpleContainer list){
   super(MenuType.GENERIC_9x3,id,inv,list,3);
   this.buyer=p;this.desk=desk.immutable();this.town=town;this.lots=List.copyOf(lots);this.view=list;
   update();
  }
  private static ItemStack label(Item item,String name){
   var stack=new ItemStack(item);stack.set(DataComponents.CUSTOM_NAME,Component.literal(name));return stack;
  }
  private void update(){
   for(int i=0;i<lots.size();i++){
    var c=new ChunkPos(lots.get(i));var row=at(buyer.serverLevel(),c);
    var available=row!=null&&row.stage()==Stage.OFFERED&&town.equals(row.town());
    view.setItem(i,label(available?Items.MAP:Items.GRAY_DYE,"区块 "+c.x+", "+c.z+" · "+(available?COST+" 天使币":"已下架")));
   }
   if(selected==null)view.setItem(22,label(Items.PAPER,"先选一个 16×16 区块"));
   else{var c=new ChunkPos(selected);view.setItem(22,label(Items.EMERALD,"确认购买 "+c.x+", "+c.z+" · "+COST+" 天使币"));}
   broadcastChanges();
  }
  @Override public boolean stillValid(Player p){
   var level=buyer.serverLevel();
   return p==buyer&&buyer.isAlive()&&!buyer.isSpectator()&&active(level)&&desk.closerToCenterThan(buyer.position(),5)&&
       member(buyer,town)&&CivicHallRegistry.townAt(level,desk,CivicHallRegistry.Desk.PROPERTY).filter(town::equals).isPresent();
  }
  @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
  @Override public void clicked(int i,int button,ClickType type,Player p){
   if(!stillValid(p)||type!=ClickType.PICKUP||button!=0||!getCarried().isEmpty())return;
   if(i>=0&&i<lots.size()){selected=lots.get(i);update();return;}
   if(i!=22||selected==null)return;
   var level=buyer.serverLevel();var chunk=new ChunkPos(selected);
   var row=at(level,chunk);selected=null;
   var result=row==null||!town.equals(row.town())?Result.NOT_LISTED:buyListed(buyer,chunk,row);
   say(buyer,switch(result){
    case BUY_OK->"已买下 16×16 区块 "+chunk.x+", "+chunk.z+"，已登记地契。施工时再到地块。";
    case NO_COINS->"天使币不足，未扣款。";
    case UNSAFE->"地块暂时无法核验，未扣款。";
    case NOT_MEMBER->"只能买本阵营的挂牌土地。";
    default->"这块地已不可购买，未扣款。";
   });
   update();
  }
 }
 private static boolean apply(ServerLevel l,List<Edit> edits){
  var done=new ArrayList<Edit>();
  for(var e:edits){
   if(!l.getBlockState(e.p).equals(e.before)||!l.setBlock(e.p,e.after,FLAGS)){
    for(var old:done.reversed())l.setBlock(old.p,old.before,FLAGS);return false;
   }
   done.add(e);
  }
  return true;
 }
 private static String price(Plan p){
  if(p==null)return "地面不满足施工要求。";
  return p.bill.entrySet().stream().sorted(Comparator.comparing(e->BuiltInRegistries.ITEM.getKey(e.getKey()).toString()))
    .map(e->new ItemStack(e.getKey()).getHoverName().getString()+" ×"+e.getValue()).reduce((a,b)->a+"、"+b).orElse("无");
 }
 @SubscribeEvent(priority=EventPriority.HIGHEST) public static void use(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||
    p.getMainHandItem().isEmpty()||!DEED.equals(BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem())))return;
  var l=p.serverLevel();if(!active(l))return;
  e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
  var c=new ChunkPos(e.getPos());var row=at(l,c);String detail;
  if(l.getBlockState(e.getPos()).is(Blocks.LECTERN)){
   var hall=CivicHallRegistry.townAt(l,e.getPos(),CivicHallRegistry.Desk.PROPERTY);
   if(hall.isEmpty()){say(p,"请到办事大厅的土地与委托柜台。");return;}
   var town=hall.get();
   if(!member(p,town)){say(p,"仅本阵营居民可购买这座城的土地。");return;}
   var offered=data(l).parcels.entrySet().stream().filter(q->q.getValue().stage==Stage.OFFERED&&town.equals(q.getValue().town))
    .sorted(Comparator.comparingInt(q->{var at=new ChunkPos(q.getKey());return Math.abs(at.x-c.x)+Math.abs(at.z-c.z);})).limit(6).toList();
   if(offered.isEmpty()){say(p,"本城暂无已挂牌土地，不把未测地块当成可购买。");return;}
   var lots=offered.stream().map(Map.Entry::getKey).toList();
   var desk=e.getPos().immutable();
   p.openMenu(new SimpleMenuProvider((id,inv,viewer)->new HallDeeds(id,inv,p,desk,town,lots),Component.literal("市政厅 · 按区块买地")));
   return;
  }
  if(!e.getPos().closerToCenterThan(p.position(),4.5)||!p.chunkPosition().equals(c)){say(p,"站在目标区块内再查看或施工。");return;}
  if(row==null){
   var closest=data(l).parcels.entrySet().stream().filter(q->q.getValue().stage==Stage.OFFERED&&member(p,q.getValue().town))
     .min(Comparator.comparingInt(q->{var at=new ChunkPos(q.getKey());return Math.abs(at.x-c.x)+Math.abs(at.z-c.z);}));
   if(closest.isEmpty()){say(p,"本阵营目前没有已挂牌的住宅地块。");return;}
   var at=new ChunkPos(closest.get().getKey());
   say(p,"最近可买住宅地：X "+at.getMiddleBlockX()+" / Z "+at.getMiddleBlockZ()+"，"+COST+" 天使币。");return;
  }
  if(!p.isShiftKeyDown()){
   detail=switch(row.stage){
    case OFFERED->"住宅地块 16×16 · "+COST+" 天使币 · "+(member(p,row.town)?"可在市政厅购买，也可蹲下右键确认":"仅对所属阵营开放");
    case OWNED->"开发地基： "+price(prepare(l,c,row.street));
    case DEVELOPED->"建木屋： "+price(house(l,c,row));
    case BUILT->"住宅已建成。";
   };
  }else detail=switch(act(p,c)){
   case BUY_OK->"买下 16×16 土地，已扣 "+COST+" 天使币。";
   case DEVELOP_OK->"已用背包里的圆石铺成地基。";
   case BUILD_OK->"木屋已建成，材料已从背包扣除。";
   case NO_COINS->"天使币不足，未扣款。";
   case NO_MATERIALS->"材料不足，未扣除、未施工。";
   case NOT_LISTED->"这块地不出售。";case NOT_MEMBER->"只能买本阵营的城内土地。";
   case NOT_OWNER->"只有地块业主能施工。";case ALREADY_BUILT->"这块地的木屋已经建好。";
   case UNSAFE->"地形、道路或现场已改变，未扣除任何物品。";
  };
  say(p,detail);
 }
 private static boolean forbidden(ServerLevel l,BlockPos pos,UUID id){
  var chunk=new ChunkPos(pos);var row=at(l,chunk);
  return row!=null&&(row.owner!=null&&!row.owner.equals(id)||HouseInspection.holdsListing(l,chunk));
 }
 @SubscribeEvent(priority=EventPriority.HIGHEST) public static void breakBlock(BlockEvent.BreakEvent e){
  if(e.getLevel() instanceof ServerLevel l&&forbidden(l,e.getPos(),e.getPlayer().getUUID())&&!HouseInspection.canUndo(l,e.getPos(),e.getPlayer().getUUID())){e.setCanceled(true);if(e.getPlayer() instanceof ServerPlayer p)say(p,"这是别人的住宅地块。");}
 }
 @SubscribeEvent(priority=EventPriority.HIGHEST) public static void placeBlock(BlockEvent.EntityPlaceEvent e){
  if(e.getEntity() instanceof ServerPlayer p&&e.getLevel() instanceof ServerLevel l&&forbidden(l,e.getPos(),p.getUUID())&&!HouseInspection.canPlace(l,e.getPos(),p.getUUID())){e.setCanceled(true);say(p,"这是别人的住宅地块。");}
 }
 private static void say(ServerPlayer p,String t){p.displayClientMessage(Component.literal(t),true);}
 static boolean reserveCityFunds(ServerLevel l,String town,int amount){
  if(!active(l)||amount<=0)return false;var d=data(l);long balance=d.treasury.getOrDefault(town,0L);
  if(balance<amount)return false;
  d.treasury.put(town,balance-amount);d.setDirty();return true;
 }
 static void finishMunicipal(ServerLevel l,ChunkPos c,String town){
  if(!active(l))return;var d=data(l);var row=d.parcels.get(c.toLong());
  if(row==null||row.stage!=Stage.OFFERED||!row.town.equals(town))return;
  var owner=UUID.nameUUIDFromBytes(("godone_municipal:"+town).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  d.parcels.put(c.toLong(),row.after(Stage.BUILT,owner,0));d.setDirty();
 }
 private static final class Data extends SavedData{
  static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::load,null);
  final Map<Long,Plot> parcels=new LinkedHashMap<>();final Map<String,Long> treasury=new HashMap<>();
  static Data load(CompoundTag n,HolderLookup.Provider ignored){
   var d=new Data();
   for(var q:n.getList("Plots",Tag.TAG_COMPOUND)){
    var t=(CompoundTag)q;var side=Direction.byName(t.getString("Street"));
    if(d.parcels.size()>=20_000||side==null||side.getAxis().isVertical()||t.getString("Town").isBlank())continue;
    try{
     var stage=Stage.valueOf(t.getString("Stage"));var owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;
     if((stage==Stage.OFFERED)!=(owner==null))continue;
     d.parcels.put(t.getLong("Chunk"),new Plot(t.getString("Town"),side,stage,owner,t.getInt("Floor")));
    }catch(IllegalArgumentException badRow){}
   }
   var funds=n.getCompound("Treasury");for(var town:funds.getAllKeys())d.treasury.put(town,funds.getLong(town));
   return d;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
   var plots=new ListTag();parcels.forEach((k,p)->{
    var t=new CompoundTag();t.putLong("Chunk",k);t.putString("Town",p.town);t.putString("Street",p.street.getName());
    t.putString("Stage",p.stage.name());if(p.owner!=null)t.putUUID("Owner",p.owner);t.putInt("Floor",p.floor);plots.add(t);
   });
   var money=new CompoundTag();treasury.forEach(money::putLong);n.put("Treasury",money);n.put("Plots",plots);return n;
  }
 }
}
