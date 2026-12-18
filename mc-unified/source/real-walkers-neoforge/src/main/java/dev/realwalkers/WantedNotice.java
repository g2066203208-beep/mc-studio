package dev.realwalkers;

import java.util.UUID;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class WantedNotice extends ItemFrame {
 static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("realwalkers","wanted_notice");
 static EntityType<WantedNotice> TYPE;
 static Item NOTICE;
 static final ResourceLocation AD_ID=ResourceLocation.fromNamespaceAndPath("realwalkers","street_advert");
 static final ResourceLocation FLYER_ID=ResourceLocation.fromNamespaceAndPath("realwalkers","street_flyer");
 static Item AD,FLYER;
 static final EntityDataAccessor<String> LEAFLET=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<String> LEAFLET_TITLE=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<String> CITY=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<String> TARGET=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<String> NAME=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<String> SKIN=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<Boolean> PLAYER=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.BOOLEAN);
 static final EntityDataAccessor<Boolean> ACTIVE=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.BOOLEAN);
 static final EntityDataAccessor<String> SEAL=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<Integer> FLAG=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.INT);
 static final EntityDataAccessor<Integer> REWARD=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.INT);
 static final EntityDataAccessor<String> ORGANIZATION=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<String> EXPOSURE=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<Boolean> ANONYMOUS=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.BOOLEAN);
 static final EntityDataAccessor<String> FACE_VIEW=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.STRING);
 static final EntityDataAccessor<Boolean> DEMO=SynchedEntityData.defineId(WantedNotice.class,EntityDataSerializers.BOOLEAN);
 @SubscribeEvent public static void register(RegisterEvent e){
  e.register(Registries.ENTITY_TYPE,ID,()->TYPE=EntityType.Builder.<WantedNotice>of(WantedNotice::new,MobCategory.MISC).sized(.813f,.813f).clientTrackingRange(10).updateInterval(10).build(ID.toString()));
  e.register(Registries.ITEM,ID,()->NOTICE=new Sticker(""));
  e.register(Registries.ITEM,AD_ID,()->AD=new Sticker("advert"));
  e.register(Registries.ITEM,FLYER_ID,()->FLYER=new Sticker("flyer"));
 }
 WantedNotice(EntityType<? extends ItemFrame> type,Level level){super(type,level);}
 WantedNotice(Level level,BlockPos p,Direction face,CompoundTag data){super(TYPE,level,p,face);readNotice(data);}
 @Override protected void defineSynchedData(SynchedEntityData.Builder b){
  super.defineSynchedData(b);b.define(LEAFLET,"");b.define(LEAFLET_TITLE,"");b.define(CITY,"");b.define(TARGET,"");b.define(NAME,"");b.define(SKIN,"");b.define(SEAL,"");b.define(FLAG,0);b.define(REWARD,0);b.define(PLAYER,false);b.define(ACTIVE,false);b.define(ORGANIZATION,"");b.define(EXPOSURE,"");b.define(ANONYMOUS,false);b.define(FACE_VIEW,"");b.define(DEMO,false);
 }
 void readNotice(CompoundTag n){
  String type=n.getString("Leaflet"),title=n.getString("LeafletTitle");
  entityData.set(LEAFLET,"advert".equals(type)||"flyer".equals(type)?type:"");
  entityData.set(LEAFLET_TITLE,title.substring(0,Math.min(title.length(),64)));
  entityData.set(CITY,n.getString("City"));entityData.set(TARGET,n.hasUUID("Target")?n.getUUID("Target").toString():"");
  entityData.set(SEAL,n.hasUUID("Seal")?n.getUUID("Seal").toString():"");entityData.set(FLAG,n.getInt("Flag"));entityData.set(REWARD,n.getInt("Reward"));
  String exposure=n.getString("RawExposure");entityData.set(EXPOSURE,exposure.matches("[A-Za-z0-9_.-]{1,128}")?exposure:"");
  entityData.set(ANONYMOUS,n.getBoolean("Anonymous"));entityData.set(ORGANIZATION,"断角会".equals(n.getString("Organization"))?"断角会":"");entityData.set(FACE_VIEW,n.getString("FaceView"));
  entityData.set(NAME,n.getString("Name"));entityData.set(SKIN,n.getString("Skin"));entityData.set(PLAYER,n.getBoolean("Player"));entityData.set(DEMO,n.getBoolean("Demo"));entityData.set(ACTIVE,n.getBoolean("Active"));
 }
 CompoundTag noticeData(){
  var n=new CompoundTag();
  if(!leaflet().isEmpty()){n.putString("Leaflet",leaflet());n.putString("LeafletTitle",leafletTitle());return n;}
  n.putString("City",city());var id=target();if(id!=null)n.putUUID("Target",id);
  var seal=sealId();if(seal!=null)n.putUUID("Seal",seal);n.putInt("Flag",flag());n.putInt("Reward",reward());n.putString("Name",suspect());n.putString("Skin",skin());n.putBoolean("Player",isPlayerPoster());n.putBoolean("Active",active());n.putBoolean("Demo",demo());
  if(anonymous()){
   n.putBoolean("Anonymous",true);n.putString("FaceView",faceView());n.putString("RawExposure",sourceExposure());
   if(!organization().isEmpty())n.putString("Organization",organization());
  }return n;
 }
 String leaflet(){return entityData.get(LEAFLET);}
 String leafletTitle(){return entityData.get(LEAFLET_TITLE);}
 String organization(){return entityData.get(ORGANIZATION);}
 String sourceExposure(){return entityData.get(EXPOSURE);} boolean anonymous(){return entityData.get(ANONYMOUS);} String faceView(){return entityData.get(FACE_VIEW);}
 String city(){return entityData.get(CITY);} String suspect(){return entityData.get(NAME);} String skin(){return entityData.get(SKIN);}
 boolean isPlayerPoster(){return entityData.get(PLAYER);} boolean active(){return entityData.get(ACTIVE);} boolean demo(){return entityData.get(DEMO);}
 int flag(){return entityData.get(FLAG);} int reward(){return entityData.get(REWARD);} UUID sealId(){try{return UUID.fromString(entityData.get(SEAL));}catch(IllegalArgumentException e){return null;}}
 UUID target(){try{return UUID.fromString(entityData.get(TARGET));}catch(IllegalArgumentException ex){return null;}}
 @Override public void addAdditionalSaveData(CompoundTag n){super.addAdditionalSaveData(n);n.put("WantedNotice",noticeData());}
 @Override public void readAdditionalSaveData(CompoundTag n){super.readAdditionalSaveData(n);readNotice(n.getCompound("WantedNotice"));}
 @Override protected ItemStack getFrameItemStack(){
  if(demo()||getPersistentData().contains(RoadsideWantedBoard.REPLICA))return ItemStack.EMPTY;
  if(!leaflet().isEmpty()){
   var i=new ItemStack(leaflet().equals("advert")?AD:FLYER);
   if(!leafletTitle().isEmpty())i.set(DataComponents.CUSTOM_NAME,Component.literal(leafletTitle()));
   return i;
  }
  var i=new ItemStack(NOTICE);i.set(DataComponents.CUSTOM_DATA,CustomData.of(noticeData()));return i;
 }
 @Override public void tick(){
  super.tick();if(!leaflet().isEmpty()||demo()||tickCount%40!=0||!(level() instanceof ServerLevel l))return;
  var id=target();var seal=WantedWarrants.verify(l,sealId(),id,city());entityData.set(ACTIVE,seal!=null);entityData.set(FLAG,seal==null?0:seal.flag());entityData.set(REWARD,seal==null?0:seal.reward());
  if(seal!=null)WantedWarrants.publish(l,this);else if(sealId()!=null)WantedWarrants.erase(l,getUUID());
  if(id!=null&&!isPlayerPoster()&&l.getEntity(id) instanceof Walker w&&w.assignedSkinKey().matches("[0-9a-f]{64}:(slim|wide)"))entityData.set(SKIN,w.assignedSkinKey());
 }
 @Override public void remove(Entity.RemovalReason reason){if(reason.shouldDestroy()&&!demo()&&sealId()!=null&&level() instanceof ServerLevel l)WantedWarrants.erase(l,getUUID());super.remove(reason);}
 @Override public InteractionResult interact(Player p,InteractionHand h){
  if(h!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
  if(!leaflet().isEmpty()&&p.isShiftKeyDown()&&getPersistentData().hasUUID("LeafletOwner")&&
      (p.getUUID().equals(getPersistentData().getUUID("LeafletOwner"))||p.hasPermissions(2))){
   if(level() instanceof ServerLevel){spawnAtLocation(getFrameItemStack());discard();}
   return InteractionResult.sidedSuccess(level().isClientSide);
  }
  if(level().isClientSide)WantedNoticeClient.open(this);
  return InteractionResult.sidedSuccess(level().isClientSide);
 }
 static CompoundTag fromTarget(Entity target,String city,boolean demo){
  var t=new CompoundTag();t.putUUID("Target",target.getUUID());t.putString("City",city);t.putString("Name",target.getDisplayName().getString());
  if(target instanceof Walker w)t.putString("Skin",w.assignedSkinKey());
  if(target instanceof ServerPlayer p){t.putBoolean("Player",true);t.putString("Name",p.getGameProfile().getName());}
  t.putBoolean("Demo",demo);t.putBoolean("Active",false);return t;
 }
 static final class Sticker extends Item{
  private final String type;
  Sticker(String type){super(new Item.Properties().stacksTo(type.isEmpty()?1:16));this.type=type;}
  @Override public InteractionResult useOn(UseOnContext c){
   var p=c.getPlayer();if(p==null)return InteractionResult.PASS;
   var n=c.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
   if(n.getBoolean("Demo"))return InteractionResult.FAIL;
   var face=c.getClickedFace();var anchor=c.getClickedPos().relative(face);var l=c.getLevel();
   if(!p.mayUseItemAt(anchor,face,c.getItemInHand()))return InteractionResult.FAIL;
   if(!(l instanceof ServerLevel server))return InteractionResult.SUCCESS;
   if(!type.isEmpty()){
    var leaf=new CompoundTag();leaf.putString("Leaflet",type);
    if(c.getItemInHand().has(DataComponents.CUSTOM_NAME))leaf.putString("LeafletTitle",c.getItemInHand().getHoverName().getString());
    var poster=new WantedNotice(l,anchor,face,leaf);
    poster.getPersistentData().putUUID("LeafletOwner",p.getUUID());
    if(!poster.survives()||!server.addFreshEntity(poster))return InteractionResult.FAIL;
    poster.playPlacementSound();if(!p.hasInfiniteMaterials())c.getItemInHand().shrink(1);return InteractionResult.CONSUME;
   }
   var seal=WantedWarrants.verify(server,n.hasUUID("Seal")?n.getUUID("Seal"):null,n.hasUUID("Target")?n.getUUID("Target"):null,n.getString("City"));
   if(seal==null){
    p.displayClientMessage(net.minecraft.network.chat.Component.literal("通缉草稿未加盖有效公章，不能张贴。"),true);
    return InteractionResult.FAIL;
   }
   n.putBoolean("Active",true);n.putInt("Flag",seal.flag());n.putInt("Reward",seal.reward());
   var poster=new WantedNotice(l,anchor,face,n);
   if(!poster.survives()||!l.addFreshEntity(poster))return InteractionResult.FAIL;
   if(seal!=null)WantedWarrants.publish(server,poster);poster.playPlacementSound();if(!p.hasInfiniteMaterials())c.getItemInHand().shrink(1);return InteractionResult.CONSUME;
  }
 }
 @EventBusSubscriber(modid="realwalkers")
 public static final class Issue {
  @SubscribeEvent public static void commands(RegisterCommandsEvent e){
   e.getDispatcher().register(Commands.literal("godone_wanted_notice").requires(c->c.hasPermission(2))
    .then(Commands.argument("city",StringArgumentType.word()).then(Commands.argument("target",EntityArgument.entity()).executes(c->{
     var target=EntityArgument.getEntity(c,"target");var city=StringArgumentType.getString(c,"city");var player=c.getSource().getPlayerOrException();
     if((!(target instanceof Walker)&&!(target instanceof ServerPlayer))||!CityGateInspection.Ledger.forLevel(player.getServer().overworld()).wanted(city,target.getUUID())){
      c.getSource().sendFailure(Component.literal("目标不在此城的通缉记录中。"));return 0;}
     var seal=WantedWarrants.sign(player,city,target,0);
     if(seal==null){c.getSource().sendFailure(Component.literal("须在签发国领土内盖章。"));return 0;}
     var data=fromTarget(target,city,false);data.putUUID("Seal",seal);data.putInt("Flag",WantedWarrants.banner(player.serverLevel(),city));data.putBoolean("Active",true);
     var out=new ItemStack(NOTICE);out.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
     if(!player.getInventory().add(out)){c.getSource().sendFailure(Component.literal("背包没有空位。"));return 0;}return 1;
    }))));
  }
 }
}
