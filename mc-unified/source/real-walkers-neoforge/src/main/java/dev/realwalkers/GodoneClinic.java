package dev.realwalkers;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.*;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Fictional clinical loop. The records contain observations; there is no hidden answer on the exam UI. */
@EventBusSubscriber(modid="realwalkers")
public final class GodoneClinic {
 private static final ResourceLocation CHART=id("clinical_chart"), SUPPORT=id("recovery_wrap");
 private static final String CLINIC="GodoneClinic", CHART_DATA="GodoneClinicalChart";
 private static final String[] DIFFERENTIAL={"待查","疑似跌伤","疑似冷损伤","疑似低氧","疑似异常摄入"};
 private static final Map<MinecraftServer,Map<UUID,Exam>> EXAMS=new WeakHashMap<>();
 private record Exam(UUID patient,UUID sheet,long finish){}
 private static ResourceLocation id(String id){return ResourceLocation.fromNamespaceAndPath("realwalkers",id);}
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class Registration {
  @SubscribeEvent public static void items(RegisterEvent e){
   e.register(Registries.ITEM,CHART,Chart::new);e.register(Registries.ITEM,SUPPORT,()->new Item(new Item.Properties().stacksTo(16)));
  }
 }
 private static void tell(Player p,String message){p.displayClientMessage(Component.literal(message),true);}
 private static CompoundTag chart(ItemStack item){return item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(CHART_DATA);}
 private static void write(Player doc,ItemStack item,CompoundTag value){
  CustomData.update(DataComponents.CUSTOM_DATA,item,t->t.put(CHART_DATA,value.copy()));doc.getInventory().setChanged();
 }
 private static boolean owned(CompoundTag n,Player p){return !n.hasUUID("Clinician")||n.getUUID("Clinician").equals(p.getUUID());}
 private static boolean isChart(ItemStack item){return item.getItem() instanceof Chart;}
 private static CompoundTag illness(LivingEntity e){return e.getPersistentData().getCompound(CLINIC);}
 private static boolean present(LivingEntity e,CompoundTag n,String name){return n.getLong(name+"Until")>e.level().getGameTime();}
 private static final class Chart extends Item{
  Chart(){super(new Properties().stacksTo(1));}
  @Override public UseAnim getUseAnimation(ItemStack i){return UseAnim.BRUSH;}
  @Override public int getUseDuration(ItemStack i,LivingEntity e){return 50;}
  @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand){
   var i=p.getItemInHand(hand);if(l.isClientSide)return InteractionResultHolder.success(i);
   var n=chart(i);if(!owned(n,p)){tell(p,"这是其他医生的病历。");return InteractionResultHolder.fail(i);}
   if(p.isShiftKeyDown()&&n.hasUUID("Patient")){
    int next=(Math.floorMod(n.getInt("Selected"),DIFFERENTIAL.length)+1)%DIFFERENTIAL.length;
    n.putInt("Selected",next);write(p,i,n);tell(p,"工作诊断选择："+DIFFERENTIAL[next]+"；蹲下点患者记录。");
   }else if(n.hasUUID("Patient")){
    p.sendSystemMessage(Component.literal(n.getString("Name")+"｜问诊："+n.getString("History")+"｜初查："+n.getString("First")+
      "｜工作诊断："+n.getString("Assessment")+"｜复查："+n.getString("FollowUp")));
   }else tell(p,"点 NPC 问诊；副手拿时钟再点同一患者查体。完成后可蹲下使用病历选择工作诊断。");
   return InteractionResultHolder.consume(i);
  }
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void damage(LivingDamageEvent.Post e){
  var target=e.getEntity();if(!(target instanceof Walker||target instanceof ServerPlayer)||!(target.level() instanceof ServerLevel)||e.getNewDamage()<=0)return;
  var source=e.getSource();String issue;
  if(source.is(DamageTypes.FALL))issue="Impact";
  else if(source.is(DamageTypes.FREEZE))issue="Cold";
  else if(source.is(DamageTypeTags.IS_DROWNING))issue="Oxygen";
  else return;
  var n=illness(target);long now=target.level().getGameTime();boolean old=present(target,n,issue);
  int burden=Math.min(12,(old?n.getInt(issue+"Burden"):0)+(int)Math.ceil(e.getNewDamage()));
  n.putInt(issue+"Burden",burden);n.putLong(issue+"Until",now+800L+burden*34L);
  if(issue.equals("Impact"))n.remove("Supported");
  target.getPersistentData().put(CLINIC,n);
 }
 @SubscribeEvent public static void physiology(EntityTickEvent.Post e){
  if(!(e.getEntity() instanceof LivingEntity p)||!(p.level() instanceof ServerLevel)||p.tickCount%20!=0||!p.isAlive()||!p.getPersistentData().contains(CLINIC))return;
  var n=illness(p);boolean i=present(p,n,"Impact"),t=present(p,n,"Cold"),o=present(p,n,"Oxygen");
  if(!i&&!t&&!o){p.getPersistentData().remove(CLINIC);return;}
  if(t||i&&!n.getBoolean("Supported"))p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,36,n.getInt("ImpactBurden")>=8&&i?1:0,false,false,true));
  if(o)p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,36,0,false,false,true));
 }
 private static String history(Walker p){
  var n=illness(p);var notes=new ArrayList<String>();
  if(present(p,n,"Impact"))notes.add("刚才摔了一跤，走动时更不舒服");
  if(present(p,n,"Cold"))notes.add("之前一直很冷，手脚发僵");
  if(present(p,n,"Oxygen"))notes.add("刚从水里出来，缓不过气");
  String food=GodoneFoodMedicine.clinicalComplaint(p);if(!food.isEmpty())notes.add(food);
  return notes.isEmpty()?"病人没有报告明确经过，仍需查体。":String.join("；",notes)+"。";
 }
 private static boolean urgent(Walker p,CompoundTag n){
  return p.getAirSupply()<p.getMaxAirSupply()/3||p.getHealth()<=p.getMaxHealth()*.3f||
    present(p,n,"Impact")&&n.getInt("ImpactBurden")>=8;
 }
 private static String observations(Walker p){
  var n=illness(p);var observations=new ArrayList<String>();
  observations.add(p.getAirSupply()<p.getMaxAirSupply()||present(p,n,"Oxygen")?"呼吸吃力":"未见明显呼吸困难");
  observations.add(p.isFullyFrozen()||present(p,n,"Cold")?"持续发颤":"未见明显寒战");
  if(present(p,n,"Impact"))observations.add(n.getBoolean("Supported")?"已做支护，活动仍需复查":"活动受限，外伤程度仍需判断");
  if(!GodoneFoodMedicine.clinicalComplaint(p).isEmpty())observations.add("病人反复诉全身不适，单凭观察无法确定原因");
  if(urgent(p,n))observations.add("游戏分诊：优先处理；不能以简单支护代替进一步评估");
  return String.join("；",observations);
 }
 private static boolean near(ServerPlayer d,Walker p){return d.isAlive()&&!d.isSpectator()&&p.isAlive()&&d.level()==p.level()&&d.distanceToSqr(p)<=12.25&&d.hasLineOfSight(p);}
 @SubscribeEvent(priority=EventPriority.HIGHEST) public static void interact(PlayerInteractEvent.EntityInteract e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer d)||!(e.getTarget() instanceof Walker p)||!near(d,p)||!isChart(d.getMainHandItem()))return;
  e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
  var level=d.serverLevel();var item=d.getMainHandItem();var n=chart(item);if(!owned(n,d)){tell(d,"这是其他医生的病历。");return;}
  boolean same=n.hasUUID("Patient")&&n.getUUID("Patient").equals(p.getUUID());
  if(!same){
   if(d.isShiftKeyDown()||d.getOffhandItem().is(Items.CLOCK)){tell(d,"先拿病历正常点患者，建立问诊记录。");return;}
   // Preserve the previous patient's record, rather than silently replacing it.
   if(n.hasUUID("Patient")){tell(d,"本病历已归属另一位患者，请用新病历。");return;}
   n.putUUID("Patient",p.getUUID());n.putUUID("Clinician",d.getUUID());n.putUUID("Sheet",UUID.randomUUID());n.putString("Name",p.getDisplayName().getString());
  }
  if(d.getOffhandItem().is(Items.CLOCK)){
   if(EXAMS.computeIfAbsent(level.getServer(),k->new HashMap<>()).putIfAbsent(d.getUUID(),new Exam(p.getUUID(),n.getUUID("Sheet"),level.getGameTime()+24))==null){
    d.startUsingItem(e.getHand());p.getLookControl().setLookAt(d,35,35);tell(d,"保持面对患者，正在观察呼吸与活动。");
   }return;
  }
  if(d.isShiftKeyDown()){
   if(n.getString("First").isEmpty()){tell(d,"先查体再记录工作诊断。");return;}
   String chosen=DIFFERENTIAL[Math.floorMod(n.getInt("Selected"),DIFFERENTIAL.length)];
   n.putString("Assessment",chosen);
   if(SUPPORT.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(d.getOffhandItem().getItem()))){
    var state=illness(p);
    if(!"疑似跌伤".equals(chosen)||!present(p,state,"Impact")||urgent(p,state)||state.getBoolean("Supported")){
     tell(d,"未使用支护带：当前记录或病情不适用。");return;
    }
    state.putBoolean("Supported",true);state.putLong("ImpactUntil",Math.min(state.getLong("ImpactUntil"),level.getGameTime()+300));
    p.getPersistentData().put(CLINIC,state);d.getOffhandItem().consume(1,d);d.swing(InteractionHand.OFF_HAND,true);
    n.putLong("TreatedAt",level.getGameTime());n.putString("Care","已使用支护带");n.remove("FollowUp");
    level.playSound(null,p.blockPosition(),SoundEvents.ARMOR_EQUIP_LEATHER.value(),SoundSource.PLAYERS,.7f,1f);
    tell(d,"已完成游戏内支护。生命值没有瞬间恢复，请稍后复查。");
   }else tell(d,"已记工作诊断："+chosen+"，不是确诊。");
   write(d,item,n);return;
  }
  n.putString("History",history(p));write(d,item,n);
  p.getLookControl().setLookAt(d,35,35);p.swing(InteractionHand.MAIN_HAND);
  level.playSound(null,p.blockPosition(),SoundEvents.VILLAGER_AMBIENT,SoundSource.NEUTRAL,.42f,1f);
  d.sendSystemMessage(Component.literal(p.getDisplayName().getString()+"： "+n.getString("History")));
 }
 @SubscribeEvent public static void exams(ServerTickEvent.Post e){
  var server=e.getServer();if(server.getTickCount()%4!=0)return;
  var queue=EXAMS.get(server);if(queue==null||queue.isEmpty())return;
  for(var iter=queue.entrySet().iterator();iter.hasNext();){
   var pair=iter.next();var exam=pair.getValue();var d=server.getPlayerList().getPlayer(pair.getKey());
   if(d==null){iter.remove();continue;}
   var item=d.getMainHandItem();var n=chart(item);var l=d.serverLevel();
   if(!(l.getEntity(exam.patient) instanceof Walker p)||!near(d,p)||!isChart(item)||!exam.sheet.equals(n.hasUUID("Sheet")?n.getUUID("Sheet"):null)||
     !d.isUsingItem()||!d.getOffhandItem().is(Items.CLOCK)){d.stopUsingItem();iter.remove();continue;}
   if(l.getGameTime()<exam.finish)continue;
   String observed=observations(p);boolean first=n.getString("First").isEmpty();
   n.putString(first?"First":"FollowUp",observed);n.putLong("LastExam",l.getGameTime());write(d,item,n);
   d.stopUsingItem();iter.remove();
   d.sendSystemMessage(Component.literal((first?"初查":"复查")+"："+observed+"。"));
  }
 }
 @SubscribeEvent public static void clear(ServerStoppingEvent e){EXAMS.remove(e.getServer());}
}
