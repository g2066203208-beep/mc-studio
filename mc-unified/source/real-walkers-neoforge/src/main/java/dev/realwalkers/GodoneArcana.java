package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.joml.Vector3f;
import static dev.realwalkers.ArcaneCurves.*;
import dev.realwalkers.ArcaneElements.Type;

@EventBusSubscriber(modid="realwalkers")
public final class GodoneArcana {
 private static final String SHEET="GodoneArcaneComposition";
 private static final ResourceLocation CODEX=id("arcane_codex"), DUST=id("arcane_powder");
 private enum Slot{CURVE,EFFECT,TEMPO,PLANE,SCALE}
 private static final Map<ServerLevel,Map<UUID,Cast>> LIVE=new WeakHashMap<>();
 private static final DustParticleOptions[] PARTICLES={
  hue(.65f,.34f,1), hue(1,.66f,.23f),hue(.25f,.8f,1),hue(.94f,.92f,.46f),hue(.46f,.98f,.56f),hue(.56f,.66f,1)};
 private static final DustParticleOptions[] ELEMENT_COLOR={
  hue(.65f,.34f,1),hue(1,.42f,.19f),hue(.22f,.7f,.98f),hue(.82f,.61f,.34f),hue(.75f,.94f,.92f),
  hue(.98f,.88f,.28f),hue(.36f,.98f,.42f),hue(.54f,.22f,.68f)};
 private static final class Cast{
  final Spell spell;final Type element;final Vec3 core,u,v,w;final Set<UUID> hit=new HashSet<>();final long at;
  int frame;Vec3 prev;
  Cast(Spell spell,Type element,Vec3 core,Vec3 u,Vec3 v,Vec3 w,long at){this.spell=spell;this.element=element;this.core=core;this.u=u;this.v=v;this.w=w;this.at=at;}
  Vec3 point(int i){
   var q=path(spell.shape()).get(i);double scale=spell.scale().radius*(element==Type.WIND?1.18:1);
   return core.add(u.scale(q.x()*scale)).add(v.scale(q.y()*scale)).add(w.scale(q.z()*scale));
  }
 }
 private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath("realwalkers",s);}
 private static DustParticleOptions hue(float r,float g,float b){return new DustParticleOptions(new Vector3f(r,g,b),.88f);}
 private static CompoundTag tag(ItemStack stack){return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(SHEET);}
 private static <T extends Enum<T>> T value(T[] choices,int index){return choices[Math.floorMod(index,choices.length)];}
 private static Spell spell(CompoundTag n){return new Spell(value(Shape.values(),n.getInt("CURVE")),value(Effect.values(),n.getInt("EFFECT")),
   value(Tempo.values(),n.getInt("TEMPO")),value(Plane.values(),n.getInt("PLANE")),value(Scale.values(),n.getInt("SCALE")));}
 private static Type element(CompoundTag n){return value(Type.values(),n.getInt("Element"));}
 private static String name(Spell s){return s.shape().display+" · "+s.effect().display+" · "+s.tempo().display+" · "+s.plane().display+" · "+s.scale().display;}
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class Register{
  @SubscribeEvent public static void items(RegisterEvent e){
   e.register(Registries.ITEM,CODEX,Codex::new);e.register(Registries.ITEM,DUST,()->new Item(new Item.Properties()));
   for(var slot:Slot.values())e.register(Registries.ITEM,id("arcane_rune_"+slot.name().toLowerCase(Locale.ROOT)),()->new Rune(slot));
  }
 }
 private static final class Rune extends Item{
  final Slot slot;Rune(Slot slot){super(new Properties().stacksTo(1));this.slot=slot;}
 }
 private static final class Codex extends Item{
  Codex(){super(new Properties().stacksTo(1));}
  @Override public void appendHoverText(ItemStack i,TooltipContext ctx,List<Component> lines,TooltipFlag flag){
   lines.add(Component.literal(element(tag(i)).label+" · "+name(spell(tag(i)))));
   lines.add(Component.literal("副手拿符文或元素瓶，蹲下右键编排；站立右键施法。"));
  }
  @Override public InteractionResultHolder<ItemStack> use(Level l,Player who,InteractionHand hand){
   var item=who.getItemInHand(hand);if(hand!=InteractionHand.MAIN_HAND||who.isSpectator())return InteractionResultHolder.pass(item);
   if(l.isClientSide)return InteractionResultHolder.success(item);
   if(!(who instanceof ServerPlayer p))return InteractionResultHolder.fail(item);
   var n=tag(item);
   if(p.isShiftKeyDown()){
    if(p.getOffhandItem().getItem() instanceof Rune rune){
     String key=rune.slot.name();n.putInt(key,n.getInt(key)+1);CustomData.update(DataComponents.CUSTOM_DATA,item,t->t.put(SHEET,n));
     p.getInventory().setChanged();l.playSound(null,p.blockPosition(),SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.65f,1.06f);
    }else if(p.getOffhandItem().getItem() instanceof ArcaneHarvest.Essence a){
     n.putInt("Element",a.type.ordinal());CustomData.update(DataComponents.CUSTOM_DATA,item,t->t.put(SHEET,n));p.getInventory().setChanged();
    }else if(DUST.equals(BuiltInRegistries.ITEM.getKey(p.getOffhandItem().getItem()))){
     n.putInt("Element",0);CustomData.update(DataComponents.CUSTOM_DATA,item,t->t.put(SHEET,n));p.getInventory().setChanged();
    }
    msg(p,element(n).label+" · "+name(spell(n)));return InteractionResultHolder.consume(item);
   }
   return invoke(p,spell(n),element(n))?InteractionResultHolder.consume(item):InteractionResultHolder.fail(item);
  }
 }
 private static void msg(ServerPlayer p,String s){p.displayClientMessage(Component.literal(s),true);}
 private static boolean pay(ServerPlayer p,int cost,Type type){
  if(p.getAbilities().instabuild)return true;var dust=BuiltInRegistries.ITEM.getOptional(type==Type.NEUTRAL?DUST:ArcaneHarvest.reagent(type)).orElse(null);
  if(dust==null)return false;
  var bag=p.getInventory().items;var off=p.getOffhandItem();
  if(bag.stream().filter(i->i.is(dust)).mapToInt(ItemStack::getCount).sum()+(off.is(dust)?off.getCount():0)<cost)return false;
  for(var i:bag)if(i.is(dust)&&cost>0){int take=Math.min(i.getCount(),cost);i.shrink(take);cost-=take;}
  if(cost>0&&off.is(dust))off.shrink(cost);p.getInventory().setChanged();return true;
 }
 private static boolean invoke(ServerPlayer p,Spell spell,Type type){
  var level=p.serverLevel();var casts=LIVE.computeIfAbsent(level,k->new LinkedHashMap<>());
  if(casts.containsKey(p.getUUID())||casts.size()>=12){msg(p,"上一道法阵还未消散。");return false;}
  var f=p.getLookAngle().normalize();var eye=p.getEyePosition();
  var aim=level.clip(new ClipContext(eye,eye.add(f.scale(18)),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
  var up=new Vec3(0,1,0);
  var right=f.cross(up);if(right.lengthSqr()<.001)right=new Vec3(1,0,0);right=right.normalize();
  var flat=new Vec3(f.x,0,f.z);if(flat.lengthSqr()<.001)flat=new Vec3(0,0,1);flat=flat.normalize();
  Vec3 center,u,v,w;
  if(spell.plane()==Plane.GROUND){
   if(aim.getType()==HitResult.Type.BLOCK){
    var dir=aim.getDirection();center=aim.getLocation().add(dir.getStepX()*.38,Math.max(.63,dir.getStepY()*.63),dir.getStepZ()*.38);
   }else center=p.position().add(flat.scale(4.8)).add(0,1.1,0);
   u=right;v=flat;w=up;
  }else{
   double range=aim.getType()==HitResult.Type.BLOCK?Math.max(.85,eye.distanceTo(aim.getLocation())-.4):5.8;
   center=eye.add(f.scale(Math.min(9,range)));
   u=right;w=spell.plane()==Plane.GATE?flat:f;v=w.cross(right).normalize();
   if(v.y<0)v=v.scale(-1);
  }
  var at=BlockPos.containing(center);
  if(!level.hasChunkAt(at)||!level.isInWorldBounds(at)){msg(p,"法阵中心尚不可达。");return false;}
  if(!pay(p,spell.scale().cost,type)){msg(p,"缺少 "+(type==Type.NEUTRAL?"星尘":type.label+"元素")+" ×"+spell.scale().cost+"。");return false;}
  casts.put(p.getUUID(),new Cast(spell,type,center,u,v,w,level.getGameTime()));
  p.swing(InteractionHand.MAIN_HAND,true);p.getCooldowns().addCooldown(BuiltInRegistries.ITEM.get(CODEX),12);
  level.playSound(null,at,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.72f,.76f);msg(p,type.label+" · "+name(spell));return true;
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%2!=0)return;
  for(var level:e.getServer().getAllLevels()){
   var rows=LIVE.get(level);if(rows==null||rows.isEmpty())continue;
   var it=rows.entrySet().iterator();
   while(it.hasNext()){
    var entry=it.next();
    var p=e.getServer().getPlayerList().getPlayer(entry.getKey());var c=entry.getValue();
    int elapsed=(int)(level.getGameTime()-c.at);
    if(p==null||p.level()!=level||!p.isAlive()||p.isSpectator()||elapsed>190||p.distanceToSqr(c.core)>38*38){it.remove();continue;}
    if(!pulseWindow(c.spell.tempo(),elapsed))continue;
    int stop=frameCount(c.spell.tempo());
    for(int n=0;n<(c.spell.tempo()==Tempo.PULSE?5:4)&&c.frame<stop;n++){
     var at=c.point(progress(c.spell.tempo(),c.frame++));var last=c.prev;c.prev=at;
     if(!level.hasChunkAt(BlockPos.containing(at))||!level.isInWorldBounds(BlockPos.containing(at)))continue;
     var loc=BlockPos.containing(at);var block=level.getBlockState(loc);
     if(!block.getCollisionShape(level,loc).isEmpty()||
      level.clip(new ClipContext(c.core,at,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS)continue;
     var dust=c.element==Type.NEUTRAL?PARTICLES[c.spell.effect().ordinal()]:ELEMENT_COLOR[c.element.ordinal()];
     level.sendParticles(dust,at.x,at.y,at.z,1,0,0,0,0);
     if(c.frame%6==0)level.sendParticles(ParticleTypes.ENCHANT,at.x,at.y,at.z,2,.04,.05,.04,.05);
     if(last!=null&&c.frame%2==0&&last.distanceToSqr(at)<4&&c.hit.size()<18&&
      level.clip(new ClipContext(last,at,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS)impact(level,p,c,last,at);
    }
    if(c.frame>=stop)it.remove();
   }
  }
 }
 private static void impact(ServerLevel level,ServerPlayer p,Cast c,Vec3 from,Vec3 to){
  boolean aid=c.spell.effect()==Effect.MEND||c.spell.effect()==Effect.WARD;
  var box=new AABB(from,to).inflate(.48);
  var delta=to.subtract(from);double length=Math.max(.001,delta.lengthSqr());
  for(var candidate:level.getEntitiesOfClass(LivingEntity.class,box,entity->entity.isAlive()&&!entity.isSpectator()&&
   (aid?(entity instanceof Player||entity instanceof Walker):entity instanceof Enemy))){
   if(c.hit.size()>=18)break;
   if(c.hit.contains(candidate.getUUID()))continue;
   var middle=candidate.getBoundingBox().getCenter();var projection=from.add(delta.scale(Math.clamp(middle.subtract(from).dot(delta)/length,0,1)));
   if(candidate.getBoundingBox().inflate(.35).contains(projection)==false)continue;
   if(level.clip(new ClipContext(projection,middle,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS)continue;
   c.hit.add(candidate.getUUID());
   switch(c.spell.effect()){
    case IMPULSE->candidate.hurt(level.damageSources().indirectMagic(p,p),c.element==Type.FIRE?7:5);
    case PUSH->{var away=middle.subtract(c.core).normalize();candidate.push(away.x*(c.element==Type.WIND?.74:.56),.17,away.z*(c.element==Type.WIND?.74:.56));}
    case SNARE->candidate.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,c.element==Type.SHADOW?135:c.element==Type.WATER?112:85,1));
    case REVEAL->candidate.addEffect(new MobEffectInstance(MobEffects.GLOWING,c.element==Type.STORM?215:135,0));
    case MEND->{candidate.heal(c.element==Type.GROWTH?5:3);if(c.element==Type.WATER)candidate.clearFire();}
    case WARD->candidate.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,c.element==Type.EARTH?140:80,0));
   }
  }
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){LIVE.keySet().removeIf(l->l.getServer()==e.getServer());}
}
