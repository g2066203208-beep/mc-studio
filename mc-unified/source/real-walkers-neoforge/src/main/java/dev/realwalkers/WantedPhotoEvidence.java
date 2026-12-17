package dev.realwalkers;

import java.util.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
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
  var db=db(photographer.serverLevel());if(db.entries.size()>=4096)return false;
  var id=UUID.randomUUID();var n=WantedNotice.fromTarget(entity,"",false);
  n.putUUID("Photographer",photographer.getUUID());n.putLong("GameTick",photographer.serverLevel().getGameTime());
  n.putString("Type",net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
  n.putBoolean("Person",entity instanceof Walker||entity instanceof ServerPlayer);
  db.entries.put(id,n);db.setDirty();
  CustomData.update(DataComponents.CUSTOM_DATA,print,t->t.putUUID("GodonePhoto",id));
  print.set(DataComponents.CUSTOM_NAME,Component.literal("照片 · "+n.getString("Name")));return true;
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
   e.getDispatcher().register(Commands.literal("godone_wanted_draft").executes(ctx->{
    var p=ctx.getSource().getPlayerOrException();var print=p.getMainHandItem();var n=print.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
    if(!n.hasUUID("GodonePhoto"))return 0;var record=db(p.serverLevel()).entries.get(n.getUUID("GodonePhoto"));
    if(record==null||!record.getBoolean("Person")){ctx.getSource().sendFailure(Component.literal("这张照片没有经服务器记录的人物。"));return 0;}
    var data=record.copy();data.putUUID("SourcePhoto",n.getUUID("GodonePhoto"));
    var draft=new ItemStack(WantedNotice.NOTICE);draft.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
    if(!p.getInventory().add(draft)){ctx.getSource().sendFailure(Component.literal("背包没有空位。"));return 0;}return 1;
   }));
   e.getDispatcher().register(Commands.literal("godone_stamp_wanted_draft").requires(c->c.hasPermission(2)).then(Commands.argument("issuer",StringArgumentType.word()).executes(ctx->{
    var p=ctx.getSource().getPlayerOrException();var draft=p.getMainHandItem();if(!draft.is(WantedNotice.NOTICE))return 0;
    var n=draft.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
    if(!n.hasUUID("SourcePhoto"))return 0;var record=db(p.serverLevel()).entries.get(n.getUUID("SourcePhoto"));
    if(record==null||!record.getBoolean("Person"))return 0;
    String city=StringArgumentType.getString(ctx,"issuer");var subject=record.getUUID("Target");var id=WantedWarrants.signId(p,city,subject,0);
    if(id==null){ctx.getSource().sendFailure(Component.literal("签发国境内、已有实际通缉记录，才可盖章。"));return 0;}
    var data=record.copy();data.putUUID("SourcePhoto",n.getUUID("SourcePhoto"));data.putString("City",city);data.putUUID("Seal",id);data.putInt("Flag",WantedWarrants.banner(p.serverLevel(),city));data.putBoolean("Active",true);
    draft.set(DataComponents.CUSTOM_DATA,CustomData.of(data));return 1;
   })));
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
