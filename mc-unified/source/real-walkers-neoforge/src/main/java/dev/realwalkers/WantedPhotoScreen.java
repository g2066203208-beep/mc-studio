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
 private static final int W=376,H=242,ROW_X=177,ROW_Y=47,ROW_H=30,VISIBLE=5;
 private static final int GOLD=0xffedceb0,TEXT=0xffeee4d3,MUTED=0xffc2b198,DIM=0xffa7927d,EDGE=0xff70553e;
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
  g.fill(3,4,W+3,H+4,0x70100c08);g.fill(0,0,W,H,0xff29231c);g.renderOutline(0,0,W,H,EDGE);
  g.fill(1,1,W-1,34,0xff33291f);g.hLine(1,W-2,33,EDGE);
  g.drawString(font,"照片鉴证",14,9,GOLD,false);
  g.drawString(font,"挑选可辨认的对象",14,22,MUTED,false);
  g.drawString(font,rows.size()+" 个入镜",W-58,12,MUTED,false);
  g.fill(13,47,159,193,0xff101416);g.renderOutline(13,47,146,146,0xffa89275);
  if(!ExposurePreview.render(g,print,16,50,140))g.drawCenteredString(font,"正在加载原照…",85,115,DIM);
  g.drawString(font,"EXPOSURE  /  原始照片",14,200,MUTED,false);
  g.vLine(168,41,207,0xff554332);
  if(rows.isEmpty())g.drawString(font,"照片没有入镜记录",ROW_X+7,65,MUTED,false);
  for(int i=0;i<Math.min(VISIBLE,rows.size()-top);i++){
   int idx=top+i,ry=ROW_Y+i*ROW_H;var row=rows.get(idx);
   boolean ok=row.getBoolean("Eligible")&&row.hasUUID("Target"),picked=ok&&selected.contains(row.getUUID("Target"));
   boolean hover=within(x,y,ROW_X,ry,184,26);
   g.fill(ROW_X,ry,361,ry+26,picked?0xff675037:hover?0xff473a2d:0xff352c22);
   g.renderOutline(ROW_X,ry,184,26,picked?0xffeac28c:0xff574638);
   if(picked)g.fill(ROW_X,ry,ROW_X+2,ry+26,0xffedc385);
   g.fill(ROW_X+5,ry+4,ROW_X+24,ry+23,0xff221d17);
   var skin=skin(row);
   if(skin!=null){
    g.blit(skin,ROW_X+6,ry+5,17,17,8f,8f,8,8,64,64);
    g.blit(skin,ROW_X+6,ry+5,17,17,40f,8f,8,8,64,64);
   }else g.drawCenteredString(font,ok?Integer.toString(idx+1):"?",ROW_X+14,ry+9,DIM);
   g.drawString(font,font.plainSubstrByWidth(row.getString("Name"),128),ROW_X+31,ry+4,ok?TEXT:MUTED,false);
   String status;try{status=WantedPhotoEvidence.View.valueOf(row.getString("Status")).label;}
   catch(IllegalArgumentException e){status=ok?"正脸 · 可打印":"无法辨认";}
   g.drawString(font,status,ROW_X+31,ry+15,ok?0xffa9c587:DIM,false);
   if(picked)g.drawString(font,"✓",346,ry+9,0xfffee1a1,false);
  }
  if(rows.size()>VISIBLE){
   int ty=ROW_Y+top*136/(rows.size()-1);
   g.fill(364,ROW_Y,366,ROW_Y+146,0xff4d3c2b);g.fill(364,ty,366,ty+12,0xffd09d71);
  }
  int eligible=(int)rows.stream().filter(t->t.getBoolean("Eligible")).count();
  g.hLine(12,363,211,EDGE);
  g.drawString(font,pending?"正在请求打印…":result.isEmpty()?"只打印草稿，不自动通缉":font.plainSubstrByWidth(result,172),14,220,
    result.isEmpty()?MUTED:success?0xffb6d592:GOLD,false);
  button(g,x,y,194,216,81,"打印所选 "+selected.size(),!pending&&!selected.isEmpty());
  button(g,x,y,279,216,82,"全部可印 "+eligible,!pending&&eligible>0);
  g.pose().popPose();
 }
 private void button(GuiGraphics g,int mx,int my,int x,int y,int w,String title,boolean active){
  g.fill(x,y,x+w,y+18,!active?0xff393024:within(mx,my,x,y,w,18)?0xff896745:0xff674d36);
  g.renderOutline(x,y,w,18,active?0xffb0875b:EDGE);g.drawCenteredString(font,title,x+w/2,y+5,active?TEXT:DIM);
 }
 private static boolean within(int x,int y,int X,int Y,int w,int h){return x>=X&&x<X+w&&y>=Y&&y<Y+h;}
 @Override public boolean mouseClicked(double mx,double my,int key){
  int x=(int)((mx-px())/factor()),y=(int)((my-py())/factor());
  if(key==0){
   for(int i=0;i<Math.min(VISIBLE,rows.size()-top);i++)if(within(x,y,ROW_X,ROW_Y+i*ROW_H,184,26)){
    var r=rows.get(i+top);
    if(!r.getBoolean("Eligible")||!r.hasUUID("Target"))return true;
    var id=r.getUUID("Target");if(!selected.remove(id))selected.add(id);result="";return true;
   }
   if(!pending&&within(x,y,194,216,81,18)&&!selected.isEmpty()){request(false);return true;}
   if(!pending&&within(x,y,279,216,82,18)&&rows.stream().anyMatch(row->row.getBoolean("Eligible"))){request(true);return true;}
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
 private static final class ExposurePreview{
  static Method render;static Object renderer;static boolean tried,failed;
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
