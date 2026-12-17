package dev.realwalkers;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.joml.Vector3f;
import dev.realwalkers.ArcadeEnergyRules.Module;
import static dev.realwalkers.ArcadeEnergyRules.*;

/** Fictional in-game light emitters with arcade effects; no real firearm internals or ballistics. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class GodoneArcadeArms {
 private static final String STATE="GodoneArcadeCircuit";
 private static final ResourceLocation CELL=id("pixel_cell");
 private static final String[] NAMES={"霓虹脉冲","回声扇束","信标连发","长夜蓄能"};
 private static final String[] ROLES={"轻型点射","三束扇面","按住连续发射","蓄能后释放"};
 private static final String[] MODULES={"无配件","扩容芯片","散热芯片","聚焦芯片"};
 private static final DustParticleOptions[] LIGHTS={
  new DustParticleOptions(new Vector3f(.27f,1f,.77f),.76f),new DustParticleOptions(new Vector3f(1f,.48f,.19f),.83f),
  new DustParticleOptions(new Vector3f(.48f,.9f,1f),.72f),new DustParticleOptions(new Vector3f(.78f,.39f,1f),1.02f)};
 private static String low(Enum<?> e){return e.name().toLowerCase(Locale.ROOT);}
 private static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath("realwalkers",path);}
 private static ResourceLocation moduleId(Module m){return id("arcade_chip_"+low(m));}
 @SubscribeEvent public static void register(RegisterEvent event){
  event.register(Registries.ITEM,CELL,()->new Item(new Item.Properties()));
  for(var m:Module.values())if(m!=Module.NONE)event.register(Registries.ITEM,moduleId(m),()->new Chip(m));
  for(var f:Frame.values())event.register(Registries.ITEM,id("arcade_"+low(f)),()->new Emitter(f));
 }
 private static CompoundTag read(ItemStack item){return item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(STATE);}
 private static Module module(CompoundTag state){
  try{return Module.valueOf(state.getString("Module"));}catch(IllegalArgumentException e){return Module.NONE;}
 }
 private static Item resolve(ResourceLocation key){return BuiltInRegistries.ITEM.getOptional(key).orElseThrow();}
 private static void write(ItemStack i,CompoundTag s){CustomData.update(DataComponents.CUSTOM_DATA,i,t->t.put(STATE,s.copy()));}
 private static void hint(Player p,String msg){p.displayClientMessage(Component.literal(msg),true);}
 private static void status(ServerPlayer p,Frame f,Module m,int count,int heat){
  hint(p,NAMES[f.ordinal()]+"　能量 "+count+"/"+capacity(f,m)+"　热量 "+heat+"%");
 }
 private static final class Chip extends Item{
  final Module style;
  Chip(Module m){super(new Properties().stacksTo(16));style=m;}
 }
 private static final class Emitter extends Item {
  final Frame frame;
  Emitter(Frame f){super(new Properties().stacksTo(1));frame=f;}
  @Override public int getUseDuration(ItemStack stack,LivingEntity user){return frame==Frame.LONG_NIGHT?45:72000;}
  @Override public UseAnim getUseAnimation(ItemStack stack){return UseAnim.BOW;}
  @Override public void appendHoverText(ItemStack i,TooltipContext context,List<Component> tip,TooltipFlag flag){
   var s=read(i);var m=module(s);
   tip.add(Component.literal(ROLES[frame.ordinal()]+" ｜ "+MODULES[m.ordinal()]));
   tip.add(Component.literal("能量 "+s.getInt("Charge")+"/"+capacity(frame,m)+" ｜ 蹲下右键填充像素能芯"));
   tip.add(Component.literal("副手拿芯片，主手拿发射器，蹲下右键更换。"));
  }
  @Override public InteractionResultHolder<ItemStack> use(Level l,Player player,InteractionHand hand){
   var stack=player.getItemInHand(hand);if(hand!=InteractionHand.MAIN_HAND||player.isSpectator())return InteractionResultHolder.pass(stack);
   if(player.isShiftKeyDown()){
    if(player instanceof ServerPlayer p)service(p,stack);
    return InteractionResultHolder.sidedSuccess(stack,l.isClientSide);
   }
   if(l.isClientSide){
    if(frame==Frame.BEACON||frame==Frame.LONG_NIGHT)player.startUsingItem(hand);
    return InteractionResultHolder.success(stack);
   }
   var p=(ServerPlayer)player;
   if(frame==Frame.LONG_NIGHT){
    if(read(stack).getInt("Charge")<frame.energy){hint(p,"能量不足，蹲下右键装填。");return InteractionResultHolder.fail(stack);}
    p.startUsingItem(hand);l.playSound(null,p.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.7f,.55f);
   }else{
    boolean ok=shoot(p,stack,frame);
    if(ok&&frame==Frame.BEACON)p.startUsingItem(hand);
   }
   return InteractionResultHolder.consume(stack);
  }
  @Override public void onUseTick(Level l,LivingEntity entity,ItemStack stack,int left){
   if(!(entity instanceof ServerPlayer p))return;
   if(frame==Frame.BEACON&&(getUseDuration(stack,entity)-left)%frame.interval==0&&getUseDuration(stack,entity)-left>=frame.interval){
    if(!shoot(p,stack,frame))p.stopUsingItem();
   }else if(frame==Frame.LONG_NIGHT&&getUseDuration(stack,entity)-left==frame.windup){
    ((ServerLevel)l).sendParticles(LIGHTS[frame.ordinal()],p.getX(),p.getEyeY()-.45,p.getZ(),7,.25,.12,.25,.01);
    hint(p,"蓄能就绪，松开释放。");
   }
  }
  @Override public void releaseUsing(ItemStack i,Level l,LivingEntity entity,int remaining){
   if(frame==Frame.LONG_NIGHT&&entity instanceof ServerPlayer p&&getUseDuration(i,entity)-remaining>=frame.windup)shoot(p,i,frame);
  }
  @Override public ItemStack finishUsingItem(ItemStack i,Level l,LivingEntity entity){
   if(frame==Frame.LONG_NIGHT&&entity instanceof ServerPlayer p)shoot(p,i,frame);
   return i;
  }
  private void service(ServerPlayer p,ItemStack stack){
   var state=read(stack);var old=module(state);var off=p.getOffhandItem();
   if(off.getItem() instanceof Chip chip){
    if(chip.style==old){hint(p,"已安装"+MODULES[old.ordinal()]+"。");return;}
    // Swapping doesn't erase excess stored energy or duplicate the previous chip.
    if(state.getInt("Charge")>capacity(frame,chip.style)){hint(p,"当前能量超过新芯片容量，先用掉多出的部分。");return;}
    if(old!=Module.NONE&&!p.getAbilities().instabuild&&!p.getInventory().add(new ItemStack(resolve(moduleId(old))))){
     hint(p,"背包放不下拆回的芯片，未更换。");return;
    }
    if(!p.getAbilities().instabuild)off.shrink(1);
    state.putString("Module",chip.style.name());write(stack,state);p.getInventory().setChanged();
    p.swing(InteractionHand.OFF_HAND,true);hint(p,"已换上"+MODULES[chip.style.ordinal()]+"。");return;
   }
   int cap=capacity(frame,old);if(state.getInt("Charge")>=cap){hint(p,"能量已满。");return;}
   var cell=resolve(CELL);ItemStack source=null;
   for(var item:p.getInventory().items)if(item.is(cell)){source=item;break;}
   if(source==null&&off.is(cell))source=off;
   if(source==null&&!p.getAbilities().instabuild){hint(p,"背包没有像素能芯。");return;}
   if(!p.getAbilities().instabuild)source.shrink(1);
   state.putInt("Charge",cap);write(stack,state);
   p.getInventory().setChanged();p.getCooldowns().addCooldown(this,12);p.swing(InteractionHand.MAIN_HAND,true);
   p.serverLevel().playSound(null,p.blockPosition(),SoundEvents.RESPAWN_ANCHOR_CHARGE,SoundSource.PLAYERS,.65f,1.62f);
   status(p,frame,old,cap,state.getInt("Heat"));
  }
 }
 private static boolean shoot(ServerPlayer p,ItemStack stack,Frame f){
  var l=p.serverLevel();long now=l.getGameTime();var s=read(stack);
  if(p.isSpectator()||!p.isAlive()||now<s.getLong("LockUntil"))return false;
  var m=module(s);var result=fire(f,m,s.getInt("Charge"),recovery(s.getInt("Heat"),now-s.getLong("HeatAt"),m));
  s.putInt("Charge",result.remaining());s.putInt("Heat",result.heat());s.putLong("HeatAt",now);s.putLong("LockUntil",now+result.lock());
  write(stack,s);p.getInventory().setChanged();
  if(result.state()!=Outcome.FIRED){
   hint(p,result.state()==Outcome.EMPTY?"能量不足，蹲下右键装填。":"能量核心过热，等它冷却。");return false;
  }
  var start=p.getEyePosition();var forward=p.getLookAngle().normalize();var side=forward.cross(new Vec3(0,1,0)).normalize();
  var targets=new LinkedHashMap<LivingEntity,Float>();
  for(int i=0;i<f.arcs;i++){
   double offset=f.arcs==1?0:(i-1)*fan(f,m);
   var vector=forward.add(side.scale(offset)).normalize();var wanted=start.add(vector.scale(f.reach+(m==Module.VISOR?5:0)));
   var blocked=l.clip(new ClipContext(start,wanted,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));Vec3 end=blocked.getLocation();
   var span=new AABB(start,end).inflate(.42);
   LivingEntity nearest=null;double best=start.distanceToSqr(end);Vec3 impact=end;
   for(var entity:l.getEntitiesOfClass(LivingEntity.class,span,e->e!=p&&e.isAlive()&&!e.isSpectator()&&e.isPickable())){
    var at=entity.getBoundingBox().inflate(.1).clip(start,end);if(at.isEmpty())continue;
    double d=at.get().distanceToSqr(start);
    if(d<best){nearest=entity;best=d;impact=at.get();}
   }
   // Residents and players block the beam without taking damage. No firing through solid blocks.
   if(nearest instanceof Enemy)targets.merge(nearest,f.impact,Float::sum);
   var center=start.add(side.scale(.14)).add(0,-.19,0);
   var trace=impact.subtract(center);int sample=Math.min(15,Math.max(3,(int)trace.length()));
   for(int j=1;j<=sample;j++){
    var v=center.add(trace.scale((double)j/sample));l.sendParticles(LIGHTS[f.ordinal()],v.x,v.y,v.z,1,0,0,0,0);
   }
  }
  for(var hit:targets.entrySet())hit.getKey().hurt(l.damageSources().playerAttack(p),hit.getValue());
  l.playSound(null,p.blockPosition(),f==Frame.ECHO?SoundEvents.FIREWORK_ROCKET_BLAST:SoundEvents.AMETHYST_BLOCK_HIT,SoundSource.PLAYERS,.77f,.8f+f.ordinal()*.19f);
  p.swing(InteractionHand.MAIN_HAND,true);status(p,f,m,result.remaining(),result.heat());return true;
 }
}
