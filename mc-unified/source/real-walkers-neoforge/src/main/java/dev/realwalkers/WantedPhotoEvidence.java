package dev.realwalkers;

import java.util.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.ChatFormatting;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Authenticated shot record: target comes from the server ray, never from the item's display name. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class WantedPhotoEvidence extends SavedData {
 static final ResourceLocation CAMERA_ID=ResourceLocation.fromNamespaceAndPath("realwalkers","field_camera");
 static final ResourceLocation PHOTO_ID=ResourceLocation.fromNamespaceAndPath("realwalkers","subject_photo");
 static Item CAMERA,PHOTO;
 static final Factory<WantedPhotoEvidence> FACTORY=new Factory<>(WantedPhotoEvidence::new,WantedPhotoEvidence::load,null);
 final Map<UUID,CompoundTag> entries=new LinkedHashMap<>();
 @SubscribeEvent public static void register(RegisterEvent event){
  event.register(Registries.ITEM,CAMERA_ID,()->CAMERA=new FieldCamera());
  event.register(Registries.ITEM,PHOTO_ID,()->PHOTO=new Item(new Item.Properties().stacksTo(1)));
 }
 public static Optional<LivingEntity> subject(ServerPlayer photographer,double limit){
  var l=photographer.serverLevel();double range=Math.min(24,Math.max(1,limit));
  var eye=photographer.getEyePosition();var end=eye.add(photographer.getViewVector(1).scale(range));
  var block=l.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,photographer));
  if(block.getType()==HitResult.Type.BLOCK)end=block.getLocation();
  var span=new AABB(eye,end).inflate(.25);double nearest=eye.distanceToSqr(end);LivingEntity result=null;
  for(var person:l.getEntitiesOfClass(LivingEntity.class,span,a->a!=photographer&&a.isAlive()&&!a.isSpectator())){
   var box=person.getBoundingBox().inflate(.055);var hit=box.clip(eye,end);if(hit.isEmpty())continue;
   double d=hit.get().distanceToSqr(eye);if(d<nearest){nearest=d;result=person;}
  }
  return Optional.ofNullable(result);
 }
 /** Existing camera modules can call this at the authoritative server shutter for their physical photo item. */
 public static boolean bindShutter(ServerPlayer photographer,ItemStack print){
  if(print.isEmpty()||!photographer.getServer().isSameThread())return false;
  var entity=subject(photographer,24).orElse(null);if(entity==null)return false;
  var id=UUID.randomUUID();
  var record=recordSubject(photographer,entity,id,clearFace(photographer,entity));
  if(record==null)return false;
  CustomData.update(DataComponents.CUSTOM_DATA,print,t->t.putUUID("GodonePhoto",id));
  print.set(DataComponents.CUSTOM_NAME,Component.literal("照片 · "+record.getString("Name")));return true;
 }
 enum View {
  CLEAR("正脸 · 可打印"), HELMET("戴头盔 · 不可打印"), BACK("背脸 · 不可打印"),
  SIDE("侧脸 · 不可打印"), OBSCURED("脸部受遮挡 · 不可打印"),
  DISTANCE("不在有效距离 · 不可打印"), OTHER("非人物 · 不可打印");
  final String label;
  View(String label){this.label=label;}
 }
 static boolean clearFace(ServerPlayer photographer,LivingEntity entity){return faceView(photographer,entity)==View.CLEAR;}
 static View faceView(ServerPlayer photographer,LivingEntity entity){
  if(!(entity instanceof Walker||entity instanceof ServerPlayer))return View.OTHER;
  if(!entity.isAlive()||entity.isInvisible()||entity.level()!=photographer.level()||entity==photographer)return View.OBSCURED;
  if(!entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty())return View.HELMET;
  Vec3 eye=photographer.getEyePosition(),face=entity.getEyePosition(),toward=eye.subtract(face);
  double distance=toward.length();
  if(distance<.65||distance>12)return View.DISTANCE;
  Vec3 forward=Vec3.directionFromRotation(entity.getXRot(),entity.getYHeadRot());
  double profile=forward.dot(toward.scale(1/distance));
  if(profile<.88)return profile<-.5?View.BACK:View.SIDE;
  Vec3 across=new Vec3(forward.z,0,-forward.x).normalize().scale(entity.getBbWidth()*.18);
  for(Vec3 sample:List.of(face,face.add(across),face.subtract(across))){
   var hit=photographer.serverLevel().clip(new ClipContext(eye,sample,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,photographer));
   if(hit.getType()!=HitResult.Type.MISS)return View.OBSCURED;
   for(var front:photographer.serverLevel().getEntitiesOfClass(LivingEntity.class,new AABB(eye,sample).inflate(.1),
       e->e!=entity&&e!=photographer&&e.isAlive()&&!e.isInvisible()&&!e.isSpectator())){
    if(front.getBoundingBox().contains(eye)||front.getBoundingBox().clip(eye,sample).isPresent())return View.OBSCURED;
   }
  }
  return View.CLEAR;
 }
 static CompoundTag recordSubject(ServerPlayer photographer,LivingEntity entity,UUID id,boolean clear){
  var db=db(photographer.serverLevel());if(db.entries.size()>=4096||db.entries.containsKey(id))return null;
  if(EmptyCageStory.storySuspect(photographer.serverLevel(),entity.getUUID()))clear=false;
  var n=WantedNotice.fromTarget(entity,"",false);
  n.putUUID("Photographer",photographer.getUUID());n.putLong("GameTick",photographer.serverLevel().getGameTime());
  n.putString("Type",net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
  n.putBoolean("Person",entity instanceof Walker||entity instanceof ServerPlayer);
  n.putBoolean("ClearFace",clear);
  if(!clear&&n.getBoolean("Person")){
   n.putUUID("Target",id);
   n.remove("Player");n.remove("Skin");n.putString("Name","未辨明人物");
  }
  db.entries.put(id,n);db.setDirty();return n;
 }
 static boolean validPortrait(CompoundTag record){
  return record!=null&&record.getBoolean("Person")&&record.getBoolean("ClearFace");
 }
 static boolean printable(CompoundTag record){
  return validPortrait(record)||record!=null&&record.getBoolean("Person")&&record.hasUUID("ExposureFrame")
     &&!record.getString("RawExposure").isEmpty();
 }
 static class FieldCamera extends Item {
  FieldCamera(){super(new Item.Properties().stacksTo(1));}
  @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand){
   var camera=p.getItemInHand(hand);if(hand!=InteractionHand.MAIN_HAND)return InteractionResultHolder.pass(camera);
   if(level.isClientSide){WantedNoticeClient.capturePhoto();return InteractionResultHolder.success(camera);}
   if(!(p instanceof ServerPlayer user))return InteractionResultHolder.fail(camera);
   var print=new ItemStack(PHOTO);
   if(!bindShutter(user,print)){user.displayClientMessage(Component.literal("镜头中心没有拍到可识别的对象。"),true);return InteractionResultHolder.fail(camera);}
   p.getCooldowns().addCooldown(this,20);if(!p.getInventory().add(print))p.drop(print,false);
   return InteractionResultHolder.consume(camera);
  }
 }
 @EventBusSubscriber(modid="realwalkers")
 public static final class CommandsForPhoto{
  @SubscribeEvent public static void register(RegisterCommandsEvent e){
   WantedExposureCompat.register();
   e.getDispatcher().register(Commands.literal("godone_wanted_draft").executes(ctx->{
    var p=ctx.getSource().getPlayerOrException();var photo=heldPhoto(p);var rows=candidates(p,photo);
    if(rows.size()==1&&validPortrait(rows.getFirst().getValue()))return print(p,rows);
    return display(p,photo,rows);
   }).then(Commands.literal("list").executes(ctx->{
    var p=ctx.getSource().getPlayerOrException();var photo=heldPhoto(p);return display(p,photo,candidates(p,photo));
   })).then(Commands.literal("select").then(Commands.argument("photo",UuidArgument.uuid()).then(Commands.argument("target",UuidArgument.uuid()).executes(ctx->{
    var p=ctx.getSource().getPlayerOrException();var photo=heldPhoto(p);
    if(!Objects.equals(photo,UuidArgument.getUuid(ctx,"photo")))return holdOriginal(p);
    var target=UuidArgument.getUuid(ctx,"target");
    return print(p,candidates(p,photo).stream().filter(e1->e1.getValue().getUUID("Target").equals(target)).toList());
   })))).then(Commands.literal("all").then(Commands.argument("photo",UuidArgument.uuid()).executes(ctx->{
    var p=ctx.getSource().getPlayerOrException();var photo=heldPhoto(p);
    if(!Objects.equals(photo,UuidArgument.getUuid(ctx,"photo")))return holdOriginal(p);
    return print(p,candidates(p,photo));
   }))));
   e.getDispatcher().register(Commands.literal("godone_stamp_wanted_draft").requires(c->c.hasPermission(2)).then(Commands.argument("issuer",StringArgumentType.word()).executes(ctx->{
    var p=ctx.getSource().getPlayerOrException();String city=StringArgumentType.getString(ctx,"issuer");
    if(stampDraft(p,city))return 1;
    ctx.getSource().sendFailure(Component.literal("需要在签发国警务所，持有效草稿，并有实际通缉记录。"));return 0;
   })));
  }
 }
 static boolean stampDraft(ServerPlayer p,String city){
  var draft=p.getMainHandItem();if(!draft.is(WantedNotice.NOTICE))return false;
  var n=draft.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
  if(!n.hasUUID("SourcePhoto"))return false;
  var record=db(p.serverLevel()).entries.get(n.getUUID("SourcePhoto"));
  if(!validPortrait(record))return false;
  var id=WantedWarrants.signId(p,city,record.getUUID("Target"),0);
  if(id==null)return false;
  var data=record.copy();data.putUUID("SourcePhoto",n.getUUID("SourcePhoto"));data.putString("City",city);
  data.putUUID("Seal",id);data.putInt("Flag",WantedWarrants.banner(p.serverLevel(),city));data.putBoolean("Active",true);
  draft.set(DataComponents.CUSTOM_DATA,CustomData.of(data));return true;
 }
 static UUID heldPhoto(ServerPlayer p){
  var print=p.getMainHandItem();
  var tag=print.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
  return print.is(PHOTO)&&tag.hasUUID("GodonePhoto")?tag.getUUID("GodonePhoto"):WantedExposureCompat.photoId(print);
 }
 static List<Map.Entry<UUID,CompoundTag>> candidates(ServerPlayer p,UUID photo){
  if(photo==null)return List.of();
  return db(p.serverLevel()).entries.entrySet().stream().filter(e->e.getKey().equals(photo)
      ||e.getValue().hasUUID("ExposureFrame")&&e.getValue().getUUID("ExposureFrame").equals(photo)).limit(10).toList();
 }
 static int holdOriginal(ServerPlayer p){
  p.sendSystemMessage(Component.literal("请手持原来那张照片。"));return 0;
 }
 static int display(ServerPlayer p,UUID photo,List<Map.Entry<UUID,CompoundTag>> rows){
  if(rows.isEmpty()){p.sendSystemMessage(Component.literal("这张照片没有可读取的入镜记录。"));return 0;}
  p.sendSystemMessage(Component.literal("照片里的人物与生物（按拍摄当时判定）").withStyle(ChatFormatting.GOLD));
  int pos=0,eligible=0;
  for(var candidate:rows){
   var n=candidate.getValue();boolean can=validPortrait(n);
   String status;
   try{status=View.valueOf(n.getString("FaceView")).label;}
   catch(IllegalArgumentException ex){status=can?View.CLEAR.label:View.OBSCURED.label;}
   // Do not disclose hidden identities even when the camera can name the underlying entity.
   var label=Component.literal((++pos)+"  "+(can?n.getString("Name"):(n.getBoolean("Person")?"未辨明人物":n.getString("Name")))+"  ·  "+status);
   if(can){eligible++;label.append(button("  [打印此人]","/godone_wanted_draft select "+photo+" "+n.getUUID("Target")));}
   p.sendSystemMessage(label);
  }
  if(eligible>0)p.sendSystemMessage(button("[打印全部合格者 · "+eligible+" 人]","/godone_wanted_draft all "+photo));
  return 0;
 }
 private static Component button(String title,String command){
  return Component.literal(title).withStyle(style->style.withColor(ChatFormatting.GREEN).withUnderlined(true)
      .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,command)));
 }
 static int print(ServerPlayer p,List<Map.Entry<UUID,CompoundTag>> rows){
  var eligible=rows.stream().filter(e->printable(e.getValue())).toList();
  if(eligible.isEmpty()){p.sendSystemMessage(Component.literal("没有可打印的人物记录。"));return 0;}
  var bag=p.getInventory();int free=0;
  for(int i=0;i<36;i++)if(bag.getItem(i).isEmpty())free++;
  if(free<eligible.size()){p.sendSystemMessage(Component.literal("背包空间不足，未打印任何一张。"));return 0;}
  for(var e:eligible){
   var data=e.getValue().copy();data.putUUID("SourcePhoto",e.getKey());
   boolean anonymous=!validPortrait(data);
   if(anonymous){data.putBoolean("Anonymous",true);data.putString("Name","身份不明");data.remove("Target");data.remove("Skin");data.remove("Player");}
   var draft=new ItemStack(WantedNotice.NOTICE);draft.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
   draft.set(DataComponents.CUSTOM_NAME,Component.literal(anonymous?"匿名目击单 · 待核实":"通缉令草稿 · "+data.getString("Name")));
   if(!bag.add(draft))throw new IllegalStateException("Draft slots changed during server print");
  }
  p.sendSystemMessage(Component.literal("已打印 "+eligible.size()+" 张记录，均未盖章。"));
  return eligible.size();
 }
 @EventBusSubscriber(modid="realwalkers")
 public static final class PhotoSelection {
  @SubscribeEvent public static void open(PlayerInteractEvent.RightClickItem e){
   if(e.getHand()!=InteractionHand.MAIN_HAND||!e.getEntity().isShiftKeyDown()
       ||!WantedExposureCompat.exposurePrint(e.getItemStack()))return;
   e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
   if(e.getEntity() instanceof ServerPlayer p)WantedPhotoMenu.open(p);
  }
 }
 static WantedPhotoEvidence db(ServerLevel l){return l.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,"godone_photo_subjects");}
 static WantedPhotoEvidence load(CompoundTag n,HolderLookup.Provider unused){
  var x=new WantedPhotoEvidence();for(Tag row:n.getList("Photos",Tag.TAG_COMPOUND)){var t=(CompoundTag)row;if(t.hasUUID("Photo")&&t.getCompound("Subject").hasUUID("Target"))x.entries.put(t.getUUID("Photo"),t.getCompound("Subject"));}return x;
 }
 @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider unused){
  var all=new ListTag();entries.forEach((id,x)->{var t=new CompoundTag();t.putUUID("Photo",id);t.put("Subject",x);all.add(t);});n.put("Photos",all);return n;
 }
}
