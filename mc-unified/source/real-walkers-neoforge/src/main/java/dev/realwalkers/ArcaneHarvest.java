package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import static dev.realwalkers.ArcaneElements.*;

@EventBusSubscriber(modid="realwalkers")
public final class ArcaneHarvest{
 private static final ResourceLocation SIPHON=id("element_siphon");
 private static final Map<ServerLevel,Deque<Bolt>> STORMS=new WeakHashMap<>();
 private record Bolt(BlockPos at,long born){}
 private record Key(long chunk,Type type){}
 private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath("realwalkers",s);}
 static ResourceLocation reagent(Type t){return id("arcane_element_"+t.name().toLowerCase(Locale.ROOT));}
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class Registration{
  @SubscribeEvent public static void register(RegisterEvent e){
   e.register(Registries.ITEM,SIPHON,Siphon::new);
   for(var type:Type.values())if(type!=Type.NEUTRAL)e.register(Registries.ITEM,reagent(type),()->new Essence(type));
  }
 }
 static final class Essence extends Item{
  final Type type;Essence(Type t){super(new Properties().stacksTo(32));type=t;}
  @Override public void appendHoverText(ItemStack i,TooltipContext context,List<Component> tip,TooltipFlag flag){
   tip.add(Component.literal("元素分类："+type.label));tip.add(Component.literal("用元素收集器采自："+type.source));
  }
 }
 private static final class Siphon extends Item{
  Siphon(){super(new Properties().stacksTo(1));}
  @Override public void appendHoverText(ItemStack i,TooltipContext context,List<Component> tip,TooltipFlag flag){
   tip.add(Component.literal("副手拿空玻璃瓶，在元素来源处右键采集。"));
   for(var t:Type.values())if(t!=Type.NEUTRAL)tip.add(Component.literal(t.label+"："+t.source));
  }
  @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand){
   var tool=p.getItemInHand(hand);if(hand!=InteractionHand.MAIN_HAND||p.isSpectator())return InteractionResultHolder.pass(tool);
   var hit=getPlayerPOVHitResult(l,p,ClipContext.Fluid.SOURCE_ONLY);
   var target=hit.getType()==HitResult.Type.MISS?p.blockPosition():hit.getBlockPos();
   if(l.isClientSide)return InteractionResultHolder.success(tool);
   if(!(p instanceof ServerPlayer player))return InteractionResultHolder.fail(tool);
   return collect(player,target,hit.getType()!=HitResult.Type.MISS)?InteractionResultHolder.consume(tool):InteractionResultHolder.fail(tool);
  }
  @Override public InteractionResult useOn(UseOnContext c){
   if(c.getHand()!=InteractionHand.MAIN_HAND||c.getPlayer()==null||c.getPlayer().isSpectator())return InteractionResult.PASS;
   if(c.getLevel().isClientSide)return InteractionResult.SUCCESS;
   if(!(c.getPlayer() instanceof ServerPlayer p))return InteractionResult.PASS;
   var hit=getPlayerPOVHitResult(c.getLevel(),p,ClipContext.Fluid.SOURCE_ONLY);
   return collect(p,hit.getType()==HitResult.Type.MISS?c.getClickedPos():hit.getBlockPos(),true)?InteractionResult.CONSUME:InteractionResult.FAIL;
  }
 }
 private static final class Depletion extends SavedData{
  static final Factory<Depletion> FACTORY=new Factory<>(Depletion::new,Depletion::load,null);
  final LinkedHashMap<Key,Long> spent=new LinkedHashMap<>();
  static Depletion load(CompoundTag n,HolderLookup.Provider ignored){
   var d=new Depletion();for(var val:n.getList("Veins",Tag.TAG_COMPOUND)){
    var t=(CompoundTag)val;if(d.spent.size()>=4096)break;
    try{d.spent.put(new Key(t.getLong("Chunk"),Type.valueOf(t.getString("Type"))),t.getLong("After"));}
    catch(IllegalArgumentException ignoredKey){}
   }return d;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
   var list=new ListTag();spent.forEach((k,v)->{var t=new CompoundTag();t.putLong("Chunk",k.chunk);t.putString("Type",k.type.name());t.putLong("After",v);list.add(t);});
   n.put("Veins",list);return n;
  }
 }
 @SubscribeEvent public static void strike(EntityJoinLevelEvent e){
  if(e.loadedFromDisk()||!(e.getEntity() instanceof LightningBolt bolt)||!(e.getLevel() instanceof ServerLevel l))return;
  var q=STORMS.computeIfAbsent(l,k->new ArrayDeque<>());if(q.size()>=24)q.removeFirst();
  q.addLast(new Bolt(bolt.blockPosition(),l.getGameTime()));
 }
 private static void tell(ServerPlayer p,String s){p.displayClientMessage(Component.literal(s),true);}
 private static boolean collect(ServerPlayer p,BlockPos pos,boolean aimed){
  var l=p.serverLevel();long now=l.getGameTime();
  if(!p.isAlive()||!l.hasChunkAt(pos)||!pos.closerToCenterThan(p.position(),5.35)||!l.isInWorldBounds(pos))return false;
  var bottle=p.getOffhandItem();if(!bottle.is(Items.GLASS_BOTTLE)){tell(p,"副手需要空玻璃瓶。");return false;}
  var s=l.getBlockState(pos);var block=s.getBlock();
  var f=l.getFluidState(pos);
  var storms=STORMS.get(l);if(storms!=null)storms.removeIf(x->now-x.born>220);
  boolean lightning=storms!=null&&storms.stream().anyMatch(b->b.at.closerThan(pos,9));
  boolean heat=aimed&&(f.is(FluidTags.LAVA)&&f.isSource()||block instanceof CampfireBlock&&s.getValue(CampfireBlock.LIT));
  boolean water=aimed&&f.is(FluidTags.WATER)&&f.isSource();
  boolean rock=aimed&&pos.getY()<=40&&s.is(BlockTags.BASE_STONE_OVERWORLD);
  boolean wind=!aimed&&p.getY()>=95&&l.canSeeSky(p.blockPosition().above())&&!p.isInWater()&&!p.onGround();
  boolean growth=aimed&&l.canSeeSky(pos.above())&&(s.is(BlockTags.FLOWERS)||s.is(BlockTags.SAPLINGS)||block instanceof CropBlock c&&c.isMaxAge(s));
  boolean dark=aimed&&(l.dimension()==GodoneAbyss.REALM&&l.getBrightness(LightLayer.BLOCK,pos)<=5||
    pos.getY()<=24&&(s.is(Blocks.SCULK)||s.is(Blocks.SCULK_VEIN)));
  Type type=choose(new Signal(heat,water,rock,wind,lightning,growth,dark));
  if(type==Type.NEUTRAL){tell(p,"这里没有可采集的元素。把鼠标指向收集器可查看来源。");return false;}
  var d=l.getDataStorage().computeIfAbsent(Depletion.FACTORY,"godone_arcane_depletion");
  var key=new Key(new ChunkPos(pos).toLong(),type);
  if(d.spent.getOrDefault(key,0L)>now){tell(p,type.label+"在本区块暂时枯竭。");return false;}
  if(d.spent.size()>=4096){d.spent.entrySet().removeIf(e->e.getValue()<=now);if(d.spent.size()>=4096){tell(p,"此地暂时无法汇聚元素。");return false;}}
  var out=new ItemStack(BuiltInRegistries.ITEM.get(reagent(type)));
  if(bottle.getCount()==1&&!p.getAbilities().instabuild)p.setItemInHand(InteractionHand.OFF_HAND,out);
  else{
   if(!p.getInventory().add(out)){tell(p,"背包放不下，空瓶未消耗。");return false;}
   if(!p.getAbilities().instabuild)bottle.shrink(1);
  }
  d.spent.put(key,now+interval(type));d.setDirty();p.getInventory().setChanged();p.swing(InteractionHand.MAIN_HAND,true);
  if(type==Type.STORM&&storms!=null)storms.removeIf(b->b.at.closerThan(pos,9));
  p.getCooldowns().addCooldown(BuiltInRegistries.ITEM.get(SIPHON),12);
  l.playSound(null,pos,SoundEvents.BOTTLE_FILL,SoundSource.PLAYERS,.76f,1.16f);
  tell(p,"取得 "+type.label+"元素 ×1");return true;
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){STORMS.keySet().removeIf(l->l.getServer()==e.getServer());}
}
