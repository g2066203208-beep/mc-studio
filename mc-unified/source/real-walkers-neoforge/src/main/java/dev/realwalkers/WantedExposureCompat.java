package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;

/** Optional Exposure integration. The physical print is resolved to a server-recorded frame. */
final class WantedExposureCompat {
 private static final String ROOT="io.github.mortuusars.exposure.";
 private static final org.slf4j.Logger LOG=LogUtils.getLogger();
 private static boolean attempted;
 private static Method holder,frame,entities,printFrame,identifier,id,isId,projected,chromatic,extra,extraGet;
 private static Object selfie,onStand;
 private WantedExposureCompat(){}
 static synchronized void register(){
  if(attempted)return;
  attempted=true;
  if(!ModList.get().isLoaded("exposure"))return;
  try{
   var event=Class.forName(ROOT+"neoforge.api.event.FrameAddedEvent").asSubclass(Event.class);
   holder=event.getMethod("getCameraHolderEntity");frame=event.getMethod("getFrame");
   entities=event.getMethod("getEntitiesInFrame");
   var f=frame.getReturnType();
   identifier=f.getMethod("identifier");var key=identifier.getReturnType();
   id=key.getMethod("id");isId=key.getMethod("isId");
   projected=f.getMethod("isProjected");chromatic=f.getMethod("isChromatic");
   extra=f.getMethod("getExtraDataForReading");
   selfie=f.getField("SELFIE").get(null);onStand=f.getField("ON_STAND").get(null);
   extraGet=extra.getReturnType().getMethod("get",selfie.getClass());
   printFrame=Class.forName(ROOT+"world.item.PhotographItem").getMethod("getFrame",ItemStack.class);
   NeoForge.EVENT_BUS.addListener(event,WantedExposureCompat::onExposure);
   LOG.info("Godone Exposure front-portrait evidence enabled");
  }catch(ReflectiveOperationException|LinkageError e){
   printFrame=null;LOG.warn("Godone Exposure evidence unavailable for this Exposure version",e);
  }
 }
 private static UUID frameId(Object f)throws ReflectiveOperationException{
  if(f==null||Boolean.TRUE.equals(projected.invoke(f))||Boolean.TRUE.equals(chromatic.invoke(f)))return null;
  Object key=identifier.invoke(f);
  if(!Boolean.TRUE.equals(isId.invoke(key)))return null;
  String value=(String)id.invoke(key);
  return value.isBlank()?null:UUID.nameUUIDFromBytes(("godone:exposure:"+value).getBytes(StandardCharsets.UTF_8));
 }
 private static void onExposure(Event event){
  try{
   if(!(holder.invoke(event) instanceof ServerPlayer p)||!p.getServer().isSameThread())return;
   Object f=frame.invoke(event);UUID key=frameId(f);if(key==null)return;
   Object data=extra.invoke(f);
   if(((java.util.Optional<?>)extraGet.invoke(data,selfie)).filter(Boolean.TRUE::equals).isPresent()
      ||((java.util.Optional<?>)extraGet.invoke(data,onStand)).filter(Boolean.TRUE::equals).isPresent())return;
   // Use Exposure's original full list, not a center ray. Record every distinct subject at shutter time.
   List<?> actual=(List<?>)entities.invoke(event);
   String original=(String)id.invoke(identifier.invoke(f));
   if(EmptyCageStory.witnessFrame(p,actual,original))return; // a gang frame cannot become ordinary identifying evidence
   var seen=new java.util.HashSet<UUID>();
   for(Object obj:actual.stream().limit(10).toList()){
    if(!(obj instanceof LivingEntity target)||!seen.add(target.getUUID()))continue;
    var verdict=WantedPhotoEvidence.faceView(p,target);
    UUID keyForSubject=UUID.nameUUIDFromBytes((key+":"+target.getUUID()).getBytes(StandardCharsets.UTF_8));
    var row=WantedPhotoEvidence.recordSubject(p,target,keyForSubject,verdict==WantedPhotoEvidence.View.CLEAR);
    if(row!=null){
     row.putUUID("ExposureFrame",key);row.putString("FaceView",verdict.name());
     String raw=(String)id.invoke(identifier.invoke(f));
     if(raw.matches("[A-Za-z0-9_.-]{1,128}"))row.putString("RawExposure",raw);
    }
   }
  }catch(ReflectiveOperationException e){LOG.warn("Could not authenticate Exposure frame",e);}
 }
 static boolean exposurePrint(ItemStack item){
  var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem());
  return id.getNamespace().equals("exposure")&&(id.getPath().equals("photograph")||id.getPath().equals("aged_photograph"));
 }
 static UUID photoId(ItemStack print){
  var f=printFrame;
  if(f==null||!f.getDeclaringClass().isInstance(print.getItem()))return null;
  try{return frameId(f.invoke(print.getItem(),print));}
  catch(ReflectiveOperationException e){return null;}
 }
}
