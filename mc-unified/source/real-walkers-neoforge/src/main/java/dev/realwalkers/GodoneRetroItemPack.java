package dev.realwalkers;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Optional;
import java.util.zip.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/** Expands the baked silhouette geometry into a normal Minecraft client resource pack. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class GodoneRetroItemPack {
 private static final String NAME="realwalkers:retro_items";
 private static final String GEOMETRY="/assets/realwalkers/packs/retro_items.geometry.json.gz";
 private static Path packed;
 @SubscribeEvent public static void find(AddPackFindersEvent event){
  if(event.getPackType()!=PackType.CLIENT_RESOURCES)return;
  var zip=pack();
  if(zip==null)return;
  event.addRepositorySource(add->{
   var info=new PackLocationInfo(NAME,Component.literal("Godone · Retro 3D Items"),PackSource.BUILT_IN,Optional.empty());
   var pack=Pack.readMetaAndCreate(info,new FilePackResources.FileResourcesSupplier(zip),PackType.CLIENT_RESOURCES,
                                               new PackSelectionConfig(true,Pack.Position.TOP,false));
   if(pack!=null)add.accept(pack);
  });
 }
 private static synchronized Path pack(){
  if(packed!=null&&Files.isRegularFile(packed))return packed;
  Path tmp=null;
  try(var source=GodoneRetroItemPack.class.getResourceAsStream(GEOMETRY)){
   if(source==null)return null;
   tmp=Files.createTempFile("godone-retro-items-", ".zip");
   try(var target=Files.newOutputStream(tmp)){expand(source,target);}
   tmp.toFile().deleteOnExit();packed=tmp;return packed;
  }catch(IOException|RuntimeException ex){
   System.err.println("GODONE_RETRO_ITEMS_FAILED: "+ex.getMessage());
   if(tmp!=null)try{Files.deleteIfExists(tmp);}catch(IOException ignored){}
   return null;
  }
 }
 static int expand(InputStream geometry,OutputStream dest) throws IOException {
  try(var stream=new GZIPInputStream(geometry);
      var reader=new InputStreamReader(stream,StandardCharsets.UTF_8);
      var zip=new ZipOutputStream(dest)){
   var catalog=JsonParser.parseReader(reader).getAsJsonObject();
   if(catalog.size()<1||catalog.size()>2048)throw new IOException("Geometry catalog count out of bounds");
   write(zip,"pack.mcmeta","{\"pack\":{\"pack_format\":34,\"description\":\"Godone retro hard-edge models\"}}");
   for(var entry:catalog.entrySet()){
    if(!entry.getKey().matches("assets/(minecraft|realwalkers|angel_cloud_gate)/models/item/[a-z0-9_.-]+\\.json"))
     throw new IOException("Invalid model path");
    var record=entry.getValue().getAsJsonArray();
    var model=record.get(0).getAsJsonObject();var solid=new JsonArray();
    var rects=record.get(1).getAsJsonArray();
    if(rects.isEmpty()||rects.size()>54)throw new IOException("Invalid solid count");
    for(var a:rects)solid.add(element(a.getAsJsonArray()));
    model.add("elements",solid);
    write(zip,entry.getKey(),model.toString());
   }return catalog.size();
  }
 }
 private static void write(ZipOutputStream out,String file,String content) throws IOException {
  out.putNextEntry(new ZipEntry(file));out.write(content.getBytes(StandardCharsets.UTF_8));out.closeEntry();
 }
 private static JsonObject element(JsonArray box){
  var el=new JsonObject();el.add("from",box.get(0));el.add("to",box.get(1));
  var f=new JsonObject();var uv=box.get(2).getAsJsonArray();
  double u=uv.get(0).getAsDouble(),v=uv.get(1).getAsDouble(),r=uv.get(2).getAsDouble(),b=uv.get(3).getAsDouble(),n=box.get(3).getAsDouble();
  f.add("south",face(u,v,r,b));f.add("north",face(r,v,u,b));
  f.add("east",face(r-n,v,r,b));f.add("west",face(u,v,u+n,b));
  f.add("up",face(u,v,r,v+n));f.add("down",face(u,b-n,r,b));
  el.add("faces",f);return el;
 }
 private static JsonObject face(double a,double b,double c,double d){
  var face=new JsonObject();var uv=new JsonArray();
  for(double x:new double[]{a,b,c,d})uv.add(Math.round(x*1000d)/1000d);
  face.addProperty("texture","#layer0");face.add("uv",uv);face.addProperty("tintindex",0);return face;
 }
}
