package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.realwalkers.aquaticorchestra.piano.PianoFish;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class ViolinClient {
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.violinTrace");
    private static final int[] GUIDE={1,2,4,8,12,6,1};
    private static final String[] STR={"G","D","A","E"};
    private static final double Z=ViolinBoard.R;
    private static final int[] fingers=new int[4];
    private static final Voice[] held=new Voice[4], plucks=new Voice[4];
    private static final ViolinBoard bow=new ViolinBoard();
    private static Object level;
    private static ItemStack item;
    private static float origin;
    private static double xx,yy,prev;
    private static boolean free,armed,pizz,pressed,won;
    private static int mask,goal,dwell;
    private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,s);}
    private static ResourceLocation note(boolean p,int s,int f){return id("violin."+(p?"pizz":"arco")+"."+s+"."+f);}
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre event){
        var m=Minecraft.getInstance();
        if(m.player==null||m.level==null||m.screen!=null||m.player.isSpectator())return;
        int b=event.getButton(),a=event.getAction();
        if(level==m.level){
            if(b<=2)event.setCanceled(true);
            if(a==GLFW.GLFW_PRESS&&b==1){
                if(Screen.hasShiftDown()){close(m);return;}
                int f=ViolinBoard.finger(yy);
                if(Integer.bitCount(mask)==1&&f>=0){
                    int s=Integer.numberOfTrailingZeros(mask);
                    if(ViolinBoard.has(s,f,pizz)){
                        fingers[s]=f;
                        if(TRACE)System.out.printf("AQUA_VIOLIN finger string=%d stop=%d%n",s,f);
                    }
                }
            }
            return;
        }
        if(b!=1||a!=GLFW.GLFW_PRESS||!id("violin").equals(BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()))
            ||m.hitResult==null||m.hitResult.getType()!=HitResult.Type.MISS)return;
        event.setCanceled(true);
        for(int s=0;s<4;s++)for(int f=0;f<8;f++)for(boolean p:new boolean[]{false,true})
            if(ViolinBoard.has(s,f,p)&&m.getSoundManager().getSoundEvent(note(p,s,f))==null){
                m.player.displayClientMessage(Component.literal("小提琴分弦录音未装齐"),true);return;
            }
        level=m.level;item=m.player.getMainHandItem();origin=m.player.getYRot();free=Screen.hasShiftDown();
        mask=0;goal=0;dwell=0;pressed=false;armed=false;won=false;pizz=false;prev=Double.NaN;
        java.util.Arrays.fill(fingers,0);bow.reset();
        if(TRACE)System.out.println("AQUA_VIOLIN open free="+free);
    }
    @SubscribeEvent public static void wheel(InputEvent.MouseScrollingEvent event){
        var m=Minecraft.getInstance();
        if(level==null||level!=m.level||m.screen!=null||event.getScrollDeltaY()==0)return;
        event.setCanceled(true);
        boolean next=event.getScrollDeltaY()<0;
        if(next==pizz)return;
        silence(m,"mode");pizz=next;bow.reset();pressed=false;armed=false;
        if(TRACE)System.out.println("AQUA_VIOLIN mode="+(pizz?"pizz":"arco"));
    }
    private static void drop(Minecraft m,Voice[] bank,int s,String reason){
        if(bank[s]==null)return;
        m.getSoundManager().stop(bank[s]);
        if(TRACE&&bank==held)System.out.printf("AQUA_VIOLIN off string=%d reason=%s%n",s,reason);
        bank[s]=null;
    }
    private static void silence(Minecraft m,String why){
        for(int s=0;s<4;s++){drop(m,held,s,why);drop(m,plucks,s,why);}
    }
    private static void close(Minecraft m){
        silence(m,"close");level=null;item=null;bow.reset();
        if(TRACE)System.out.println("AQUA_VIOLIN close");
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(level==null)return;
        var m=Minecraft.getInstance();
        if(m.player==null||m.level!=level||!m.player.isAlive()||m.player.isSpectator()
            ||!ItemStack.isSameItem(item,m.player.getMainHandItem())){close(m);return;}
        if(m.screen!=null||!m.isWindowActive()){silence(m,"unfocused");armed=false;dwell=0;bow.reset();return;}
        double yaw=Mth.wrapDegrees(m.player.getYRot()-origin), pitch=m.player.getXRot();
        xx=Math.abs(yaw)>26?Double.NaN:-Z*Math.tan(Math.toRadians(yaw));
        yy=m.player.getEyeHeight()-Math.hypot(xx,Z)*Math.tan(Math.toRadians(pitch));
        mask=ViolinBoard.mask(xx);
        if(TRACE&&m.level.getGameTime()%4==0)System.out.printf(java.util.Locale.ROOT,"AQUA_VIOLIN cursor mask=%d stop=%d yaw=%.3f pitch=%.3f%n",mask,ViolinBoard.finger(yy),yaw,pitch);
        boolean contact=GLFW.glfwGetMouseButton(m.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_LEFT)==GLFW.GLFW_PRESS;
        if(!armed){armed=!contact;prev=yy;return;}
        if(!contact){
            if(pressed&&won){goal++;won=false;}
            pressed=false;dwell=0;
        }
        if(pizz){
            if(contact&&!pressed&&ViolinBoard.finger(yy)>=0){
                for(int s=0;s<4;s++)if((mask&(1<<s))!=0&&ViolinBoard.has(s,fingers[s],true)){
                    drop(m,plucks,s,"pluck");
                    plucks[s]=new Voice(true,s,fingers[s]);m.getSoundManager().play(plucks[s]);
                    if(TRACE)System.out.printf("AQUA_VIOLIN pizz string=%d stop=%d midi=%d%n",s,fingers[s],ViolinBoard.OPEN[s]+fingers[s]);
                }
            }
            pressed=contact;prev=yy;return;
        }
        pressed=contact;
        boolean sounding=bow.stroke(contact,mask,prev,yy);
        prev=yy;
        int soundingMask=0, openMask=0;
        for(int s=0;s<4;s++){
            int f=fingers[s];
            if(!sounding||(mask&(1<<s))==0||!ViolinBoard.has(s,f,false))drop(m,held,s,contact?"idle-or-away":"released");
            else{
                soundingMask|=1<<s;
                if(f==0)openMask|=1<<s;
                if(held[s]==null||held[s].stop!=f){
                    drop(m,held,s,"finger-change");
                    held[s]=new Voice(false,s,f);held[s].tick();m.getSoundManager().play(held[s]);
                    if(TRACE)System.out.printf("AQUA_VIOLIN on string=%d stop=%d midi=%d%n",s,f,ViolinBoard.OPEN[s]+f);
                }
            }
        }
        if(!free&&goal<GUIDE.length&&!won&&soundingMask==GUIDE[goal]&&openMask==GUIDE[goal]){
            if(++dwell>=4){
                won=true;
                if(TRACE)System.out.printf("AQUA_VIOLIN catch cue=%d mask=%d%n",goal+1,soundingMask);
            }
        }else if(!won)dwell=0;
    }
    private static final class Voice extends AbstractTickableSoundInstance {
        final int stop; final boolean pizz;
        Voice(boolean p,int s,int f){
            super(SoundEvent.createVariableRangeEvent(note(p,s,f)),SoundSource.PLAYERS,RandomSource.create());
            stop=f;pizz=p;relative=true;attenuation=Attenuation.NONE;delay=0;looping=!p;volume=p?.44f:0;
        }
        @Override public void tick(){if(!pizz)volume=bow.pressure()*(Integer.bitCount(mask)==2?.59f:.81f);}
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        var m=Minecraft.getInstance();
        if(level==null||level!=m.level||m.player==null||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);var q=m.player.getPosition(dt);var c=e.getCamera().getPosition();
        var p=new PoseStack();p.translate(q.x-c.x,q.y-c.y,q.z-c.z);p.mulPose(Axis.YP.rotationDegrees(-origin));
        var bs=m.renderBuffers().bufferSource();
        p.pushPose();p.translate(-1.1,1.61,Z+.08);p.mulPose(Axis.YP.rotationDegrees(-20f));p.scale(.74f,.74f,.74f);
        m.getItemRenderer().renderStatic(m.player.getMainHandItem(),ItemDisplayContext.NONE,0x00e000e0,OverlayTexture.NO_OVERLAY,p,bs,m.level,0);
        p.popPose();bs.endBatch();
        var v=bs.getBuffer(RenderType.debugQuads());
        int want=!free&&goal<GUIDE.length?GUIDE[goal]:0;
        ThereminClient.box(p,v,0x373e3d,-.55,.98,Z+.015,.55,2.15,Z+.030);
        ThereminClient.box(p,v,0xaa8261,-.56,2.11,Z-.004,.56,2.134,Z+.05);
        ThereminClient.box(p,v,0xc69b66,-.56,1.026,Z-.013,.56,1.063,Z+.050);
        for(int s=0;s<4;s++){
            double x=ViolinBoard.x(s);
            int tone=held[s]!=null?0xffdb96:(mask&(1<<s))!=0?0xb8e6ce:(want&(1<<s))!=0?0xecbe81:0x829b9b;
            ThereminClient.box(p,v,tone,x-.009,1.06,Z-.020,x+.009,2.116,Z+.014);
            for(int f=0;f<8;f++){
                double y=ViolinBoard.y(f);
                int color=f==fingers[s]?0xe6aa70:ViolinBoard.has(s,f,pizz)?0x7da79e:0x414e4d;
                ThereminClient.box(p,v,color,x-.028,y-.011,Z-.043,x+.028,y+.011,Z-.026);
            }
        }
        if(mask!=0&&Double.isFinite(yy)&&yy>.94&&yy<2.29){
            int warm=pressed?0xf1d3a1:0x99baa9;
            double half=Integer.bitCount(mask)==2?.23:.13;
            ThereminClient.box(p,v,warm,xx-half,yy-.012,Z-.082,xx+half,yy+.012,Z-.065);
        }
        if(want!=0){
            double x=0;int n=0;for(int s=0;s<4;s++) if((want&(1<<s))!=0){x+=ViolinBoard.x(s);n++;}
            p.pushPose();p.translate(x/n,2.32+.015*Math.sin((m.level.getGameTime()+dt)*.25),Z);
            var frames=PianoFish.MESHES.get(goal%7);
            for(var f:frames.get(Math.floorMod((int)((m.level.getGameTime()+dt)*.66),frames.size())))
                ThereminClient.box(p,v,f.color(),(f.y()-.5)*.43,f.x()*.23,f.z()*.07,(f.Y()-.5)*.43,f.X()*.23,f.Z()*.07);
            p.popPose();
        }
        bs.endBatch(RenderType.debugQuads());
        for(int s=0;s<4;s++)label(m,p,bs,STR[s]+" "+CelloBow.note(ViolinBoard.OPEN[s]+fingers[s]),ViolinBoard.x(s),.92,0xffe2e9d4,.0049f);
        label(m,p,bs,(pizz?"拨奏":"弓奏")+" · "+(free?"自由演奏":goal==GUIDE.length?"练习完成":"鱼 "+(goal+1)+"/"+GUIDE.length),0,2.54,0xffffe0af,.0061f);
        label(m,p,bs,pizz?"左键拨弦 · 右键按弦 · 滚轮向上回弓":"左键上下运弓 · 右键按弦 · 滚轮向下切拨奏",0,.73,0xffd8ede1,.0055f);
        bs.endBatch();
    }
    private static void label(Minecraft m,PoseStack p,MultiBufferSource.BufferSource b,String s,double x,double y,int c,float scale){
        p.pushPose();p.translate(x,y,Z-.065);p.scale(-scale,-scale,scale);
        m.font.drawInBatch(s,-m.font.width(s)/2f,-3,c,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,15728880);p.popPose();
    }
    private ViolinClient(){}
}
