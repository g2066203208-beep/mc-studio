package dev.realwalkers;

import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Two-dimensional mark layer. Never draws an inventory entity or an isometric block. */
final class GodoneOriginArt {
    static final int EMBLEM_SIZE=18;
    private record Sprite(ResourceLocation id,int x,int y,int w,int h){}
    private static Sprite art(String file,int x,int y,int w,int h){
        return new Sprite(ResourceLocation.fromNamespaceAndPath("minecraft","textures/"+file+".png"),x,y,w,h);
    }
    private static final Map<String,Sprite> FLAT=Map.of(
        "minecraft:emerald",art("item/emerald",3,2,10,12),
        "minecraft:ender_eye",art("item/ender_eye",2,2,13,13),
        "minecraft:rotten_flesh",art("item/rotten_flesh",1,1,15,14),
        "minecraft:ominous_bottle",art("item/ominous_bottle",3,2,10,13),
        "minecraft:feather",art("item/feather",2,2,13,13),
        "minecraft:dead_bush",art("block/dead_bush",2,0,13,16));
    // Create 6.0.10 cogwheel's actual upward faces, orthographically pixel-baked to 16×16.
    private static final String[] GEAR={
        ".......22.......",".......22.......","..22...22...22..","..222221121222..",
        "...2122212212...","...1211111121...","...1117777121...","2221217877121222",
        "2221117777121222","...1217777122...","...1211111122...","...2221121112...",
        "..222121122222..","..22...22...22..",".......22.......",".......22......."};
    private static final int[] GEAR_COLORS={0xff48311b,0xff785636,0xffa37848,0xff966f3f,0xffae864e,0xffcca061,0xff484846,0xff81868b,0xffa6abb0};
    private static final String[] UNKNOWN={
        "..######..",".########.","###....###","##......##","........##",
        ".......###","......###.",".....###..","....###...","....##....",
        "....##....","..........","....##....","....##....","....##....",".........."};
    static void emblem(GuiGraphics g,String id,int centerX,int centerY,int tint){
        var s=FLAT.get(id);
        if(s!=null){
            float scale=EMBLEM_SIZE/(float)Math.max(s.w,s.h);
            int w=Math.round(s.w*scale),h=Math.round(s.h*scale);
            g.blit(s.id,centerX-w/2,centerY-h/2,w,h,s.x,s.y,s.w,s.h,16,16);return;
        }
        boolean gear=id.equals("create:cogwheel");
        var bitmap=gear?GEAR:UNKNOWN;
        int x=centerX-EMBLEM_SIZE/2,y=centerY-EMBLEM_SIZE/2;
        for(int row=0;row<bitmap.length;row++)for(int col=0;col<bitmap[row].length();col++){
            char c=bitmap[row].charAt(col);if(c=='.')continue;
            int dy=row*EMBLEM_SIZE/bitmap.length,dy1=(row+1)*EMBLEM_SIZE/bitmap.length;
            int dx=gear?col*EMBLEM_SIZE/16:4+col,dx1=gear?(col+1)*EMBLEM_SIZE/16:5+col;
            g.fill(x+dx,y+dy,x+dx1,y+dy1,gear?GEAR_COLORS[c-'0']:tint);
        }
    }

    /** Hand-built pixel architecture, three separately moving layers behind the selection. */
    static void hall(GuiGraphics g,int width,int height,double t,int mx,int my){
        g.fill(0,0,width,height,0xff101c25);
        int drift=Math.max(-5,Math.min(5,(mx-width/2)/30));
        int seam=Math.max(19,height*54/100);
        for(int y=0;y<height;y+=8){
            for(int x=-32;x<width+32;x+=31){
                int sx=x+(((y/8)&1)==0?0:15)+drift/2;
                int salt=Math.floorMod((x*41^y*173),11);
                int shade=salt<2?0xff273943:salt<7?0xff20323b:0xff1c2e37;
                g.fill(sx+1,y+1,sx+30,y+8,shade);
                if(salt<3)g.fill(sx+3,y+2,sx+26,y+3,0xff2c4048);
            }
        }
        int archW=Math.max(46,width/6),gap=Math.max(20,width/14);
        int start=(width-(archW*3+2*gap))/2;
        for(int i=0;i<3;i++){
            int x=start+i*(archW+gap)+drift,y=height/10;
            arch(g,x-3,y-3,archW+6,seam+9,0xff374c51);
            arch(g,x,y,archW,seam,0xff101d31);
            // The top of the opening stays pointed; lower scale steps imply dusk beyond the stone.
            for(int band=0;band<7;band++){
                int by=y+seam/3+band*Math.max(1,seam*2/21);
                int bh=Math.min(y+seam-by,Math.max(1,seam*2/21));
                if(bh>0)g.fill(x,by,x+archW,by+bh,new int[]{0xff253647,0xff334657,0xff4d535f,0xff645761,0xff795d62,0xff9d6f63,0xffbd8769}[band]);
            }
            for(int cloud=0;cloud<6;cloud++){
                int driftX=Math.floorMod((int)(t*(2+cloud%3))+cloud*27+i*13,archW+22)-18;
                int cy=y+seam/2+cloud*7;
                if(cy>=y+seam-2)break;
                int a=Math.max(x,x+driftX),b=Math.min(x+archW,x+driftX+19+(cloud%2)*8);
                if(b>a){
                    g.fill(a,cy,b,cy+2,cloud%2==0?0xff685666:0xff594d62);
                    if(b-a>5)g.fill(a+3,cy-1,b-2,cy,0xffa27773);
                }
            }
            g.fill(x-2,y+seam-1,x+archW+2,y+seam+2,0xff6e675b);
        }
        g.fillGradient(0,height*57/100,width,height,0x00203139,0xff0b151d);
        for(int i=0;i<17;i++){
            int x=Math.floorMod(13+i*61+(int)(t*(4+i%3)),Math.max(1,width));
            int y=Math.floorMod(5+i*31-(int)(t*(7+i%2)),Math.max(1,height));
            int alpha=(int)(75+48*Math.sin(t*1.8+i));
            g.fill(x,y,x+1+(i%8==0?1:0),y+1,(alpha<<24)|0xffd19b);
        }
    }
    private static void arch(GuiGraphics g,int x,int y,int w,int h,int color){
        int crown=Math.min(w/3,h/3);
        for(int i=0;i<crown;i+=2){
            int cut=Math.max(1,crown-i);
            g.fill(x+cut,y+i,x+w-cut,y+Math.min(i+2,crown),color);
        }
        g.fill(x,y+crown,x+w,y+h,color);
    }
}
