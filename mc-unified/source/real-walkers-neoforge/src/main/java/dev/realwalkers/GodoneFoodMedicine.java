package dev.realwalkers;

import java.util.Locale;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Godone survival fantasy medicine. No real-world substances, doses or treatment are represented. */
@EventBusSubscriber(modid="realwalkers")
public final class GodoneFoodMedicine {
 private static final String MARK="GodoneFictionalFoodEffect";
 private enum Strain {
  TWILIGHT("暮影侵蚀","辉露",80,520), FROST("霜纹侵蚀","焰露",120,680);
  final String name,remedy;final int onset,duration;
  Strain(String name,String remedy,int onset,int duration){this.name=name;this.remedy=remedy;this.onset=onset;this.duration=duration;}
  String id(){return name().toLowerCase(Locale.ROOT);}
  String key(){return "GodoneFantasySickness_"+id();}
 }
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class Registration {
  @SubscribeEvent public static void items(RegisterEvent event){
   for(var type:Strain.values()){
    event.register(Registries.ITEM,id("essence_"+type.id()),()->new Essence(type));
    event.register(Registries.ITEM,id("remedy_"+type.id()),()->new Remedy(type));
   }
  }
 }
 private static ResourceLocation id(String key){return ResourceLocation.fromNamespaceAndPath("realwalkers",key);}
 private static CompoundTag data(ItemStack item){return item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();}
 private static String mark(ItemStack item){return data(item).getString(MARK);}
 private static void tell(Player actor,String message){actor.displayClientMessage(Component.literal(message),true);}
 private static boolean active(LivingEntity target,Strain type){
  return target.level().getGameTime()<target.getPersistentData().getCompound(type.key()).getLong("Until");
 }
 private static final class Essence extends Item {
  private final Strain type;
  Essence(Strain type){super(new Properties().stacksTo(16));this.type=type;}
  @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand){
   var essence=p.getItemInHand(hand);
   if(hand!=InteractionHand.MAIN_HAND)return InteractionResultHolder.pass(essence);
   var food=p.getOffhandItem();
   if(!p.isShiftKeyDown()||food.isEmpty()||!food.has(DataComponents.FOOD)){
    if(!level.isClientSide)tell(p,"副手拿可手持食用的食物，蹲下使用精华；一次处理一份。");
    return InteractionResultHolder.fail(essence);
   }
   if(level.isClientSide)return InteractionResultHolder.success(essence);
   if(!mark(food).isEmpty()){tell(p,"这份食物已经加入侵蚀精华。");return InteractionResultHolder.fail(essence);}
   var treated=food.copyWithCount(1);CustomData.update(DataComponents.CUSTOM_DATA,treated,t->t.putString(MARK,type.id()));
   if(food.getCount()==1)p.setItemInHand(InteractionHand.OFF_HAND,treated);
   else {
    if(!p.getInventory().add(treated)){tell(p,"背包没有空位；食物和精华均未消耗。");return InteractionResultHolder.fail(essence);}
    food.shrink(1);
   }
   if(!p.getAbilities().instabuild)essence.shrink(1);
   p.getInventory().setChanged();p.swing(hand,true);
   level.playSound(null,p.blockPosition(),SoundEvents.BOTTLE_EMPTY,SoundSource.PLAYERS,.7f,1.08f);
   tell(p,"已处理一份食物 · "+type.name);
   return InteractionResultHolder.consume(essence);
  }
 }
 private static final class Remedy extends Item {
  private final Strain type;
  Remedy(Strain type){super(new Properties().stacksTo(16));this.type=type;}
  @Override public UseAnim getUseAnimation(ItemStack item){return UseAnim.DRINK;}
  @Override public int getUseDuration(ItemStack item,LivingEntity target){return 28;}
  @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand){
   var item=p.getItemInHand(hand);p.startUsingItem(hand);return InteractionResultHolder.consume(item);
  }
  @Override public ItemStack finishUsingItem(ItemStack item,Level level,LivingEntity living){
   if(!level.isClientSide){
    if(cure(living,type))item.consume(1,living);
    else if(living instanceof Player p)tell(p,"没有与"+type.remedy+"匹配的侵蚀，药品未消耗。");
   }
   return item;
  }
 }
 private static boolean cure(LivingEntity target,Strain type){
  if(!active(target,type))return false;
  target.getPersistentData().remove(type.key());
  target.level().playSound(null,target.blockPosition(),SoundEvents.GENERIC_DRINK,SoundSource.PLAYERS,.7f,1.1f);
  if(target.level() instanceof ServerLevel l)l.sendParticles(ParticleTypes.HAPPY_VILLAGER,target.getX(),target.getY()+1,target.getZ(),6,.2,.3,.2,.02);
  if(target instanceof Player p)tell(p,type.remedy+"已经阻止"+type.name+"继续发作；现有短时症状会消退。");
  return true;
 }
 @SubscribeEvent public static void eat(LivingEntityUseItemEvent.Finish event){
  var entity=event.getEntity();if(!(entity.level() instanceof ServerLevel level))return;
  var key=mark(event.getItem());if(key.isEmpty())return;
  for(var type:Strain.values())if(type.id().equals(key)){
   long now=level.getGameTime();var contents=entity.getPersistentData();var previous=contents.getCompound(type.key());
   var state=new CompoundTag();boolean continuing=previous.getLong("Until")>now;
   state.putLong("Onset",continuing?previous.getLong("Onset"):now+type.onset);
   state.putLong("Until",now+type.onset+type.duration);
   state.putInt("Strength",continuing?Math.min(3,Math.max(1,previous.getInt("Strength"))+1):1);
   contents.put(type.key(),state);return;
  }
 }
 @SubscribeEvent public static void tick(EntityTickEvent.Post event){
  if(!(event.getEntity() instanceof LivingEntity target)||!(target.level() instanceof ServerLevel level)||!target.isAlive()||target.tickCount%20!=0)return;
  var contents=target.getPersistentData();long now=level.getGameTime();
  for(var type:Strain.values()){
   if(!contents.contains(type.key()))continue;
   var state=contents.getCompound(type.key());
   if(now>=state.getLong("Until")){contents.remove(type.key());continue;}
   if(now<state.getLong("Onset"))continue;
   int strength=Math.clamp(state.getInt("Strength"),1,3);
   boolean peak=now-state.getLong("Onset")>=100;
   target.addEffect(new MobEffectInstance(type==Strain.FROST?MobEffects.MOVEMENT_SLOWDOWN:MobEffects.WEAKNESS,42,peak?strength-1:0,false,true,true));
   if(peak&&strength>=2&&target.getHealth()>=3)target.hurt(level.damageSources().magic(),1);
   if(target instanceof Player p&&(!state.getBoolean("Announced")||(peak&&!state.getBoolean("Peak")))){
    tell(p,peak?"侵蚀加重：可用观察镜检查，再选择对应药品。":"出现异常症状："+(type==Strain.FROST?"行动迟缓":"手脚无力")+"。");
    state.putBoolean("Announced",true);if(peak)state.putBoolean("Peak",true);
   }
  }
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void treat(PlayerInteractEvent.EntityInteract event){
  if(event.getHand()!=InteractionHand.MAIN_HAND||!(event.getEntity() instanceof ServerPlayer doctor)||!doctor.isShiftKeyDown()||
   !(event.getTarget() instanceof Walker patient)||!patient.isAlive()||doctor.isSpectator()||doctor.distanceToSqr(patient)>12.25||!doctor.hasLineOfSight(patient))return;
  var item=doctor.getMainHandItem();
  if(item.getItem() instanceof Remedy remedy){
   event.setCancellationResult(InteractionResult.SUCCESS);event.setCanceled(true);
   if(cure(patient,remedy.type)){
    item.consume(1,doctor);doctor.getInventory().setChanged();doctor.swing(event.getHand(),true);
    patient.getLookControl().setLookAt(doctor,35,35);tell(doctor,"已经给"+patient.getDisplayName().getString()+"使用了"+remedy.type.remedy+"。");
   }else tell(doctor,"药品与当前侵蚀不匹配，没有消耗。");
  }else if(item.is(Items.SPYGLASS)){
   event.setCancellationResult(InteractionResult.SUCCESS);event.setCanceled(true);doctor.swing(event.getHand(),true);
   tell(doctor,diagnosis(patient));
  }
 }
 @SubscribeEvent public static void selfCheck(PlayerInteractEvent.RightClickItem event){
  if(event.getEntity() instanceof ServerPlayer p&&p.isShiftKeyDown()&&event.getHand()==InteractionHand.MAIN_HAND&&event.getItemStack().is(Items.SPYGLASS)){
   var food=p.getOffhandItem();
   if(!food.isEmpty()&&food.has(DataComponents.FOOD)){
    String key=mark(food);String label="未发现 Godone 侵蚀精华。";
    for(var strain:Strain.values())if(strain.id().equals(key)){label="食物检出："+strain.name+"。";break;}
    tell(p,label);
   }else tell(p,diagnosis(p));
   event.setCancellationResult(InteractionResult.SUCCESS);event.setCanceled(true);
  }
 }
 static String clinicalComplaint(LivingEntity patient){
  for(var type:Strain.values())if(active(patient,type)&&patient.level().getGameTime()>=patient.getPersistentData().getCompound(type.key()).getLong("Onset")){
   return type==Strain.FROST?"吃过东西后四肢沉，走路不利索":"吃过东西后全身没力气";
  }
  return "";
 }
 private static String diagnosis(LivingEntity patient){
  String complaint=clinicalComplaint(patient);
  return complaint.isEmpty()?"观察未发现明显异常；单次观察不能排除潜伏问题。":
    "可见异常："+complaint+"。症状不是确诊；可用病历记录问诊和查体结果。";
 }
}
