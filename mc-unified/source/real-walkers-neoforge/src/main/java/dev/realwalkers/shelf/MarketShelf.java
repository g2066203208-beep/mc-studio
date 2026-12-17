package dev.realwalkers.shelf;

import com.mojang.serialization.MapCodec;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import dev.realwalkers.GodoneShelfInteractions;
import dev.realwalkers.territory.PhysicalShelfSale;
import java.util.UUID;

@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class MarketShelf extends BaseEntityBlock {
 public static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("realwalkers","market_shelf");
 public static MarketShelf BLOCK;
 public static BlockEntityType<Shelf> TYPE;
 public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
 public static final BooleanProperty JOINED_ABOVE=BooleanProperty.create("joined_above");
 public static final BooleanProperty JOINED_LEFT=BooleanProperty.create("joined_left"), JOINED_RIGHT=BooleanProperty.create("joined_right");
 public static final MapCodec<MarketShelf> CODEC=simpleCodec(MarketShelf::new);
 private static final VoxelShape OUTLINE=Shapes.block();
 private static final int[][] FRAME={
  {0,0,0,2,16,16},{14,0,0,16,16,16},{2,2,0,14,3,16},
  {2,9,0,14,10,16},{2,15,0,14,16,16},{2,3,7,14,15,9}};
 private static final VoxelShape[] SHAPES=new VoxelShape[16];
 static{for(int mask=0;mask<16;mask++)SHAPES[mask]=shape(mask);}
 private static VoxelShape shape(int mask){
  VoxelShape all=Shapes.empty(); boolean turn=(mask&1)!=0, joined=(mask&2)!=0;
  int left=(mask&4)!=0?1:2, right=(mask&8)!=0?15:14;
  for(int[] b:FRAME){
   if(joined&&b[1]==15)continue;
   int lo=b[0]==0?0:b[0]==14?right:left, hi=b[3]==16?16:b[3]==2?left:right;
   all=Shapes.or(all,turn?Block.box(b[2],b[1],lo,b[5],b[4],hi):Block.box(lo,b[1],b[2],hi,b[4],b[5]));
  }
  return all;
 }
 static final int SLOTS=12;
 MarketShelf(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(JOINED_ABOVE,false).setValue(JOINED_LEFT,false).setValue(JOINED_RIGHT,false));}
 @SubscribeEvent public static void register(RegisterEvent e){
  e.register(Registries.BLOCK,ID,()->BLOCK=new MarketShelf(Properties.ofFullCopy(Blocks.SPRUCE_PLANKS).noOcclusion()));
  e.register(Registries.ITEM,ID,()->new BlockItem(BLOCK,new Item.Properties()));
  e.register(Registries.BLOCK_ENTITY_TYPE,ID,()->TYPE=BlockEntityType.Builder.of(Shelf::new,BLOCK).build(null));
 }
 @Override protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
 @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,JOINED_ABOVE,JOINED_LEFT,JOINED_RIGHT);}
 @Override public BlockState getStateForPlacement(BlockPlaceContext c){return layoutState(c.getLevel(),c.getClickedPos(),defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite()));}
 static boolean aligns(BlockState s,BlockState other){
  return other.is(BLOCK)&&other.getValue(FACING).getAxis()==s.getValue(FACING).getAxis();
 }
 static BlockState withAbove(BlockState s,BlockState above){return s.setValue(JOINED_ABOVE,aligns(s,above));}
 static BlockState layoutState(BlockGetter l,BlockPos p,BlockState s){
  var f=s.getValue(FACING);
  return withAbove(s,l.getBlockState(p.above()))
    .setValue(JOINED_LEFT,aligns(s,l.getBlockState(p.relative(f.getCounterClockWise()))))
    .setValue(JOINED_RIGHT,aligns(s,l.getBlockState(p.relative(f.getClockWise()))));
 }
 @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor l,BlockPos p,BlockPos neighbor){
  var f=s.getValue(FACING);
  if(side==Direction.UP)return withAbove(s,other);
  if(side==f.getCounterClockWise())return s.setValue(JOINED_LEFT,aligns(s,other));
  if(side==f.getClockWise())return s.setValue(JOINED_RIGHT,aligns(s,other));
  return super.updateShape(s,side,other,l,p,neighbor);
 }
 @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
 @Override protected BlockState mirror(BlockState s,Mirror m){return m==Mirror.NONE?s:s.rotate(m.getRotation(s.getValue(FACING))).setValue(JOINED_LEFT,s.getValue(JOINED_RIGHT)).setValue(JOINED_RIGHT,s.getValue(JOINED_LEFT));}
 @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return OUTLINE;}
 @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return SHAPES[(s.getValue(FACING).getAxis()==Direction.Axis.X?1:0)|(s.getValue(JOINED_ABOVE)?2:0)|(s.getValue(JOINED_LEFT)?4:0)|(s.getValue(JOINED_RIGHT)?8:0)];}
 @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){
  return l.isClientSide?null:createTickerHelper(t,TYPE,NativeShelfRefill::tick);
 }
 @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Shelf(p,s);}
 @Override public void setPlacedBy(Level level,BlockPos p,BlockState s,LivingEntity placer,ItemStack item){
  if(!level.isClientSide&&placer instanceof ServerPlayer player&&level.getBlockEntity(p) instanceof Shelf shelf){shelf.owner=player.getUUID();shelf.changed();}
 }
 @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){
  if(!s.is(next.getBlock())&&!l.isClientSide&&l.getBlockEntity(p) instanceof Shelf shelf)
   for(ItemStack item:shelf.stock)if(!item.isEmpty())Containers.dropItemStack(l,p.getX()+.5,p.getY()+.5,p.getZ()+.5,item.copy());
  super.onRemove(s,l,p,next,moving);
 }
 static int select(BlockState state,BlockHitResult hit){
  var f=state.getValue(FACING);var d=hit.getDirection();
  if(d!=f&&d!=f.getOpposite())return -1;
  var vec=hit.getLocation().subtract(hit.getBlockPos().getCenter());
  var east=f.getClockWise();
  var x=vec.x*east.getStepX()+vec.z*east.getStepZ();
  if(Math.abs(x)>.415)return -1;
  int col=x<-.125?0:x>.125?2:1; if(d!=f)col=2-col;
  return (d==f?0:6)+(vec.y<.055?0:3)+col;
 }
 private static void say(ServerPlayer p,String s){p.displayClientMessage(Component.literal(s),true);}
 @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,net.minecraft.world.entity.player.Player player,BlockHitResult hit){
  int i=select(s,hit);
  if(i<0)return InteractionResult.PASS;
  if(l.isClientSide)return InteractionResult.SUCCESS;
  if(!(player instanceof ServerPlayer who)||who.isSpectator()||!(l.getBlockEntity(p) instanceof Shelf shelf))return InteractionResult.PASS;
  if(who.isShiftKeyDown()){say(who,shelf.label(i));return InteractionResult.CONSUME;}
  if(shelf.stock[i].isEmpty()){say(who,shelf.label(i));return InteractionResult.CONSUME;}
  var shop=dev.realwalkers.PlayerStorefront.at(who.serverLevel(),p);
  if(shop!=null&&(!shop.open()||!shop.owner().equals(shelf.owner))){say(who,shop.open()?"这不是店主的货架。":"店铺已打烊。");return InteractionResult.CONSUME;}
  var stall=shop!=null?shop.stall():GodoneShelfInteractions.stallAt(who.serverLevel(),p);
  if(stall==null){say(who,"这座货架尚未关联已登记的前台。");return InteractionResult.CONSUME;}
  var res=PhysicalShelfSale.takeFromShelf(who,p.getCenter(),stall,shelf.price[i],shelf.stock[i],()->shelf.removeOne(i));
  say(who,switch(res){case TAKEN->"已拿取一件，请到前台支付 "+shelf.price[i]+" 天使币。";case PAY_FIRST->"请先结清上一件。"; default->"现在不能取货。";});
  return InteractionResult.CONSUME;
 }
 @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState state,Level level,BlockPos pos,net.minecraft.world.entity.player.Player player,InteractionHand hand,BlockHitResult hit){
  int i=select(state,hit);
  if(i<0||hand!=InteractionHand.MAIN_HAND||!player.isShiftKeyDown())return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
  if(level.isClientSide)return ItemInteractionResult.SUCCESS;
  if(!(player instanceof ServerPlayer who)||who.isSpectator()||!who.isAlive()||!(level.getBlockEntity(pos) instanceof Shelf shelf))
   return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
  var shop=dev.realwalkers.PlayerStorefront.at(who.serverLevel(),pos);
  if(shop==null||!shop.owner().equals(shelf.owner))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
  var due=PhysicalShelfSale.due(who).orElse(null);
  if(due!=null){
   var result=PhysicalShelfSale.returnFromShelf(who,pos.getCenter(),shop.stall(),item->shelf.insertFrom(i,item));
   say(who,result==PhysicalShelfSale.Result.RETURNED?"商品已放回，没有扣钱。":"请对准同商品的空位退货，或到前台结账。");
   return ItemInteractionResult.CONSUME;
  }
  if(!shop.owner().equals(who.getUUID()))return ItemInteractionResult.CONSUME;
  if(dev.realwalkers.PlayerStorefront.isCoin(held)){
   if(shelf.offer[i].isEmpty()){say(who,"先上货，再拿一级天使币设价。");return ItemInteractionResult.CONSUME;}
   shelf.configure(who.getUUID(),i,shelf.offer[i],held.getCount());say(who,shelf.label(i));return ItemInteractionResult.CONSUME;
  }
  if(!shelf.stock[i].isEmpty()){say(who,"这个位置已有实物。");return ItemInteractionResult.CONSUME;}
  int price=shelf.offer[i].isEmpty()?1:shelf.price[i];
  if(!shelf.configure(who.getUUID(),i,held,price)||!shelf.insertFrom(i,held)){
   say(who,"无法上架。");return ItemInteractionResult.CONSUME;
  }
  who.getInventory().setChanged();say(who,shelf.label(i));return ItemInteractionResult.CONSUME;
 }
 public static final class Shelf extends BlockEntity{
  final ItemStack[] offer=new ItemStack[SLOTS], stock=new ItemStack[SLOTS];
  final int[] price=new int[SLOTS]; UUID owner, clerk; BlockPos supply;
  Shelf(BlockPos p,BlockState state){super(TYPE,p,state);java.util.Arrays.fill(offer,ItemStack.EMPTY);java.util.Arrays.fill(stock,ItemStack.EMPTY);}
  public boolean configure(UUID editedBy,int i,ItemStack sample,int cost){
   if(i<0||i>=SLOTS||owner==null||!owner.equals(editedBy)||sample.isEmpty()||cost<=0||
       (!stock[i].isEmpty()&&!ItemStack.isSameItemSameComponents(sample,stock[i])))return false;
   offer[i]=sample.copyWithCount(1);price[i]=cost;changed();return true;
  }
  public boolean insertFrom(int i,ItemStack supplied){
   if(i<0||i>=SLOTS||offer[i].isEmpty()||!stock[i].isEmpty()||supplied.isEmpty()||
       !ItemStack.isSameItemSameComponents(offer[i],supplied))return false;
   stock[i]=supplied.split(1);changed();return true;
  }
  void removeOne(int i){stock[i].shrink(1);if(stock[i].isEmpty())stock[i]=ItemStack.EMPTY;changed();}
  public String label(int i){return offer[i].isEmpty()?"未设商品":offer[i].getHoverName().getString()+" · "+price[i]+" 天使币"+(stock[i].isEmpty()?" · 售罄":"");}
  void changed(){setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
  @Override protected void saveAdditional(CompoundTag n,HolderLookup.Provider regs){
   super.saveAdditional(n,regs); if(owner!=null)n.putUUID("Owner",owner);var list=new ListTag();
   for(int i=0;i<SLOTS;i++){if(offer[i].isEmpty())continue;var row=new CompoundTag();row.putInt("Slot",i);row.putInt("Price",price[i]);
    row.put("Offer",offer[i].save(regs));if(!stock[i].isEmpty())row.put("Stock",stock[i].save(regs));list.add(row);}
   n.put("Offers",list); if(clerk!=null&&supply!=null){n.putUUID("Clerk",clerk);n.putLong("Supply",supply.asLong());}
  }
  @Override protected void loadAdditional(CompoundTag n,HolderLookup.Provider regs){
   super.loadAdditional(n,regs);owner=n.hasUUID("Owner")?n.getUUID("Owner"):null;clerk=n.hasUUID("Clerk")?n.getUUID("Clerk"):null;supply=n.contains("Supply")?BlockPos.of(n.getLong("Supply")):null;
   java.util.Arrays.fill(offer,ItemStack.EMPTY);java.util.Arrays.fill(stock,ItemStack.EMPTY);java.util.Arrays.fill(price,0);
   for(Tag t:n.getList("Offers",Tag.TAG_COMPOUND)){var row=(CompoundTag)t;int i=row.getInt("Slot");if(i<0||i>=SLOTS||row.getInt("Price")<=0)continue;
    var o=ItemStack.parseOptional(regs,row.getCompound("Offer"));if(o.isEmpty())continue;
    offer[i]=o.copyWithCount(1);price[i]=row.getInt("Price");
    var v=ItemStack.parseOptional(regs,row.getCompound("Stock"));
    if(!v.isEmpty()&&ItemStack.isSameItemSameComponents(o,v))stock[i]=v.copyWithCount(1);}
  }
  @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){return saveWithoutMetadata(r);}
  @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
 }
 @EventBusSubscriber(modid="realwalkers")
 public static class ServerEvents{
  @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGH)
  public static void manageRealClick(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e){
   if(e.getHand()!=InteractionHand.MAIN_HAND||!e.getEntity().isShiftKeyDown()||
      e.getEntity().getMainHandItem().isEmpty()||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||
      !e.getPos().closerToCenterThan(p.position(),4.5))return;
   var level=p.serverLevel();var state=level.getBlockState(e.getPos());
   if(!state.is(BLOCK))return;
   // Vanilla otherwise skips a block's item-interaction when sneaking with an item.
   var result=BLOCK.useItemOn(p.getMainHandItem(),state,level,e.getPos(),p,InteractionHand.MAIN_HAND,e.getHitVec());
   if(result==ItemInteractionResult.CONSUME||result==ItemInteractionResult.SUCCESS){
    e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
   }
  }
  @SubscribeEvent public static void protect(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e){
   if(e.getLevel().getBlockEntity(e.getPos()) instanceof Shelf h && h.owner!=null && !h.owner.equals(e.getPlayer().getUUID()))e.setCanceled(true);
  }
  @SubscribeEvent public static void commands(RegisterCommandsEvent e){
   e.getDispatcher().register(Commands.literal("godone_shelf_supply")
    .then(Commands.argument("stock",net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
     .then(Commands.argument("clerk",net.minecraft.commands.arguments.EntityArgument.entity()).executes(ctx->{
      var p=ctx.getSource().getPlayerOrException();
      if(!(p.pick(4.5,1,false) instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK||
         !(p.serverLevel().getBlockEntity(hit.getBlockPos()) instanceof Shelf h)||!p.getUUID().equals(h.owner))return 0;
      var stock=net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(ctx,"stock");
      var clerk=net.minecraft.commands.arguments.EntityArgument.getEntity(ctx,"clerk");
      var stall=GodoneShelfInteractions.stallAt(p.serverLevel(),hit.getBlockPos());
      if(!(clerk instanceof dev.realwalkers.Walker)||stall==null||stock.equals(stall.cashier())||!stall.inside().contains(stock.getCenter())||
         !stall.inside().contains(clerk.position())||!(p.serverLevel().getBlockEntity(stock) instanceof BarrelBlockEntity))return 0;
      h.clerk=clerk.getUUID();h.supply=stock;h.changed();say(p,"已指定仓桶和店员。");return 1;
     }))));

   e.getDispatcher().register(Commands.literal("godone_shelf").then(Commands.argument("price",IntegerArgumentType.integer(1,10000)).executes(ctx->{
    var p=ctx.getSource().getPlayerOrException(); var target=p.pick(4.5,1,false);
    if(!(target instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK||!(p.serverLevel().getBlockEntity(hit.getBlockPos()) instanceof Shelf shelf))return 0;
    int i=select(shelf.getBlockState(),hit);var held=p.getMainHandItem();
    if(!shelf.configure(p.getUUID(),i,held,IntegerArgumentType.getInteger(ctx,"price"))){say(p,"只允许店主设价；换货前须先清掉旧货。");return 0;}
    shelf.insertFrom(i,held);say(p,shelf.label(i));return 1;
   })));
  }
 }
}
