package dev.realwalkers;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Original pixel plaque: achievement-inspired entry followed by a separate server-timed miniature clock. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
final class DivineNoticeClient {
    private static final int W=136,H=43,ENTER=395,EXIT=300;
    private static final Component TITLE=Component.literal("天界议会召集");
    private static final Component SUB=Component.literal("到时自动入席");
    private static final Component LABEL=Component.literal("开会倒计时");
    // Nine pixels at left plus a center pixel; mirror at draw time for a true 19 px heraldic stamp.
    private static final String[] HALF={
        "..........",
        ".........a",
        "........ab",
        ".........a",
        "......bb..",
        ".....bc...",
        "...bbc....",
        "..bcceeeee",
        "..be...ccc",
        "..b....cdd",
        "...b..bcdd",
        "....bbcddd",
        ".....bcccb",
        "......b...",
        ".......bbb",
        ".........."
    };
    private static long opened=Long.MIN_VALUE,deadlineTick;
    private static int lastSeconds=-1;
    private static ClientLevel origin;
    private static Component digits=Component.empty();
    static String clockText(int seconds){
        int s=Math.clamp(seconds,0,60);return s==60?"01:00":s>=10?"00:"+s:"00:0"+s;
    }
    static void show(int ticks){
        var mc=Minecraft.getInstance();
        if(ticks<=0||mc.player==null||mc.level==null){opened=Long.MIN_VALUE;origin=null;return;}
        opened=Util.getMillis();origin=mc.level;deadlineTick=origin.getGameTime()+ticks;lastSeconds=-1;
        System.out.println("GODONE_DIVINE_PIXEL_TOAST ticks="+ticks);
    }
    private static float smooth(float v){v=Math.clamp(v,0,1);return v*v*(3-2*v);}
    @SubscribeEvent public static void render(RenderGuiEvent.Post event){
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||mc.level!=origin){opened=Long.MIN_VALUE;origin=null;return;}
        if(mc.options.hideGui||opened==Long.MIN_VALUE)return;
        long t=Util.getMillis()-opened;if(t<0)return;
        long ticks=deadlineTick-origin.getGameTime();
        if(ticks < -6){opened=Long.MIN_VALUE;origin=null;return;}
        var g=event.getGuiGraphics();
        int n=(int)Math.clamp((ticks+19)/20,0,60);
        if(lastSeconds!=n){lastSeconds=n;digits=Component.literal(clockText(n));}
        float reveal=t<ENTER?smooth((float)t/ENTER):ticks<0?smooth((ticks+6)/6f):1;
        int x=(g.guiWidth()-W)/2,y=-74+Math.round(85*reveal);
        inlay(g,x,y,t,mc);
        countdown(g,x+(W-120)/2,y+H+3,mc,n);
    }
    private static void inlay(GuiGraphics g,int x,int y,long t,Minecraft mc){
        frame(g,x,y,W,H);
        box(g,x+12,y+8,27,26,0xff101a2a);box(g,x+13,y+9,25,24,0xff695a44);
        box(g,x+14,y+10,23,22,0xff172536);
        for(int j=0;j<HALF.length;j++)for(int i=0;i<10;i++){
            int c=switch(HALF[j].charAt(i)){
                case 'a'->0xffffdd87;case 'b'->0xff758fb3;case 'c'->0xffc2e0f5;
                case 'd'->0xfffefff1;case 'e'->0xffe1c58e;default->0;
            };
            if(c!=0){box(g,x+16+i,y+13+j,1,1,c);if(i<9)box(g,x+34-i,y+13+j,1,1,c);}
        }
        box(g,x+45,y+9,1,24,0xff6f6555);
        box(g,x+50,y+23,W-65,1,0xff647078);
        g.drawString(mc.font,TITLE,x+51,y+11,0xffffe4a5,false);
        g.drawString(mc.font,SUB,x+51,y+28,0xffd2e2f0,false);
        if(t<1280){
            int shine=Math.round(t*76f/1280);
            box(g,x+44+shine,y+2,9,1,0xffffee9c);
            box(g,x+46+shine,y+3,4,1,0xffefd184);
            float k=t/1280f;
            for(int i=0;i<7;i++){
                int px=x+W/2+Math.round((i-3)*17*k),py=y+2-Math.round((3+i%3)*10*k)+Math.round(15*k*k);
                int alpha=Math.round(180*(1-k));
                if(alpha>0){
                    int c=alpha<<24|0xffd77d;
                    box(g,px,py,2,1,c);if(i%3==1)box(g,px,py-1,1,3,c);
                }
            }
        }
        box(g,x+W-16,y+29,1,1,0xffcaa766);box(g,x+W-13,y+26,2,1,0xff786240);
    }
    private static void countdown(GuiGraphics g,int x,int y,Minecraft mc,int n){
        frame(g,x,y,120,22);
        box(g,x+56,y+6,1,10,0xff786749);
        g.drawString(mc.font,LABEL,x+13,y+7,0xffe3d2a5,false);
        g.drawString(mc.font,digits,x+68,y+7,n<=10?0xffffc46f:0xfffff2c6,false);
        box(g,x+107,y+9,2,2,n<=10?0xffe68d57:0xffa8bdcf);
    }
    private static void frame(GuiGraphics g,int x,int y,int w,int h){
        box(g,x+3,y+3,w-1,h-1,0x51040811);
        box(g,x+1,y+3,w-2,h-6,0xff0b101d);box(g,x+4,y+1,w-8,h-2,0xff0b101d);
        box(g,x+3,y+2,w-6,2,0xffc9ae70);box(g,x+3,y+h-4,w-6,2,0xff796443);
        box(g,x+2,y+5,2,h-10,0xff988151);box(g,x+w-4,y+5,2,h-10,0xff8e7747);
        box(g,x+5,y+4,w-10,h-8,0xff182638);
        box(g,x+5,y+4,w-10,4,0xff25364b);
        for(int a:new int[]{7,w-9})for(int b:new int[]{6,h-8})box(g,x+a,y+b,2,2,0xffcdb786);
    }
    private static void box(GuiGraphics g,int x,int y,int w,int h,int c){g.fill(x,y,x+w,y+h,c);}
}
