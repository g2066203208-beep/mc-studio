package dev.realwalkers;

import java.lang.reflect.*;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** A photo-workbench view, with still-passive previews for faces that cannot be identified. */
final class WantedPhotoScreen extends Screen{
 private static final int W=376,H=242,ROW_X=178,ROW_Y=49,ROW_H=29,VISIBLE=5;
 private static final int GOLD=0xff502b22,TEXT=0xff332821,MUTED=0xff584435,DIM=0xff665241,EDGE=0xff8c7457;
 private static final ResourceLocation PAPER=ResourceLocation.parse("realwalkers:textures/gui/godone_notice_details.png");
 private final UUID photo;
 private final List<CompoundTag> rows=new ArrayList<>();
 private final Set<UUID> selected=new LinkedHashSet<>();
 private final ItemStack print;
 private String result="";
 private boolean pending,success;
 private long sentAt;
 private int top;
 WantedPhotoScreen(CompoundTag data,ItemStack print){
  super(Component.literal("照片鉴证"));this.print=print.copy();
  photo=data.hasUUID("Photo")?data.getUUID("Photo"):null;
  for(var row:data.getList("Candidates",Tag.TAG_COMPOUND))rows.add(((CompoundTag)row).copy());
 }
 static void receive(CompoundTag data){
  var m=Minecraft.getInstance();
  if(data.contains("Result")){
   if(m.screen instanceof WantedPhotoScreen s&&Objects.equals(s.photo,data.hasUUID("Photo")?data.getUUID("Photo"):null)){
    s.pending=false;s.success=data.getBoolean("Success");s.result=data.getString("Result");if(s.success)s.selected.clear();
   }
  }else if(m.player!=null)m.setScreen(new WantedPhotoScreen(data,m.player.getMainHandItem()));
 }
 @Override public boolean isPauseScreen(){return false;}
 private float factor(){return Math.min(1f,Math.min((width-10f)/W,(height-10f)/H));}
 private float px(){return (width-W*factor())*.5f;}
 private float py(){return (height-H*factor())*.5f;}
 @Override public void tick(){if(pending&&System.currentTimeMillis()-sentAt>8000){pending=false;success=false;result="未收到确认，请检查背包后再试。";}}
 @Override public void render(GuiGraphics g,int mx,int my,float tick){
  g.fill(0,0,width,height,0xa5110f0d);g.pose().pushPose();g.pose().translate(px(),py(),0);g.pose().scale(factor(),factor(),1);
  int x=(int)((mx-px())/factor()),y=(int)((my-py())/factor());
  g.blit(PAPER,0,0,W,H,0f,0f,214,229,214,229);
  g.drawString(font,"影像辨认录",20,19,GOLD,false);
  g.drawString(font,rows.size()+" 个入镜 · 身份以照片为据",20,32,MUTED,false);
  g.hLine(18,355,43,EDGE);
  g.fill(18,49,159,190,0xff543f30);g.renderOutline(18,49,141,141,EDGE);
  if(!ExposurePreview.render(g,print,21,52,135))g.drawCenteredString(font,"正在加载原照…",88,114,0xffeee0bd);
  g.drawString(font,"原始照片  /  Exposure",20,196,MUTED,false);
  g.vLine(168,51,200,0x9a8c7457);
  if(rows.isEmpty())g.drawString(font,"照片没有入镜记录",ROW_X+7,65,MUTED,false);
  for(int i=0;i<Math.min(VISIBLE,rows.size()-top);i++){
   int idx=top+i,ry=ROW_Y+i*ROW_H;var row=rows.get(idx);
   boolean ok=row.getBoolean("Eligible")&&row.hasUUID("Target"),picked=row.hasUUID("Slot")&&selected.contains(row.getUUID("Slot"));
   boolean hover=within(x,y,ROW_X,ry,184,26);
   g.fill(ROW_X,ry,354,ry+25,picked?0x60714031:hover?0x36654b31:0x1457412a);
   g.hLine(ROW_X,354,ry+25,picked?0xff813d2e:0x608c7457);
   if(picked)g.fill(ROW_X,ry,ROW_X+2,ry+26,0xff873b32);
   g.fill(ROW_X+5,ry+4,ROW_X+24,ry+23,0xff9b8567);
   var skin=skin(row);
   if(skin!=null){
    g.blit(skin,ROW_X+6,ry+5,17,17,8f,8f,8,8,64,64);
    g.blit(skin,ROW_X+6,ry+5,17,17,40f,8f,8,8,64,64);
   }else g.drawCenteredString(font,ok?Integer.toString(idx+1):"?",ROW_X+14,ry+9,DIM);
   g.drawString(font,font.plainSubstrByWidth(row.getString("Name"),128),ROW_X+31,ry+4,ok?TEXT:MUTED,false);
   String status;try{status=WantedPhotoEvidence.View.valueOf(row.getString("Status")).label;}
   catch(IllegalArgumentException e){status=ok?"正脸 · 可打印":"无法辨认";}
   if(!ok&&row.getBoolean("Printable"))status=status.split(" · ",2)[0]+" · 可印匿名单";
   g.drawString(font,status,ROW_X+31,ry+15,ok?0xff3d553c:DIM,false);
   if(picked)g.drawString(font,"✓",346,ry+9,0xff78372a,false);
  }
  if(rows.size()>VISIBLE){
   int ty=ROW_Y+top*136/(rows.size()-1);
   g.fill(364,ROW_Y,366,ROW_Y+146,0xff4d3c2b);g.fill(364,ty,366,ty+12,0xffd09d71);
  }
  int eligible=(int)rows.stream().filter(t->t.getBoolean("Printable")).count();
  g.hLine(18,355,211,EDGE);
  g.drawString(font,pending?"正在请求打印…":result.isEmpty()?"匿名单不标姓名，不会通缉":font.plainSubstrByWidth(result,172),20,220,
    result.isEmpty()?MUTED:success?0xff365138:GOLD,false);
  button(g,x,y,194,216,81,"打印所选 "+selected.size(),!pending&&!selected.isEmpty());
  button(g,x,y,279,216,82,"全部可印 "+eligible,!pending&&eligible>0);
  g.pose().popPose();
 }
 private void button(GuiGraphics g,int mx,int my,int x,int y,int w,String title,boolean active){
  g.fill(x,y,x+w,y+18,!active?0xffac9775:within(mx,my,x,y,w,18)?0xff8d4837:0xff704234);
  g.renderOutline(x,y,w,18,active?0xff8c684e:EDGE);g.drawCenteredString(font,title,x+w/2,y+5,active?0xffeee2c4:TEXT);
 }
 private static boolean within(int x,int y,int X,int Y,int w,int h){return x>=X&&x<X+w&&y>=Y&&y<Y+h;}
 @Override public boolean mouseClicked(double mx,double my,int key){
  int x=(int)((mx-px())/factor()),y=(int)((my-py())/factor());
  if(key==0){
   for(int i=0;i<Math.min(VISIBLE,rows.size()-top);i++)if(within(x,y,ROW_X,ROW_Y+i*ROW_H,184,26)){
    var r=rows.get(i+top);
    if(!r.getBoolean("Printable")||!r.hasUUID("Slot"))return true;
    var id=r.getUUID("Slot");if(!selected.remove(id))selected.add(id);result="";return true;
   }
   if(!pending&&within(x,y,194,216,81,18)&&!selected.isEmpty()){request(false);return true;}
   if(!pending&&within(x,y,279,216,82,18)&&rows.stream().anyMatch(row->row.getBoolean("Printable"))){request(true);return true;}
  }
  return super.mouseClicked(mx,my,key);
 }
 private void request(boolean all){
  if(photo==null)return;
  var n=new CompoundTag();n.putUUID("Photo",photo);n.putBoolean("All",all);var chosen=new ListTag();
  for(var id:selected){var t=new CompoundTag();t.putUUID("Id",id);chosen.add(t);}n.put("Selected",chosen);
  pending=true;sentAt=System.currentTimeMillis();PacketDistributor.sendToServer(new WantedPhotoMenu.Print(n));
 }
 @Override public boolean mouseScrolled(double mx,double my,double sx,double sy){
  int x=(int)((mx-px())/factor()),y=(int)((my-py())/factor());
  if(within(x,y,ROW_X,ROW_Y,191,150)&&rows.size()>VISIBLE){top=Math.clamp(top-(int)Math.signum(sy),0,rows.size()-VISIBLE);return true;}
  return super.mouseScrolled(mx,my,sx,sy);
 }
 private static ResourceLocation skin(CompoundTag row){
  if(!row.getBoolean("Eligible"))return null;
  var m=Minecraft.getInstance();
  if(row.getBoolean("Player")&&m.getConnection()!=null&&row.hasUUID("Target")){
   var p=m.getConnection().getPlayerInfo(row.getUUID("Target"));
   if(p!=null&&p.getSkin().textureUrl()!=null)return p.getSkin().texture();
  }
  var key=row.getString("Skin");
  if(!key.matches("[0-9a-f]{64}:(slim|wide)"))return null;
  var tex=ResourceLocation.parse("realwalkers:textures/entity/npc_pool/"+key.substring(0,64)+".png");
  return m.getResourceManager().getResource(tex).isPresent()?tex:null;
 }
 static final class ExposurePreview{
  static Method render;static Object renderer;static boolean tried,failed;
  @SuppressWarnings({"rawtypes","unchecked"})
  static ItemStack rawPrint(String raw){
   if(!raw.matches("[A-Za-z0-9_.-]{1,128}"))return ItemStack.EMPTY;
   try{
    String root="io.github.mortuusars.exposure.";
    var ids=Class.forName(root+"world.level.storage.ExposureIdentifier");
    Object id=ids.getMethod("id",String.class).invoke(null,raw);
    var frame=Class.forName(root+"world.camera.frame.Frame");
    var mutable=frame.getMethod("create").invoke(null);
    mutable.getClass().getMethod("setIdentifier",ids).invoke(mutable,id);
    var exposureType=Class.forName(root+"world.camera.ExposureType").asSubclass(Enum.class);
    mutable.getClass().getMethod("setType",exposureType).invoke(mutable,Enum.valueOf(exposureType,"COLOR"));
    var key=(net.minecraft.core.component.DataComponentType)Class.forName(root+"Exposure$DataComponents").getField("PHOTOGRAPH_FRAME").get(null);
    var item=new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse("exposure:photograph")));
    item.set(key,mutable.getClass().getMethod("toImmutable").invoke(mutable));
    return item;
   }catch(ReflectiveOperationException|IllegalArgumentException|LinkageError ex){return ItemStack.EMPTY;}
  }
  static boolean render(GuiGraphics g,ItemStack item,int x,int y,int size){
   if(failed)return false;
   try{
    if(!tried){
     tried=true;var type=Class.forName("io.github.mortuusars.exposure.ExposureClient");
     renderer=type.getMethod("photographRenderer").invoke(null);
     render=renderer.getClass().getMethod("render",ItemStack.class,boolean.class,boolean.class,
      com.mojang.blaze3d.vertex.PoseStack.class,net.minecraft.client.renderer.MultiBufferSource.class,int.class);
    }
    g.flush();g.pose().pushPose();g.pose().translate(x,y,1);g.pose().scale(size,size,1);
    try{
     boolean ok=Boolean.TRUE.equals(render.invoke(renderer,item,false,false,g.pose(),g.bufferSource(),15728880));
     g.flush();return ok;
    }finally{g.pose().popPose();}
   }catch(ReflectiveOperationException|LinkageError e){failed=true;return false;}
  }
 }
}
