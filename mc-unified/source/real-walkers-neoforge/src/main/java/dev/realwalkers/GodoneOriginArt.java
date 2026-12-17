package dev.realwalkers;

import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Two-dimensional mark layer. Never draws an inventory entity or an isometric block. */
public final class GodoneOriginArt {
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
    private static final ResourceLocation GEAR_MODEL=ResourceLocation.parse("create:models/block/cogwheel.json");
    private static final ResourceLocation GEAR_ICON=ResourceLocation.parse("realwalkers:dynamic/origin_cogwheel");
    private static net.minecraft.server.packs.resources.ResourceManager gearManager;
    private static boolean gearReady;
    /** Rasterize Create's upward quads with their real UVs and unmodified texels. */
    private static boolean gear(){
        var mc=net.minecraft.client.Minecraft.getInstance();
        var manager=mc.getResourceManager();
        if(manager==gearManager)return gearReady;
        gearManager=manager;gearReady=false;
        var model=manager.getResource(GEAR_MODEL).orElse(null);
        if(model==null)return false;
        var image=new com.mojang.blaze3d.platform.NativeImage(36,36,true);
        var textures=new java.util.HashMap<String,com.mojang.blaze3d.platform.NativeImage>();
        try(var input=model.openAsReader()){
            var json=com.google.gson.JsonParser.parseReader(input).getAsJsonObject();
            var names=json.getAsJsonObject("textures");
            var planes=new java.util.ArrayList<com.google.gson.JsonObject>();
            for(var element:json.getAsJsonArray("elements")){
                var e=element.getAsJsonObject();
                if(e.getAsJsonObject("faces").has("up"))planes.add(e);
            }
            planes.sort(java.util.Comparator.comparingDouble(e->e.getAsJsonArray("to").get(1).getAsDouble()));
            for(var e:planes){
                var face=e.getAsJsonObject("faces").getAsJsonObject("up");
                String key=face.get("texture").getAsString();
                String source=key.startsWith("#")?names.get(key.substring(1)).getAsString():key;
                var tex=textures.get(source);
                if(tex==null){
                    var id=ResourceLocation.parse(source);
                    try(var data=manager.open(ResourceLocation.fromNamespaceAndPath(id.getNamespace(),"textures/"+id.getPath()+".png"))){
                        tex=com.mojang.blaze3d.platform.NativeImage.read(data);
                    }
                    textures.put(source,tex);
                }
                var from=e.getAsJsonArray("from");var to=e.getAsJsonArray("to");var uv=face.getAsJsonArray("uv");
                double x0=from.get(0).getAsDouble(),z0=from.get(2).getAsDouble(),x1=to.get(0).getAsDouble(),z1=to.get(2).getAsDouble();
                double ox=0,oz=0,angle=0;
                if(e.has("rotation")){
                    var rot=e.getAsJsonObject("rotation");
                    if(!rot.get("axis").getAsString().equals("y"))continue;
                    ox=rot.getAsJsonArray("origin").get(0).getAsDouble();oz=rot.getAsJsonArray("origin").get(2).getAsDouble();
                    angle=Math.toRadians(rot.get("angle").getAsDouble());
                }
                double c=Math.cos(angle),s=Math.sin(angle);
                int turn=face.has("rotation")?face.get("rotation").getAsInt():0;
                for(int j=0;j<36;j++)for(int i=0;i<36;i++){
                    double dx=(i+.5)/2-1-ox,dz=(j+.5)/2-1-oz;
                    double u=(ox+c*dx-s*dz-x0)/(x1-x0),v=(oz+s*dx+c*dz-z0)/(z1-z0);
                    if(u<0||u>=1||v<0||v>=1)continue;
                    for(int k=0;k<turn;k+=90){double old=u;u=v;v=1-old;}
                    int px=(int)((uv.get(0).getAsDouble()+u*(uv.get(2).getAsDouble()-uv.get(0).getAsDouble()))*tex.getWidth()/16);
                    int py=(int)((uv.get(1).getAsDouble()+v*(uv.get(3).getAsDouble()-uv.get(1).getAsDouble()))*tex.getHeight()/16);
                    int texel=tex.getPixelRGBA(Math.min(tex.getWidth()-1,px),Math.min(tex.getHeight()-1,py));
                    if((texel>>>24)!=0)image.setPixelRGBA(i,j,texel);
                }
            }
            mc.getTextureManager().register(GEAR_ICON,new net.minecraft.client.renderer.texture.DynamicTexture(image));
            gearReady=true;
        }catch(java.io.IOException|RuntimeException failed){
            image.close();
            com.mojang.logging.LogUtils.getLogger().warn("Could not project Create's origin cogwheel",failed);
        }finally{textures.values().forEach(com.mojang.blaze3d.platform.NativeImage::close);}
        return gearReady;
    }
    /** The same flat Create gear is used by origin cards, boundary panels and the atlas. */
    public static ResourceLocation gearSprite(){return gear()?GEAR_ICON:null;}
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
        if(id.equals("create:cogwheel")&&gear()){
            g.blit(GEAR_ICON,centerX-9,centerY-9,18,18,0,0,36,36,36,36);return;
        }
        if(id.equals("create:cogwheel"))return; // No substitute artwork when the optional mod is absent.
        int x=centerX-EMBLEM_SIZE/2,y=centerY-EMBLEM_SIZE/2;
        for(int row=0;row<UNKNOWN.length;row++)for(int col=0;col<UNKNOWN[row].length();col++){
            if(UNKNOWN[row].charAt(col)=='.')continue;
            int dy=row*EMBLEM_SIZE/UNKNOWN.length,dy1=(row+1)*EMBLEM_SIZE/UNKNOWN.length;
            g.fill(x+4+col,y+dy,x+5+col,y+dy1,tint);
        }
    }

    /** A dim skyline, not a full-screen brick pattern. Clouds and firelight move on separate planes. */
    static void hall(GuiGraphics g,int width,int height,double t,int mx,int my){
        g.fill(0,0,width,height,0xff17141d);
        int horizon=height*47/100;
        int[] sky={0xff241a27,0xff34202c,0xff482633,0xff60313a,0xff78453e,0xff905b45};
        for(int k=0;k<sky.length;k++)g.fill(0,k*horizon/6,width,(k+1)*horizon/6,sky[k]);
        for(int i=0;i<12;i++){
            int len=34+i%4*20;
            int x=Math.floorMod(i*101+(int)(t*(3+i%3)),width+len)-len;
            int y=9+i*Math.max(3,horizon/14);
            g.fill(x+5,y,x+len,y+2,0xff624048);
            g.fill(x+len/3,y-2,x+len-5,y,0xff553440);
        }
        for(int i=-1;i<=width/18+1;i++){
            int x=i*18-(mx-width/2)/80;
            int y=horizon-4-Math.floorMod(i*71+11,22),b=6+Math.floorMod(i*51+1,10);
            g.fill(x,y,x+b,horizon+21,0xff211b27);
            if(i%3==0)for(int step=0;step<4;step++)g.fill(x+step,y-step-1,x+b-step,y-step,0xff211b27);
        }
        g.fillGradient(0,horizon-6,width,height,0x0017141d,0xff121016);
        for(int i=0;i<12;i++){
            int x=Math.floorMod(i*131+31+(int)(t*5),width);
            int y=Math.floorMod(i*39-(int)(t*(5+i%3)),height);
            int alpha=(int)(63+36*Math.sin(t*2.0+i));
            g.fill(x,y,x+1+(i%7==0?1:0),y+1,(alpha<<24)|0xe2aa67);
        }
    }
}
