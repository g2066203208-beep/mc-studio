package dev.realwalkers;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class WantedPhotoMenu{
 public record Menu(CompoundTag data) implements CustomPacketPayload{
  static final Type<Menu> TYPE=new Type<>(ResourceLocation.parse("realwalkers:wanted_photo_menu"));
  static final StreamCodec<io.netty.buffer.ByteBuf,Menu> CODEC=ByteBufCodecs.COMPOUND_TAG.map(Menu::new,Menu::data);
  @Override public Type<Menu> type(){return TYPE;}
 }
 public record Print(CompoundTag data) implements CustomPacketPayload{
  static final Type<Print> TYPE=new Type<>(ResourceLocation.parse("realwalkers:wanted_photo_print"));
  static final StreamCodec<io.netty.buffer.ByteBuf,Print> CODEC=ByteBufCodecs.COMPOUND_TAG.map(Print::new,Print::data);
  @Override public Type<Print> type(){return TYPE;}
 }
 @SubscribeEvent public static void register(RegisterPayloadHandlersEvent e){
  var r=e.registrar("1").optional();
  r.playToClient(Menu.TYPE,Menu.CODEC,(data,ctx)->ctx.enqueueWork(()->WantedPhotoScreen.receive(data.data())));
  r.playToServer(Print.TYPE,Print.CODEC,(data,ctx)->ctx.enqueueWork(()->{
   if(ctx.player() instanceof ServerPlayer p)process(p,data.data());
  }));
 }
 static void open(ServerPlayer p){
  var id=WantedPhotoEvidence.heldPhoto(p);var candidates=WantedPhotoEvidence.candidates(p,id);
  if(!NetworkRegistry.hasChannel(p.connection,Menu.TYPE.id())){
   WantedPhotoEvidence.display(p,id,candidates);return;
  }
  var n=new CompoundTag();if(id!=null)n.putUUID("Photo",id);
  var rows=new ListTag();
  for(var entry:candidates){
   var raw=entry.getValue();var row=new CompoundTag();boolean ok=WantedPhotoEvidence.validPortrait(raw);
   row.putString("Status",raw.getString("FaceView"));row.putBoolean("Eligible",ok);row.putBoolean("Printable",WantedPhotoEvidence.printable(raw));row.putUUID("Slot",entry.getKey());
   row.putString("Name",ok?raw.getString("Name"):raw.getBoolean("Person")?"无法辨认":raw.getString("Name"));
   if(ok){row.putUUID("Target",raw.getUUID("Target"));row.putString("Skin",raw.getString("Skin"));row.putBoolean("Player",raw.getBoolean("Player"));}
   rows.add(row);
  }
  n.put("Candidates",rows);PacketDistributor.sendToPlayer(p,new Menu(n));
 }
 private static void process(ServerPlayer p,CompoundTag payload){
  var id=WantedPhotoEvidence.heldPhoto(p);int count=0;String status="请重新拿起这张照片。";
  if(id!=null&&payload.hasUUID("Photo")&&id.equals(payload.getUUID("Photo"))){
   var rows=WantedPhotoEvidence.candidates(p,id);
   Set<UUID> chosen=new HashSet<>();var list=payload.getList("Selected",Tag.TAG_COMPOUND);
   for(int i=0;i<Math.min(list.size(),10);i++)if(list.getCompound(i).hasUUID("Id"))chosen.add(list.getCompound(i).getUUID("Id"));
   if(!payload.getBoolean("All"))rows=rows.stream().filter(x->chosen.contains(x.getKey())).toList();
   count=WantedPhotoEvidence.print(p,rows);status=count>0?"已打印 "+count+" 张记录，均未盖章。":"未打印：请选择可辨认的对象，并检查背包空间。";
  }
  var reply=new CompoundTag();if(payload.hasUUID("Photo"))reply.putUUID("Photo",payload.getUUID("Photo"));
  reply.putString("Result",status);reply.putBoolean("Success",count>0);PacketDistributor.sendToPlayer(p,new Menu(reply));
 }
}
