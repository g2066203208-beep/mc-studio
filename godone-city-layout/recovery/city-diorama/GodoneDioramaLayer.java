package dev.realwalkers.city;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import dev.diorama.api.*;
import java.nio.file.*;
import java.util.HashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Optional Diorama view of the same saved Godone geometry. Never edits terrain/map/LOD caches. */
@DioramaEntrypoint
public final class GodoneDioramaLayer implements DioramaAddon {
    private DioramaApi api;
    private MapLayer outer,inner;
    private Object world;
    private CityBoundaryState.Snapshot snapshot;
    private long wallVersion=-1,next;
    private boolean warned;
    @Override public void onReady(DioramaApi api) {
        this.api=api;
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class,this::tick);
    }
    private void tick(ClientTickEvent.Post e){
        var mc=Minecraft.getInstance();
        try{
            if(mc.level==null||mc.getSingleplayerServer()==null||mc.level.dimension()!=Level.OVERWORLD) {
                if(world!=null)clear();
                return;
            }
            long now=System.nanoTime();
            if(now-next<0)return;
            next=now+1_000_000_000L;
            if(world!=mc.level){clear();world=mc.level;}
            if(api.world().isEmpty())return;
            var current=CityBoundaryState.snapshot();
            if(outer==null||!outer.isOpen()||current!=snapshot){
                if(outer==null||!outer.isOpen())outer=api.openLayer("founding_territory");
                var layer=LayerContent.builder();
                for(var b:current.foundingCity()){
                    var s=b.segment();
                    layer.add(line(s.x(),b.floor(),s.z(),s.x2(),b.floor(),s.z2(),0x4fb78b,2));
                }
                outer.replace(layer.build()); snapshot=current;
                LogUtils.getLogger().info("GODONE_DIORAMA_TERRITORY edges={}",current.foundingCity().size());
            }
            var p=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("data/godone-villager-exterior-wall-v1.json");
            if(!Files.isRegularFile(p)||Files.size(p)>500_000)return;
            long version=Files.getLastModifiedTime(p).toMillis();
            if(version==wallVersion)return;
            var doc=JsonParser.parseString(Files.readString(p)).getAsJsonObject();
            wallVersion=version;
            if(!"COMPLETE".equals(doc.get("status").getAsString()))return;
            record Column(int x,int y,int z,boolean gate){}
            var ordered=new java.util.ArrayList<Column>();
            for(var row:doc.getAsJsonObject("plan").getAsJsonArray("rim")){
                var r=row.getAsJsonObject(); ordered.add(new Column(r.get("x").getAsInt(),r.get("y").getAsInt(),r.get("z").getAsInt(),r.get("gate").getAsBoolean()));
            }
            if(ordered.size()<4||ordered.size()>6400)return;
            if(inner==null||!inner.isOpen())inner=api.openLayer("founding_outer_wall");
            var layer=LayerContent.builder();
            // Limit the number of lines while keeping every surveyed vertex in circuit order.
            int start=0;
            while(start<ordered.size()){
                var a=ordered.get(start);
                boolean gate=a.gate()&&ordered.get((start+1)%ordered.size()).gate();
                var segment=MapLine.builder(DimensionId.OVERWORLD).rgb(gate?0xe9bf61:0xe3d3af).width(3);
                segment.point(a.x()+.5,a.y()+5,a.z()+.5);
                int end=start;
                while(end<ordered.size()&&end-start<48){
                    var c=ordered.get(end);var b=ordered.get((end+1)%ordered.size());
                    if((c.gate()&&b.gate())!=gate)break;
                    segment.point(b.x()+.5,b.y()+5,b.z()+.5);end++;
                }
                layer.add(segment.build());start=end;
            }
            inner.replace(layer.build());
            LogUtils.getLogger().info("GODONE_DIORAMA_OUTER_WALL columns={}",ordered.size());
        }catch(Exception ex){
            if(!warned){warned=true;LogUtils.getLogger().warn("Godone Diorama layer unavailable; native map untouched",ex);}
        }
    }
    private void clear(){
        if(outer!=null&&outer.isOpen())outer.close();
        if(inner!=null&&inner.isOpen())inner.close();
        outer=null;inner=null;world=null;snapshot=null;wallVersion=-1;
    }
    private static MapLine line(double x,double y,double z,double ex,double ey,double ez,int rgb,int width){
        return MapLine.builder(DimensionId.OVERWORLD).point(x,y,z).point(ex,ey,ez).rgb(rgb).width(width).build();
    }
}
