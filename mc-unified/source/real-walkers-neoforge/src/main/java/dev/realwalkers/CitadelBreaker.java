package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** One encounter and boss health pool. Its player-visible components have their own target bounds. */
@EventBusSubscriber(modid="realwalkers")
public final class CitadelBreaker extends Monster {
 public static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("realwalkers","citadel_breaker");
 public static final BlockPos ALTAR=new BlockPos(0,65,47),WEST=new BlockPos(-12,65,36),EAST=new BlockPos(12,65,36),ALTAR_HOME=new BlockPos(0,65,36);
 private static final EntityDataAccessor<Integer> OPEN=SynchedEntityData.defineId(CitadelBreaker.class,EntityDataSerializers.INT);
 private static final EntityDataAccessor<Integer> ATTACK=SynchedEntityData.defineId(CitadelBreaker.class,EntityDataSerializers.INT);
 private static EntityType<CitadelBreaker> TYPE;
 private final Segment[] parts;
 private final ServerBossEvent bar=new ServerBossEvent(Component.literal("负城者"),BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.PROGRESS);
 private int guard,slam,lights;private long lampUntil;
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class Register {
  @SubscribeEvent public static void types(RegisterEvent e){e.register(Registries.ENTITY_TYPE,ID,()->{
   TYPE=EntityType.Builder.of(CitadelBreaker::new,MobCategory.MONSTER).sized(2.2F,3.0F).clientTrackingRange(10).updateInterval(1).build(ID.toString());return TYPE;
  });}
  @SubscribeEvent public static void attrs(EntityAttributeCreationEvent e){if(TYPE!=null)e.put(TYPE,Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,96).add(Attributes.MOVEMENT_SPEED,0).add(Attributes.KNOCKBACK_RESISTANCE,1).build());}
 }
 private static final class Siege extends SavedData{
  UUID boss;boolean released;final Set<Long> sealed=new HashSet<>();
  static final Factory<Siege> FACTORY=new Factory<>(Siege::new,(n,p)->{
   var s=new Siege();s.released=n.getBoolean("Released");if(n.hasUUID("Boss"))s.boss=n.getUUID("Boss");
   Arrays.stream(n.getLongArray("Sealed")).limit(40).forEach(s.sealed::add);return s;
  },null);
  public CompoundTag save(CompoundTag n,HolderLookup.Provider p){
   if(boss!=null)n.putUUID("Boss",boss);n.putBoolean("Released",released);
   n.putLongArray("Sealed",sealed.stream().mapToLong(Long::longValue).toArray());return n;
  }
 }
 private static Siege siege(ServerLevel l){return l.getDataStorage().computeIfAbsent(Siege.FACTORY,"godone_citadel_siege");}
 public static boolean liberated(ServerLevel l){return l.dimension()==GodoneAbyss.REALM&&siege(l).released;}
 private static boolean ownedFight(ServerLevel l,CitadelBreaker boss){return l.dimension()==GodoneAbyss.REALM&&boss.getUUID().equals(siege(l).boss);}
 public CitadelBreaker(EntityType<? extends Monster> type,Level l){
  super(type,l);
  parts=new Segment[]{new Segment(this,"left_lower",4,7),new Segment(this,"right_lower",4,7),new Segment(this,"mantle_left",5,8),new Segment(this,"mantle_right",5,8),new Segment(this,"bell",2.8f,2.8f)};
  setId(ENTITY_COUNTER.getAndAdd(parts.length+1)+1);setPersistenceRequired();refreshParts();
 }
 @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(OPEN,0);b.define(ATTACK,0);}
 public int exposed(){return entityData.get(OPEN);}
 public int strike(){return entityData.get(ATTACK);}
 @Override public boolean isMultipartEntity(){return true;}
 @Override public PartEntity<?>[] getParts(){return parts;}
 @Override public void setId(int id){super.setId(id);if(parts!=null)for(int i=0;i<parts.length;i++)parts[i].setId(id+i+1);}
 @Override public void recreateFromPacket(ClientboundAddEntityPacket p){super.recreateFromPacket(p);setId(p.getId());refreshParts();}
 @Override public boolean isPushable(){return false;}
 @Override public AABB getBoundingBoxForCulling(){return new AABB(getX()-13,getY(),getZ()-11,getX()+13,getY()+30,getZ()+11);}
 @Override public boolean isPickable(){return false;}
 @Override public boolean removeWhenFarAway(double d){return false;}
 @Override public boolean hurt(DamageSource source,float amount){return false;}
 private boolean strikePart(Segment part,DamageSource source,float amount){
  if(!(level() instanceof ServerLevel l)||!ownedFight(l,this)||part!=parts[4]||exposed()<=0||!(source.getEntity() instanceof ServerPlayer p)||
   p.isCreative()||p.isSpectator()||!p.closerThan(part,8)||!p.hasLineOfSight(part))return false;
  if(guard==0&&getHealth()-amount<=48){
   boolean hit=super.hurt(source,Math.clamp(getHealth()-48,0,amount));
   if(hit||getHealth()<=48){
    guard=1;entityData.set(OPEN,0);lampUntil=0;resetLights(l);
    l.playSound(null,blockPosition(),SoundEvents.DEEPSLATE_BRICKS_BREAK,SoundSource.HOSTILE,3,.55f);
    bar.setName(Component.literal("负城者 · 背甲崩裂，重新点灯"));
   }return hit;
  }
  return super.hurt(source,Math.min(amount,16));
 }
 private void refreshParts(){
  if(parts==null)return;boolean down=exposed()>0;double drop=down?8:0;
  parts[0].setPos(getX()-4,getY(),getZ()-1);parts[1].setPos(getX()+4,getY(),getZ()-1);
  parts[2].setPos(getX()-6,getY()+8-drop*.50,getZ()-1);parts[3].setPos(getX()+6,getY()+8-drop*.50,getZ()-1);
  parts[4].setPos(getX(),getY()+(down?1.05:10),getZ()+6.0);
 }
 @Override public void tick(){
  super.tick();refreshParts();
  if(!(level() instanceof ServerLevel l)||!isAlive())return;
  if(!ownedFight(l,this))return;
  bar.setProgress(getHealth()/getMaxHealth());
  if(exposed()>0){
   entityData.set(OPEN,exposed()-1);entityData.set(ATTACK,0);
   if(exposed()==0){
    resetLights(l);lampUntil=0;bar.setName(Component.literal(guard==0?"负城者 · 城甲闭合":"负城者 · 二次封锁"));
   }return;
  }
  long now=l.getGameTime();
  if(lampUntil>0&&now>lampUntil){lampUntil=0;resetLights(l);}
  var nearby=l.getEntitiesOfClass(ServerPlayer.class,getBoundingBox().inflate(32,12,32),p->!p.isSpectator()&&!p.isCreative());
  if(nearby.isEmpty()){slam=0;entityData.set(ATTACK,0);return;}
  slam=(slam+1)%(guard==0?125:96);
  if(slam==1)l.playSound(null,blockPosition(),SoundEvents.BELL_BLOCK,SoundSource.HOSTILE,2.5f,.50f);
  if(slam>=1&&slam<=32){
   entityData.set(ATTACK,slam);
   if(slam%6==0)l.sendParticles(ParticleTypes.ASH,getX(),getY()+.15,getZ()+5,24,5,.06,4,.005);
  }else if(slam==33){
   entityData.set(ATTACK,33);
   l.playSound(null,blockPosition(),SoundEvents.WARDEN_ATTACK_IMPACT,SoundSource.HOSTILE,4,.65f);
   l.sendParticles(ParticleTypes.SMOKE,getX(),getY()+.2,getZ()+5,45,6,.12,3,.015);
   var zone=new AABB(getX()-7,getY()-.1,getZ()+1,getX()+7,getY()+3,getZ()+11);
   for(var p:nearby)if(zone.intersects(p.getBoundingBox()))p.hurt(p.damageSources().mobAttack(this),guard==0?5:7);
  }else entityData.set(ATTACK,0);
 }
 @Override public void startSeenByPlayer(ServerPlayer p){super.startSeenByPlayer(p);bar.addPlayer(p);}
 @Override public void stopSeenByPlayer(ServerPlayer p){super.stopSeenByPlayer(p);bar.removePlayer(p);}
 @Override public void die(DamageSource source){
  if(level() instanceof ServerLevel l&&ownedFight(l,this)){
   var s=siege(l);s.released=true;s.boss=null;
   for(long code:s.sealed){var p=BlockPos.of(code);if(l.getBlockState(p).is(Blocks.IRON_BARS))l.removeBlock(p,false);}
   s.sealed.clear();s.setDirty();bar.removeAllPlayers();
   l.playSound(null,blockPosition(),SoundEvents.BELL_RESONATE,SoundSource.BLOCKS,4,.7f);
   for(var p:l.players())if(p.distanceToSqr(this)<115*115)p.sendSystemMessage(Component.literal("负城者倒下了。黑暗城塞的占领栅栏已解锁。"));
  }super.die(source);
 }
 @Override public void addAdditionalSaveData(CompoundTag n){super.addAdditionalSaveData(n);n.putInt("Guard",guard);n.putInt("Open",exposed());n.putInt("Lights",lights);n.putLong("LampUntil",lampUntil);}
 @Override public void readAdditionalSaveData(CompoundTag n){super.readAdditionalSaveData(n);guard=Math.clamp(n.getInt("Guard"),0,1);lights=n.getInt("Lights")&3;lampUntil=n.getLong("LampUntil");entityData.set(OPEN,Math.clamp(n.getInt("Open"),0,220));}
 static void furnish(ServerLevel l){
  if(l.dimension()!=GodoneAbyss.REALM)return;
  var s=siege(l);if(s.released)return;
  if(l.isEmptyBlock(ALTAR))l.setBlockAndUpdate(ALTAR,Blocks.BELL.defaultBlockState());
  for(var q:List.of(WEST,EAST))if(l.isEmptyBlock(q))
   l.setBlockAndUpdate(q,Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT,false));
 }
 private void resetLights(ServerLevel l){
  lights=0;for(var q:List.of(WEST,EAST)){var b=l.getBlockState(q);if(b.is(Blocks.SOUL_CAMPFIRE)&&b.getValue(CampfireBlock.LIT))l.setBlockAndUpdate(q,b.setValue(CampfireBlock.LIT,false));}
 }
 private void signal(ServerLevel l,BlockPos q){
  var st=l.getBlockState(q);if(exposed()>0||!st.is(Blocks.SOUL_CAMPFIRE))return;
  int bit=q.equals(WEST)?1:2;if((lights&bit)!=0)return;
  if(lampUntil>0&&l.getGameTime()>lampUntil)resetLights(l);
  lights|=bit;lampUntil=l.getGameTime()+(guard==0?400:300);
  l.setBlockAndUpdate(q,st.setValue(CampfireBlock.LIT,true));
  l.playSound(null,q,SoundEvents.BELL_BLOCK,SoundSource.BLOCKS,1.8f,1.0f);
  if(lights==3){
   lampUntil=0;entityData.set(OPEN,220);refreshParts();
   bar.setName(Component.literal("负城者 · 破钟暴露"));l.playSound(null,blockPosition(),SoundEvents.BELL_RESONATE,SoundSource.HOSTILE,4,.8f);
  }
 }
 @SubscribeEvent public static void use(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isCreative()||p.isSpectator()||
    !(e.getLevel() instanceof ServerLevel l)||l.dimension()!=GodoneAbyss.REALM)return;
  var q=e.getPos();if(!q.equals(ALTAR)&&!q.equals(WEST)&&!q.equals(EAST))return;
  if(!q.closerToCenterThan(p.getEyePosition(),5))return;
  var s=siege(l);if(s.released)return;
  e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);p.swing(InteractionHand.MAIN_HAND,true);
  if(q.equals(ALTAR)){
   if(!l.getBlockState(q).is(Blocks.BELL)||!GodoneAbyss.citadelReady(l)||TYPE==null)return;
   if(s.boss!=null){
    if(!(l.getEntity(s.boss) instanceof CitadelBreaker))p.sendSystemMessage(Component.literal("负城者尚在城中，请靠近城门等候区加载。"));
    return;
   }
   var boss=TYPE.create(l);if(boss==null)return;
   boss.moveTo(ALTAR_HOME.getX()+.5,ALTAR_HOME.getY(),ALTAR_HOME.getZ()+.5,0,0);
   if(!l.addFreshEntity(boss))return;s.boss=boss.getUUID();
   // Lock only the central South entry, never replace a previous player's work. Other routes remain open.
   for(int x=-4;x<=4;x++)for(int y=65;y<=69;y++){
    var p0=new BlockPos(x,y,51);if(l.isEmptyBlock(p0)){ l.setBlockAndUpdate(p0,Blocks.IRON_BARS.defaultBlockState());s.sealed.add(p0.asLong());}
   }
   s.setDirty();boss.resetLights(l);l.playSound(null,ALTAR,SoundEvents.WARDEN_EMERGE,SoundSource.HOSTILE,4,.55f);
   p.sendSystemMessage(Component.literal("负城者苏醒。点亮东西两盏守城灯，等它跪下时攻击胸前破钟。"));
  }else if(s.boss!=null&&l.getEntity(s.boss) instanceof CitadelBreaker boss)boss.signal(l,q);
 }
 private static final class Segment extends PartEntity<CitadelBreaker> {
  final String name; final EntityDimensions dimensions;
  Segment(CitadelBreaker boss,String name,float width,float height){super(boss);this.name=name;dimensions=EntityDimensions.fixed(width,height);refreshDimensions();}
  @Override protected void defineSynchedData(SynchedEntityData.Builder b){}
  @Override protected void readAdditionalSaveData(CompoundTag n){}
  @Override protected void addAdditionalSaveData(CompoundTag n){}
  @Override public EntityDimensions getDimensions(Pose p){return dimensions==null?EntityDimensions.fixed(.1f,.1f):dimensions;}
  @Override public boolean isPickable(){return getParent().isAlive();}
  @Override public boolean canBeCollidedWith(){return getParent().isAlive()&&!name.equals("bell");}
  @Override public boolean is(Entity e){return e==this||e==getParent();}
  @Override public boolean hurt(DamageSource s,float n){return getParent().strikePart(this,s,n);}
 }
}
