package dev.realwalkers.territory;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class TerritoryHundredClient {
    private static boolean shown;
    private TerritoryHundredClient(){}
    @SubscribeEvent public static void open(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        if(mc.level==null){shown=false;return;}
        if(shown||mc.screen!=null||mc.player==null||!mc.level.dimension().equals(Level.OVERWORLD)
                ||!Boolean.getBoolean("godone.qa.atlasView"))return;
        var claims=TerritoryHundredRuntime.claims(mc.getSingleplayerServer());
        if(claims.size()!=100)return;
        shown=true;
        mc.setScreen(new Atlas(claims,TerritoryHundredRuntime.roadNetwork(mc.getSingleplayerServer()).orElse(null)));
    }
    @SubscribeEvent public static void openAtlas(net.neoforged.neoforge.client.event.InputEvent.Key event){
        if(event.getKey()!=org.lwjgl.glfw.GLFW.GLFW_KEY_F10||event.getAction()!=org.lwjgl.glfw.GLFW.GLFW_PRESS)return;
        var mc=Minecraft.getInstance();if(mc.screen!=null||mc.player==null||mc.getSingleplayerServer()==null)return;
        var claims=TerritoryHundredRuntime.claims(mc.getSingleplayerServer());
        if(!claims.isEmpty())mc.setScreen(new Atlas(claims,TerritoryHundredRuntime.roadNetwork(mc.getSingleplayerServer()).orElse(null)));
    }
    private static final class Atlas extends Screen{
        private final List<TerritoryHundredPlan.Claim> claims;
        private final FactionRoadGraph roads;
        private final List<List<FactionRoadAlignment.Mark>> plan;
        Atlas(List<TerritoryHundredPlan.Claim> claims,FactionRoadGraph roads){
            super(Component.literal("Godone Territory Atlas"));this.claims=claims;this.roads=roads;
            plan=roads==null?List.of():roads.links().stream().map(e->FactionRoadAlignment.sample(e,claims)).toList();
        }
        @Override public boolean isPauseScreen(){return false;}
        @Override public void render(GuiGraphics g,int mx,int my,float dt){
            g.fill(0,0,width,height,0xff141e24);
            g.drawCenteredString(font,"GODONE  /  TERRITORY ATLAS",width/2,9,0xfff2e5c6);
            int reserved=claims.stream().mapToInt(TerritoryHundredPlan.Claim::size).sum();
            g.drawCenteredString(font,"100 territories  |  "+reserved+" chunks"+(roads==null?"":"  |  "+roads.links().size()+" planned links"),width/2,22,0xffa4c0bb);
            int lx=claims.stream().mapToInt(TerritoryHundredPlan.Claim::minX).min().orElse(0),lz=claims.stream().mapToInt(TerritoryHundredPlan.Claim::minZ).min().orElse(0);
            int hx=claims.stream().mapToInt(TerritoryHundredPlan.Claim::maxX).max().orElse(0),hz=claims.stream().mapToInt(TerritoryHundredPlan.Claim::maxZ).max().orElse(0);
            double scale=Math.min((width-22.0)/(hx-lx+1),(height-57.0)/(hz-lz+1));
            int px=(int)((width-(hx-lx+1)*scale)/2), pz=38;
            for(var edge:plan) for(int i=1;i<edge.size();i++){
                var a=edge.get(i-1);var b=edge.get(i);
                int x0=px+(int)((a.x()/16.0-lx)*scale),z0=pz+(int)((a.z()/16.0-lz)*scale);
                int x1=px+(int)((b.x()/16.0-lx)*scale),z1=pz+(int)((b.z()/16.0-lz)*scale);
                g.fill(Math.min(x0,x1),Math.min(z0,z1),Math.max(x0,x1)+1,Math.max(z0,z1)+1,0xffc7ac6c);
            }
            TerritoryHundredPlan.Claim hovered=null;
            for(var c:claims){
                int x1=px+(int)((c.minX()-lx)*scale),z1=pz+(int)((c.minZ()-lz)*scale);
                int x2=px+(int)((c.maxX()+1-lx)*scale),z2=pz+(int)((c.maxZ()+1-lz)*scale);
                int fill=0xff000000|((c.rgb()&0xfcfcfc)>>2);
                if(c.footprint().isEmpty()){
                    g.fill(x1,z1,x2,z2,fill);g.renderOutline(x1,z1,x2-x1,z2-z1,0xff000000|c.rgb());
                }else{
                    // Rasterize actual owned runs; the rectangle is only the viewport extent.
                    for(int z=c.minZ();z<=c.maxZ();z++){
                        int row0=pz+(int)((z-lz)*scale),row1=pz+(int)((z+1-lz)*scale);
                        int run=Integer.MIN_VALUE;
                        for(int x=c.minX();x<=c.maxX()+1;x++){
                            boolean own=c.owns(x,z);
                            if(own&&run==Integer.MIN_VALUE)run=x;
                            if(!own&&run!=Integer.MIN_VALUE){
                                int a0=px+(int)((run-lx)*scale),a1=px+(int)((x-lx)*scale);
                                g.fill(a0,row0,Math.max(a0+1,a1),Math.max(row0+1,row1),fill);
                                run=Integer.MIN_VALUE;
                            }
                            if(own){
                                int a0=px+(int)((x-lx)*scale),a1=px+(int)((x+1-lx)*scale);
                                int border=0xff000000|c.rgb();
                                if(!c.owns(x,z-1))g.fill(a0,row0,Math.max(a0+1,a1),row0+1,border);
                                if(!c.owns(x-1,z))g.fill(a0,row0,a0+1,Math.max(row0+1,row1),border);
                                if(!c.owns(x,z+1))g.fill(a0,row1,Math.max(a0+1,a1),row1+1,border);
                                if(!c.owns(x+1,z))g.fill(a1,row0,a1+1,Math.max(row0+1,row1),border);
                            }
                        }
                    }
                }
                int cx=(x1+x2)/2,cz=(z1+z2)/2;
                // 10 distinct shapes x 10 badge heraldry stripes, not 100 copies of a marker.
                int kind=(c.banner()-1)%10, stripe=(c.banner()-1)/10;
                g.fill(cx-4,cz-5,cx+5,cz+4,0xff121920);
                g.fill(cx-3,cz-4,cx+4,cz-3,0xffd9cbae);
                for(int k=0;k<6;k++){
                    int col=switch(kind){
                        case 0->k/2;case 1->(5-k)/2;case 2->Math.abs(3-k);
                        default->(k*kind+k/3)%5;
                    };
                    g.fill(cx-2+col,cz-3+k,cx-1+col,cz-2+k,0xff000000|c.rgb());
                }
                for(int k=0;k<4;k++)if((stripe&(1<<k))!=0)g.fill(cx-3+k*2,cz+2,cx-2+k*2,cz+3,0xffe3d4a7);
                if(c.banner()==2){
                    var gear=dev.realwalkers.GodoneOriginArt.gearSprite();
                    if(gear!=null){
                        g.fill(cx-5,cz-6,cx+6,cz+5,0xff121920);
                        g.blit(gear,cx-5,cz-6,11,11,0,0,36,36,36,36);
                    }
                }
                if(mx>=x1&&mx<x2&&my>=z1&&my<z2&&c.owns(lx+(int)((mx-px)/scale),lz+(int)((my-pz)/scale)))hovered=c;
            }
            var line=hovered==null?"Exact borders  ·  Gold = planned roads  ·  Esc to return":"Realm "+hovered.banner()+"  |  "+hovered.size()+" chunks  |  X "+hovered.centerX()+" / Z "+hovered.centerZ();
            g.drawCenteredString(font,line,width/2,height-14,0xffb6c7be);
        }
    }
}

